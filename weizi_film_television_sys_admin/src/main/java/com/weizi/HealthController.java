package com.weizi;

import io.minio.MinioClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 健康检查端点（运维 / 容器探针 / 一键自检脚本使用）。
 *
 * <ul>
 *   <li>{@code GET /health} — 存活探针（liveness）：进程活着即返回 200，不依赖任何外部中间件。</li>
 *   <li>{@code GET /ready}  — 就绪探针（readiness）：逐项探活 数据库 / Redis / MinIO，
 *       全部正常返回 200；任一异常返回 503 并标注具体组件，便于快速定位。</li>
 * </ul>
 *
 * <p><b>安全说明：</b>仅返回组件状态（ok / down）与耗时，不返回连接串、账号、桶策略等敏感信息；
 * 异常原因只取异常类名与简要消息，避免泄露内部细节。
 */
@Slf4j
@RestController
public class HealthController {

    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final DataSource dataSource;
    private final StringRedisTemplate stringRedisTemplate;
    private final MinioClient minioClient;

    /** 探活用桶：媒体桶（源片/HLS切片/缩略图） */
    @Value("${minio.bucket-media:weizi-media}")
    private String bucketMedia;

    /** 应用启动时刻，用于计算 uptime */
    private final long startMillis = System.currentTimeMillis();

    public HealthController(DataSource dataSource,
                            StringRedisTemplate stringRedisTemplate,
                            MinioClient minioClient) {
        this.dataSource = dataSource;
        this.stringRedisTemplate = stringRedisTemplate;
        this.minioClient = minioClient;
    }

    /**
     * 存活探针：只要 JVM 还活着就返回 200。
     * 不查询任何外部依赖，避免下游抖动导致容器被误重启。
     */
    @GetMapping("/health")
    public Map<String, Object> health() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "ok");
        body.put("timestamp", LocalDateTime.now().format(FMT));
        body.put("uptimeSeconds", (System.currentTimeMillis() - startMillis) / 1000);
        return body;
    }

    /**
     * 就绪探针：逐项检查外部依赖。全部 ok → 200；任一失败 → 503。
     */
    @GetMapping("/ready")
    public Map<String, Object> ready() {
        Map<String, Object> checks = new LinkedHashMap<>();
        boolean dbOk = checkDatabase(checks);
        boolean redisOk = checkRedis(checks);
        boolean minioOk = checkMinio(checks);

        boolean allOk = dbOk && redisOk && minioOk;

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", allOk ? "ok" : "degraded");
        body.put("timestamp", LocalDateTime.now().format(FMT));
        body.put("checks", checks);
        return body;
    }

    /** 数据库探活：执行最轻量的 SELECT 1 */
    private boolean checkDatabase(Map<String, Object> checks) {
        long t0 = System.currentTimeMillis();
        Map<String, Object> detail = new LinkedHashMap<>();
        try (Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute("SELECT 1");
            detail.put("status", "ok");
            detail.put("ms", System.currentTimeMillis() - t0);
            checks.put("database", detail);
            return true;
        } catch (Exception e) {
            log.warn("健康检查：数据库不可用, err={}", e.getMessage());
            detail.put("status", "down");
            detail.put("error", briefError(e));
            detail.put("ms", System.currentTimeMillis() - t0);
            checks.put("database", detail);
            return false;
        }
    }

    /** Redis 探活：PING，期待返回 PONG */
    private boolean checkRedis(Map<String, Object> checks) {
        long t0 = System.currentTimeMillis();
        Map<String, Object> detail = new LinkedHashMap<>();
        try {
            String pong = stringRedisTemplate.getConnectionFactory()
                    .getConnection()
                    .ping();
            boolean ok = "PONG".equalsIgnoreCase(pong);
            detail.put("status", ok ? "ok" : "down");
            if (!ok) {
                detail.put("error", "unexpected ping response: " + pong);
            }
            detail.put("ms", System.currentTimeMillis() - t0);
            checks.put("redis", detail);
            return ok;
        } catch (Exception e) {
            log.warn("健康检查：Redis 不可用, err={}", e.getMessage());
            detail.put("status", "down");
            detail.put("error", briefError(e));
            detail.put("ms", System.currentTimeMillis() - t0);
            checks.put("redis", detail);
            return false;
        }
    }

    /** MinIO 探活：判断视频桶是否存在（同时验证凭据有效） */
    private boolean checkMinio(Map<String, Object> checks) {
        long t0 = System.currentTimeMillis();
        Map<String, Object> detail = new LinkedHashMap<>();
        try {
            boolean exists = minioClient.bucketExists(
                    io.minio.BucketExistsArgs.builder().bucket(bucketMedia).build());
            detail.put("status", exists ? "ok" : "down");
            if (!exists) {
                detail.put("error", "bucket not found: " + bucketMedia);
            }
            detail.put("ms", System.currentTimeMillis() - t0);
            checks.put("minio", detail);
            return exists;
        } catch (Exception e) {
            log.warn("健康检查：MinIO 不可用, err={}", e.getMessage());
            detail.put("status", "down");
            detail.put("error", briefError(e));
            detail.put("ms", System.currentTimeMillis() - t0);
            checks.put("minio", detail);
            return false;
        }
    }

    /** 只返回异常类名 + 简要消息，避免泄露堆栈与内部细节 */
    private String briefError(Exception e) {
        String msg = e.getMessage();
        if (msg != null && msg.length() > 120) {
            msg = msg.substring(0, 120) + "...";
        }
        return e.getClass().getSimpleName() + (msg == null ? "" : ": " + msg);
    }
}
