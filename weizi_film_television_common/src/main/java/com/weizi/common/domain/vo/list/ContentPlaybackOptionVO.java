package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

@Data
public class ContentPlaybackOptionVO implements Serializable {
    private Long contentId;
    private Long episodeId;
    private Boolean playable;
    private String reason;
    private List<String> movieMd5List = new ArrayList<>();
    private List<ContentMediaTrackVO> audioTracks = new ArrayList<>();
    private List<ContentMediaTrackVO> subtitleTracks = new ArrayList<>();

    // 继承裁决后的有效播放策略（剧集缺省会继承整部内容）
    private String playbackType;
    private String contentType;
    private String contentTitle;
    private String episodeTitle;
    private Integer episodeNo;
    private String sourceType;
    private Boolean isVipOnly;
    private Integer trialSeconds;
    private String maxSourceResolution;
}

