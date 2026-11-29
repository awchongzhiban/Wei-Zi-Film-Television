package com.weizi.common.domain.dto.dataParam;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

@Data
public class CommentSendParam implements Serializable {

    @NotBlank(message = "movieMd5不能为空")
    private String movieMd5;

    private Long contentId;

    private Long episodeId;

    /** 回复的父评论 ID，一级评论不传 */
    private Long parentId;

    @NotBlank(message = "评论内容不能为空")
    @Size(max = 1000, message = "评论不能超过1000字")
    private String content;
}
