package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;

@Data
public class ActorVO implements Serializable {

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

    /** 该演员参与的作品数量，便于后台列表展示 */
    private Long contentCount;

    /** 在某一内容下的身份（DIRECTOR/ACTOR/...），用于“内容-演员”列表 */
    private String roleType;

    /** 在该内容中饰演的角色名 */
    private String characterName;
}
