package com.weizi.common.domain.dto.pageParam;

import lombok.Data;

import java.io.Serializable;

@Data
public class ActorPageParam implements Serializable {

    private String name;

    private String sourceType;

    /**
     * 按在作品中的身份筛选：DIRECTOR / ACTOR / WRITER / PRODUCER。
     * 留空表示不限身份。
     */
    private String roleType;

    /**
     * 排序方式：
     * - sort（默认）：后台配置权重
     * - contentCount：按参与作品数降序（热门人物）
     * - name：按姓名升序
     */
    private String orderBy;

    private Integer pageNum = 1;

    private Integer pageSize = 20;
}
