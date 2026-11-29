package com.weizi.common.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.weizi.common.domain.dto.ExtractedSubtitleDTO;
import com.weizi.common.constants.LogTagConstants;
import com.weizi.common.domain.enums.MediaFileTypeEnum;
import com.weizi.common.domain.dto.MovieDTO;
import com.weizi.common.domain.dto.dataParam.ContentMediaTrackParam;
import com.weizi.common.domain.dto.dataParam.MediaLanguageParam;
import com.weizi.common.domain.po.ContentMediaPO;
import com.weizi.common.domain.po.ContentMediaTrackPO;
import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.po.MediaLanguagePO;
import com.weizi.common.domain.po.SeriesEpisodePO;
import com.weizi.common.domain.vo.list.ContentMediaTrackVO;
import com.weizi.common.domain.vo.list.ContentPlaybackOptionVO;
import com.weizi.common.domain.vo.list.MediaStreamInfoVO;
import com.weizi.common.mapper.ContentMapper;
import com.weizi.common.mapper.ContentMediaTrackMapper;
import com.weizi.common.mapper.MediaLanguageMapper;
import com.weizi.common.mapper.SeriesEpisodeMapper;
import com.weizi.common.service.ContentMediaService;
import com.weizi.common.service.MediaMetaService;
import com.weizi.common.service.MovieService;
import com.weizi.common.taskProcessors.TranscodeTaskManager;
import com.weizi.common.utils.fileOperationUtils.FileOperationUtils;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.utils.MinioUtils;
import com.weizi.common.utils.imageutils.ImageUtils;
import com.weizi.common.utils.redis.RedisCacheUtil;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.stream.Collectors;

@Slf4j
@Service
public class MediaMetaServiceImpl implements MediaMetaService {

    private final MediaLanguageMapper mediaLanguageMapper;
    private final ContentMediaTrackMapper contentMediaTrackMapper;
    private final ContentMapper contentMapper;
    private final SeriesEpisodeMapper seriesEpisodeMapper;
    private final MovieService movieService;
    private final FileOperationUtils fileOperationUtils;
    private final TranscodeTaskManager transcodeTaskManager;
    private final MinioUtils minioUtils;
    private final MinioConfig minioConfig;
    private final ImageUtils imageUtils;
    private final RedisCacheUtil redisCacheUtil;
    private final ContentMediaService contentMediaService;
    private static final ConcurrentMap<String, Object> TRACK_PROBE_LOCK_MAP = new ConcurrentHashMap<>();
    private static final ConcurrentMap<String, Long> TRACK_PROBE_TS_MAP = new ConcurrentHashMap<>();
    private static final long TRACK_PROBE_INTERVAL_MS = 10 * 60 * 1000L;

    public MediaMetaServiceImpl(
            MediaLanguageMapper mediaLanguageMapper,
            ContentMediaTrackMapper contentMediaTrackMapper,
            ContentMapper contentMapper,
            SeriesEpisodeMapper seriesEpisodeMapper,
            MovieService movieService,
            FileOperationUtils fileOperationUtils,
            @Lazy TranscodeTaskManager transcodeTaskManager,
            MinioUtils minioUtils,
            MinioConfig minioConfig,
            ImageUtils imageUtils,
            RedisCacheUtil redisCacheUtil,
            ContentMediaService contentMediaService
    ) {
        this.mediaLanguageMapper = mediaLanguageMapper;
        this.contentMediaTrackMapper = contentMediaTrackMapper;
        this.contentMapper = contentMapper;
        this.seriesEpisodeMapper = seriesEpisodeMapper;
        this.movieService = movieService;
        this.fileOperationUtils = fileOperationUtils;
        this.transcodeTaskManager = transcodeTaskManager;
        this.minioUtils = minioUtils;
        this.minioConfig = minioConfig;
        this.imageUtils = imageUtils;
        this.redisCacheUtil = redisCacheUtil;
        this.contentMediaService = contentMediaService;
    }

    @Override
    public List<MediaLanguagePO> listLanguages(String languageCode, String languageName, Boolean enabled) {
        return mediaLanguageMapper.selectLanguageList(languageCode, languageName, enabled);
    }

    @Override
    public Long saveLanguage(MediaLanguageParam param) {
        MediaLanguagePO po = new MediaLanguagePO();
        BeanUtil.copyProperties(param, po);
        if (po.getSort() == null) {
            po.setSort(0);
        }
        if (po.getEnabled() == null) {
            po.setEnabled(true);
        }
        if (mediaLanguageMapper.insert(po) > 0) {
            return po.getLanguageId();
        }
        return null;
    }

    @Override
    public boolean updateLanguage(MediaLanguageParam param) {
        if (param == null || param.getLanguageId() == null) {
            return false;
        }
        MediaLanguagePO po = new MediaLanguagePO();
        BeanUtil.copyProperties(param, po);
        return mediaLanguageMapper.updateById(po) > 0;
    }

    @Override
    public boolean deleteLanguage(Long languageId) {
        if (languageId == null) {
            return false;
        }
        return mediaLanguageMapper.deleteById(languageId) > 0;
    }

    @Override
    public List<ContentMediaTrackVO> listTracks(Long contentId, Long episodeId, String trackType) {
        return contentMediaTrackMapper.selectTrackList(contentId, episodeId, normalizeTrackType(trackType));
    }

    @Override
    public Long saveTrack(ContentMediaTrackParam param) {
        ContentMediaTrackPO po = new ContentMediaTrackPO();
        BeanUtil.copyProperties(param, po);
        // 管理端新增轨道仅支持字幕。
        po.setTrackType("SUBTITLE");
        normalizeTrack(po);
        fillTrackNames(po);
        if (po.getSort() == null) {
            po.setSort(0);
        }
        if (po.getIsDefault() == null) {
            po.setIsDefault(false);
        }
        if (po.getStatus() == null || po.getStatus().isBlank()) {
            po.setStatus("ENABLED");
        }
        if (contentMediaTrackMapper.insert(po) > 0) {
            return po.getTrackId();
        }
        return null;
    }

    @Override
    public boolean updateTrack(ContentMediaTrackParam param) {
        if (param == null || param.getTrackId() == null) {
            return false;
        }
        ContentMediaTrackPO po = new ContentMediaTrackPO();
        BeanUtil.copyProperties(param, po);
        if (ObjectUtil.isNotNull(po.getTrackType())) {
            po.setTrackType("SUBTITLE");
        }
        normalizeTrack(po);
        fillTrackNames(po);
        return contentMediaTrackMapper.updateById(po) > 0;
    }

    @Override
    public boolean deleteTrack(Long trackId) {
        if (trackId == null) {
            return false;
        }
        ContentMediaTrackPO po = contentMediaTrackMapper.selectById(trackId);
        if (po != null
                && "SUBTITLE".equalsIgnoreCase(po.getTrackType())
                && po.getFileName() != null
                && !po.getFileName().isBlank()) {
            minioUtils.removeFile(minioConfig.getBucketName(), po.getFileName());
        }
        return contentMediaTrackMapper.deleteById(trackId) > 0;
    }

    @Override
    public ContentPlaybackOptionVO getPlaybackOptions(Long contentId, Long episodeId) {
        ContentPlaybackOptionVO vo = new ContentPlaybackOptionVO();
        vo.setContentId(contentId);
        vo.setEpisodeId(episodeId);
        vo.setPlayable(false);
        vo.setReason("未绑定可播放视频");

        List<String> movieMd5List = resolveMovieMd5List(contentId, episodeId);
        Map<String, MovieDTO> movieMap = new HashMap<>();
        for (String md5 : movieMd5List) {
            movieMap.put(md5, movieService.selectByMovieMd5(md5));
        }
        movieMd5List.sort(Comparator.comparingInt(md5 -> {
            MovieDTO dto = movieMap.get(md5);
            if (dto == null) return 2;
            if (MediaFileTypeEnum.from(dto.getFileType()).isVideo()) return 0;
            return 1;
        }));
        vo.setMovieMd5List(movieMd5List);

        if (ObjectUtil.isNotNull(episodeId)) {
            SeriesEpisodePO episodePO = seriesEpisodeMapper.selectById(episodeId);
            if (episodePO != null) {
                ContentPO contentPO = contentMapper.selectById(episodePO.getContentId());
                vo.setPlaybackType("EPISODE");
                vo.setContentType(contentPO != null ? contentPO.getContentType() : null);
                vo.setContentTitle(contentPO != null ? contentPO.getTitle() : null);
                vo.setEpisodeTitle(episodePO.getEpisodeTitle());
                vo.setEpisodeNo(episodePO.getEpisodeNo());
                vo.setSourceType(contentPO != null ? contentPO.getSourceType() : null);
                // 剧集未单独设置时，继承整部内容的播放策略
                vo.setIsVipOnly(ObjectUtil.defaultIfNull(episodePO.getIsVipOnly(),
                        contentPO != null ? contentPO.getIsVipOnly() : Boolean.FALSE));
                vo.setTrialSeconds(ObjectUtil.defaultIfNull(episodePO.getTrialSeconds(),
                        contentPO != null ? contentPO.getTrialSeconds() : null));
                vo.setMaxSourceResolution(StrUtil.isNotBlank(episodePO.getMaxSourceResolution())
                        ? episodePO.getMaxSourceResolution()
                        : (contentPO != null ? contentPO.getMaxSourceResolution() : null));
            }
        } else if (ObjectUtil.isNotNull(contentId)) {
            ContentPO contentPO = contentMapper.selectById(contentId);
            if (contentPO != null) {
                vo.setPlaybackType("CONTENT");
                vo.setContentType(contentPO.getContentType());
                vo.setContentTitle(contentPO.getTitle());
                vo.setSourceType(contentPO.getSourceType());
                vo.setIsVipOnly(contentPO.getIsVipOnly());
                vo.setTrialSeconds(contentPO.getTrialSeconds());
                vo.setMaxSourceResolution(contentPO.getMaxSourceResolution());
            }
        }

        boolean playable = false;
        for (String movieMd5 : movieMd5List) {
            MovieDTO movieDTO = movieMap.get(movieMd5);
            if (movieDTO == null || !MediaFileTypeEnum.from(movieDTO.getFileType()).isVideo()) {
                continue;
            }
            // 必须用 isSliceComplete（含 init 初始化段）而非仅 isM3u8Ready（只看 master），
            // 否则缺 init 段的“半截产物”会被误判为可播放，且不会触发自愈重转码。
            boolean m3u8Ready = fileOperationUtils.isSliceComplete(movieDTO.getMovieMd5());
            boolean playerFlag = Boolean.TRUE.equals(movieDTO.getIsPlayer());

            if (!playerFlag && m3u8Ready) {
                movieService.updateIsPlayerByMovieMd5(movieDTO.getMovieMd5());
                playerFlag = true;
            }

            if (!playerFlag && !m3u8Ready) {
                String objectName = movieDTO.getMovieMd5() + "." + movieDTO.getFileType();
                transcodeTaskManager.enqueue(movieDTO.getMovieMd5(), objectName, movieDTO.getAdminId(), 0);
            }

            if (playerFlag || m3u8Ready) {
                playable = true;
                break;
            }
        }
        vo.setPlayable(playable);
        vo.setReason(playable ? "可播放" : "视频转码未完成或未绑定");

        // Ensure uploaded subtitle files are materialized as EXTERNAL tracks for current owner.
        ensureUploadedSubtitleTracks(contentId, episodeId, movieMd5List, movieMap);

        // Keep playback/options fast: do NOT perform ffmpeg extraction here.
        // Embedded subtitle extraction is executed during transcode completion/manual sync.
        // Doing extraction on this hot path can cause frontend timeout and appear as "不可播放".

        // Do not block playback/options with ffprobe probing; this endpoint is used by list page
        // and must return quickly, otherwise frontend timeout may mark playable as false.

        // 仅返回当前绑定且启用的轨道，避免历史遗留md5的脏数据干扰播放器
        Set<String> boundMd5Set = new HashSet<>(movieMd5List);
        List<ContentMediaTrackVO> allTracks = new ArrayList<>(contentMediaTrackMapper.selectTrackList(contentId, episodeId, null));
        List<ContentMediaTrackVO> activeTracks = allTracks.stream()
                .filter(i -> "ENABLED".equalsIgnoreCase(i.getStatus()))
                .filter(i -> i.getMovieMd5() != null && boundMd5Set.contains(i.getMovieMd5()))
                .toList();

        List<ContentMediaTrackVO> audioTracks = new ArrayList<>(activeTracks.stream()
                .filter(i -> "AUDIO".equalsIgnoreCase(i.getTrackType()))
                .toList());

        List<ContentMediaTrackVO> subtitleTracks = new ArrayList<>(activeTracks.stream()
                .filter(i -> "SUBTITLE".equalsIgnoreCase(i.getTrackType()))
                .toList());

        hydrateInternalSubtitleUrls(subtitleTracks);
        hydrateExternalSubtitleUrls(subtitleTracks);

        appendUploadedExternalSubtitleTracks(movieMd5List, movieMap, subtitleTracks);

        // 修复：此前这里被写成 List.of()，把上面已筛选好的 audioTracks 丢弃，
        // 导致播放器永远拿不到音轨列表，"多音轨切换"功能形同虚设。
        // 音轨与字幕来源一致（content_media_track 中 ENABLED 且绑定当前 md5 的记录），
        // 若影片本身只有单音轨/无音轨记录，这里自然为空，由前端自行隐藏切换器。
        vo.setAudioTracks(audioTracks);
        vo.setSubtitleTracks(subtitleTracks);
        return vo;
    }

    @Override
    public ContentPlaybackOptionVO getPlaybackOptionsByMovieMd5(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return null;
        }
        List<Long> contentIds = contentMediaService.listOwnerIdsByMovieMd5(ContentMediaPO.OWNER_CONTENT, movieMd5);
        if (contentIds != null && !contentIds.isEmpty()) {
            return getPlaybackOptions(contentIds.get(0), null);
        }
        List<Long> episodeIds = contentMediaService.listOwnerIdsByMovieMd5(ContentMediaPO.OWNER_EPISODE, movieMd5);
        if (episodeIds != null && !episodeIds.isEmpty()) {
            return getPlaybackOptions(null, episodeIds.get(0));
        }
        return null;
    }

    private List<String> resolveMovieMd5List(Long contentId, Long episodeId) {
        List<String> md5List = new ArrayList<>();
        if (episodeId != null) {
            md5List.addAll(contentMediaService.listMovieMd5(episodeId, ContentMediaPO.OWNER_EPISODE));
        }
        if (md5List.isEmpty() && contentId != null) {
            md5List.addAll(contentMediaService.listMovieMd5(contentId, ContentMediaPO.OWNER_CONTENT));
        }
        return md5List;
    }

    private void normalizeTrack(ContentMediaTrackPO po) {
        if (po == null) {
            return;
        }
        po.setTrackType("SUBTITLE");
        // 来源类型按文件名自动判定：提取得到 subtitles 为 EXTERNAL。
        po.setSourceType("EXTERNAL");
        if (ObjectUtil.isNull(po.getLanguageCode()) && ObjectUtil.isNotNull(po.getLanguageId())) {
            MediaLanguagePO languagePO = mediaLanguageMapper.selectById(po.getLanguageId());
            if (languagePO != null) {
                po.setLanguageCode(languagePO.getLanguageCode());
            }
        }
    }

    private void fillTrackNames(ContentMediaTrackPO po) {
        if (po == null) {
            return;
        }
        // Backward compatibility: old payload may still send trackLabel only.
        if (ObjectUtil.isEmpty(po.getCustomName()) && ObjectUtil.isNotEmpty(po.getTrackLabel())) {
            po.setCustomName(po.getTrackLabel());
        }
        if (ObjectUtil.isNotEmpty(po.getCustomName())) {
            po.setTrackLabel(po.getCustomName());
        }
    }

    private String normalizeTrackType(String trackType) {
        if (trackType == null) {
            return null;
        }
        return trackType.trim().toUpperCase(Locale.ROOT);
    }

    @Override
    public int syncInternalTracksForMovie(String movieMd5) {
        // 关闭音轨表同步，播放以单一音轨输出为准。
        return 0;
    }

    private int syncInternalTracksForOwner(Long contentId, Long episodeId, String movieMd5, List<MediaStreamInfoVO> streamInfos) {
        List<ContentMediaTrackVO> tracks = contentMediaTrackMapper.selectTrackList(contentId, episodeId, null);
        List<ContentMediaTrackVO> internalTracks = tracks.stream()
                .filter(t -> "INTERNAL".equalsIgnoreCase(t.getSourceType()))
                .filter(t -> movieMd5.equals(t.getMovieMd5()))
                .toList();

        Map<String, List<ContentMediaTrackVO>> grouped = internalTracks.stream()
                .collect(Collectors.groupingBy(t -> t.getMovieMd5() + "|" + t.getTrackType() + "|" + (t.getTrackIndex() == null ? -1 : t.getTrackIndex())));

        for (List<ContentMediaTrackVO> same : grouped.values()) {
            if (same.size() <= 1) {
                continue;
            }
            same.sort(Comparator.comparing(ContentMediaTrackVO::getTrackId));
            for (int i = 1; i < same.size(); i++) {
                contentMediaTrackMapper.deleteById(same.get(i).getTrackId());
            }
        }

        Set<String> expected = streamInfos.stream()
                .map(s -> movieMd5 + "|" + s.getTrackType() + "|" + (s.getStreamIndex() == null ? -1 : s.getStreamIndex()))
                .collect(Collectors.toSet());

        List<ContentMediaTrackVO> afterDedup = contentMediaTrackMapper.selectTrackList(contentId, episodeId, null).stream()
                .filter(t -> "INTERNAL".equalsIgnoreCase(t.getSourceType()))
                .filter(t -> movieMd5.equals(t.getMovieMd5()))
                .toList();

        for (ContentMediaTrackVO track : afterDedup) {
            String key = movieMd5 + "|" + track.getTrackType() + "|" + (track.getTrackIndex() == null ? -1 : track.getTrackIndex());
            if (!expected.contains(key)) {
                contentMediaTrackMapper.deleteById(track.getTrackId());
            }
        }

        Set<String> exists = contentMediaTrackMapper.selectTrackList(contentId, episodeId, null).stream()
                .filter(t -> "INTERNAL".equalsIgnoreCase(t.getSourceType()))
                .filter(t -> movieMd5.equals(t.getMovieMd5()))
                .map(t -> t.getMovieMd5() + "|" + t.getTrackType() + "|" + (t.getTrackIndex() == null ? -1 : t.getTrackIndex()))
                .collect(Collectors.toSet());

        int inserted = 0;
        for (MediaStreamInfoVO stream : streamInfos) {
            String key = movieMd5 + "|" + stream.getTrackType() + "|" + (stream.getStreamIndex() == null ? -1 : stream.getStreamIndex());
            if (exists.contains(key)) {
                continue;
            }
            ContentMediaTrackPO po = new ContentMediaTrackPO();
            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            po.setMovieMd5(movieMd5);
            po.setTrackType("SUBTITLE");
            po.setSourceType("INTERNAL");
            po.setTrackIndex(stream.getStreamIndex());
            po.setLanguageCode(stream.getLanguageCode());
            po.setOriginalName(stream.getTrackLabel());
            po.setTrackLabel(stream.getTrackLabel());
            po.setIsDefault(false);
            po.setSort(0);
            po.setStatus("ENABLED");
            contentMediaTrackMapper.insert(po);
            inserted++;
            exists.add(key);
        }
        return inserted;
    }

    @Override
    public int syncExtractedSubtitleTracksForMovie(String movieMd5, String fileType) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return 0;
        }
        List<ExtractedSubtitleDTO> extracted = fileOperationUtils.extractEmbeddedSubtitles(movieMd5, fileType);
        if (extracted == null || extracted.isEmpty()) {
            log.info("{} 内置字幕提取为空: movieMd5={}, fileType={}", LogTagConstants.SUBTITLE, movieMd5, fileType);
            return 0;
        }
        List<Long> contentIds = contentMediaService.listOwnerIdsByMovieMd5(ContentMediaPO.OWNER_CONTENT, movieMd5);
        List<Long> episodeIds = contentMediaService.listOwnerIdsByMovieMd5(ContentMediaPO.OWNER_EPISODE, movieMd5);
        log.info("{} 内置字幕同步目标: movieMd5={}, extracted={}, contentIds={}, episodeIds={}",
                LogTagConstants.SUBTITLE,
                movieMd5,
                extracted.size(),
                contentIds == null ? 0 : contentIds.size(),
                episodeIds == null ? 0 : episodeIds.size());
        int changed = 0;

        if (contentIds != null) {
            for (Long contentId : contentIds) {
                changed += upsertExtractedSubtitleTracks(contentId, null, movieMd5, extracted);
            }
        }
        if (episodeIds != null) {
            for (Long episodeId : episodeIds) {
                changed += upsertExtractedSubtitleTracks(null, episodeId, movieMd5, extracted);
            }
        }
        log.info("{} 内置字幕同步结果: movieMd5={}, changed={}", LogTagConstants.SUBTITLE, movieMd5, changed);
        return changed;
    }

    private int upsertExtractedSubtitleTracks(Long contentId, Long episodeId, String movieMd5, List<ExtractedSubtitleDTO> extracted) {
        List<ContentMediaTrackVO> tracks = contentMediaTrackMapper.selectTrackList(contentId, episodeId, "SUBTITLE");
        if (tracks == null) {
            tracks = List.of();
        }
        Set<String> expected = extracted.stream()
                .map(i -> i.getObjectName() + "|" + (i.getStreamIndex() == null ? -1 : i.getStreamIndex()))
                .collect(Collectors.toSet());
        int changed = 0;

        for (ContentMediaTrackVO t : tracks) {
            if (!movieMd5.equals(t.getMovieMd5())) {
                continue;
            }
            String fileName = t.getFileName();
            boolean managed = fileName != null && fileName.contains("/subtitles/");
            if (!managed) {
                continue;
            }
            String key = fileName + "|" + (t.getTrackIndex() == null ? -1 : t.getTrackIndex());
            if (!expected.contains(key)) {
                minioUtils.removeFile(minioConfig.getBucketName(), fileName);
                contentMediaTrackMapper.deleteById(t.getTrackId());
                changed++;
            }
        }

        tracks = contentMediaTrackMapper.selectTrackList(contentId, episodeId, "SUBTITLE");
        if (tracks == null) {
            tracks = List.of();
        }

        for (ExtractedSubtitleDTO dto : extracted) {
            String objectName = dto.getObjectName();
            Integer streamIndex = dto.getStreamIndex();
            boolean exactExists = tracks.stream().anyMatch(t ->
                    movieMd5.equals(t.getMovieMd5())
                            && objectName.equals(t.getFileName())
                            && Objects.equals(streamIndex, t.getTrackIndex())
            );
            if (exactExists) {
                continue;
            }

            ContentMediaTrackVO placeholder = tracks.stream()
                    .filter(t -> movieMd5.equals(t.getMovieMd5()))
                    .filter(t -> Objects.equals(streamIndex, t.getTrackIndex()))
                    .filter(t -> t.getFileName() == null || t.getFileName().isBlank() || !t.getFileName().contains("/subtitles/"))
                    .findFirst()
                    .orElse(null);

            if (placeholder != null) {
                ContentMediaTrackPO update = new ContentMediaTrackPO();
                update.setTrackId(placeholder.getTrackId());
                update.setTrackType("SUBTITLE");
                update.setSourceType("EXTERNAL");
                update.setMovieMd5(movieMd5);
                update.setTrackIndex(streamIndex);
                update.setLanguageCode(dto.getLanguageCode());
                update.setTrackLabel(dto.getTrackLabel());
                update.setOriginalName(dto.getTrackLabel());
                update.setFileName(objectName);
                update.setStatus("ENABLED");
                update.setSort(streamIndex == null ? 0 : streamIndex);
                update.setIsDefault(false);
                if (contentMediaTrackMapper.updateById(update) > 0) {
                    changed++;
                    tracks = contentMediaTrackMapper.selectTrackList(contentId, episodeId, "SUBTITLE");
                    if (tracks == null) {
                        tracks = List.of();
                    }
                }
                continue;
            }

            ContentMediaTrackPO po = new ContentMediaTrackPO();
            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            po.setMovieMd5(movieMd5);
            po.setTrackType("SUBTITLE");
            po.setSourceType("EXTERNAL");
            po.setTrackIndex(streamIndex);
            po.setLanguageCode(dto.getLanguageCode());
            po.setTrackLabel(dto.getTrackLabel());
            po.setOriginalName(dto.getTrackLabel());
            po.setFileName(objectName);
            po.setStatus("ENABLED");
            po.setSort(streamIndex == null ? 0 : streamIndex);
            po.setIsDefault(false);
            if (contentMediaTrackMapper.insert(po) > 0) {
                changed++;
                tracks = contentMediaTrackMapper.selectTrackList(contentId, episodeId, "SUBTITLE");
            }
        }
        return changed;
    }

    private void hydrateExternalSubtitleUrls(List<ContentMediaTrackVO> subtitleTracks) {
        for (ContentMediaTrackVO t : subtitleTracks) {
            if (t.getFileUrl() != null && !t.getFileUrl().isBlank()) {
                continue;
            }
            if (t.getFileName() == null || t.getFileName().isBlank()) {
                continue;
            }
            try {
                String url = imageUtils.buildObjectUrl(minioConfig.getBucketName(), t.getFileName());
                t.setFileUrl(url);
            } catch (Exception e) {
                log.warn("生成字幕URL失败 fileName={}", t.getFileName());
            }
        }
    }

    private void hydrateInternalSubtitleUrls(List<ContentMediaTrackVO> subtitleTracks) {
        for (ContentMediaTrackVO t : subtitleTracks) {
            if (!"INTERNAL".equalsIgnoreCase(t.getSourceType())) {
                continue;
            }
            if (t.getTrackId() == null) {
                continue;
            }
            String fileName = t.getFileName();
            if (fileName == null || fileName.isBlank()) {
                continue;
            }
            String lower = fileName.toLowerCase(Locale.ROOT);
            if (lower.endsWith(".vtt") || lower.endsWith(".srt") || lower.endsWith(".ass") || lower.endsWith(".ssa")) {
                t.setFileUrl("/api/admin/media-meta/subtitle/vtt/" + t.getTrackId());
            } else {
                t.setFileUrl("/api/admin/media-meta/subtitle/file/" + t.getTrackId());
            }
        }
    }

    private void appendInternalTracksFromFfprobe(Long contentId, Long episodeId, List<String> movieMd5List) {
        String lockKey = (contentId == null ? 0 : contentId) + ":" + (episodeId == null ? 0 : episodeId);
        Object lock = TRACK_PROBE_LOCK_MAP.computeIfAbsent(lockKey, k -> new Object());
        synchronized (lock) {
            List<ContentMediaTrackVO> allTracks = new ArrayList<>(contentMediaTrackMapper.selectTrackList(contentId, episodeId, null));
            Set<String> exists = new HashSet<>();
            for (ContentMediaTrackVO track : allTracks) {
                if (!"INTERNAL".equalsIgnoreCase(track.getSourceType())) {
                    continue;
                }
                exists.add(track.getMovieMd5() + "|" + track.getTrackType() + "|" + track.getTrackIndex());
            }
            for (String movieMd5 : movieMd5List) {
                MovieDTO movieDTO = movieService.selectByMovieMd5(movieMd5);
                if (movieDTO == null) {
                    continue;
                }
                if (!MediaFileTypeEnum.from(movieDTO.getFileType()).isVideo()) {
                    // 外挂字幕文件不做内置轨道探测，避免错误写入INTERNAL字幕
                    continue;
                }
                Long lastProbeTs = TRACK_PROBE_TS_MAP.get(movieMd5);
                if (lastProbeTs != null && (System.currentTimeMillis() - lastProbeTs) < TRACK_PROBE_INTERVAL_MS) {
                    continue;
                }
                TRACK_PROBE_TS_MAP.put(movieMd5, System.currentTimeMillis());
                List<MediaStreamInfoVO> streamInfos = fileOperationUtils.probeInternalTracksFromSource(movieMd5, movieDTO.getFileType());
                if (streamInfos == null || streamInfos.isEmpty()) {
                    continue;
                }
                for (MediaStreamInfoVO stream : streamInfos) {
                    String key = movieMd5 + "|" + stream.getTrackType() + "|" + stream.getStreamIndex();
                    if (exists.contains(key)) {
                        continue;
                    }
                    ContentMediaTrackPO po = new ContentMediaTrackPO();
                    po.setContentId(contentId);
                    po.setEpisodeId(episodeId);
                    po.setMovieMd5(movieMd5);
                    po.setTrackType(stream.getTrackType());
                    po.setSourceType("INTERNAL");
                    po.setTrackIndex(stream.getStreamIndex());
                    po.setLanguageCode(stream.getLanguageCode());
                    po.setOriginalName(stream.getTrackLabel());
                    po.setTrackLabel(stream.getTrackLabel());
                    po.setIsDefault(false);
                    po.setSort(0);
                    po.setStatus("ENABLED");
                    contentMediaTrackMapper.insert(po);
                    exists.add(key);
                }
            }
        }
    }

    private void appendUploadedExternalSubtitleTracks(
            List<String> movieMd5List,
            Map<String, MovieDTO> movieMap,
            List<ContentMediaTrackVO> subtitleTracks
    ) {
        Set<String> existingExternalMd5 = subtitleTracks.stream()
                .filter(i -> "EXTERNAL".equalsIgnoreCase(i.getSourceType()))
                .map(ContentMediaTrackVO::getMovieMd5)
                .filter(ObjectUtil::isNotEmpty)
                .collect(Collectors.toSet());

        for (String movieMd5 : movieMd5List) {
            if (existingExternalMd5.contains(movieMd5)) {
                continue;
            }
            MovieDTO movieDTO = movieMap.get(movieMd5);
            if (movieDTO == null) {
                continue;
            }
            MediaFileTypeEnum fileTypeEnum = MediaFileTypeEnum.from(movieDTO.getFileType());
            if (fileTypeEnum.isVideo()) {
                continue;
            }
            if (!(fileTypeEnum == MediaFileTypeEnum.SRT || fileTypeEnum == MediaFileTypeEnum.ASS || fileTypeEnum == MediaFileTypeEnum.VTT)) {
                continue;
            }
            String objectName = movieDTO.getMovieMd5() + "." + movieDTO.getFileType();
            String fileUrl;
            try {
                fileUrl = imageUtils.buildObjectUrl(minioConfig.getBucketName(), objectName);
            } catch (Exception e) {
                log.warn("生成外挂字幕预签名URL失败，movieMd5={}, objectName={}", movieMd5, objectName);
                continue;
            }

            ContentMediaTrackVO external = new ContentMediaTrackVO();
            external.setMovieMd5(movieMd5);
            external.setTrackType("SUBTITLE");
            external.setSourceType("EXTERNAL");
            external.setOriginalName(movieDTO.getMovieName());
            external.setTrackLabel(movieDTO.getMovieName());
            external.setDisplayName(movieDTO.getMovieName());
            external.setFileName(objectName);
            external.setFileUrl(fileUrl);
            external.setStatus("ENABLED");
            external.setIsDefault(false);
            external.setSort(0);
            subtitleTracks.add(external);
            existingExternalMd5.add(movieMd5);
        }
    }

    private void ensureUploadedSubtitleTracks(
            Long contentId,
            Long episodeId,
            List<String> movieMd5List,
            Map<String, MovieDTO> movieMap
    ) {
        if ((contentId == null && episodeId == null) || movieMd5List == null || movieMd5List.isEmpty()) {
            return;
        }
        List<ContentMediaTrackVO> existing = contentMediaTrackMapper.selectTrackList(contentId, episodeId, "SUBTITLE");
        Set<String> keySet = existing.stream()
                .filter(i -> "EXTERNAL".equalsIgnoreCase(i.getSourceType()))
                .map(i -> (i.getMovieMd5() == null ? "" : i.getMovieMd5()) + "|" + (i.getFileName() == null ? "" : i.getFileName()))
                .collect(Collectors.toSet());

        for (String md5 : movieMd5List) {
            MovieDTO dto = movieMap.get(md5);
            if (dto == null) {
                continue;
            }
            MediaFileTypeEnum typeEnum = MediaFileTypeEnum.from(dto.getFileType());
            if (!(typeEnum == MediaFileTypeEnum.SRT || typeEnum == MediaFileTypeEnum.ASS || typeEnum == MediaFileTypeEnum.VTT)) {
                continue;
            }
            String objectName = dto.getMovieMd5() + "." + dto.getFileType();
            String key = dto.getMovieMd5() + "|" + objectName;
            if (keySet.contains(key)) {
                continue;
            }
            ContentMediaTrackPO po = new ContentMediaTrackPO();
            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            po.setMovieMd5(dto.getMovieMd5());
            po.setTrackType("SUBTITLE");
            po.setSourceType("EXTERNAL");
            po.setTrackIndex(0);
            po.setOriginalName(dto.getMovieName());
            po.setTrackLabel(dto.getMovieName());
            po.setFileName(objectName);
            po.setStatus("ENABLED");
            po.setSort(0);
            po.setIsDefault(false);
            fillSubtitleLanguageFromCache(dto.getMovieMd5(), po);
            if (contentMediaTrackMapper.insert(po) > 0) {
                keySet.add(key);
            }
        }
    }

    private void fillSubtitleLanguageFromCache(String movieMd5, ContentMediaTrackPO po) {
        if (movieMd5 == null || movieMd5.isBlank() || po == null) {
            return;
        }
        String langIdText = redisCacheUtil.getCacheMapValue("movieSubtitleLanguageId", movieMd5);
        if (langIdText == null || langIdText.isBlank()) {
            return;
        }
        try {
            Long languageId = Long.parseLong(langIdText.trim());
            po.setLanguageId(languageId);
            MediaLanguagePO lang = mediaLanguageMapper.selectById(languageId);
            if (lang != null) {
                po.setLanguageCode(lang.getLanguageCode());
            }
        } catch (Exception ignore) {
            // ignore invalid cached values
        }
    }
}
