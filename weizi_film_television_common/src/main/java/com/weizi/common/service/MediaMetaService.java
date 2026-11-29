package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.ContentMediaTrackParam;
import com.weizi.common.domain.dto.dataParam.MediaLanguageParam;
import com.weizi.common.domain.vo.list.ContentMediaTrackVO;
import com.weizi.common.domain.vo.list.ContentPlaybackOptionVO;
import com.weizi.common.domain.po.MediaLanguagePO;

import java.util.List;

public interface MediaMetaService {
    List<MediaLanguagePO> listLanguages(String languageCode, String languageName, Boolean enabled);

    Long saveLanguage(MediaLanguageParam param);

    boolean updateLanguage(MediaLanguageParam param);

    boolean deleteLanguage(Long languageId);

    List<ContentMediaTrackVO> listTracks(Long contentId, Long episodeId, String trackType);

    Long saveTrack(ContentMediaTrackParam param);

    boolean updateTrack(ContentMediaTrackParam param);

    boolean deleteTrack(Long trackId);

    ContentPlaybackOptionVO getPlaybackOptions(Long contentId, Long episodeId);

    /**
     * 用户前台按 movieMd5 直接获取播放能力（字幕/音轨/可播放状态）。
     * 通过 content_media 关联表反查 contentId 或 episodeId 后复用既有逻辑。
     */
    ContentPlaybackOptionVO getPlaybackOptionsByMovieMd5(String movieMd5);

    int syncInternalTracksForMovie(String movieMd5);

    int syncExtractedSubtitleTracksForMovie(String movieMd5, String fileType);
}
