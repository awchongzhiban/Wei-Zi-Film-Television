package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 弹幕表。
 * <p>
 * 字段设计对齐 B 站弹幕标准，便于直接导入/导出 B 站格式（XML 的 d@p 属性与 JSON 字段）：
 * <pre>
 * B站 XML:  &lt;d p="时间(秒),模式,字号,颜色,发送时间戳,弹幕池,用户hash,数据库ID"&gt;内容&lt;/d&gt;
 * B站 JSON: { id, progress(毫秒), mode, fontsize, color, midHash, content, ctime, pool, weight, idStr }
 * </pre>
 * <p>
 * 内容关联采用「内容 + 剧集」双维度：
 * - 电影：contentId 有值，episodeId 为空
 * - 剧集：contentId + episodeId 均有值（同一部剧不同集弹幕互相隔离）
 * - 老影片（movie 表）：contentId 为空，movieMd5 有值（兼容历史数据）
 */
@Data
@TableName("danmaku")
public class DanmakuPO implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联内容ID（content 表），老影片可为空 */
    private Long contentId;

    /** 关联剧集ID（series_episode 表），电影为空 */
    private Long episodeId;

    /** 兼容老影片表：影片 MD5（contentId 为空时用它定位） */
    private String movieMd5;

    /** 发送用户ID；游客/导入弹幕可为 null */
    private Long userId;

    /** 发送者标识（B站 midHash；本站存用户ID哈希，用于屏蔽与去重） */
    private String midHash;

    /** 弹幕内容，最长 255 */
    private String content;

    /** 出现在视频中的时间点（毫秒）—— B站 progress */
    private Integer videoTime;

    /** 弹幕模式：1=滚动(右→左) 2=底部固定 3=顶部固定 4=逆向(左→右) 5=定位 —— B站 mode */
    private Integer mode;

    /** 字号：18=小 25=标准 36=大 —— B站 fontsize */
    private Integer fontSize;

    /** 颜色（十进制 RGB，如 16777215 = 白色）—— B站 color */
    private Integer color;

    /** 弹幕池：0=普通 1=字幕 2=特殊 —— B站 pool */
    private Integer pool;

    /** 权重/屏蔽等级，越大越不易被智能屏蔽 —— B站 weight */
    private Integer weight;

    /** 属性位掩码（B站 attr；本站暂保留，用于高级弹幕扩展） */
    private Integer attr;

    /** 点赞数 */
    private Integer likeCount;

    /** 状态：0=正常 1=待审核 2=已屏蔽 3=已删除 */
    private Integer status;

    /** 来源：USER=用户发送 BILIBILI_XML=B站XML导入 BILIBILI_JSON=B站JSON导入 ADMIN=管理员添加 */
    private String source;

    /** B站原始弹幕ID（导入时保留，便于溯源/去重） */
    private String externalId;

    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
