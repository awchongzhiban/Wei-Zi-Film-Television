package com.weizi.common.domain.enums;

import cn.hutool.core.util.StrUtil;

public enum ContentAssetTypeEnum {
    MAIN_POSTER,
    TRAILER,
    GALLERY;

    public static ContentAssetTypeEnum from(String value) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        try {
            return ContentAssetTypeEnum.valueOf(value.trim().toUpperCase());
        } catch (Exception ignore) {
            return null;
        }
    }
}
