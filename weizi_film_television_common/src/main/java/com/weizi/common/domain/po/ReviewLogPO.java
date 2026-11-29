package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("review_log")
public class ReviewLogPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long logId;
    private Long reviewId;
    private String action;
    private Long operatorAdminId;
    private String actionRemark;
    private LocalDateTime createTime;
}

