package com.weizi;

import com.weizi.common.domain.dto.dataParam.CommentSendParam;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.CommentService;
import com.weizi.common.service.FavoriteService;
import com.weizi.common.service.WatchHistoryService;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户端互动接口：收藏、观看历史、评论（/user/interaction）。
 * <p>
 * 写操作需登录（由 Service 层校验），读操作对未登录用户返回空数据而非报错，
 * 保证游客浏览时不弹出无意义的错误提示。
 */
@RestController
@RequestMapping("user/interaction")
@Validated
public class UserInteractionController {

    private final FavoriteService favoriteService;
    private final WatchHistoryService watchHistoryService;
    private final CommentService commentService;

    public UserInteractionController(FavoriteService favoriteService,
                                     WatchHistoryService watchHistoryService,
                                     CommentService commentService) {
        this.favoriteService = favoriteService;
        this.watchHistoryService = watchHistoryService;
        this.commentService = commentService;
    }

    // ==================== 收藏 ====================

    /** 切换收藏状态（已收藏则取消，未收藏则收藏） */
    @PostMapping("favorite/toggle")
    public WeiZiResult toggleFavorite(@RequestParam("movieMd5") String movieMd5,
                                      @RequestParam(value = "contentId", required = false) Long contentId,
                                      @RequestParam(value = "episodeId", required = false) Long episodeId) {
        return favoriteService.toggle(movieMd5, contentId, episodeId);
    }

    /** 是否已收藏 */
    @GetMapping("favorite/check")
    public WeiZiResult checkFavorite(@RequestParam("movieMd5") String movieMd5) {
        return favoriteService.check(movieMd5);
    }

    /** 我的收藏 */
    @GetMapping("favorite/list")
    public WeiZiResult favoriteList(@RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
                                    @RequestParam(value = "pageSize", defaultValue = "20") Long pageSize) {
        return WeiZiResult.success(favoriteService.page(pageNum, pageSize));
    }

    /** 取消收藏 */
    @PostMapping("favorite/remove")
    public WeiZiResult removeFavorite(@RequestParam("movieMd5") String movieMd5) {
        return favoriteService.remove(movieMd5);
    }

    /** 收藏数量 */
    @GetMapping("favorite/count")
    public WeiZiResult favoriteCount() {
        return favoriteService.count();
    }

    // ==================== 观看历史 ====================

    /** 上报观看进度 */
    @PostMapping("history/report")
    public WeiZiResult reportHistory(@RequestParam("movieMd5") String movieMd5,
                                     @RequestParam(value = "progressSeconds", defaultValue = "0") Integer progressSeconds,
                                     @RequestParam(value = "durationSeconds", required = false) Integer durationSeconds,
                                     @RequestParam(value = "contentId", required = false) Long contentId,
                                     @RequestParam(value = "episodeId", required = false) Long episodeId) {
        return watchHistoryService.report(movieMd5, progressSeconds, durationSeconds, contentId, episodeId);
    }

    /** 查询我在该影片的观看进度（用于"继续观看"） */
    @GetMapping("history/progress")
    public WeiZiResult historyProgress(@RequestParam("movieMd5") String movieMd5) {
        return watchHistoryService.progress(movieMd5);
    }

    /** "继续观看"：最近观看但尚未看完的影片（首页续播区块用） */
    @GetMapping("history/continue")
    public WeiZiResult continueWatching(@RequestParam(value = "limit", defaultValue = "12") Integer limit) {
        return watchHistoryService.continueWatching(limit);
    }

    /** 我的观看历史 */
    @GetMapping("history/list")
    public WeiZiResult historyList(@RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
                                   @RequestParam(value = "pageSize", defaultValue = "20") Long pageSize) {
        return WeiZiResult.success(watchHistoryService.page(pageNum, pageSize));
    }

    /** 删除单条历史 */
    @PostMapping("history/remove")
    public WeiZiResult removeHistory(@RequestParam("movieMd5") String movieMd5) {
        return watchHistoryService.remove(movieMd5);
    }

    /** 清空历史 */
    @PostMapping("history/clear")
    public WeiZiResult clearHistory() {
        return watchHistoryService.clear();
    }

    // ==================== 评论 ====================

    /** 发表评论 */
    @PostMapping("comment/send")
    public WeiZiResult sendComment(@RequestBody @Validated CommentSendParam param) {
        return commentService.send(param);
    }

    /** 评论列表（一级评论 + 回复预览） */
    @GetMapping("comment/list")
    public WeiZiResult commentList(@RequestParam("movieMd5") String movieMd5,
                                   @RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
                                   @RequestParam(value = "pageSize", defaultValue = "20") Long pageSize) {
        return commentService.list(movieMd5, pageNum, pageSize);
    }

    /** 某条评论的回复列表 */
    @GetMapping("comment/replies")
    public WeiZiResult commentReplies(@RequestParam("parentId") Long parentId,
                                      @RequestParam(value = "pageNum", defaultValue = "1") Long pageNum,
                                      @RequestParam(value = "pageSize", defaultValue = "20") Long pageSize) {
        return commentService.replies(parentId, pageNum, pageSize);
    }

    /** 点赞 / 取消点赞 */
    @PostMapping("comment/like")
    public WeiZiResult likeComment(@RequestParam("commentId") Long commentId) {
        return commentService.like(commentId);
    }

    /** 删除评论 */
    @PostMapping("comment/delete")
    public WeiZiResult deleteComment(@RequestParam("commentId") Long commentId) {
        return commentService.delete(commentId);
    }

    /** 评论总数 */
    @GetMapping("comment/count")
    public WeiZiResult commentCount(@RequestParam("movieMd5") String movieMd5) {
        return commentService.count(movieMd5);
    }
}
