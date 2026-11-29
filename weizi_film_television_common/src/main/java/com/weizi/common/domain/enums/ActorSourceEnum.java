package com.weizi.common.domain.enums;

import lombok.Getter;

/**
 * 演员数据来源。DOUBAN 表示由 Python 抓取豆瓣写入；MANUAL 表示后台手工录入。
 */
@Getter
public enum ActorSourceEnum {

    DOUBAN("DOUBAN", "豆瓣"),
    MANUAL("MANUAL", "人工");

    private final String code;
    private final String label;

    ActorSourceEnum(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public static boolean isValid(String code) {
        if (code == null) {
            return false;
        }
        for (ActorSourceEnum e : values()) {
            if (e.code.equals(code)) {
                return true;
            }
        }
        return false;
    }
}
