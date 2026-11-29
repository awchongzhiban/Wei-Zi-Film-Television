package com.weizi;

import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.domain.dto.dataParam.PlaySessionIssueParam;
import com.weizi.common.domain.vo.LoginAdminVO;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.PlaySessionService;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("user/play")
public class UserPlayController {
    private final PlaySessionService playSessionService;

    public UserPlayController(PlaySessionService playSessionService) {
        this.playSessionService = playSessionService;
    }

    @PostMapping("session/issue")
    public WeiZiResult issue(@RequestBody PlaySessionIssueParam param,
                             @RequestHeader(value = "X-Forwarded-For", required = false) String xff,
                             @RequestHeader(value = "User-Agent", required = false) String userAgent) {
        Long userId = null;
        String userType = "GUEST";
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (ObjectUtil.isNotNull(authentication) && authentication.isAuthenticated() && authentication.getPrincipal() instanceof LoginAdminVO loginAdminVO) {
            userId = loginAdminVO.getId();
            userType = "ADMIN";
        }
        String clientIp = ObjectUtil.isEmpty(xff) ? "unknown" : xff;
        return playSessionService.issueSession(param, userId, userType, clientIp, userAgent);
    }

    @GetMapping("session/check")
    public WeiZiResult check(@RequestParam("sessionToken") String sessionToken) {
        if (ObjectUtil.isEmpty(sessionToken)) {
            return WeiZiResult.error("sessionToken不可为空");
        }
        return playSessionService.checkSession(sessionToken);
    }
}
