package com.weizi.common.service;

import com.alibaba.fastjson2.JSONObject;
import com.weizi.common.constants.LogTagConstants;
import com.weizi.common.config.webSocket.TranscodeWsPushService;
import com.weizi.common.domain.enums.TranscodeTaskStatusEnum;
import com.weizi.common.utils.redis.RedisCacheUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class TranscodeProgressService {

    private static final String KEY = "movie:transcode:progress";

    private final RedisCacheUtil redisCacheUtil;
    private final TranscodeWsPushService transcodeWsPushService;

    public TranscodeProgressService(RedisCacheUtil redisCacheUtil, TranscodeWsPushService transcodeWsPushService) {
        this.redisCacheUtil = redisCacheUtil;
        this.transcodeWsPushService = transcodeWsPushService;
    }

    public void init(String movieMd5, String objectName, Long adminId, Integer priority) {
        Map<String, Object> data = new HashMap<>();
        data.put("movieMd5", movieMd5);
        data.put("objectName", objectName);
        data.put("adminId", adminId);
        data.put("priority", priority == null ? 0 : priority);
        data.put("status", TranscodeTaskStatusEnum.QUEUED.name());
        data.put("progress", 0);
        data.put("message", "等待转码");
        data.put("updateTime", System.currentTimeMillis());
        save(movieMd5, data);
        transcodeWsPushService.publishProgress(data);
        log.info("{} transcode queue | movieMd5={} | adminId={} | priority={}", LogTagConstants.TRANSCODE, movieMd5, adminId, data.get("priority"));
    }

    public void update(String movieMd5, TranscodeTaskStatusEnum status, int progress, String message) {
        updateWithMetrics(movieMd5, status, progress, message, null, null, null);
    }

    public void updateWithMetrics(
            String movieMd5,
            TranscodeTaskStatusEnum status,
            int progress,
            String message,
            Double processedSeconds,
            Double totalSeconds,
            Double etaSeconds
    ) {
        Map<String, Object> old = get(movieMd5);
        Map<String, Object> data = old == null ? new HashMap<>() : old;
        data.put("movieMd5", movieMd5);
        data.put("status", status.name());
        data.put("progress", Math.max(0, Math.min(100, progress)));
        data.put("message", message);
        if (processedSeconds != null) {
            data.put("processedSeconds", processedSeconds);
        }
        if (totalSeconds != null) {
            data.put("totalSeconds", totalSeconds);
        }
        if (etaSeconds != null) {
            data.put("etaSeconds", Math.max(0, etaSeconds));
        }
        data.put("updateTime", System.currentTimeMillis());
        save(movieMd5, data);
        transcodeWsPushService.publishProgress(data);
        log.info(
                "{} transcode progress | movieMd5={} | status={} | progress={} | processed={} | total={} | eta={} | message={}",
                LogTagConstants.TRANSCODE,
                movieMd5,
                status.name(),
                data.get("progress"),
                data.get("processedSeconds"),
                data.get("totalSeconds"),
                data.get("etaSeconds"),
                message
        );
    }

    public void success(String movieMd5) {
        update(movieMd5, TranscodeTaskStatusEnum.DONE, 100, "转码完成");
    }

    public void failed(String movieMd5, String message) {
        update(movieMd5, TranscodeTaskStatusEnum.FAILED, 0, message == null ? "转码失败" : message);
    }

    public Map<String, Object> get(String movieMd5) {
        String json = redisCacheUtil.getCacheMapValue(KEY, movieMd5);
        if (json == null || json.isEmpty()) {
            return null;
        }
        return JSONObject.parseObject(json, Map.class);
    }

    public void clear(String movieMd5) {
        redisCacheUtil.delCacheMapValue(KEY, movieMd5);
    }

    private void save(String movieMd5, Map<String, Object> data) {
        redisCacheUtil.setCacheMapValue(KEY, movieMd5, JSONObject.toJSONString(data));
        redisCacheUtil.expire(KEY, 7, TimeUnit.DAYS);
    }
}
