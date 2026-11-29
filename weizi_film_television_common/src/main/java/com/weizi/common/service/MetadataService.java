package com.weizi.common.service;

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
import com.weizi.common.response.WeiZiPageResult;

import java.util.List;

/**
 * 元数据（演员/导演、分类）与内容关联的业务服务。
 * 设计要点：
 * - actor / category 主表 + content_actor / content_category 关联子表（主表-子表结构）。
 * - content_actor.role_type 区分导演/演员/编剧/制片，满足"按演员跳转到其参演电影"等需求。
 * - 提供按 sourceId(豆瓣)/name 幂等 upsert，方便 Python 抓取豆瓣后写入。
 */
public interface MetadataService {

    // ===== 演员/导演 =====
    Long saveActor(ActorParam param);

    boolean updateActor(ActorParam param);

    boolean deleteActor(Long actorId);

    ActorVO getActor(Long actorId);

    WeiZiPageResult<ActorVO> pageActor(ActorPageParam param);

    /** 某演员参与的内容列表（可按身份 roleType 过滤），用于网站"演员作品"跳转 */
    List<ContentBriefVO> listActorContents(Long actorId, String roleType);

    /** 查询演员当前头像（objectName 或 URL），用于上传新头像后删除旧图 */
    String getActorAvatar(Long actorId);

    /** 更新演员头像字段 */
    boolean updateActorAvatar(Long actorId, String avatar);

    // ===== 分类 =====
    Long saveCategory(CategoryParam param);

    boolean updateCategory(CategoryParam param);

    boolean deleteCategory(Long categoryId);

    CategoryVO getCategory(Long categoryId);

    List<CategoryVO> listCategoryTree(CategoryPageParam param);

    List<ContentBriefVO> listCategoryContents(Long categoryId);

    // ===== 内容-演员 关联 =====
    boolean bindActor(ContentActorParam param);

    boolean unbindActor(Long contentId, Long actorId, String roleType);

    boolean setContentActors(Long contentId, List<ContentActorParam> list);

    List<ActorVO> listContentActors(Long contentId);

    // ===== 内容-分类 关联 =====
    boolean bindCategory(ContentCategoryParam param);

    boolean unbindCategory(Long contentId, Long categoryId);

    boolean setContentCategories(Long contentId, List<Long> categoryIds);

    List<CategoryVO> listContentCategories(Long contentId);

    /** 一次性设置某内容的全部演员与分类（适合 Python 抓取豆瓣详情后整体写入） */
    boolean setContentRelation(ContentRelationParam param);
}
