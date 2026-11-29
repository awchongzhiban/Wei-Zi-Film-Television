package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("play_policy")
public class PlayPolicyPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long policyId;
    private String targetType;
    private Long targetId;
    private Boolean guestTrialEnabled;
    private Integer guestTrialSeconds;
    private Boolean loginRequired;
    private Boolean vipRequired;
    private String allowQualityMaxGuest;
    private String allowQualityMaxUser;
    private String allowQualityMaxVip;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

