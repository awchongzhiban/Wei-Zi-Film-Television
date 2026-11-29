package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 内容维度批量设置关联：一次性替换某内容下的全部演员与分类。
 * 适合 Python 抓取豆瓣详情后整体写入（directors + cast + genres）。
 */
@Data
public class ContentRelationParam implements Serializable {

    private Long contentId;

    private List<ContentActorParam> actors;

    private List<Long> categoryIds;
}
