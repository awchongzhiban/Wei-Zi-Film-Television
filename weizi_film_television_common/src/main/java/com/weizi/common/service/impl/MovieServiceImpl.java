package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.domain.dto.MovieToGenreDTO;
import com.weizi.common.domain.dto.MovieDTO;
import com.weizi.common.domain.dto.dataParam.FileInfoParam;
import com.weizi.common.domain.dto.dataParam.MovieGroupParam;
import com.weizi.common.domain.dto.dataParam.MovieParam;
import com.weizi.common.domain.dto.pageParam.MovieParamDTO;
import com.weizi.common.domain.po.ChannelPO;
import com.weizi.common.domain.po.ContentMediaPO;
import com.weizi.common.domain.po.ContentPO;
import com.weizi.common.domain.po.GenrePO;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.domain.vo.list.MovieVO;
import com.weizi.common.mapper.ChannelMapper;
import com.weizi.common.mapper.ContentMapper;
import com.weizi.common.mapper.ContentMediaMapper;
import com.weizi.common.mapper.GenreMapper;
import com.weizi.common.mapper.MovieMapper;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.service.MovieService;
import com.weizi.common.taskProcessors.TranscodeTaskManager;
import com.weizi.common.utils.PageParamUtil;
import com.weizi.common.utils.fileOperationUtils.FileOperationUtils;
import com.weizi.common.utils.imageutils.ImageUtils;
import com.weizi.common.utils.redis.RedisCacheUtil;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

@Slf4j
@Service
public class MovieServiceImpl extends ServiceImpl<MovieMapper, MoviePO> implements MovieService {
    private final MinioConfig minioConfig;
    private final ImageUtils imageUtils;
    private final RedisCacheUtil redisCacheUtil;
    private final FileOperationUtils fileOperationUtils;
    private final GenreMapper genreMapper;
    private final ChannelMapper channelMapper;
    private final ContentMediaMapper contentMediaMapper;
    private final ContentMapper contentMapper;
    private final TranscodeTaskManager transcodeTaskManager;
    private final RedisTemplate<String, String> redisTemplate;

    private static final String META_KEY_PREFIX = "movie:meta:";
    private static final long META_TTL_MINUTES = 10;

    public MovieServiceImpl(MinioConfig minioConfig, ImageUtils imageUtils, RedisCacheUtil redisCacheUtil, FileOperationUtils fileOperationUtils, GenreMapper genreMapper, ChannelMapper channelMapper, ContentMediaMapper contentMediaMapper, ContentMapper contentMapper, @Lazy TranscodeTaskManager transcodeTaskManager, RedisTemplate<String, String> redisTemplate) {
        this.minioConfig = minioConfig;
        this.imageUtils = imageUtils;
        this.redisCacheUtil = redisCacheUtil;
        this.fileOperationUtils = fileOperationUtils;
        this.genreMapper = genreMapper;
        this.channelMapper = channelMapper;
        this.contentMediaMapper = contentMediaMapper;
        this.contentMapper = contentMapper;
        this.transcodeTaskManager = transcodeTaskManager;
        this.redisTemplate = redisTemplate;
    }

    @Override
    public WeiZiPageResult<MovieVO> selectList(MovieParamDTO movieParamDto) {
        // 查询总记录数
        int total = baseMapper.countTotal(movieParamDto.getMovieName());
        // 如果总记录数为 0，则直接返回
        if (total == 0) return new WeiZiPageResult<>(null, 0);
        // 计算分页查询的偏移量（归一 pageNum/pageSize，避免 pageNum=0 算出负数 LIMIT 导致 500）
        Long pageNum = PageParamUtil.offset(movieParamDto.getPageNum(), movieParamDto.getPageSize());
        Long pageSize = PageParamUtil.normalizePageSize(movieParamDto.getPageSize());
        // 执行分页查询
        List<MovieDTO> records = baseMapper.selectMoviePage(movieParamDto.getMovieName(), pageNum, pageSize);
        List<Long> movieIdList = records.stream().map(MovieDTO::getMovieId).toList();
        List<MovieToGenreDTO> movieToGenreDTOS = genreMapper.selectGenreIdAndNameByMovieIds(movieIdList);
        // 构建一个Map来快速查找每个movieId对应的genreIds
        Map<Long, List<Long>> movieIdToGenreIdsMap = movieToGenreDTOS.stream()
                .collect(Collectors.groupingBy(MovieToGenreDTO::getMovieId,
                        Collectors.mapping(MovieToGenreDTO::getGenreId, Collectors.toList())));
        List<MovieVO> recordsVO = records.stream().map(dto -> {
            MovieVO vo = new MovieVO();
            BeanUtils.copyProperties(dto, vo);
            if (dto.getMainPoster() != null) {
                vo.setMainPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(), dto.getMovieMd5().concat("/" + dto.getMainPoster())));
            }
            if (dto.getPoster() != null) {
               vo.setPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMoviePoster(), dto.getMovieMd5().concat("/" + dto.getPoster())));
            }
            // 根据movieId从map中获取对应的genreIds并设置到vo中
            vo.setGenreIdList(movieIdToGenreIdsMap.getOrDefault(dto.getMovieId(), Collections.emptyList()));
            return vo;
        }).toList();
        return new WeiZiPageResult<>(recordsVO, total);
    }

    /**
     * 前台搜索：按影片名 / 演员名模糊匹配，且只返回已可播放的影片。
     *
     * <p>与 selectList 的区别（也是它必须单独存在的原因）：
     * <ol>
     *   <li>selectList 是管理端列表，<b>不过滤 is_player</b>，会把转码未完成的片也列出来；
     *       前台搜索若照搬，家人搜到后点进去播不了，是很难排查的体验问题。</li>
     *   <li>selectList 只匹配 movie_name，而搜索还应支持"按演员找片"
     *       （家里人常常只记得"那个谁演的"）。</li>
     * </ol>
     */
    @Override
    public WeiZiPageResult<MovieVO> searchMovies(String keyword, Long pageNum, Long pageSize) {
        Long offset = PageParamUtil.offset(pageNum, pageSize);
        Long size = PageParamUtil.normalizePageSize(pageSize);

        int total = baseMapper.countSearch(keyword);
        if (total == 0) {
            return new WeiZiPageResult<>(Collections.emptyList(), 0);
        }

        List<MovieDTO> records = baseMapper.selectSearchPage(keyword, offset, size);
        if (ObjectUtil.isEmpty(records)) {
            return new WeiZiPageResult<>(Collections.emptyList(), total);
        }

        List<Long> movieIdList = records.stream().map(MovieDTO::getMovieId).toList();
        Map<Long, List<Long>> movieIdToGenreIdsMap = Collections.emptyMap();
        if (ObjectUtil.isNotEmpty(movieIdList)) {
            List<MovieToGenreDTO> genreDTOS = genreMapper.selectGenreIdAndNameByMovieIds(movieIdList);
            if (ObjectUtil.isNotEmpty(genreDTOS)) {
                movieIdToGenreIdsMap = genreDTOS.stream()
                        .collect(Collectors.groupingBy(MovieToGenreDTO::getMovieId,
                                Collectors.mapping(MovieToGenreDTO::getGenreId, Collectors.toList())));
            }
        }
        Map<Long, List<Long>> finalGenreMap = movieIdToGenreIdsMap;

        List<MovieVO> vos = records.stream().map(dto -> {
            MovieVO vo = new MovieVO();
            BeanUtils.copyProperties(dto, vo);
            if (dto.getMainPoster() != null) {
                vo.setMainPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(),
                        dto.getMovieMd5().concat("/" + dto.getMainPoster())));
            }
            if (dto.getPoster() != null) {
                vo.setPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMoviePoster(),
                        dto.getMovieMd5().concat("/" + dto.getPoster())));
            }
            vo.setGenreIdList(finalGenreMap.getOrDefault(dto.getMovieId(), Collections.emptyList()));
            return vo;
        }).toList();

        return new WeiZiPageResult<>(vos, total);
    }

    @Override
    public int countPlayableByGenreId(Long genreId) {
        if (genreId == null) {
            return 0;
        }
        return baseMapper.countPlayableByGenreId(genreId);
    }

    @Override
    public List<MovieVO> similarMovies(Long movieId, Long channelId, Long limit) {
        if (movieId == null) {
            return Collections.emptyList();
        }
        int max = (limit == null || limit < 1) ? 12 : Math.min(limit.intValue(), 30);

        List<MovieVO> list = baseMapper.selectSimilarMovies(movieId, channelId, (long) max);
        if (ObjectUtil.isEmpty(list)) {
            return Collections.emptyList();
        }

        // 与列表接口保持一致：把海报 objectName 转成可访问 URL
        return list.stream().peek(vo -> {
            if (StrUtil.isNotBlank(vo.getMainPoster())) {
                vo.setMainPoster(imageUtils.buildObjectUrl(
                        minioConfig.getBucketNameMovieMainPoster(),
                        vo.getMovieMd5().concat("/" + vo.getMainPoster())));
            }
        }).toList();
    }

    @Override
    public Map<Long, String> selectAllChannels() {
        List<ChannelPO> channels = channelMapper.selectAllChannels(); // 假设selectAllChannels返回所有Channel的列表
        return channels.stream()
                .collect(Collectors.toMap(ChannelPO::getChannelId, ChannelPO::getChannelName));
    }

    @Override
    public Map<Long, String> selectAllGenres() {
        List<GenrePO> genres = genreMapper.selectAllGenres(); // 假设selectAllGenres返回所有Genre的列表
        return genres.stream()
                .collect(Collectors.toMap(GenrePO::getGenreId, GenrePO::getGenreName));
    }

    @Override
    public MovieDTO checkMovieExist(FileInfoParam fileInfoParam) {
        // 先查询是否存在
        MovieDTO movieDTO = baseMapper.selectByMovieMd5(fileInfoParam.getMovieMd5());

        if (ObjectUtil.isNull(movieDTO))
            return null;

        // 存在并且没合并和缓存不存在的时候就执行缓存
        if (!movieDTO.getIsMerge() && ObjectUtil.isNull(redisCacheUtil.getCacheMapValue("movieNoMerge", movieDTO.getMovieId().toString())))
            redisCacheUtil.setCacheMapValue("movieNoMerge", movieDTO.getMovieId().toString(), JSONObject.toJSONString(movieDTO));
        return movieDTO;
    }

    @Override
    public Long saveMovie(FileInfoParam fileInfoParam) {
        MoviePO moviePO = new MoviePO();
        moviePO.setMovieName(fileInfoParam.getFileName());
        moviePO.setFileType(fileInfoParam.getFileType());
        moviePO.setFileSize(fileInfoParam.getFileSize());
        moviePO.setMovieMd5(fileInfoParam.getMovieMd5());
        moviePO.setMovieShardTotal(fileInfoParam.getMovieShardTotal());
        moviePO.setIsMerge(false);
        moviePO.setMediaType(StrUtil.blankToDefault(fileInfoParam.getMediaType(), "MOVIE"));
        moviePO.setRelativePath(StrUtil.blankToDefault(
                fileInfoParam.getRelativePath(),
                fileInfoParam.getMovieMd5() + "." + fileInfoParam.getFileType()
        ));
        moviePO.setSeasonNo(fileInfoParam.getSeasonNo());
        moviePO.setEpisodeNo(fileInfoParam.getEpisodeNo());
        moviePO.setJellyfinItemId(fileInfoParam.getJellyfinItemId());
        moviePO.setRatingScore(java.math.BigDecimal.ZERO);
        moviePO.setRatingCount(0);
        moviePO.setAdminId(WeiZiSecurityUtil.getAdminId());
        try {
            if (baseMapper.insert(moviePO) > 0) {
                redisCacheUtil.setCacheMapValue("movieNoMerge", moviePO.getMovieId().toString(), JSONObject.toJSONString(moviePO));
                return moviePO.getMovieId();
            }
        } catch (Exception e) {
            log.info("saveMovie ServiceImpl 插入失败！原因: {}", e.getMessage());
        }
        return null;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean removeMovieCache(Long movieId) {
        if (baseMapper.updateMergeChunksByMovieId(movieId) > 0) {
            try {
                redisCacheUtil.delCacheMapValue("movieNoMerge", movieId.toString());
                return true;
            } catch (Exception e) {
                log.error("Error during merging chunks: {}", e.getMessage());
            }
        }
        return false;
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean deleteMovie(Long movieId, String movieMd5, int totalIndex) {
        try {
            MovieDTO movieDTO = baseMapper.selectByMovieMd5(movieMd5);
            if (ObjectUtil.isNull(movieDTO)) {
                log.warn("deleteMovie skipped, movie not found, movieId={}, movieMd5={}", movieId, movieMd5);
                return false;
            }
            transcodeTaskManager.stopAndRemoveTask(movieMd5);
             // 根据id执行删除
             baseMapper.deleteById(movieId);
             evictMovieMeta(movieMd5);
             // 移除即删除：清理播放相关 Redis 缓存
             try {
                 var playbackKeys = redisCacheUtil.keys("playback:*:" + movieMd5);
                 if (playbackKeys != null && !playbackKeys.isEmpty()) {
                     redisCacheUtil.deleteObject(playbackKeys);
                 }
             } catch (Exception ignored) {
             }
             redisCacheUtil.delCacheMapValue("movieNoMerge", movieId.toString());
             // 删除所有的临时分片文件
             fileOperationUtils.removeSliceFiles(movieMd5, totalIndex);
             // 删除单个文件
             boolean sourceDeleteOk = fileOperationUtils.removeFile(movieMd5 + "." + movieDTO.getFileType());
              // 删除转码后的m3u8/ts目录
              fileOperationUtils.deleteMovieSlicesFromMinio(movieMd5);
              boolean sourceExists = fileOperationUtils.isSourceObjectExists(movieMd5, movieDTO.getFileType());
              int sliceCount = fileOperationUtils.getSliceObjectCount(movieMd5);
              log.info("deleteMovie verify | movieMd5={} | sourceDeleteOk={} | sourceExistsAfterDelete={} | sliceObjectCount={}",
                      movieMd5, sourceDeleteOk, sourceExists, sliceCount);
              return true;
          } catch (Exception e) {
              log.error("Error during deleting movie: {}", e.getMessage());
          }
          return false;
      }

    @Override
    public MovieDTO selectByMovieMd5(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return null;
        }
        String cacheKey = META_KEY_PREFIX + movieMd5;
        try {
            String cached = redisTemplate.opsForValue().get(cacheKey);
            if (cached != null) {
                return JSON.parseObject(cached, MovieDTO.class);
            }
        } catch (Exception e) {
            log.warn("selectByMovieMd5 读缓存失败，回退DB | md5={} | {}", movieMd5, e.getMessage());
        }
        MovieDTO db = baseMapper.selectByMovieMd5(movieMd5);
        if (db != null) {
            try {
                redisTemplate.opsForValue().set(cacheKey, JSON.toJSONString(db), META_TTL_MINUTES, TimeUnit.MINUTES);
            } catch (Exception e) {
                log.warn("selectByMovieMd5 写缓存失败，忽略 | md5={}", movieMd5);
            }
        }
        return db;
    }

    private void evictMovieMeta(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return;
        }
        try {
            redisTemplate.delete(META_KEY_PREFIX + movieMd5);
        } catch (Exception ignored) {
            // 失效失败不影响主流程
        }
    }

    @Override
    public void updateIsPlayerByMovieMd5(String movieMd5) {
        baseMapper.updateIsPlayerByMovieMd5(movieMd5);
        evictMovieMeta(movieMd5);
    }

    @Transactional(rollbackFor = Exception.class)
    @Override
    public boolean deleteMergeMovie(String movieMd5) {
        MovieDTO movieDTO = baseMapper.selectByMovieMd5(movieMd5);
        if (movieDTO == null) {
            return false;
        }
        transcodeTaskManager.stopAndRemoveTask(movieMd5);
        Long movieId = movieDTO.getMovieId();
        baseMapper.deleteById(movieId);
        evictMovieMeta(movieMd5);
        // 移除即删除：清理播放相关 Redis 缓存，避免 movie 已删但 playback:* 缓存仍返回旧播放列表
        try {
            var playbackKeys = redisCacheUtil.keys("playback:*:" + movieMd5);
            if (playbackKeys != null && !playbackKeys.isEmpty()) {
                redisCacheUtil.deleteObject(playbackKeys);
                log.info("deleteMergeMovie 清理播放缓存 | movieMd5={} | 删除键数={}", movieMd5, playbackKeys.size());
            }
        } catch (Exception e) {
            log.warn("deleteMergeMovie 清理播放缓存异常 | movieMd5={} | {}", movieMd5, e.getMessage());
        }
        redisCacheUtil.delCacheMapValue("movieNoMerge", movieId.toString());
        boolean sourceDeleteOk = fileOperationUtils.removeFile(movieMd5 + "." + movieDTO.getFileType());
         fileOperationUtils.deleteMovieSlicesFromMinio(movieMd5);
         boolean sourceExists = fileOperationUtils.isSourceObjectExists(movieMd5, movieDTO.getFileType());
         int sliceCount = fileOperationUtils.getSliceObjectCount(movieMd5);
         log.info("deleteMergeMovie verify | movieMd5={} | sourceDeleteOk={} | sourceExistsAfterDelete={} | sliceObjectCount={}",
                 movieMd5, sourceDeleteOk, sourceExists, sliceCount);
         return true;
      }

    @Override
    public MoviePO selectById(Long movieId) {
        return baseMapper.selectById(movieId);
    }

    @Override
    public MovieParam searchMovieParamById(Long movieId) {
        MovieParam movieParam = baseMapper.selectMovieParamById(movieId);
        if (movieParam == null) return null;
        String md5 = movieParam.getMovieMd5();
        String mainPoster = movieParam.getMainPoster();
        String poster = movieParam.getPoster();
        // 防空：mainPoster/poster 为 NULL 时不拼 md5/null，避免生成坏 URL（由 Content 级主海报兜底）
        if (StrUtil.isNotBlank(mainPoster)) {
            movieParam.setMainPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(), md5 + "/" + mainPoster));
        }
        if (StrUtil.isNotBlank(poster)) {
            movieParam.setPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMoviePoster(), md5 + "/" + poster));
        }

        // 关联查询 Content 级数据（图集/预告片/简介/VIP/主海报兜底）
        try {
            fillContentFields(movieParam, md5);
        } catch (Exception e) {
            log.warn("searchMovieParamById 填充内容字段失败（非致命） | movieId={} | {}", movieId, e.getMessage());
        }

        // 影片类型名称（genreIdList → genreNameList）
        try {
            List<Long> genreIds = movieParam.getGenreIdList();
            if (ObjectUtil.isNotEmpty(genreIds)) {
                List<GenrePO> genres = genreMapper.selectBatchIds(genreIds);
                if (ObjectUtil.isNotEmpty(genres)) {
                    movieParam.setGenreNameList(genres.stream().map(GenrePO::getGenreName).distinct().collect(Collectors.toList()));
                }
            }
        } catch (Exception e) {
            log.warn("searchMovieParamById 填充类型名称失败（非致命） | movieId={} | {}", movieId, e.getMessage());
        }
        return movieParam;
    }

    /**
     * 通过 movieMd5 查找关联的 ContentPO，将内容级字段填充到 MovieParam。
     * 查询路径：ContentMediaPO(ownerType=CONTENT, movieMd5) → ContentPO(contentId)
     * 说明：Content 与 Movie 的海报/图集同处一个图片桶（bucketImage），故可直接用对象路径生成可访问 URL。
     */
    private void fillContentFields(MovieParam param, String movieMd5) {
        try {
            List<Long> ownerIds = contentMediaMapper.selectOwnerIdsByMovieMd5("CONTENT", movieMd5);
            if (ownerIds == null || ownerIds.isEmpty()) return;
            Long contentId = ownerIds.get(0);
            ContentPO content = contentMapper.selectById(contentId);
            if (content == null) return;
            param.setDescription(content.getDescription());
            // 图集：对象路径 JSON → 可访问 URL 数组（海报集）
            param.setImages(imageUtils.buildObjectUrlListJson(minioConfig.getBucketNameMovieMainPoster(), content.getPosterGalleryJson()));
            param.setTrailerUrl(imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(), content.getTrailerUrl()));
            param.setIsVip(content.getIsVipOnly());
            // 主海报兜底：Movie 表无海报时，用 Content 级主海报（对象路径）生成 URL
            if (StrUtil.isBlank(param.getMainPoster()) && StrUtil.isNotBlank(content.getMainPosterUrl())) {
                param.setMainPoster(imageUtils.buildObjectUrl(minioConfig.getBucketNameMovieMainPoster(), content.getMainPosterUrl()));
            }
        } catch (Exception e) {
            log.warn("fillContentFields 异常（非致命） | movieMd5={} | {}", movieMd5, e.getMessage());
        }
    }

    @Override
    public Boolean updateMovieMainPoster(String posterFileName, Long movieId) {
        return baseMapper.updateMainPosterById(posterFileName, movieId) > 0;
    }

    @Override
    public Boolean updateMoviePoster(String posterFileName, Long movieId) {
        return baseMapper.updatePosterById(posterFileName, movieId) > 0;
    }

    @Override
    public boolean updateMovieGroup(MovieGroupParam movieGroupParam) {
        return baseMapper.updateMovieGroup(movieGroupParam.getStatus(), movieGroupParam.getChannelId(), movieGroupParam.getMovieIdList()) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateMovie(MovieParam movieParam) {
        try {
            List<Long> genreIdList = movieParam.getGenreIdList();
            // 先去重
            movieParam.setGenreIdList(genreIdList.stream().distinct().collect(Collectors.toList()));

            // 删除原有关联
            int deletedCount = genreMapper.deleteGenreIdListByMovieId(movieParam.getGenreIdList(), movieParam.getMovieId());
            if (deletedCount < 0) {
                log.error("删除电影类型关联失败");
                return false;
            }

            // 新增新的关联
            int insertedCount = genreMapper.insertGenreIdListByMovieId(movieParam.getGenreIdList(), movieParam.getMovieId());
            if (insertedCount < 0) {
                log.error("新增电影类型关联失败");
                return false;
            }

            // 更新电影基本信息
            int updatedRows = baseMapper.updateMovie(movieParam.getMovieName(), movieParam.getStatus(), movieParam.getChannelId(), movieParam.getMovieId());
            if (updatedRows <= 0) {
                log.error("电影信息更新失败，没有行受到影响");
                return false;
            }

            return true; // 所有操作成功，返回true
        } catch (Exception e) {
            log.error("更新电影信息过程中发生异常: {}", e.getMessage(), e);
            return false; // 捕获到任何异常也返回false
        }
    }

    @Override
    public List<MoviePO> selectNeedTranscodeMovies() {
        return baseMapper.selectNeedTranscodeMovies();
    }

    @Override
    public List<MoviePO> selectPlayableMovies() {
        return baseMapper.selectPlayableMovies();
    }

    @Override
    public void resetIsPlayerByMovieMd5(String movieMd5) {
        baseMapper.resetIsPlayerByMovieMd5(movieMd5);
    }
}
