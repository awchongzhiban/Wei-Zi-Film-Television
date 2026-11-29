package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.Date;

@Data
@TableName("movie")
public class MoviePO implements Serializable {
    @TableId(type = IdType.AUTO)
    private Long movieId;         // 影片ID
    private String movieName;      // 影片名称
    private String fileType;       // 文件类型
    private String fileSize;       // 文件大小
    private Boolean isMerge;       // 是否已合并
    private Boolean isPlayer;      // 是否可播放
    private Boolean isVip;         // 是否VIP专享：1-VIP专享，0-免费（为后续会员体系预留）
    private String mediaType;      // 媒体类型：MOVIE/TV
    private String relativePath;   // 相对媒体根目录路径，如 movie/xxx.mkv
    private Integer seasonNo;      // 季号，电影为空
    private Integer episodeNo;    // 集号，电影为空
    private String jellyfinItemId; // Jellyfin ItemId，后续同步时回填
    private java.math.BigDecimal ratingScore; // 用户评分平均分(0~10)，无评分时为0
    private Integer ratingCount;   // 评分人数，无评分时为0
    private Boolean status;     // 状态        \
    private String mainPoster;      // 主海报
    private String poster;      // 海报
    private String movieMd5;       // 影片MD5
    private Long adminId;          // 管理员ID
    @TableField(exist = false)
    private int movieShardTotal; // 影片碎片总数（仅上传流程内存/缓存使用，不落库）
    @TableField(fill = FieldFill.INSERT)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime createTime;
    @TableField(fill = FieldFill.INSERT_UPDATE)
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime updateTime;
}
