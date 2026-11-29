package com.weizi.common.mapper;

import com.weizi.common.domain.po.AdminNotificationPO;
import com.weizi.common.domain.vo.list.AdminNotificationVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface AdminNotificationMapper extends BaseMapperX<AdminNotificationPO> {
    List<AdminNotificationVO> selectMyNotifications(@Param("adminId") Long adminId,
                                                    @Param("permList") List<String> permList,
                                                    @Param("onlyUnread") Boolean onlyUnread,
                                                    @Param("limit") Integer limit);

    int markRead(@Param("notificationId") Long notificationId,
                 @Param("adminId") Long adminId,
                 @Param("permList") List<String> permList);

    int markAllRead(@Param("adminId") Long adminId,
                    @Param("permList") List<String> permList);

    int countUnreadByFingerprint(@Param("eventType") String eventType,
                                 @Param("relatedType") String relatedType,
                                 @Param("relatedId") String relatedId,
                                 @Param("targetAdminId") Long targetAdminId);
}
