package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 内容-演员/导演关联表。一条内容可关联多名演员/导演，role_type 区分其在作品中的身份。
 */
@Data
@TableName("content_actor")
public class ContentActorPO implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long contentId;

    private Long actorId;

    private String roleType;

    private String characterName;

    private Integer sort;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
