package com.weizi.common.domain.dto.pageParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class SeriesEpisodePageParamDTO implements Serializable {
    private Long contentId;
    private Long seasonId;
    private String publishStatus;
    private Long pageNum = 1L;
    private Long pageSize = 10L;
}

