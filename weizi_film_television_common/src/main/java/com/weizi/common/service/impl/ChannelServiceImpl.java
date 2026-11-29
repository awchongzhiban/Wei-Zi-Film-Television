package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.dto.pageParam.ChannelParamDTO;
import com.weizi.common.domain.po.ChannelPO;
import com.weizi.common.domain.vo.list.ChannelVO;
import com.weizi.common.domain.vo.list.MovieVO;
import com.weizi.common.mapper.ChannelMapper;
import com.weizi.common.mapper.MovieMapper;
import com.weizi.common.service.ChannelService;
import com.weizi.common.utils.PageParamUtil;
import com.weizi.common.utils.imageutils.ImageUtils;
import com.weizi.common.utils.redis.RedisCacheUtil;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class ChannelServiceImpl extends ServiceImpl<ChannelMapper, ChannelPO> implements ChannelService {
    private final MinioConfig minioConfig;
    private final ImageUtils imageUtils;
    private final RedisCacheUtil redisCacheUtil;
    private final MovieMapper movieMapper;

    public ChannelServiceImpl(MinioConfig minioConfig, ImageUtils imageUtils, RedisCacheUtil redisCacheUtil, MovieMapper movieMapper) {
        this.minioConfig = minioConfig;
        this.imageUtils = imageUtils;
        this.redisCacheUtil = redisCacheUtil;
        this.movieMapper = movieMapper;
    }

    @Override
    public List<ChannelVO> getChannelList() {
        // 先查询redis缓存
        List<ChannelVO> channelVOListCache = redisCacheUtil.getCacheList("channelList");
        // 如果缓存为空，则查询数据库
        if (ObjectUtil.isEmpty(channelVOListCache)) {
            List<ChannelVO> channelVOListDB = baseMapper.getChannelList();
            // 缓存数据
            redisCacheUtil.setCacheList("channelList", channelVOListDB);
            return channelVOListDB;
        }
        return channelVOListCache;
    }

    @Override
    public List<ChannelVO> getHotTags() {
        // 先查询redis缓存
        List<ChannelVO> channelVOListCache = redisCacheUtil.getCacheList("channelHotTags");
        if (ObjectUtil.isEmpty(channelVOListCache)) {
            List<ChannelVO> channelVOListDB = baseMapper.getHotTags();
            // 缓存数据
            redisCacheUtil.setCacheList("channelHotTags", channelVOListDB);
            return channelVOListDB;
        }
        return channelVOListCache;
    }

    /**
     * 允许的排序方式白名单。
     * Mapper 里已用 {@code <choose>} 做了一层防护，这里再收一次：
     * 纵深防御，避免将来有人在 XML 里误加 ${} 时直接被外部输入利用。
     */
    private static final Set<String> ALLOWED_ORDER_BY = Set.of("latest", "rating", "oldest");

    private String normalizeOrderBy(String orderBy) {
        if (orderBy == null || orderBy.isBlank()) {
            return "latest";
        }
        String v = orderBy.trim();
        return ALLOWED_ORDER_BY.contains(v) ? v : "latest";
    }

    @Override
    public List<MovieVO> getMovieChannelList(ChannelParamDTO channelParamDTO) {
        // 计算分页查询的偏移量（归一 pageNum/pageSize，避免 pageNum=0 算出负数 LIMIT 导致 500）
        Long pageNum = PageParamUtil.offset(channelParamDTO.getPageNum(), channelParamDTO.getPageSize());
        Long pageSize = PageParamUtil.normalizePageSize(channelParamDTO.getPageSize());
        List<MovieVO> movieChannelList = movieMapper.getMovieChannelList(
                channelParamDTO.getChannelId(),
                channelParamDTO.getGenreId(),
                normalizeOrderBy(channelParamDTO.getOrderBy()),
                pageNum,
                pageSize);
        if (ObjectUtil.isEmpty(movieChannelList)) return null;
        movieChannelList.forEach(movieVO -> {
            if (ObjectUtil.isNotEmpty(movieVO.getMainPoster())) {
                movieVO.setMainPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(), movieVO.getMovieMd5().concat("/" + movieVO.getMainPoster())));
            }
        });
        return movieChannelList;
    }
}
