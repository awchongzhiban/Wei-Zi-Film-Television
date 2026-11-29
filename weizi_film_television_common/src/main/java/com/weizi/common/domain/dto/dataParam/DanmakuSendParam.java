package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

/**
 * 发送弹幕参数。
 * 字段语义对齐 B 站弹幕标准。
 */
@Data
public class DanmakuSendParam implements Serializable {

    /** 关联内容ID（content 表）；老影片可用 movieMd5 代替 */
    private Long contentId;

    /** 关联剧集ID；电影不传 */
    private Long episodeId;

    /** 兼容老影片表：影片 MD5（contentId 为空时必填） */
    private String movieMd5;

    /** 弹幕内容，最长 255 */
    private String content;

    /** 出现在视频中的时间点（毫秒） */
    private Integer videoTime;

    /** 弹幕模式：1滚动 2底部 3顶部 4逆向；默认 1 */
    private Integer mode;

    /** 字号：18/25/36；默认 25 */
    private Integer fontSize;

    /** 颜色（十进制 RGB）；默认 16777215 白色 */
    private Integer color;

    /** 弹幕池：0普通 1字幕 2特殊；默认 0 */
    private Integer pool;
}
