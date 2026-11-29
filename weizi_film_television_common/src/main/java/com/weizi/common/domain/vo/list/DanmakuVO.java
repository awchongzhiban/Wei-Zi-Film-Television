package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;

/**
 * 弹幕返回对象。
 * <p>
 * 字段命名对齐 B 站弹幕 JSON 格式，便于前端播放器/第三方工具直接对接：
 * <pre>
 * B站: { id, progress, mode, fontsize, color, midHash, content, ctime, pool, weight, idStr }
 * </pre>
 */
@Data
public class DanmakuVO implements Serializable {

    /** 弹幕ID */
    private Long id;

    /** 弹幕ID 字符串形式（B站 idStr，前端大数安全） */
    private String idStr;

    /** 出现在视频中的时间点（毫秒）—— B站 progress */
    private Integer progress;

    /** 弹幕模式：1滚动 2底部 3顶部 4逆向 —— B站 mode */
    private Integer mode;

    /** 字号 —— B站 fontsize */
    private Integer fontsize;

    /** 颜色（十进制 RGB） —— B站 color */
    private Integer color;

    /** 发送者标识 —— B站 midHash */
    private String midHash;

    /** 弹幕内容 */
    private String content;

    /** 发送时间戳（秒） —— B站 ctime */
    private Long ctime;

    /** 弹幕池 —— B站 pool */
    private Integer pool;

    /** 权重 —— B站 weight */
    private Integer weight;

    /** 属性位 —— B站 attr */
    private Integer attr;

    /** 点赞数 */
    private Integer likeCount;

    /** 当前用户是否已点赞（未登录为 false） */
    private Boolean liked;

    /** 是否为当前用户自己发送（用于前端高亮/撤回） */
    private Boolean self;
}
