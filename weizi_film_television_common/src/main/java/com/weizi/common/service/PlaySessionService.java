package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.PlaySessionIssueParam;
import com.weizi.common.response.WeiZiResult;

public interface PlaySessionService {
    WeiZiResult issueSession(PlaySessionIssueParam param, Long userId, String userType, String clientIp, String userAgent);

    WeiZiResult checkSession(String sessionToken);
}

