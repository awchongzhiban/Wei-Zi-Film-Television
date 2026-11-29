package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 内容-分类关联表。一条内容可归属多个分类（如同时是“动作”类型与“复仇”主题）。
 */
@Data
@TableName("content_category")
public class ContentCategoryPO implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long contentId;

    private Long categoryId;

    private Integer sort;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
