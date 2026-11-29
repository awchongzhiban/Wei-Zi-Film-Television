package com.weizi.common.domain.po;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.io.Serializable;
import java.time.LocalDateTime;
import lombok.Data;

/**
 * 分类表（类型/标签/主题），支持层级（parent_id）。
 * 例如：类型(GENRE) 动作/喜剧；标签(TAG) 治愈/科幻；主题(THEME) 复仇/成长。
 */
@Data
@TableName("category")
public class CategoryPO implements Serializable {

    @TableId(type = IdType.AUTO)
    private Long categoryId;

    private Long parentId;

    private String categoryType;

    private String name;

    private String nameEn;

    private Integer sort;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
