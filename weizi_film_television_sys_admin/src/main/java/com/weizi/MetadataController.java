package com.weizi;

import com.weizi.common.domain.dto.dataParam.ActorParam;
import com.weizi.common.domain.dto.dataParam.CategoryParam;
import com.weizi.common.domain.dto.dataParam.ContentActorParam;
import com.weizi.common.domain.dto.dataParam.ContentCategoryParam;
import com.weizi.common.domain.dto.dataParam.ContentRelationParam;
import com.weizi.common.domain.dto.pageParam.ActorPageParam;
import com.weizi.common.domain.dto.pageParam.CategoryPageParam;
import com.weizi.common.domain.vo.list.ActorVO;
import com.weizi.common.domain.vo.list.CategoryVO;
import com.weizi.common.domain.vo.list.ContentBriefVO;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.MetadataService;
import com.weizi.common.utils.imageutils.ImageUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("admin/metadata")
public class MetadataController {

    private final MetadataService metadataService;
    private final ImageUtils imageUtils;

    public MetadataController(MetadataService metadataService, ImageUtils imageUtils) {
        this.metadataService = metadataService;
        this.imageUtils = imageUtils;
    }

    // ===================== 演员/导演 =====================
    @PostMapping("actor/save")
    public WeiZiResult saveActor(@RequestBody ActorParam param) {
        Long id = metadataService.saveActor(param);
        return WeiZiResult.success(id);
    }

    @PostMapping("actor/update")
    public WeiZiResult updateActor(@RequestBody ActorParam param) {
        return metadataService.updateActor(param) ? WeiZiResult.success() : WeiZiResult.error("更新失败");
    }

    @PostMapping("actor/delete")
    public WeiZiResult deleteActor(@RequestParam Long actorId) {
        return metadataService.deleteActor(actorId) ? WeiZiResult.success() : WeiZiResult.error("删除失败");
    }

    @GetMapping("actor/detail")
    public WeiZiResult getActor(@RequestParam Long actorId) {
        return WeiZiResult.success(metadataService.getActor(actorId));
    }

    @GetMapping("actor/list")
    public WeiZiResult pageActor(ActorPageParam param) {
        return WeiZiResult.success(metadataService.pageActor(param));
    }

    @GetMapping("actor/contents")
    public WeiZiResult listActorContents(@RequestParam Long actorId,
                                         @RequestParam(required = false) String roleType) {
        return WeiZiResult.success(metadataService.listActorContents(actorId, roleType));
    }

    /**
     * 上传演员/导演头像。
     * actorId 为空时仅上传并返回 URL（供新增表单使用）；
     * actorId 非空时同时更新该演员的头像字段并删除旧图，避免产生孤儿文件。
     */
    @PostMapping("actor/uploadAvatar")
    public WeiZiResult uploadActorAvatar(@RequestParam("file") MultipartFile file,
                                         @RequestParam(value = "actorId", required = false) Long actorId) {
        if (file == null || file.isEmpty()) {
            return WeiZiResult.error("上传文件为空");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.startsWith("image/")) {
            return WeiZiResult.error("仅支持图片文件");
        }
        // 5MB 上限
        if (file.getSize() > 5L * 1024 * 1024) {
            return WeiZiResult.error("图片大小不能超过 5MB");
        }

        String objectName = imageUtils.uploadActorAvatar(file);
        if (objectName == null) {
            return WeiZiResult.error("头像上传失败");
        }

        if (actorId != null) {
            String oldAvatar = metadataService.getActorAvatar(actorId);
            if (metadataService.updateActorAvatar(actorId, objectName)) {
                if (oldAvatar != null && !oldAvatar.isBlank()) {
                    imageUtils.deleteActorAvatar(oldAvatar);
                }
            } else {
                return WeiZiResult.error("头像已上传，但关联到演员失败");
            }
        }

        String url = imageUtils.getActorAvatarUrl(objectName);
        if (url == null) {
            return WeiZiResult.error("头像读取失败，请检查 MinIO 配置");
        }
        return WeiZiResult.success("上传成功", url);
    }

    // ===================== 分类 =====================
    @PostMapping("category/save")
    public WeiZiResult saveCategory(@RequestBody CategoryParam param) {
        Long id = metadataService.saveCategory(param);
        return WeiZiResult.success(id);
    }

    @PostMapping("category/update")
    public WeiZiResult updateCategory(@RequestBody CategoryParam param) {
        return metadataService.updateCategory(param) ? WeiZiResult.success() : WeiZiResult.error("更新失败");
    }

    @PostMapping("category/delete")
    public WeiZiResult deleteCategory(@RequestParam Long categoryId) {
        return metadataService.deleteCategory(categoryId) ? WeiZiResult.success() : WeiZiResult.error("删除失败（其下可能存在子分类）");
    }

    @GetMapping("category/detail")
    public WeiZiResult getCategory(@RequestParam Long categoryId) {
        return WeiZiResult.success(metadataService.getCategory(categoryId));
    }

    @GetMapping("category/tree")
    public WeiZiResult listCategoryTree(CategoryPageParam param) {
        return WeiZiResult.success(metadataService.listCategoryTree(param));
    }

    @GetMapping("category/contents")
    public WeiZiResult listCategoryContents(@RequestParam Long categoryId) {
        return WeiZiResult.success(metadataService.listCategoryContents(categoryId));
    }

    // ===================== 内容-演员 关联 =====================
    @PostMapping("relation/actor/bind")
    public WeiZiResult bindActor(@RequestBody ContentActorParam param) {
        return metadataService.bindActor(param) ? WeiZiResult.success() : WeiZiResult.error("关联失败");
    }

    @PostMapping("relation/actor/unbind")
    public WeiZiResult unbindActor(@RequestParam Long contentId,
                                    @RequestParam Long actorId,
                                    @RequestParam String roleType) {
        return metadataService.unbindActor(contentId, actorId, roleType) ? WeiZiResult.success() : WeiZiResult.error("解绑失败");
    }

    @PostMapping("relation/actor/set")
    public WeiZiResult setContentActors(@RequestParam Long contentId,
                                        @RequestBody List<ContentActorParam> actors) {
        return metadataService.setContentActors(contentId, actors) ? WeiZiResult.success() : WeiZiResult.error("设置失败");
    }

    @GetMapping("relation/actor/list")
    public WeiZiResult listContentActors(@RequestParam Long contentId) {
        return WeiZiResult.success(metadataService.listContentActors(contentId));
    }

    // ===================== 内容-分类 关联 =====================
    @PostMapping("relation/category/bind")
    public WeiZiResult bindCategory(@RequestBody ContentCategoryParam param) {
        return metadataService.bindCategory(param) ? WeiZiResult.success() : WeiZiResult.error("关联失败");
    }

    @PostMapping("relation/category/unbind")
    public WeiZiResult unbindCategory(@RequestParam Long contentId,
                                      @RequestParam Long categoryId) {
        return metadataService.unbindCategory(contentId, categoryId) ? WeiZiResult.success() : WeiZiResult.error("解绑失败");
    }

    @PostMapping("relation/category/set")
    public WeiZiResult setContentCategories(@RequestParam Long contentId,
                                             @RequestBody List<Long> categoryIds) {
        return metadataService.setContentCategories(contentId, categoryIds) ? WeiZiResult.success() : WeiZiResult.error("设置失败");
    }

    @GetMapping("relation/category/list")
    public WeiZiResult listContentCategories(@RequestParam Long contentId) {
        return WeiZiResult.success(metadataService.listContentCategories(contentId));
    }

    // ===================== 一次性写入（适合 Python 抓取豆瓣详情后整体落库）=====================
    @PostMapping("relation/set")
    public WeiZiResult setContentRelation(@RequestBody ContentRelationParam param) {
        return metadataService.setContentRelation(param) ? WeiZiResult.success() : WeiZiResult.error("设置失败");
    }
}
