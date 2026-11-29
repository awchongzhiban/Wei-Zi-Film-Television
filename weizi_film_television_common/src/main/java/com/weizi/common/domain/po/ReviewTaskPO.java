package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("review_task")
public class ReviewTaskPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long reviewId;
    private String targetType;
    private Long targetId;
    private Long submitterAdminId;
    private String submitRemark;
    private String reviewScope;
    private String status;
    private Long reviewerAdminId;
    private LocalDateTime reviewTime;
    private String reviewRemark;
    private Integer remindCount;
    private LocalDateTime lastRemindTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
