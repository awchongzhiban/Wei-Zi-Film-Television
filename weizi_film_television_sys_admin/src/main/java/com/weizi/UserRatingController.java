package com.weizi;

import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.RatingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户端评分接口（/user/rating）。
 * 评分需登录（防止清缓存重复刷分）；查询接口无需登录。
 */
@RestController
@RequestMapping("user/rating")
public class UserRatingController {

    private final RatingService ratingService;

    public UserRatingController(RatingService ratingService) {
        this.ratingService = ratingService;
    }

    /** 提交评分（1~10），重复提交视为修改 */
    @PostMapping("submit")
    public WeiZiResult submit(@RequestParam("movieMd5") String movieMd5,
                              @RequestParam("score") Integer score,
                              @RequestParam(value = "contentId", required = false) Long contentId,
                              @RequestParam(value = "episodeId", required = false) Long episodeId) {
        return ratingService.rate(movieMd5, score, contentId, episodeId);
    }

    /** 我的评分 */
    @GetMapping("my")
    public WeiZiResult my(@RequestParam("movieMd5") String movieMd5) {
        return ratingService.myRating(movieMd5);
    }

    /** 影片评分汇总（平均分 + 人数） */
    @GetMapping("summary")
    public WeiZiResult summary(@RequestParam("movieMd5") String movieMd5) {
        return ratingService.summary(movieMd5);
    }

    /** 取消评分 */
    @PostMapping("cancel")
    public WeiZiResult cancel(@RequestParam("movieMd5") String movieMd5) {
        return ratingService.cancel(movieMd5);
    }
}
