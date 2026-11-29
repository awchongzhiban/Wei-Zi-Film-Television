package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

/**
 * 演员/导演保存参数。actorId 非空表示更新，否则按 sourceId(豆瓣) 或 name(人工) 幂等 upsert。
 */
@Data
public class ActorParam implements Serializable {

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
}
