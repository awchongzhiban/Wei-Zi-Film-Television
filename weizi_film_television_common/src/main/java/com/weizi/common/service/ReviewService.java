package com.weizi.common.service;

import com.weizi.common.domain.dto.dataParam.ReviewActionParam;
import com.weizi.common.domain.dto.dataParam.ReviewBatchActionParam;
import com.weizi.common.domain.dto.dataParam.ReviewBatchSubmitParam;
import com.weizi.common.domain.dto.dataParam.ReviewRemindParam;
import com.weizi.common.domain.dto.dataParam.ReviewSubmitParam;
import com.weizi.common.domain.vo.list.ReviewTaskVO;
import com.weizi.common.response.WeiZiPageResult;
import com.weizi.common.response.WeiZiResult;

import java.time.LocalDateTime;

public interface ReviewService {
    WeiZiResult submitReview(ReviewSubmitParam param);

    WeiZiResult submitReviewBatch(ReviewBatchSubmitParam param);

    WeiZiResult approveReview(ReviewActionParam param);

    WeiZiResult approveReviewBatch(ReviewBatchActionParam param);

    WeiZiResult rejectReview(ReviewActionParam param);

    WeiZiResult rejectReviewBatch(ReviewBatchActionParam param);

    WeiZiResult remindReview(ReviewRemindParam param);

    WeiZiPageResult<ReviewTaskVO> pagePending(String targetType, Long pageNum, Long pageSize);

    WeiZiResult detail(Long reviewId);

    /**
     * 分页查询审核历史（含已通过/已驳回），支持按目标类型、状态、关键字、提交时间范围筛选。
     */
    WeiZiPageResult<ReviewTaskVO> pageHistory(String targetType, String status, String keyword,
                                              LocalDateTime startTime, LocalDateTime endTime,
                                              Long pageNum, Long pageSize);

    /**
     * 审核统计：各状态数量、今日新增/处理、平均处理时长与平均催审次数。
     */
    WeiZiResult statistics(String targetType);
}
