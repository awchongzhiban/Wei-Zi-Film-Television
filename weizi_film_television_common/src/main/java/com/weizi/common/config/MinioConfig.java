package com.weizi.common.config;

import cn.hutool.core.util.StrUtil;
import io.minio.MinioClient;
import lombok.Data;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @Description minio配置
 * @Author df
 * @Date 2023/11/28
 */
@Data
@Configuration
public class MinioConfig {
    @Value("${minio.access-key}")
    private String accessKey;

    @Value("${minio.secret-key}")
    private String secretKey;

    @Value("${minio.endpoint}")
    private String url;

    @Value("${minio.public-url:}")
    private String publicUrl;

    @Value("${minio.avatar-proxy-url:}")
    private String avatarProxyUrl;

    @Value("${minio.avatar-sign-enabled:true}")
    private Boolean avatarSignEnabled;

    @Value("${minio.avatar-sign-secret:change-this-avatar-sign-secret}")
    private String avatarSignSecret;

    @Value("${minio.avatar-sign-expire-seconds:600}")
    private Long avatarSignExpireSeconds;

    @Value("${minio.bucket-media}")
    private String bucketMedia;

    @Value("${minio.bucket-image}")
    private String bucketImage;

    /**
     * 媒体桶：源片、HLS 切片、拖动预览缩略图。
     * 以下历史 getter 统一收敛到媒体桶，调用方无需改动。
     */
    public String getBucketName() { return bucketMedia; }
    public String getBucketNameSlice() { return bucketMedia; }
    public String getBucketNameSliceMovie() { return bucketMedia; }

    /**
     * 图片桶：电影海报、管理员头像。
     */
    public String getBucketNameMovieMainPoster() { return bucketImage; }
    public String getBucketNameMoviePoster() { return bucketImage; }
    public String getBucketNameAdminAvatar() { return bucketImage; }
    /** 图片桶：演员/导演头像（与海报同桶，便于统一走图片代理） */
    public String getBucketNameActorAvatar() { return bucketImage; }

    @Bean
    public MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint(url)
                .credentials(accessKey, secretKey)
                .build();
    }

    /**
     * 以「浏览器可直连地址(public-url，缺省回退到 url)」为端点构建的客户端。
     * 仅用于生成展示给前端的预签名 GET URL，使签名里的 host 与前端实际请求的 host 一致，
     * 避免 SignatureDoesNotMatch。生成预签名 URL 为本地签名运算，不依赖服务端能访问 public-url。
     */
    @Bean
    public MinioClient publicMinioClient() {
        String endpoint = StrUtil.isNotBlank(publicUrl) ? publicUrl : url;
        return MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
    }
}
