package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.dto.dataParam.ContentMediaTrackParam;
import com.weizi.common.domain.dto.dataParam.MediaLanguageParam;
import com.weizi.common.domain.po.ContentMediaTrackPO;
import com.weizi.common.mapper.ContentMediaTrackMapper;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.MediaMetaService;
import com.weizi.common.utils.JwtUtils;
import com.weizi.common.utils.MinioUtils;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("admin/media-meta")
public class MediaMetaController {

    private final MediaMetaService mediaMetaService;
    private final ContentMediaTrackMapper contentMediaTrackMapper;
    private final MinioUtils minioUtils;
    private final JwtUtils jwtUtils;
    private final MinioConfig minioConfig;

    public MediaMetaController(
            MediaMetaService mediaMetaService,
            ContentMediaTrackMapper contentMediaTrackMapper,
            MinioUtils minioUtils,
            JwtUtils jwtUtils,
            MinioConfig minioConfig
    ) {
        this.mediaMetaService = mediaMetaService;
        this.contentMediaTrackMapper = contentMediaTrackMapper;
        this.minioUtils = minioUtils;
        this.jwtUtils = jwtUtils;
        this.minioConfig = minioConfig;
    }

    @GetMapping("language/list")
    public WeiZiResult languageList(
            @RequestParam(value = "languageCode", required = false) String languageCode,
            @RequestParam(value = "languageName", required = false) String languageName,
            @RequestParam(value = "enabled", required = false) Boolean enabled
    ) {
        return WeiZiResult.success(mediaMetaService.listLanguages(languageCode, languageName, enabled));
    }

    @PostMapping("language/save")
    public WeiZiResult languageSave(@RequestBody MediaLanguageParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isEmpty(param.getLanguageCode()) || ObjectUtil.isEmpty(param.getLanguageName())) {
            return WeiZiResult.error("语言编码和名称不可为空");
        }
        Long languageId = mediaMetaService.saveLanguage(param);
        return ObjectUtil.isNotNull(languageId) ? WeiZiResult.success("新增成功", languageId) : WeiZiResult.error("新增失败");
    }

    @PostMapping("language/update")
    public WeiZiResult languageUpdate(@RequestBody MediaLanguageParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getLanguageId())) {
            return WeiZiResult.error("languageId不可为空");
        }
        return mediaMetaService.updateLanguage(param) ? WeiZiResult.success("更新成功") : WeiZiResult.error("更新失败");
    }

    @PostMapping("language/delete")
    public WeiZiResult languageDelete(@RequestParam("languageId") Long languageId) {
        if (ObjectUtil.isNull(languageId)) {
            return WeiZiResult.error("languageId不可为空");
        }
        return mediaMetaService.deleteLanguage(languageId) ? WeiZiResult.success("删除成功") : WeiZiResult.error("删除失败");
    }

    @GetMapping("track/list")
    public WeiZiResult trackList(
            @RequestParam(value = "contentId", required = false) Long contentId,
            @RequestParam(value = "episodeId", required = false) Long episodeId,
            @RequestParam(value = "trackType", required = false) String trackType
    ) {
        if (ObjectUtil.isNull(contentId) && ObjectUtil.isNull(episodeId)) {
            return WeiZiResult.error("contentId和episodeId不可同时为空");
        }
        return WeiZiResult.success(mediaMetaService.listTracks(contentId, episodeId, trackType));
    }

    @PostMapping("track/save")
    public WeiZiResult trackSave(@RequestBody ContentMediaTrackParam param) {
        if (ObjectUtil.isNull(param) || (ObjectUtil.isNull(param.getContentId()) && ObjectUtil.isNull(param.getEpisodeId()))) {
            return WeiZiResult.error("contentId和episodeId不可同时为空");
        }
        if (ObjectUtil.isEmpty(param.getMovieMd5())) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        // 管理端仅允许新增字幕轨道，来源类型由服务层按文件名规则自动归类。
        param.setTrackType("SUBTITLE");
        Long trackId = mediaMetaService.saveTrack(param);
        return ObjectUtil.isNotNull(trackId) ? WeiZiResult.success("新增成功", trackId) : WeiZiResult.error("新增失败");
    }

    @PostMapping("track/update")
    public WeiZiResult trackUpdate(@RequestBody ContentMediaTrackParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getTrackId())) {
            return WeiZiResult.error("trackId不可为空");
        }
        return mediaMetaService.updateTrack(param) ? WeiZiResult.success("更新成功") : WeiZiResult.error("更新失败");
    }

    @PostMapping("track/delete")
    public WeiZiResult trackDelete(@RequestParam("trackId") Long trackId) {
        if (ObjectUtil.isNull(trackId)) {
            return WeiZiResult.error("trackId不可为空");
        }
        return mediaMetaService.deleteTrack(trackId) ? WeiZiResult.success("删除成功") : WeiZiResult.error("删除失败");
    }

    @GetMapping("playback/options")
    public WeiZiResult playbackOptions(
            @RequestParam(value = "contentId", required = false) Long contentId,
            @RequestParam(value = "episodeId", required = false) Long episodeId
    ) {
        if (ObjectUtil.isNull(contentId) && ObjectUtil.isNull(episodeId)) {
            return WeiZiResult.error("contentId和episodeId不可同时为空");
        }
        return WeiZiResult.success(mediaMetaService.getPlaybackOptions(contentId, episodeId));
    }

    @GetMapping("subtitle/vtt/{token}/{trackId}")
    public ResponseEntity<InputStreamResource> subtitleAsVtt(
            @PathVariable("token") String token,
            @PathVariable("trackId") Long trackId
    ) {
        return subtitleAsVttInternal(trackId);
    }

    @GetMapping("subtitle/vtt/{trackId}")
    public ResponseEntity<InputStreamResource> subtitleAsVttNoToken(
            @PathVariable("trackId") Long trackId
    ) {
        return subtitleAsVttInternal(trackId);
    }

    @GetMapping("subtitle/file/{token}/{trackId}")
    public ResponseEntity<InputStreamResource> subtitleRawFile(
            @PathVariable("token") String token,
            @PathVariable("trackId") Long trackId
    ) {
        return subtitleRawFileInternal(trackId);
    }

    @GetMapping("subtitle/file/{trackId}")
    public ResponseEntity<InputStreamResource> subtitleRawFileNoToken(
            @PathVariable("trackId") Long trackId
    ) {
        return subtitleRawFileInternal(trackId);
    }

    private ResponseEntity<InputStreamResource> subtitleAsVttInternal(Long trackId) {
        // 媒体元素请求对鉴权头兼容性较差，这里不强依赖token，按track存在性进行代理。
        if (ObjectUtil.isNull(trackId)) {
            return ResponseEntity.badRequest().build();
        }
        ContentMediaTrackPO trackPO = contentMediaTrackMapper.selectById(trackId);
        if (trackPO == null || ObjectUtil.isEmpty(trackPO.getFileName())) {
            return ResponseEntity.notFound().build();
        }
        if (!"SUBTITLE".equalsIgnoreCase(trackPO.getTrackType())) {
            return ResponseEntity.badRequest().build();
        }
        if (!("EXTERNAL".equalsIgnoreCase(trackPO.getSourceType()) || "INTERNAL".equalsIgnoreCase(trackPO.getSourceType()))) {
            return ResponseEntity.badRequest().build();
        }

        try (InputStream in = minioUtils.getFileStream(minioConfig.getBucketName(), trackPO.getFileName())) {
            if (in == null) {
                return ResponseEntity.notFound().build();
            }
            String lower = trackPO.getFileName().toLowerCase();
            byte[] bytes;
            if (lower.endsWith(".srt")) {
                bytes = srtToVtt(in).getBytes(StandardCharsets.UTF_8);
            } else if (lower.endsWith(".vtt")) {
                bytes = readAllBytes(in);
            } else {
                // 图片字幕/二进制字幕不走 vtt 接口。
                return ResponseEntity.badRequest().build();
            }
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("text/vtt; charset=utf-8"));
            return ResponseEntity.ok().headers(headers)
                    .body(new InputStreamResource(new ByteArrayInputStream(bytes)));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    private ResponseEntity<InputStreamResource> subtitleRawFileInternal(Long trackId) {
        if (ObjectUtil.isNull(trackId)) {
            return ResponseEntity.badRequest().build();
        }
        ContentMediaTrackPO trackPO = contentMediaTrackMapper.selectById(trackId);
        if (trackPO == null || ObjectUtil.isEmpty(trackPO.getFileName())) {
            return ResponseEntity.notFound().build();
        }
        if (!"SUBTITLE".equalsIgnoreCase(trackPO.getTrackType())) {
            return ResponseEntity.badRequest().build();
        }
        try {
            InputStream in = minioUtils.getFileStream(minioConfig.getBucketName(), trackPO.getFileName());
            if (in == null) {
                return ResponseEntity.notFound().build();
            }
            String fileName = trackPO.getFileName();
            String downloadName = fileName.contains("/") ? fileName.substring(fileName.lastIndexOf('/') + 1) : fileName;
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            headers.set(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadName + "\"");
            return ResponseEntity.ok().headers(headers).body(new InputStreamResource(in));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    private static byte[] readAllBytes(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static String srtToVtt(InputStream in) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("WEBVTT\n\n");
        try (BufferedReader br = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                // SRT time format 00:00:00,000 -> VTT 00:00:00.000
                if (line.contains("-->") && line.contains(",")) {
                    sb.append(line.replace(',', '.')).append('\n');
                } else {
                    sb.append(line).append('\n');
                }
            }
        }
        return sb.toString();
    }
}
