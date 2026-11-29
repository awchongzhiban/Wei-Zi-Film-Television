package com.weizi.common.domain.vo.list;

import lombok.Data;

@Data
public class MediaStreamInfoVO {
    private Integer streamIndex;
    private String trackType;
    private String languageCode;
    private String trackLabel;
    private String codecName;
}

