-- =============================================
-- 本地媒体路径改造：movie 表新增本地媒体元数据字段
-- 目标：上传/入库后直接记录本地相对路径，供后续 Jellyfin 按需转码使用。
-- =============================================

ALTER TABLE `movie`
    ADD COLUMN IF NOT EXISTS `media_type` VARCHAR(16) NOT NULL DEFAULT 'MOVIE' COMMENT '媒体类型：MOVIE/TV' AFTER `is_vip`,
    ADD COLUMN IF NOT EXISTS `relative_path` VARCHAR(1024) NULL COMMENT '相对媒体根目录路径，如 movie/xxx.mkv' AFTER `media_type`,
    ADD COLUMN IF NOT EXISTS `season_no` INT NULL COMMENT '季号，电影为 NULL' AFTER `relative_path`,
    ADD COLUMN IF NOT EXISTS `episode_no` INT NULL COMMENT '集号，电影为 NULL' AFTER `season_no`,
    ADD COLUMN IF NOT EXISTS `jellyfin_item_id` VARCHAR(64) NULL COMMENT 'Jellyfin ItemId，后续同步时回填' AFTER `episode_no`,
    ADD COLUMN IF NOT EXISTS `rating_score` DECIMAL(3,1) NOT NULL DEFAULT 0.0 COMMENT '用户评分平均分(0~10)，无评分时为0' AFTER `jellyfin_item_id`,
    ADD COLUMN IF NOT EXISTS `rating_count` INT NOT NULL DEFAULT 0 COMMENT '评分人数，无评分时为0' AFTER `rating_score`;
