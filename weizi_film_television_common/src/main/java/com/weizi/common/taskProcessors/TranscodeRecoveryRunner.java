package com.weizi.common.taskProcessors;

import cn.hutool.core.collection.CollUtil;
import com.weizi.common.domain.po.MoviePO;
import com.weizi.common.service.MovieService;
import com.weizi.common.utils.fileOperationUtils.FileOperationUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.boot.context.event.ApplicationReadyEvent;

import java.util.List;

import com.weizi.common.domain.enums.MediaFileTypeEnum;

@Slf4j
@Component
public class TranscodeRecoveryRunner {

    private final MovieService movieService;
    private final TranscodeTaskManager transcodeTaskManager;
    private final FileOperationUtils fileOperationUtils;

    public TranscodeRecoveryRunner(MovieService movieService, TranscodeTaskManager transcodeTaskManager, FileOperationUtils fileOperationUtils) {
        this.movieService = movieService;
        this.transcodeTaskManager = transcodeTaskManager;
        this.fileOperationUtils = fileOperationUtils;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void recoverTranscodeTasksOnStartup() {
        Thread recoveryThread = new Thread(this::doRecover, "transcode-recovery-runner");
        recoveryThread.setDaemon(true);
        recoveryThread.start();
    }

    private void doRecover() {
        List<MoviePO> pendingList = movieService.selectNeedTranscodeMovies();
        if (CollUtil.isEmpty(pendingList)) {
            log.info("启动恢复转码任务: 无待恢复任务");
        } else {
            log.info("启动恢复转码任务: 检测到 {} 个待恢复任务", pendingList.size());
        }
        for (MoviePO movie : pendingList) {
            String movieMd5 = movie.getMovieMd5();
            MediaFileTypeEnum fileType = MediaFileTypeEnum.from(movie.getFileType());
            if (!fileType.isVideo()) {
                // 历史字幕记录不应进入转码队列，启动时直接纠正可播放标记
                movieService.updateIsPlayerByMovieMd5(movieMd5);
                log.info("恢复转码任务跳过非视频文件并纠正状态 -> movieMd5={}, fileType={}", movieMd5, movie.getFileType());
                continue;
            }
            String objectName = movieMd5 + "." + movie.getFileType();
            try {
                log.info("恢复转码任务入队 -> movieMd5={}, objectName={}", movieMd5, objectName);
                transcodeTaskManager.enqueue(movieMd5, objectName, movie.getAdminId(), 0);
            } catch (Exception e) {
                log.error("恢复转码任务入队失败 -> movieMd5={}, err={}", movieMd5, e.getMessage(), e);
            }
        }

        // 自愈：已标记可播放(is_player=1)但 MinIO 分片残缺（历史 bug 留下的半截产物）的影片，
        // 普通恢复不会重跑（因为它不认为“待恢复”），播放时却只会拿到 master、拿不到分片。
        // 这里扫描并重置这些影片，使其重新转码上传。
        List<MoviePO> playableList = movieService.selectPlayableMovies();
        int healedCount = 0;
        for (MoviePO movie : playableList) {
            String movieMd5 = movie.getMovieMd5();
            if (fileOperationUtils.isSliceComplete(movieMd5)) {
                continue;
            }
            log.warn("启动恢复转码任务: 检测到 movieMd5={} 已标记可播放但分片不完整，将重置并重新转码", movieMd5);
            try {
                fileOperationUtils.deleteMovieSlicesFromMinio(movieMd5);
                movieService.resetIsPlayerByMovieMd5(movieMd5);
                String objectName = movieMd5 + "." + movie.getFileType();
                transcodeTaskManager.enqueue(movieMd5, objectName, movie.getAdminId(), 0);
                healedCount++;
            } catch (Exception e) {
                log.error("自愈重置失败 -> movieMd5={}, err={}", movieMd5, e.getMessage(), e);
            }
        }
        if (healedCount > 0) {
            log.info("启动恢复转码任务: 自愈重置并重新入队 {} 个分片不完整影片", healedCount);
        }
    }
}
