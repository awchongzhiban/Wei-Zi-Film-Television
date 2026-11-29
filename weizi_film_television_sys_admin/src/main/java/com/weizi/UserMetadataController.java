package com.weizi;

import com.weizi.common.domain.dto.pageParam.ActorPageParam;
import com.weizi.common.domain.vo.list.ActorVO;
import com.weizi.common.domain.vo.list.ContentBriefVO;
import com.weizi.common.mapper.ContentMediaMapper;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.MetadataService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户端元数据接口（/user/metadata）。
 * <p>
 * 供 C 站展示演职员信息与人物详情页使用。该路径在 SecurityConfig 中已 permitAll，
 * 无需登录即可访问（演员/作品信息本身即为公开内容）。
 * <p>
 * 与管理端 {@code /admin/metadata} 的区别：本控制器只暴露只读查询，
 * 且仅返回展示所需字段，不提供任何写入能力。
 */
@Slf4j
@RestController
@RequestMapping("user/metadata")
public class UserMetadataController {

    private final MetadataService metadataService;
    private final ContentMediaMapper contentMediaMapper;

    public UserMetadataController(MetadataService metadataService, ContentMediaMapper contentMediaMapper) {
        this.metadataService = metadataService;
        this.contentMediaMapper = contentMediaMapper;
    }

    /**
     * 人物列表（分页）。
     * 支持按姓名搜索、按身份（导演/演员/编剧/制片）筛选、按作品数排序查看热门人物。
     */
    @GetMapping("actor/page")
    public WeiZiResult actorPage(@RequestParam(value = "name", required = false) String name,
                                 @RequestParam(value = "roleType", required = false) String roleType,
                                 @RequestParam(value = "orderBy", required = false) String orderBy,
                                 @RequestParam(value = "pageNum", defaultValue = "1") Integer pageNum,
                                 @RequestParam(value = "pageSize", defaultValue = "24") Integer pageSize) {
        ActorPageParam param = new ActorPageParam();
        param.setName(name);
        param.setRoleType(roleType);
        param.setOrderBy(orderBy);
        param.setPageNum(pageNum);
        // 上限保护，避免一次拉取全表
        param.setPageSize(Math.min(pageSize == null ? 24 : pageSize, 100));
        return WeiZiResult.success(metadataService.pageActor(param));
    }

    /** 人物详情（含简介、头像、作品数） */
    @GetMapping("actor/detail")
    public WeiZiResult actorDetail(@RequestParam("actorId") Long actorId) {
        if (actorId == null) {
            return WeiZiResult.error("actorId不可为空");
        }
        ActorVO vo = metadataService.getActor(actorId);
        if (vo == null) {
            return WeiZiResult.error("人物不存在");
        }
        return WeiZiResult.success(vo);
    }

    /**
     * 人物作品列表。
     * roleType 为空返回全部身份的作品，传 DIRECTOR/ACTOR/WRITER/PRODUCER 可分别查看。
     */
    @GetMapping("actor/contents")
    public WeiZiResult actorContents(@RequestParam("actorId") Long actorId,
                                     @RequestParam(value = "roleType", required = false) String roleType) {
        if (actorId == null) {
            return WeiZiResult.error("actorId不可为空");
        }
        List<ContentBriefVO> list = metadataService.listActorContents(actorId, roleType);
        return WeiZiResult.success(list);
    }

    /**
     * 某内容的演职员表（导演、演员、编剧、制片），按 sort 升序。
     * <p>
     * contentId 与 movieMd5 二选一：C 站影片详情页走的是 movieMd5（历史影片体系），
     * 这里支持直接按 md5 查询，避免前端先查 contentId 再查演职员的两步请求。
     */
    @GetMapping("content/actors")
    public WeiZiResult contentActors(@RequestParam(value = "contentId", required = false) Long contentId,
                                     @RequestParam(value = "movieMd5", required = false) String movieMd5) {
        Long resolvedId = contentId;
        if (resolvedId == null && movieMd5 != null && !movieMd5.isBlank()) {
            resolvedId = resolveContentIdByMd5(movieMd5.trim());
        }
        if (resolvedId == null) {
            // 老影片未迁移到内容体系时没有演职员，返回空列表而非报错
            return WeiZiResult.success(java.util.List.of());
        }
        return WeiZiResult.success(metadataService.listContentActors(resolvedId));
    }

    /** 通过 movieMd5 反查关联的 contentId（内容体系），查不到返回 null */
    private Long resolveContentIdByMd5(String movieMd5) {
        try {
            java.util.List<Long> ownerIds = contentMediaMapper.selectOwnerIdsByMovieMd5("CONTENT", movieMd5);
            if (ownerIds == null || ownerIds.isEmpty()) {
                return null;
            }
            return ownerIds.get(0);
        } catch (Exception e) {
            log.debug("按 movieMd5 反查 contentId 失败 | movieMd5={} | {}", movieMd5, e.getMessage());
            return null;
        }
    }
}
