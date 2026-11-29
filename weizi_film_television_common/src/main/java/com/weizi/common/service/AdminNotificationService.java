package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.AdminNotificationCreateParam;
import com.weizi.common.domain.vo.list.AdminNotificationVO;

import java.util.List;

public interface AdminNotificationService {
    Long create(AdminNotificationCreateParam param, Long creatorAdminId);

    List<AdminNotificationVO> listMy(Long adminId, List<String> permList, Boolean onlyUnread, Integer limit);

    boolean markRead(Long notificationId, Long adminId, List<String> permList);

    int markAllRead(Long adminId, List<String> permList);

    void notifyUploadPlayable(Long adminId, String movieMd5, String movieName);
}

