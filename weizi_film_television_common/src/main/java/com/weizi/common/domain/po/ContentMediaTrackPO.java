package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("content_media_track")
public class ContentMediaTrackPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long trackId;
    private Long contentId;
    private Long episodeId;
    private String movieMd5;
    private String trackType;
    private String sourceType;
    private Integer trackIndex;
    private Long languageId;
    private String languageCode;
    private String trackLabel;
    private String originalName;
    private String customName;
    private Boolean isDefault;
    private Integer sort;
    private String fileName;
    private String fileUrl;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
