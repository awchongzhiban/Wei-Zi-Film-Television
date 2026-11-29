package com.weizi.common.domain.dto.dataParam;

import lombok.Data;

import java.io.Serializable;

/**
 * 弹幕查询参数。
 * 播放端按内容维度一次拉取全部弹幕（弹幕量级可控，且前端需按时间轴随机访问）。
 */
@Data
public class DanmakuQueryParam implements Serializable {

    /** 关联内容ID */
    private Long contentId;

    /** 关联剧集ID */
    private Long episodeId;

    /** 兼容老影片：影片 MD5 */
    private String movieMd5;

    /** 最大返回条数，默认 8000（B站同款上限） */
    private Integer limit;
}
