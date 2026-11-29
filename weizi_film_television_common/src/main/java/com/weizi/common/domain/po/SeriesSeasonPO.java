package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("series_season")
public class SeriesSeasonPO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long seasonId;
    private Long contentId;
    private Integer seasonNo;
    private String seasonTitle;
    private String seasonDesc;
    private Integer releaseYear;
    private Integer expectedEpisodes;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}

