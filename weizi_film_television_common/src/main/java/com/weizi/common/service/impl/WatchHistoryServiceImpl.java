package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.domain.po.WatchHistoryPO;
import com.weizi.common.domain.vo.list.MovieVO;
import com.weizi.common.mapper.MovieMapper;
import com.weizi.common.mapper.WatchHistoryMapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.UserService;
import com.weizi.common.service.WatchHistoryService;
import com.weizi.common.utils.imageutils.ImageUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 观看历史服务。
 * <p>
 * 进度上报由前端定时触发（如每 15 秒），因此采用"存在则更新、不存在则插入"的 upsert，
 * 而不是无脑 insert，否则历史表会被同一影片的重复记录撑爆。
 */
@Slf4j
@Service
public class WatchHistoryServiceImpl implements WatchHistoryService {

    /**
     * 观看进度达到该百分比即视为"已看完"，不再出现在"继续观看"里。
     *
     * <p>设为 95 而不是 100：片尾通常还有几分钟演职员表，多数人不会真看到
     * duration 结束，按 100 判定会导致看完的片一直挂在"继续观看"上。
     */
    private static final int FINISH_THRESHOLD = 95;

    private final WatchHistoryMapper historyMapper;
    private final MovieMapper movieMapper;
    private final UserService userService;
    private final ImageUtils imageUtils;
    private final MinioConfig minioConfig;

    public WatchHistoryServiceImpl(WatchHistoryMapper historyMapper, MovieMapper movieMapper, UserService userService,
                                   ImageUtils imageUtils, MinioConfig minioConfig) {
        this.historyMapper = historyMapper;
        this.movieMapper = movieMapper;
        this.userService = userService;
        this.imageUtils = imageUtils;
        this.minioConfig = minioConfig;
    }

    @Override
    public WeiZiResult report(String movieMd5, Integer progressSeconds, Integer durationSeconds,
                              Long contentId, Long episodeId) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            // 未登录不上报：历史记录必须绑定真实用户，否则换设备即丢失
            return WeiZiResult.error("请先登录");
        }
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }
        int progress = (progressSeconds == null || progressSeconds < 0) ? 0 : progressSeconds;

        WatchHistoryPO exist = historyMapper.selectByUserAndMovie(userId, movieMd5);
        if (ObjectUtil.isNotNull(exist)) {
            // 进度回退（用户拖动进度条往回跳）时不覆盖，避免把最新进度改小
            int oldProgress = exist.getProgressSeconds() == null ? 0 : exist.getProgressSeconds();
            exist.setProgressSeconds(Math.max(oldProgress, progress));
            if (durationSeconds != null && durationSeconds > 0) {
                exist.setDurationSeconds(durationSeconds);
            }
            exist.setLastWatchTime(LocalDateTime.now());
            historyMapper.updateById(exist);
        } else {
            WatchHistoryPO po = new WatchHistoryPO();
            po.setUserId(userId);
            po.setMovieMd5(movieMd5);
            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            po.setProgressSeconds(progress);
            po.setDurationSeconds(durationSeconds);
            po.setLastWatchTime(LocalDateTime.now());
            historyMapper.insert(po);
        }
        return WeiZiResult.success();
    }

    @Override
    public WeiZiResult progress(String movieMd5) {
        Long userId = userService.currentUserId();
        if (userId == null || StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.success(null);
        }
        WatchHistoryPO po = historyMapper.selectByUserAndMovie(userId, movieMd5);
        if (ObjectUtil.isNull(po)) {
            return WeiZiResult.success(null);
        }
        Map<String, Object> data = new HashMap<>();
        data.put("progressSeconds", po.getProgressSeconds());
        data.put("durationSeconds", po.getDurationSeconds());
        data.put("lastWatchTime", po.getLastWatchTime());
        return WeiZiResult.success(data);
    }

    @Override
    public WeiZiPageResult<?> page(Long pageNum, Long pageSize) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return new WeiZiPageResult<>(Collections.emptyList(), 0);
        }
        long pn = (pageNum == null || pageNum < 1) ? 1 : pageNum;
        long ps = (pageSize == null || pageSize < 1) ? 20 : Math.min(pageSize, 100);

        Page<WatchHistoryPO> page = new Page<>(pn, ps);
        historyMapper.selectPage(page, new LambdaQueryWrapper<WatchHistoryPO>()
                .eq(WatchHistoryPO::getUserId, userId)
                .orderByDesc(WatchHistoryPO::getLastWatchTime));

        List<WatchHistoryPO> records = page.getRecords();
        if (ObjectUtil.isEmpty(records)) {
            return new WeiZiPageResult<>(Collections.emptyList(), 0);
        }

        List<Map<String, Object>> list = buildItems(records);
        return new WeiZiPageResult<>(list, page.getTotal());
    }

    @Override
    public WeiZiResult continueWatching(Integer limit) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            // 未登录时返回空列表而非报错：首页不该因为没登录就弹错误提示
            return WeiZiResult.success(Collections.emptyList());
        }
        int max = (limit == null || limit < 1) ? 12 : Math.min(limit, 50);

        // 多取一些：下面要过滤掉已看完的，取少了会导致"明明有在看的却不显示"
        Page<WatchHistoryPO> page = new Page<>(1, (long) max * 3);
        historyMapper.selectPage(page, new LambdaQueryWrapper<WatchHistoryPO>()
                .eq(WatchHistoryPO::getUserId, userId)
                .orderByDesc(WatchHistoryPO::getLastWatchTime));

        List<Map<String, Object>> all = buildItems(page.getRecords());
        List<Map<String, Object>> result = all.stream()
                .filter(it -> ((Number) it.get("percent")).intValue() < FINISH_THRESHOLD)
                .limit(max)
                .toList();
        return WeiZiResult.success(result);
    }

    /**
     * 把观看记录组装成前端可直接渲染的条目（影片信息 + 观看进度）。
     *
     * <p>page() 与 continueWatching() 共用这段逻辑，避免两处各写一遍导致行为不一致。
     */
    private List<Map<String, Object>> buildItems(List<WatchHistoryPO> records) {
        if (ObjectUtil.isEmpty(records)) {
            return Collections.emptyList();
        }

        Set<String> md5s = records.stream()
                .map(WatchHistoryPO::getMovieMd5)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
        List<MoviePO> movies = movieMapper.selectList(new LambdaQueryWrapper<MoviePO>()
                .in(MoviePO::getMovieMd5, md5s)
                .select(MoviePO::getMovieId, MoviePO::getMovieName, MoviePO::getMainPoster,
                        MoviePO::getMovieMd5, MoviePO::getIsVip));
        Map<String, MoviePO> movieMap = new HashMap<>();
        if (ObjectUtil.isNotEmpty(movies)) {
            for (MoviePO m : movies) {
                movieMap.put(m.getMovieMd5(), m);
            }
        }

        List<Map<String, Object>> list = new ArrayList<>();
        for (WatchHistoryPO h : records) {
            MoviePO m = movieMap.get(h.getMovieMd5());
            if (ObjectUtil.isNull(m)) {
                continue;   // 影片已删除，跳过
            }
            Map<String, Object> item = new HashMap<>();
            item.put("movieId", m.getMovieId());
            item.put("movieName", m.getMovieName());
            item.put("mainPoster", StrUtil.isNotBlank(m.getMainPoster())
                    ? imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(), m.getMovieMd5().concat("/" + m.getMainPoster()))
                    : null);
            item.put("movieMd5", m.getMovieMd5());
            item.put("isVip", m.getIsVip());
            item.put("progressSeconds", h.getProgressSeconds());
            item.put("durationSeconds", h.getDurationSeconds());
            item.put("lastWatchTime", h.getLastWatchTime());
            // 观看百分比，前端用于进度条
            int dur = h.getDurationSeconds() == null ? 0 : h.getDurationSeconds();
            int prog = h.getProgressSeconds() == null ? 0 : h.getProgressSeconds();
            item.put("percent", dur > 0 ? Math.min(100, prog * 100 / dur) : 0);
            list.add(item);
        }
        return list;
    }

    @Override
    public WeiZiResult remove(String movieMd5) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return WeiZiResult.error("请先登录");
        }
        historyMapper.deleteByUserAndMovie(userId, movieMd5);
        return WeiZiResult.success("已删除");
    }

    @Override
    public WeiZiResult clear() {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return WeiZiResult.error("请先登录");
        }
        historyMapper.deleteByUser(userId);
        return WeiZiResult.success("已清空观看历史");
    }
}
