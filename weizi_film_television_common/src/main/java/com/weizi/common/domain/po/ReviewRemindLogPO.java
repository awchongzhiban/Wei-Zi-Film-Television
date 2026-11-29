package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("review_remind_log")
public class ReviewRemindLogPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long remindId;
    private Long reviewId;
    private Long fromAdminId;
    private Long toAdminId;
    private String remindRemark;
    private LocalDateTime createTime;
}

