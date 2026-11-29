package com.weizi.common.taskProcessors;

import com.weizi.common.domain.enums.TranscodeTaskStatusEnum;
import com.weizi.common.domain.vo.transcode.TranscodeTaskVO;
import com.weizi.common.service.MovieService;
import com.weizi.common.service.TranscodeProgressService;
import com.weizi.common.utils.fileOperationUtils.FileOperationUtils;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.PriorityBlockingQueue;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class TranscodeTaskManager {

    private final SequentialFileProcessor sequentialFileProcessor;
    private final FileOperationUtils fileOperationUtils;
    private final TranscodeProgressService transcodeProgressService;
    private final MovieService movieService;

    @Value("${transcode.worker-count:2}")
    private int workerCount;

    @Value("${transcode.stale-running-minutes:15}")
    private int staleRunningMinutes;

    private final PriorityBlockingQueue<Task> queue = new PriorityBlockingQueue<>(64, TASK_COMPARATOR);
    private final Map<String, Task> taskMap = new ConcurrentHashMap<>();
    private final Map<String, Task> runningTaskMap = new ConcurrentHashMap<>();
    private final List<Thread> workers = new ArrayList<>();
    private volatile boolean running = true;

    private static final Comparator<Task> TASK_COMPARATOR =
            Comparator.comparingInt(Task::getPriority).reversed().thenComparingLong(Task::getCreateTime);

    public TranscodeTaskManager(
            SequentialFileProcessor sequentialFileProcessor,
            FileOperationUtils fileOperationUtils,
            TranscodeProgressService transcodeProgressService,
            MovieService movieService
    ) {
        this.sequentialFileProcessor = sequentialFileProcessor;
        this.fileOperationUtils = fileOperationUtils;
        this.transcodeProgressService = transcodeProgressService;
        this.movieService = movieService;
    }

    @PostConstruct
    public void init() {
        int finalWorkerCount = Math.max(1, workerCount);
        for (int i = 0; i < finalWorkerCount; i++) {
            Thread t = new Thread(this::loop, "transcode-task-worker-" + (i + 1));
            t.setDaemon(true);
            t.start();
            workers.add(t);
        }
        log.info("转码任务管理器启动，workerCount={}", finalWorkerCount);
    }

    @PreDestroy
    public void destroy() {
        running = false;
        for (Thread worker : workers) {
            worker.interrupt();
        }
    }

    public void enqueue(String movieMd5, String objectName, Long adminId, int priority) {
        Task old = taskMap.get(movieMd5);
        if (old != null && (TranscodeTaskStatusEnum.QUEUED == old.status || TranscodeTaskStatusEnum.RUNNING == old.status)) {
            // 仅当 RUNNING 且 ffmpeg 进程确实已死，并且已超过 stale-running-minutes 超时，
            // 才判定为孤儿/卡死并重置重入队。避免在 ffmpeg 尚未启动(仍在 ffprobe/下载)的
            // 窗口期内被播放请求误判为“进程不存在”而重置，导致重复转码与孤儿冲突。
            if (TranscodeTaskStatusEnum.RUNNING == old.status && !fileOperationUtils.isTranscodeProcessAlive(movieMd5)
                    && isStaleRunningTask(movieMd5, old)) {
                log.warn("检测到RUNNING但ffmpeg进程不存在且已超时，重置并允许重新入队 movieMd5={}", movieMd5);
                old.status = TranscodeTaskStatusEnum.FAILED;
                runningTaskMap.remove(movieMd5);
            }
            // 修复孤儿状态：状态是RUNNING但运行集合中不存在，说明任务并未真正执行中
            if (TranscodeTaskStatusEnum.RUNNING == old.status && !runningTaskMap.containsKey(movieMd5)) {
                log.warn("检测到孤儿RUNNING状态，重置并允许重新入队 movieMd5={}", movieMd5);
                old.status = TranscodeTaskStatusEnum.FAILED;
            }
            // 修复孤儿状态：状态是QUEUED但队列里没有，说明被异常丢失
            if (TranscodeTaskStatusEnum.QUEUED == old.status && !queue.contains(old)) {
                log.warn("检测到孤儿QUEUED状态，重置并允许重新入队 movieMd5={}", movieMd5);
                old.status = TranscodeTaskStatusEnum.FAILED;
            }
            if (TranscodeTaskStatusEnum.RUNNING == old.status && isStaleRunningTask(movieMd5, old)) {
                log.warn("检测到疑似卡死的转码任务，允许重入队列 movieMd5={}, lastUpdate={}", movieMd5, old.updateTime);
                old.status = TranscodeTaskStatusEnum.FAILED;
            } else {
                if (TranscodeTaskStatusEnum.QUEUED == old.status || TranscodeTaskStatusEnum.RUNNING == old.status) {
                    log.info("转码任务忽略重复入队 movieMd5={}, status={}, updateTime={}", movieMd5, old.status, old.updateTime);
                    return;
                }
            }
        }
        Task task = new Task(movieMd5, objectName, adminId, priority);
        task.status = TranscodeTaskStatusEnum.QUEUED;
        task.message = "已入队，等待转码";
        task.updateTime = System.currentTimeMillis();
        taskMap.put(movieMd5, task);
        queue.offer(task);
        log.info("转码任务入队 movieMd5={}, objectName={}, adminId={}, priority={}, queueSize={}", movieMd5, objectName, adminId, priority, queue.size());
        transcodeProgressService.init(movieMd5, objectName, adminId, priority);
    }

    private boolean isStaleRunningTask(String movieMd5, Task old) {
        Map<String, Object> progress = transcodeProgressService.get(movieMd5);
        long now = System.currentTimeMillis();
        long staleMs = TimeUnit.MINUTES.toMillis(Math.max(1, staleRunningMinutes));
        long lastUpdate = old.updateTime;
        if (progress != null && progress.get("updateTime") instanceof Number n) {
            lastUpdate = n.longValue();
        }
        return now - lastUpdate >= staleMs;
    }

    public boolean changePriority(String movieMd5, int priority, boolean preempt) {
        Task task = taskMap.get(movieMd5);
        if (task == null) {
            return false;
        }
        task.priority = priority;
        task.updateTime = System.currentTimeMillis();

        if (TranscodeTaskStatusEnum.QUEUED == task.status) {
            boolean removed = queue.remove(task);
            if (!removed) {
                log.debug("priority调整时任务不在队列中: {}", movieMd5);
            }
            queue.offer(task);
            transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.QUEUED, 0, "已调整优先级: " + priority);
        }

        if (preempt) {
            Task victim = pickLowestPriorityRunningTask();
            if (victim != null && !victim.movieMd5.equals(movieMd5) && priority > victim.priority) {
                pause(victim.movieMd5, true);
            }
        }
        return true;
    }

    public boolean pause(String movieMd5, boolean requeue) {
        Task task = taskMap.get(movieMd5);
        if (task == null) {
            return false;
        }
        if (TranscodeTaskStatusEnum.QUEUED == task.status) {
            boolean removed = queue.remove(task);
            if (!removed) {
                log.debug("暂停队列任务时未命中队列: {}", movieMd5);
            }
            task.status = TranscodeTaskStatusEnum.PAUSED;
            task.message = "队列任务已暂停";
            task.updateTime = System.currentTimeMillis();
            transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.PAUSED, 0, task.message);
            return true;
        }
        if (TranscodeTaskStatusEnum.RUNNING == task.status) {
            boolean stopOk = fileOperationUtils.stopTranscodeProcess(movieMd5);
            if (stopOk) {
                runningTaskMap.remove(movieMd5);
                task.status = TranscodeTaskStatusEnum.PAUSED;
                task.message = "运行中任务已暂停";
                task.updateTime = System.currentTimeMillis();
                transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.PAUSED, 0, task.message);
                if (requeue) {
                    task.status = TranscodeTaskStatusEnum.QUEUED;
                    task.message = "暂停后重新入队";
                    queue.offer(task);
                    transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.QUEUED, 0, task.message);
                }
            }
            return stopOk;
        }
        return false;
    }

    public boolean resume(String movieMd5) {
        Task task = taskMap.get(movieMd5);
        if (task == null) {
            return false;
        }
        if (TranscodeTaskStatusEnum.PAUSED != task.status) {
            return false;
        }
        task.status = TranscodeTaskStatusEnum.QUEUED;
        task.message = "已恢复并入队";
        task.updateTime = System.currentTimeMillis();
        queue.offer(task);
        transcodeProgressService.update(movieMd5, TranscodeTaskStatusEnum.QUEUED, 0, task.message);
        return true;
    }

    public boolean stopAndRemoveTask(String movieMd5) {
        if (movieMd5 == null || movieMd5.isBlank()) {
            return false;
        }
        Task task = taskMap.get(movieMd5);
        boolean hadTask = task != null;

        if (task != null && TranscodeTaskStatusEnum.QUEUED == task.status) {
            queue.remove(task);
        }

        if (task != null && TranscodeTaskStatusEnum.RUNNING == task.status) {
            fileOperationUtils.stopTranscodeProcess(movieMd5);
        }

        runningTaskMap.remove(movieMd5);
        taskMap.remove(movieMd5);
        transcodeProgressService.clear(movieMd5);
        log.info("删除前中断转码任务: movieMd5={}, hadTask={}", movieMd5, hadTask);
        return hadTask;
    }

    public List<TranscodeTaskVO> listAll() {
        return taskMap.values().stream()
                .sorted(TASK_COMPARATOR)
                .map(this::toVO)
                .toList();
    }

    public List<TranscodeTaskVO> listByAdmin(Long adminId) {
        List<TranscodeTaskVO> all = new ArrayList<>();
        for (Task task : taskMap.values()) {
            if (adminId != null && adminId.equals(task.adminId)) {
                all.add(toVO(task));
            }
        }
        all.sort(Comparator.comparingInt(TranscodeTaskVO::getPriority).reversed().thenComparingLong(TranscodeTaskVO::getCreateTime));
        return all;
    }

    private TranscodeTaskVO toVO(Task task) {
        Map<String, Object> progress = transcodeProgressService.get(task.movieMd5);
        TranscodeTaskVO vo = new TranscodeTaskVO();
        vo.setMovieMd5(task.movieMd5);
        vo.setObjectName(task.objectName);
        vo.setAdminId(task.adminId);
        var movie = movieService.selectByMovieMd5(task.movieMd5);
        vo.setIsPlayer(movie != null && Boolean.TRUE.equals(movie.getIsPlayer()));
        vo.setPriority(task.priority);
        vo.setStatus(task.status);
        vo.setCreateTime(task.createTime);
        vo.setUpdateTime(task.updateTime);
        if (progress != null) {
            Object p = progress.get("progress");
            Object m = progress.get("message");
            vo.setProgress(p instanceof Number ? ((Number) p).intValue() : 0);
            vo.setMessage(m == null ? task.message : String.valueOf(m));
            Object processed = progress.get("processedSeconds");
            Object total = progress.get("totalSeconds");
            Object eta = progress.get("etaSeconds");
            vo.setProcessedSeconds(processed instanceof Number ? ((Number) processed).doubleValue() : null);
            vo.setTotalSeconds(total instanceof Number ? ((Number) total).doubleValue() : null);
            vo.setEtaSeconds(eta instanceof Number ? ((Number) eta).doubleValue() : null);
        } else {
            vo.setProgress(0);
            vo.setMessage(task.message);
            vo.setProcessedSeconds(null);
            vo.setTotalSeconds(null);
            vo.setEtaSeconds(null);
        }
        return vo;
    }

    private Task pickLowestPriorityRunningTask() {
        Task victim = null;
        for (Task item : runningTaskMap.values()) {
            if (victim == null || item.priority < victim.priority) {
                victim = item;
            }
        }
        return victim;
    }

    private void loop() {
        while (running) {
            try {
                Task task = queue.take();
                if (TranscodeTaskStatusEnum.QUEUED != task.status) {
                    continue;
                }
                log.info("转码任务出队并开始执行 movieMd5={}, objectName={}, priority={}, queueSize={}", task.movieMd5, task.objectName, task.priority, queue.size());

                task.status = TranscodeTaskStatusEnum.RUNNING;
                task.message = "开始执行转码";
                task.updateTime = System.currentTimeMillis();
                runningTaskMap.put(task.movieMd5, task);

                sequentialFileProcessor.processFilesSequentially(task.movieMd5, task.objectName, 0);

                boolean playable = false;
                var movie = movieService.selectByMovieMd5(task.movieMd5);
                if (movie != null && Boolean.TRUE.equals(movie.getIsPlayer())) {
                    playable = true;
                }

                if (playable) {
                    task.status = TranscodeTaskStatusEnum.DONE;
                    task.message = "转码完成";
                    log.info("转码任务完成 movieMd5={}", task.movieMd5);
                } else if (TranscodeTaskStatusEnum.PAUSED == task.status) {
                    log.debug("任务已暂停: {}", task.movieMd5);
                } else {
                    task.status = TranscodeTaskStatusEnum.FAILED;
                    task.message = "转码失败";
                    log.warn("转码任务失败 movieMd5={} | 任务结束时isPlayer仍为false", task.movieMd5);
                }
                task.updateTime = System.currentTimeMillis();
            } catch (InterruptedException e) {
                if (!running) {
                    Thread.currentThread().interrupt();
                    return;
                }
            } catch (Exception e) {
                log.error("转码队列执行异常: {}", e.getMessage(), e);
            } finally {
                // 从运行态集合移除，暂停场景下pause里也会先移除，重复移除无副作用
                // 这里通过当前线程局部不可得task实例，故遍历清理异常状态
                runningTaskMap.entrySet().removeIf(entry -> {
                    Task t = entry.getValue();
                    return t.status != TranscodeTaskStatusEnum.RUNNING;
                });
            }
        }
    }

    private static final class Task {
        private final String movieMd5;
        private final String objectName;
        private final Long adminId;
        private final long createTime;
        private volatile long updateTime;
        private volatile int priority;
        private volatile TranscodeTaskStatusEnum status;
        private volatile String message;

        private Task(String movieMd5, String objectName, Long adminId, int priority) {
            this.movieMd5 = movieMd5;
            this.objectName = objectName;
            this.adminId = adminId;
            this.priority = priority;
            this.createTime = System.currentTimeMillis();
            this.updateTime = this.createTime;
        }

        public int getPriority() {
            return priority;
        }

        public long getCreateTime() {
            return createTime;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Task task)) return false;
            return movieMd5.equals(task.movieMd5);
        }

        @Override
        public int hashCode() {
            return movieMd5.hashCode();
        }
    }
}

