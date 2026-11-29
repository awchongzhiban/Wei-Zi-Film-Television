package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 观看历史。
 * 唯一键 uk_user_movie 保证同一用户同一影片只保留一条记录，
 * 每次上报只更新观看进度与最后观看时间，用于"继续观看"。
 */
@Data
@TableName("watch_history")
public class WatchHistoryPO {

    @TableId(value = "history_id", type = IdType.AUTO)
    private Long historyId;

    private Long userId;

    private String movieMd5;

    private Long contentId;

    private Long episodeId;

    /** 已观看秒数 */
    private Integer progressSeconds;

    /** 影片总时长（秒），缺失时前端按 0 处理 */
    private Integer durationSeconds;

    private LocalDateTime lastWatchTime;

    private LocalDateTime createTime;
}
