package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.domain.dto.AdminDTO;
import com.weizi.common.domain.po.AdminPO;
import com.weizi.common.domain.vo.list.AdminVO;
import com.weizi.common.domain.dto.pageParam.AdminParamDTO;
import com.weizi.common.domain.vo.list.RoleTagVO;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.AdminService;
import com.weizi.common.utils.imageutils.ImageUtils;
import com.weizi.common.utils.redis.AdminTreeService;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.util.DigestUtils;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * @date AWei
 * @date 2024/02/24
 */
@RestController
@RequestMapping("admin/admin")
public class AdminController {
    @Value("${file-upload.avatar.max-size}")
    private String maxAvatarSize;

    @Value("${file-upload.avatar.image-types}")
    private List<String> supportedAvatarTypes;

    @Autowired
    private ImageUtils imageUtils;

    private final AdminService adminService;
    private final AdminTreeService adminTreeService;

    public AdminController(AdminService adminService, AdminTreeService adminTreeService) {
        this.adminService = adminService;
        this.adminTreeService = adminTreeService;
    }

    private boolean canManageSubordinate(Long targetAdminId) {
        Long currentAdminId = WeiZiSecurityUtil.getAdminId();
        return ObjectUtil.isNotNull(targetAdminId)
                && !currentAdminId.equals(targetAdminId)
                && adminTreeService.isInMyBranch(currentAdminId, targetAdminId);
    }

    private WeiZiResult buildAvatarResult(String imageFileName) {
        String avatarUrl = imageUtils.getAdminAvatarUrl(imageFileName);
        if (ObjectUtil.isNull(avatarUrl)) {
            return WeiZiResult.error("头像读取失败，请检查MinIO配置");
        }
        return WeiZiResult.success("上传成功", avatarUrl);
    }

    private WeiZiResult validateAvatarFile(MultipartFile file) {
        if (file.isEmpty()) {
            return WeiZiResult.error("上传文件为空");
        }
        long fileSize = file.getSize();
        String fileType = file.getContentType();
        long maxSize = imageUtils.parseSize(maxAvatarSize);
        if (fileSize > maxSize) {
            return WeiZiResult.error("文件大小超过限制（" + maxAvatarSize + "）");
        }
        if (ObjectUtil.isNull(fileType) || !supportedAvatarTypes.contains(fileType)) {
            return WeiZiResult.error("文件类型不支持");
        }
        return null;
    }

    @GetMapping("avatar")
    public ResponseEntity<byte[]> avatar(
            @RequestParam("key") String key,
            @RequestParam(value = "exp", required = false) Long exp,
            @RequestParam(value = "sig", required = false) String sig,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false) String ifNoneMatch
    ) {
        // Reject requests with invalid/expired signature to avoid external hotlink abuse.
        if (!imageUtils.validateAvatarAccess(key, exp, sig)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }

        String etag = "\"" + DigestUtils.md5DigestAsHex(key.getBytes(StandardCharsets.UTF_8)) + "\"";
        if (etag.equals(ifNoneMatch)) {
            HttpHeaders headers = new HttpHeaders();
            headers.setETag(etag);
            headers.setCacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic().getHeaderValue());
            return new ResponseEntity<>(headers, HttpStatus.NOT_MODIFIED);
        }

        try (InputStream inputStream = imageUtils.getAdminAvatarStream(key)) {
            if (ObjectUtil.isNull(inputStream)) {
                return ResponseEntity.notFound().build();
            }
            byte[] bytes = StreamUtils.copyToByteArray(inputStream);
            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.CONTENT_TYPE, imageUtils.getAdminAvatarContentType(key));
            headers.setETag(etag);
            // Browser/proxy can reuse cached avatar and save repeated bandwidth.
            headers.setCacheControl(CacheControl.maxAge(7, TimeUnit.DAYS).cachePublic().getHeaderValue());
            return ResponseEntity.ok().headers(headers).body(bytes);
        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/info")
    public WeiZiResult searchAdminInfo() {
        return WeiZiResult.success(adminService.searchAdminInfo());
    }

    /**
     * 获取管理员列表
     */
    @GetMapping("list")
    public WeiZiResult selectList(AdminParamDTO adminParamDto) {
        WeiZiPageResult<AdminVO> adminList = adminService.selectList(adminParamDto);
        return WeiZiResult.success(adminList);
    }

    /**
     * 获取当前管理员所拥有的角色列表
     */
    @PostMapping("getRoleTagList")
    public WeiZiResult getRoleTagList() {
        List<RoleTagVO> roleTagList = adminService.getRoleTagList();
        return WeiZiResult.success(roleTagList);
    }

    /**
     * 获取单个详情
     */
    @GetMapping("getDetail")
    public WeiZiResult searchAdminById(@RequestParam("adminId") Long adminId) {
        if (ObjectUtil.isNull(adminId)) {
            return WeiZiResult.error("adminId不可为空！");
        }
        if (!canManageSubordinate(adminId)) {
            return WeiZiResult.error("仅可查看下级管理员详情");
        }
        AdminDTO adminDTO = adminService.searchAdminById(adminId);
        if (ObjectUtil.isNotNull(adminDTO)) return WeiZiResult.success(adminDTO);
        return WeiZiResult.error("该管理员不存在！");
    }

    @GetMapping("self/getDetail")
    public WeiZiResult getSelfDetail() {
        AdminDTO adminDTO = adminService.searchAdminById(WeiZiSecurityUtil.getAdminId());
        if (ObjectUtil.isNull(adminDTO)) {
            return WeiZiResult.error("管理员不存在");
        }
        adminDTO.setPassword(null);
        adminDTO.setRoleIdList(null);
        adminDTO.setParentAdminId(null);
        return WeiZiResult.success(adminDTO);
    }

    /**
     * 保存管理员
     */
    @PostMapping("save")
    public WeiZiResult save(@Valid @RequestBody AdminDTO adminDTO) {
        if (ObjectUtil.isNotEmpty(adminDTO))
            return adminService.saveAdmin(adminDTO);
        return WeiZiResult.error("数据不可为空");
    }

    /**
     * 更新管理员
     */
    @PostMapping("update")
    public WeiZiResult update(@RequestBody AdminDTO adminDTO) {
        adminDTO.setAvatar(null);
        if (ObjectUtil.isNotEmpty(adminDTO)) {
            if (!canManageSubordinate(adminDTO.getAdminId())) {
                return WeiZiResult.error("仅可编辑下级管理员");
            }
            return adminService.updateAdmin(adminDTO);
        }
        return WeiZiResult.error("数据不可为空");
    }

    @PostMapping("updateStatus")
    public WeiZiResult updateStatus(@RequestBody AdminDTO adminDTO) {
        if (ObjectUtil.isNull(adminDTO) || ObjectUtil.isNull(adminDTO.getAdminId()) || ObjectUtil.isNull(adminDTO.getStatus())) {
            return WeiZiResult.error("参数不可为空");
        }
        if (!canManageSubordinate(adminDTO.getAdminId())) {
            return WeiZiResult.error("仅可修改下级管理员状态");
        }
        return adminService.updateAdminStatus(adminDTO.getAdminId(), adminDTO.getStatus());
    }

    @PostMapping("self/update")
    public WeiZiResult updateSelf(@RequestBody AdminDTO adminDTO) {
        if (ObjectUtil.isNull(adminDTO)) {
            return WeiZiResult.error("数据不可为空");
        }
        adminDTO.setAdminId(WeiZiSecurityUtil.getAdminId());
        return adminService.updateSelfProfile(adminDTO);
    }

    /**
     * 删除管理员
     */
    @GetMapping("delete")
    public WeiZiResult delete(@RequestParam("adminId") Long adminId) {
        if (ObjectUtil.isNotEmpty(adminId)) {
            if (!adminTreeService.isInMyBranch(WeiZiSecurityUtil.getAdminId(), adminId))
                return WeiZiResult.error("暂无删除该管理员的权限");
            if (ObjectUtil.isNotNull(WeiZiSecurityUtil.getLoginAdmin().getId()) && !WeiZiSecurityUtil.getLoginAdmin().getId().equals(adminId)) {
                // 先获取原本的头像数据
                String avatar = adminService.searchAdminAvatarById(adminId);
                if (ObjectUtil.isNotNull(avatar))
                    imageUtils.deleteAdminAvatar(avatar);
                return adminService.deleteByAdminId(adminId);
            }
            else
                return WeiZiResult.error("不可删除自身");
        }
        return WeiZiResult.error("ID不可为空");
    }

    @PostMapping("uploadAvatar")
    public WeiZiResult uploadAvatar(@RequestParam("file") MultipartFile file, @RequestParam("adminId") Long adminId) {
        if (!canManageSubordinate(adminId)) {
            return WeiZiResult.error("仅可上传下级管理员头像");
        }

        WeiZiResult validateResult = validateAvatarFile(file);
        if (ObjectUtil.isNotNull(validateResult)) {
            return validateResult;
        }

        String imageFileName = imageUtils.uploadAdminAvatar(file);
        if (ObjectUtil.isNotNull(imageFileName)) {
            AdminPO admin = adminService.selectById(adminId);
            if (adminService.updateAdminAvatar(imageFileName, adminId)) {
                if (ObjectUtil.isNotNull(admin) && ObjectUtil.isNotNull(admin.getAvatar())) {
                    imageUtils.deleteAdminAvatar(admin.getAvatar());
                }
                return buildAvatarResult(imageFileName);
            }
        }
        return WeiZiResult.error("文件上传失败");
    }

    @PostMapping("self/uploadAvatar")
    public WeiZiResult uploadSelfAvatar(@RequestParam("file") MultipartFile file) {
        WeiZiResult validateResult = validateAvatarFile(file);
        if (ObjectUtil.isNotNull(validateResult)) {
            return validateResult;
        }

        Long currentAdminId = WeiZiSecurityUtil.getAdminId();
        String imageFileName = imageUtils.uploadAdminAvatar(file);
        if (ObjectUtil.isNotNull(imageFileName)) {
            AdminPO admin = adminService.selectById(currentAdminId);
            if (adminService.updateAdminAvatar(imageFileName, currentAdminId)) {
                if (ObjectUtil.isNotNull(admin) && ObjectUtil.isNotNull(admin.getAvatar())) {
                    imageUtils.deleteAdminAvatar(admin.getAvatar());
                }
                return buildAvatarResult(imageFileName);
            }
        }
        return WeiZiResult.error("文件上传失败");
    }
}
