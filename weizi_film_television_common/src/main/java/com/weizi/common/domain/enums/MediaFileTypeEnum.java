package com.weizi.common.domain.enums;

import java.util.Locale;

public enum MediaFileTypeEnum {
    MP4("mp4", true),
    MKV("mkv", true),
    SRT("srt", false),
    ASS("ass", false),
    VTT("vtt", false),
    UNKNOWN("", false);

    private final String ext;
    private final boolean video;

    MediaFileTypeEnum(String ext, boolean video) {
        this.ext = ext;
        this.video = video;
    }

    public boolean isVideo() {
        return video;
    }

    public boolean isSubtitle() {
        return this == SRT || this == ASS || this == VTT;
    }

    public String getExt() {
        return ext;
    }

    public static MediaFileTypeEnum from(String value) {
        if (value == null) {
            return UNKNOWN;
        }
        String v = value.toLowerCase(Locale.ROOT);
        for (MediaFileTypeEnum item : values()) {
            if (item.ext.equals(v)) {
                return item;
            }
        }
        return UNKNOWN;
    }
}
