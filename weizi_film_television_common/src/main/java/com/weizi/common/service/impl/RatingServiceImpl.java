package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.domain.po.UserRatingPO;
import com.weizi.common.mapper.MovieMapper;
import com.weizi.common.mapper.UserRatingMapper;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.RatingService;
import com.weizi.common.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 评分服务。
 * <p>
 * 写入策略：先 upsert 明细（唯一键 uk_user_target），再回写 movie 表的聚合字段
 * （rating_score 平均分、rating_count 人数）。聚合冗余存储，避免列表页每次 COUNT/AVG。
 * <p>
 * 身份：登录用户用 userId，未登录用 midHash 兜底（与弹幕同体系）。
 * 未登录时限制不可评分——否则清缓存即可重复刷分，评分将失去意义。
 */
@Slf4j
@Service
public class RatingServiceImpl implements RatingService {

    private final UserRatingMapper userRatingMapper;
    private final MovieMapper movieMapper;
    private final UserService userService;

    public RatingServiceImpl(UserRatingMapper userRatingMapper, MovieMapper movieMapper, UserService userService) {
        this.userRatingMapper = userRatingMapper;
        this.movieMapper = movieMapper;
        this.userService = userService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult rate(String movieMd5, Integer score, Long contentId, Long episodeId) {
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        if (ObjectUtil.isNull(score) || score < 1 || score > 10) {
            return WeiZiResult.error("评分需在1~10之间");
        }

        Long userId = userService.currentUserId();
        String midHash = resolveMidHash(userId);
        if (StrUtil.isBlank(midHash)) {
            return WeiZiResult.error("无法识别用户身份");
        }
        // 评分必须登录：匿名用户清缓存就能重复刷分，数据将不可信
        if (userId == null) {
            return WeiZiResult.error("请先登录后再评分");
        }

        // upsert：有则更新分数，无则插入
        UserRatingPO exist = userRatingMapper.selectMyRating(midHash, movieMd5);
        if (ObjectUtil.isNotNull(exist)) {
            exist.setScore(score);
            exist.setUserId(userId);
            userRatingMapper.updateById(exist);
        } else {
            UserRatingPO po = new UserRatingPO();
            po.setMovieMd5(movieMd5);
            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            po.setMidHash(midHash);
            po.setUserId(userId);
            po.setScore(score);
            userRatingMapper.insert(po);
        }

        MovieRatingAgg agg = recomputeAndWrite(movieMd5);
        Map<String, Object> data = new HashMap<>();
        data.put("score", score);
        data.put("avgScore", agg.avgScore);
        data.put("count", agg.count);
        return WeiZiResult.success("评分成功", data);
    }

    @Override
    public WeiZiResult myRating(String movieMd5) {
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        Long userId = userService.currentUserId();
        String midHash = resolveMidHash(userId);
        if (StrUtil.isBlank(midHash)) {
            return WeiZiResult.success(null);
        }
        UserRatingPO po = userRatingMapper.selectMyRating(midHash, movieMd5);
        if (ObjectUtil.isNull(po)) {
            return WeiZiResult.success(null);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("score", po.getScore());
        data.put("updateTime", po.getUpdateTime());
        return WeiZiResult.success(data);
    }

    @Override
    public WeiZiResult summary(String movieMd5) {
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        MoviePO movie = movieMapper.selectOne(new LambdaQueryWrapper<MoviePO>()
                .eq(MoviePO::getMovieMd5, movieMd5)
                .select(MoviePO::getRatingScore, MoviePO::getRatingCount));
        Map<String, Object> data = new HashMap<>();
        if (ObjectUtil.isNull(movie)) {
            data.put("avgScore", BigDecimal.ZERO);
            data.put("count", 0);
            return WeiZiResult.success(data);
        }
        data.put("avgScore", movie.getRatingScore() == null ? BigDecimal.ZERO : movie.getRatingScore());
        data.put("count", movie.getRatingCount() == null ? 0 : movie.getRatingCount());
        return WeiZiResult.success(data);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WeiZiResult cancel(String movieMd5) {
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        Long userId = userService.currentUserId();
        String midHash = resolveMidHash(userId);
        if (StrUtil.isBlank(midHash)) {
            return WeiZiResult.error("请先登录");
        }
        userRatingMapper.delete(new LambdaQueryWrapper<UserRatingPO>()
                .eq(UserRatingPO::getMidHash, midHash)
                .eq(UserRatingPO::getMovieMd5, movieMd5));
        recomputeAndWrite(movieMd5);
        return WeiZiResult.success("已取消评分");
    }

    // ==================== 内部方法 ====================

    /**
     * 重新计算并回写聚合字段。
     * 全量重算（而非增量加减）更稳：即使出现并发或历史脏数据也能自愈。
     */
    private MovieRatingAgg recomputeAndWrite(String movieMd5) {
        List<UserRatingPO> all = userRatingMapper.selectList(
                new LambdaQueryWrapper<UserRatingPO>()
                        .eq(UserRatingPO::getMovieMd5, movieMd5)
                        .select(UserRatingPO::getScore));
        int count = all == null ? 0 : all.size();
        BigDecimal avg = BigDecimal.ZERO;
        if (count > 0) {
            int sum = 0;
            for (UserRatingPO po : all) {
                sum += (po.getScore() == null ? 0 : po.getScore());
            }
            avg = new BigDecimal(sum)
                    .divide(new BigDecimal(count), 1, RoundingMode.HALF_UP);
        }
        MoviePO update = new MoviePO();
        update.setRatingScore(avg);
        update.setRatingCount(count);
        movieMapper.update(update, new LambdaQueryWrapper<MoviePO>()
                .eq(MoviePO::getMovieMd5, movieMd5));
        return new MovieRatingAgg(avg, count);
    }

    /** 登录用户以 userId 作为身份后缀，匿名用户回退到请求指纹 */
    private String resolveMidHash(Long userId) {
        if (userId != null) {
            return "u" + userId;
        }
        return null;
    }

    private static final class MovieRatingAgg {
        private final BigDecimal avgScore;
        private final int count;

        private MovieRatingAgg(BigDecimal avgScore, int count) {
            this.avgScore = avgScore;
            this.count = count;
        }
    }
}
