package com.weizi.common.domain.dto.pageParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class ContentPageParamDTO implements Serializable {
    private String contentType;
    private String title;
    private String publishStatus;
    private Long pageNum = 1L;
    private Long pageSize = 10L;
}

