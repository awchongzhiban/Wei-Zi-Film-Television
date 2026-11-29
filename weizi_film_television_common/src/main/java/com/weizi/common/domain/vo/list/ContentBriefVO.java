package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;

/**
 * 内容简要信息，用于“某演员的作品”/“某分类下的内容”等列表展示。
 */
@Data
public class ContentBriefVO implements Serializable {

    private Long contentId;

    private String title;

    private String contentType;

    private Integer releaseYear;

    private String mainPosterUrl;

    /** 该内容下此人的身份（DIRECTOR/ACTOR/...），便于“演员作品”区分导演/演员 */
    private String roleType;

    private String characterName;
}
