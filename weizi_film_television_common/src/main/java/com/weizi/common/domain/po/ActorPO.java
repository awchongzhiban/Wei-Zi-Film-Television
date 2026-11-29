package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 演员/导演表。导演也存于此表，通过 content_actor.role_type 区分其在作品中的身份。
 * source_type=DOUBAN 时 source_id 为豆瓣 ID，便于 Python 抓取后幂等 upsert。
 */
@Data
@TableName("actor")
public class ActorPO implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long actorId;

    private String sourceType;

    private String sourceId;

    private String name;

    private String nameEn;

    private String nameAlias;

    private String gender;

    private String birthday;

    private String birthplace;

    private String biography;

    private String avatarUrl;

    private Integer sort;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
