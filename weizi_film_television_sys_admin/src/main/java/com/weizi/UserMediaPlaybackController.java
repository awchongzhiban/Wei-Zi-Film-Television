package com.weizi;

import com.weizi.common.domain.dto.MovieDTO;
import com.weizi.common.service.MovieService;
import com.weizi.common.utils.fileOperationUtils.FileOperationUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import lombok.extern.slf4j.Slf4j;

/**
 * 用户侧 HLS 播放端点。
 *
 * <p>访问级别（由请求头决定，当前为本地模拟鉴权，生产环境应替换为真实 JWT + 用户表校验）：
 * <ul>
 *   <li>ANONYMOUS：未携带 {@code Weizi-User-Authorization} 头</li>
 *   <li>FREE：已登录但非 VIP</li>
 *   <li>VIP：已登录且为 VIP</li>
 * </ul>
 *
 * <p>免费试看模型（贴合主流视频网站）：
 * <ul>
 *   <li>所有用户（含未登录、VIP 影片）均可免费试看前 {@code app.playback-preview-seconds} 秒；</li>
 *   <li>试看结束后：免费影片需登录才能继续；VIP 专享影片需 VIP 才能继续。</li>
 * </ul>
 */
@RestController
@RequestMapping("/user/media/playback")
@Slf4j
public class UserMediaPlaybackController {

    private final MovieService movieService;
    private final FileOperationUtils fileOperationUtils;
    private final RedisTemplate<String, String> redisTemplate;

    // 播放热路径缓存 key 前缀（命中率极高：每次拖动/播放都读）
    private static final String CACHE_MASTER_RAW = "playback:master:raw:";
    private static final String CACHE_PL_FULL = "playback:pl:full:";
    private static final String CACHE_PL_PREVIEW = "playback:pl:preview:";
    private static final String CACHE_THUMBS_VTT = "playback:thumbs:vtt:";

    @Value("${app.playback-preview-seconds:300}")
    private int previewSeconds;

    public UserMediaPlaybackController(MovieService movieService, FileOperationUtils fileOperationUtils, RedisTemplate<String, String> redisTemplate) {
        this.movieService = movieService;
        this.fileOperationUtils = fileOperationUtils;
        this.redisTemplate = redisTemplate;
    }

    private enum AccessLevel {
        ANONYMOUS, FREE, VIP
    }

    /**
     * 用户侧主播放列表（master playlist）。
     * 统一把变体/音轨播放列表的 URI 改写为本控制器的 chunk 端点，由 chunk 端点完成鉴权与试看截断。
     */
    @GetMapping("/m3u8/{movieMd5}")
    public void getMasterPlaylist(@PathVariable("movieMd5") String movieMd5,
                                  HttpServletRequest request,
                                  HttpServletResponse response) throws IOException {
        // 原始 master 列表按 md5 缓存（转码后静态），仅改写 URI 这一步按请求进行（URI 含 host/port）
        String rawCacheKey = CACHE_MASTER_RAW + movieMd5;
        String master;
        String cachedRaw = safeGet(rawCacheKey);
        if (cachedRaw != null) {
            log.info("播放诊断: master 命中Redis缓存 md5={}", movieMd5);
            master = cachedRaw;
        } else {
            InputStream masterStream = fileOperationUtils.getFileStreamByMovieMd5(movieMd5);
            if (masterStream == null) {
                log.warn("播放诊断: master 不存在(分片未完整/未转码) md5={}", movieMd5);
                writeNotFound(response, "影片尚未转码完成或不存在");
                return;
            }
            master = readStream(masterStream);
            if (!master.isEmpty()) {
                safeSet(rawCacheKey, master, 2, TimeUnit.HOURS);
            }
        }

        String chunkBase = request.getScheme() + "://" + request.getServerName() + ":"
                + request.getServerPort() + request.getContextPath() + "/user/media/playback/chunk/" + movieMd5;
        String rewritten = rewriteMasterPlaylist(master, chunkBase);

        response.setContentType("application/vnd.apple.mpegurl; charset=utf-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(rewritten);
    }

    /**
     * 用户侧分片/变体/音轨播放列表端点。
     * <ul>
     *   <li>*.ts：直接透传切片</li>
     *   <li>*.m3u8：变体/音轨播放列表；未获得完整观看权限的用户仅返回前 {@code previewSeconds} 秒（试看）</li>
     * </ul>
     */
    @GetMapping("/chunk/{movieMd5}/{chunk}")
    public void getChunk(@PathVariable("movieMd5") String movieMd5,
                         @PathVariable("chunk") String chunk,
                         HttpServletRequest request,
                         HttpServletResponse response) throws IOException {
        MovieDTO movie = movieService.selectByMovieMd5(movieMd5);
        boolean vipMovie = movie != null && Boolean.TRUE.equals(movie.getIsVip());
        AccessLevel level = resolveAccess(request);

        // 是否拥有完整观看权限：VIP 用户任意影片；或已登录用户观看免费影片
        boolean entitled = level == AccessLevel.VIP || (!vipMovie && level != AccessLevel.ANONYMOUS);

        // m3u8 播放列表按「完整/试看」两种维度缓存（内容静态），命中则跳过 MinIO 读取与试看截断计算
        InputStream stream = null;
        String m3u8CacheKey = null;
        String cachedM3u8 = null;
        if (chunk.endsWith(".m3u8")) {
            m3u8CacheKey = (entitled ? CACHE_PL_FULL : CACHE_PL_PREVIEW) + movieMd5 + ":" + chunk;
            cachedM3u8 = safeGet(m3u8CacheKey);
        }
        if (cachedM3u8 != null) {
            log.info("播放诊断: chunk 命中Redis缓存 md5={} chunk={}", movieMd5, chunk);
        }
        if (cachedM3u8 == null) {
            stream = fileOperationUtils.getFileStreamTsByMovieMd5(movieMd5, chunk);
            if (stream == null) {
                log.warn("播放诊断: chunk 不存在(可能分片残缺/或Redis缓存了残缺变体) md5={} chunk={}", movieMd5, chunk);
                writeNotFound(response, "分片不存在");
                return;
            }
        }

        if (chunk.endsWith(".m3u8")) {
            String content = cachedM3u8 != null ? cachedM3u8 : readStream(stream);
            if (cachedM3u8 == null && !entitled) {
                content = truncatePlaylist(content, previewSeconds);
            }
            if (cachedM3u8 == null && !content.isEmpty()) {
                safeSet(m3u8CacheKey, content, 1, TimeUnit.HOURS);
            }
            response.setContentType("application/vnd.apple.mpegurl; charset=utf-8");
            response.setHeader("Cache-Control", "no-store");
            response.getWriter().write(content);
            return;
        }

        // fMP4 / CMAF 分片与初始化段（.m4s / init.mp4 / .m4a 音轨片段等）。
        // 注意：本控制器此前仅支持 .ts，导致 fMP4 切片请求全部 404（"不支持的文件类型"），
        // 播放器拿到 master/variant 后拉不到视频流，现象就是「只有 m3u8、没有 ts 视频流输出」。
        // 这里统一按二进制透传并支持 Range 拖拽。
        String lower = chunk.toLowerCase();
        if (chunk.endsWith(".ts")) {
            response.setContentType("video/mp2t");
        } else if (lower.endsWith(".m4s") || lower.endsWith(".mp4")
                || lower.endsWith(".m4a") || lower.endsWith(".aac")) {
            response.setContentType("video/mp4");
        } else {
            response.setContentType("application/octet-stream");
        }
        response.setHeader("Accept-Ranges", "bytes");
        response.setHeader("Cache-Control", "public, max-age=86400");
        stream.transferTo(response.getOutputStream());
        response.getOutputStream().flush();
    }

    /**
     * 缩略图索引（WebVTT），用于播放器拖动时的预览小图（类腾讯视频）。
     * 缩略图与影片同源，跟随免费试看策略对所有人开放。
     */
    @GetMapping("/thumbnails/{movieMd5}/vtt")
    public void getThumbnailVtt(@PathVariable("movieMd5") String movieMd5,
                                HttpServletResponse response) throws IOException {
        String cacheKey = CACHE_THUMBS_VTT + movieMd5;
        String vtt;
        String cached = safeGet(cacheKey);
        if (cached != null) {
            vtt = cached;
        } else {
            InputStream is = fileOperationUtils.getThumbnailVtt(movieMd5);
            if (is == null) {
                writeNotFound(response, "缩略图尚未生成");
                return;
            }
            vtt = readStream(is);
            if (!vtt.isEmpty()) {
                safeSet(cacheKey, vtt, 2, TimeUnit.HOURS);
            }
        }
        response.setContentType("text/vtt; charset=utf-8");
        response.setHeader("Cache-Control", "public, max-age=86400");
        response.getWriter().write(vtt);
    }

    /**
     * 缩略图雪碧图（sprite sheet），{@code sheet} 为三位序号，如 000。
     */
    @GetMapping("/thumbnails/{movieMd5}/sprite/{sheet}")
    public void getThumbnailSprite(@PathVariable("movieMd5") String movieMd5,
                                   @PathVariable("sheet") String sheet,
                                   HttpServletResponse response) throws IOException {
        if (sheet == null || !sheet.matches("\\d{1,3}")) {
            writeNotFound(response, "无效的缩略图序号");
            return;
        }
        InputStream is = fileOperationUtils.getThumbnailSprite(movieMd5, sheet);
        if (is == null) {
            writeNotFound(response, "缩略图不存在");
            return;
        }
        response.setContentType("image/jpeg");
        response.setHeader("Cache-Control", "public, max-age=86400");
        is.transferTo(response.getOutputStream());
        response.getOutputStream().flush();
    }

    private AccessLevel resolveAccess(HttpServletRequest request) {
        String token = request.getHeader("Weizi-User-Authorization");
        String vip = request.getHeader("Weizi-User-Vip");
        boolean loggedIn = token != null && !token.isBlank();
        if (!loggedIn) {
            return AccessLevel.ANONYMOUS;
        }
        return "true".equalsIgnoreCase(vip) ? AccessLevel.VIP : AccessLevel.FREE;
    }

    /**
     * 把 master 中指向切片端点（chunk）的 URI 改写为本控制器的 chunk 端点。
     */
    private String rewriteMasterPlaylist(String master, String chunkBase) {
        String[] lines = master.replace("\r\n", "\n").split("\n");
        List<String> out = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line.trim();
            if (trimmed.startsWith("#EXT-X-MEDIA") && trimmed.contains("URI=")) {
                String uri = extractUri(trimmed);
                if (uri != null) {
                    out.add(trimmed.replace("URI=\"" + uri + "\"", "URI=\"" + chunkBase + "/" + uri + "\""));
                    continue;
                }
            }
            if (trimmed.startsWith("#EXT-X-STREAM-INF") || (trimmed.startsWith("#") && !trimmed.startsWith("#EXT"))) {
                out.add(line);
                continue;
            }
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                out.add(line);
            } else {
                String trimmedPath = trimmed.replaceAll("^\"|\"$", "");
                out.add(chunkBase + "/" + trimmedPath);
            }
        }
        return String.join("\n", out);
    }

    private String extractUri(String mediaLine) {
        int start = mediaLine.indexOf("URI=\"");
        if (start < 0) return null;
        int from = start + "URI=\"".length();
        int end = mediaLine.indexOf("\"", from);
        if (end < 0) return null;
        return mediaLine.substring(from, end);
    }

    /**
     * 截断播放列表到指定秒数（试看）。仅保留在前 N 秒内结束的切片，并追加 EXT-X-ENDLIST。
     */
    private String truncatePlaylist(String playlist, int maxSeconds) {
        String[] lines = playlist.replace("\r\n", "\n").split("\n");
        StringBuilder out = new StringBuilder();
        double cum = 0.0;
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            String trimmed = line.trim();
            if (trimmed.startsWith("#EXTINF")) {
                double dur = parseExtinf(trimmed);
                if (cum + dur > maxSeconds + 0.5) {
                    // 超出试看时长，停止追加后续切片
                    break;
                }
                out.append(line).append("\n");
                // 下一行应为切片文件名
                if (i + 1 < lines.length) {
                    out.append(lines[i + 1]).append("\n");
                    i++;
                }
                cum += dur;
                continue;
            }
            if (trimmed.startsWith("#EXT-X-ENDLIST")) {
                // 真正的结尾稍后统一追加
                continue;
            }
            out.append(line).append("\n");
        }
        out.append("#EXT-X-ENDLIST\n");
        return out.toString();
    }

    private double parseExtinf(String extinf) {
        try {
            int idx = extinf.indexOf(':');
            int end = extinf.indexOf(',');
            String num = (end > idx ? extinf.substring(idx + 1, end) : extinf.substring(idx + 1)).trim();
            return Double.parseDouble(num);
        } catch (Exception e) {
            return 0.0;
        }
    }

    private String readStream(InputStream is) {
        try {
            return new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * 安全读取缓存：Redis 异常时返回 null（回退到 MinIO 源），不影响主流程。
     */
    private String safeGet(String key) {
        try {
            return redisTemplate.opsForValue().get(key);
        } catch (Exception e) {
            log.warn("Redis 读取失败，回退源 | key={} | {}", key, e.getMessage());
            return null;
        }
    }

    /**
     * 安全写入缓存：Redis 异常时忽略（不影响播放）。
     */
    private void safeSet(String key, String value, long ttl, TimeUnit unit) {
        try {
            redisTemplate.opsForValue().set(key, value, ttl, unit);
        } catch (Exception e) {
            log.warn("Redis 写入失败，忽略 | key={} | {}", key, e.getMessage());
        }
    }

    private void writeNotFound(HttpServletResponse response, String message) throws IOException {
        response.setStatus(404);
        response.setContentType("application/json; charset=utf-8");
        response.getWriter().write("{\"code\":404,\"msg\":\"" + escapeJson(message) + "\"}");
    }

    private String escapeJson(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "\\r");
    }
}
