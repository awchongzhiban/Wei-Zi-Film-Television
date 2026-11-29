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
@TableName("content")
public class ContentPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long contentId;
    private String contentType;
    private String title;
    private String titleCn;
    private String titleEn;
    private String titleAlias;
    private String originalTitle;
    private String subTitle;
    private String description;
    private Integer releaseYear;
    private LocalDate releaseDate;
    private String region;
    private String language;
    private Integer durationSeconds;
    private Long coverAssetId;
    private Long trailerAssetId;
    private String doubanId;
    private String imdbId;
    private String tmdbId;
    private String sourceType;
    private String sourceRef;
    private String publishStatus;
    private String latestReviewStatus;
    private Boolean isVipOnly;
    private Integer trialSeconds;
    private String maxSourceResolution;
    private String mainPosterUrl;
    private String trailerUrl;
    private String posterGalleryJson;
    private java.time.LocalDateTime expectedOnlineTime;
    private Integer expectedEpisodeCount;
    private Boolean completed;
    private String remark;
    private Long uploaderAdminId;
    private Long creatorAdminId;
    private Long updaterAdminId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Boolean deleteFlag;

    /** 非持久化：关联的 movie_md5 视频列表，来自 content_media 表 */
    @TableField(exist = false)
    private java.util.List<String> uploadedMovieMd5List;
}
