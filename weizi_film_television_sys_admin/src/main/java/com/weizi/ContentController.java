package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.dto.dataParam.ContentParam;
import com.weizi.common.domain.dto.dataParam.EpisodeSortItemParam;
import com.weizi.common.domain.dto.dataParam.SeriesEpisodeParam;
import com.weizi.common.domain.dto.pageParam.ContentPageParamDTO;
import com.weizi.common.domain.dto.pageParam.SeriesEpisodePageParamDTO;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.ContentService;
import com.weizi.common.utils.MinioUtils;
import com.weizi.common.utils.imageutils.ImageUtils;
import com.weizi.common.domain.enums.ContentAssetTypeEnum;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@RestController
@RequestMapping("admin/content")
public class ContentController {
    private final ContentService contentService;
    private final MinioUtils minioUtils;
    private final MinioConfig minioConfig;
    private final ImageUtils imageUtils;

    public ContentController(ContentService contentService, MinioUtils minioUtils, MinioConfig minioConfig, ImageUtils imageUtils) {
        this.contentService = contentService;
        this.minioUtils = minioUtils;
        this.minioConfig = minioConfig;
        this.imageUtils = imageUtils;
    }

    @PostMapping("save")
    public WeiZiResult save(@RequestBody ContentParam param) {
        if (ObjectUtil.isNull(param) || StrUtil.isBlank(param.getTitle()) || StrUtil.isBlank(param.getContentType())) {
            return WeiZiResult.error("内容名称或类型不可为空");
        }
        Long contentId = contentService.saveContent(param);
        return ObjectUtil.isNotNull(contentId) ? WeiZiResult.success("新增成功", contentId) : WeiZiResult.error("新增失败");
    }

    @PostMapping("update")
    public WeiZiResult update(@RequestBody ContentParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getContentId())) {
            return WeiZiResult.error("contentId不可为空");
        }
        return contentService.updateContent(param) ? WeiZiResult.success("更新成功") : WeiZiResult.error("更新失败");
    }

    @GetMapping("getDetail")
    public WeiZiResult getDetail(@RequestParam("contentId") Long contentId) {
        if (ObjectUtil.isNull(contentId)) return WeiZiResult.error("contentId不可为空");
        ContentPO po = contentService.getContentById(contentId);
        decorateForDisplay(po);
        return WeiZiResult.success(po);
    }

    @PostMapping("delete")
    public WeiZiResult delete(@RequestParam("contentId") Long contentId) {
        if (ObjectUtil.isNull(contentId)) {
            return WeiZiResult.error("contentId不可为空");
        }
        try {
            boolean deleted = contentService.deleteContent(contentId);
            return deleted
                    ? WeiZiResult.success("删除成功", true)
                    : WeiZiResult.error("删除失败或内容不存在", false);
        } catch (Exception e) {
            return WeiZiResult.error("删除异常: " + e.getMessage());
        }
    }

    @GetMapping("list")
    public WeiZiResult list(ContentPageParamDTO pageParamDTO) {
        return WeiZiResult.success(contentService.pageContent(pageParamDTO));
    }

    // 前台展示用：返回已转显示URL的剧集列表（mainPosterUrl 已拼接 public-url）
    @GetMapping("frontend/list")
    public WeiZiResult frontendList(ContentPageParamDTO pageParamDTO) {
        WeiZiPageResult<ContentPO> page = contentService.frontendContentList(pageParamDTO);
        if (page.getList() != null) {
            page.getList().forEach(this::decorateForDisplay);
        }
        return WeiZiResult.success(page);
    }

    @PostMapping("episode/save")
    public WeiZiResult saveEpisode(@RequestBody SeriesEpisodeParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getContentId()) || ObjectUtil.isNull(param.getSeasonId())) {
            return WeiZiResult.error("contentId或seasonId不可为空");
        }
        Long episodeId = contentService.saveEpisode(param);
        return ObjectUtil.isNotNull(episodeId) ? WeiZiResult.success("新增剧集成功", episodeId) : WeiZiResult.error("新增剧集失败");
    }

    @PostMapping("episode/update")
    public WeiZiResult updateEpisode(@RequestBody SeriesEpisodeParam param) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isNull(param.getEpisodeId())) {
            return WeiZiResult.error("episodeId不可为空");
        }
        return contentService.updateEpisode(param) ? WeiZiResult.success("更新剧集成功") : WeiZiResult.error("更新剧集失败");
    }

    @GetMapping("episode/getDetail")
    public WeiZiResult getEpisodeDetail(@RequestParam("episodeId") Long episodeId) {
        if (ObjectUtil.isNull(episodeId)) return WeiZiResult.error("episodeId不可为空");
        return WeiZiResult.success(contentService.getEpisodeById(episodeId));
    }

    @GetMapping("episode/list")
    public WeiZiResult listEpisode(SeriesEpisodePageParamDTO pageParamDTO) {
        return WeiZiResult.success(contentService.pageEpisode(pageParamDTO));
    }

    @PostMapping("episode/sort")
    public WeiZiResult sortEpisode(@RequestBody List<EpisodeSortItemParam> sortItems) {
        if (ObjectUtil.isEmpty(sortItems)) {
            return WeiZiResult.error("排序数据不可为空");
        }
        return contentService.sortEpisode(sortItems) ? WeiZiResult.success("排序保存成功") : WeiZiResult.error("排序保存失败");
    }

    @PostMapping("asset/upload")
    public WeiZiResult uploadAsset(
            @RequestParam("contentId") Long contentId,
            @RequestParam("assetType") String assetType,
            @RequestParam("file") MultipartFile file
    ) {
        if (ObjectUtil.isNull(contentId) || StrUtil.isBlank(assetType) || ObjectUtil.isNull(file) || file.isEmpty()) {
            return WeiZiResult.error("参数不完整");
        }
        ContentPO content = contentService.getContentById(contentId);
        if (ObjectUtil.isNull(content)) {
            return WeiZiResult.error("内容不存在");
        }
        ContentAssetTypeEnum assetTypeEnum = ContentAssetTypeEnum.from(assetType);
        if (assetTypeEnum == null) {
            return WeiZiResult.error("assetType不支持");
        }
        String bucketName = resolveBucketName(assetTypeEnum);
        String objectName = "content/" + contentId + "/" + assetTypeEnum.name().toLowerCase() + "/" + System.currentTimeMillis() + "_" + safeFileName(file.getOriginalFilename());
        boolean uploadOk = minioUtils.uploadFile(bucketName, objectName, null, file);
        if (!uploadOk) {
            return WeiZiResult.error("上传失败");
        }
        String assetUrl = buildAssetUrl(bucketName, objectName);

        ContentParam updateParam = new ContentParam();
        updateParam.setContentId(contentId);
        // 数据库只存「对象路径」，不存完整 URL（避免把 MinIO 主机写死）
        applyAssetValue(updateParam, content, assetTypeEnum, objectName, true);
        boolean updateOk = contentService.updateContent(updateParam);
        return updateOk
                ? WeiZiResult.success("上传成功", Collections.singletonMap("url", assetUrl))
                : WeiZiResult.error("上传成功但保存内容失败");
    }

    @PostMapping("asset/remove")
    public WeiZiResult removeAsset(
            @RequestParam("contentId") Long contentId,
            @RequestParam("assetType") String assetType,
            @RequestParam("assetUrl") String assetUrl
    ) {
        if (ObjectUtil.isNull(contentId) || StrUtil.isBlank(assetType) || StrUtil.isBlank(assetUrl)) {
            return WeiZiResult.error("参数不完整");
        }
        ContentPO content = contentService.getContentById(contentId);
        if (ObjectUtil.isNull(content)) {
            return WeiZiResult.error("内容不存在");
        }
        ContentAssetTypeEnum assetTypeEnum = ContentAssetTypeEnum.from(assetType);
        if (assetTypeEnum == null) {
            return WeiZiResult.error("assetType不支持");
        }
        String bucketName = resolveBucketName(assetTypeEnum);
        // 前端回传的是可访问 URL，先还原成「对象路径」再用于删除与库内匹配
        String objectName = extractObjectPath(assetUrl, bucketName);
        if (StrUtil.isNotBlank(objectName)) {
            minioUtils.removeFile(bucketName, objectName);
        }
        ContentParam updateParam = new ContentParam();
        updateParam.setContentId(contentId);
        applyAssetValue(updateParam, content, assetTypeEnum, objectName, false);
        return contentService.updateContent(updateParam)
                ? WeiZiResult.success("移除成功")
                : WeiZiResult.error("移除失败");
    }

    private String appendGalleryUrl(String posterGalleryJson, String url) {
        List<String> list = parseGalleryList(posterGalleryJson);
        if (!list.contains(url)) {
            list.add(url);
        }
        return JSON.toJSONString(list);
    }

    private String removeGalleryUrl(String posterGalleryJson, String objectName) {
        List<String> list = parseGalleryList(posterGalleryJson);
        String bucket = minioConfig.getBucketNameMoviePoster();
        list.removeIf(item -> {
            if (StrUtil.equals(item, objectName)) return true;
            // 兼容库内仍以完整 URL 存储的旧数据
            return StrUtil.equals(extractObjectPath(item, bucket), objectName);
        });
        return JSON.toJSONString(list);
    }

    private List<String> parseGalleryList(String posterGalleryJson) {
        if (StrUtil.isBlank(posterGalleryJson)) {
            return new ArrayList<>();
        }
        try {
            JSONArray array = JSON.parseArray(posterGalleryJson);
            if (array == null) {
                return new ArrayList<>();
            }
            List<String> list = new ArrayList<>();
            for (Object item : array) {
                if (item != null && StrUtil.isNotBlank(item.toString())) {
                    list.add(item.toString());
                }
            }
            return list;
        } catch (Exception ignore) {
            return new ArrayList<>();
        }
    }

    private String buildAssetUrl(String bucketName, String objectName) {
        return imageUtils.buildObjectUrl(bucketName, objectName);
    }

    /** 读取时把存储的「对象路径」还原成前端可直接访问的完整 URL（旧数据若为完整 URL 也会 re-base 到 public-url） */
    private void decorateForDisplay(ContentPO po) {
        if (po == null) return;
        po.setMainPosterUrl(toDisplayUrl(po.getMainPosterUrl(), minioConfig.getBucketNameMovieMainPoster()));
        po.setTrailerUrl(toDisplayUrl(po.getTrailerUrl(), minioConfig.getBucketNameMoviePoster()));
        po.setPosterGalleryJson(toDisplayGallery(po.getPosterGalleryJson()));
    }

    private String toDisplayUrl(String stored, String bucket) {
        return imageUtils.buildObjectUrl(bucket, stored);
    }

    private String toDisplayGallery(String json) {
        List<String> list = parseGalleryList(json);
        List<String> out = new ArrayList<>();
        for (String item : list) {
            out.add(imageUtils.buildObjectUrl(minioConfig.getBucketNameMoviePoster(), item));
        }
        return JSON.toJSONString(out);
    }

    private String extractObjectPath(String value, String bucketName) {
        return imageUtils.extractObjectPath(value, bucketName);
    }

    private String resolveBucketName(ContentAssetTypeEnum assetTypeEnum) {
        if (assetTypeEnum == ContentAssetTypeEnum.MAIN_POSTER) {
            return minioConfig.getBucketNameMovieMainPoster();
        }
        return minioConfig.getBucketNameMoviePoster();
    }

    private void applyAssetValue(
            ContentParam updateParam,
            ContentPO content,
            ContentAssetTypeEnum assetTypeEnum,
            String assetUrl,
            boolean upload
    ) {
        if (assetTypeEnum == ContentAssetTypeEnum.MAIN_POSTER) {
            updateParam.setMainPosterUrl(upload ? assetUrl : "");
            return;
        }
        if (assetTypeEnum == ContentAssetTypeEnum.TRAILER) {
            updateParam.setTrailerUrl(upload ? assetUrl : "");
            return;
        }
        if (upload) {
            updateParam.setPosterGalleryJson(appendGalleryUrl(content.getPosterGalleryJson(), assetUrl));
        } else {
            updateParam.setPosterGalleryJson(removeGalleryUrl(content.getPosterGalleryJson(), assetUrl));
        }
    }

    private String safeFileName(String originalName) {
        if (StrUtil.isBlank(originalName)) {
            return "asset.bin";
        }
        return originalName.replace("\\", "_").replace("/", "_").replace(" ", "_");
    }
}
