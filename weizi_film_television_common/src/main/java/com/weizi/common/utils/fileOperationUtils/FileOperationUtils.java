package com.weizi.common.utils.fileOperationUtils;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.weizi.common.constants.LogTagConstants;
import com.weizi.common.domain.dto.ExtractedSubtitleDTO;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.enums.TranscodeTaskStatusEnum;
import com.weizi.common.domain.vo.list.MediaStreamInfoVO;
import com.weizi.common.service.TranscodeProgressService;
import com.weizi.common.utils.MinioUtils;
import com.weizi.common.utils.redis.RedisCacheUtil;
import org.springframework.data.redis.core.StringRedisTemplate;
import io.minio.messages.DeleteObject;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FileUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

@Slf4j
@Component
public class FileOperationUtils {
    private static final String MASTER_PLAYLIST_NAME = "output.m3u8";
    private static final Set<String> TEXT_SUBTITLE_CODECS = Set.of(
            "subrip", "ass", "ssa", "webvtt", "mov_text", "text", "ttml"
    );

    // fMP4(CMAF/HLS) 中只有真正的 AAC（aac / mp4a）才允许原样 copy。
    // 注意：浏览器（Chrome/Edge/Safari）的 MSE 普遍不支持 E-AC-3 / AC-3（杜比数字+），
    // 若原样 copy 进 fMP4，hls.js 会报“音频解码器不支持”并中断整条流，导致页面完全无法播放。
    // 因此 E-AC-3 / AC-3 / DTS / TrueHD / Opus / MP3 等一律重新编码为 AAC（见 appendAudioCodecArgs）。
    private static final Set<String> FMP4_COPY_AUDIO_CODECS = Set.of(
            "aac", "mp4a"
    );

    /** 源片真实尺寸与编码 */
    private static final class VideoDimension {
        final int width;
        final int height;
        final String codecName;

        private VideoDimension(int width, int height, String codecName) {
            this.width = width;
            this.height = height;
            this.codecName = codecName;
        }

        @Override
        public String toString() {
            return width + "x" + height + "(" + (codecName == null ? "?" : codecName) + ")";
        }
    }

    /** 可直接 copy 进 fMP4/HLS 且浏览器普遍支持的视频编码 */
    private static final Set<String> BROWSER_SAFE_COPY_VIDEO_CODECS = Set.of("h264", "avc");

    private static final class AudioStreamInfo {
        final int index;
        final String codecName;
        final int channels;

        private AudioStreamInfo(int index, String codecName, int channels) {
            this.index = index;
            this.codecName = codecName;
            this.channels = channels;
        }
    }

    private static final class AbrVariant {
        private final int height;
        /** 该档位的标准宽度（16:9 基准）。判据用宽度，避免超宽银幕影片被误判降档 */
        private final int width;
        private final String name;
        private final String videoBitrate;
        private final String maxRate;
        private final String bufSize;
        private final boolean copyFromSource;

        private AbrVariant(int height, int width, String name, String videoBitrate, String maxRate, String bufSize) {
            this(height, width, name, videoBitrate, maxRate, bufSize, false);
        }

        private AbrVariant(int height, int width, String name, String videoBitrate, String maxRate, String bufSize, boolean copyFromSource) {
            this.height = height;
            this.width = width;
            this.name = name;
            this.videoBitrate = videoBitrate;
            this.maxRate = maxRate;
            this.bufSize = bufSize;
            this.copyFromSource = copyFromSource;
        }

        private AbrVariant asCopyFromSource() {
            return new AbrVariant(this.height, this.width, this.name, this.videoBitrate, this.maxRate, this.bufSize, true);
        }

        /** 生成指定高度的同档位变体（用于按源片高度 clamp，避免 upscale） */
        private AbrVariant withHeight(int newHeight) {
            if (newHeight == this.height) {
                return this;
            }
            return new AbrVariant(newHeight, this.width, this.name, this.videoBitrate, this.maxRate, this.bufSize, this.copyFromSource);
        }
    }

    private static final List<AbrVariant> DEFAULT_ABR_VARIANTS = List.of(
            new AbrVariant(2160, 3840, "2160p", "12000k", "12840k", "18000k"),
            new AbrVariant(1080, 1920, "1080p", "5000k", "5350k", "7500k"),
            new AbrVariant(720, 1280, "720p", "2800k", "2996k", "4200k"),
            new AbrVariant(360, 640, "360p", "800k", "856k", "1200k")
    );

    // 视频切片文件路径
    @Value("${video.slice-movie-folder}")
    private String videoSliceMovieFolder;
    // 存储转码视频的文件夹
    @Value("${video.movie-folder}")
    private String videoMovieFolder;
    // 上传分片的本地临时目录
    @Value("${video.temp-folder}")
    private String videoTempFolder;
    // 本地媒体根目录，最终原片落盘位置
    @Value("${video.media-root:D:/}")
    private String videoMediaRoot;
    // 存储转码视频的文件夹
    @Value("${ffmpeg.ffmpeg-exe}")
    private String ffmpegExePath;
    // 存储转码视频的文件夹
    @Value("${ffmpeg.ffprobe-exe}")
    private String ffprobeExePath;
    // 切片时长
    @Value("${ffmpeg.movie-slice-duration}")
    private int sliceDuration;
    // 缩略图（拖动预览雪碧图）配置
    @Value("${ffmpeg.thumbnail-enabled:false}")
    private boolean thumbnailEnabled;
    @Value("${ffmpeg.thumbnail-interval:5}")
    private int thumbnailInterval;
    @Value("${ffmpeg.thumbnail-width:160}")
    private int thumbnailWidth;
    @Value("${ffmpeg.thumbnail-height:90}")
    private int thumbnailHeight;
    @Value("${ffmpeg.thumbnail-cols:10}")
    private int thumbnailCols;
    @Value("${ffmpeg.thumbnail-rows:10}")
    private int thumbnailRows;
    @Value("${ffmpeg.thread-count:0}")
    private int ffmpegThreadCount;
    @Value("${ffmpeg.audio-prefer-keyword:}")
    private String ffmpegAudioPreferKeyword;
    @Value("${ffmpeg.use-minio-input-url:true}")
    private boolean useMinioInputUrl;
    @Value("${ffmpeg.minio-input-url-expire-seconds:86400}")
    private int minioInputUrlExpireSeconds;
    @Value("${ffmpeg.abr-enabled:true}")
    private boolean abrEnabled;
    @Value("${ffmpeg.abr-heights:2160,1080,720,360}")
    private String abrHeights;
    @Value("${ffmpeg.abr-top-rung-copy-if-source:true}")
    private boolean abrTopRungCopyIfSource;
    @Value("${ffmpeg.ffprobe-timeout-seconds:60}")
    private int ffprobeTimeoutSeconds;
    @Value("${ffmpeg.ffprobe-timeout-seconds-url:45}")
    private int ffprobeTimeoutSecondsUrl;
    @Value("${ffmpeg.ffprobe-timeout-seconds-local:180}")
    private int ffprobeTimeoutSecondsLocal;

    private final MinioUtils minioUtils;
    private final MinioConfig minioConfig;
    private final TranscodeProgressService transcodeProgressService;
    private final RedisCacheUtil redisCacheUtil;
    private final StringRedisTemplate stringRedisTemplate;

    // 播放热路径缓存 key 前缀，必须与 UserMediaPlaybackController 保持一致：
    // 转码完成后必须失效这些缓存，否则播放端会一直读到转码前的旧 playlist（如残缺的 50 段）。
    private static final String CACHE_MASTER_RAW = "playback:master:raw:";
    private static final String CACHE_PL_FULL = "playback:pl:full:";
    private static final String CACHE_PL_PREVIEW = "playback:pl:preview:";
    private static final String CACHE_THUMBS_VTT = "playback:thumbs:vtt:";

    private static final ConcurrentMap<String, Process> RUNNING_PROCESS_MAP = new ConcurrentHashMap<>();
    private static final ConcurrentMap<String, Integer> LAST_FFMPEG_EXIT_CODE_MAP = new ConcurrentHashMap<>();

    /** 播放缓存延迟二次清理调度器（守护线程，避免阻塞 JVM 退出） */
    private static final java.util.concurrent.ScheduledExecutorService CACHE_EVICT_SCHEDULER =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "playback-cache-evictor");
                t.setDaemon(true);
                return t;
            });

    public FileOperationUtils(
            MinioUtils minioUtils,
            MinioConfig minioConfig,
            TranscodeProgressService transcodeProgressService,
            RedisCacheUtil redisCacheUtil,
            StringRedisTemplate stringRedisTemplate
    ) {
        this.minioUtils = minioUtils;
        this.minioConfig = minioConfig;
        this.transcodeProgressService = transcodeProgressService;
        this.redisCacheUtil = redisCacheUtil;
        this.stringRedisTemplate = stringRedisTemplate;
    }

    /**
     * 转码产物更新后，失效该影片在播放链路上的所有 Redis 缓存。
     * <p>
     * 背景：播放接口对 master / 各变体 playlist / 缩略图 VTT 做了 1~2 小时的 Redis 缓存。
     * 若转码完成后不清缓存，播放端会持续命中转码前缓存下来的旧索引
     * （典型故障：MinIO 已更新为完整 1294 段，但缓存里仍是残缺的 50 段，导致影片看起来“播不了/只播几分钟”）。
     */
    public void evictPlaybackCache(String movieMd5) {
        if (movieMd5 == null || movieMd5.isEmpty() || stringRedisTemplate == null) {
            return;
        }
        int removed = 0;
        // 精确 key：master 与缩略图索引
        for (String exact : new String[]{CACHE_MASTER_RAW + movieMd5, CACHE_THUMBS_VTT + movieMd5}) {
            try {
                Boolean del = stringRedisTemplate.delete(exact);
                if (Boolean.TRUE.equals(del)) removed++;
            } catch (Exception e) {
                log.warn("失效播放缓存失败 | key={} | {}", exact, e.getMessage());
            }
        }
        // 通配 key：各变体 playlist（完整/试看两种维度，按 chunk 分 key）
        String[] patterns = {
                CACHE_PL_FULL + movieMd5 + ":*",
                CACHE_PL_PREVIEW + movieMd5 + ":*"
        };
        for (String pattern : patterns) {
            try {
                java.util.Set<String> keys = stringRedisTemplate.keys(pattern);
                if (keys != null && !keys.isEmpty()) {
                    Long cnt = stringRedisTemplate.delete(keys);
                    removed += (cnt == null ? 0 : cnt.intValue());
                }
            } catch (Exception e) {
                log.warn("失效播放缓存失败 | pattern={} | {}", pattern, e.getMessage());
            }
        }
        log.info("{} 已失效播放缓存 | movieMd5={} | 清除key数={}", LogTagConstants.TRANSCODE, movieMd5, removed);
    }

    /**
     * 上传完成后延时再清一次播放缓存。
     * <p>
     * 原因：转码收尾阶段（缩略图生成、字幕同步、状态回写）与播放请求存在并发，
     * 可能在缓存刚被清除后、新产物尚未全部就绪时又被旧内容回填。
     * 这里做一次延迟二次清理，确保最终一致。
     */
    private void scheduleDelayedCacheEviction(String movieMd5) {
        CACHE_EVICT_SCHEDULER.schedule(() -> {
            try {
                evictPlaybackCache(movieMd5);
            } catch (Exception e) {
                log.warn("延迟失效播放缓存失败 | movieMd5={} | {}", movieMd5, e.getMessage());
            }
        }, 30, TimeUnit.SECONDS);
    }

    // 保存切片到本地临时目录
    public boolean saveChunkToTempDir(String movieMd5, int shardIndex, MultipartFile file) {
        try {
            Path chunkDir = Paths.get(videoTempFolder, movieMd5);
            Files.createDirectories(chunkDir);
            Path target = chunkDir.resolve(String.valueOf(shardIndex));
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (Exception e) {
            log.error("保存上传分片到本地临时目录失败|movieMd5:{}|shardIndex:{}|原因:{}",
                    movieMd5, shardIndex, e.getMessage(), e);
            return false;
        }
    }

    /**
     * 断点续传：根据本地临时目录中已经存在的分片序号，计算下一个应该上传的分片序号。
     */
    public int getNextShardIndex(String movieMd5) {
        try {
            Path chunkDir = Paths.get(videoTempFolder, movieMd5);
            if (!Files.exists(chunkDir)) {
                return 0;
            }
            try (Stream<Path> files = Files.list(chunkDir)) {
                return files.map(path -> path.getFileName().toString())
                        .filter(name -> name.matches("\\d+"))
                        .mapToInt(Integer::parseInt)
                        .max()
                        .orElse(-1) + 1;
            }
        } catch (Exception e) {
            log.warn("扫描本地上传分片目录失败，按第 0 片重新上传|movieMd5:{}|原因:{}",
                    movieMd5, e.getMessage());
            return 0;
        }
    }

    // 合并本地分片为最终原片
    public boolean composeFile(String movieMd5, String fileName, int totalIndex) {
        try {
            Path chunkDir = Paths.get(videoTempFolder, movieMd5);
            Path target = Paths.get(videoMediaRoot, fileName);
            Files.createDirectories(target.getParent());
            try (OutputStream out = Files.newOutputStream(target,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING,
                    StandardOpenOption.WRITE)) {
                for (int i = 0; i < totalIndex; i++) {
                    Path chunk = chunkDir.resolve(String.valueOf(i));
                    Files.copy(chunk, out);
                }
            }
            return true;
        } catch (Exception e) {
            log.error("合并本地分片失败|movieMd5:{}|fileName:{}|totalIndex:{}|原因:{}",
                    movieMd5, fileName, totalIndex, e.getMessage(), e);
            return false;
        }
    }

    public void removeSliceFiles(String movieMd5, int totalIndex) {
        try {
            Path chunkDir = Paths.get(videoTempFolder, movieMd5);
            if (Files.exists(chunkDir)) {
                FileUtils.deleteDirectory(chunkDir.toFile());
            }
        } catch (Exception e) {
            log.warn("清理本地上传分片失败|movieMd5:{}|原因:{}", movieMd5, e.getMessage());
        }
    }

    public boolean removeFile(String movieFileName) {
        try {
            Path target = Paths.get(videoMediaRoot, movieFileName);
            return Files.deleteIfExists(target);
        } catch (Exception e) {
            log.error("删除本地原片失败|movieFileName:{}|原因:{}",
                    movieFileName, e.getMessage(), e);
            return false;
        }
    }

    // 保存转换后的视频切片到文件夹
    public boolean saveVideoShardToFileSystem(String movieMd5, MultipartFile file) {
        return minioUtils.uploadFile(minioConfig.getBucketNameSliceMovie(), movieMd5, null, file);
    }

    /**
     * 下载并切片文件
     *
     * @param objectName 对象名称
     */
    public boolean downloadAndSliceFile(String movieMd5, String objectName) throws Exception {
        LAST_FFMPEG_EXIT_CODE_MAP.remove(movieMd5);
         // 直接让ffmpeg从MinIO预签名URL拉源，避免重复下载占用本地磁盘
         if (useMinioInputUrl) {
            String inputUrl = minioUtils.generatePresignedGetObjectUrl(
                    minioConfig.getBucketName(),
                    objectName,
                    minioInputUrlExpireSeconds
            );
            transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 5, "从MinIO直连读取源文件");
            transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 15, "正在执行FFmpeg切片（初始化）");
            boolean slicingSuccessful = sliceFileWithFFmpeg(movieMd5, inputUrl, objectName);
            if (slicingSuccessful) {
                transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 85, "切片完成，上传切片到MinIO");
                if (!uploadSlicesToMinio(movieMd5)) {
                    log.error("{} 切片文件上传至Minio失败: {}", LogTagConstants.TRANSCODE, movieMd5);
                    transcodeProgressService.failed(movieMd5, "上传切片到MinIO失败");
                    return false;
                }
                cleanupSlice(movieMd5);
                transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 99, "清理临时文件完成");
                return true;
            }
            transcodeProgressService.failed(movieMd5, "FFmpeg切片失败");
            return false;
        }

        File downloadedFile = new File(videoMovieFolder, objectName);
        transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 5, "正在下载源文件");

        try (InputStream objectStream = minioUtils.getFileStream(minioConfig.getBucketName(), objectName)) {
            FileUtils.copyInputStreamToFile(objectStream, downloadedFile);
        } catch (Exception e) {
            log.error("文件下载失败|downloadAndSliceFile|参数bucketName:{},objectName:{}", minioConfig.getBucketName(), objectName, e);
            transcodeProgressService.failed(movieMd5, "下载源文件失败");
            return false;
        }

        transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 15, "正在执行FFmpeg切片");
        boolean slicingSuccessful = sliceFileWithFFmpeg(movieMd5, downloadedFile.getAbsolutePath(), objectName);
        if (slicingSuccessful) {
            // 删除原始文件
            if (!downloadedFile.delete()) {
                log.error("文件删除失败，可能是因为文件不存在或没有足够的权限：{}", objectName);
            }

            transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 85, "切片完成，上传切片到MinIO");
            if (!uploadSlicesToMinio(movieMd5)) {
                log.error("{} 切片文件上传至Minio失败: {}", LogTagConstants.TRANSCODE, movieMd5);
                transcodeProgressService.failed(movieMd5, "上传切片到MinIO失败");
                return false;
            }

            cleanupSlice(movieMd5);
            transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 99, "清理临时文件完成");
        } else {
            log.error("文件切片失败，原始文件未被删除: {}", objectName);
            transcodeProgressService.failed(movieMd5, "FFmpeg切片失败");
        }
        return slicingSuccessful;
    }
    private boolean sliceFileWithFFmpeg(String movieMd5, String inputSource, String objectName) throws Exception {
        // 创建movieMd5子目录，如果不存在
        File outputSubDirectory = new File(videoSliceMovieFolder, movieMd5);
        outputSubDirectory.mkdirs();

        // 修改输出目录为movieMd5子目录
        Path outputDirectory = outputSubDirectory.toPath();

        // 准备用于HLS切片的ProcessBuilder
        ProcessBuilder pb = createHlsSegmentationProcessBuilder(movieMd5, inputSource, outputDirectory, sliceDuration);
        log.info("{} {} command | movieMd5={} | cmd={}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, pb.command());
        pb.redirectErrorStream(true);
        Process process = pb.start();
        RUNNING_PROCESS_MAP.put(movieMd5, process);

        Double totalDurationSeconds = getDurationSeconds(inputSource);
        double lastParsedTime = 0D;
        AtomicInteger progressSnapshot = new AtomicInteger(15);
        AtomicLong lastProgressAt = new AtomicLong(System.currentTimeMillis());
        AtomicLong lastOutTimeUs = new AtomicLong(-1L);
        AtomicInteger segmentCount = new AtomicInteger(0);

        Thread heartbeatThread = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted() && process.isAlive()) {
                try {
                    Thread.sleep(10000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
                long idleMs = System.currentTimeMillis() - lastProgressAt.get();
                if (idleMs >= 10000) {
                    int current = Math.max(15, progressSnapshot.get());
                    transcodeProgressService.update(
                            movieMd5,
                            TranscodeTaskStatusEnum.RUNNING,
                            current,
                            "FFmpeg切片初始化/处理中，请稍候..."
                    );
                }
            }
        }, "ffmpeg-progress-heartbeat-" + movieMd5.substring(0, Math.min(8, movieMd5.length())));
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            int beat = 0;
            while ((line = reader.readLine()) != null) {
                beat++;

                String lower = line.toLowerCase();
                if (lower.contains(" error") || lower.startsWith("error") || lower.contains("failed")) {
                    log.error("{} {} error | movieMd5={} | line={}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, line);
                    transcodeProgressService.update(
                            movieMd5,
                            TranscodeTaskStatusEnum.RUNNING,
                            Math.max(15, progressSnapshot.get()),
                            "FFmpeg报告异常行，正在继续处理，详见服务器日志"
                    );
                }

                Integer segIndex = parseSegmentIndex(line);
                if (segIndex != null) {
                    // ts index starts at 0, convert to generated count
                    segmentCount.set(Math.max(segmentCount.get(), segIndex + 1));
                }

                // ffmpeg -progress pipe:1 format: key=value
                Long outTimeUs = parseProgressTimeUs(line);
                if (outTimeUs != null) {
                    // 同一批 out_time_us/out_time_ms/out_time 会重复上报，这里只处理更大的时间点
                    if (outTimeUs <= lastOutTimeUs.get()) {
                        continue;
                    }
                    lastOutTimeUs.set(outTimeUs);
                    try {
                        double curr = outTimeUs / 1_000_000D;
                        lastParsedTime = curr;
                        if (totalDurationSeconds != null && totalDurationSeconds > 0) {
                            int p = Math.min(84, 15 + (int) Math.floor((curr / totalDurationSeconds) * 69));
                            progressSnapshot.set(Math.max(progressSnapshot.get(), p));
                            lastProgressAt.set(System.currentTimeMillis());
                            double eta = Math.max(0D, totalDurationSeconds - curr);
                            transcodeProgressService.updateWithMetrics(
                                    movieMd5,
                                    TranscodeTaskStatusEnum.RUNNING,
                                    progressSnapshot.get(),
                                    String.format("FFmpeg切片处理中 %.1f/%.1f 秒，已切 %d 个分片", curr, totalDurationSeconds, segmentCount.get()),
                                    curr,
                                    totalDurationSeconds,
                                    eta
                            );
                        } else {
                            // 总时长仍未知（探测与估算均失败）时的兜底：缓慢爬升，避免瞬间卡死在 84%
                            int p = Math.min(82, 15 + (int) Math.floor(curr / 300D));
                            progressSnapshot.set(Math.max(progressSnapshot.get(), p));
                            lastProgressAt.set(System.currentTimeMillis());
                            transcodeProgressService.updateWithMetrics(
                                    movieMd5,
                                    TranscodeTaskStatusEnum.RUNNING,
                                    progressSnapshot.get(),
                                    String.format("FFmpeg切片处理中（总时长未知，进度为估算）%.1f 秒，已切 %d 个分片", curr, segmentCount.get()),
                                    curr,
                                    null,
                                    null
                            );
                        }
                    } catch (Exception ignore) {
                        // ignore parse errors from occasional unexpected output
                    }
                    continue;
                }

                if (line.startsWith("progress=") && line.endsWith("end")) {
                    break;
                }

                if (beat % 120 == 0) {
                    int p = Math.min(84, 15 + beat / 120);
                    progressSnapshot.set(Math.max(progressSnapshot.get(), p));
                    lastProgressAt.set(System.currentTimeMillis());
                    transcodeProgressService.update(
                            movieMd5,
                            TranscodeTaskStatusEnum.RUNNING,
                            progressSnapshot.get(),
                            "FFmpeg切片处理中（已处理约 " + (int) lastParsedTime + " 秒，已切 " + segmentCount.get() + " 个分片）"
                    );
                }
                log.info("{} {} output: {}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, line);
            }
        } catch (IOException e) {
            log.error("{} {} 读取输出异常: {}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, e.getMessage());
        } finally {
            heartbeatThread.interrupt();
        }

        process.waitFor();
        int exitValue = process.exitValue();
        LAST_FFMPEG_EXIT_CODE_MAP.put(movieMd5, exitValue);
        RUNNING_PROCESS_MAP.remove(movieMd5);
        if (exitValue != 0) {
             log.error("{} {} 执行失败，退出码: {}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, exitValue);
            log.error("{} {} 失败命令 | movieMd5={} | cmd={}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, pb.command());
             return false;
         }
        // 生成缩略图（类腾讯视频拖动预览），失败不影响转码主流程
        try {
            generateThumbnails(movieMd5, inputSource, objectName, outputDirectory, totalDurationSeconds);
        } catch (Exception ig) {
            log.warn("{} {} 缩略图生成异常，跳过 | movieMd5={} | {}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, ig.getMessage());
        }
        transcodeProgressService.updateWithMetrics(
                movieMd5,
                TranscodeTaskStatusEnum.RUNNING,
                82,
                "FFmpeg切片完成",
                totalDurationSeconds,
                totalDurationSeconds,
                0D
        );
        return true;
    }

    /**
     * 生成缩略图雪碧图（sprite）与 WebVTT 索引，用于播放器拖动预览（类腾讯视频）。
     * 输出到切片输出目录根（sprite_*.jpg + thumbnails.vtt），随切片一并上传 MinIO。
     * 该步骤为尽力而为：任何异常仅记录日志，不影响转码主流程。
     */
    private void generateThumbnails(String movieMd5, String inputSource, String objectName, Path outputDirectory, Double durationSeconds) {
        if (!thumbnailEnabled || thumbnailInterval <= 0 || thumbnailWidth <= 0 || thumbnailHeight <= 0
                || thumbnailCols <= 0 || thumbnailRows <= 0 || durationSeconds == null || durationSeconds <= 0) {
            return;
        }
        int totalThumbs = (int) Math.floor(durationSeconds / thumbnailInterval);
        if (totalThumbs <= 0) {
            return;
        }
        int perSheet = thumbnailCols * thumbnailRows;
        int sheetCount = (int) Math.ceil((double) totalThumbs / perSheet);
        log.info("{} {} 开始生成缩略图 | movieMd5={} | 总数={} 每页={} 页数={}",
                LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, totalThumbs, perSheet, sheetCount);

        // 主转码耗时可能远超初始预签名 URL 有效期，抽帧前重新签发一个有效期更长的 URL，避免 403
        String actualInput = resolveThumbnailInputSource(movieMd5, inputSource, objectName, durationSeconds);

        List<String> cmd = new ArrayList<>();
        cmd.add(ffmpegExePath);
        cmd.add("-y");
        cmd.add("-hide_banner");
        cmd.add("-i");
        cmd.add(actualInput);
        cmd.add("-vf");
        cmd.add(String.format("fps=1/%d,scale=%d:%d,tile=%dx%d",
                thumbnailInterval, thumbnailWidth, thumbnailHeight, thumbnailCols, thumbnailRows));
        cmd.add("-vsync");
        cmd.add("vfr");
        cmd.add("-f");
        cmd.add("image2");
        cmd.add(outputDirectory.resolve("sprite_%03d.jpg").toString());

        try {
            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.debug("{} {} thumbnail | movieMd5={} | {}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, line);
                }
            }
            int code = p.waitFor();
            if (code != 0) {
                log.warn("{} {} 缩略图生成失败(退出码={})，跳过 | movieMd5={}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, code, movieMd5);
                return;
            }

            StringBuilder vtt = new StringBuilder();
            vtt.append("WEBVTT\n\n");
            for (int i = 0; i < totalThumbs; i++) {
                double start = i * thumbnailInterval;
                double end = Math.min(durationSeconds, (i + 1) * thumbnailInterval);
                int sheet = i / perSheet;
                int within = i % perSheet;
                int x = (within % thumbnailCols) * thumbnailWidth;
                int y = (within / thumbnailCols) * thumbnailHeight;
                String image = "sprite_" + String.format("%03d", sheet) + ".jpg";
                vtt.append(formatVttTime(start)).append(" --> ").append(formatVttTime(end)).append("\n");
                vtt.append(image).append("#xywh=").append(x).append(",").append(y)
                        .append(",").append(thumbnailWidth).append(",").append(thumbnailHeight).append("\n\n");
            }
            Files.write(outputDirectory.resolve("thumbnails.vtt"), vtt.toString().getBytes(StandardCharsets.UTF_8));
            log.info("{} {} 缩略图生成完成 | movieMd5={} | sheets={} thumbs={}",
                    LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, sheetCount, totalThumbs);
        } catch (Exception e) {
            log.warn("{} {} 缩略图生成异常，跳过 | movieMd5={} | {}", LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, e.getMessage());
        }
    }

    /**
     * 解析抽帧输入源：若启用 MinIO 直连且输入为预签名 URL（初始 URL 可能因主转码耗时被用尽而过期），
     * 则重新签发一个有效期更长的预签名 URL，避免 ffmpeg 抽帧时 403。
     * 本地文件输入或重签失败时回退使用原始输入源。
     */
    private String resolveThumbnailInputSource(String movieMd5, String inputSource, String objectName, Double durationSeconds) {
        if (useMinioInputUrl && objectName != null && !objectName.isBlank()
                && inputSource != null && (inputSource.startsWith("http://") || inputSource.startsWith("https://"))) {
            try {
                int expiry = Math.max(3600, (int) Math.ceil((durationSeconds != null ? durationSeconds : 0) + 600));
                String fresh = minioUtils.generatePresignedGetObjectUrl(minioConfig.getBucketName(), objectName, expiry);
                log.info("{} {} 缩略图源重新签发URL成功 | movieMd5={} | 有效期={}s",
                        LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, expiry);
                return fresh;
            } catch (Exception e) {
                log.warn("{} {} 缩略图源重新签发URL失败，回退原始输入 | movieMd5={} | {}",
                        LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, e.getMessage());
            }
        }
        return inputSource;
    }

    private static String formatVttTime(double seconds) {
        int total = (int) Math.floor(seconds);
        int mm = total / 60;
        int ss = total % 60;
        int ms = (int) Math.round((seconds - total) * 1000);
        if (ms >= 1000) {
            ms -= 1000;
            ss += 1;
            if (ss >= 60) { ss -= 60; mm += 1; }
        }
        return String.format("%02d:%02d.%03d", mm, ss, ms);
    }

    public InputStream getThumbnailVtt(String movieMd5) {
        return minioUtils.getFileStream(minioConfig.getBucketNameSliceMovie(), movieMd5 + "/thumbnails.vtt");
    }

    public InputStream getThumbnailSprite(String movieMd5, String sheet) {
        return minioUtils.getFileStream(minioConfig.getBucketNameSliceMovie(), movieMd5 + "/sprite_" + sheet + ".jpg");
    }

    /**
     * 创建一个ProcessBuilder用于HLS（HTTP Live Streaming）视频分段处理。
     * <p>
     * 该方法配置了一个ProcessBuilder，用于使用FFmpeg将输入视频文件切割成较小的片段（分片），并生成一个m3u8索引文件，
     * 以便于在Web上进行流式传输。
     * </p>
     *
     * @param inputSource 输入视频文件，FFmpeg将对此文件进行分段处理。
     * @param outputDirectory 分段视频和m3u8索引文件的输出目录。
     * @param sliceDuration 每个视频分片的持续时间（单位：秒）。
     * @return 配置好的ProcessBuilder实例，可用于执行HLS分段任务。
     */
    private ProcessBuilder createHlsSegmentationProcessBuilder(String movieMd5, String inputSource, Path outputDirectory, long sliceDuration) {
         List<String> command = new ArrayList<>();
         command.add(ffmpegExePath);
         command.add("-y");
         command.add("-hide_banner");
         command.add("-progress");
         command.add("pipe:1");
         command.add("-nostats");
         command.add("-i");
         command.add(inputSource);

         VideoDimension sourceDimension = getVideoDimension(inputSource);
         List<AbrVariant> variants = resolveAbrVariants(sourceDimension);
         log.info("{} {} 分辨率检测 | movieMd5={} | 源片尺寸={} | 变体列表={} | 输入源={}",
                 LogTagConstants.TRANSCODE, LogTagConstants.FFMPEG, movieMd5, sourceDimension,
                 variants.stream().map(v -> v.name + "(" + v.height + "p)").collect(Collectors.joining(",")),
                 inputSource.length() > 80 ? inputSource.substring(0, 80) + "..." : inputSource);
         boolean enableAbr = abrEnabled && variants.size() > 1;
         List<String> audioLangs = getAudioStreamLanguages(inputSource);
         int audioStreamCount = audioLangs.size();
         // 多音轨：把视频与音轨解耦，生成独立的音频播放列表（EXT-X-MEDIA），
         // 由前端播放器（hls.js 等）自由切换音轨。
         boolean multiAudio = audioStreamCount > 1;
         if (multiAudio) {
             return createMultiAudioHlsBuilder(movieMd5, inputSource, outputDirectory, sliceDuration, audioStreamCount, audioLangs);
         }
         Integer preferredAudioStream = selectPreferredAudioStream(inputSource, audioStreamCount, resolveAudioKeyword(movieMd5));
         boolean hasAudio = preferredAudioStream != null;
         // 探测每条音轨的编码与声道数，用于决定是否可原样 copy（保留 5.1/杜比全景声）
         List<AudioStreamInfo> audioInfos = hasAudio ? probeAudioStreamInfos(inputSource) : List.of();
         // Internal subtitles are extracted as standalone files; HLS package keeps video+audio only.

         if (!enableAbr) {
             command.add("-map");
             command.add("0:v:0");
             if (hasAudio) {
                 command.add("-map");
                 command.add("0:a:" + preferredAudioStream + "?");
             }
             command.add("-c:v");
             command.add("libx264");
             command.add("-pix_fmt");
             command.add("yuv420p");
             command.add("-preset");
             command.add("veryfast");
             if (ffmpegThreadCount > 0) {
                 command.add("-threads");
                 command.add(String.valueOf(ffmpegThreadCount));
             }
             command.add("-sc_threshold");
             command.add("0");
             command.add("-force_key_frames");
             command.add("expr:gte(t,n_forced*" + Math.min(2L, Math.max(1L, sliceDuration)) + ")");
             if (hasAudio) {
                 AudioStreamInfo singleAudio = findAudioInfo(audioInfos, preferredAudioStream);
                 appendAudioCodecArgs(command, "", singleAudio);
             }
             command.add("-hls_time");
             command.add(String.valueOf(sliceDuration));
             command.add("-hls_list_size");
             command.add("0");
             command.add("-hls_playlist_type");
             command.add("vod");
             command.add("-hls_flags");
             command.add("independent_segments");
             command.add("-hls_segment_type");
             command.add("fmp4");
             command.add("-hls_segment_filename");
             command.add(outputDirectory.resolve("%05d.m4s").toString());
             command.add(outputDirectory.resolve(MASTER_PLAYLIST_NAME).toString());
         } else {
             // If top rung equals source resolution, optionally keep source video and slice directly.
             List<AbrVariant> adjusted = maybeEnableTopRungCopy(variants, sourceDimension);
             boolean topCopy = !adjusted.isEmpty() && adjusted.get(0).copyFromSource;

             List<Integer> encodedVariantIndexes = IntStream.range(0, adjusted.size())
                     .filter(i -> !(topCopy && i == 0))
                     .boxed()
                     .toList();

             if (!encodedVariantIndexes.isEmpty()) {
                 StringBuilder filterComplex = new StringBuilder("[0:v:0]split=")
                         .append(encodedVariantIndexes.size());
                 for (Integer idx : encodedVariantIndexes) {
                     filterComplex.append("[sv").append(idx).append("]");
                 }
                 filterComplex.append(";");
                 for (int p = 0; p < encodedVariantIndexes.size(); p++) {
                     Integer idx = encodedVariantIndexes.get(p);
                     AbrVariant v = adjusted.get(idx);
                     filterComplex
                             .append("[sv").append(idx).append("]")
                             .append("scale=w=-2:h=").append(v.height)
                             .append("[v").append(idx).append("out]");
                     if (p < encodedVariantIndexes.size() - 1) {
                         filterComplex.append(";");
                     }
                 }
                 command.add("-filter_complex");
                 command.add(filterComplex.toString());
             }

             List<Integer> outputVariantOrder = new ArrayList<>();
             if (topCopy) {
                 command.add("-map");
                 command.add("0:v:0");
                 outputVariantOrder.add(0);
             }
             for (Integer idx : encodedVariantIndexes) {
                 command.add("-map");
                 command.add("[v" + idx + "out]");
                 outputVariantOrder.add(idx);
             }
             List<Integer> audioOutPos = new ArrayList<>();
             if (hasAudio) {
                 for (int i = 0; i < outputVariantOrder.size(); i++) {
                     command.add("-map");
                     command.add("0:a:" + preferredAudioStream + "?");
                     audioOutPos.add(i);
                 }
             }
              for (int outPos = 0; outPos < outputVariantOrder.size(); outPos++) {
                 AbrVariant v = adjusted.get(outputVariantOrder.get(outPos));
                 if (v.copyFromSource) {
                     command.add("-c:v:" + outPos);
                     command.add("copy");
                     continue;
                 }
                 command.add("-c:v:" + outPos);
                 command.add("libx264");
                 command.add("-pix_fmt:v:" + outPos);
                 command.add("yuv420p");
                 command.add("-preset:v:" + outPos);
                 command.add("veryfast");
                 command.add("-sc_threshold:v:" + outPos);
                 command.add("0");
                 command.add("-g:v:" + outPos);
                 command.add(String.valueOf(Math.max(24, Math.min(2L, Math.max(1L, sliceDuration)) * 24)));
                 command.add("-keyint_min:v:" + outPos);
                 command.add(String.valueOf(Math.max(24, Math.min(2L, Math.max(1L, sliceDuration)) * 24)));
                 command.add("-force_key_frames:v:" + outPos);
                 command.add("expr:gte(t,n_forced*" + Math.min(2L, Math.max(1L, sliceDuration)) + ")");
                 command.add("-b:v:" + outPos);
                 command.add(v.videoBitrate);
                 command.add("-maxrate:v:" + outPos);
                 command.add(v.maxRate);
                 command.add("-bufsize:v:" + outPos);
                 command.add(v.bufSize);
             }
             if (hasAudio) {
                 AudioStreamInfo mainAudio = findAudioInfo(audioInfos, preferredAudioStream);
                 for (int i = 0; i < audioOutPos.size(); i++) {
                     appendAudioCodecArgs(command, String.valueOf(i), mainAudio);
                 }
             }

              command.add("-f");
              command.add("hls");
              command.add("-hls_time");
              command.add(String.valueOf(sliceDuration));
              command.add("-hls_list_size");
              command.add("0");
              command.add("-hls_playlist_type");
              command.add("vod");
              command.add("-hls_flags");
              command.add("independent_segments");
              command.add("-hls_segment_type");
              command.add("fmp4");
              command.add("-master_pl_name");
              command.add(MASTER_PLAYLIST_NAME);
              command.add("-hls_segment_filename");
              command.add(outputDirectory.resolve("%v_%05d.m4s").toString());
              // 显式固定 init 段命名（默认即 init_%v.mp4），%v 解析为 var_stream_map 中的 name，
              // 产出 init_2160p.mp4 / init_1080p.mp4 等；isSliceComplete 据此校验，避免误判“缺 init”。
              command.add("-init_seg_name");
              command.add("init_%v.mp4");

              List<String> varMapEntries = new ArrayList<>();
              for (int i = 0; i < outputVariantOrder.size(); i++) {
                  AbrVariant v = adjusted.get(outputVariantOrder.get(i));
                  if (hasAudio) {
                     varMapEntries.add("v:" + i + ",a:" + i + ",name:" + v.name);
                  } else {
                     varMapEntries.add("v:" + i + ",name:" + v.name);
                  }
              }
              String varMap = String.join(" ", varMapEntries);
              command.add("-var_stream_map");
              command.add(varMap);
              command.add(outputDirectory.resolve("%v.m3u8").toString());
         }

        ProcessBuilder pb = new ProcessBuilder(command);
        // 将 ffmpeg 工作目录设为切片输出目录，确保 fMP4 的 init/分片/playlist 等相对路径产物
        // 全部落到切片目录、随 uploadSlicesToMinio 一并上传。init 段实际命名为 init_<变体名>.mp4
        // （由 -init_seg_name 决定），isSliceComplete 已按变体名探测，不再写死 init.mp4。
        pb.directory(outputDirectory.toFile());
        log.trace("构造FFmpeg命令详情: {}", pb.command());
        return pb;
    }

    /**
     * 构造多音轨 HLS 转码命令：视频变体只含画面，每条音轨单独生成一个音频播放列表，
     * 通过 ffmpeg hls muxer 的 agroup 在主播放列表中以 EXT-X-MEDIA:TYPE=AUDIO 关联，
     * 播放器可无缝切换音轨。
     */
    private ProcessBuilder createMultiAudioHlsBuilder(String movieMd5, String inputSource, Path outputDirectory,
                                                      long sliceDuration, int audioStreamCount, List<String> audioLangs) {
        List<String> command = new ArrayList<>();
        command.add(ffmpegExePath);
        command.add("-y");
        command.add("-hide_banner");
        command.add("-progress");
        command.add("pipe:1");
        command.add("-nostats");
        command.add("-i");
        command.add(inputSource);

        VideoDimension sourceDimension = getVideoDimension(inputSource);
        // 多音轨下强制重新编码所有视频变体，保证关键帧与独立音频分片对齐
        List<AbrVariant> adjusted = resolveAbrVariants(sourceDimension);
        List<Integer> encodedVariantIndexes = IntStream.range(0, adjusted.size()).boxed().toList();

        StringBuilder filterComplex = new StringBuilder("[0:v:0]split=").append(encodedVariantIndexes.size());
        for (Integer idx : encodedVariantIndexes) {
            filterComplex.append("[sv").append(idx).append("]");
        }
        filterComplex.append(";");
        for (int p = 0; p < encodedVariantIndexes.size(); p++) {
            Integer idx = encodedVariantIndexes.get(p);
            AbrVariant v = adjusted.get(idx);
            filterComplex.append("[sv").append(idx).append("]")
                    .append("scale=w=-2:h=").append(v.height)
                    .append("[v").append(idx).append("out]");
            if (p < encodedVariantIndexes.size() - 1) {
                filterComplex.append(";");
            }
        }
        // 限制滤镜线程数，避免 split/scale 吃满所有核心（多音轨分支此前缺失，导致 CPU 拉满）
        if (ffmpegThreadCount > 0) {
            command.add("-filter_complex_threads");
            command.add(String.valueOf(ffmpegThreadCount));
        }
        command.add("-filter_complex");
        command.add(filterComplex.toString());

        List<Integer> outputVariantOrder = new ArrayList<>();
        for (Integer idx : encodedVariantIndexes) {
            command.add("-map");
            command.add("[v" + idx + "out]");
            outputVariantOrder.add(idx);
        }
        for (int outPos = 0; outPos < outputVariantOrder.size(); outPos++) {
            AbrVariant v = adjusted.get(outputVariantOrder.get(outPos));
            command.add("-c:v:" + outPos);
            command.add("libx264");
            command.add("-pix_fmt:v:" + outPos);
            command.add("yuv420p");
            command.add("-preset:v:" + outPos);
            command.add("veryfast");
            command.add("-sc_threshold:v:" + outPos);
            command.add("0");
            command.add("-g:v:" + outPos);
            command.add(String.valueOf(Math.max(24, Math.min(2L, Math.max(1L, sliceDuration)) * 24)));
            command.add("-keyint_min:v:" + outPos);
            command.add(String.valueOf(Math.max(24, Math.min(2L, Math.max(1L, sliceDuration)) * 24)));
            command.add("-force_key_frames:v:" + outPos);
            command.add("expr:gte(t,n_forced*" + Math.min(2L, Math.max(1L, sliceDuration)) + ")");
            command.add("-b:v:" + outPos);
            command.add(v.videoBitrate);
            command.add("-maxrate:v:" + outPos);
            command.add(v.maxRate);
            command.add("-bufsize:v:" + outPos);
            command.add(v.bufSize);
        }

        Integer preferred = selectPreferredAudioStream(inputSource, audioStreamCount, resolveAudioKeyword(movieMd5));
        int defaultAudio = (preferred != null && preferred >= 0 && preferred < audioStreamCount) ? preferred : 0;

        for (int a = 0; a < audioStreamCount; a++) {
            command.add("-map");
            command.add("0:a:" + a);
        }
        List<AudioStreamInfo> audioInfos = probeAudioStreamInfos(inputSource);
        for (int a = 0; a < audioStreamCount; a++) {
            AudioStreamInfo info = findAudioInfo(audioInfos, a);
            appendAudioCodecArgs(command, String.valueOf(a), info);
        }

        // 限制编码线程数（多音轨分支此前缺失 -threads，ffmpeg 默认用满所有核心）
        if (ffmpegThreadCount > 0) {
            command.add("-threads");
            command.add(String.valueOf(ffmpegThreadCount));
        }
        command.add("-f");
        command.add("hls");
        command.add("-hls_time");
        command.add(String.valueOf(sliceDuration));
        command.add("-hls_list_size");
        command.add("0");
        command.add("-hls_playlist_type");
        command.add("vod");
        command.add("-hls_flags");
        command.add("independent_segments");
        command.add("-hls_segment_type");
        command.add("fmp4");
        command.add("-master_pl_name");
        command.add(MASTER_PLAYLIST_NAME);
        command.add("-hls_segment_filename");
        command.add(outputDirectory.resolve("%v_%05d.m4s").toString());
        // 显式固定 init 段命名（默认即 init_%v.mp4），%v 解析为 var_stream_map 中的 name，
        // 产出 init_2160p.mp4 / init_audio0.mp4 等；isSliceComplete 据此校验。
        command.add("-init_seg_name");
        command.add("init_%v.mp4");

        List<String> varMap = new ArrayList<>();
        for (int i = 0; i < outputVariantOrder.size(); i++) {
            AbrVariant v = adjusted.get(outputVariantOrder.get(i));
            varMap.add("v:" + i + ",agroup:audio,name:" + v.name);
        }
        for (int a = 0; a < audioStreamCount; a++) {
            String raw = (a < audioLangs.size() && audioLangs.get(a) != null) ? audioLangs.get(a) : "und";
            String langAttr = sanitizeLang(raw);
            String def = (a == defaultAudio) ? "default:YES" : "default:NO";
            // 文件名使用 ASCII 安全命名（audio0/audio1...），语言信息放到 LANGUAGE 属性，
            // 由前端根据 LANGUAGE 映射为可读名称显示。
            varMap.add("a:" + a + ",agroup:audio,language:" + langAttr + "," + def + ",name:audio" + a);
        }
        command.add("-var_stream_map");
        command.add(String.join(" ", varMap));
        command.add(outputDirectory.resolve("%v.m3u8").toString());

        ProcessBuilder pb = new ProcessBuilder(command);
        // 同 createHlsBuilder：设置工作目录，确保 init/分片/playlist 落到切片目录被一并上传。
        pb.directory(outputDirectory.toFile());
        log.trace("构造多音轨FFmpeg命令: {}", pb.command());
        return pb;
    }

    private String sanitizeLang(String raw) {
        if (raw == null || raw.isBlank()) {
            return "und";
        }
        String s = raw.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return s.isBlank() ? "und" : s;
    }

    /**
     * 探测输入文件中每条音轨的编码与声道数（仅需读取文件头，70GB 大文件也很快）。
     */
    private List<AudioStreamInfo> probeAudioStreamInfos(String inputSource) {
        ProcessBuilder pb = new ProcessBuilder(
                ffprobeExePath, "-v", "error",
                "-select_streams", "a",
                "-show_entries", "stream=index,codec_name,channels",
                "-of", "csv=p=0",
                inputSource);
        try {
            Process p = pb.start();
            boolean done = p.waitFor(45, TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                return List.of();
            }
            if (p.exitValue() != 0) {
                return List.of();
            }
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            List<AudioStreamInfo> list = new ArrayList<>();
            for (String raw : out.split("\\R")) {
                String line = raw.trim();
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split(",", -1);
                if (parts.length < 3) {
                    continue;
                }
                try {
                    int idx = Integer.parseInt(parts[0].trim());
                    String codec = parts[1].trim().toLowerCase(Locale.ROOT);
                    int ch = Integer.parseInt(parts[2].trim());
                    list.add(new AudioStreamInfo(idx, codec, ch));
                } catch (Exception ignore) {
                    // 跳过格式异常的行
                }
            }
            return list;
        } catch (Exception e) {
            return List.of();
        }
    }

    private AudioStreamInfo findAudioInfo(List<AudioStreamInfo> infos, Integer streamIndex) {
        if (infos == null || infos.isEmpty() || streamIndex == null) {
            return null;
        }
        for (AudioStreamInfo info : infos) {
            if (info.index == streamIndex) {
                return info;
            }
        }
        return null;
    }

    /**
     * 按音轨编码决定切片时的处理方式：
     * - 真正的 AAC（aac / mp4a）直接 copy。
     * - 其余编码（E-AC-3 / AC-3 / DTS / TrueHD / Opus / MP3 等）统一重新编码为 AAC。
     *   原因：浏览器 MSE 普遍不支持 E-AC-3 / AC-3，原样 copy 会让 hls.js 解码失败、整条流无法播放；
     *   重编码为 AAC 后可保证 Chrome / Edge / Safari 各端均能出声（声道数上限 5.1，浏览器兼容最佳）。
     * posSpec 为空表示单条音轨（"-c:a"），否则为位置下标（"-c:a:0"）。
     */
    private void appendAudioCodecArgs(List<String> command, String posSpec, AudioStreamInfo info) {
        // posSpec 为空表示作用于全部音频流；否则为流索引（如 "0"），必须拼成 ":0" 才合法
        // （ffmpeg 的流指定符是 "a:0"，缺少冒号会被解析为非法而报
        //  "Trailing garbage at the end of a stream specifier" / "Error parsing options"）
        String spec = (posSpec == null || posSpec.isEmpty()) ? "" : ":" + posSpec;
        String codec = (info == null || info.codecName == null) ? "" : info.codecName.toLowerCase(Locale.ROOT);
        if (FMP4_COPY_AUDIO_CODECS.contains(codec)) {
            command.add("-c:a" + spec);
            command.add("copy");
            return;
        }
        int channels = (info != null && info.channels > 0) ? info.channels : 2;
        // AAC 浏览器兼容性最好：声道数上限设为 5.1（6 声道），避免 7.1 超出 AAC 能力；
        // 同时规避多声道 AAC 在部分浏览器无声的问题。
        channels = Math.min(6, Math.max(2, channels));
        command.add("-c:a" + spec);
        command.add("aac");
        command.add("-b:a" + spec);
        command.add(aacBitrateForChannels(channels));
        command.add("-ac:a" + spec);
        command.add(String.valueOf(channels));
    }

    private String aacBitrateForChannels(int channels) {
        if (channels >= 6) {
            return "384k";
        }
        if (channels >= 4) {
            return "256k";
        }
        return "192k";
    }

    private String eac3BitrateForChannels(int channels) {
        if (channels >= 8) {
            return "1024k";
        }
        if (channels >= 6) {
            return "640k";
        }
        if (channels >= 2) {
            return "256k";
        }
        return "128k";
    }


    private List<AbrVariant> resolveAbrVariants(VideoDimension src) {
        if (abrHeights == null || abrHeights.isBlank()) {
            return filterVariantsBySource(DEFAULT_ABR_VARIANTS, src);
        }
        Set<Integer> configured = Stream.of(abrHeights.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(this::parseAbrHeightToken)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<AbrVariant> list = DEFAULT_ABR_VARIANTS.stream()
                .filter(v -> configured.contains(v.height))
                .sorted(Comparator.comparingInt((AbrVariant v) -> v.height).reversed())
                .toList();
        if (list.isEmpty()) {
            return filterVariantsBySource(DEFAULT_ABR_VARIANTS, src);
        }
        return filterVariantsBySource(list, src);
    }

    /**
     * 按源片实际尺寸筛选并调整变体档位。
     * <p>
     * <b>为什么用宽度做判据：</b>超宽银幕影片（如 3840×1608，2.39:1 去掉黑边后）
     * 宽度已是标准 4K，但高度只有 1608。若沿用“高度 ≤ 源片高度”判断，
     * 2160 ≤ 1608 不成立 → 4K 档被误杀，导致 4K 源片最高只能出 1080p。
     * <p>
     * <b>为什么还要 clamp 高度：</b>保留 4K 档的同时不能 upscale。
     * 对 3840×1608，4K 档高度 clamp 到 1608 → 输出 3840×1608，即源片原生分辨率，
     * 既无放大损失，也让播放器能拿到真正的 4K 清晰度。
     */
    private List<AbrVariant> filterVariantsBySource(List<AbrVariant> variants, VideoDimension src) {
        if (src == null || src.width <= 0 || src.height <= 0) {
            return variants;   // 探测失败：保守保留全部档位
        }
        List<AbrVariant> result = new ArrayList<>();
        for (AbrVariant v : variants) {
            // 宽度不够的档位直接丢弃（源片承载不了该档）
            if (v.width > src.width) {
                continue;
            }
            // 高度 clamp 到源片高度，避免 upscale
            result.add(v.withHeight(Math.min(v.height, src.height)));
        }
        if (result.isEmpty()) {
            // 兜底：源片比最小档还小，取最小档并 clamp 到源片高度
            return variants.stream()
                    .min(Comparator.comparingInt(v -> v.height))
                    .map(v -> v.withHeight(Math.min(v.height, src.height)))
                    .map(List::of)
                    .orElse(List.of());
        }
        // 去重：clamp 后可能出现相同高度（如 1920×700 源片会让 1080p/720p 都变成 700），
        // 保留首次出现的（码率更高的档位）
        List<AbrVariant> deduped = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (AbrVariant v : result) {
            if (seen.add(v.height)) {
                deduped.add(v);
            }
        }
        return deduped;
    }

    private Integer parseAbrHeightToken(String token) {
        if (token == null) {
            return null;
        }
        String t = token.trim().toLowerCase();
        if (t.isBlank()) {
            return null;
        }
        if ("4k".equals(t) || "2160p".equals(t)) {
            return 2160;
        }
        if (t.endsWith("p")) {
            t = t.substring(0, t.length() - 1);
        }
        try {
            return Integer.parseInt(t);
        } catch (Exception e) {
            return null;
        }
    }

    /** 封面/图片类编码：MKV、MP4 常内嵌封面，它们会被 ffprobe 识别为视频流，不能当作主视频 */
    private static final Set<String> COVER_IMAGE_CODECS = Set.of(
            "mjpeg", "jpeg", "png", "gif", "bmp", "webp", "apng", "tiff"
    );

    /**
     * 探测源片真实视频尺寸（宽×高）。
     * <p>
     * 不能简单取 {@code v:0}：MKV/MP4 常内嵌封面图（mjpeg/png），一旦封面被排到第一个视频流，
     * 就会误判成几百像素，导致高分辨率变体（如 2160p）被错误过滤掉。
     * 这里枚举全部视频流，剔除图片类编码（封面），取最高的真实视频流。
     * <p>
     * 返回 null 表示探测失败；此时 {@link #filterVariantsBySource} 会保留全部变体（保守策略）。
     */
    private VideoDimension getVideoDimension(String inputSource) {
        String srcForLog = inputSource != null && inputSource.length() > 80
                ? inputSource.substring(0, 80) + "..." : inputSource;
        ProcessBuilder pb = new ProcessBuilder(
                ffprobeExePath,
                "-v", "error",
                "-select_streams", "v",
                "-show_entries", "stream=codec_name,width,height",
                "-of", "default=noprint_wrappers=1:nokey=0",
                inputSource
        );
        try {
            Process process = pb.start();
            // 输入源常为 MinIO 预签名 URL（网络读取），大文件（如 13GB 影片）解析索引可能较慢，
            // 超时从 12s 放宽到 30s，避免因超时返回 null 而误判分辨率。
            boolean done = process.waitFor(30, TimeUnit.SECONDS);
            if (!done || process.exitValue() != 0) {
                process.destroyForcibly();
                log.warn("{} ffprobe 探测分辨率失败或超时(30s) | 输入源={}", LogTagConstants.TRANSCODE, srcForLog);
                return null;
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (output.isBlank()) {
                log.warn("{} ffprobe 探测分辨率返回空 | 输入源={}", LogTagConstants.TRANSCODE, srcForLog);
                return null;
            }
            // 逐行解析 key=value；codec_name 标志一条新流的开始
            String currentCodec = null;
            int curWidth = 0;
            int curHeight = 0;
            int bestWidth = 0;
            int bestHeight = 0;
            String bestCodec = null;
            boolean foundRealVideo = false;
            for (String raw : output.split("\\R")) {
                String line = raw.trim();
                if (line.isEmpty()) continue;
                int eq = line.indexOf('=');
                if (eq <= 0) continue;
                String key = line.substring(0, eq).trim();
                String value = line.substring(eq + 1).trim();
                if ("codec_name".equals(key)) {
                    currentCodec = value.toLowerCase(Locale.ROOT);
                    curWidth = 0;
                    curHeight = 0;
                } else if ("width".equals(key)) {
                    try {
                        curWidth = Integer.parseInt(value);
                    } catch (NumberFormatException ignored) {
                        // 忽略无法解析的行
                    }
                } else if ("height".equals(key)) {
                    // 跳过封面/图片类流，它们不是真正的主视频
                    if (currentCodec != null && COVER_IMAGE_CODECS.contains(currentCodec)) {
                        continue;
                    }
                    try {
                        curHeight = Integer.parseInt(value);
                    } catch (NumberFormatException ignored) {
                        continue;
                    }
                    foundRealVideo = true;
                    // 取高度最大的真实视频流
                    if (curHeight > bestHeight) {
                        bestHeight = curHeight;
                        bestWidth = curWidth;
                        bestCodec = currentCodec;
                    }
                }
            }
            if (!foundRealVideo) {
                log.warn("{} ffprobe 未探测到有效视频流（可能全是封面流） | 输入源={}", LogTagConstants.TRANSCODE, srcForLog);
                return null;
            }
            return new VideoDimension(bestWidth, bestHeight, bestCodec);
        } catch (Exception e) {
            log.warn("{} ffprobe 探测分辨率异常 | 输入源={} | {}", LogTagConstants.TRANSCODE, srcForLog, e.getMessage());
            return null;
        }
    }

    private int getAudioStreamCount(String inputSource) {
        ProcessBuilder pb = new ProcessBuilder(
                ffprobeExePath,
                "-v", "error",
                "-select_streams", "a",
                "-show_entries", "stream=index",
                "-of", "csv=p=0",
                inputSource
        );
        try {
            Process process = pb.start();
            boolean done = process.waitFor(12, TimeUnit.SECONDS);
            if (!done || process.exitValue() != 0) {
                process.destroyForcibly();
                return 0;
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (output.isBlank()) {
                return 0;
            }
            return (int) Stream.of(output.split("\\R"))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .count();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * 探测源文件中每条音轨的语言代码（按音轨序号顺序返回），用于生成可切换音轨的 HLS。
     */
    private List<String> getAudioStreamLanguages(String inputSource) {
        ProcessBuilder pb = new ProcessBuilder(
                ffprobeExePath, "-v", "error",
                "-select_streams", "a",
                "-show_entries", "stream=index,language",
                "-of", "csv=p=0",
                inputSource);
        try {
            Process p = pb.start();
            boolean finished = p.waitFor(45, TimeUnit.SECONDS);
            if (!finished) {
                p.destroyForcibly();
                return List.of();
            }
            String output = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            List<String> langs = new ArrayList<>();
            for (String line : output.split("\\R")) {
                line = line.trim();
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split(",");
                String lang = parts.length > 1 ? parts[1].trim() : "";
                if (lang.isBlank()) {
                    lang = "und";
                }
                langs.add(lang.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", ""));
            }
            return langs;
        } catch (Exception e) {
            return List.of();
        }
    }

    private int getSubtitleStreamCount(String inputSource) {
        ProcessBuilder pb = new ProcessBuilder(
                ffprobeExePath,
                "-v", "error",
                "-select_streams", "s",
                "-show_entries", "stream=index",
                "-of", "csv=p=0",
                inputSource
        );
        try {
            Process process = pb.start();
            boolean done = process.waitFor(12, TimeUnit.SECONDS);
            if (!done || process.exitValue() != 0) {
                process.destroyForcibly();
                return 0;
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (output.isBlank()) {
                return 0;
            }
            return (int) Stream.of(output.split("\\R"))
                    .map(String::trim)
                    .filter(s -> !s.isBlank())
                    .count();
        } catch (Exception e) {
            return 0;
        }
    }

    /**
     * [防护] 上传前校验本地切片产物的完整性，防止把“残缺 playlist”推上 MinIO 覆盖可用数据。
     * <p>
     * 典型故障场景：ffmpeg 因超时/被中断而提前结束，只写入了前 N 段的索引（如 50 段），
     * 但目录中残留有上一次转码产出的完整分片（1294 段）。此时若照常上传，
     * MinIO 上的 playlist 就只声明 50 段，hls.js 播到第 51 段即中断/只能看前几分钟。
     * <p>
     * 校验规则（任一不满足即判定残缺）：
     * 1. 目录内必须存在至少一个 .m3u8 索引（master 或变体）；
     * 2. 变体 playlist 中引用的每个分片文件，都必须在本地真实存在；
     * 3. 变体 playlist 声明的分片数，必须与该变体实际的分片文件数一致
     *    （此项专门拦截“索引短、分片全”的残缺产物）。
     *
     * @return true=产物完整可上传；false=残缺，应中止上传
     */
    private boolean validateSliceIntegrityBeforeUpload(File sliceDirectory, File[] slices, String movieMd5) {
        // 1) 本地真实存在的文件名集合 + 按变体统计分片数
        java.util.Set<String> existingFiles = new java.util.HashSet<>();
        java.util.Map<String, Integer> variantActualCount = new java.util.HashMap<>();
        for (File f : slices) {
            if (f == null || !f.isFile()) continue;
            String n = f.getName();
            existingFiles.add(n);
            if (n.endsWith(".m4s") || n.endsWith(".ts")) {
                // "1080p_00001.m4s" -> "1080p"；"1080p00001.ts" -> "1080p"
                String variant = n.replaceAll("_?\\d+\\.(m4s|ts)$", "");
                variantActualCount.merge(variant, 1, Integer::sum);
            }
        }

        java.util.List<File> playlists = new java.util.ArrayList<>();
        for (File f : slices) {
            if (f != null && f.isFile() && f.getName().endsWith(".m3u8")) playlists.add(f);
        }
        if (playlists.isEmpty()) {
            log.error("{} 切片完整性校验失败：目录内没有任何 .m3u8 索引 | movieMd5={} | 目录={}",
                    LogTagConstants.TRANSCODE, movieMd5, sliceDirectory.getAbsolutePath());
            return false;
        }

        for (File pl : playlists) {
            java.util.List<String> segRefs = new java.util.ArrayList<>();
            try (java.io.BufferedReader reader = java.nio.file.Files.newBufferedReader(pl.toPath(), StandardCharsets.UTF_8)) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty() || line.startsWith("#")) continue;
                    // 去掉可能的媒体片段后缀（缩略图 #xywh=...）
                    int hash = line.indexOf('#');
                    if (hash >= 0) line = line.substring(0, hash);
                    if (line.isEmpty()) continue;
                    // master 里引用的是其它 playlist，交由后续统一处理
                    if (line.endsWith(".m3u8")) continue;
                    segRefs.add(line);
                }
            } catch (Exception e) {
                log.error("{} 切片完整性校验失败：读取 playlist 异常 | movieMd5={} | 文件={}",
                        LogTagConstants.TRANSCODE, movieMd5, pl.getName(), e);
                return false;
            }

            // 纯 master（只引用变体 playlist，无分片引用）无需分片校验
            if (segRefs.isEmpty()) continue;

            // 2) 引用的分片必须都在本地存在
            int missing = 0;
            String firstMissing = null;
            for (String ref : segRefs) {
                if (!existingFiles.contains(ref)) {
                    missing++;
                    if (firstMissing == null) firstMissing = ref;
                }
            }
            if (missing > 0) {
                log.error("{} 切片完整性校验失败：playlist 引用了 {} 个本地不存在的分片 | movieMd5={} | 文件={} | 首个缺失={} | 声明段数={}",
                        LogTagConstants.TRANSCODE, missing, movieMd5, pl.getName(), firstMissing, segRefs.size());
                return false;
            }

            // 3) 声明段数必须与实际分片数一致（拦截“索引短、分片全”）
            String variantName = pl.getName().substring(0, pl.getName().length() - ".m3u8".length());
            Integer actual = variantActualCount.get(variantName);
            if (actual != null && actual.intValue() != segRefs.size()) {
                log.error("{} 切片完整性校验失败：playlist 声明段数与实际分片数不一致 | movieMd5={} | 文件={} | 变体={} | 声明={} | 实际={}",
                        LogTagConstants.TRANSCODE, movieMd5, pl.getName(), variantName, segRefs.size(), actual);
                return false;
            }

            log.info("{} 切片完整性校验通过 | movieMd5={} | playlist={} | 声明段数={} | 实际分片={}",
                    LogTagConstants.TRANSCODE, movieMd5, pl.getName(), segRefs.size(), actual);
        }
        return true;
    }

    /**
     * 清理切片(成功和失败都要清理)
     *
     */
    public void cleanupSlice(String movieMd5) {
        File sliceOutputDirectory = new File(videoSliceMovieFolder, movieMd5);
        if (sliceOutputDirectory.exists()) {
            try {
                FileUtils.deleteDirectory(sliceOutputDirectory);
                log.info("已删除切片的输出目录：{}", sliceOutputDirectory.getAbsolutePath());
            } catch (IOException e) {
                log.error("删除的切片输出目录时出错：{}", sliceOutputDirectory.getAbsolutePath(), e);
            }
        }
    }

    /**
     * 清理下载文件和切片 TODO 暂时先留着后续加入合并或者切片的时候也可以删除的功能时可用
     *
     */
    public void cleanupDownloadAndSlice(String movieMd5, String objectName) {
        File downloadedFile = new File(videoMovieFolder, objectName);
        if (downloadedFile.exists()) {
            try {
                FileUtils.deleteDirectory(downloadedFile);
                log.info("downloadedFile 已删除切片的输出目录：{}", downloadedFile.getAbsolutePath());
            } catch (IOException e) {
                log.error("downloadedFile 删除的切片输出目录时出错：{}", downloadedFile.getAbsolutePath(), e);
            }
        }
        cleanupSlice(movieMd5);
    }

    /**
     * 上传切片到Minio
     */
    private boolean uploadSlicesToMinio(String movieMd5) {
        File sliceDirectory = new File(videoSliceMovieFolder, movieMd5);
        if (!sliceDirectory.exists() || !sliceDirectory.isDirectory()) {
            log.error("切片目录不存在或不是一个目录: {}", sliceDirectory.getAbsolutePath());
            return false;
        }
        File[] slices = sliceDirectory.listFiles();
        if (slices == null || slices.length == 0) {
            log.error("切片目录为空: {}", sliceDirectory.getAbsolutePath());
            return false;
        }
        // [防护][顺序关键] 必须先校验本地产物完整，再清空 MinIO 旧数据。
        // 若顺序颠倒（先删旧、后校验/上传），一旦 ffmpeg 中途失败产出残缺 playlist，
        // 就会把原本可播放的旧数据也删掉，导致影片彻底无法播放。
        // 校验不通过时直接中止：保留 MinIO 上原有的可用数据。
        if (!validateSliceIntegrityBeforeUpload(sliceDirectory, slices, movieMd5)) {
            log.error("{} 切片完整性校验未通过，已中止上传（保留 MinIO 原有数据） | movieMd5={}",
                    LogTagConstants.TRANSCODE, movieMd5);
            return false;
        }
        // [防护] 校验通过后，上传前再清空 MinIO 中该 movieMd5 的旧对象，
        // 避免“旧索引/残缺切片”与本次完整产物混存（hls.js 按过期 playlist 只能拉前几段）。
        try {
            deleteMovieSlicesFromMinio(movieMd5);
            log.info("{} 上传前已清空 MinIO 旧前缀 | movieMd5={}", LogTagConstants.TRANSCODE, movieMd5);
        } catch (Exception e) {
            log.warn("{} 上传前清空 MinIO 旧前缀失败（忽略，继续上传） | movieMd5={}", LogTagConstants.TRANSCODE, movieMd5, e);
        }
        try {
            // 遍历切片目录下的所有文件（含 init 初始化段、master、各变体与分片）
            int total = Math.max(1, slices.length);
            int index = 0;
            for (File slice : slices) {
                String objectNameInMinio = movieMd5 + "/" + slice.getName();
                boolean uploadSuccess = minioUtils.uploadFileDir(minioConfig.getBucketNameSliceMovie(), objectNameInMinio, slice);
                if (!uploadSuccess) {
                    log.error("上传文件至Minio失败: {}", slice.getName());
                    deleteSlicesFromMinio(movieMd5, slices);
                    return false; // 如果任何一个文件上传失败，提前结束并回滚
                }
                // [诊断] 关键文件上传后立即回查 MinIO：区分“传了但查不到(命名/SK/延迟)”与“根本没传成功”
                if (slice.getName().startsWith("init")
                        || "output.m3u8".equals(slice.getName())
                        || slice.getName().endsWith("00000.m4s")
                        || slice.getName().endsWith("00000.ts")) {
                    boolean verify = minioUtils.objectExists(minioConfig.getBucketNameSliceMovie(), objectNameInMinio);
                    log.info("{} 上传回查 | movieMd5={} | 文件={} | uploadSuccess=true | objectExists回查={} | objectName={}",
                            LogTagConstants.TRANSCODE, movieMd5, slice.getName(), verify, objectNameInMinio);
                }
                index++;
                int p = 85 + (int) Math.floor((index * 14.0) / total);
                transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, Math.min(99, p), "上传切片到MinIO");
            }
        } catch (Exception e) {
            log.error("上传切片至Minio时发生异常: ", e);
            deleteSlicesFromMinio(movieMd5, slices);
            return false;
        }
        // [诊断] 上传完成后、校验前，先核对本地切片目录关键文件是否齐全，
        // 用于区分“ffmpeg 未产出”还是“上传漏传”导致的完整性失败。
        long m3u8Cnt = Stream.of(slices).filter(f -> f.getName().endsWith(".m3u8")).count();
        long initCnt = Stream.of(slices).filter(f -> f.getName().startsWith("init")).count();
        long m4sCnt = Stream.of(slices).filter(f -> f.getName().endsWith(".m4s")).count();
        boolean hasOutputM3u8 = Stream.of(slices).anyMatch(f -> "output.m3u8".equals(f.getName()));
        boolean hasInitFile = Stream.of(slices).anyMatch(f -> "init.mp4".equals(f.getName()) || f.getName().startsWith("init_"));
        boolean hasFirstSeg = Stream.of(slices).anyMatch(f -> "00000.m4s".equals(f.getName()) || f.getName().endsWith("_00000.m4s"));
        log.info("{} 上传完成待校验 | movieMd5={} | 文件总数={} | m3u8={} | init文件={} | m4s={} | 含output.m3u8={} | 含init={} | 含首分片={}",
                LogTagConstants.TRANSCODE, movieMd5, slices.length, m3u8Cnt, initCnt, m4sCnt, hasOutputM3u8, hasInitFile, hasFirstSeg);
        // 上传完成后再校验一次 MinIO 完整性（防半截产物：缺 init/master/分片）。
        // 若任一关键对象缺失，回滚并判失败，由上层触发重转码，避免留下“假可播放”状态。
        if (!isSliceComplete(movieMd5)) {
            log.error("{} 切片上传后 MinIO 完整性校验失败（缺 init/master/分片），回滚 | movieMd5={}", LogTagConstants.TRANSCODE, movieMd5);
            deleteSlicesFromMinio(movieMd5, slices);
            return false;
        }
        // [关键] MinIO 产物已更新，必须失效播放链路的 Redis 缓存，
        // 否则播放端会继续命中转码前缓存的旧索引（表现为“转码成功但仍无法播放/只播前几分钟”）。
        evictPlaybackCache(movieMd5);
        scheduleDelayedCacheEviction(movieMd5);
        return true;
    }

    private String[] getAudioTracks(String inputSource) {
        if (inputSource != null && (inputSource.startsWith("http://") || inputSource.startsWith("https://"))) {
            log.info("URL输入源跳过音轨预探测，使用默认音轨映射: {}", inputSource);
            return new String[0];
        }

        ProcessBuilder pb = new ProcessBuilder(
                ffprobeExePath,
                "-i", inputSource,
                "-show_entries", "stream=codec_name,codec_long_name",
                "-select_streams", "a",
                "-of", "csv=p=0"
        );

        try {
            Process process = pb.start();
            boolean done = process.waitFor(8, TimeUnit.SECONDS);
            if (!done) {
                process.destroyForcibly();
                log.warn("ffprobe获取音轨超时，退化为默认音轨映射");
                return new String[0];
            }
            int exitCode = process.exitValue();
            if (exitCode != 0) {
                log.warn("ffprobe执行失败，退化为默认音轨映射，exitCode={}", exitCode);
                return new String[0];
            }
            String tracksInfo = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            return tracksInfo.toString().split("\n");
        } catch (Exception e) {
            log.warn("ffprobe不可用，退化为默认音轨映射: {}", e.getMessage());
            return new String[0];
        }
    }

    private void deleteSlicesFromMinio(String movieMd5, File[] slices) {
        // 删除所有的临时分片文件
        List<DeleteObject> delObjects = Stream.of(slices)
                .map(file -> new DeleteObject(movieMd5.concat("/").concat(file.getName())))
                .toList();
        minioUtils.removeSliceFiles(minioConfig.getBucketNameSliceMovie(), delObjects);
    }

    public void deleteMovieSlicesFromMinio(String movieMd5) {
        Set<String> fileObjects = minioUtils.getFileObjects(minioConfig.getBucketNameSliceMovie(), movieMd5);
        if (fileObjects == null || fileObjects.isEmpty()) {
            return;
        }
        List<DeleteObject> delObjects = fileObjects.stream()
                .map(DeleteObject::new)
                .toList();
        minioUtils.removeSliceFiles(minioConfig.getBucketNameSliceMovie(), delObjects);
    }

    public boolean isSourceObjectExists(String movieMd5, String fileType) {
        if (movieMd5 == null || movieMd5.isBlank() || fileType == null || fileType.isBlank()) {
            return false;
        }
        return minioUtils.objectExists(minioConfig.getBucketName(), movieMd5 + "." + fileType);
    }

    public int getSliceObjectCount(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return 0;
        }
        Set<String> fileObjects = minioUtils.getFileObjects(minioConfig.getBucketNameSliceMovie(), movieMd5);
        return fileObjects == null ? 0 : fileObjects.size();
    }

    public boolean isM3u8Ready(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return false;
        }
        return minioUtils.objectExists(minioConfig.getBucketNameSliceMovie(), movieMd5.concat("/").concat(MASTER_PLAYLIST_NAME));
    }

    /**
     * 判断某个影片的 MinIO 分片是否完整：
     * 必须同时存在 master 播放列表(output.m3u8)、至少一段音视频分片(.m4s 或 .ts)，
     * 以及 fMP4 的初始化片段(init_*.mp4)。
     * 仅 master/分片存在但缺 init 段，说明被清理过半截产物——播放器能拿到 m3u8 却永远
     * 解码不出画面（现象就是“只回一个 m3u8、没有视频流”），需要重置重转。
     */
    public boolean isSliceComplete(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return false;
        }
        String bucket = minioConfig.getBucketNameSliceMovie();
        // 直接列出 MinIO 中该 movieMd5 前缀下的真实对象，按“实际存在”来判断完整性，
        // 避免硬编码变体名(init_1080p / init_0 / 大小写差异等)导致漏判。
        Set<String> objs = minioUtils.getFileObjects(bucket, movieMd5);
        if (objs == null || objs.isEmpty()) {
            log.error("{} 完整性校验失败 | movieMd5={} | MinIO无对象(未上传或已回滚) | bucket={}",
                    LogTagConstants.TRANSCODE, movieMd5, bucket);
            return false;
        }
        boolean hasMaster = false;
        boolean hasInit = false;
        boolean hasSegment = false;
        for (String o : objs) {
            String name = o;
            int slash = o.lastIndexOf('/');
            if (slash >= 0) {
                name = o.substring(slash + 1);
            }
            if (name.endsWith("output.m3u8")) {
                hasMaster = true;
            }
            // init 片段：init.mp4 / init_1080p.mp4 / init_0.mp4 / init_a0.mp4 等
            if (name.startsWith("init")) {
                hasInit = true;
            }
            // 首分片：00000.m4s / 00000.ts / <变体>_00000.m4s
            if (name.endsWith("00000.m4s") || name.endsWith("00000.ts")
                    || name.contains("_00000.m4s") || name.contains("_00000.ts")) {
                hasSegment = true;
            }
        }
        boolean ok = hasMaster && hasInit && hasSegment;
        if (!ok) {
            log.error("{} 完整性校验失败明细 | movieMd5={} | master={} | init={} | segment={} | bucket={} | 对象总数={}",
                    LogTagConstants.TRANSCODE, movieMd5, hasMaster, hasInit, hasSegment, bucket, objs.size());
        }
        return ok;
    }

    public InputStream getFileStreamByMovieMd5(String movieMd5) {
        return minioUtils.getFileStream(minioConfig.getBucketNameSliceMovie(), movieMd5.concat("/").concat(MASTER_PLAYLIST_NAME));
    }

    public InputStream getFileStreamTsByMovieMd5(String movieMd5, String chunk) {
        return minioUtils.getFileStream(minioConfig.getBucketNameSliceMovie(), movieMd5.concat("/").concat(chunk));
    }

    public boolean stopTranscodeProcess(String movieMd5) {
         Process process = RUNNING_PROCESS_MAP.get(movieMd5);
         if (process == null) {
             return false;
         }
         process.destroy();
         try {
             if (process.isAlive()) {
                 process.destroyForcibly();
             }
         } catch (Exception e) {
             log.warn("停止转码进程异常, movieMd5={}, err={}", movieMd5, e.getMessage());
         }
         RUNNING_PROCESS_MAP.remove(movieMd5);
         return true;
     }

    public boolean isTranscodeProcessAlive(String movieMd5) {
         Process process = RUNNING_PROCESS_MAP.get(movieMd5);
         return process != null && process.isAlive();
     }

    public boolean isNonRetryableFailure(String movieMd5) {
        Integer exitCode = LAST_FFMPEG_EXIT_CODE_MAP.get(movieMd5);
        // -22: Invalid argument, usually deterministic command/config problem.
        return exitCode != null && exitCode == -22;
    }

    public List<ExtractedSubtitleDTO> extractEmbeddedSubtitles(String movieMd5, String fileType) {
        if (movieMd5 == null || movieMd5.isBlank() || fileType == null || fileType.isBlank()) {
            return List.of();
        }
        List<MediaStreamInfoVO> streamInfos = probeInternalTracksFromSource(movieMd5, fileType);
        if (streamInfos == null || streamInfos.isEmpty()) {
            return List.of();
        }

        List<MediaStreamInfoVO> subtitles = streamInfos.stream()
                .filter(i -> "SUBTITLE".equalsIgnoreCase(i.getTrackType()))
                .filter(i -> isTextSubtitleCodec(i.getCodecName()))
                .toList();
        if (subtitles.isEmpty()) {
            log.info("{} 未检测到可提取文本字幕: movieMd5={}, fileType={}", LogTagConstants.SUBTITLE, movieMd5, fileType);
            return List.of();
        }

        String objectName = movieMd5 + "." + fileType;
        String inputUrl;
        try {
            inputUrl = minioUtils.generatePresignedGetObjectUrl(minioConfig.getBucketName(), objectName, 3600);
        } catch (Exception e) {
            log.warn("{} 生成字幕提取源URL失败: movieMd5={}, err={}", LogTagConstants.SUBTITLE, movieMd5, e.getMessage());
            return List.of();
        }

        File tempDir = new File(videoMovieFolder, "subtitle_extract" + File.separator + movieMd5);
        if (!tempDir.exists() && !tempDir.mkdirs()) {
            return List.of();
        }

        Path localSourcePath = null;
        List<ExtractedSubtitleDTO> result = new ArrayList<>();
        try {
            for (int subtitleOrder = 0; subtitleOrder < subtitles.size(); subtitleOrder++) {
                MediaStreamInfoVO stream = subtitles.get(subtitleOrder);
                Integer streamIndex = stream.getStreamIndex();
                if (streamIndex == null || streamIndex < 0) {
                    continue;
                }

                String outName = "sub_" + streamIndex + ".vtt";
                File outFile = new File(tempDir, outName);

                boolean extracted = tryExtractByTwoMapSpecs(inputUrl, outFile, streamIndex, subtitleOrder);
                if (!extracted) {
                    if (localSourcePath == null) {
                        localSourcePath = buildLocalSubtitleSource(movieMd5, fileType, objectName, tempDir.toPath());
                    }
                    if (localSourcePath != null) {
                        extracted = tryExtractByTwoMapSpecs(localSourcePath.toString(), outFile, streamIndex, subtitleOrder);
                    }
                }

                if (!extracted || !outFile.exists() || outFile.length() <= 0) {
                    continue;
                }

                String minioObjectName = movieMd5 + "/subtitles/" + outName;
                boolean uploaded = minioUtils.uploadFileDir(minioConfig.getBucketName(), minioObjectName, outFile);
                if (!uploaded) {
                    continue;
                }

                ExtractedSubtitleDTO dto = new ExtractedSubtitleDTO();
                dto.setStreamIndex(streamIndex);
                dto.setLanguageCode(stream.getLanguageCode());
                dto.setTrackLabel(stream.getTrackLabel());
                dto.setObjectName(minioObjectName);
                result.add(dto);
            }
        } catch (Exception e) {
            log.warn("{} 提取内置字幕失败: movieMd5={}, err={}", LogTagConstants.SUBTITLE, movieMd5, e.getMessage());
        } finally {
            try {
                if (localSourcePath != null) {
                    Files.deleteIfExists(localSourcePath);
                }
            } catch (Exception ignore) {
                // ignore cleanup errors
            }
            try {
                if (tempDir.exists()) {
                    FileUtils.deleteDirectory(tempDir);
                }
            } catch (Exception ignore) {
                // ignore cleanup errors
            }
        }
        log.info("{} 文本字幕提取完成: movieMd5={}, extracted={}", LogTagConstants.SUBTITLE, movieMd5, result.size());
        return result;
     }


     private Path buildLocalSubtitleSource(String movieMd5, String fileType, String objectName, Path tempDirPath) {
         try {
             Path localSource = tempDirPath.resolve("source_" + movieMd5 + "." + fileType);
             try (InputStream inputStream = minioUtils.getFileStream(minioConfig.getBucketName(), objectName)) {
                 Files.copy(inputStream, localSource, StandardCopyOption.REPLACE_EXISTING);
             }
             log.info("{} 已构建本地字幕提取源: movieMd5={}, path={}", LogTagConstants.SUBTITLE, movieMd5, localSource);
             return localSource;
         } catch (Exception e) {
             log.warn("{} 构建本地字幕提取源失败: movieMd5={}, err={}", LogTagConstants.SUBTITLE, movieMd5, e.getMessage());
             return null;
         }
     }

     private boolean tryExtractByTwoMapSpecs(String inputSource, File outFile, Integer streamIndex, int subtitleOrder) {
          return extractSubtitleToVtt(inputSource, outFile, "0:" + streamIndex + "?")
                  || extractSubtitleToVtt(inputSource, outFile, "0:s:" + subtitleOrder + "?");
      }

      private boolean isTextSubtitleCodec(String codecName) {
          if (codecName == null || codecName.isBlank()) {
              return false;
          }
          String normalized = codecName.trim().toLowerCase(Locale.ROOT);
          return TEXT_SUBTITLE_CODECS.contains(normalized);
      }

      private boolean extractSubtitleToVtt(String inputSource, File outFile, String mapSpec) {
          if (inputSource == null || inputSource.isBlank() || outFile == null || mapSpec == null || mapSpec.isBlank()) {
              return false;
          }
          try {
              Files.deleteIfExists(outFile.toPath());
          } catch (Exception ignore) {
              // ignore stale file cleanup errors
          }

          List<String> command = new ArrayList<>();
          command.add(ffmpegExePath);
          command.add("-y");
          command.add("-v");
          command.add("error");
          command.add("-nostdin");
          if (inputSource.startsWith("http://") || inputSource.startsWith("https://")) {
              command.add("-rw_timeout");
              command.add("30000000");
          }
          command.add("-i");
          command.add(inputSource);
          command.add("-map");
          command.add(mapSpec);
          command.add("-vn");
          command.add("-an");
          command.add("-dn");
          command.add("-c:s");
          command.add("webvtt");
          command.add(outFile.getAbsolutePath());

          try {
              ProcessBuilder pb = new ProcessBuilder(command);
              Process process = pb.start();
              boolean done = process.waitFor(60, TimeUnit.SECONDS);
              if (!done) {
                  process.destroyForcibly();
                  log.warn("{} 提取字幕超时: map={}, out={}", LogTagConstants.SUBTITLE, mapSpec, outFile.getName());
                  return false;
              }
              int exitCode = process.exitValue();
              if (exitCode != 0) {
                  String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
                  log.info("{} 提取字幕失败: map={}, exitCode={}, err={}",
                          LogTagConstants.SUBTITLE,
                          mapSpec,
                          exitCode,
                          stderr.replace('\n', ' ').replace('\r', ' '));
                  return false;
              }
              return outFile.exists() && outFile.length() > 0;
          } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              return false;
          } catch (Exception e) {
              log.info("{} 提取字幕异常: map={}, err={}", LogTagConstants.SUBTITLE, mapSpec, e.getMessage());
              return false;
          }
      }

      private static final Pattern FFMPEG_TIME_PATTERN = Pattern.compile("time=(\\d{2}:\\d{2}:\\d{2}\\.?\\d*)");
      private static final Pattern SEGMENT_FILE_PATTERN_ABR = Pattern.compile(".*[/\\\\]([A-Za-z0-9_-]+)_([0-9]{5})\\.(ts|m4s|mp4)'.*");
      private static final Pattern SEGMENT_FILE_PATTERN_LEGACY = Pattern.compile(".*\\\\(\\d+)\\.(ts|m4s|mp4)'.*");

     private Double extractCurrentTimeSeconds(String ffmpegLine) {
         if (ffmpegLine == null) {
             return null;
         }
         Matcher matcher = FFMPEG_TIME_PATTERN.matcher(ffmpegLine);
         if (!matcher.find()) {
             return null;
         }
         return parseTimeTextToSeconds(matcher.group(1));
     }

     private Double parseTimeTextToSeconds(String timeText) {
         if (timeText == null || timeText.isBlank()) {
             return null;
         }
         String[] hms = timeText.split(":");
         if (hms.length != 3) {
             return null;
         }
         try {
             double h = Double.parseDouble(hms[0]);
             double m = Double.parseDouble(hms[1]);
             double s = Double.parseDouble(hms[2]);
             return h * 3600 + m * 60 + s;
         } catch (NumberFormatException ignored) {
             return null;
         }
     }

     /**
      * 探测输入源的总时长（秒）。
      * 此前对 http(s)（MinIO 预签名 URL）直接返回 null，导致 FFmpeg 从 URL 转码时
      * totalDurationSeconds 恒为 null，进度被卡死在 84%。现改为：
      * 1) 优先取精确时长（URL 场景用 ffprobe 的 HTTP range 读文件头并限定网络超时）；
      * 2) 拿不到精确时长时，退化为「文件大小 / 码率」估算，保证进度条能正常推进。
      */
     private Double getDurationSeconds(String inputSource) {
         if (inputSource == null || inputSource.isBlank()) {
             return null;
         }
         boolean isUrl = inputSource.startsWith("http://") || inputSource.startsWith("https://");

         // 1) 精确时长（URL 场景给足超时，避免巨大文件边下边探时卡死）
         Double duration = probeFormatDouble(inputSource, "duration", isUrl ? 120 : 15);
         if (duration != null && duration > 0) {
             return duration;
         }

         // 2) 退化估算：size*8 / bit_rate（仅需文件头，速度快）
         Double bitrate = probeFormatDouble(inputSource, "bit_rate", isUrl ? 20 : 10);
         Double size = probeFormatDouble(inputSource, "size", isUrl ? 20 : 10);
         if (size != null && size > 0 && bitrate != null && bitrate > 0) {
             double estimated = (size * 8D) / bitrate;
             if (estimated > 0 && estimated < 1_000_000) {
                 return estimated;
             }
         }
         return null;
     }

     /**
      * 用 ffprobe 取 format 级别的单个数值字段（duration / bit_rate / size 等）。
      * URL 场景自动附加 HTTP 读取超时，防止巨大文件探测时挂死。
      */
     private Double probeFormatDouble(String inputSource, String entry, int timeoutSeconds) {
         boolean isUrl = inputSource.startsWith("http://") || inputSource.startsWith("https://");
         List<String> args = new ArrayList<>();
         args.add(ffprobeExePath);
         args.add("-v");
         args.add("error");
         if (isUrl) {
             long micros = (long) timeoutSeconds * 1_000_000L;
             args.add("-timeout");
             args.add(String.valueOf(micros));
             args.add("-rw_timeout");
             args.add(String.valueOf(micros));
         }
         args.add("-show_entries");
         args.add("format=" + entry);
         args.add("-of");
         args.add("default=noprint_wrappers=1:nokey=1");
         args.add(inputSource);
         try {
             Process process = new ProcessBuilder(args).start();
             boolean done = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
             if (!done) {
                 process.destroyForcibly();
                 return null;
             }
             if (process.exitValue() != 0) {
                 return null;
             }
             String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
             if (output.isBlank() || "N/A".equalsIgnoreCase(output)) {
                 return null;
             }
             String firstLine = output.contains("\n") ? output.substring(0, output.indexOf('\n')).trim() : output;
             return Double.parseDouble(firstLine);
         } catch (Exception e) {
             return null;
         }
     }

     private Long parseProgressTimeUs(String line) {
         try {
             if (line.startsWith("out_time_ms=")) {
                long outTimeUs = Long.parseLong(line.substring("out_time_ms=".length()).trim());
                return outTimeUs;
             }
             if (line.startsWith("out_time_us=")) {
                 long outTimeUs = Long.parseLong(line.substring("out_time_us=".length()).trim());
                return outTimeUs;
             }
             if (line.startsWith("out_time=")) {
                Double seconds = parseTimeTextToSeconds(line.substring("out_time=".length()).trim());
                return seconds == null ? null : (long) (seconds * 1_000_000L);
             }
         } catch (Exception ignore) {
             return null;
         }
         return null;
     }

     private Integer parseSegmentIndex(String line) {
         if (line == null || (!line.contains(".ts'") && !line.contains(".m4s'") && !line.contains(".mp4'"))) {
             return null;
         }
         Matcher abr = SEGMENT_FILE_PATTERN_ABR.matcher(line);
         if (abr.matches()) {
             try {
                 return Integer.parseInt(abr.group(2));
             } catch (Exception ignore) {
                 return null;
             }
         }
         Matcher legacy = SEGMENT_FILE_PATTERN_LEGACY.matcher(line);
         if (legacy.matches()) {
             try {
                 return Integer.parseInt(legacy.group(1));
             } catch (Exception ignore) {
                 return null;
             }
         }
         return null;
     }

     public List<MediaStreamInfoVO> probeInternalTracksFromSource(String movieMd5, String fileType) {
         if (movieMd5 == null || movieMd5.isBlank() || fileType == null || fileType.isBlank()) {
             return List.of();
         }
         String objectName = movieMd5 + "." + fileType;
         try {
             String inputUrl = minioUtils.generatePresignedGetObjectUrl(
                     minioConfig.getBucketName(),
                     objectName,
                     3600
             );

             List<MediaStreamInfoVO> urlResult = probeInternalTracksByInput(
                     inputUrl,
                     movieMd5,
                     fileType,
                     "url",
                     Math.max(5, ffprobeTimeoutSecondsUrl > 0 ? ffprobeTimeoutSecondsUrl : ffprobeTimeoutSeconds)
             );
             if (!urlResult.isEmpty()) {
                 return urlResult;
             }

             // URL方式在大文件/网络波动时可能失败，回退到本地临时文件探测。
             Path probeDir = Paths.get(videoMovieFolder, "subtitle_probe");
             Files.createDirectories(probeDir);
             Path localFile = probeDir.resolve(movieMd5 + "." + fileType);
             try (InputStream inputStream = minioUtils.getFileStream(minioConfig.getBucketName(), objectName)) {
                 Files.copy(inputStream, localFile, StandardCopyOption.REPLACE_EXISTING);
             }
             try {
                 return probeInternalTracksByInput(
                         localFile.toString(),
                         movieMd5,
                         fileType,
                         "local",
                         Math.max(10, ffprobeTimeoutSecondsLocal > 0 ? ffprobeTimeoutSecondsLocal : ffprobeTimeoutSeconds)
                 );
             } finally {
                 try {
                     Files.deleteIfExists(localFile);
                 } catch (Exception ignore) {
                     // ignore cleanup errors
                 }
             }
         } catch (Exception e) {
             log.warn("{} probe internal tracks failed, movieMd5={}, fileType={}, err={}",
                     LogTagConstants.SUBTITLE, movieMd5, fileType, e.getMessage());
             return List.of();
         }
     }

     private List<MediaStreamInfoVO> probeInternalTracksByInput(
             String inputSource,
             String movieMd5,
             String fileType,
             String probeSource,
             int timeoutSeconds
      ) {
          try {
             List<String> command = new ArrayList<>();
             command.add(ffprobeExePath);
             command.add("-v");
             command.add("error");
             if (inputSource != null && (inputSource.startsWith("http://") || inputSource.startsWith("https://"))) {
                // URL源加读超时，避免网络挂起。
                 command.add("-rw_timeout");
                 command.add(String.valueOf(Math.max(5, timeoutSeconds) * 1_000_000L));
             }
             // 只探测字幕轨，减少ffprobe解析负担。
             command.add("-select_streams");
             command.add("s");
             command.add("-show_entries");
             command.add("stream=index,codec_type,codec_name:stream_tags=language,title");
             command.add("-print_format");
             command.add("json");
             command.add("-show_streams");
             command.add(inputSource);

             ProcessBuilder pb = new ProcessBuilder(command);
             Process process = pb.start();
             boolean done = process.waitFor(Math.max(5, timeoutSeconds), TimeUnit.SECONDS);
             if (!done) {
                 process.destroyForcibly();
                 log.warn("{} ffprobe超时: movieMd5={}, timeoutSeconds={}, fileType={}, source={}",
                         LogTagConstants.SUBTITLE, movieMd5, timeoutSeconds, fileType, probeSource);
                 return List.of();
             }

             int exitCode = process.exitValue();
             String stderr = new String(process.getErrorStream().readAllBytes(), StandardCharsets.UTF_8);
             if (exitCode != 0) {
                 log.warn("{} ffprobe失败: movieMd5={}, exitCode={}, fileType={}, source={}, stderr={}",
                         LogTagConstants.SUBTITLE,
                         movieMd5,
                         exitCode,
                         fileType,
                         probeSource,
                         stderr.replace('\n', ' ').replace('\r', ' '));
                 return List.of();
             }

             String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
             JSONObject root = JSON.parseObject(output);
             if (root == null) {
                 return List.of();
             }
             JSONArray streams = root.getJSONArray("streams");
             if (streams == null || streams.isEmpty()) {
                 log.warn("{} ffprobe未返回stream: movieMd5={}, fileType={}, source={}",
                         LogTagConstants.SUBTITLE, movieMd5, fileType, probeSource);
                 return List.of();
             }

             List<MediaStreamInfoVO> result = new ArrayList<>();
             int subtitleCount = 0;
             for (int i = 0; i < streams.size(); i++) {
                 JSONObject s = streams.getJSONObject(i);
                 if (s == null) {
                     continue;
                 }
                 String codecType = s.getString("codec_type");
                 if (!"subtitle".equalsIgnoreCase(codecType)) {
                     continue;
                 }
                 subtitleCount++;
                 JSONObject tags = s.getJSONObject("tags");
                 MediaStreamInfoVO vo = new MediaStreamInfoVO();
                 vo.setStreamIndex(s.getIntValue("index"));
                 vo.setTrackType("SUBTITLE");
                 vo.setCodecName(s.getString("codec_name"));
                 vo.setLanguageCode(tags == null ? null : tags.getString("language"));
                 String title = tags == null ? null : tags.getString("title");
                 vo.setTrackLabel((title == null || title.isBlank()) ? vo.getCodecName() : title);
                 result.add(vo);
             }

             log.info("{} ffprobe轨道统计: movieMd5={}, fileType={}, source={}, subtitleCount={}, totalParsed={}",
                     LogTagConstants.SUBTITLE,
                     movieMd5,
                     fileType,
                     probeSource,
                     subtitleCount,
                     result.size());
             return result;
         } catch (Exception e) {
             log.warn("{} ffprobe探测异常: movieMd5={}, fileType={}, source={}, err={}",
                     LogTagConstants.SUBTITLE, movieMd5, fileType, probeSource, e.getMessage());
             return List.of();
         }
     }

    private List<AbrVariant> maybeEnableTopRungCopy(List<AbrVariant> variants, VideoDimension src) {
        if (!abrTopRungCopyIfSource || variants == null || variants.isEmpty() || src == null) {
            return variants;
        }
        AbrVariant top = variants.get(0);
        if (top.height != src.height) {
            return variants;
        }
        // 只有当源片编码浏览器普遍支持时才可 copy。
        // HEVC/H.265 源若直接 copy，Chrome/Edge 等多数浏览器无法解码（需特定硬件支持），
        // 会让最高档（往往是 4K 档）变成"有索引但播不了"。此时必须重新编码为 H.264。
        String codec = src.codecName == null ? "" : src.codecName.toLowerCase(Locale.ROOT);
        if (!BROWSER_SAFE_COPY_VIDEO_CODECS.contains(codec)) {
            log.info("{} 最高档不启用源流直通：源编码 {} 非浏览器通用编码，将重编码为 H.264",
                    LogTagConstants.TRANSCODE, src.codecName);
            return variants;
        }
        List<AbrVariant> result = new ArrayList<>(variants);
        result.set(0, top.asCopyFromSource());
        return result;
    }

    private Integer selectPreferredAudioStream(String inputSource, int audioStreamCount, String keyword) {
        if (audioStreamCount <= 0) {
            return null;
        }
        if (keyword == null || keyword.isBlank()) {
            return 0;
        }
        String k = keyword.trim().toLowerCase();
        ProcessBuilder pb = new ProcessBuilder(
                ffprobeExePath,
                "-v", "error",
                "-select_streams", "a",
                "-show_entries", "stream=index,codec_name:stream_tags=language,title",
                "-of", "json",
                inputSource
        );
        try {
            Process process = pb.start();
            boolean done = process.waitFor(12, TimeUnit.SECONDS);
            if (!done || process.exitValue() != 0) {
                process.destroyForcibly();
                return 0;
            }
            String json = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            JSONObject root = JSON.parseObject(json);
            JSONArray streams = root == null ? null : root.getJSONArray("streams");
            if (streams == null || streams.isEmpty()) {
                return 0;
            }
            int bestPos = 0;
            int bestScore = Integer.MIN_VALUE;
            for (int i = 0; i < streams.size(); i++) {
                JSONObject item = streams.getJSONObject(i);
                JSONObject tags = item == null ? null : item.getJSONObject("tags");
                String title = tags == null ? "" : tags.getString("title");
                String language = tags == null ? "" : tags.getString("language");
                String codec = item == null ? "" : item.getString("codec_name");
                String text = (String.valueOf(title) + " " + String.valueOf(language) + " " + String.valueOf(codec)).toLowerCase();
                int score = text.contains(k) ? 1000 : 0;
                if (text.startsWith(k)) {
                    score += 200;
                }
                if (language != null && language.equalsIgnoreCase(k)) {
                    score += 400;
                }
                // keep earlier stream on tie
                if (score > bestScore) {
                    bestScore = score;
                    bestPos = i;
                }
            }
            return Math.max(0, Math.min(bestPos, audioStreamCount - 1));
        } catch (Exception e) {
            return 0;
        }
    }

    private String resolveAudioKeyword(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return ffmpegAudioPreferKeyword;
        }
        try {
            String perMovie = redisCacheUtil.getCacheMapValue("movieAudioKeyword", movieMd5);
            if (perMovie != null && !perMovie.isBlank()) {
                return perMovie.trim();
            }
        } catch (Exception ignored) {
            // ignore and fallback to global default
        }
        return ffmpegAudioPreferKeyword;
    }
}
