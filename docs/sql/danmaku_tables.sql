-- =============================================
-- 弹幕系统建表脚本
-- 兼容 MariaDB / MySQL 5.7+
-- 字段设计对齐 B 站弹幕标准，便于导入导出
-- =============================================

-- 弹幕主表
CREATE TABLE IF NOT EXISTS `danmaku` (
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `content_id`   BIGINT       NULL     COMMENT '关联内容ID(content表)，老影片为空',
    `episode_id`   BIGINT       NULL     COMMENT '关联剧集ID(series_episode表)，电影为空',
    `movie_md5`    VARCHAR(64)  NULL     COMMENT '兼容老影片表：影片MD5(content_id为空时使用)',
    `user_id`      BIGINT       NULL     COMMENT '发送用户ID，游客/导入可为null',
    `mid_hash`     VARCHAR(64)  NULL     COMMENT '发送者标识(B站midHash)，用于屏蔽与去重',
    `content`      VARCHAR(255) NOT NULL COMMENT '弹幕内容',
    `video_time`   INT          NOT NULL DEFAULT 0 COMMENT '出现在视频中的时间点(毫秒)，B站progress',
    `mode`         TINYINT      NOT NULL DEFAULT 1 COMMENT '模式：1滚动 2底部 3顶部 4逆向 5定位(B站mode)',
    `font_size`    TINYINT      NOT NULL DEFAULT 25 COMMENT '字号：18小 25标准 36大(B站fontsize)',
    `color`        INT          NOT NULL DEFAULT 16777215 COMMENT '颜色十进制RGB(B站color)',
    `pool`         TINYINT      NOT NULL DEFAULT 0 COMMENT '弹幕池：0普通 1字幕 2特殊(B站pool)',
    `weight`       INT          NOT NULL DEFAULT 10 COMMENT '权重/屏蔽等级，越大越不易被屏蔽(B站weight)',
    `attr`         INT          NOT NULL DEFAULT 0 COMMENT '属性位掩码(B站attr)，高级弹幕扩展',
    `like_count`   INT          NOT NULL DEFAULT 0 COMMENT '点赞数',
    `status`       TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0正常 1待审核 2已屏蔽 3已删除',
    `source`       VARCHAR(32)  NOT NULL DEFAULT 'USER' COMMENT '来源：USER/BILIBILI_XML/BILIBILI_JSON/ADMIN',
    `external_id`  VARCHAR(64)  NULL     COMMENT 'B站原始弹幕ID，导入时保留便于溯源去重',
    `create_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    -- 核心查询：按内容+剧集+时间轴拉取弹幕
    KEY `idx_target_time` (`content_id`, `episode_id`, `video_time`),
    -- 老影片兼容维度
    KEY `idx_md5_time` (`movie_md5`, `video_time`),
    KEY `idx_status` (`status`),
    KEY `idx_user` (`user_id`),
    KEY `idx_external` (`external_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='弹幕表';

-- 弹幕点赞记录表（防重复点赞，支持取消）
CREATE TABLE IF NOT EXISTS `danmaku_like` (
    `id`          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '主键',
    `danmaku_id`  BIGINT   NOT NULL COMMENT '弹幕ID',
    `user_id`     BIGINT   NOT NULL COMMENT '点赞用户ID',
    `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_danmaku_user` (`danmaku_id`, `user_id`),
    KEY `idx_user` (`user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='弹幕点赞记录表';

-- 弹幕屏蔽词表（管理端维护，发送时校验）
CREATE TABLE IF NOT EXISTS `danmaku_block_word` (
    `id`          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `word`        VARCHAR(64) NOT NULL COMMENT '屏蔽词',
    `level`       TINYINT     NOT NULL DEFAULT 1 COMMENT '处理方式：1禁止发送 2替换为*** 3进审核',
    `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_word` (`word`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='弹幕屏蔽词表';
