package com.weizi.common.utils;

import com.google.common.collect.Sets;
import io.minio.*;
import io.minio.errors.MinioException;
import io.minio.http.Method;
import io.minio.messages.DeleteError;
import io.minio.messages.DeleteObject;
import io.minio.messages.Item;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * @Author AWei
 * @Description: Minio工具类
 * @Date 2024/05/14 17:34
 */
@Slf4j
@Component
public class MinioUtils {
    @Value("${minio.expire-time-seconds}")
    private Integer MINIO_EXPIRY_TIME;
    
    private final MinioClient minioClient;
    private final MinioClient publicMinioClient;

    public MinioUtils(@Qualifier("minioClient") MinioClient minioClient,
                      @Qualifier("publicMinioClient") MinioClient publicMinioClient) {
        this.minioClient = minioClient;
        this.publicMinioClient = publicMinioClient;
    }

    /**
     * 文件上传/文件分块上传
     *
     * @param bucketName 桶名称
     * @param objectName 对象名称
     * @param sliceIndex 分片索引
     * @param file       文件
     */
    public Boolean uploadFile(String bucketName, String objectName, Integer sliceIndex, MultipartFile file) {
        try {
            createBucket(bucketName);
            if (sliceIndex != null) {
                objectName = objectName.concat("/").concat(Integer.toString(sliceIndex));
            }
            // 写入文件
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(objectName)
                    .stream(file.getInputStream(), file.getSize(), -1)
                    .contentType(file.getContentType())
                    .build());
            log.debug("上传到minio文件|uploadFile|参数：bucketName：{}，objectName：{}，sliceIndex：{}"
                    , bucketName, objectName, sliceIndex);
            return true;
        } catch (Exception e) {
            log.error("文件上传到Minio异常|参数：bucketName:{},objectName:{},sliceIndex:{}|异常:{}", bucketName, objectName, sliceIndex, e.getMessage());
            return false;
        }
    }

    /**
     * 文件上传/文件分块上传文件夹
     *
     * @param bucketName 桶名称
     * @param objectName 对象名称
     * @param file       文件
     */
    public Boolean uploadFileDir(String bucketName, String objectName, File file) {
        createBucket(bucketName);
        try (FileInputStream fis = new FileInputStream(file)) {
            // 优先按扩展名推断 Content-Type：避免 Windows 上对 .m4s/.m3u8 等 HLS 切片
            // Files.probeContentType 返回 null 而刷屏 WARN，同时给出更利于播放的正确类型
            String contentType = resolveContentType(file);
            // 写入文件
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucketName)
                    .object(objectName) // 这里的objectName是md5文件夹名称/index文件这种形式进来的，所以不用拼接了
                    .stream(fis, file.length(), -1)
                    .contentType(contentType)
                    .build());
            log.debug("上传到minio文件|uploadFile|参数：bucketName：{}，objectName：{}，contentType：{}"
                    , bucketName, objectName, contentType);
            return true;
        } catch (Exception e) {
            log.error("文件上传到Minio异常|参数：bucketName:{},objectName:{}|异常:{}", bucketName, objectName, e.getMessage());
            return false;
        }
    }

    /**
     * 根据扩展名解析 Content-Type；未知扩展名才回退到 Files.probeContentType。
     * 主要避免 Windows 下对 HLS 切片（.m4s/.m3u8/.ts）探测返回 null 而刷屏 WARN，
     * 同时给出更利于播放器的正确类型。
     */
    private String resolveContentType(File file) {
        String name = file.getName().toLowerCase();
        if (name.endsWith(".m3u8")) {
            return "application/vnd.apple.mpegurl";
        }
        if (name.endsWith(".m4s") || name.endsWith(".mp4") || name.endsWith(".m4a")) {
            return "video/mp4";
        }
        if (name.endsWith(".ts")) {
            return "video/mp2t";
        }
        if (name.endsWith(".mkv")) {
            return "video/x-matroska";
        }
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".webp")) {
            return "image/webp";
        }
        if (name.endsWith(".gif")) {
            return "image/gif";
        }
        try {
            String probed = Files.probeContentType(file.toPath());
            if (probed != null && !probed.isBlank()) {
                return probed;
            }
        } catch (Exception ignored) {
            // 探测失败忽略，走默认
        }
        return "application/octet-stream";
    }

    /**
     * 创建桶，放文件使用
     *
     * @param bucketName 桶名称
     */
    public Boolean createBucket(String bucketName) {
        try {
            if (!minioClient.bucketExists(
                    BucketExistsArgs.builder().bucket(bucketName).build())) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucketName).build());
            }
            return true;
        } catch (Exception e) {
            log.error("Minio创建桶异常!|参数：bucketName:{}|异常:{}", bucketName, e.getMessage());
            return false;
        }
    }

    /**
     * 文件合并
     *
     * @param bucketName       桶名称
     * @param objectName       对象名称
     * @param sourceObjectList 源文件分片数据
     */
    public Boolean composeFile(String bucketName, String objectName, List<ComposeSource> sourceObjectList) {
        // 合并操作
        try {
            minioClient.composeObject(
                    ComposeObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .sources(sourceObjectList)
                            .build());
            log.info("objectName1: {}",objectName);
            return true;
        } catch (Exception e) {
            log.error("Minio文件按合并异常!|参数：bucketName:{},objectName:{}|异常:{}", bucketName, objectName, e.getMessage());
            return false;
        }
    }

    /**
     * 多个文件删除
     *
     * @param bucketName 桶名称
     */
    public void removeSliceFiles(String bucketName, List<DeleteObject> delObjects) {
        try {
            Iterable<Result<DeleteError>> results =
                    minioClient.removeObjects(
                            RemoveObjectsArgs.builder().bucket(bucketName).objects(delObjects).build());
            for (Result<DeleteError> result : results) {
                DeleteError error = result.get();
                log.error("Error in deleting object {} | {}", error.objectName(), error.message());
            }
        } catch (Exception e) {
            log.error("Minio多个文件删除异常!|参数：bucketName:{},异常:{}", bucketName, e.getMessage());
        }
    }

    /**
     * 单个文件删除
     *
     * @param bucketName 桶名称
     */
    public Boolean removeFile(String bucketName, String objectName) {
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder().bucket(bucketName).object(objectName).build());
            return true;
        } catch (Exception e) {
            log.error("Minio单个文件删除异常!|参数：bucketName:{},objectName:{}|异常:{}", bucketName, objectName, e.getMessage());
            return false;
        }
    }

    /**
     * 获取文件流
     *
     * @param bucketName 桶名称
     */
    public InputStream getFileStream(String bucketName, String objectName) {
        try {
            return minioClient.getObject(GetObjectArgs.builder()
                    .bucket(bucketName)
                    .object(objectName)
                    .build());
        } catch (Exception e) {
            log.error("Minio获取文件流异常!|参数：bucketName:{},objectName:{}|异常:{}", bucketName, objectName, e.getMessage());
        }
        return null;
    }

    /**
     * 获取桶中的文件对象
     *
     * @param bucketName       桶名称
     * @param prefixObjectName 前缀对象名称
     */
    public Set<String> getFileObjects(String bucketName, String prefixObjectName) {
        try {
            Iterable<Result<Item>> results = minioClient.listObjects(
                    ListObjectsArgs.builder().bucket(bucketName)
                            .prefix(prefixObjectName.concat("/")).recursive(true).build());
            Set<String> objectNames = Sets.newHashSet();
            for (Result<Item> item : results) {
                objectNames.add(item.get().objectName());
            }
            return objectNames;
        } catch (Exception e) {
            log.error("Minio获取文件流异常!|参数：bucketName:{},prefixObjectName:{}|异常:{}", bucketName, prefixObjectName, e.getMessage());
        }
        return null;
    }
    /**
     * 生成预签名URL
     *
     * @param bucketName       桶名称
     * @param objectName       对象名称
     */
    public String generatePresignedGetObjectUrl(String bucketName, String objectName) {
        try {
            return minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .bucket(bucketName)
                    .object(objectName)
                    .method(Method.GET)
                    .expiry(MINIO_EXPIRY_TIME, TimeUnit.SECONDS)
                    .build());
        } catch (MinioException e) {
            // 处理异常情况
            throw new RuntimeException("无法生成预签名的URL。", e);
        } catch (IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("Minio生成预签名URL异常!|参数：bucketName:{},objectName:{}|异常:{}", bucketName, objectName, e.getMessage());
            throw new RuntimeException(e);
        }
    }

    public String generatePresignedGetObjectUrl(String bucketName, String objectName, int expirySeconds) {
        int finalExpiry = Math.max(1, expirySeconds);
        try {
            return minioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .bucket(bucketName)
                    .object(objectName)
                    .method(Method.GET)
                    .expiry(finalExpiry, TimeUnit.SECONDS)
                    .build());
        } catch (MinioException e) {
            throw new RuntimeException("无法生成预签名的URL。", e);
        } catch (IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("Minio生成预签名URL异常!|参数：bucketName:{},objectName:{},expiry:{}|异常:{}", bucketName, objectName, finalExpiry, e.getMessage());
            throw new RuntimeException(e);
        }
    }

    public boolean objectExists(String bucketName, String objectName) {
        try {
            minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(bucketName)
                            .object(objectName)
                            .build()
            );
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 生成以 public-url 为 host 的预签名 GET URL（供前端展示）。
     * 使用 publicMinioClient（端点为 public-url），使签名中的 host 与前端实际请求的 host 一致，
     * 避免直连时 SignatureDoesNotMatch。生成为本地签名运算，不依赖服务端能访问 public-url。
     */
    public String generatePresignedGetObjectUrlPublic(String bucketName, String objectName) {
        try {
            return publicMinioClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .bucket(bucketName)
                    .object(objectName)
                    .method(Method.GET)
                    .expiry(MINIO_EXPIRY_TIME, TimeUnit.SECONDS)
                    .build());
        } catch (MinioException e) {
            throw new RuntimeException("无法生成预签名的URL。", e);
        } catch (IOException | NoSuchAlgorithmException | InvalidKeyException e) {
            log.error("Minio生成预签名URL异常!|参数：bucketName:{},objectName:{}|异常:{}", bucketName, objectName, e.getMessage());
            throw new RuntimeException(e);
        }
    }
}
