package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.ContentParam;
import com.weizi.common.domain.dto.dataParam.SeriesEpisodeParam;
import com.weizi.common.domain.dto.dataParam.EpisodeSortItemParam;
import com.weizi.common.domain.dto.pageParam.ContentPageParamDTO;
import com.weizi.common.domain.dto.pageParam.SeriesEpisodePageParamDTO;
import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.po.SeriesEpisodePO;
import com.weizi.common.domain.vo.list.ContentVO;
import com.weizi.common.domain.vo.list.SeriesEpisodeVO;
import com.weizi.common.response.WeiZiPageResult;

import java.util.List;

public interface ContentService {
    Long saveContent(ContentParam param);

    boolean updateContent(ContentParam param);

    ContentPO getContentById(Long contentId);

    WeiZiPageResult<ContentVO> pageContent(ContentPageParamDTO paramDTO);

    // 前台展示用：返回已发布且未删除的 ContentPO 分页（含 mainPosterUrl 等展示字段，调用方需自行转显示URL）
    WeiZiPageResult<ContentPO> frontendContentList(ContentPageParamDTO paramDTO);

    Long saveEpisode(SeriesEpisodeParam param);

    boolean updateEpisode(SeriesEpisodeParam param);

    SeriesEpisodePO getEpisodeById(Long episodeId);

    WeiZiPageResult<SeriesEpisodeVO> pageEpisode(SeriesEpisodePageParamDTO paramDTO);

    boolean sortEpisode(List<EpisodeSortItemParam> sortItems);

    boolean markContentReviewStatus(Long contentId, String publishStatus, String latestReviewStatus);

    boolean markEpisodeReviewStatus(Long episodeId, String publishStatus, String latestReviewStatus);

    boolean deleteContent(Long contentId);
}
