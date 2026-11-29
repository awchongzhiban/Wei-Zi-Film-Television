-- =============================================
-- 弹幕点赞表调整
-- 说明：C端尚未建立真实用户体系（前端使用 UZ-{uuid} 伪 token），
--      因此点赞去重改以 mid_hash（用户标识：登录uuid / 匿名IP哈希）为准，
--      user_id 保留为可空，待真实用户体系上线后回填。
-- =============================================

ALTER TABLE `danmaku_like`
    ADD COLUMN `mid_hash` VARCHAR(64) NULL COMMENT '点赞者标识(与danmaku.mid_hash同体系)' AFTER `user_id`,
    MODIFY COLUMN `user_id` BIGINT NULL COMMENT '点赞用户ID(真实用户体系上线后使用)',
    ADD KEY `idx_mid_hash` (`mid_hash`),
    DROP INDEX `uk_danmaku_user`,
    ADD UNIQUE KEY `uk_danmaku_mid` (`danmaku_id`, `mid_hash`);
