package com.weizi.common.domain.dto.pageParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class CategoryPageParam implements Serializable {

    private String categoryType;

    private String name;

    private Integer pageNum = 1;

    private Integer pageSize = 200;
}
