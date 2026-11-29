package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("play_session")
public class PlaySessionPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long sessionId;
    private String sessionToken;
    private String targetType;
    private Long targetId;
    private Long userId;
    private String userType;
    private Integer grantedTrialSeconds;
    private LocalDateTime startTime;
    private LocalDateTime expireTime;
    private String clientIp;
    private String userAgent;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

