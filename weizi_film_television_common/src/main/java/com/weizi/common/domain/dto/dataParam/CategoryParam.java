package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

/**
 * 分类保存参数。categoryId 非空表示更新，否则按 parentId+name 幂等 upsert。
 */
@Data
public class CategoryParam implements Serializable {

    private Long categoryId;

    private Long parentId;

    private String categoryType;

    private String name;

    private String nameEn;

    private Integer sort;
}
