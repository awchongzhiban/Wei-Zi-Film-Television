package com.weizi.common.domain.dto.dataParam;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class MovieParam implements Serializable {
    private Long movieId;       // 影片ID
    private String movieName;   // 影片名称
    private String movieMd5;    // 影片md5
    private Boolean status;     // 影片状态
    private Long channelId;     // 频道ID
    private String mainPoster;      // 主海报
    private String poster;      // 海报
    private String mediaType;      // 媒体类型：MOVIE/TV
    private String relativePath;   // 相对媒体根目录路径，如 movie/xxx.mkv
    private Integer seasonNo;      // 季号，电影为空
    private Integer episodeNo;    // 集号，电影为空
    private String jellyfinItemId; // Jellyfin ItemId，可为空
    private List<Long> genreIdList;   // 影片类型ID列表
    private List<String> genreNameList; // 影片类型名称列表

    // ===== 以下为内容级扩展字段（从 ContentPO 关联查询填充） =====
    private String description;        // 简介
    private String images;             // 副海报/剧照 JSON 数组（posterGalleryJson）
    private String trailerUrl;         // 预告片视频 URL
    private Boolean isVip;             // 是否 VIP 专享
    private String fileType;           // 文件格式 (mkv/mp4 等)
    private Long fileSize;             // 文件大小（字节）
    private String maxSourceResolution;// 源片最大分辨率
    private java.math.BigDecimal ratingScore; // 用户评分平均分(0~10)，无评分时为0
    private Integer ratingCount;       // 评分人数，无评分时为0
}
