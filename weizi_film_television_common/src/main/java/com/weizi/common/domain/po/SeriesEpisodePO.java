package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("series_episode")
public class SeriesEpisodePO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long episodeId;
    private Long contentId;
    private Long seasonId;
    private Integer episodeNo;
    private Integer sortOrder;
    private String episodeTitle;
    private String episodeDesc;
    private Integer durationSeconds;
    private String publishStatus;
    private String latestReviewStatus;
    private Boolean isVipOnly;
    private Integer trialSeconds;
    private String maxSourceResolution;
    private String remark;
    private LocalDate firstAirDate;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    /** 非持久化：关联的 movie_md5 视频列表，来自 content_media 表 */
    @TableField(exist = false)
    private java.util.List<String> uploadedMovieMd5List;
}
