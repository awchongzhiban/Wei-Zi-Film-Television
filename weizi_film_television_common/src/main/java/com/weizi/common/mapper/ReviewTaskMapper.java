package com.weizi.common.mapper;

import com.weizi.common.domain.po.ReviewTaskPO;
import com.weizi.common.domain.vo.list.ReviewTaskVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ReviewTaskMapper extends BaseMapperX<ReviewTaskPO> {
    int countPending(@Param("targetType") String targetType);

    List<ReviewTaskVO> selectPendingPage(@Param("targetType") String targetType,
                                         @Param("pageNum") Long pageNum,
                                         @Param("pageSize") Long pageSize);

    ReviewTaskPO selectPendingByTarget(@Param("targetType") String targetType,
                                       @Param("targetId") Long targetId);

    List<Long> selectReviewIdsByTarget(@Param("targetType") String targetType,
                                       @Param("targetIdList") List<Long> targetIdList);

    int deleteByTargetIds(@Param("targetType") String targetType,
                          @Param("targetIdList") List<Long> targetIdList);

    List<ReviewTaskPO> selectPendingByIds(@Param("reviewIdList") List<Long> reviewIdList);

    int increaseRemind(@Param("reviewId") Long reviewId,
                       @Param("lastRemindTime") java.time.LocalDateTime lastRemindTime);

    // ==================== 审核历史 ====================

    /** 按条件统计审核历史总数（status 为空表示全部） */
    int countHistory(@Param("targetType") String targetType,
                     @Param("status") String status,
                     @Param("keyword") String keyword,
                     @Param("startTime") java.time.LocalDateTime startTime,
                     @Param("endTime") java.time.LocalDateTime endTime);

    /** 按条件分页查询审核历史（含提交人/审核人账号，便于界面直接展示） */
    List<ReviewTaskVO> selectHistoryPage(@Param("targetType") String targetType,
                                         @Param("status") String status,
                                         @Param("keyword") String keyword,
                                         @Param("startTime") java.time.LocalDateTime startTime,
                                         @Param("endTime") java.time.LocalDateTime endTime,
                                         @Param("offset") Long offset,
                                         @Param("pageSize") Long pageSize);

    // ==================== 审核统计 ====================

    /** 各状态审核任务数量 */
    List<java.util.Map<String, Object>> countByStatus(@Param("targetType") String targetType);

    /** 今日新增 / 今日处理数量 */
    java.util.Map<String, Object> countToday(@Param("targetType") String targetType);

    /** 已完成审核（APPROVED/REJECTED）的平均处理时长（小时）与平均催审次数 */
    java.util.Map<String, Object> statEfficiency(@Param("targetType") String targetType);
}
