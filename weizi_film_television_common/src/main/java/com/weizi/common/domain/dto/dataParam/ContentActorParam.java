package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

/**
 * 内容-演员关联参数。
 */
@Data
public class ContentActorParam implements Serializable {

    private Long contentId;

    private Long actorId;

    private String roleType;

    private String characterName;

    private Integer sort;
}
