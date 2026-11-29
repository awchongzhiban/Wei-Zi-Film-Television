package com.weizi.common.domain.enums;

import lombok.Getter;

/**
 * 内容-演员关联中的身份类型。
 */
@Getter
public enum ContentActorRoleEnum {

    DIRECTOR("DIRECTOR", "导演"),
    ACTOR("ACTOR", "演员"),
    WRITER("WRITER", "编剧"),
    PRODUCER("PRODUCER", "制片");

    private final String code;
    private final String label;

    ContentActorRoleEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public static boolean isValid(String code) {
        if (code == null) {
            return false;
        }
        for (ContentActorRoleEnum e : values()) {
            if (e.code.equals(code)) {
                return true;
            }
        }
        return false;
    }
}
