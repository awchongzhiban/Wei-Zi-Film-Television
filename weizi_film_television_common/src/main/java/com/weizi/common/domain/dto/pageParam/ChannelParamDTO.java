package com.weizi.common.domain.dto.pageParam;

import com.weizi.common.request.PageParam;
import lombok.Data;

@Data
public class ChannelParamDTO extends PageParam {
    private Long channelId;

    /**
     * 类型筛选（对应 genre.genre_id）。为空表示不限类型。
     */
    private Long genreId;

    /**
     * 排序方式（白名单，后端会校验）：
     * <ul>
     *   <li>{@code latest}（默认）— 最近更新</li>
     *   <li>{@code rating} — 评分从高到低</li>
     *   <li>{@code oldest} — 最早添加</li>
     * </ul>
     * 注意：不要直接把这个值拼进 SQL，Mapper 里用 {@code <choose>} 白名单映射，
     * 避免 ORDER BY 注入。
     */
    private String orderBy;
}
