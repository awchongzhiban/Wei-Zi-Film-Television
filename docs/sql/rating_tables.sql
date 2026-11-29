-- =============================================
-- 评分体系
-- 设计：影片维度存聚合结果（平均分 + 评分人数），明细存在 user_rating。
--      无评分时 rating_score / rating_count 均为 0，前端据此显示"暂无评分"。
--      后续接入用户评分后，写入明细的同时回写聚合字段，前端即可显示"8.5分 · 1234人评"。
-- =============================================

-- 1) 影片表增加评分聚合字段（默认 0）
ALTER TABLE `movie`
    ADD COLUMN `rating_score` DECIMAL(3, 1) NOT NULL DEFAULT 0.0 COMMENT '用户评分平均分(0~10)，无评分时为0' AFTER `is_vip`,
    ADD COLUMN `rating_count` INT NOT NULL DEFAULT 0 COMMENT '评分人数' AFTER `rating_score`;

-- 2) 用户评分明细表
CREATE TABLE IF NOT EXISTS `user_rating` (
    `rating_id`   BIGINT      NOT NULL AUTO_INCREMENT,
    `movie_md5`   VARCHAR(50) NOT NULL COMMENT '影片MD5',
    `content_id`  BIGINT      NULL COMMENT '内容ID(新内容体系，可空)',
    `episode_id`  BIGINT      NULL COMMENT '剧集ID(剧集评分，可空)',
    `mid_hash`    VARCHAR(64) NOT NULL COMMENT '评分者标识(与弹幕 midHash 同体系)',
    `user_id`     BIGINT      NULL COMMENT '用户ID(真实用户体系上线后回填)',
    `score`       TINYINT     NOT NULL COMMENT '评分(1~10)',
    `create_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `update_time` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`rating_id`),
    -- 同一用户对同一影片只保留一条评分，重复提交视为修改
    UNIQUE KEY `uk_user_target` (`mid_hash`, `movie_md5`),
    KEY `idx_movie` (`movie_md5`),
    KEY `idx_content` (`content_id`, `episode_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='用户评分表';
