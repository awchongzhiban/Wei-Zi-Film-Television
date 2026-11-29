package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class EpisodeSortItemParam implements Serializable {
    private Long episodeId;
    private Integer sortOrder;
}

