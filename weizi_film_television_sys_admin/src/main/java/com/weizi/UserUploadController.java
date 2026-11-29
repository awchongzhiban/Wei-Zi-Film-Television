package com.weizi;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.weizi.common.response.WeiZiResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 用户投稿上传接口：把用户上传的文件保存到 F 盘（模拟"服务器存储点"），
 * 并维护一份 JSON 清单，方便前台"我的上传"读取。
 *
 * 说明：F 盘为老旧机械盘，仅作为演示用的存储落盘位置；生产环境应替换为对象存储/分布式存储。
 * 路径在 /user/** 下，继承 SecurityConfig 的 permitAll 策略；登录限制由前台把控，
 * 后续可接入用户令牌校验。
 */
@RestController
@RequestMapping("user/upload")
public class UserUploadController {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");

    @Value("${user-storage.root:F:/weizi_server_storage}")
    private String storageRoot;

    private record UploadRecord(
            String userUuid,
            String originalName,
            String storedPath,
            long size,
            String time
    ) {
    }

    /**
     * 用户上传视频文件，保存到 F 盘的 inbox/{日期}/ 目录。
     */
    @PostMapping("file")
    public WeiZiResult uploadFile(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "userUuid", required = false, defaultValue = "anonymous") String userUuid) {
        if (file == null || file.isEmpty()) {
            return WeiZiResult.error("上传文件为空");
        }
        try {
            String dateDir = LocalDate.now().format(DATE_FMT);
            Path targetDir = Paths.get(storageRoot, "inbox", dateDir);
            Files.createDirectories(targetDir);

            String safeName = sanitizeFileName(file.getOriginalFilename());
            String storedName = UUID.randomUUID() + "_" + safeName;
            Path target = targetDir.resolve(storedName);
            file.transferTo(target.toFile());

            String storedPath = target.toString().replace("\\", "/");
            UploadRecord record = new UploadRecord(
                    userUuid,
                    file.getOriginalFilename(),
                    storedPath,
                    file.getSize(),
                    LocalDate.now().format(DateTimeFormatter.ISO_LOCAL_DATE)
            );
            appendToManifest(record);

            return WeiZiResult.success("上传成功，已保存到服务器存储点：" + storedPath);
        } catch (Exception e) {
            return WeiZiResult.error("文件保存失败：" + e.getMessage());
        }
    }

    /**
     * 获取当前用户的投稿清单。
     */
    @GetMapping("list")
    public WeiZiResult listUploads(@RequestParam(value = "userUuid", required = false, defaultValue = "anonymous") String userUuid) {
        List<UploadRecord> all = readManifest();
        List<UploadRecord> mine = new ArrayList<>();
        for (UploadRecord r : all) {
            if (userUuid.equals(r.userUuid())) {
                mine.add(r);
            }
        }
        return WeiZiResult.success(mine);
    }

    private synchronized void appendToManifest(UploadRecord record) {
        List<UploadRecord> all = readManifest();
        all.add(record);
        try {
            File manifest = manifestFile();
            OBJECT_MAPPER.writerWithDefaultPrettyPrinter().writeValue(manifest, all);
        } catch (Exception ignored) {
            // 清单写入失败不影响文件已保存的事实
        }
    }

    private synchronized List<UploadRecord> readManifest() {
        File manifest = manifestFile();
        if (!manifest.exists()) {
            return new ArrayList<>();
        }
        try {
            UploadRecord[] arr = OBJECT_MAPPER.readValue(manifest, UploadRecord[].class);
            List<UploadRecord> list = new ArrayList<>();
            if (arr != null) {
                for (UploadRecord r : arr) list.add(r);
            }
            return list;
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private File manifestFile() {
        return Paths.get(storageRoot, "inbox", "manifest.json").toFile();
    }

    private String sanitizeFileName(String name) {
        if (name == null) return "upload.bin";
        String cleaned = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        return cleaned.isEmpty() ? "upload.bin" : cleaned;
    }
}
