package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.domain.dto.dataParam.AdminNotificationCreateParam;
import com.weizi.common.domain.vo.LoginAdminVO;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.AdminNotificationService;
import com.weizi.common.utils.security.WeiZiSecurityUtil;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("admin/notification")
public class AdminNotificationController {

    private final AdminNotificationService adminNotificationService;

    public AdminNotificationController(AdminNotificationService adminNotificationService) {
        this.adminNotificationService = adminNotificationService;
    }

    @GetMapping("list")
    public WeiZiResult list(
            @RequestParam(value = "onlyUnread", required = false) Boolean onlyUnread,
            @RequestParam(value = "limit", required = false) Integer limit
    ) {
        Long adminId = WeiZiSecurityUtil.getAdminId();
        LoginAdminVO loginAdmin = WeiZiSecurityUtil.getLoginAdmin();
        List<String> perms = loginAdmin.getAuthorities().stream()
                .map(it -> it.getAuthority())
                .collect(Collectors.toList());
        return WeiZiResult.success(adminNotificationService.listMy(adminId, perms, onlyUnread, limit));
    }

    @PostMapping("markRead")
    public WeiZiResult markRead(@RequestParam("notificationId") Long notificationId) {
        if (ObjectUtil.isNull(notificationId)) {
            return WeiZiResult.error("notificationId不可为空");
        }
        Long adminId = WeiZiSecurityUtil.getAdminId();
        LoginAdminVO loginAdmin = WeiZiSecurityUtil.getLoginAdmin();
        List<String> perms = loginAdmin.getAuthorities().stream()
                .map(it -> it.getAuthority())
                .collect(Collectors.toList());
        return adminNotificationService.markRead(notificationId, adminId, perms)
                ? WeiZiResult.success("已读成功")
                : WeiZiResult.error("已读失败");
    }

    @PostMapping("markAllRead")
    public WeiZiResult markAllRead() {
        Long adminId = WeiZiSecurityUtil.getAdminId();
        LoginAdminVO loginAdmin = WeiZiSecurityUtil.getLoginAdmin();
        List<String> perms = loginAdmin.getAuthorities().stream()
                .map(it -> it.getAuthority())
                .collect(Collectors.toList());
        int count = adminNotificationService.markAllRead(adminId, perms);
        return WeiZiResult.success("已读成功", count);
    }

    @PostMapping("create")
    public WeiZiResult create(@RequestBody AdminNotificationCreateParam param) {
        Long adminId = WeiZiSecurityUtil.getAdminId();
        Long id = adminNotificationService.create(param, adminId);
        return ObjectUtil.isNotNull(id)
                ? WeiZiResult.success("创建成功", id)
                : WeiZiResult.error("创建失败");
    }
}

