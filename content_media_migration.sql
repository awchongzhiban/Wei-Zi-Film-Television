-- 1) 创建 content_media 表
CREATE TABLE IF NOT EXISTS content_media (
  content_media_id BIGINT(20) NOT NULL AUTO_INCREMENT,
  owner_type VARCHAR(16) NOT NULL,
  owner_id BIGINT(20) NOT NULL,
  movie_md5 VARCHAR(64) NOT NULL,
  asset_role VARCHAR(16) NOT NULL DEFAULT 'VIDEO',
  sort_order INT(11) NULL DEFAULT 0,
  status VARCHAR(16) NOT NULL DEFAULT 'ENABLED',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (content_media_id),
  UNIQUE INDEX uk_owner_media (owner_type, owner_id, movie_md5, asset_role),
  INDEX idx_owner (owner_type, owner_id),
  INDEX idx_content_media_md5 (movie_md5)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='内容媒体资源绑定表';

-- 2) 把整部内容(电影) remark 中的 md5 列表迁移进来
INSERT INTO content_media (owner_type, owner_id, movie_md5, asset_role, sort_order)
WITH RECURSIVE nums(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM nums WHERE n < 200)
SELECT 'CONTENT', c.content_id,
       TRIM(SUBSTRING_INDEX(SUBSTRING_INDEX(REPLACE(c.remark,' ',''), ',', n.n), ',', -1)),
       'VIDEO', n.n - 1
FROM content c CROSS JOIN nums n
WHERE c.remark REGEXP '^[0-9a-fA-F]{32}(,[0-9a-fA-F]{32})*$'
  AND n.n <= 1 + (LENGTH(c.remark) - LENGTH(REPLACE(c.remark, ',', '')))
  AND c.delete_flag = 0
ON DUPLICATE KEY UPDATE sort_order = VALUES(sort_order);

-- 3) 把剧集 remark 中的 md5 列表迁移进来
INSERT INTO content_media (owner_type, owner_id, movie_md5, asset_role, sort_order)
WITH RECURSIVE nums(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM nums WHERE n < 200)
SELECT 'EPISODE', e.episode_id,
       TRIM(SUBSTRING_INDEX(SUBSTRING_INDEX(REPLACE(e.remark,' ',''), ',', n.n), ',', -1)),
       'VIDEO', n.n - 1
FROM series_episode e CROSS JOIN nums n
WHERE e.remark REGEXP '^[0-9a-fA-F]{32}(,[0-9a-fA-F]{32})*$'
  AND n.n <= 1 + (LENGTH(e.remark) - LENGTH(REPLACE(e.remark, ',', '')))
ON DUPLICATE KEY UPDATE sort_order = VALUES(sort_order);

-- 4) 纯 md5 列表的 remark 已迁移，清空以便 remark 回归真实备注用途
UPDATE content SET remark = NULL WHERE remark REGEXP '^[0-9a-fA-F]{32}(,[0-9a-fA-F]{32})*$';
UPDATE series_episode SET remark = NULL WHERE remark REGEXP '^[0-9a-fA-F]{32}(,[0-9a-fA-F]{32})*$';

-- 5) 校验
SELECT owner_type, COUNT(*) AS rows, COUNT(DISTINCT owner_id) AS owners FROM content_media GROUP BY owner_type;
