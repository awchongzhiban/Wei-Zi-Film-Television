package com.weizi.common.taskProcessors;

import com.weizi.common.domain.enums.TranscodeTaskStatusEnum;
import com.weizi.common.service.MovieService;
import com.weizi.common.service.AdminNotificationService;
import com.weizi.common.service.TranscodeProgressService;
import com.weizi.common.service.MediaMetaService;
import com.weizi.common.utils.fileOperationUtils.FileOperationUtils;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.concurrent.*;


/**
 * 用于给上传成功的文件用ffmpeg进行切片
 */
@Slf4j
@Component
public class SequentialFileProcessor {

    @Value("${sequential-file-processor.max-threads}")
    private int maxThreads;
    private final MovieService movieService;
    private ExecutorService executorService;
    private final FileOperationUtils fileOperationUtils;
    private final TranscodeProgressService transcodeProgressService;
    private final AdminNotificationService adminNotificationService;
    private final MediaMetaService mediaMetaService;
    private static final int MAX_RETRY_TIMES = 4; // 最大重试次数

    public SequentialFileProcessor(
            MovieService movieService,
            FileOperationUtils fileOperationUtils,
            TranscodeProgressService transcodeProgressService,
            AdminNotificationService adminNotificationService,
            MediaMetaService mediaMetaService
    ) {
        this.movieService = movieService;
        this.fileOperationUtils = fileOperationUtils;
        this.transcodeProgressService = transcodeProgressService;
        this.adminNotificationService = adminNotificationService;
        this.mediaMetaService = mediaMetaService;
    }

    /**
     * 初始化线程池，放在@PostConstruct注解的方法中，确保在所有依赖注入完成后执行yml里的配置。
     */
    @PostConstruct
    public void initExecutorService() {
        this.executorService = Executors.newFixedThreadPool(maxThreads);
    }

    public void processFilesSequentially(String movieMd5, String objectName, int retryCount) {
        if (retryCount > MAX_RETRY_TIMES) {
            log.error("Exceeded max retry times for processing file: movieMd5={}, objectName={}", movieMd5, objectName);
            transcodeProgressService.failed(movieMd5, "超过最大重试次数");
            return;
        }

        try {
            Future<?> future = executorService.submit(() -> {
                try {
                    int currentRetry = retryCount;
                    while (currentRetry <= MAX_RETRY_TIMES) {
                        log.info("开始下载和切片文件: movieMd5={}, objectName={}, retry={}", movieMd5, objectName, currentRetry);
                        transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RUNNING, 1, "开始下载与转码");

                        if (fileOperationUtils.downloadAndSliceFile(movieMd5, objectName)) {
                            log.info("文件切片成功: movieMd5={}, objectName={}", movieMd5, objectName);
                            // 切片已成功上传 MinIO，影片已可播放。以下为增强型后处理，
                            // 任何异常都不得阻塞“转码成功”，否则已成功的切片会被反复重转。
                            try {
                                movieService.updateIsPlayerByMovieMd5(movieMd5);
                            } catch (Exception e) {
                                log.error("标记可播放失败(切片仍可用): movieMd5={}", movieMd5, e);
                            }
                            try {
                                var movieInfo = movieService.selectByMovieMd5(movieMd5);
                                if (movieInfo != null) {
                                    int subtitleSynced = mediaMetaService.syncExtractedSubtitleTracksForMovie(movieMd5, movieInfo.getFileType());
                                    log.info("字幕同步完成: movieMd5={}, subtitleSynced={}", movieMd5, subtitleSynced);
                                    adminNotificationService.notifyUploadPlayable(movieInfo.getAdminId(), movieMd5, movieInfo.getMovieName());
                                }
                            } catch (Exception e) {
                                log.error("转码后处理(字幕同步/通知)异常，已忽略，不影响播放: movieMd5={}", movieMd5, e);
                            }
                            transcodeProgressService.success(movieMd5);
                            return;
                        }

                        if (fileOperationUtils.isNonRetryableFailure(movieMd5)) {
                            log.error("转码命令参数错误(不可重试): movieMd5={}, objectName={}", movieMd5, objectName);
                            transcodeProgressService.failed(movieMd5, "FFmpeg参数错误，请检查转码配置");
                            return;
                        }

                        fileOperationUtils.cleanupSlice(movieMd5);
                        currentRetry++;
                        if (currentRetry > MAX_RETRY_TIMES) {
                            transcodeProgressService.failed(movieMd5, "超过最大重试次数");
                            return;
                        }
                        transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.RETRY, 1, "转码失败，准备重试");
                    }
                } catch (IOException | InterruptedException e) {
                    if (Thread.currentThread().isInterrupted()) {
                        log.error("File processing interrupted: {}", e.getMessage());
                        transcodeProgressService.failed(movieMd5, "任务被中断");
                        return;
                    }
                    log.error("Error downloading and slicing file: {}", e);
                    transcodeProgressService.failed(movieMd5, "下载或切片异常: " + e.getMessage());
                    throw new RuntimeException(e);
                } catch (Exception e) {
                    log.error("处理异常: {}", e);
                    transcodeProgressService.failed(movieMd5, "处理异常: " + e.getMessage());
                    throw new RuntimeException(e);
                }
            });

            future.get();
        } catch (ExecutionException | InterruptedException e) {
            Throwable cause = e.getCause();
            if (cause instanceof InterruptedException) {
                log.error("Interrupted while waiting for file processing: {}", cause.getMessage());
                transcodeProgressService.failed(movieMd5, "等待任务中断");
            } else {
                log.error("Error during file processing: {}", cause == null ? e.getMessage() : cause.getMessage());
                transcodeProgressService.failed(movieMd5, "任务执行异常");
            }
        }
    }


    public void shutdown() {
        executorService.shutdown();
    }
}
