package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.domain.po.UserFavoritePO;
import com.weizi.common.domain.vo.list.MovieVO;
import com.weizi.common.mapper.MovieMapper;
import com.weizi.common.mapper.UserFavoriteMapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.FavoriteService;
import com.weizi.common.service.UserService;
import com.weizi.common.utils.imageutils.ImageUtils;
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
 * 收藏服务。
 * 收藏列表需要海报/片名等展示信息，因此分两步：先查收藏关系，再按 md5 批量取影片，
 * 避免 N+1。
 */
@Slf4j
@Service
public class FavoriteServiceImpl implements FavoriteService {

    private final UserFavoriteMapper favoriteMapper;
    private final MovieMapper movieMapper;
    private final UserService userService;
    private final ImageUtils imageUtils;
    private final MinioConfig minioConfig;

    public FavoriteServiceImpl(UserFavoriteMapper favoriteMapper, MovieMapper movieMapper, UserService userService,
                               ImageUtils imageUtils, MinioConfig minioConfig) {
        this.favoriteMapper = favoriteMapper;
        this.movieMapper = movieMapper;
        this.userService = userService;
        this.imageUtils = imageUtils;
        this.minioConfig = minioConfig;
    }

    @Override
    public WeiZiResult toggle(String movieMd5, Long contentId, Long episodeId) {
        Long userId = requireUserId();
        if (userId == null) {
            return WeiZiResult.error("请先登录");
        }
        if (StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.error("movieMd5不可为空");
        }

        UserFavoritePO exist = favoriteMapper.selectOne(new LambdaQueryWrapper<UserFavoritePO>()
                .eq(UserFavoritePO::getUserId, userId)
                .eq(UserFavoritePO::getMovieMd5, movieMd5));

        boolean favored;
        if (ObjectUtil.isNotNull(exist)) {
            favoriteMapper.deleteById(exist.getFavoriteId());
            favored = false;
        } else {
            UserFavoritePO po = new UserFavoritePO();
            po.setUserId(userId);
            po.setMovieMd5(movieMd5);
            po.setContentId(contentId);
            po.setEpisodeId(episodeId);
            favoriteMapper.insert(po);
            favored = true;
        }
        Map<String, Object> data = new HashMap<>();
        data.put("favored", favored);
        return WeiZiResult.success(favored ? "已收藏" : "已取消收藏", data);
    }

    @Override
    public WeiZiResult check(String movieMd5) {
        Long userId = userService.currentUserId();
        if (userId == null || StrUtil.isBlank(movieMd5)) {
            return WeiZiResult.success(false);
        }
        Long count = favoriteMapper.selectCount(new LambdaQueryWrapper<UserFavoritePO>()
                .eq(UserFavoritePO::getUserId, userId)
                .eq(UserFavoritePO::getMovieMd5, movieMd5));
        return WeiZiResult.success(count != null && count > 0);
    }

    @Override
    public WeiZiPageResult<?> page(Long pageNum, Long pageSize) {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return new WeiZiPageResult<>(Collections.emptyList(), 0);
        }
        long pn = (pageNum == null || pageNum < 1) ? 1 : pageNum;
        long ps = (pageSize == null || pageSize < 1) ? 20 : Math.min(pageSize, 100);

        Page<UserFavoritePO> page = new Page<>(pn, ps);
        favoriteMapper.selectPage(page, new LambdaQueryWrapper<UserFavoritePO>()
                .eq(UserFavoritePO::getUserId, userId)
                .orderByDesc(UserFavoritePO::getCreateTime));

        List<UserFavoritePO> records = page.getRecords();
        if (ObjectUtil.isEmpty(records)) {
            return new WeiZiPageResult<>(Collections.emptyList(), 0);
        }

        // 按 md5 批量取影片信息，保持收藏顺序
        Set<String> md5s = records.stream()
                .map(UserFavoritePO::getMovieMd5)
                .filter(StrUtil::isNotBlank)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
        List<MoviePO> movies = movieMapper.selectList(new LambdaQueryWrapper<MoviePO>()
                .in(MoviePO::getMovieMd5, md5s)
                .select(MoviePO::getMovieId, MoviePO::getMovieName, MoviePO::getMainPoster,
                        MoviePO::getMovieMd5, MoviePO::getIsVip,
                        MoviePO::getRatingScore, MoviePO::getRatingCount));
        Map<String, MoviePO> movieMap = new HashMap<>();
        if (ObjectUtil.isNotEmpty(movies)) {
            for (MoviePO m : movies) {
                movieMap.put(m.getMovieMd5(), m);
            }
        }

        List<MovieVO> list = new ArrayList<>();
        for (UserFavoritePO fav : records) {
            MoviePO m = movieMap.get(fav.getMovieMd5());
            if (ObjectUtil.isNull(m)) {
                continue;   // 影片已被删除，跳过而不是显示空白卡片
            }
            MovieVO vo = new MovieVO();
            vo.setMovieId(m.getMovieId());
            vo.setMovieName(m.getMovieName());
            if (StrUtil.isNotBlank(m.getMainPoster())) {
                vo.setMainPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(), m.getMovieMd5().concat("/" + m.getMainPoster())));
            }
            vo.setMovieMd5(m.getMovieMd5());
            vo.setIsVip(m.getIsVip());
            vo.setRatingScore(m.getRatingScore());
            vo.setRatingCount(m.getRatingCount());
            list.add(vo);
        }
        return new WeiZiPageResult<>(list, page.getTotal());
    }

    @Override
    public WeiZiResult remove(String movieMd5) {
        Long userId = requireUserId();
        if (userId == null) {
            return WeiZiResult.error("请先登录");
        }
        favoriteMapper.deleteByUserAndMovie(userId, movieMd5);
        return WeiZiResult.success("已取消收藏");
    }

    @Override
    public WeiZiResult count() {
        Long userId = userService.currentUserId();
        if (userId == null) {
            return WeiZiResult.success(0);
        }
        Long count = favoriteMapper.selectCount(new LambdaQueryWrapper<UserFavoritePO>()
                .eq(UserFavoritePO::getUserId, userId));
        return WeiZiResult.success(count == null ? 0 : count);
    }

    private Long requireUserId() {
        return userService.currentUserId();
    }
}
