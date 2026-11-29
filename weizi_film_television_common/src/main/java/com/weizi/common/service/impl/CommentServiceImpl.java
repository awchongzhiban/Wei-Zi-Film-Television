package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.weizi.common.domain.dto.dataParam.CommentSendParam;
import com.weizi.common.domain.po.CommentLikePO;
import com.weizi.common.domain.po.CommentPO;
import com.weizi.common.domain.po.UserPO;
import com.weizi.common.domain.vo.list.CommentVO;
import com.weizi.common.mapper.CommentLikeMapper;
import com.weizi.common.mapper.CommentMapper;
import com.weizi.common.mapper.UserMapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.CommentService;
import com.weizi.common.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 评论服务。
 * <p>
 * 采用"一级评论 + 楼中楼"结构：
 * - 列表接口只返回一级评论，并附带前 N 条回复预览（避免一次拉全量）
 * - 展开更多回复走独立的 replies 接口
 * <p>
 * 用户信息（昵称/头像）通过批量查 user 表再内存映射，避免每条评论一次查询。
 */
@Slf4j
@Service
public class CommentServiceImpl implements CommentService {

    /** 一级评论下默认展示的回复预览条数 */
    private static final int REPLY_PREVIEW_SIZE = 2;

    private final CommentMapper commentMapper;
    private final CommentLikeMapper commentLikeMapper;
    private final UserMapper userMapper;
    private final UserService userService;

    public CommentServiceImpl(CommentMapper commentMapper, CommentLikeMapper commentLikeMapper,
                              UserMapper userMapper, UserService userService) {
        this.commentMapper = commentMapper;
        this.commentLikeMapper = commentLikeMapper;
        this.userMapper = userMapper;
        this.userService = userService;
    }

    @Override
    public WeiZiResult send(CommentSendParam param) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return WeiZiResult.error("请先登录后再评论");
        }
        if (ObjectUtil.isNull(param) || StrUtil.isBlank(param.getContent())) {
            return WeiZiResult.error("评论内容不能为空");
        }
        if (StrUtil.isBlank(param.getMovieMd5())) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        String content = param.getContent().trim();
        if (content.length() > 1000) {
            return WeiZiResult.error("评论不能超过1000字");
        }

        // 回复时必须校验父评论存在，避免脏数据
        if (ObjectUtil.isNotNull(param.getParentId())) {
            CommentPO parent = commentMapper.selectById(param.getParentId());
            if (ObjectUtil.isNull(parent) || Integer.valueOf(3).equals(parent.getStatus())) {
                return WeiZiResult.error("被回复的评论不存在");
            }
        }

        CommentPO po = new CommentPO();
        po.setMovieMd5(param.getMovieMd5());
        po.setContentId(param.getContentId());
        po.setEpisodeId(param.getEpisodeId());
        po.setUserId(userId);
        po.setParentId(param.getParentId());
        po.setContent(content);
        po.setLikeCount(0);
        po.setReplyCount(0);
        po.setStatus(1);
        commentMapper.insert(po);

        // 回复需累加父评论的回复数
        if (ObjectUtil.isNotNull(param.getParentId())) {
            CommentPO parent = commentMapper.selectById(param.getParentId());
            int replyCount = commentMapper.countReplies(param.getParentId());
            CommentPO update = new CommentPO();
            update.setCommentId(parent.getCommentId());
            update.setReplyCount(replyCount);
            commentMapper.updateById(update);
        }

        return WeiZiResult.success("评论成功", toVO(po, userId, false));
    }

    @Override
    public WeiZiResult list(String movieMd5, Long pageNum, Long pageSize) {
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        Long userId = userService.currentUserId();
        long pn = (pageNum == null || pageNum < 1) ? 1 : pageNum;
        long ps = (pageSize == null || pageSize < 1) ? 20 : Math.min(pageSize, 100);

        Page<CommentPO> page = new Page<>(pn, ps);
        commentMapper.selectPage(page, new LambdaQueryWrapper<CommentPO>()
                .eq(CommentPO::getMovieMd5, movieMd5)
                .isNull(CommentPO::getParentId)      // 一级评论
                .eq(CommentPO::getStatus, 1)
                .orderByDesc(CommentPO::getCreateTime));

        List<CommentPO> records = page.getRecords();
        if (ObjectUtil.isEmpty(records)) {
            return WeiZiResult.success(new WeiZiPageResult<>(Collections.emptyList(), 0));
        }

        List<CommentVO> vos = new ArrayList<>(records.size());
        for (CommentPO po : records) {
            CommentVO vo = toVO(po, userId, isLiked(po.getCommentId(), userId));
            // 附带回复预览
            List<CommentPO> replies = commentMapper.selectList(new LambdaQueryWrapper<CommentPO>()
                    .eq(CommentPO::getParentId, po.getCommentId())
                    .eq(CommentPO::getStatus, 1)
                    .orderByAsc(CommentPO::getCreateTime)
                    .last("LIMIT " + REPLY_PREVIEW_SIZE));
            if (ObjectUtil.isNotEmpty(replies)) {
                List<CommentVO> replyVOs = new ArrayList<>(replies.size());
                for (CommentPO r : replies) {
                    replyVOs.add(toVO(r, userId, isLiked(r.getCommentId(), userId)));
                }
                vo.setReplies(replyVOs);
            }
            vos.add(vo);
        }
        fillUserInfo(vos);
        return WeiZiResult.success(new WeiZiPageResult<>(vos, page.getTotal()));
    }

    @Override
    public WeiZiResult replies(Long parentId, Long pageNum, Long pageSize) {
        if (ObjectUtil.isNull(parentId)) {
            return WeiZiResult.error("parentId不可为空");
        }
        Long userId = userService.currentUserId();
        long pn = (pageNum == null || pageNum < 1) ? 1 : pageNum;
        long ps = (pageSize == null || pageSize < 1) ? 20 : Math.min(pageSize, 100);

        Page<CommentPO> page = new Page<>(pn, ps);
        commentMapper.selectPage(page, new LambdaQueryWrapper<CommentPO>()
                .eq(CommentPO::getParentId, parentId)
                .eq(CommentPO::getStatus, 1)
                .orderByAsc(CommentPO::getCreateTime));

        List<CommentVO> vos = page.getRecords().stream()
                .map(po -> toVO(po, userId, isLiked(po.getCommentId(), userId)))
                .collect(Collectors.toList());
        fillUserInfo(vos);
        return WeiZiResult.success(new WeiZiPageResult<>(vos, page.getTotal()));
    }

    @Override
    public WeiZiResult like(Long commentId) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return WeiZiResult.error("请先登录");
        }
        if (ObjectUtil.isNull(commentId)) {
            return WeiZiResult.error("commentId不可为空");
        }
        CommentPO po = commentMapper.selectById(commentId);
        if (ObjectUtil.isNull(po) || Integer.valueOf(3).equals(po.getStatus())) {
            return WeiZiResult.error("评论不存在");
        }

        boolean liked = isLiked(commentId, userId);
        if (liked) {
            commentLikeMapper.delete(new LambdaQueryWrapper<CommentLikePO>()
                    .eq(CommentLikePO::getCommentId, commentId)
                    .eq(CommentLikePO::getUserId, userId));
            po.setLikeCount(Math.max(0, (po.getLikeCount() == null ? 0 : po.getLikeCount()) - 1));
        } else {
            CommentLikePO likePO = new CommentLikePO();
            likePO.setCommentId(commentId);
            likePO.setUserId(userId);
            commentLikeMapper.insert(likePO);
            po.setLikeCount((po.getLikeCount() == null ? 0 : po.getLikeCount()) + 1);
        }
        CommentPO update = new CommentPO();
        update.setCommentId(commentId);
        update.setLikeCount(po.getLikeCount());
        commentMapper.updateById(update);

        Map<String, Object> data = new HashMap<>();
        data.put("liked", !liked);
        data.put("likeCount", po.getLikeCount());
        return WeiZiResult.success(data);
    }

    @Override
    public WeiZiResult delete(Long commentId) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return WeiZiResult.error("请先登录");
        }
        CommentPO po = commentMapper.selectById(commentId);
        if (ObjectUtil.isNull(po)) {
            return WeiZiResult.error("评论不存在");
        }
        if (!userId.equals(po.getUserId())) {
            return WeiZiResult.error("只能删除自己的评论");
        }
        // 逻辑删除：保留楼层结构，避免子回复变成孤儿或楼层错乱
        CommentPO update = new CommentPO();
        update.setCommentId(commentId);
        update.setStatus(3);
        commentMapper.updateById(update);
        return WeiZiResult.success("已删除");
    }

    @Override
    public WeiZiResult count(String movieMd5) {
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        Long count = commentMapper.selectCount(new LambdaQueryWrapper<CommentPO>()
                .eq(CommentPO::getMovieMd5, movieMd5)
                .eq(CommentPO::getStatus, 1));
        return WeiZiResult.success(count == null ? 0 : count);
    }

    // ==================== 内部方法 ====================

    private CommentVO toVO(CommentPO po, Long currentUserId, boolean liked) {
        CommentVO vo = new CommentVO();
        vo.setCommentId(po.getCommentId());
        vo.setMovieMd5(po.getMovieMd5());
        vo.setContentId(po.getContentId());
        vo.setEpisodeId(po.getEpisodeId());
        vo.setUserId(po.getUserId());
        vo.setParentId(po.getParentId());
        vo.setContent(po.getContent());
        vo.setLikeCount(po.getLikeCount());
        vo.setReplyCount(po.getReplyCount());
        vo.setCreateTime(po.getCreateTime());
        vo.setLiked(liked);
        vo.setSelf(currentUserId != null && currentUserId.equals(po.getUserId()));
        return vo;
    }

    private boolean isLiked(Long commentId, Long userId) {
        if (userId == null || commentId == null) {
            return false;
        }
        try {
            Integer c = commentLikeMapper.existsLike(commentId, userId);
            return c != null && c > 0;
        } catch (Exception e) {
            return false;
        }
    }

    /** 批量填充评论作者昵称与头像（含回复），避免 N+1 */
    private void fillUserInfo(List<CommentVO> vos) {
        if (ObjectUtil.isEmpty(vos)) {
            return;
        }
        Set<Long> userIds = new java.util.HashSet<>();
        for (CommentVO vo : vos) {
            if (vo.getUserId() != null) {
                userIds.add(vo.getUserId());
            }
            if (ObjectUtil.isNotEmpty(vo.getReplies())) {
                for (CommentVO r : vo.getReplies()) {
                    if (r.getUserId() != null) {
                        userIds.add(r.getUserId());
                    }
                }
            }
        }
        if (userIds.isEmpty()) {
            return;
        }
        List<UserPO> users = userMapper.selectBatchIds(userIds);
        Map<Long, UserPO> userMap = new HashMap<>();
        if (ObjectUtil.isNotEmpty(users)) {
            for (UserPO u : users) {
                userMap.put(u.getUserId(), u);
            }
        }
        for (CommentVO vo : vos) {
            UserPO u = userMap.get(vo.getUserId());
            if (u != null) {
                vo.setNickname(StrUtil.isNotBlank(u.getNickname()) ? u.getNickname() : u.getUsername());
                vo.setAvatar(u.getAvatar());
            }
            if (ObjectUtil.isNotEmpty(vo.getReplies())) {
                for (CommentVO r : vo.getReplies()) {
                    UserPO ru = userMap.get(r.getUserId());
                    if (ru != null) {
                        r.setNickname(StrUtil.isNotBlank(ru.getNickname()) ? ru.getNickname() : ru.getUsername());
                        r.setAvatar(ru.getAvatar());
                    }
                }
            }
        }
    }
}
