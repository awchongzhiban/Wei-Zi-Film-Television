package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

/**
 * 内容-分类关联参数。
 */
@Data
public class ContentCategoryParam implements Serializable {

    private Long contentId;

    private Long categoryId;

    private Integer sort;
}
