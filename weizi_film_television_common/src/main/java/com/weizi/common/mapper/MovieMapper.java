package com.weizi.common.mapper;

import com.weizi.common.domain.dto.MovieDTO;
import com.weizi.common.domain.dto.dataParam.MovieParam;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.domain.vo.list.MovieVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface MovieMapper extends BaseMapperX<MoviePO> {

    int countTotal(@Param("movieName") String movieName);

    List<MovieDTO> selectMoviePage(@Param("movieName") String movieName, @Param("pageNum") Long pageNum, @Param("pageSize") Long pageSize);

    /** 前台搜索：总条数（keyword 可为空，表示只按"可播放"筛选全部） */
    int countSearch(@Param("keyword") String keyword);

    /** 前台搜索：分页结果（按影片名/演员名模糊匹配，仅可播放） */
    List<MovieDTO> selectSearchPage(@Param("keyword") String keyword, @Param("pageNum") Long pageNum, @Param("pageSize") Long pageSize);

    MovieDTO selectByMovieMd5(@Param("movieMd5") String movieMd5);

    int updateMergeChunksByMovieId(@Param("movieId") Long movieId);

    void updateIsPlayerByMovieMd5(@Param("movieMd5") String movieMd5);

    int updateMainPosterById(@Param("mainPoster") String mainPoster, @Param("movieId") Long movieId);

    int updatePosterById(@Param("poster") String poster, @Param("movieId") Long movieId);

    int updateMovie(@Param("movieName") String movieName, @Param("status") Boolean status, @Param("channelId") Long channelId, @Param("movieId") Long movieId);

    MovieParam selectMovieParamById(@Param("movieId") Long movieId);

    int updateMovieGroup(@Param("status") Boolean status, @Param("channelId") Long channelId, @Param("movieIdList") List<Long> movieIdList);

    /** 统计某类型下"可播放"的影片数量（用于过滤掉没有影片的空类型） */
    int countPlayableByGenreId(@Param("genreId") Long genreId);

    /**
     * 相似影片：与指定影片共享类型（或同频道）的其他可播放影片。
     * 用 OR 而不是 AND——同类型优先，但类型数据不全时至少能靠频道兜底推荐。
     */
    List<MovieVO> selectSimilarMovies(@Param("movieId") Long movieId,
                                      @Param("channelId") Long channelId,
                                      @Param("limit") Long limit);

    List<MovieVO> getMovieChannelList(@Param("channelId") Long channelId,
                                      @Param("genreId") Long genreId,
                                      @Param("orderBy") String orderBy,
                                      @Param("pageNum") Long pageNum,
                                      @Param("pageSize") Long pageSize);

    List<MoviePO> selectNeedTranscodeMovies();

    List<MoviePO> selectPlayableMovies();

    void resetIsPlayerByMovieMd5(@Param("movieMd5") String movieMd5);
}
