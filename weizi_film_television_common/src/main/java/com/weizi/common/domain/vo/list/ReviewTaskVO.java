package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class ReviewTaskVO implements Serializable {
    private Long reviewId;
    private String targetType;
    private Long targetId;
    private Long submitterAdminId;
    /** 提交人账号（联表 admin 查询，便于界面直接展示） */
    private String submitterName;
    private String status;
    private String submitRemark;
    private String reviewScope;
    private Long reviewerAdminId;
    /** 审核人账号 */
    private String reviewerName;
    private LocalDateTime reviewTime;
    private String reviewRemark;
    private Integer remindCount;
    private LocalDateTime lastRemindTime;
    private LocalDateTime createTime;
}
