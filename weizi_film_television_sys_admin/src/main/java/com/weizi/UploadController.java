package com.weizi;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cn.hutool.core.util.ObjectUtil;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.weizi.common.domain.dto.MovieDTO;
import com.weizi.common.domain.dto.dataParam.FileInfoParam;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.domain.enums.MediaFileTypeEnum;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.MovieService;
import com.weizi.common.utils.fileOperationUtils.FileOperationUtils;
import com.weizi.common.utils.redis.RedisCacheUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@Slf4j
@RestController
@RequestMapping("/admin/upload")
public class UploadController {

    private final RedisCacheUtil redisCacheUtil;
    private final MovieService movieService;
    private final FileOperationUtils fileOperationUtils;

    @Value("${app.allowed-file-types}")
    private List<String> allowedFileTypes;

    public UploadController(
            RedisCacheUtil redisCacheUtil,
            MovieService movieService,
            FileOperationUtils fileOperationUtils
    ) {
        this.redisCacheUtil = redisCacheUtil;
        this.movieService = movieService;
        this.fileOperationUtils = fileOperationUtils;
    }

    /**
     * 验证文件名和类型，获取文件ID
     *
     * @param fileInfoParam 文件信息参数
     * @return 验证结果
     */
    @PostMapping(value = "/uploadMovie/verifyFileNameAndTypeAndGetFileId")
    public WeiZiResult verifyFileNameAndTypeAndGetFileId(@Valid @RequestBody FileInfoParam fileInfoParam) {
        if (!allowedFileTypes.contains(fileInfoParam.getFileType()))
            return WeiZiResult.error("文件类型错误，请重新上传！");
        MediaFileTypeEnum uploadFileType = MediaFileTypeEnum.from(fileInfoParam.getFileType());
        String audioTrackKeyword = fileInfoParam.getAudioTrackKeyword();
        Long subtitleLanguageId = fileInfoParam.getSubtitleLanguageId();
        // 初始化变量
        boolean isExist = false;
        boolean isUpload = true;
        Long movieId;
        int movieIndex = 0;

        // 检查电影是否已存在
        MovieDTO movieDTO = movieService.checkMovieExist(fileInfoParam);
        // 如果存在，处理上传逻辑
        if (movieDTO != null) {
            isExist = true;
            isUpload = !movieDTO.getIsMerge();
            movieId = movieDTO.getMovieId();

            // 断点续传进度改为扫描本地临时分片目录，不再依赖 movie_chunk 表
            movieIndex = fileOperationUtils.getNextShardIndex(fileInfoParam.getMovieMd5());
        } else {
            // 电影不存在，保存电影信息并获取ID
            movieId = movieService.saveMovie(fileInfoParam);
            if (movieId == null) {
                return WeiZiResult.error("数据异常，请重新上传！");
            }
        }

        if (uploadFileType.isVideo()) {
            if (audioTrackKeyword != null && !audioTrackKeyword.isBlank()) {
                redisCacheUtil.setCacheMapValue("movieAudioKeyword", fileInfoParam.getMovieMd5(), audioTrackKeyword.trim());
            } else {
                redisCacheUtil.delCacheMapValue("movieAudioKeyword", fileInfoParam.getMovieMd5());
            }
        } else if (uploadFileType == MediaFileTypeEnum.SRT
                || uploadFileType == MediaFileTypeEnum.ASS
                || uploadFileType == MediaFileTypeEnum.VTT) {
            if (subtitleLanguageId != null && subtitleLanguageId > 0) {
                redisCacheUtil.setCacheMapValue("movieSubtitleLanguageId", fileInfoParam.getMovieMd5(), String.valueOf(subtitleLanguageId));
            } else {
                redisCacheUtil.delCacheMapValue("movieSubtitleLanguageId", fileInfoParam.getMovieMd5());
            }
        }

        // 返回验证结果
        Map<String, Object> resultMap = new HashMap<>();
        resultMap.put("isExist", isExist);
        resultMap.put("isUpload", isUpload);
        resultMap.put("movieId", movieId);
        resultMap.put("movieIndex", movieIndex);
        return WeiZiResult.success(resultMap);
    }

    /**
     * 断点续传文件
     *
     * @param movieFile     电影文件
     * @param movieId       电影ID
     * @param shardIndex    切片索引
     * @param movieMd5      电影MD5
     * @return 上传结果
     */
    @PostMapping("/uploadMovie/breakpointUpload")
    public WeiZiResult breakpointUpload(
            @Valid @NotNull(message = "movieFile不能为空") @RequestParam("movieFile") MultipartFile movieFile,
            @Valid @NotNull(message = "movieId不能为空") @RequestParam("movieId") Long movieId,
            @Valid @NotNull(message = "shardIndex不能为空") @RequestParam("shardIndex") int shardIndex,
            @Valid @NotNull(message = "movieMd5不能为空") @RequestParam("movieMd5") String movieMd5) {
        // 验证movieId是否有效
        String moviePOString = redisCacheUtil.getCacheMapValue("movieNoMerge", movieId.toString());
        if (moviePOString == null) {
            return WeiZiResult.error("请检查文件是否已存在");
        }

        // 检查切片索引
        if (shardIndex < 0) {
            return WeiZiResult.error("切片索引异常");
        }
        try {
            MoviePO moviePO = JSONObject.parseObject(moviePOString, MoviePO.class);
            int movieShardTotal = moviePO.getMovieShardTotal();

            // 保存分片到本地临时目录
            if (!fileOperationUtils.saveChunkToTempDir(movieMd5, shardIndex, movieFile)) {
                return WeiZiResult.error("分片保存失败，请重新上传");
            }

            // 还有后续分片，直接返回当前序号
            if (shardIndex < movieShardTotal - 1) {
                return WeiZiResult.success(shardIndex);
            }

            // 包含扩展名的完整文件名称
            String objectName = movieMd5 + "." + moviePO.getFileType();

            // 合并本地分片为最终原片
            if (!fileOperationUtils.composeFile(movieMd5, objectName, movieShardTotal)) {
                return WeiZiResult.error("文件合并失败，请重新上传");
            }

            // 上传完成即视为“已合并、可播放”，不再进入预转码队列
            if (!movieService.removeMovieCache(movieId)) {
                log.error("Failed update movie {}", moviePO);
                return WeiZiResult.error("影片状态更新失败");
            }
            movieService.updateIsPlayerByMovieMd5(movieMd5);

            // 清理本地上传分片
            fileOperationUtils.removeSliceFiles(movieMd5, movieShardTotal);
            redisCacheUtil.delCacheMapValue("movieNoMerge", movieId.toString());

            return WeiZiResult.success();
        } catch (JSONException e) {
            log.error("Failed to parse JSON string to MoviePO: {}|{}", e.getMessage(), moviePOString);
        }
        return WeiZiResult.error("切片上传失败");
    }

    @PostMapping("/removeMovieFile")
    public WeiZiResult removeMovieFile(@Valid @NotNull(message = "movieMd5不能为空") @RequestParam(name = "movieMd5") String movieMd5) {
        try {
            MovieDTO movieDTO = movieService.selectByMovieMd5(movieMd5);
            if (ObjectUtil.isNull(movieDTO))
                return WeiZiResult.error("无法找到电影信息");
            if (movieService.deleteMovie(movieDTO.getMovieId(), movieDTO.getMovieMd5(), movieDTO.getMovieShardTotal()))
                return WeiZiResult.success();
            log.error("Failed to delete movie: {}", movieMd5);
        } catch (Exception e) {
            log.error("Failed to delete movie: {}", e.getMessage());
        }
        return WeiZiResult.error("删除失败");
    }
}
