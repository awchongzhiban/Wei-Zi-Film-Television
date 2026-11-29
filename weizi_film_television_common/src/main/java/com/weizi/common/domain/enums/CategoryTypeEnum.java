package com.weizi.common.domain.enums;

import lombok.Getter;

/**
 * 分类类型：类型 / 标签 / 主题。
 */
@Getter
public enum CategoryTypeEnum {

    GENRE("GENRE", "类型"),
    TAG("TAG", "标签"),
    THEME("THEME", "主题");

    private final String code;
    private final String label;

    CategoryTypeEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public static boolean isValid(String code) {
        if (code == null) {
            return false;
        }
        for (CategoryTypeEnum e : values()) {
            if (e.code.equals(code)) {
                return true;
            }
        }
        return false;
    }
}
