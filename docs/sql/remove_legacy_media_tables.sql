-- =============================================
-- 旧媒体链路清理：删除预切片/上传分片/未使用的媒体表
-- 保留：admin、role、menu、category、actor、media_language、content、content_media、content_media_track 等仍在使用的表
-- =============================================

-- 1) 上传分片表（已改成本地临时目录，不再落库）
DROP TABLE IF EXISTS `movie_chunk`;

-- 2) 旧“媒体资产/清晰度/轨道”表（当前代码未引用；先删子表再删父表）
DROP TABLE IF EXISTS `media_track`;
DROP TABLE IF EXISTS `media_rendition`;
DROP TABLE IF EXISTS `media_asset`;

-- 3) 旧上传任务表（当前代码未引用；先删子表再删父表）
DROP TABLE IF EXISTS `upload_task_file`;
DROP TABLE IF EXISTS `upload_task`;

-- 4) 旧电影路径表（当前代码未引用）
DROP TABLE IF EXISTS `film`;

-- 5) movie 表去掉分片数字段
ALTER TABLE `movie`
    DROP COLUMN IF EXISTS `movie_shard_total`;
