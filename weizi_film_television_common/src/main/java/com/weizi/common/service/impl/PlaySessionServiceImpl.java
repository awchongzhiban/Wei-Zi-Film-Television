package com.weizi.common.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.domain.dto.dataParam.PlaySessionIssueParam;
import com.weizi.common.domain.po.PlayPolicyPO;
import com.weizi.common.domain.po.PlaySessionPO;
import com.weizi.common.mapper.PlayPolicyMapper;
import com.weizi.common.mapper.PlaySessionMapper;
import com.weizi.common.response.WeiZiResult;
import com.weizi.common.service.PlaySessionService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class PlaySessionServiceImpl implements PlaySessionService {
    private final PlayPolicyMapper playPolicyMapper;
    private final PlaySessionMapper playSessionMapper;

    public PlaySessionServiceImpl(PlayPolicyMapper playPolicyMapper, PlaySessionMapper playSessionMapper) {
        this.playPolicyMapper = playPolicyMapper;
        this.playSessionMapper = playSessionMapper;
    }

    @Override
    public WeiZiResult issueSession(PlaySessionIssueParam param, Long userId, String userType, String clientIp, String userAgent) {
        if (ObjectUtil.isNull(param) || ObjectUtil.isEmpty(param.getTargetType()) || ObjectUtil.isNull(param.getTargetId())) {
            return WeiZiResult.error("播放参数不完整");
        }

        PlayPolicyPO policy = playPolicyMapper.selectByTarget(param.getTargetType(), param.getTargetId());
        int trialSeconds = 300;
        if (ObjectUtil.isNotNull(policy) && ObjectUtil.isNotNull(policy.getGuestTrialSeconds())) {
            trialSeconds = policy.getGuestTrialSeconds();
        }
        boolean guest = ObjectUtil.isNull(userId);
        int granted = guest ? trialSeconds : 24 * 3600;

        PlaySessionPO sessionPO = new PlaySessionPO();
        sessionPO.setSessionToken(UUID.randomUUID().toString().replace("-", ""));
        sessionPO.setTargetType(param.getTargetType());
        sessionPO.setTargetId(param.getTargetId());
        sessionPO.setUserId(userId);
        sessionPO.setUserType(guest ? "GUEST" : userType);
        sessionPO.setGrantedTrialSeconds(granted);
        sessionPO.setStartTime(LocalDateTime.now());
        sessionPO.setExpireTime(LocalDateTime.now().plusSeconds(granted));
        sessionPO.setClientIp(clientIp);
        sessionPO.setUserAgent(userAgent);
        sessionPO.setStatus("ACTIVE");

        if (playSessionMapper.insert(sessionPO) <= 0) {
            return WeiZiResult.error("创建播放会话失败");
        }

        Map<String, Object> data = new HashMap<>();
        data.put("sessionToken", sessionPO.getSessionToken());
        data.put("expireTime", sessionPO.getExpireTime());
        data.put("grantedSeconds", granted);
        return WeiZiResult.success("会话创建成功", data);
    }

    @Override
    public WeiZiResult checkSession(String sessionToken) {
        PlaySessionPO sessionPO = playSessionMapper.selectByToken(sessionToken);
        if (ObjectUtil.isNull(sessionPO)) {
            return WeiZiResult.error("播放会话不存在");
        }
        if (!"ACTIVE".equals(sessionPO.getStatus())) {
            return WeiZiResult.error("播放会话不可用");
        }
        if (LocalDateTime.now().isAfter(sessionPO.getExpireTime())) {
            sessionPO.setStatus("EXPIRED");
            playSessionMapper.updateById(sessionPO);
            return WeiZiResult.error("播放会话已过期");
        }
        return WeiZiResult.success(sessionPO);
    }
}
