package com.weizi.common.utils.imageutils;

import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import com.weizi.common.constants.FileConstants;
import com.weizi.common.config.MinioConfig;
import com.weizi.common.utils.MinioUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.*;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Component
public class ImageUtils {

    private final MinioUtils minioUtils;
    private final MinioConfig minioConfig;

    public ImageUtils(MinioUtils minioUtils, MinioConfig minioConfig) {
        this.minioUtils = minioUtils;
        this.minioConfig = minioConfig;
    }

    // 上传图片方法
    public String uploadImage(MultipartFile file, String imagePath) {
        if (file.isEmpty() || ObjectUtil.isNull(imagePath))
            return null;

        try {
                // 创建文件存放目录（如果不存在）
            File uploadDir = new File(FileConstants.ADMIN_UPLOAD_DIRECTORY + imagePath);
            if (!uploadDir.exists())
                uploadDir.mkdirs(); // 创建目录及其父目录

            // 生成唯一文件名
            String fileName = UUID.randomUUID() + "-" + file.getOriginalFilename();
            // 创建目标路径
            Path targetPath = Paths.get(FileConstants.ADMIN_UPLOAD_DIRECTORY + imagePath + File.separator + fileName);
            System.out.println("targetPath: "+targetPath);
            // 将文件保存到服务器
            Files.copy(file.getInputStream(), targetPath);

            // 返回成功响应
            return fileName;
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    // 删除图片方法
    public void deleteImage(String imageName, String imagePath) {
        try {
            // 构建要删除的图片文件路径
            String imagePathToDelete = FileConstants.ADMIN_UPLOAD_DIRECTORY + imagePath + File.separator + imageName;
            // 创建文件对象
            File imageFileToDelete = new File(imagePathToDelete);

            // 检查文件是否存在并删除
            if (imageFileToDelete.exists() && imageFileToDelete.delete()) {
            } else {
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // 方法用于将图片文件转换为 Base64 编码的字符串
    public String encodeImageToBase64(String imageFilePath) {
        File file = new File(imageFilePath);
        try (FileInputStream fis = new FileInputStream(file)) {
            byte[] imageBytes = new byte[(int) file.length()];
            fis.read(imageBytes);
            return Base64.getEncoder().encodeToString(imageBytes);
        } catch (IOException e) {
            e.printStackTrace();
            return null;
        }
    }

    public long parseSize(String sizeStr) {
        String numberPart = sizeStr.substring(0, sizeStr.length() - 2);
        String unitPart = sizeStr.substring(sizeStr.length() - 2).toUpperCase();
        long multiplier = switch (unitPart) {
            case "KB" -> 1024;
            case "MB" -> 1024 * 1024;
            case "GB" -> 1024 * 1024 * 1024;
            default -> throw new IllegalArgumentException("Invalid size unit: " + unitPart);
        };
        return Long.parseLong(numberPart) * multiplier;
    }

    // 删除图片并保存新图片
    public boolean deleteAndSaveImage(String objectName, String deleteObjectName, MultipartFile file, String bucketName) throws IOException {
        // 将MultipartFile转换为临时File对象
        File tempFile = convertMultipartFileToFile(file);
        try {
            if (deleteObjectName != null) minioUtils.removeFile(bucketName, deleteObjectName);
            // 使用临时文件进行上传
            boolean uploadResult = minioUtils.uploadFileDir(bucketName, objectName, tempFile);
            // 根据上传结果决定是否删除临时文件
            if (uploadResult) {
                // 删除临时文件（可选：确保上传成功后再删除）
                Files.delete(tempFile.toPath());
            }
            return uploadResult;
        } catch (Exception e) {
            // 处理异常，可能需要清理临时文件
            Files.deleteIfExists(tempFile.toPath());
            throw e; // 再次抛出异常，以便上层调用者能感知到错误
        }
    }

    private File convertMultipartFileToFile(MultipartFile multipartFile) throws IOException {
        File tempFile = File.createTempFile("temp-", ".upload");
        try (FileOutputStream fos = new FileOutputStream(tempFile)) {
            fos.write(multipartFile.getBytes());
        }
        return tempFile;
    }


    public String generatePresignedGetObjectUrl(String bucketNameMoviePoster, String objectName) {
        return minioUtils.generatePresignedGetObjectUrl(bucketNameMoviePoster, objectName);
    }

    // ===================== 对象路径 → 可访问 URL（统一对外展示） =====================

    /**
     * 把「对象路径」拼成前端可直接访问的 URL（以 public-url 为 host 的预签名直链，无需桶匿名可读）。
     *
     * 实现：用 publicMinioClient（端点=public-url）生成预签名 GET URL，使签名中的 host 与前端
     * 实际请求的 host 一致，避免 SignatureDoesNotMatch；桶保持私有即可。
     * 兜底：若未配置 public-url 或生成失败，回退为 minio.url 直链（此时需要桶匿名可读）。
     *
     * 兼容旧数据里已存的完整 URL：自动 re-base 到 public-url（缺省回退到 minio.url）。
     */
    public String buildObjectUrl(String bucketName, String objectName) {
        if (StrUtil.isBlank(objectName)) {
            return null;
        }
        // 防御性：库里可能混入了「预签名 URL 整串」（含 ?X-Amz... 或 URL 编码后的 %3F...）。
        // 先把查询串（字面 '?' 或编码后的 '%3F'）截掉再签名，否则查询串会被当成对象名一部分，
        // 导致 MinIO 报 XMinioInvalidObjectName。此处只剥离续跑、绝不自杀进程（播放服务自杀会全站不可用）。
        String stripped = stripQuery(objectName);
        if (!stripped.equals(objectName)) {
            log.error("【脏数据】对象名混入了查询串（疑似把预签名URL整串存进了库），已自动剥离后继续。"
                            + " bucket={}, original={}, cleaned={}", bucketName, objectName, stripped);
            objectName = stripped;
        }
        // 旧数据已存完整 URL：re-base 到 public-url（或 minio.url）
        if (objectName.startsWith("http://") || objectName.startsWith("https://")) {
            String rebased = rebaseLegacyUrl(objectName);
            return rebased != null ? rebased : objectName;
        }
        String clean = objectName.startsWith("/") ? objectName.substring(1) : objectName;
        String publicUrl = minioConfig.getPublicUrl();
        if (StrUtil.isNotBlank(publicUrl)) {
            try {
                String presigned = minioUtils.generatePresignedGetObjectUrlPublic(bucketName, clean);
                if (StrUtil.isNotBlank(presigned)) {
                    return presigned;
                }
            } catch (Exception e) {
                log.error("生成 public 预签名 URL 失败，回退直链。bucket={}, object={}", bucketName, clean, e);
            }
            // 回退：直链（需桶匿名可读）
            return StrUtil.removeSuffix(publicUrl, "/") + "/" + bucketName + "/" + clean;
        }
        // 未配置 public-url：直接返回 minio.url 直链（需桶匿名可读）
        return StrUtil.removeSuffix(minioConfig.getUrl(), "/") + "/" + bucketName + "/" + clean;
    }

    /**
     * 去掉对象名里混入的查询串：兼容字面 '?' 与 URL 编码后的 '%3F'（大小写不敏感）。
     * 历史脏数据形如 ...jpg%3FX-Amz-Algorithm...，只按字面 '?' 剥离会漏掉，故需同时识别 %3F。
     */
    private static String stripQuery(String s) {
        if (s == null) {
            return null;
        }
        String lower = s.toLowerCase();
        int cut = lower.indexOf("%3f");
        if (cut < 0) {
            cut = s.indexOf('?');
        }
        if (cut < 0) {
            return s;
        }
        return s.substring(0, cut);
    }

    /**
     * 把一组「对象路径」拼成展示用的 URL 数组（JSON 字符串），用于图集等字段。
     */
    public String buildObjectUrlListJson(String bucketName, String galleryJson) {
        if (StrUtil.isBlank(galleryJson)) {
            return galleryJson;
        }
        try {
            JSONArray arr = JSONUtil.parseArray(galleryJson);
            if (arr == null || arr.isEmpty()) {
                return galleryJson;
            }
            List<String> out = arr.toList(String.class).stream()
                    .map(p -> buildObjectUrl(bucketName, p))
                    .collect(Collectors.toList());
            return JSONUtil.toJsonStr(out);
        } catch (Exception e) {
            return galleryJson;
        }
    }

    /**
     * 从完整 URL 反推对象路径（bucket 之后的部分），用于删除文件时定位对象。
     */
    public String extractObjectPath(String value, String bucketName) {
        if (StrUtil.isBlank(value) || StrUtil.isBlank(bucketName)) {
            return null;
        }
        if (value.startsWith("http://") || value.startsWith("https://")) {
            String marker = "/" + bucketName + "/";
            int idx = value.indexOf(marker);
            if (idx < 0) {
                return null;
            }
            String path = value.substring(idx + marker.length());
            int q = path.indexOf('?');
            return q >= 0 ? path.substring(0, q) : path;
        }
        return value.startsWith("/") ? value.substring(1) : value;
    }

    private String rebaseLegacyUrl(String url) {
        try {
            URI uri = URI.create(url);
            String path = uri.getRawPath();
            if (StrUtil.isBlank(path)) {
                return null;
            }
            String base = StrUtil.isNotBlank(minioConfig.getPublicUrl())
                    ? StrUtil.removeSuffix(minioConfig.getPublicUrl(), "/")
                    : StrUtil.removeSuffix(minioConfig.getUrl(), "/");
            String query = uri.getRawQuery();
            return base + path + (query != null ? "?" + query : "");
        } catch (Exception e) {
            return null;
        }
    }

    public String uploadAdminAvatar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        String originalName = file.getOriginalFilename();
        String fileName = UUID.randomUUID() + "-" + (originalName == null ? "avatar" : originalName);
        String objectName = "avatar/" + fileName;
        minioUtils.createBucket(minioConfig.getBucketNameAdminAvatar());
        boolean uploadOk = minioUtils.uploadFile(minioConfig.getBucketNameAdminAvatar(), objectName, null, file);
        return uploadOk ? objectName : null;
    }

    public void deleteAdminAvatar(String avatar) {
        String objectName = resolveObjectName(avatar);
        if (objectName == null) {
            return;
        }
        minioUtils.removeFile(minioConfig.getBucketNameAdminAvatar(), objectName);
    }

    /**
     * 上传演员/导演头像。
     * 与管理员头像同样存放在图片桶，objectName 前缀为 actor/，便于独立管理与清理。
     *
     * @return objectName（如 actor/uuid-xxx.jpg），失败返回 null
     */
    public String uploadActorAvatar(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        String originalName = file.getOriginalFilename();
        String safeName = (originalName == null ? "avatar" : originalName).replaceAll("[^\\w.\\-]", "_");
        String objectName = "actor/" + UUID.randomUUID() + "-" + safeName;
        minioUtils.createBucket(minioConfig.getBucketNameActorAvatar());
        boolean uploadOk = minioUtils.uploadFile(minioConfig.getBucketNameActorAvatar(), objectName, null, file);
        return uploadOk ? objectName : null;
    }

    /** 删除演员头像；avatar 允许传完整 URL 或 objectName */
    public void deleteActorAvatar(String avatar) {
        String objectName = resolveObjectName(avatar);
        if (objectName == null) {
            return;
        }
        minioUtils.removeFile(minioConfig.getBucketNameActorAvatar(), objectName);
    }

    /** 生成演员头像可访问 URL */
    public String getActorAvatarUrl(String avatar) {
        String objectName = resolveObjectName(avatar);
        if (objectName == null) {
            return null;
        }
        return buildPublicObjectUrl(minioConfig.getBucketNameActorAvatar(), objectName);
    }

    /**
     * 拼接浏览器可直接访问的对象地址。
     * 优先 public-url（前端可直连），回退到内部 url，并自动补上桶名。
     */
    private String buildPublicObjectUrl(String bucketName, String objectName) {
        try {
            String base = StrUtil.isNotBlank(minioConfig.getPublicUrl())
                    ? StrUtil.removeSuffix(minioConfig.getPublicUrl(), "/")
                    : StrUtil.removeSuffix(minioConfig.getUrl(), "/");
            return base + "/" + bucketName + "/" + objectName;
        } catch (Exception e) {
            return null;
        }
    }

    public String getAdminAvatarUrl(String avatar) {
        String objectName = resolveObjectName(avatar);
        if (objectName == null) {
            return null;
        }
        String proxyBaseUrl = resolveAvatarProxyBaseUrl();
        String encodedObject = URLEncoder.encode(objectName, StandardCharsets.UTF_8).replace("+", "%20");
        if (!Boolean.TRUE.equals(minioConfig.getAvatarSignEnabled())) {
            return proxyBaseUrl + "?key=" + encodedObject;
        }
        // Signed URL prevents third-party hotlinking of avatar bandwidth.
        long expireAt = System.currentTimeMillis() / 1000 + minioConfig.getAvatarSignExpireSeconds();
        String sign = buildAvatarSign(objectName, expireAt);
        return proxyBaseUrl + "?key=" + encodedObject + "&exp=" + expireAt + "&sig=" + sign;
    }

    public boolean validateAvatarAccess(String key, Long exp, String sig) {
        if (!Boolean.TRUE.equals(minioConfig.getAvatarSignEnabled())) {
            return true;
        }
        if (key == null || key.isBlank() || exp == null || sig == null || sig.isBlank()) {
            return false;
        }
        long now = System.currentTimeMillis() / 1000;
        if (now > exp) {
            return false;
        }
        String expected = buildAvatarSign(key, exp);
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8));
    }

    private String buildAvatarSign(String key, Long exp) {
        try {
            String payload = key + ":" + exp;
            Mac mac = Mac.getInstance("HmacSHA256");
            SecretKeySpec secretKeySpec = new SecretKeySpec(
                    minioConfig.getAvatarSignSecret().getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"
            );
            mac.init(secretKeySpec);
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return toHex(digest);
        } catch (Exception e) {
            throw new RuntimeException("生成头像签名失败", e);
        }
    }

    private String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public InputStream getAdminAvatarStream(String avatar) {
        String objectName = resolveObjectName(avatar);
        if (objectName == null) {
            return null;
        }
        return minioUtils.getFileStream(minioConfig.getBucketNameAdminAvatar(), objectName);
    }

    public String getAdminAvatarContentType(String avatar) {
        String objectName = resolveObjectName(avatar);
        if (objectName == null) {
            return "application/octet-stream";
        }
        String lower = objectName.toLowerCase();
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".webp")) return "image/webp";
        return "application/octet-stream";
    }

    private String resolveAvatarProxyBaseUrl() {
        String configured = minioConfig.getAvatarProxyUrl();
        if (configured != null && !configured.isBlank()) {
            return configured.replaceAll("/+$", "");
        }
        return "http://localhost:9090/admin/admin/avatar";
    }


    private String resolveObjectName(String avatar) {
        if (avatar == null || avatar.isBlank()) {
            return null;
        }
        if (avatar.startsWith("data:image")) {
            return null;
        }
        if (avatar.startsWith("http://") || avatar.startsWith("https://")) {
            String marker = "/" + minioConfig.getBucketNameAdminAvatar() + "/";
            int idx = avatar.indexOf(marker);
            if (idx < 0) {
                return null;
            }
            String objectPart = avatar.substring(idx + marker.length());
            int qIdx = objectPart.indexOf("?");
            return qIdx >= 0 ? objectPart.substring(0, qIdx) : objectPart;
        }
        return avatar;
    }

    private String encodeObjectName(String objectName) {
        String[] parts = objectName.split("/");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                sb.append('/');
            }
            sb.append(URLEncoder.encode(parts[i], StandardCharsets.UTF_8).replace("+", "%20"));
        }
        return sb.toString();
    }
}
