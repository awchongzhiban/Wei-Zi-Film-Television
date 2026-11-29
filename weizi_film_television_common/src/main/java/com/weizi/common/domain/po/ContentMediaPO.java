package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 内容媒体资源绑定表：把 movie 表的视频/预告资源与内容（整部）或剧集（单集）解耦关联。
 * 替代原先把 movie_md5 以逗号拼接塞进 remark 字段的反模式。
 */
@Data
@TableName("content_media")
public class ContentMediaPO implements Serializable {
    public static final String OWNER_CONTENT = "CONTENT";
    public static final String OWNER_EPISODE = "EPISODE";
    public static final String ROLE_VIDEO = "VIDEO";
    public static final String ROLE_TRAILER = "TRAILER";
    public static final String STATUS_ENABLED = "ENABLED";
    public static final String STATUS_DISABLED = "DISABLED";

    @TableId(type = IdType.AUTO)
    private Long contentMediaId;
    private String ownerType;
    private Long ownerId;
    private String movieMd5;
    private String assetRole;
    private Integer sortOrder;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
