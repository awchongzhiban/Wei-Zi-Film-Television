package com.weizi.common.service.impl;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.core.util.ObjectUtil;
import com.weizi.common.domain.dto.dataParam.AdminNotificationCreateParam;
import com.weizi.common.domain.po.AdminNotificationPO;
import com.weizi.common.domain.vo.list.AdminNotificationVO;
import com.weizi.common.event.AdminNotificationEvent;
import com.weizi.common.mapper.AdminNotificationMapper;
import com.weizi.common.service.AdminNotificationService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdminNotificationServiceImpl implements AdminNotificationService {

    private final AdminNotificationMapper adminNotificationMapper;
    private final ApplicationEventPublisher applicationEventPublisher;

    public AdminNotificationServiceImpl(
            AdminNotificationMapper adminNotificationMapper,
            ApplicationEventPublisher applicationEventPublisher
    ) {
        this.adminNotificationMapper = adminNotificationMapper;
        this.applicationEventPublisher = applicationEventPublisher;
    }

    @Override
    public Long create(AdminNotificationCreateParam param, Long creatorAdminId) {
        if (ObjectUtil.isNull(param)) {
            return null;
        }
        if (ObjectUtil.isNotEmpty(param.getEventType())
                && ObjectUtil.isNotEmpty(param.getRelatedType())
                && ObjectUtil.isNotEmpty(param.getRelatedId())
                && ObjectUtil.isNotNull(param.getTargetAdminId())) {
            int duplicated = adminNotificationMapper.countUnreadByFingerprint(
                    param.getEventType(),
                    param.getRelatedType(),
                    param.getRelatedId(),
                    param.getTargetAdminId()
            );
            if (duplicated > 0) {
                return null;
            }
        }
        AdminNotificationPO po = new AdminNotificationPO();
        BeanUtil.copyProperties(param, po);
        if (ObjectUtil.isEmpty(po.getAudienceScope())) {
            po.setAudienceScope("SELF");
        }
        if (ObjectUtil.isEmpty(po.getLevel())) {
            po.setLevel("INFO");
        }
        po.setIsRead(false);
        po.setCreatorAdminId(creatorAdminId);
        if (adminNotificationMapper.insert(po) > 0) {
            AdminNotificationVO vo = new AdminNotificationVO();
            BeanUtil.copyProperties(po, vo);
            applicationEventPublisher.publishEvent(new AdminNotificationEvent(
                    this,
                    vo,
                    po.getTargetAdminId(),
                    po.getAudienceScope(),
                    po.getAudienceValue()
            ));
            return po.getNotificationId();
        }
        return null;
    }

    @Override
    public List<AdminNotificationVO> listMy(Long adminId, List<String> permList, Boolean onlyUnread, Integer limit) {
        return adminNotificationMapper.selectMyNotifications(adminId, permList, onlyUnread, limit);
    }

    @Override
    public boolean markRead(Long notificationId, Long adminId, List<String> permList) {
        return adminNotificationMapper.markRead(notificationId, adminId, permList) > 0;
    }

    @Override
    public int markAllRead(Long adminId, List<String> permList) {
        return adminNotificationMapper.markAllRead(adminId, permList);
    }

    @Override
    public void notifyUploadPlayable(Long adminId, String movieMd5, String movieName) {
        AdminNotificationCreateParam param = new AdminNotificationCreateParam();
        param.setTitle("管理员通知：视频已可播放");
        param.setContent("文件「" + movieName + "」转码完成，可直接播放。");
        param.setLevel("SUCCESS");
        param.setEventType("MOVIE_PLAYABLE");
        param.setAudienceScope("SELF");
        param.setTargetAdminId(adminId);
        param.setTargetPath("/media/transcode");
        param.setTargetQuery("tab=mine&completed=1&movieMd5=" + movieMd5);
        param.setRelatedType("MOVIE_MD5");
        param.setRelatedId(movieMd5);
        create(param, adminId);
    }
}
