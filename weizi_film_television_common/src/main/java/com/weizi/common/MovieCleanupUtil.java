package com.weizi.common;

import io.minio.MinioClient;
import io.minio.Result;
import io.minio.ListObjectsArgs;
import io.minio.RemoveObjectsArgs;
import io.minio.messages.DeleteError;
import io.minio.messages.DeleteObject;
import io.minio.messages.Item;

import io.lettuce.core.RedisClient;
import io.lettuce.core.api.StatefulRedisConnection;
import io.lettuce.core.api.sync.RedisCommands;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * 一次性清理工具：按 movieMd5 删除 MinIO 媒体桶(weizi-media)中该影片的
 * 源片(movieMd5.fileType)与全部 HLS 切片(movieMd5/...)。
 *
 * 适用场景：直接在数据库里删除了 movie 行、但 MinIO 分片/源片残留时，
 * deleteMergeMovie 因查不到 movie 记录会直接返回 false，无法清理 MinIO，
 * 此时用本工具按 movieMd5 直接清理，便于重新上传同名文件。
 *
 * 运行方式（IDEA 直接 Run）：
 *   不传参：默认清理 Spider-Man 这部（md5 见 DEFAULT_MD5）
 *   传参  ：MovieCleanupUtil <movieMd5>
 *
 * 配置与 application.yml 中 minio 段保持一致。
 */
public class MovieCleanupUtil {

    // ===== MinIO 配置（与 application.yml 中 minio 段保持一致）=====
    private static final String ENDPOINT   = "http://localhost:9000";
    private static final String ACCESS_KEY = "6VvDEMqf6AAhzz35aLs8";
    private static final String SECRET_KEY = "cNoNhdqdmnlC0MnMgYILcFKB8GOSE6b3KF8473F7";
    private static final String BUCKET     = "weizi-media";
    // =============================================================

    // ===== MariaDB 配置（与 application.yml 中 spring.datasource 段保持一致）=====
    private static final String DB_URL  = "jdbc:mariadb://127.0.0.1:3307/weizi_film_television?useUnicode=true&characterEncoding=utf-8";
    private static final String DB_USER = "root";
    private static final String DB_PASS = "root";
    // ===========================================================================

    private static final String DEFAULT_MD5 = "4a90c5091a9b93f4184c4d66218d6289";

    public static void main(String[] args) throws Exception {
        String movieMd5 = (args != null && args.length > 0 && !args[0].isBlank())
                ? args[0].trim() : DEFAULT_MD5;

        MinioClient minioClient = MinioClient.builder()
                .endpoint(ENDPOINT)
                .credentials(ACCESS_KEY, SECRET_KEY)
                .build();

        System.out.println("===== MinIO 清理 =====");
        System.out.println("endpoint = " + ENDPOINT);
        System.out.println("bucket   = " + BUCKET);
        System.out.println("movieMd5 = " + movieMd5);

        // 1) 列出前缀下所有对象（源片 movieMd5.xxx 与切片 movieMd5/... 都在内）
        List<String> objects = listObjects(minioClient, movieMd5);
        System.out.println("删除前对象数 = " + objects.size());
        if (!objects.isEmpty()) {
            int show = Math.min(10, objects.size());
            for (int i = 0; i < show; i++) {
                System.out.println("  - " + objects.get(i));
            }
            if (objects.size() > show) {
                System.out.println("  ... 共 " + objects.size() + " 个（仅展示前 " + show + " 个）");
            }
        }

        if (objects.isEmpty()) {
            System.out.println("该 movieMd5 在 MinIO 中无任何对象，无需清理。");
            return;
        }

        // 2) 删除
        deleteObjects(minioClient, objects);
        System.out.println("已发起删除请求。");

        // 3) 二次核对
        List<String> after = listObjects(minioClient, movieMd5);
        System.out.println("删除后剩余对象数 = " + after.size());
        if (after.isEmpty()) {
            System.out.println("✅ 清理完成：MinIO 中该影片的源片与切片已全部删除，可重新上传。");
        } else {
            System.out.println("⚠️ 仍有 " + after.size() + " 个对象未被删除（可能是正在进行的转码在写入），请确认转码已停止后再运行一次。");
            for (String o : after) {
                System.out.println("  - " + o);
            }
        }

        // 4) 清理 Redis 播放缓存（避免旧 playback:* 缓存干扰重新上传后的播放）
        clearPlaybackCache(movieMd5);

        // 5) 清理 movie_chunk 孤儿行（movie 行已删，但分片记录可能残留）
        clearOrphanMovieChunks();
    }

    private static void clearPlaybackCache(String movieMd5) {
        String redisUrl = "redis://127.0.0.1:6379/0";
        RedisClient client = RedisClient.create(redisUrl);
        try (StatefulRedisConnection<String, String> conn = client.connect()) {
            RedisCommands<String, String> sync = conn.sync();
            String pattern = "playback:*:" + movieMd5;
            var keys = sync.keys(pattern);
            if (keys != null && !keys.isEmpty()) {
                long deleted = sync.del(keys.toArray(new String[0]));
                System.out.println("===== Redis 播放缓存清理 =====");
                System.out.println("匹配键 " + keys.size() + " 个，删除 " + deleted + " 个");
                for (String k : keys) {
                    System.out.println("  - " + k);
                }
            } else {
                System.out.println("===== Redis 播放缓存清理 =====");
                System.out.println("无匹配键 " + pattern);
            }
        } catch (Exception e) {
            System.err.println("Redis 播放缓存清理失败（可忽略，不影响 MinIO 清理）: " + e.getMessage());
        } finally {
            client.shutdown();
        }
    }

    private static void clearOrphanMovieChunks() {
        try {
            Class.forName("org.mariadb.jdbc.Driver");
            try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASS);
                 Statement st = conn.createStatement()) {
                // 先统计孤儿行（引用了已不存在的 movie 行）
                var rs = st.executeQuery(
                        "SELECT COUNT(*) FROM movie_chunk mc " +
                        "LEFT JOIN movie m ON mc.movie_id = m.movie_id " +
                        "WHERE m.movie_id IS NULL");
                long orphanCount = 0;
                if (rs.next()) {
                    orphanCount = rs.getLong(1);
                }
                System.out.println("===== movie_chunk 孤儿行清理 =====");
                System.out.println("孤儿行数（movie 已删但分片记录残留）= " + orphanCount);
                if (orphanCount > 0) {
                    int deleted = st.executeUpdate(
                            "DELETE mc FROM movie_chunk mc " +
                            "LEFT JOIN movie m ON mc.movie_id = m.movie_id " +
                            "WHERE m.movie_id IS NULL");
                    System.out.println("已删除孤儿分片记录 = " + deleted + " 行");
                } else {
                    System.out.println("无孤儿分片记录，无需清理。");
                }
            }
        } catch (Exception e) {
            System.err.println("movie_chunk 清理失败（可忽略，不影响 MinIO/Redis 清理）: " + e.getMessage());
        }
    }

    private static List<String> listObjects(MinioClient client, String prefix) throws Exception {
        List<String> names = new ArrayList<>();
        Iterable<Result<Item>> results = client.listObjects(
                ListObjectsArgs.builder()
                        .bucket(BUCKET)
                        .prefix(prefix)
                        .recursive(true)
                        .build());
        for (Result<Item> r : results) {
            Item item = r.get();
            names.add(item.objectName());
        }
        return names;
    }

    private static void deleteObjects(MinioClient client, List<String> objectNames) throws Exception {
        List<DeleteObject> delObjects = new ArrayList<>();
        for (String name : objectNames) {
            delObjects.add(new DeleteObject(name));
        }
        Iterable<Result<DeleteError>> results = client.removeObjects(
                RemoveObjectsArgs.builder()
                        .bucket(BUCKET)
                        .objects(delObjects)
                        .build());
        // 必须消费迭代器，删除才会真正执行
        for (Result<DeleteError> r : results) {
            try {
                DeleteError e = r.get();
                System.err.println("删除失败: " + e.objectName() + " -> " + e.message());
            } catch (Exception ignored) {
                // 迭代结束 / 无错误即表示已删除
            }
        }
    }
}
