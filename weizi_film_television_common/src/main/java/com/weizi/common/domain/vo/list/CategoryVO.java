package com.weizi.common.domain.vo.list;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
public class CategoryVO implements Serializable {

    private Long categoryId;

    private Long parentId;

    private String categoryType;

    private String name;

    private String nameEn;

    private Integer sort;

    private List<CategoryVO> children;
}
