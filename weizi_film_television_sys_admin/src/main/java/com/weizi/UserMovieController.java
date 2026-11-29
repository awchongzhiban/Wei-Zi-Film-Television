package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.weizi.common.domain.dto.MovieDTO;
import com.weizi.common.domain.dto.dataParam.MovieParam;
import com.weizi.common.domain.po.GenrePO;
import com.weizi.common.mapper.GenreMapper;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.MovieService;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 前台影片详情接口（/user/movie）。
 *
 * <p><b>为什么需要它：</b>管理端的 {@code /admin/movie/getDetail} 只接受 movieId，
 * 而前台详情页与播放页的路由参数是 movieMd5。此前详情页依赖 URL 上的 {@code ?id=} 透传 movieId，
 * 一旦来源页没带（例如从播放页点"返回"），movieId 为空，详情页就静默拿不到
 * 主海报 / 海报集 / 影片类型 / 简介 / 评分，表现为"页面缺内容"且无任何报错。
 *
 * <p>本接口以 movieMd5 为唯一入口（movieId 可选兼容），使详情页不再依赖来源页透传，
 * 从任何入口进入都能拿到完整元数据。该路径位于 {@code /user/**}，Security 已 permitAll，
 * 且只做只读查询，不涉及任何写操作。
 */
@Slf4j
@RestController
@RequestMapping("user/movie")
public class UserMovieController {

    private final MovieService movieService;
    private final GenreMapper genreMapper;

    public UserMovieController(MovieService movieService, GenreMapper genreMapper) {
        this.movieService = movieService;
        this.genreMapper = genreMapper;
    }

    /**
     * 影片搜索：按影片名 / 演员名模糊匹配，只返回已可播放的影片。
     *
     * <p>家庭片库积累到几十上百部后，"找不到片"会让平台失去意义，
     * 因此搜索是前台的一等公民能力。keyword 为空时等价于"列出全部可播放影片"。
     */
    @GetMapping("search")
    public WeiZiResult search(@RequestParam(value = "keyword", required = false) String keyword,
                              @RequestParam(value = "pageNum", required = false) Long pageNum,
                              @RequestParam(value = "pageSize", required = false) Long pageSize) {
        try {
            return WeiZiResult.success(movieService.searchMovies(keyword, pageNum, pageSize));
        } catch (Exception e) {
            log.error("前台搜索失败, keyword={}", keyword, e);
            return WeiZiResult.error("搜索失败，请稍后重试");
        }
    }

    /**
     * 全部影片类型（供前台筛选区渲染）。
     *
     * <p>只返回<b>确实有可播放影片</b>的类型：否则片库里某类型一部片都没有，
     * 筛选栏却列出来，家人点进去是空结果，只会徒增困惑。
     */
    @GetMapping("genres")
    public WeiZiResult genres() {
        try {
            List<GenrePO> genres = genreMapper.selectAllGenres();
            if (ObjectUtil.isEmpty(genres)) {
                return WeiZiResult.success(Collections.emptyList());
            }
            // 统计每个类型下有多少可播放影片，并过滤掉 0 部的
            List<Map<String, Object>> result = new ArrayList<>();
            for (GenrePO g : genres) {
                int count = movieService.countPlayableByGenreId(g.getGenreId());
                if (count <= 0) {
                    continue;
                }
                Map<String, Object> item = new HashMap<>(4);
                item.put("genreId", g.getGenreId());
                item.put("genreName", g.getGenreName());
                item.put("movieCount", count);
                result.add(item);
            }
            return WeiZiResult.success(result);
        } catch (Exception e) {
            log.error("查询影片类型失败", e);
            return WeiZiResult.error("查询影片类型失败");
        }
    }

    /**
     * 相似影片（详情页"相关推荐"）。
     *
     * <p>详情页此前是个死胡同——看到最后只有一个出口，看完就走。
     * 补上相关内容，让家人能顺着继续找片，也是主流视频站的标准做法。
     */
    @GetMapping("similar")
    public WeiZiResult similar(@RequestParam(value = "movieMd5", required = false) String movieMd5,
                               @RequestParam(value = "movieId", required = false) Long movieId,
                               @RequestParam(value = "limit", required = false) Long limit) {
        Long targetId = movieId;
        try {
            if (ObjectUtil.isNull(targetId)) {
                if (StrUtil.isBlank(movieMd5)) {
                    return WeiZiResult.error("movieMd5 或 movieId 至少传一个！");
                }
                MovieDTO dto = movieService.selectByMovieMd5(movieMd5);
                if (ObjectUtil.isNull(dto) || ObjectUtil.isNull(dto.getMovieId())) {
                    return WeiZiResult.success(Collections.emptyList());
                }
                targetId = dto.getMovieId();
            }
            MovieParam param = movieService.searchMovieParamById(targetId);
            Long channelId = (param == null) ? null : param.getChannelId();
            return WeiZiResult.success(movieService.similarMovies(targetId, channelId, limit));
        } catch (Exception e) {
            // 推荐是锦上添花，失败不能影响详情页主体渲染
            log.warn("查询相似影片失败, movieMd5={}", movieMd5, e);
            return WeiZiResult.success(Collections.emptyList());
        }
    }

    /**
     * 影片详情（按 movieMd5 查询；同时兼容传 movieId）。
     * 返回内容与 /admin/movie/getDetail 一致：主海报、海报集、影片类型、简介、评分等。
     */
    @GetMapping("detail")
    public WeiZiResult detail(@RequestParam(value = "movieMd5", required = false) String movieMd5,
                              @RequestParam(value = "movieId", required = false) Long movieId) {
        if (StrUtil.isBlank(movieMd5) && ObjectUtil.isNull(movieId)) {
            return WeiZiResult.error("movieMd5 或 movieId 至少传一个！");
        }

        Long targetId = movieId;
        if (ObjectUtil.isNull(targetId)) {
            try {
                MovieDTO dto = movieService.selectByMovieMd5(movieMd5);
                if (ObjectUtil.isNull(dto) || ObjectUtil.isNull(dto.getMovieId())) {
                    log.warn("前台详情查询：影片不存在, movieMd5={}", movieMd5);
                    return WeiZiResult.error("该影片不存在！");
                }
                targetId = dto.getMovieId();
            } catch (Exception e) {
                log.error("前台详情查询：按 movieMd5 反查失败, movieMd5={}", movieMd5, e);
                return WeiZiResult.error("查询影片信息失败，请稍后重试");
            }
        }

        try {
            MovieParam movieParam = movieService.searchMovieParamById(targetId);
            if (ObjectUtil.isEmpty(movieParam)) {
                return WeiZiResult.error("该影片不存在！");
            }
            return WeiZiResult.success(movieParam);
        } catch (Exception e) {
            log.error("前台详情查询：加载详情失败, movieId={}", targetId, e);
            return WeiZiResult.error("查询影片信息失败，请稍后重试");
        }
    }
}
