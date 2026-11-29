package com.weizi.common.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.weizi.common.domain.dto.MovieDTO;
import com.weizi.common.domain.dto.dataParam.FileInfoParam;
import com.weizi.common.domain.dto.dataParam.MovieGroupParam;
import com.weizi.common.domain.dto.dataParam.MovieParam;
import com.weizi.common.domain.dto.pageParam.MovieParamDTO;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.domain.vo.list.MovieVO;
import com.weizi.common.response.WeiZiPageResult;

import java.util.List;
import java.util.Map;

public interface MovieService extends IService<MoviePO> {
    // 分页查询电影列表
    WeiZiPageResult<MovieVO> selectList(MovieParamDTO movieParamDTO);

    /**
     * 前台搜索：按影片名 / 演员名模糊匹配，仅返回已可播放的影片。
     *
     * @param keyword  关键词，可为空（为空表示按"可播放"列出全部）
     * @param pageNum  页码，从 1 开始
     * @param pageSize 每页条数
     */
    WeiZiPageResult<MovieVO> searchMovies(String keyword, Long pageNum, Long pageSize);

    /** 统计某类型下可播放影片的数量 */
    int countPlayableByGenreId(Long genreId);

    /**
     * 相似影片（详情页"相关推荐"）：共享类型越多越靠前，类型数据缺失时按频道兜底。
     *
     * @param movieId   被推荐的影片自身（会从结果中排除）
     * @param channelId 该影片所属频道，用于兜底
     * @param limit     最多返回条数
     */
    List<MovieVO> similarMovies(Long movieId, Long channelId, Long limit);

    // 通过文件名称和类型检查电影是否存在
    MovieDTO checkMovieExist(FileInfoParam fileInfoParam);

    Long saveMovie(FileInfoParam fileInfoParam);

    boolean removeMovieCache(Long movieId);

    boolean deleteMovie(Long movieId, String movieMd5, int totalIndex);

    MovieDTO selectByMovieMd5(String movieMd5);

    void updateIsPlayerByMovieMd5(String movieMd5);

    boolean deleteMergeMovie(String movieMd5);
    
    MoviePO selectById(Long movieId);

    Boolean updateMovieMainPoster(String imageFileName, Long movieId);

    Boolean updateMoviePoster(String imageFileName, Long movieId);

    boolean updateMovieGroup(MovieGroupParam movieGroupParam);

    boolean updateMovie(MovieParam movieParam);

    MovieParam searchMovieParamById(Long movieId);

    Map<Long, String> selectAllChannels();

    Map<Long, String> selectAllGenres();

    java.util.List<MoviePO> selectNeedTranscodeMovies();

    java.util.List<MoviePO> selectPlayableMovies();

    void resetIsPlayerByMovieMd5(String movieMd5);
}
