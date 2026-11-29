package com.weizi.common.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.weizi.common.domain.dto.dataParam.ActorParam;
import com.weizi.common.domain.dto.dataParam.CategoryParam;
import com.weizi.common.domain.dto.dataParam.ContentActorParam;
import com.weizi.common.domain.dto.dataParam.ContentCategoryParam;
import com.weizi.common.domain.dto.dataParam.ContentRelationParam;
import com.weizi.common.domain.dto.pageParam.ActorPageParam;
import com.weizi.common.domain.dto.pageParam.CategoryPageParam;
import com.weizi.common.domain.po.ActorPO;
import com.weizi.common.domain.po.CategoryPO;
import com.weizi.common.domain.po.ContentActorPO;
import com.weizi.common.domain.po.ContentCategoryPO;
import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.vo.list.ActorVO;
import com.weizi.common.domain.vo.list.CategoryVO;
import com.weizi.common.domain.vo.list.ContentBriefVO;
import com.weizi.common.mapper.ActorMapper;
import com.weizi.common.mapper.CategoryMapper;
import com.weizi.common.mapper.ContentActorMapper;
import com.weizi.common.mapper.ContentCategoryMapper;
import com.weizi.common.mapper.ContentMapper;
import com.weizi.common.request.PageParam;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.service.MetadataService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class MetadataServiceImpl implements MetadataService {

    private final ActorMapper actorMapper;
    private final CategoryMapper categoryMapper;
    private final ContentActorMapper contentActorMapper;
    private final ContentCategoryMapper contentCategoryMapper;
    private final ContentMapper contentMapper;

    public MetadataServiceImpl(ActorMapper actorMapper, CategoryMapper categoryMapper,
                               ContentActorMapper contentActorMapper, ContentCategoryMapper contentCategoryMapper,
                               ContentMapper contentMapper) {
        this.actorMapper = actorMapper;
        this.categoryMapper = categoryMapper;
        this.contentActorMapper = contentActorMapper;
        this.contentCategoryMapper = contentCategoryMapper;
        this.contentMapper = contentMapper;
    }

    // ===================== 演员/导演 =====================

    @Override
    public Long saveActor(ActorParam param) {
        ActorPO po = new ActorPO();
        BeanUtil.copyProperties(param, po);

        if (ObjectUtil.isNotNull(param.getActorId())) {
            po.setUpdateTime(LocalDateTime.now());
            actorMapper.updateById(po);
            return param.getActorId();
        }

        // 幂等 upsert：优先按 sourceId（豆瓣），否则按 name
        if (StrUtil.isNotBlank(param.getSourceType()) && StrUtil.isNotBlank(param.getSourceId())) {
            ActorPO exist = actorMapper.selectOne(Wrappers.lambdaQuery(ActorPO.class)
                    .eq(ActorPO::getSourceType, param.getSourceType())
                    .eq(ActorPO::getSourceId, param.getSourceId()));
            if (exist != null) {
                BeanUtil.copyProperties(param, exist, "actorId");
                exist.setUpdateTime(LocalDateTime.now());
                actorMapper.updateById(exist);
                return exist.getActorId();
            }
        } else if (StrUtil.isNotBlank(param.getName())) {
            ActorPO exist = actorMapper.selectOne(Wrappers.lambdaQuery(ActorPO.class)
                    .eq(ActorPO::getName, param.getName()));
            if (exist != null) {
                BeanUtil.copyProperties(param, exist, "actorId");
                exist.setUpdateTime(LocalDateTime.now());
                actorMapper.updateById(exist);
                return exist.getActorId();
            }
        }

        po.setCreateTime(LocalDateTime.now());
        po.setUpdateTime(LocalDateTime.now());
        if (po.getSort() == null) {
            po.setSort(0);
        }
        actorMapper.insert(po);
        return po.getActorId();
    }

    @Override
    public boolean updateActor(ActorParam param) {
        if (ObjectUtil.isNull(param.getActorId())) {
            return false;
        }
        ActorPO po = new ActorPO();
        BeanUtil.copyProperties(param, po);
        po.setActorId(param.getActorId());
        po.setUpdateTime(LocalDateTime.now());
        return actorMapper.updateById(po) > 0;
    }

    @Override
    public boolean deleteActor(Long actorId) {
        // 级联清理关联（无外键，手动清理）
        contentActorMapper.delete(Wrappers.lambdaQuery(ContentActorPO.class)
                .eq(ContentActorPO::getActorId, actorId));
        return actorMapper.deleteById(actorId) > 0;
    }

    @Override
    public ActorVO getActor(Long actorId) {
        ActorPO po = actorMapper.selectById(actorId);
        if (po == null) {
            return null;
        }
        ActorVO vo = toActorVO(po);
        vo.setContentCount(contentActorMapper.selectCount(Wrappers.lambdaQuery(ContentActorPO.class)
                .eq(ContentActorPO::getActorId, actorId)));
        return vo;
    }

    @Override
    public String getActorAvatar(Long actorId) {
        if (ObjectUtil.isNull(actorId)) {
            return null;
        }
        ActorPO po = actorMapper.selectOne(Wrappers.lambdaQuery(ActorPO.class)
                .eq(ActorPO::getActorId, actorId)
                .select(ActorPO::getAvatarUrl));
        return po == null ? null : po.getAvatarUrl();
    }

    @Override
    public boolean updateActorAvatar(Long actorId, String avatar) {
        if (ObjectUtil.isNull(actorId)) {
            return false;
        }
        ActorPO po = new ActorPO();
        po.setActorId(actorId);
        po.setAvatarUrl(avatar);
        po.setUpdateTime(LocalDateTime.now());
        return actorMapper.updateById(po) > 0;
    }

    /** 允许的身份取值，用于 roleType 白名单校验，防止 SQL 注入 */
    private static final java.util.Set<String> ROLE_TYPES =
            java.util.Set.of("DIRECTOR", "ACTOR", "WRITER", "PRODUCER");

    @Override
    public WeiZiPageResult<ActorVO> pageActor(ActorPageParam param) {
        PageParam pp = new PageParam();
        pp.setPageNum(param.getPageNum().longValue());
        pp.setPageSize(param.getPageSize().longValue());
        LambdaQueryWrapper<ActorPO> w = Wrappers.lambdaQuery(ActorPO.class);
        if (StrUtil.isNotBlank(param.getName())) {
            w.like(ActorPO::getName, param.getName());
        }
        if (StrUtil.isNotBlank(param.getSourceType())) {
            w.eq(ActorPO::getSourceType, param.getSourceType());
        }
        // 按身份筛选：该人物至少在一部作品中担任此身份
        if (StrUtil.isNotBlank(param.getRoleType())) {
            String roleType = param.getRoleType().trim().toUpperCase(java.util.Locale.ROOT);
            if (ROLE_TYPES.contains(roleType)) {
                // roleType 已过白名单，可安全拼接
                w.inSql(ActorPO::getActorId,
                        "SELECT DISTINCT ca.actor_id FROM content_actor ca WHERE ca.role_type = '" + roleType + "'");
            }
        }
        // 排序：contentCount=按作品数降序（热门），name=按姓名，其余按后台权重
        String orderBy = param.getOrderBy();
        if ("contentCount".equalsIgnoreCase(orderBy)) {
            // last() 会追加到 SQL 末尾，因此此处不再调用 orderBy，避免重复 ORDER BY
            w.last("ORDER BY (SELECT COUNT(*) FROM content_actor ca2 WHERE ca2.actor_id = actor.actor_id) DESC, actor.actor_id ASC");
        } else if ("name".equalsIgnoreCase(orderBy)) {
            w.orderByAsc(ActorPO::getName);
        } else {
            w.orderByDesc(ActorPO::getSort).orderByAsc(ActorPO::getActorId);
        }
        WeiZiPageResult<ActorPO> pr = actorMapper.selectPage(pp, w);
        List<ActorVO> vos = pr.getList().stream().map(this::toActorVO).collect(Collectors.toList());
        // 批量填充作品数（一次查询覆盖当前页，避免逐条查库的 N+1）
        fillContentCount(vos);
        return new WeiZiPageResult<>(vos, pr.getTotal());
    }

    /**
     * 批量填充人物参与的作品数。
     * 使用 GROUP BY 一次统计当前页所有人物，再将结果映射回 VO。
     */
    private void fillContentCount(List<ActorVO> vos) {
        if (ObjectUtil.isEmpty(vos)) {
            return;
        }
        List<Long> actorIds = vos.stream()
                .map(ActorVO::getActorId)
                .filter(ObjectUtil::isNotNull)
                .distinct()
                .collect(Collectors.toList());
        if (actorIds.isEmpty()) {
            return;
        }
        List<java.util.Map<String, Object>> rows = contentActorMapper.selectMaps(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<ContentActorPO>()
                        .select("actor_id AS actorId", "COUNT(*) AS cnt")
                        .in("actor_id", actorIds)
                        .groupBy("actor_id"));
        // ActorVO.contentCount 为 Long，故统计值统一用 Long，避免类型转换失败
        java.util.Map<Long, Long> countMap = new java.util.HashMap<>();
        if (ObjectUtil.isNotEmpty(rows)) {
            for (java.util.Map<String, Object> row : rows) {
                Object id = row.get("actorId");
                Object cnt = row.get("cnt");
                if (id == null) {
                    continue;
                }
                countMap.put(((Number) id).longValue(), cnt == null ? 0L : ((Number) cnt).longValue());
            }
        }
        for (ActorVO vo : vos) {
            vo.setContentCount(countMap.getOrDefault(vo.getActorId(), 0L));
        }
    }

    @Override
    public List<ContentBriefVO> listActorContents(Long actorId, String roleType) {
        LambdaQueryWrapper<ContentActorPO> w = Wrappers.lambdaQuery(ContentActorPO.class)
                .eq(ContentActorPO::getActorId, actorId);
        if (StrUtil.isNotBlank(roleType)) {
            w.eq(ContentActorPO::getRoleType, roleType);
        }
        w.orderByAsc(ContentActorPO::getSort);
        List<ContentActorPO> relations = contentActorMapper.selectList(w);
        if (relations.isEmpty()) {
            return List.of();
        }
        List<Long> contentIds = relations.stream().map(ContentActorPO::getContentId).distinct().collect(Collectors.toList());
        Map<Long, ContentActorPO> relationByContent = relations.stream()
                .collect(Collectors.toMap(ContentActorPO::getContentId, r -> r, (a, b) -> a));
        List<ContentPO> contents = contentMapper.selectList(Wrappers.lambdaQuery(ContentPO.class)
                .in(ContentPO::getContentId, contentIds));
        return contents.stream().map(c -> toBrief(c, relationByContent.get(c.getContentId()))).collect(Collectors.toList());
    }

    // ===================== 分类 =====================

    @Override
    public Long saveCategory(CategoryParam param) {
        CategoryPO po = new CategoryPO();
        BeanUtil.copyProperties(param, po);
        if (ObjectUtil.isNotNull(param.getCategoryId())) {
            po.setUpdateTime(LocalDateTime.now());
            categoryMapper.updateById(po);
            return param.getCategoryId();
        }
        if (ObjectUtil.isNull(po.getParentId())) {
            po.setParentId(0L);
        }
        // 幂等 upsert：parentId + name
        CategoryPO exist = categoryMapper.selectOne(Wrappers.lambdaQuery(CategoryPO.class)
                .eq(CategoryPO::getParentId, po.getParentId())
                .eq(CategoryPO::getName, po.getName()));
        if (exist != null) {
            BeanUtil.copyProperties(param, exist, "categoryId");
            exist.setUpdateTime(LocalDateTime.now());
            categoryMapper.updateById(exist);
            return exist.getCategoryId();
        }
        po.setCreateTime(LocalDateTime.now());
        po.setUpdateTime(LocalDateTime.now());
        if (po.getSort() == null) {
            po.setSort(0);
        }
        categoryMapper.insert(po);
        return po.getCategoryId();
    }

    @Override
    public boolean updateCategory(CategoryParam param) {
        if (ObjectUtil.isNull(param.getCategoryId())) {
            return false;
        }
        CategoryPO po = new CategoryPO();
        BeanUtil.copyProperties(param, po);
        po.setCategoryId(param.getCategoryId());
        po.setUpdateTime(LocalDateTime.now());
        return categoryMapper.updateById(po) > 0;
    }

    @Override
    public boolean deleteCategory(Long categoryId) {
        // 递归收集子树
        List<CategoryPO> all = categoryMapper.selectList(null);
        Map<Long, List<CategoryPO>> childrenMap = all.stream()
                .collect(Collectors.groupingBy(CategoryPO::getParentId));
        List<Long> toDelete = new ArrayList<>();
        collectDescendants(categoryId, childrenMap, toDelete);
        toDelete.add(categoryId);

        contentCategoryMapper.delete(Wrappers.lambdaQuery(ContentCategoryPO.class)
                .in(ContentCategoryPO::getCategoryId, toDelete));
        return categoryMapper.deleteBatchIds(toDelete) > 0;
    }

    private void collectDescendants(Long parentId, Map<Long, List<CategoryPO>> childrenMap, List<Long> acc) {
        List<CategoryPO> children = childrenMap.get(parentId);
        if (children == null) {
            return;
        }
        for (CategoryPO child : children) {
            acc.add(child.getCategoryId());
            collectDescendants(child.getCategoryId(), childrenMap, acc);
        }
    }

    @Override
    public CategoryVO getCategory(Long categoryId) {
        CategoryPO po = categoryMapper.selectById(categoryId);
        if (po == null) {
            return null;
        }
        CategoryVO vo = new CategoryVO();
        BeanUtil.copyProperties(po, vo);
        return vo;
    }

    @Override
    public List<CategoryVO> listCategoryTree(CategoryPageParam param) {
        LambdaQueryWrapper<CategoryPO> w = Wrappers.lambdaQuery(CategoryPO.class);
        if (StrUtil.isNotBlank(param.getCategoryType())) {
            w.eq(CategoryPO::getCategoryType, param.getCategoryType());
        }
        if (StrUtil.isNotBlank(param.getName())) {
            w.like(CategoryPO::getName, param.getName());
        }
        w.orderByAsc(CategoryPO::getParentId).orderByAsc(CategoryPO::getSort);
        List<CategoryPO> all = categoryMapper.selectList(w);
        return buildTree(all);
    }

    private List<CategoryVO> buildTree(List<CategoryPO> all) {
        Map<Long, CategoryVO> voMap = new LinkedHashMap<>();
        for (CategoryPO po : all) {
            CategoryVO vo = new CategoryVO();
            BeanUtil.copyProperties(po, vo);
            voMap.put(po.getCategoryId(), vo);
        }
        List<CategoryVO> roots = new ArrayList<>();
        for (CategoryVO vo : voMap.values()) {
            Long pid = vo.getParentId() == null ? 0L : vo.getParentId();
            if (pid == 0L) {
                roots.add(vo);
            } else {
                CategoryVO parent = voMap.get(pid);
                if (parent != null) {
                    if (parent.getChildren() == null) {
                        parent.setChildren(new ArrayList<>());
                    }
                    parent.getChildren().add(vo);
                } else {
                    roots.add(vo);
                }
            }
        }
        return roots;
    }

    @Override
    public List<ContentBriefVO> listCategoryContents(Long categoryId) {
        List<ContentCategoryPO> relations = contentCategoryMapper.selectList(Wrappers.lambdaQuery(ContentCategoryPO.class)
                .eq(ContentCategoryPO::getCategoryId, categoryId));
        if (relations.isEmpty()) {
            return List.of();
        }
        List<Long> contentIds = relations.stream().map(ContentCategoryPO::getContentId).distinct().collect(Collectors.toList());
        List<ContentPO> contents = contentMapper.selectList(Wrappers.lambdaQuery(ContentPO.class)
                .in(ContentPO::getContentId, contentIds));
        return contents.stream().map(c -> toBrief(c, null)).collect(Collectors.toList());
    }

    // ===================== 内容-演员 关联 =====================

    @Override
    public boolean bindActor(ContentActorParam param) {
        if (ObjectUtil.isNull(param.getContentId()) || ObjectUtil.isNull(param.getActorId())) {
            return false;
        }
        ContentActorPO exist = contentActorMapper.selectOne(Wrappers.lambdaQuery(ContentActorPO.class)
                .eq(ContentActorPO::getContentId, param.getContentId())
                .eq(ContentActorPO::getActorId, param.getActorId())
                .eq(ContentActorPO::getRoleType, param.getRoleType()));
        if (exist != null) {
            if (StrUtil.isNotBlank(param.getCharacterName())) {
                exist.setCharacterName(param.getCharacterName());
            }
            if (param.getSort() != null) {
                exist.setSort(param.getSort());
            }
            exist.setUpdateTime(LocalDateTime.now());
            return contentActorMapper.updateById(exist) > 0;
        }
        ContentActorPO po = new ContentActorPO();
        BeanUtil.copyProperties(param, po);
        po.setCreateTime(LocalDateTime.now());
        po.setUpdateTime(LocalDateTime.now());
        if (po.getSort() == null) {
            po.setSort(0);
        }
        return contentActorMapper.insert(po) > 0;
    }

    @Override
    public boolean unbindActor(Long contentId, Long actorId, String roleType) {
        return contentActorMapper.delete(Wrappers.lambdaQuery(ContentActorPO.class)
                .eq(ContentActorPO::getContentId, contentId)
                .eq(ContentActorPO::getActorId, actorId)
                .eq(ContentActorPO::getRoleType, roleType)) > 0;
    }

    @Override
    public boolean setContentActors(Long contentId, List<ContentActorParam> list) {
        contentActorMapper.delete(Wrappers.lambdaQuery(ContentActorPO.class)
                .eq(ContentActorPO::getContentId, contentId));
        if (list == null || list.isEmpty()) {
            return true;
        }
        for (ContentActorParam p : list) {
            if (ObjectUtil.isNull(p.getActorId()) || ObjectUtil.isNull(p.getContentId())) {
                p.setContentId(contentId);
            }
            ContentActorPO po = new ContentActorPO();
            BeanUtil.copyProperties(p, po);
            po.setContentId(contentId);
            po.setCreateTime(LocalDateTime.now());
            po.setUpdateTime(LocalDateTime.now());
            if (po.getSort() == null) {
                po.setSort(0);
            }
            contentActorMapper.insert(po);
        }
        return true;
    }

    @Override
    public List<ActorVO> listContentActors(Long contentId) {
        List<ContentActorPO> relations = contentActorMapper.selectList(Wrappers.lambdaQuery(ContentActorPO.class)
                .eq(ContentActorPO::getContentId, contentId)
                .orderByAsc(ContentActorPO::getSort));
        List<ActorVO> result = new ArrayList<>();
        for (ContentActorPO r : relations) {
            ActorPO actor = actorMapper.selectById(r.getActorId());
            if (actor == null) {
                continue;
            }
            ActorVO vo = toActorVO(actor);
            vo.setRoleType(r.getRoleType());
            vo.setCharacterName(r.getCharacterName());
            result.add(vo);
        }
        return result;
    }

    // ===================== 内容-分类 关联 =====================

    @Override
    public boolean bindCategory(ContentCategoryParam param) {
        if (ObjectUtil.isNull(param.getContentId()) || ObjectUtil.isNull(param.getCategoryId())) {
            return false;
        }
        ContentCategoryPO exist = contentCategoryMapper.selectOne(Wrappers.lambdaQuery(ContentCategoryPO.class)
                .eq(ContentCategoryPO::getContentId, param.getContentId())
                .eq(ContentCategoryPO::getCategoryId, param.getCategoryId()));
        if (exist != null) {
            if (param.getSort() != null) {
                exist.setSort(param.getSort());
                exist.setUpdateTime(LocalDateTime.now());
                contentCategoryMapper.updateById(exist);
            }
            return true;
        }
        ContentCategoryPO po = new ContentCategoryPO();
        BeanUtil.copyProperties(param, po);
        po.setCreateTime(LocalDateTime.now());
        po.setUpdateTime(LocalDateTime.now());
        if (po.getSort() == null) {
            po.setSort(0);
        }
        return contentCategoryMapper.insert(po) > 0;
    }

    @Override
    public boolean unbindCategory(Long contentId, Long categoryId) {
        return contentCategoryMapper.delete(Wrappers.lambdaQuery(ContentCategoryPO.class)
                .eq(ContentCategoryPO::getContentId, contentId)
                .eq(ContentCategoryPO::getCategoryId, categoryId)) > 0;
    }

    @Override
    public boolean setContentCategories(Long contentId, List<Long> categoryIds) {
        contentCategoryMapper.delete(Wrappers.lambdaQuery(ContentCategoryPO.class)
                .eq(ContentCategoryPO::getContentId, contentId));
        if (categoryIds == null || categoryIds.isEmpty()) {
            return true;
        }
        for (Long cid : categoryIds) {
            ContentCategoryPO po = new ContentCategoryPO();
            po.setContentId(contentId);
            po.setCategoryId(cid);
            po.setSort(0);
            po.setCreateTime(LocalDateTime.now());
            po.setUpdateTime(LocalDateTime.now());
            contentCategoryMapper.insert(po);
        }
        return true;
    }

    @Override
    public List<CategoryVO> listContentCategories(Long contentId) {
        List<ContentCategoryPO> relations = contentCategoryMapper.selectList(Wrappers.lambdaQuery(ContentCategoryPO.class)
                .eq(ContentCategoryPO::getContentId, contentId)
                .orderByAsc(ContentCategoryPO::getSort));
        List<CategoryVO> result = new ArrayList<>();
        for (ContentCategoryPO r : relations) {
            CategoryPO cat = categoryMapper.selectById(r.getCategoryId());
            if (cat == null) {
                continue;
            }
            CategoryVO vo = new CategoryVO();
            BeanUtil.copyProperties(cat, vo);
            result.add(vo);
        }
        return result;
    }

    @Override
    public boolean setContentRelation(ContentRelationParam param) {
        if (ObjectUtil.isNull(param.getContentId())) {
            return false;
        }
        setContentActors(param.getContentId(), param.getActors());
        setContentCategories(param.getContentId(), param.getCategoryIds());
        return true;
    }

    // ===================== 转换 =====================

    private ActorVO toActorVO(ActorPO po) {
        ActorVO vo = new ActorVO();
        BeanUtil.copyProperties(po, vo);
        return vo;
    }

    private ContentBriefVO toBrief(ContentPO c, ContentActorPO relation) {
        ContentBriefVO vo = new ContentBriefVO();
        vo.setContentId(c.getContentId());
        vo.setTitle(StrUtil.isNotBlank(c.getTitle()) ? c.getTitle() : c.getTitleCn());
        vo.setContentType(c.getContentType());
        vo.setReleaseYear(c.getReleaseYear());
        vo.setMainPosterUrl(c.getMainPosterUrl());
        if (relation != null) {
            vo.setRoleType(relation.getRoleType());
            vo.setCharacterName(relation.getCharacterName());
        }
        return vo;
    }
}
