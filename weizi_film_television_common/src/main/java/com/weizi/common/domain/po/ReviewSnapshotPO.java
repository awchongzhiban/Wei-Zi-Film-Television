package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("review_snapshot")
public class ReviewSnapshotPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long snapshotId;
    private Long reviewId;
    private String snapshotPhase;
    private String targetType;
    private Long targetId;
    private String snapshotData;
    private Long operatorAdminId;
    private LocalDateTime createTime;
}

