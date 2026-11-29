package com.weizi.common.domain.dto.dataParam;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class FileInfoParam {
    @NotNull(message = "文件名不能为空")
    private String fileName;
    @NotNull(message = "文件类型不能为空")
    private String fileType;
    @NotNull(message = "文件大小不能为空")
    private String fileSize;
    @NotNull(message = "影片MD5不能为空")
    private String movieMd5;
    @NotNull(message = "影片切片总数不能为空")
    private int movieShardTotal;
    private String audioTrackKeyword;
    private Long subtitleLanguageId;
    private String mediaType;      // 媒体类型：MOVIE/TV，不传默认 MOVIE
    private String relativePath;   // 相对媒体根目录路径，如 movie/xxx.mkv
    private Integer seasonNo;      // 季号，电影为空
    private Integer episodeNo;    // 集号，电影为空
    private String jellyfinItemId; // Jellyfin ItemId，可为空，后续同步时回填
}
