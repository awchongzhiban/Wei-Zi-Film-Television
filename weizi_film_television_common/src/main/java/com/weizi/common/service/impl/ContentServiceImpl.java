package com.weizi.common.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.dto.dataParam.ContentParam;
import com.weizi.common.domain.dto.dataParam.EpisodeSortItemParam;
import com.weizi.common.domain.dto.dataParam.SeriesEpisodeParam;
import com.weizi.common.domain.dto.pageParam.ContentPageParamDTO;
import com.weizi.common.domain.dto.pageParam.SeriesEpisodePageParamDTO;
import com.weizi.common.domain.po.ContentMediaPO;
import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.po.SeriesEpisodePO;
import com.weizi.common.domain.vo.list.ContentVO;
import com.weizi.common.domain.vo.list.SeriesEpisodeVO;
import com.weizi.common.mapper.ContentMapper;
import com.weizi.common.mapper.ContentMediaTrackMapper;
import com.weizi.common.mapper.ReviewLogMapper;
import com.weizi.common.mapper.ReviewTaskMapper;
import com.weizi.common.mapper.SeriesEpisodeMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.service.ContentMediaService;
import com.weizi.common.service.ContentService;
import com.weizi.common.service.MovieService;
import com.weizi.common.utils.PageParamUtil;
import com.weizi.common.utils.MinioUtils;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ContentServiceImpl implements ContentService {
    private final ContentMapper contentMapper;
    private final SeriesEpisodeMapper seriesEpisodeMapper;
    private final ContentMediaTrackMapper contentMediaTrackMapper;
    private final ReviewTaskMapper reviewTaskMapper;
    private final ReviewLogMapper reviewLogMapper;
    private final MovieService movieService;
    private final MinioUtils minioUtils;
    private final MinioConfig minioConfig;
    private final ContentMediaService contentMediaService;

    public ContentServiceImpl(
            ContentMapper contentMapper,
            SeriesEpisodeMapper seriesEpisodeMapper,
            ContentMediaTrackMapper contentMediaTrackMapper,
            ReviewTaskMapper reviewTaskMapper,
            ReviewLogMapper reviewLogMapper,
            MovieService movieService,
            MinioUtils minioUtils,
            MinioConfig minioConfig,
            ContentMediaService contentMediaService
    ) {
        this.contentMapper = contentMapper;
        this.seriesEpisodeMapper = seriesEpisodeMapper;
        this.contentMediaTrackMapper = contentMediaTrackMapper;
        this.reviewTaskMapper = reviewTaskMapper;
        this.reviewLogMapper = reviewLogMapper;
        this.movieService = movieService;
        this.minioUtils = minioUtils;
        this.minioConfig = minioConfig;
        this.contentMediaService = contentMediaService;
    }

    @Override
    public Long saveContent(ContentParam param) {
        ContentPO po = new ContentPO();
        BeanUtil.copyProperties(param, po);
        // 素材地址统一存储为「对象路径」（不含主机/桶前缀），展示时再拼接可访问 URL
        po.setMainPosterUrl(toStoredPath(param.getMainPosterUrl(), minioConfig.getBucketNameMovieMainPoster()));
        po.setTrailerUrl(toStoredPath(param.getTrailerUrl(), minioConfig.getBucketNameMoviePoster()));
        po.setPosterGalleryJson(toStoredGallery(param.getPosterGalleryJson()));
        Long adminId = WeiZiSecurityUtil.getAdminId();
        po.setCreatorAdminId(adminId);
        po.setUploaderAdminId(adminId);
        po.setUpdaterAdminId(adminId);
        po.setPublishStatus("DRAFT");
        po.setLatestReviewStatus("NONE");
        if (ObjectUtil.isNull(po.getTrialSeconds())) {
            po.setTrialSeconds(300);
        }
        if (ObjectUtil.isNull(po.getIsVipOnly())) {
            po.setIsVipOnly(false);
        }
        if (contentMapper.insert(po) > 0) {
            if (ObjectUtil.isNotNull(param.getUploadedMovieMd5List())) {
                contentMediaService.syncMovieMd5(po.getContentId(), ContentMediaPO.OWNER_CONTENT, param.getUploadedMovieMd5List());
            }
            return po.getContentId();
        }
        return null;
    }

    @Override
    public boolean updateContent(ContentParam param) {
        if (ObjectUtil.isNull(param.getContentId())) return false;
        ContentPO po = new ContentPO();
        BeanUtil.copyProperties(param, po);
        // 素材地址统一存储为「对象路径」，避免把 MinIO 主机地址写死进数据库
        po.setMainPosterUrl(toStoredPath(param.getMainPosterUrl(), minioConfig.getBucketNameMovieMainPoster()));
        po.setTrailerUrl(toStoredPath(param.getTrailerUrl(), minioConfig.getBucketNameMoviePoster()));
        po.setPosterGalleryJson(toStoredGallery(param.getPosterGalleryJson()));
        po.setUpdaterAdminId(WeiZiSecurityUtil.getAdminId());
        if (ObjectUtil.isEmpty(param.getUploadedMovieMd5List()) && ObjectUtil.isNotNull(param.getRemark())) {
            po.setRemark(param.getRemark());
        }
        boolean updated = contentMapper.updateById(po) > 0;
        if (updated && ObjectUtil.isNotNull(param.getUploadedMovieMd5List())) {
            contentMediaService.syncMovieMd5(po.getContentId(), ContentMediaPO.OWNER_CONTENT, param.getUploadedMovieMd5List());
        }
        return updated;
    }

    @Override
    public ContentPO getContentById(Long contentId) {
        ContentPO po = contentMapper.selectById(contentId);
        if (po != null) {
            po.setUploadedMovieMd5List(contentMediaService.listMovieMd5(contentId, ContentMediaPO.OWNER_CONTENT));
        }
        return po;
    }

    @Override
    public WeiZiPageResult<ContentVO> pageContent(ContentPageParamDTO paramDTO) {
        // 归一 pageNum/pageSize，避免 pageNum=0 算出负数 LIMIT 导致 SQL 报错 500
        Long offset = PageParamUtil.offset(paramDTO.getPageNum(), paramDTO.getPageSize());
        Long pageSize = PageParamUtil.normalizePageSize(paramDTO.getPageSize());
        int total = contentMapper.countContent(paramDTO.getContentType(), paramDTO.getTitle(), paramDTO.getPublishStatus());
        if (total == 0) return new WeiZiPageResult<>(Collections.emptyList(), 0);
        List<ContentVO> list = contentMapper.selectContentPage(paramDTO.getContentType(), paramDTO.getTitle(), paramDTO.getPublishStatus(), offset, pageSize);
        return new WeiZiPageResult<>(list, total);
    }

    @Override
    public WeiZiPageResult<ContentPO> frontendContentList(ContentPageParamDTO paramDTO) {
        // 前台展示：仅返回未删除的内容。若传了 contentType 则按类型过滤（如剧集）。
        LambdaQueryWrapper<ContentPO> qw = new LambdaQueryWrapper<>();
        if (StrUtil.isNotBlank(paramDTO.getContentType())) {
            qw.eq(ContentPO::getContentType, paramDTO.getContentType());
        }
        qw.eq(ContentPO::getDeleteFlag, false)
          .orderByDesc(ContentPO::getCreateTime);
        long total = contentMapper.selectCount(qw);
        if (total == 0) return new WeiZiPageResult<>(Collections.emptyList(), 0);
        long offset = PageParamUtil.offset(paramDTO.getPageNum(), paramDTO.getPageSize());
        long limit = PageParamUtil.normalizePageSize(paramDTO.getPageSize());
        List<ContentPO> list = contentMapper.selectList(
                qw.last("LIMIT " + limit + " OFFSET " + offset));
        return new WeiZiPageResult<>(list, total);
    }

    @Override
    public Long saveEpisode(SeriesEpisodeParam param) {
        SeriesEpisodePO po = new SeriesEpisodePO();
        BeanUtil.copyProperties(param, po);
        po.setPublishStatus("DRAFT");
        po.setLatestReviewStatus("NONE");
        if (ObjectUtil.isNull(po.getSortOrder())) {
            po.setSortOrder(ObjectUtil.defaultIfNull(po.getEpisodeNo(), 1));
        }
        if (ObjectUtil.isNull(po.getTrialSeconds())) {
            po.setTrialSeconds(300);
        }
        if (ObjectUtil.isNull(po.getIsVipOnly())) {
            po.setIsVipOnly(false);
        }
        if (seriesEpisodeMapper.insert(po) > 0) {
            if (ObjectUtil.isNotNull(param.getUploadedMovieMd5List())) {
                contentMediaService.syncMovieMd5(po.getEpisodeId(), ContentMediaPO.OWNER_EPISODE, param.getUploadedMovieMd5List());
            }
            return po.getEpisodeId();
        }
        return null;
    }

    @Override
    public boolean updateEpisode(SeriesEpisodeParam param) {
        if (ObjectUtil.isNull(param.getEpisodeId())) return false;
        SeriesEpisodePO po = new SeriesEpisodePO();
        BeanUtil.copyProperties(param, po);
        if (ObjectUtil.isNull(po.getSortOrder()) && ObjectUtil.isNotNull(po.getEpisodeNo())) {
            po.setSortOrder(po.getEpisodeNo());
        }
        boolean updated = seriesEpisodeMapper.updateById(po) > 0;
        if (updated && ObjectUtil.isNotNull(param.getUploadedMovieMd5List())) {
            contentMediaService.syncMovieMd5(po.getEpisodeId(), ContentMediaPO.OWNER_EPISODE, param.getUploadedMovieMd5List());
        }
        return updated;
    }

    @Override
    public SeriesEpisodePO getEpisodeById(Long episodeId) {
        SeriesEpisodePO po = seriesEpisodeMapper.selectById(episodeId);
        if (po != null) {
            po.setUploadedMovieMd5List(contentMediaService.listMovieMd5(episodeId, ContentMediaPO.OWNER_EPISODE));
        }
        return po;
    }

    @Override
    public WeiZiPageResult<SeriesEpisodeVO> pageEpisode(SeriesEpisodePageParamDTO paramDTO) {
        // 归一 pageNum/pageSize，避免 pageNum=0 算出负数 LIMIT 导致 SQL 报错 500
        Long offset = PageParamUtil.offset(paramDTO.getPageNum(), paramDTO.getPageSize());
        Long pageSize = PageParamUtil.normalizePageSize(paramDTO.getPageSize());
        int total = seriesEpisodeMapper.countEpisode(paramDTO.getContentId(), paramDTO.getSeasonId(), paramDTO.getPublishStatus());
        if (total == 0) return new WeiZiPageResult<>(Collections.emptyList(), 0);
        List<SeriesEpisodeVO> list = seriesEpisodeMapper.selectEpisodePage(paramDTO.getContentId(), paramDTO.getSeasonId(), paramDTO.getPublishStatus(), offset, pageSize);
        return new WeiZiPageResult<>(list, total);
    }

    @Override
    public boolean markContentReviewStatus(Long contentId, String publishStatus, String latestReviewStatus) {
        return contentMapper.updateContentReviewStatus(contentId, publishStatus, latestReviewStatus) > 0;
    }

    @Override
    public boolean markEpisodeReviewStatus(Long episodeId, String publishStatus, String latestReviewStatus) {
        return seriesEpisodeMapper.updateEpisodeReviewStatus(episodeId, publishStatus, latestReviewStatus) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteContent(Long contentId) {
        ContentPO content = contentMapper.selectById(contentId);
        if (ObjectUtil.isNull(content)) {
            return false;
        }

        Set<String> boundMovieMd5Set = new LinkedHashSet<>(contentMediaService.listMovieMd5(contentId, ContentMediaPO.OWNER_CONTENT));
        boundMovieMd5Set.addAll(contentMediaTrackMapper.selectMovieMd5ByContentId(contentId));
        List<Long> episodeIdList = seriesEpisodeMapper.selectEpisodeIdByContentId(contentId);
        for (Long episodeId : episodeIdList) {
            boundMovieMd5Set.addAll(contentMediaService.listMovieMd5(episodeId, ContentMediaPO.OWNER_EPISODE));
        }

        cleanupReviewByTarget("CONTENT", List.of(contentId));
        if (!episodeIdList.isEmpty()) {
            cleanupReviewByTarget("EPISODE", episodeIdList);
        }

        List<String> cleanupFailList = cleanupContentAssetFiles(content);
        if (!cleanupFailList.isEmpty()) {
            throw new RuntimeException("素材文件清理失败: " + String.join(";", cleanupFailList));
        }

        contentMediaService.deleteByOwner(contentId, ContentMediaPO.OWNER_CONTENT);
        for (Long episodeId : episodeIdList) {
            contentMediaService.deleteByOwner(episodeId, ContentMediaPO.OWNER_EPISODE);
        }
        contentMediaTrackMapper.deleteByOwner(contentId, null);
        seriesEpisodeMapper.deleteByContentId(contentId);
        boolean deleted = contentMapper.deleteById(contentId) > 0;
        if (!deleted) {
            return false;
        }

        for (String md5 : boundMovieMd5Set.stream().filter(ObjectUtil::isNotEmpty).toList()) {
            movieService.deleteMergeMovie(md5.trim());
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean sortEpisode(List<EpisodeSortItemParam> sortItems) {
        if (ObjectUtil.isEmpty(sortItems)) {
            return false;
        }
        for (EpisodeSortItemParam item : sortItems) {
            if (ObjectUtil.isNull(item) || ObjectUtil.isNull(item.getEpisodeId()) || ObjectUtil.isNull(item.getSortOrder())) {
                continue;
            }
            seriesEpisodeMapper.updateSortOrder(item.getEpisodeId(), item.getSortOrder());
        }
        return true;
    }

    private void cleanupReviewByTarget(String targetType, List<Long> targetIdList) {
        if (targetIdList == null || targetIdList.isEmpty()) {
            return;
        }
        List<Long> reviewIdList = reviewTaskMapper.selectReviewIdsByTarget(targetType, targetIdList);
        if (reviewIdList != null && !reviewIdList.isEmpty()) {
            reviewLogMapper.deleteByReviewIds(reviewIdList);
        }
        reviewTaskMapper.deleteByTargetIds(targetType, targetIdList);
    }

    private List<String> cleanupContentAssetFiles(ContentPO content) {
        if (content == null) {
            return Collections.emptyList();
        }
        List<String> failList = new ArrayList<>();
        removeByUrl(content.getMainPosterUrl(), minioConfig.getBucketNameMovieMainPoster(), failList);
        removeByUrl(content.getTrailerUrl(), minioConfig.getBucketNameMoviePoster(), failList);
        parseGalleryUrlList(content.getPosterGalleryJson())
                .forEach(url -> removeByUrl(url, minioConfig.getBucketNameMoviePoster(), failList));
        return failList;
    }

    private void removeByUrl(String assetUrl, String bucketName, List<String> failList) {
        String objectName = resolveObjectName(assetUrl, bucketName);
        if (StrUtil.isBlank(objectName)) {
            return;
        }
        boolean removed = minioUtils.removeFile(bucketName, objectName);
        if (!removed) {
            failList.add(bucketName + "/" + objectName);
        }
    }

    private String resolveObjectName(String assetUrl, String bucketName) {
        if (StrUtil.isBlank(assetUrl) || StrUtil.isBlank(bucketName)) {
            return null;
        }
        // 兼容两种格式：完整 URL（含 /bucket/）或已规范化的「对象路径」
        if (assetUrl.startsWith("http://") || assetUrl.startsWith("https://")) {
            String marker = "/" + bucketName + "/";
            int idx = assetUrl.indexOf(marker);
            if (idx < 0) {
                return null;
            }
            return assetUrl.substring(idx + marker.length());
        }
        return assetUrl.startsWith("/") ? assetUrl.substring(1) : assetUrl;
    }

    private String toStoredPath(String value, String bucketName) {
        if (StrUtil.isBlank(value)) {
            return value;
        }
        // 去掉查询串：兼容字面 '?' 与 URL 编码后的 '%3F'（历史脏数据形如
        // ...jpg%3FX-Amz-Algorithm...，只按字面 '?' 剥离会漏掉，导致整串存进库，
        // 展示时 buildObjectUrl 再次签名即报 XMinioInvalidObjectName）。
        String lower = value.toLowerCase();
        int cut = lower.indexOf("%3f");
        if (cut < 0) {
            cut = value.indexOf('?');
        }
        if (cut >= 0) {
            value = value.substring(0, cut);
        }
        if (value.startsWith("http://") || value.startsWith("https://")) {
            String marker = "/" + bucketName + "/";
            int idx = value.indexOf(marker);
            if (idx >= 0) {
                return value.substring(idx + marker.length());
            }
            return value;
        }
        return value.startsWith("/") ? value.substring(1) : value;
    }

    private String toStoredGallery(String json) {
        if (StrUtil.isBlank(json)) {
            return json;
        }
        try {
            JSONArray arr = JSON.parseArray(json);
            if (arr == null) {
                return json;
            }
            List<String> out = new ArrayList<>();
            for (Object item : arr) {
                if (item == null) {
                    continue;
                }
                out.add(toStoredPath(item.toString(), minioConfig.getBucketNameMoviePoster()));
            }
            return JSON.toJSONString(out);
        } catch (Exception ignore) {
            return json;
        }
    }

    private List<String> parseGalleryUrlList(String posterGalleryJson) {
        if (StrUtil.isBlank(posterGalleryJson)) {
            return Collections.emptyList();
        }
        try {
            JSONArray arr = JSON.parseArray(posterGalleryJson);
            if (arr == null || arr.isEmpty()) {
                return Collections.emptyList();
            }
            return arr.stream()
                    .map(Object::toString)
                    .filter(StrUtil::isNotBlank)
                    .collect(Collectors.toList());
        } catch (Exception ignore) {
            return Collections.emptyList();
        }
    }
}
