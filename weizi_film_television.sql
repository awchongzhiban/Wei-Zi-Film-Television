/*
 Navicat Premium Data Transfer

 Source Server         : weizi_film_television
 Source Server Type    : MariaDB
 Source Server Version : 110202 (11.2.2-MariaDB)
 Source Host           : localhost:3307
 Source Schema         : weizi_film_television

 Target Server Type    : MariaDB
 Target Server Version : 110202 (11.2.2-MariaDB)
 File Encoding         : 65001

 Date: 17/03/2026 11:54:17
*/

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------
-- Table structure for actor
-- ----------------------------
DROP TABLE IF EXISTS `actor`;
CREATE TABLE `actor`  (
  `actor_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '演员ID',
  `actor_name` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '演员名称',
  `actor_name_en` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '英文名',
  `gender` tinyint(4) NULL DEFAULT 0 COMMENT '0未知 1男 2女',
  `birthday` date NULL DEFAULT NULL,
  `avatar_url` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `introduction` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `source_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'manual' COMMENT 'manual/douban/imdb/other',
  `source_ref` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '外部平台ID',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`actor_id`) USING BTREE,
  UNIQUE INDEX `uk_actor_name`(`actor_name` ASC) USING BTREE,
  INDEX `idx_actor_source`(`source_type` ASC, `source_ref` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '演员表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of actor
-- ----------------------------

-- ----------------------------
-- Table structure for admin
-- ----------------------------
DROP TABLE IF EXISTS `admin`;
CREATE TABLE `admin`  (
  `admin_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '管理员ID',
  `username` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '用户名',
  `nickname` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '昵称',
  `email` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '邮箱',
  `mobile` varchar(11) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '手机号码',
  `sex` tinyint(1) NOT NULL COMMENT '0女1男',
  `avatar` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '头像地址',
  `password` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '密码',
  `status` tinyint(1) NOT NULL DEFAULT 0 COMMENT '帐号状态0正常1停用',
  `parent_admin_id` bigint(20) NOT NULL COMMENT '父级管理员ID',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `update_time` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`admin_id`) USING BTREE,
  UNIQUE INDEX `username_email_mobile_unique`(`username` ASC, `email` ASC, `mobile` ASC) USING BTREE COMMENT '用户名、邮箱、手机号唯一',
  INDEX `idx_parent_admin_id`(`parent_admin_id` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 9 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of admin
-- ----------------------------
INSERT INTO `admin` VALUES (1, 'admin', '超级管理员', 'admin@admin.com', '', 1, NULL, '$2a$10$yQ/VLM31RxL5JTPSyL4bVexM64s2361ABoFrcBCsXx8l2GC2cmhcC', 0, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `admin` VALUES (2, 'site_admin', '内容编辑', 'site_admin@local.com', NULL, 1, NULL, '$2a$10$yQ/VLM31RxL5JTPSyL4bVexM64s2361ABoFrcBCsXx8l2GC2cmhcC', 0, 1, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `admin` VALUES (3, 'floor_admin', '审核管理员', 'review_admin@local.com', NULL, 0, NULL, '$2a$10$yQ/VLM31RxL5JTPSyL4bVexM64s2361ABoFrcBCsXx8l2GC2cmhcC', 0, 1, '2026-03-06 19:05:58', '2026-03-06 19:05:58');

-- ----------------------------
-- Table structure for admin_notification
-- ----------------------------
DROP TABLE IF EXISTS `admin_notification`;
CREATE TABLE `admin_notification`  (
  `notification_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `title` varchar(200) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `content` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `level` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'INFO',
  `event_type` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `audience_scope` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'SELF' COMMENT 'SELF/PERM/ALL',
  `audience_value` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'PERM范围时存权限标识',
  `target_admin_id` bigint(20) NULL DEFAULT NULL,
  `target_path` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `target_query` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `related_type` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `related_id` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `is_read` tinyint(1) NOT NULL DEFAULT 0,
  `read_time` datetime NULL DEFAULT NULL,
  `creator_admin_id` bigint(20) NULL DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`notification_id`) USING BTREE,
  INDEX `idx_admin_notification_scope`(`audience_scope` ASC, `target_admin_id` ASC, `is_read` ASC) USING BTREE,
  INDEX `idx_admin_notification_create_time`(`create_time` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 14 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '管理员通知' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of admin_notification
-- ----------------------------
INSERT INTO `admin_notification` VALUES (1, '管理员通知：视频已可播放', '文件「The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chi.srt」转码完成，可直接播放。', 'SUCCESS', 'MOVIE_PLAYABLE', 'SELF', NULL, 1, '/media/transcode/index', 'tab=mine&completed=1&movieMd5=eb99cddfa4c50b95ea1bd18c84fd1b19', 'MOVIE_MD5', 'eb99cddfa4c50b95ea1bd18c84fd1b19', 1, '2026-03-07 23:17:46', 1, '2026-03-07 19:09:35', '2026-03-07 23:17:46');
INSERT INTO `admin_notification` VALUES (2, '管理员通知：视频已可播放', '文件「The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chs.srt」转码完成，可直接播放。', 'SUCCESS', 'MOVIE_PLAYABLE', 'SELF', NULL, 1, '/media/transcode/index', 'tab=mine&completed=1&movieMd5=1491320938e44eb5510960b47aa18a77', 'MOVIE_MD5', '1491320938e44eb5510960b47aa18a77', 0, NULL, 1, '2026-03-07 19:09:35', '2026-03-07 19:09:35');
INSERT INTO `admin_notification` VALUES (3, '管理员通知：视频已可播放', '文件「The.Naked.Gun.From.the.Files.of.Police.Squad.1988.1080p.BluRay.x264.DTS-WiKi.mkv」转码完成，可直接播放。', 'SUCCESS', 'MOVIE_PLAYABLE', 'SELF', NULL, 1, '/media/transcode/index', 'tab=mine&completed=1&movieMd5=934f3f776fccedda9376471ce48984b5', 'MOVIE_MD5', '934f3f776fccedda9376471ce48984b5', 0, NULL, 1, '2026-03-07 19:31:20', '2026-03-07 19:31:20');
INSERT INTO `admin_notification` VALUES (4, '管理员通知：视频已可播放', '文件「The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chi.srt」转码完成，可直接播放。', 'SUCCESS', 'MOVIE_PLAYABLE', 'SELF', NULL, 1, '/media/transcode', 'tab=mine&completed=1&movieMd5=eb99cddfa4c50b95ea1bd18c84fd1b19', 'MOVIE_MD5', 'eb99cddfa4c50b95ea1bd18c84fd1b19', 0, NULL, 1, '2026-03-07 22:39:36', '2026-03-07 22:39:36');
INSERT INTO `admin_notification` VALUES (13, '管理员通知：视频已可播放', '文件「[复仇者联盟]The.Avengers.2012.UHD.BluRay.2160p.x265.SDR.Atoms.TrueHD.7.1-Zone.mkv」转码完成，可直接播放。', 'SUCCESS', 'MOVIE_PLAYABLE', 'SELF', NULL, 1, '/media/transcode', 'tab=mine&completed=1&movieMd5=71f2b789ba8ae388717908e02fe80ff9', 'MOVIE_MD5', '71f2b789ba8ae388717908e02fe80ff9', 0, NULL, 1, '2026-03-13 01:36:20', '2026-03-13 01:36:20');

-- ----------------------------
-- Table structure for admin_to_role
-- ----------------------------
DROP TABLE IF EXISTS `admin_to_role`;
CREATE TABLE `admin_to_role`  (
  `admin_to_role_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `admin_id` bigint(20) NOT NULL COMMENT '管理员id',
  `role_id` bigint(20) NOT NULL COMMENT '角色id',
  PRIMARY KEY (`admin_to_role_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 6 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of admin_to_role
-- ----------------------------
INSERT INTO `admin_to_role` VALUES (3, 1, 1);
INSERT INTO `admin_to_role` VALUES (4, 2, 2);
INSERT INTO `admin_to_role` VALUES (5, 3, 3);

-- ----------------------------
-- Table structure for category
-- ----------------------------
DROP TABLE IF EXISTS `category`;
CREATE TABLE `category`  (
  `category_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '类型ID',
  `category_name` varchar(80) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '类型名，如剧情/动作/喜剧',
  `category_group` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'genre' COMMENT 'genre/tag/theme',
  `parent_id` bigint(20) NULL DEFAULT NULL,
  `sort` int(11) NULL DEFAULT 0,
  `status` tinyint(4) NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`category_id`) USING BTREE,
  UNIQUE INDEX `uk_category_name_group`(`category_name` ASC, `category_group` ASC) USING BTREE,
  INDEX `idx_category_parent`(`parent_id` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '分类/标签复用表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of category
-- ----------------------------

-- ----------------------------
-- Table structure for content
-- ----------------------------
DROP TABLE IF EXISTS `content`;
CREATE TABLE `content`  (
  `content_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '内容ID',
  `content_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'MOVIE/SERIES',
  `title` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `title_cn` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '中文名',
  `title_en` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '外文名',
  `title_alias` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '其他译名，逗号分隔',
  `original_title` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `sub_title` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `description` longtext CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `release_year` smallint(6) NULL DEFAULT NULL,
  `release_date` date NULL DEFAULT NULL,
  `region` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `language` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `duration_seconds` int(11) NULL DEFAULT NULL COMMENT '电影时长，电视剧可为空',
  `cover_asset_id` bigint(20) NULL DEFAULT NULL COMMENT '封面资源ID，可指向media_asset',
  `trailer_asset_id` bigint(20) NULL DEFAULT NULL COMMENT '预告资源ID',
  `douban_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `imdb_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `tmdb_id` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `source_type` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'manual' COMMENT 'manual/crawl/import',
  `source_ref` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `publish_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING_REVIEW/APPROVED/REJECTED/ONLINE/OFFLINE',
  `latest_review_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'NONE' COMMENT 'NONE/PENDING/APPROVED/REJECTED',
  `is_vip_only` tinyint(4) NOT NULL DEFAULT 0 COMMENT '1整部内容VIP可看',
  `trial_seconds` int(11) NOT NULL DEFAULT 300 COMMENT '游客试看秒数',
  `max_source_resolution` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '上传时指定最高档：4K/1080P/720P/480P/360P',
  `main_poster_url` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '主体海报URL',
  `trailer_url` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '预告片URL',
  `poster_gallery_json` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '海报图集JSON',
  `expected_episode_count` int(11) NULL DEFAULT NULL COMMENT '预期总集数（电视剧）',
  `completed` tinyint(4) NOT NULL DEFAULT 0 COMMENT '是否完结 0否1是',
  `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `uploader_admin_id` bigint(20) NOT NULL COMMENT '上传人',
  `creator_admin_id` bigint(20) NOT NULL COMMENT '创建人',
  `updater_admin_id` bigint(20) NULL DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  `delete_flag` tinyint(4) NOT NULL DEFAULT 0,
  PRIMARY KEY (`content_id`) USING BTREE,
  INDEX `idx_content_type_status`(`content_type` ASC, `publish_status` ASC, `delete_flag` ASC) USING BTREE,
  INDEX `idx_content_title`(`title` ASC) USING BTREE,
  INDEX `idx_content_source`(`source_type` ASC, `source_ref` ASC) USING BTREE,
  INDEX `idx_content_douban`(`douban_id` ASC) USING BTREE,
  INDEX `idx_content_imdb`(`imdb_id` ASC) USING BTREE,
  INDEX `idx_content_title_cn`(`title_cn` ASC) USING BTREE,
  INDEX `idx_content_title_en`(`title_en` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 19 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '内容主表（电影/电视剧）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of content
-- ----------------------------
INSERT INTO `content` VALUES (13, 'MOVIE', '白头神探', NULL, NULL, NULL, 'The Naked Gun: From the Files of Police Squad!', NULL, '黎巴嫩贝鲁特，从天而降的白头神探弗兰克·卓本中尉（莱斯利·尼尔森饰）将一群阴谋破坏美国安定团结的阿拉伯极端分子痛揍，但返回洛杉矶的弗兰克并未得到嘉奖，因为新的案件在等待着他：同事诺德伯格因调查贩毒案被重伤，时值伊丽莎白女王访问洛杉矶，受命保卫女王的弗兰克只能挤出时间调查诺德伯格被袭案，在拜访女王接待委员会首脑、商人兼议员文森特·路德维希（里卡多·蒙特尔班饰）时，弗兰克敏锐的嗅到其与贩毒案的关联，文森特方面则暗示美女助理珍·斯班瑟（普瑞希拉·普雷斯利饰）接近弗兰克，以便取得警方第一手信息。文森特如此心虚，是因为他受人委托刺杀英国女王，而看上去毫不靠谱的弗兰克，此时是文森特眼中的头号大敌。', 1988, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 'manual', NULL, 'PENDING_REVIEW', 'PENDING', 0, 300, '4K', '', '', '', NULL, 0, '934f3f776fccedda9376471ce48984b5,eb99cddfa4c50b95ea1bd18c84fd1b19,1491320938e44eb5510960b47aa18a77', 1, 1, 1, '2026-03-12 22:05:18', '2026-03-16 12:32:58', 0);
INSERT INTO `content` VALUES (18, 'MOVIE', '复仇者联盟', NULL, NULL, NULL, 'The Avengers', NULL, '一股突如其来的强大邪恶势力对地球造成致命威胁，没有任何一个超级英雄能够单独抵挡。\n长期致力于保护全球安危的神盾局感到措手不及，其指挥官尼克·弗瑞（塞缪尔·杰克逊 饰）意识到他必须创建一个“地球史上最强”的联盟组织，云集各方超级英雄一起发威，才能拯救世界于水深火热，抵御黑暗势力的侵袭。\n于是由六大超级英雄—钢铁侠托尼·斯塔克（小罗伯特·唐尼 饰）、美国队长史蒂夫·罗杰斯（克里斯·埃文斯 饰）、雷神索尔·奥丁森（克里斯·海姆斯沃斯 饰）、绿巨人布鲁斯·班纳（马克·鲁弗洛 饰）、黑寡妇娜塔莎·罗曼诺夫（斯嘉丽·约翰逊 饰）和鹰眼克林特·巴顿（杰瑞米·雷纳 饰）组成的 “复仇者联盟”应运而生。他们各显神通，团结一心，终于战胜了以洛基为首的邪恶势力，保住了地球的安全。', 2012, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 'manual', NULL, 'DRAFT', 'NONE', 0, 300, '4K', '', '', '', NULL, 0, '71f2b789ba8ae388717908e02fe80ff9', 1, 1, 1, '2026-03-14 22:28:16', '2026-03-14 22:45:53', 0);

-- ----------------------------
-- Table structure for content_actor
-- ----------------------------
DROP TABLE IF EXISTS `content_actor`;
CREATE TABLE `content_actor`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `content_id` bigint(20) NOT NULL,
  `actor_id` bigint(20) NOT NULL,
  `role_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'ACTOR' COMMENT 'DIRECTOR/ACTOR/WRITER/PRODUCER',
  `character_name` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '饰演角色',
  `sort` int(11) NULL DEFAULT 0,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_content_actor_role`(`content_id` ASC, `actor_id` ASC, `role_type` ASC) USING BTREE,
  INDEX `idx_content_actor_content`(`content_id` ASC) USING BTREE,
  INDEX `idx_content_actor_actor`(`actor_id` ASC) USING BTREE,
  CONSTRAINT `fk_content_actor_actor` FOREIGN KEY (`actor_id`) REFERENCES `actor` (`actor_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_content_actor_content` FOREIGN KEY (`content_id`) REFERENCES `content` (`content_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '内容-演员关系' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of content_actor
-- ----------------------------

-- ----------------------------
-- Table structure for content_category
-- ----------------------------
DROP TABLE IF EXISTS `content_category`;
CREATE TABLE `content_category`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `content_id` bigint(20) NOT NULL,
  `category_id` bigint(20) NOT NULL,
  `sort` int(11) NULL DEFAULT 0,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`id`) USING BTREE,
  UNIQUE INDEX `uk_content_category`(`content_id` ASC, `category_id` ASC) USING BTREE,
  INDEX `idx_content_category_content`(`content_id` ASC) USING BTREE,
  INDEX `idx_content_category_category`(`category_id` ASC) USING BTREE,
  CONSTRAINT `fk_content_category_category` FOREIGN KEY (`category_id`) REFERENCES `category` (`category_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_content_category_content` FOREIGN KEY (`content_id`) REFERENCES `content` (`content_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '内容-类型关系' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of content_category
-- ----------------------------

-- ----------------------------
-- Table structure for content_media
-- ----------------------------
DROP TABLE IF EXISTS `content_media`;
CREATE TABLE `content_media`  (
  `content_media_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `owner_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'CONTENT/EPISODE，媒体资源归属对象类型',
  `owner_id` bigint(20) NOT NULL COMMENT 'content_id 或 episode_id',
  `movie_md5` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '关联 movie.movie_md5',
  `asset_role` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'VIDEO' COMMENT 'VIDEO/TRAILER',
  `sort_order` int(11) NULL DEFAULT 0,
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'ENABLED',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`content_media_id`) USING BTREE,
  UNIQUE INDEX `uk_owner_media`(`owner_type` ASC, `owner_id` ASC, `movie_md5` ASC, `asset_role` ASC) USING BTREE,
  INDEX `idx_owner`(`owner_type` ASC, `owner_id` ASC) USING BTREE,
  INDEX `idx_content_media_md5`(`movie_md5` ASC) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '内容媒体资源绑定表（视频/预告片关联 movie 表，替代原 remark 字段存储 md5 的反模式）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Table structure for content_media_track
-- ----------------------------
DROP TABLE IF EXISTS `content_media_track`;
CREATE TABLE `content_media_track`  (
  `track_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `content_id` bigint(20) NULL DEFAULT NULL,
  `episode_id` bigint(20) NULL DEFAULT NULL,
  `movie_md5` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `track_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'AUDIO/SUBTITLE',
  `source_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'INTERNAL' COMMENT 'INTERNAL/EXTERNAL',
  `track_index` int(11) NULL DEFAULT NULL,
  `language_id` bigint(20) NULL DEFAULT NULL,
  `language_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `track_label` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `original_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '轨道原始名称（内置提取或外部文件名）',
  `custom_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '管理员自定义名称，可为空',
  `is_default` tinyint(1) NOT NULL DEFAULT 0,
  `sort` int(11) NOT NULL DEFAULT 0,
  `file_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `file_url` varchar(512) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'ENABLED',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`track_id`) USING BTREE,
  UNIQUE INDEX `uk_track_owner_media_idx`(`content_id` ASC, `episode_id` ASC, `movie_md5` ASC, `track_type` ASC, `source_type` ASC, `track_index` ASC) USING BTREE,
  INDEX `idx_track_owner`(`content_id` ASC, `episode_id` ASC, `track_type` ASC) USING BTREE,
  INDEX `idx_track_movie_md5`(`movie_md5` ASC) USING BTREE,
  INDEX `idx_track_language_id`(`language_id` ASC) USING BTREE,
  CONSTRAINT `fk_content_media_track_language` FOREIGN KEY (`language_id`) REFERENCES `media_language` (`language_id`) ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE = InnoDB AUTO_INCREMENT = 15 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '内容音轨/字幕绑定' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of content_media_track
-- ----------------------------
INSERT INTO `content_media_track` VALUES (13, 13, NULL, 'eb99cddfa4c50b95ea1bd18c84fd1b19', 'SUBTITLE', 'EXTERNAL', 0, NULL, NULL, 'The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chi.srt', 'The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chi.srt', NULL, 0, 0, 'eb99cddfa4c50b95ea1bd18c84fd1b19.srt', NULL, 'ENABLED', '2026-03-12 22:16:05', '2026-03-12 22:16:05');
INSERT INTO `content_media_track` VALUES (14, 13, NULL, '1491320938e44eb5510960b47aa18a77', 'SUBTITLE', 'EXTERNAL', 0, NULL, NULL, 'The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chs.srt', 'The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chs.srt', NULL, 0, 0, '1491320938e44eb5510960b47aa18a77.srt', NULL, 'ENABLED', '2026-03-12 22:16:05', '2026-03-12 22:16:05');

-- ----------------------------
-- Table structure for film
-- ----------------------------
DROP TABLE IF EXISTS `film`;
CREATE TABLE `film`  (
  `film_id` bigint(20) NOT NULL COMMENT '电影ID',
  `film_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '电影名称',
  `film_path` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '电影路径',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `update_time` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`film_id`) USING BTREE
) ENGINE = InnoDB CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of film
-- ----------------------------

-- ----------------------------
-- Table structure for media_asset
-- ----------------------------
DROP TABLE IF EXISTS `media_asset`;
CREATE TABLE `media_asset`  (
  `asset_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `owner_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'CONTENT/EPISODE',
  `owner_id` bigint(20) NOT NULL COMMENT 'content_id 或 episode_id',
  `asset_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'VIDEO/SUBTITLE/AUDIO/COVER/TRAILER',
  `asset_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `original_file_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `file_ext` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `mime_type` varchar(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `storage_provider` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'MINIO',
  `bucket_name` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `object_key` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `file_size_bytes` bigint(20) NULL DEFAULT NULL,
  `md5` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `language_code` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'zh-CN/en/ja...',
  `is_default_track` tinyint(4) NOT NULL DEFAULT 0,
  `tag_label` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '未知' COMMENT '默认标签：未知/视频/字幕/音轨',
  `parse_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'UPLOADED' COMMENT 'UPLOADED/PARSING/PARSED/FAILED',
  `transcode_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
  `review_required` tinyint(4) NOT NULL DEFAULT 1,
  `uploader_admin_id` bigint(20) NOT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`asset_id`) USING BTREE,
  UNIQUE INDEX `uk_asset_object`(`bucket_name` ASC, `object_key` ASC) USING BTREE,
  INDEX `idx_asset_owner`(`owner_type` ASC, `owner_id` ASC) USING BTREE,
  INDEX `idx_asset_type`(`asset_type` ASC) USING BTREE,
  INDEX `idx_asset_transcode`(`transcode_status` ASC) USING BTREE,
  INDEX `idx_asset_md5`(`md5` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '媒体资产主表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of media_asset
-- ----------------------------

-- ----------------------------
-- Table structure for media_language
-- ----------------------------
DROP TABLE IF EXISTS `media_language`;
CREATE TABLE `media_language`  (
  `language_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `language_code` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `language_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `language_native_name` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `sort` int(11) NOT NULL DEFAULT 0,
  `enabled` tinyint(1) NOT NULL DEFAULT 1,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`language_id`) USING BTREE,
  UNIQUE INDEX `uk_media_language_code`(`language_code` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 13 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '媒体语言字典' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of media_language
-- ----------------------------
INSERT INTO `media_language` VALUES (1, 'zh-CN', '中文（简体）', '简体中文', 10, 1, '2026-03-07 13:48:09', '2026-03-08 14:46:19');
INSERT INTO `media_language` VALUES (2, 'zh-TW', '中文（繁体）', '繁體中文', 20, 1, '2026-03-07 13:48:09', '2026-03-08 14:46:19');
INSERT INTO `media_language` VALUES (3, 'en-US', '英语（美国）', 'English', 30, 1, '2026-03-07 13:48:09', '2026-03-08 14:46:19');
INSERT INTO `media_language` VALUES (4, 'ja-JP', '日语', '日本語', 40, 1, '2026-03-07 13:48:09', '2026-03-08 14:46:19');
INSERT INTO `media_language` VALUES (5, 'ko-KR', '韩语', '한국어', 50, 1, '2026-03-07 13:48:09', '2026-03-08 14:46:19');
INSERT INTO `media_language` VALUES (11, 'zh-en', '中英双语', '中文/English', 25, 1, '2026-03-15 01:16:51', '2026-03-15 17:29:17');

-- ----------------------------
-- Table structure for media_rendition
-- ----------------------------
DROP TABLE IF EXISTS `media_rendition`;
CREATE TABLE `media_rendition`  (
  `rendition_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `asset_id` bigint(20) NOT NULL COMMENT '主视频asset_id',
  `resolution_label` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '4K/1080P/720P/480P/360P',
  `width` int(11) NULL DEFAULT NULL,
  `height` int(11) NULL DEFAULT NULL,
  `video_bitrate_kbps` int(11) NULL DEFAULT NULL,
  `audio_bitrate_kbps` int(11) NULL DEFAULT NULL,
  `fps` decimal(5, 2) NULL DEFAULT NULL,
  `codec_video` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `codec_audio` varchar(40) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `segment_duration_seconds` int(11) NULL DEFAULT 6,
  `playlist_bucket` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `playlist_object_key` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '该清晰度m3u8路径',
  `is_default_quality` tinyint(4) NOT NULL DEFAULT 0,
  `vip_only` tinyint(4) NOT NULL DEFAULT 0 COMMENT '此清晰度是否仅VIP',
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/RUNNING/SUCCESS/FAILED',
  `fail_reason` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`rendition_id`) USING BTREE,
  UNIQUE INDEX `uk_asset_resolution`(`asset_id` ASC, `resolution_label` ASC) USING BTREE,
  INDEX `idx_rendition_asset`(`asset_id` ASC) USING BTREE,
  INDEX `idx_rendition_status`(`status` ASC) USING BTREE,
  CONSTRAINT `fk_rendition_asset` FOREIGN KEY (`asset_id`) REFERENCES `media_asset` (`asset_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '视频转码清晰度产物' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of media_rendition
-- ----------------------------

-- ----------------------------
-- Table structure for media_track
-- ----------------------------
DROP TABLE IF EXISTS `media_track`;
CREATE TABLE `media_track`  (
  `track_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `owner_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'CONTENT/EPISODE',
  `owner_id` bigint(20) NOT NULL,
  `track_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'SUBTITLE/AUDIO',
  `track_name` varchar(120) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `language_code` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `is_default_track` tinyint(4) NOT NULL DEFAULT 0,
  `asset_id` bigint(20) NOT NULL COMMENT '关联media_asset',
  `format` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT 'vtt/srt/ass/aac/ac3',
  `vip_only` tinyint(4) NOT NULL DEFAULT 0,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`track_id`) USING BTREE,
  INDEX `idx_track_owner`(`owner_type` ASC, `owner_id` ASC, `track_type` ASC) USING BTREE,
  INDEX `idx_track_asset`(`asset_id` ASC) USING BTREE,
  CONSTRAINT `fk_track_asset` FOREIGN KEY (`asset_id`) REFERENCES `media_asset` (`asset_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '字幕/音轨挂载表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of media_track
-- ----------------------------

-- ----------------------------
-- Table structure for menu
-- ----------------------------
DROP TABLE IF EXISTS `menu`;
CREATE TABLE `menu`  (
  `menu_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '菜单id',
  `parent_id` bigint(20) NOT NULL DEFAULT 0 COMMENT '父id',
  `menu_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '菜单名',
  `sort` int(11) NOT NULL DEFAULT 0 COMMENT '排序',
  `menu_type` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '目录：DIRECTORY菜单：MENU按钮：BUTTON',
  `path` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '路由路径',
  `component_path` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '组件路径',
  `perms` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '权限标识',
  `icon` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '图标',
  `status` tinyint(1) NOT NULL DEFAULT 0 COMMENT '菜单状态状态0正常1停用',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `update_time` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`menu_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 192 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of menu
-- ----------------------------
INSERT INTO `menu` VALUES (2, 0, '系统管理', 1, 'DIRECTORY', '/system', NULL, NULL, 'ri:settings-3-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (3, 2, '角色管理', 1, 'MENU', '/system/role/index', '/system/role/index', 'admin:role:list', 'ri:admin-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (4, 2, '菜单管理', 2, 'MENU', '/system/menu/index', '/system/menu/index', 'admin:menu:list', 'ri:menu-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (5, 2, '管理员', 3, 'MENU', '/system/admin/index', '/system/admin/index', 'admin:admin:list', 'ri:user-settings-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (10, 0, '媒资中心', 2, 'DIRECTORY', '/media-center', NULL, NULL, 'ri:movie-2-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (11, 10, '电影模块', 1, 'DIRECTORY', '/media/movie', NULL, NULL, 'ri:clapperboard-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (12, 11, '电影信息管理', 1, 'MENU', '/media/movie/manage', '/media/movie/manage', 'admin:media:movie:manage:view', 'ri:file-edit-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (13, 11, '电影审核', 2, 'MENU', '/media/movie/review', '/media/movie/review', 'admin:media:movie:review:view', 'ri:shield-check-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (14, 10, '剧集模块', 2, 'DIRECTORY', '/media/series', NULL, NULL, 'ri:tv-2-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (15, 14, '剧集信息管理', 1, 'MENU', '/media/series/manage', '/media/series/manage', 'admin:media:series:manage:view', 'ri:file-edit-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (16, 14, '剧集审核', 2, 'MENU', '/media/series/review', '/media/series/review', 'admin:media:series:review:view', 'ri:shield-check-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (20, 0, '内容中心', 3, 'DIRECTORY', '/content-system', NULL, NULL, 'ri:film-line', 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (101, 4, '菜单保存', 1, 'BUTTON', NULL, NULL, 'admin:menu:save', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (102, 4, '菜单更新', 2, 'BUTTON', NULL, NULL, 'admin:menu:update', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (103, 4, '菜单详情', 3, 'BUTTON', NULL, NULL, 'admin:menu:getDetail', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (104, 4, '菜单删除', 4, 'BUTTON', NULL, NULL, 'admin:menu:delete', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (105, 4, '菜单自路由', 5, 'BUTTON', NULL, NULL, 'admin:menu:self', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (111, 3, '角色详情', 1, 'BUTTON', NULL, NULL, 'admin:role:getDetail', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (112, 3, '角色保存', 2, 'BUTTON', NULL, NULL, 'admin:role:save', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (121, 5, '管理员头像上传', 1, 'BUTTON', NULL, NULL, 'admin:admin:uploadAvatar', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (122, 5, '管理员详情', 2, 'BUTTON', NULL, NULL, 'admin:admin:getDetail', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (123, 5, '管理员新增', 3, 'BUTTON', NULL, NULL, 'admin:admin:save', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (124, 5, '管理员更新', 4, 'BUTTON', NULL, NULL, 'admin:admin:update', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (125, 5, '管理员删除', 5, 'BUTTON', NULL, NULL, 'admin:admin:delete', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (126, 5, '角色Tag', 6, 'BUTTON', NULL, NULL, 'admin:admin:getRoleTagList', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (131, 12, '电影信息编辑', 1, 'BUTTON', NULL, NULL, 'admin:media:movie:manage:update', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (132, 12, '电影信息删除', 2, 'BUTTON', NULL, NULL, 'admin:media:movie:manage:delete', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (133, 12, '电影视频移除', 3, 'BUTTON', NULL, NULL, 'admin:media:movie:video:remove', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (134, 12, '电影豆瓣抓取', 4, 'BUTTON', NULL, NULL, 'admin:media:movie:douban:fetch', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (135, 12, '电影前后对比', 5, 'BUTTON', NULL, NULL, 'admin:media:movie:compare:preview', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (136, 12, '电影应用填充', 6, 'BUTTON', NULL, NULL, 'admin:media:movie:compare:apply', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (137, 13, '电影审核通过', 1, 'BUTTON', NULL, NULL, 'admin:media:movie:review:approve', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (138, 13, '电影审核驳回', 2, 'BUTTON', NULL, NULL, 'admin:media:movie:review:reject', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (141, 15, '剧集信息编辑', 1, 'BUTTON', NULL, NULL, 'admin:media:series:manage:update', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (142, 15, '剧集信息删除', 2, 'BUTTON', NULL, NULL, 'admin:media:series:manage:delete', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (143, 15, '剧集视频移除', 3, 'BUTTON', NULL, NULL, 'admin:media:series:video:remove', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (144, 15, '剧集豆瓣抓取', 4, 'BUTTON', NULL, NULL, 'admin:media:series:douban:fetch', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (145, 15, '剧集前后对比', 5, 'BUTTON', NULL, NULL, 'admin:media:series:compare:preview', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (146, 15, '剧集应用填充', 6, 'BUTTON', NULL, NULL, 'admin:media:series:compare:apply', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (147, 16, '剧集审核通过', 1, 'BUTTON', NULL, NULL, 'admin:media:series:review:approve', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (148, 16, '剧集审核驳回', 2, 'BUTTON', NULL, NULL, 'admin:media:series:review:reject', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (156, 21, '提交审核', 6, 'BUTTON', NULL, NULL, 'admin:review:submit', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (170, 10, '上传校验', 10, 'BUTTON', NULL, NULL, 'admin:upload:uploadMovie:verifyFileNameAndTypeAndGetFileId', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (171, 10, '上传分片', 11, 'BUTTON', NULL, NULL, 'admin:upload:uploadMovie:breakpointUpload', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (172, 10, '上传移除文件', 12, 'BUTTON', NULL, NULL, 'admin:upload:removeMovieFile', NULL, 0, '2026-03-06 19:05:58', '2026-03-06 19:05:58');
INSERT INTO `menu` VALUES (173, 1, '媒资语言列表', 410, 'BUTTON', NULL, NULL, 'admin:media:meta:language:list', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (174, 1, '媒资语言新增', 411, 'BUTTON', NULL, NULL, 'admin:media:meta:language:save', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (175, 1, '媒资语言更新', 412, 'BUTTON', NULL, NULL, 'admin:media:meta:language:update', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (176, 1, '媒资语言删除', 413, 'BUTTON', NULL, NULL, 'admin:media:meta:language:delete', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (177, 1, '媒资轨道列表', 414, 'BUTTON', NULL, NULL, 'admin:media:meta:track:list', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (178, 1, '媒资轨道新增', 415, 'BUTTON', NULL, NULL, 'admin:media:meta:track:save', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (179, 1, '媒资轨道更新', 416, 'BUTTON', NULL, NULL, 'admin:media:meta:track:update', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (180, 1, '媒资轨道删除', 417, 'BUTTON', NULL, NULL, 'admin:media:meta:track:delete', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (181, 1, '媒资播放能力查看', 418, 'BUTTON', NULL, NULL, 'admin:media:meta:playback:options', NULL, 0, '2026-03-07 13:48:09', '2026-03-07 13:48:09');
INSERT INTO `menu` VALUES (182, 1, '管理员通知列表', 420, 'BUTTON', NULL, NULL, 'admin:notification:list', NULL, 0, '2026-03-07 18:32:19', '2026-03-07 18:32:19');
INSERT INTO `menu` VALUES (183, 1, '管理员通知已读', 421, 'BUTTON', NULL, NULL, 'admin:notification:markRead', NULL, 0, '2026-03-07 18:32:19', '2026-03-07 18:32:19');
INSERT INTO `menu` VALUES (184, 1, '管理员通知全部已读', 422, 'BUTTON', NULL, NULL, 'admin:notification:markAllRead', NULL, 0, '2026-03-07 18:32:19', '2026-03-07 18:32:19');
INSERT INTO `menu` VALUES (185, 1, '管理员通知创建', 423, 'BUTTON', NULL, NULL, 'admin:notification:create', NULL, 0, '2026-03-07 18:32:19', '2026-03-07 18:32:19');
INSERT INTO `menu` VALUES (186, 22, '审核批量通过', 4, 'BUTTON', NULL, NULL, 'admin:review:approve:batch', NULL, 0, '2026-03-16 01:06:34', '2026-03-16 01:06:34');
INSERT INTO `menu` VALUES (187, 22, '审核批量驳回', 5, 'BUTTON', NULL, NULL, 'admin:review:reject:batch', NULL, 0, '2026-03-16 01:06:34', '2026-03-16 01:06:34');
INSERT INTO `menu` VALUES (188, 22, '审核催审', 6, 'BUTTON', NULL, NULL, 'admin:review:remind', NULL, 0, '2026-03-16 01:06:34', '2026-03-16 01:06:34');
INSERT INTO `menu` VALUES (189, 21, '批量提交审核', 7, 'BUTTON', NULL, NULL, 'admin:review:submit:batch', NULL, 0, '2026-03-16 01:06:34', '2026-03-16 01:06:34');
INSERT INTO `menu` VALUES (190, 12, '电影提交审核', 7, 'BUTTON', NULL, NULL, 'admin:media:movie:review:submit', NULL, 0, '2026-03-16 11:04:12', '2026-03-16 11:04:12');
INSERT INTO `menu` VALUES (191, 15, '剧集提交审核', 7, 'BUTTON', NULL, NULL, 'admin:media:series:review:submit', NULL, 0, '2026-03-16 11:04:12', '2026-03-16 11:04:12');

-- ----------------------------
-- Table structure for movie
-- ----------------------------
DROP TABLE IF EXISTS `movie`;
CREATE TABLE `movie`  (
  `movie_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '影片ID',
  `movie_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '影片名称',
  `file_type` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT '文件类型',
  `file_size` bigint(20) NOT NULL COMMENT '文件大小',
  `is_merge` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否已合并 0：未合并，1：已合并',
  `is_player` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否可播放 0：暂未切片完成不可播放，1：已切片完成',
  `is_vip` tinyint(1) NOT NULL DEFAULT 0 COMMENT '是否VIP专享 0：免费，1：VIP专享（为后续会员体系预留）',
  `status` tinyint(1) NOT NULL DEFAULT 0 COMMENT '状态',
  -- 说明：若 movie 表已存在（重新导入整库时会以 DROP/CREATE 重建），请手动执行以下语句补列：
  -- ALTER TABLE movie ADD COLUMN is_vip TINYINT(1) NOT NULL DEFAULT 0 COMMENT '是否VIP专享 0：免费，1：VIP专享' AFTER is_player;
  `channel_id` bigint(20) NULL DEFAULT NULL COMMENT '频道ID',
  `main_poster` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '主海报',
  `poster` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '海报',
  `poster_url` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '海报路径（兼容字段）',
  `movie_md5` varchar(50) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '影片MD5',
  `admin_id` bigint(20) NOT NULL COMMENT '管理员ID',
  `movie_shard_total` int(11) NOT NULL COMMENT '切片总量',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `update_time` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`movie_id`) USING BTREE,
  UNIQUE INDEX `movie_md5_unique`(`movie_md5` ASC) USING BTREE COMMENT '影片md5唯一'
) ENGINE = InnoDB AUTO_INCREMENT = 32 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of movie
-- ----------------------------
INSERT INTO `movie` VALUES (23, 'The.Naked.Gun.From.the.Files.of.Police.Squad.1988.1080p.BluRay.x264.DTS-WiKi.mkv', 'mkv', 16270540864, 1, 1, 0, NULL, NULL, NULL, NULL, '934f3f776fccedda9376471ce48984b5', 1, 3104, '2026-03-12 22:07:59', '2026-03-12 22:46:54');
INSERT INTO `movie` VALUES (24, 'The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chi.srt', 'srt', 63883, 1, 1, 0, NULL, NULL, NULL, NULL, 'eb99cddfa4c50b95ea1bd18c84fd1b19', 1, 1, '2026-03-12 22:16:05', '2026-03-12 22:16:05');
INSERT INTO `movie` VALUES (25, 'The.Naked.Gun.From.the.Files.of.Police.Squad.1988.UHD.BluRay.2160p.DTS-HD.MA.5.1.DV.HEVC.HYBRID.REMUX-FraMeSToR_chs.srt', 'srt', 66773, 1, 1, 0, NULL, NULL, NULL, NULL, '1491320938e44eb5510960b47aa18a77', 1, 1, '2026-03-12 22:16:05', '2026-03-12 22:16:05');
INSERT INTO `movie` VALUES (31, '[复仇者联盟]The.Avengers.2012.UHD.BluRay.2160p.x265.SDR.Atoms.TrueHD.7.1-Zone.mkv', 'mkv', 20395275302, 1, 1, 0, NULL, NULL, NULL, NULL, '71f2b789ba8ae388717908e02fe80ff9', 1, 3891, '2026-03-14 22:30:17', '2026-03-15 00:08:58');

-- ----------------------------
-- Table structure for movie_chunk
-- ----------------------------
DROP TABLE IF EXISTS `movie_chunk`;
CREATE TABLE `movie_chunk`  (
  `movie_chunk_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '影片块ID',
  `movie_id` bigint(20) NOT NULL COMMENT '影片ID',
  `movie_shard_index` int(11) NULL DEFAULT NULL COMMENT '影片碎片索引',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `update_time` datetime NOT NULL COMMENT '更新时间',
  PRIMARY KEY (`movie_chunk_id`) USING BTREE,
  UNIQUE INDEX `movie_id_unique`(`movie_id` ASC) USING BTREE COMMENT '影片id唯一'
) ENGINE = InnoDB AUTO_INCREMENT = 40 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of movie_chunk
-- ----------------------------

-- ----------------------------
-- Table structure for play_policy
-- ----------------------------
DROP TABLE IF EXISTS `play_policy`;
CREATE TABLE `play_policy`  (
  `policy_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `target_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'CONTENT/EPISODE',
  `target_id` bigint(20) NOT NULL,
  `guest_trial_enabled` tinyint(4) NOT NULL DEFAULT 1,
  `guest_trial_seconds` int(11) NOT NULL DEFAULT 300,
  `login_required` tinyint(4) NOT NULL DEFAULT 0,
  `vip_required` tinyint(4) NOT NULL DEFAULT 0,
  `allow_quality_max_guest` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '480P',
  `allow_quality_max_user` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '4K',
  `allow_quality_max_vip` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '4K',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`policy_id`) USING BTREE,
  UNIQUE INDEX `uk_play_policy_target`(`target_type` ASC, `target_id` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '播放策略' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of play_policy
-- ----------------------------

-- ----------------------------
-- Table structure for play_session
-- ----------------------------
DROP TABLE IF EXISTS `play_session`;
CREATE TABLE `play_session`  (
  `session_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `session_token` varchar(128) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `target_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'CONTENT/EPISODE',
  `target_id` bigint(20) NOT NULL,
  `user_id` bigint(20) NULL DEFAULT NULL COMMENT '游客为空',
  `user_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'GUEST' COMMENT 'GUEST/USER/VIP/ADMIN',
  `granted_trial_seconds` int(11) NOT NULL DEFAULT 300,
  `start_time` datetime NOT NULL DEFAULT current_timestamp(),
  `expire_time` datetime NOT NULL,
  `client_ip` varchar(64) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `user_agent` varchar(300) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/EXPIRED/REVOKED',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`session_id`) USING BTREE,
  UNIQUE INDEX `uk_play_session_token`(`session_token` ASC) USING BTREE,
  INDEX `idx_play_session_target`(`target_type` ASC, `target_id` ASC) USING BTREE,
  INDEX `idx_play_session_user`(`user_id` ASC, `user_type` ASC) USING BTREE,
  INDEX `idx_play_session_expire`(`expire_time` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '播放会话' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of play_session
-- ----------------------------

-- ----------------------------
-- Table structure for review_log
-- ----------------------------
DROP TABLE IF EXISTS `review_log`;
CREATE TABLE `review_log`  (
  `log_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `review_id` bigint(20) NOT NULL,
  `action` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'SUBMIT/APPROVE/REJECT/CANCEL/REVOKE',
  `operator_admin_id` bigint(20) NOT NULL,
  `action_remark` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`log_id`) USING BTREE,
  INDEX `idx_review_log_review`(`review_id` ASC) USING BTREE,
  CONSTRAINT `fk_review_log_task` FOREIGN KEY (`review_id`) REFERENCES `review_task` (`review_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 3 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '审核日志' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of review_log
-- ----------------------------
INSERT INTO `review_log` VALUES (1, 1, 'SUBMIT', 1, NULL, '2026-03-16 12:32:58');
INSERT INTO `review_log` VALUES (2, 1, 'MERGE', 1, NULL, '2026-03-16 12:33:03');

-- ----------------------------
-- Table structure for review_task
-- ----------------------------
DROP TABLE IF EXISTS `review_task`;
CREATE TABLE `review_task`  (
  `review_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `target_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'CONTENT/EPISODE/ASSET',
  `target_id` bigint(20) NOT NULL,
  `submitter_admin_id` bigint(20) NOT NULL,
  `submit_remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `review_scope` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'FULL' COMMENT 'FULL/DELTA',
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/REJECTED/CANCELLED',
  `reviewer_admin_id` bigint(20) NULL DEFAULT NULL,
  `review_time` datetime NULL DEFAULT NULL,
  `review_remark` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `remind_count` int(11) NOT NULL DEFAULT 0 COMMENT '催审次数',
  `last_remind_time` datetime NULL DEFAULT NULL COMMENT '最近催审时间',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`review_id`) USING BTREE,
  INDEX `idx_review_target`(`target_type` ASC, `target_id` ASC) USING BTREE,
  INDEX `idx_review_status`(`status` ASC) USING BTREE,
  INDEX `idx_review_submitter`(`submitter_admin_id` ASC) USING BTREE,
  INDEX `idx_review_last_remind_time`(`last_remind_time` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 2 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '审核任务表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of review_task
-- ----------------------------
INSERT INTO `review_task` VALUES (1, 'CONTENT', 13, 1, NULL, 'FULL', 'PENDING', NULL, NULL, NULL, 0, NULL, '2026-03-16 12:32:58', '2026-03-16 12:32:58');

-- ----------------------------
-- Table structure for role
-- ----------------------------
DROP TABLE IF EXISTS `role`;
CREATE TABLE `role`  (
  `role_id` bigint(20) NOT NULL AUTO_INCREMENT COMMENT '角色ID',
  `role_label` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '角色标识',
  `role_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '角色名称',
  `sort` int(11) NOT NULL DEFAULT 0 COMMENT '排序',
  `status` tinyint(1) NOT NULL DEFAULT 0 COMMENT '0可用1不可用',
  `remark` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '备注',
  `create_time` datetime NOT NULL COMMENT '创建时间',
  `update_time` datetime NOT NULL COMMENT '更新时间',
  `parent_role_id` bigint(20) NOT NULL COMMENT '创建者ID',
  PRIMARY KEY (`role_id`) USING BTREE,
  INDEX `idx_parent_role_id`(`parent_role_id` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 4 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of role
-- ----------------------------
INSERT INTO `role` VALUES (1, 'SUPER_ADMIN', '超级管理员', 0, 0, '系统内置', '2026-03-06 19:05:58', '2026-03-06 19:05:58', 0);
INSERT INTO `role` VALUES (2, 'CONTENT_EDITOR', '内容编辑', 1, 0, '负责内容维护和上传', '2026-03-06 19:05:58', '2026-03-06 19:05:58', 1);
INSERT INTO `role` VALUES (3, 'REVIEWER', '审核员', 2, 0, '负责审核', '2026-03-06 19:05:58', '2026-03-06 19:05:58', 1);

-- ----------------------------
-- Table structure for role_to_menu
-- ----------------------------
DROP TABLE IF EXISTS `role_to_menu`;
CREATE TABLE `role_to_menu`  (
  `role_to_menu_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `role_id` bigint(20) NOT NULL,
  `menu_id` bigint(20) NOT NULL,
  PRIMARY KEY (`role_to_menu_id`) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 490 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of role_to_menu
-- ----------------------------
INSERT INTO `role_to_menu` VALUES (349, 1, 2);
INSERT INTO `role_to_menu` VALUES (350, 1, 3);
INSERT INTO `role_to_menu` VALUES (351, 1, 4);
INSERT INTO `role_to_menu` VALUES (352, 1, 5);
INSERT INTO `role_to_menu` VALUES (353, 1, 10);
INSERT INTO `role_to_menu` VALUES (354, 1, 11);
INSERT INTO `role_to_menu` VALUES (355, 1, 12);
INSERT INTO `role_to_menu` VALUES (356, 1, 13);
INSERT INTO `role_to_menu` VALUES (357, 1, 14);
INSERT INTO `role_to_menu` VALUES (358, 1, 15);
INSERT INTO `role_to_menu` VALUES (359, 1, 16);
INSERT INTO `role_to_menu` VALUES (360, 1, 20);
INSERT INTO `role_to_menu` VALUES (364, 1, 101);
INSERT INTO `role_to_menu` VALUES (365, 1, 102);
INSERT INTO `role_to_menu` VALUES (366, 1, 103);
INSERT INTO `role_to_menu` VALUES (367, 1, 104);
INSERT INTO `role_to_menu` VALUES (368, 1, 105);
INSERT INTO `role_to_menu` VALUES (369, 1, 111);
INSERT INTO `role_to_menu` VALUES (370, 1, 112);
INSERT INTO `role_to_menu` VALUES (371, 1, 121);
INSERT INTO `role_to_menu` VALUES (372, 1, 122);
INSERT INTO `role_to_menu` VALUES (373, 1, 123);
INSERT INTO `role_to_menu` VALUES (374, 1, 124);
INSERT INTO `role_to_menu` VALUES (375, 1, 125);
INSERT INTO `role_to_menu` VALUES (376, 1, 126);
INSERT INTO `role_to_menu` VALUES (377, 1, 131);
INSERT INTO `role_to_menu` VALUES (378, 1, 132);
INSERT INTO `role_to_menu` VALUES (379, 1, 133);
INSERT INTO `role_to_menu` VALUES (380, 1, 134);
INSERT INTO `role_to_menu` VALUES (381, 1, 135);
INSERT INTO `role_to_menu` VALUES (382, 1, 136);
INSERT INTO `role_to_menu` VALUES (383, 1, 137);
INSERT INTO `role_to_menu` VALUES (384, 1, 138);
INSERT INTO `role_to_menu` VALUES (385, 1, 141);
INSERT INTO `role_to_menu` VALUES (386, 1, 142);
INSERT INTO `role_to_menu` VALUES (387, 1, 143);
INSERT INTO `role_to_menu` VALUES (388, 1, 144);
INSERT INTO `role_to_menu` VALUES (389, 1, 145);
INSERT INTO `role_to_menu` VALUES (390, 1, 146);
INSERT INTO `role_to_menu` VALUES (391, 1, 147);
INSERT INTO `role_to_menu` VALUES (392, 1, 148);
INSERT INTO `role_to_menu` VALUES (398, 1, 156);
INSERT INTO `role_to_menu` VALUES (402, 1, 170);
INSERT INTO `role_to_menu` VALUES (403, 1, 171);
INSERT INTO `role_to_menu` VALUES (404, 1, 172);
INSERT INTO `role_to_menu` VALUES (412, 2, 12);
INSERT INTO `role_to_menu` VALUES (413, 2, 15);
INSERT INTO `role_to_menu` VALUES (416, 2, 105);
INSERT INTO `role_to_menu` VALUES (417, 2, 131);
INSERT INTO `role_to_menu` VALUES (418, 2, 133);
INSERT INTO `role_to_menu` VALUES (419, 2, 141);
INSERT INTO `role_to_menu` VALUES (420, 2, 143);
INSERT INTO `role_to_menu` VALUES (426, 2, 170);
INSERT INTO `role_to_menu` VALUES (427, 2, 171);
INSERT INTO `role_to_menu` VALUES (428, 2, 172);
INSERT INTO `role_to_menu` VALUES (443, 3, 13);
INSERT INTO `role_to_menu` VALUES (444, 3, 16);
INSERT INTO `role_to_menu` VALUES (446, 3, 105);
INSERT INTO `role_to_menu` VALUES (447, 3, 137);
INSERT INTO `role_to_menu` VALUES (448, 3, 138);
INSERT INTO `role_to_menu` VALUES (449, 3, 147);
INSERT INTO `role_to_menu` VALUES (450, 3, 148);
INSERT INTO `role_to_menu` VALUES (458, 1, 173);
INSERT INTO `role_to_menu` VALUES (459, 1, 174);
INSERT INTO `role_to_menu` VALUES (460, 1, 175);
INSERT INTO `role_to_menu` VALUES (461, 1, 176);
INSERT INTO `role_to_menu` VALUES (462, 1, 177);
INSERT INTO `role_to_menu` VALUES (463, 1, 178);
INSERT INTO `role_to_menu` VALUES (464, 1, 179);
INSERT INTO `role_to_menu` VALUES (465, 1, 180);
INSERT INTO `role_to_menu` VALUES (466, 1, 181);
INSERT INTO `role_to_menu` VALUES (473, 1, 182);
INSERT INTO `role_to_menu` VALUES (474, 1, 183);
INSERT INTO `role_to_menu` VALUES (475, 1, 184);
INSERT INTO `role_to_menu` VALUES (476, 1, 185);
INSERT INTO `role_to_menu` VALUES (477, 1, 186);
INSERT INTO `role_to_menu` VALUES (478, 1, 187);
INSERT INTO `role_to_menu` VALUES (479, 1, 188);
INSERT INTO `role_to_menu` VALUES (480, 1, 189);
INSERT INTO `role_to_menu` VALUES (484, 1, 190);
INSERT INTO `role_to_menu` VALUES (485, 1, 191);
INSERT INTO `role_to_menu` VALUES (487, 2, 190);
INSERT INTO `role_to_menu` VALUES (488, 2, 191);

-- ----------------------------
-- Table structure for series_episode
-- ----------------------------
DROP TABLE IF EXISTS `series_episode`;
CREATE TABLE `series_episode`  (
  `episode_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `content_id` bigint(20) NOT NULL,
  `season_id` bigint(20) NOT NULL,
  `episode_no` int(11) NOT NULL COMMENT '集号，从1开始',
  `sort_order` int(11) NULL DEFAULT NULL COMMENT '手动排序值，从1开始',
  `episode_title` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `episode_desc` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `duration_seconds` int(11) NULL DEFAULT NULL,
  `publish_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT/PENDING_REVIEW/APPROVED/REJECTED/ONLINE/OFFLINE',
  `latest_review_status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'NONE',
  `is_vip_only` tinyint(4) NOT NULL DEFAULT 0,
  `trial_seconds` int(11) NOT NULL DEFAULT 300,
  `max_source_resolution` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `first_air_date` date NULL DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  `remark` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL COMMENT '绑定视频md5，逗号分隔',
  PRIMARY KEY (`episode_id`) USING BTREE,
  UNIQUE INDEX `uk_episode_no`(`season_id` ASC, `episode_no` ASC) USING BTREE,
  INDEX `idx_episode_content`(`content_id` ASC, `season_id` ASC) USING BTREE,
  INDEX `idx_episode_status`(`publish_status` ASC) USING BTREE,
  INDEX `idx_episode_sort`(`season_id` ASC, `sort_order` ASC) USING BTREE,
  CONSTRAINT `fk_series_episode_content` FOREIGN KEY (`content_id`) REFERENCES `content` (`content_id`) ON DELETE RESTRICT ON UPDATE RESTRICT,
  CONSTRAINT `fk_series_episode_season` FOREIGN KEY (`season_id`) REFERENCES `series_season` (`season_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '电视剧集表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of series_episode
-- ----------------------------

-- ----------------------------
-- Table structure for series_season
-- ----------------------------
DROP TABLE IF EXISTS `series_season`;
CREATE TABLE `series_season`  (
  `season_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `content_id` bigint(20) NOT NULL COMMENT '关联content(content_type=SERIES)',
  `season_no` int(11) NOT NULL COMMENT '第几季，从1开始',
  `season_title` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `season_desc` text CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `release_year` smallint(6) NULL DEFAULT NULL,
  `expected_episodes` int(11) NULL DEFAULT NULL,
  `status` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE/ARCHIVED',
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`season_id`) USING BTREE,
  UNIQUE INDEX `uk_series_season_no`(`content_id` ASC, `season_no` ASC) USING BTREE,
  INDEX `idx_series_season_content`(`content_id` ASC) USING BTREE,
  CONSTRAINT `fk_series_season_content` FOREIGN KEY (`content_id`) REFERENCES `content` (`content_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '电视剧季表' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of series_season
-- ----------------------------

-- ----------------------------
-- Table structure for upload_task
-- ----------------------------
DROP TABLE IF EXISTS `upload_task`;
CREATE TABLE `upload_task`  (
  `task_id` bigint(20) NOT NULL AUTO_INCREMENT,
  `task_name` varchar(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `uploader_admin_id` bigint(20) NOT NULL,
  `owner_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL COMMENT 'CONTENT/EPISODE',
  `owner_id` bigint(20) NOT NULL,
  `include_video` tinyint(4) NOT NULL DEFAULT 1,
  `include_subtitle` tinyint(4) NOT NULL DEFAULT 1,
  `include_audio` tinyint(4) NOT NULL DEFAULT 1,
  `default_tag_video` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '视频',
  `default_tag_subtitle` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '字幕',
  `default_tag_audio` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '音轨',
  `default_tag_unknown` varchar(32) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '未知',
  `max_resolution_label` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT '4K' COMMENT '上传指定最高档',
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'RUNNING' COMMENT 'RUNNING/SUCCESS/FAILED/PARTIAL',
  `total_files` int(11) NULL DEFAULT 0,
  `success_files` int(11) NULL DEFAULT 0,
  `fail_files` int(11) NULL DEFAULT 0,
  `error_message` varchar(1000) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`task_id`) USING BTREE,
  INDEX `idx_upload_task_owner`(`owner_type` ASC, `owner_id` ASC) USING BTREE,
  INDEX `idx_upload_task_status`(`status` ASC) USING BTREE
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '上传任务（支持文件夹策略）' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of upload_task
-- ----------------------------

-- ----------------------------
-- Table structure for upload_task_file
-- ----------------------------
DROP TABLE IF EXISTS `upload_task_file`;
CREATE TABLE `upload_task_file`  (
  `id` bigint(20) NOT NULL AUTO_INCREMENT,
  `task_id` bigint(20) NOT NULL,
  `relative_path` varchar(600) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL,
  `detected_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT 'UNKNOWN' COMMENT 'VIDEO/SUBTITLE/AUDIO/UNKNOWN',
  `include_flag` tinyint(4) NOT NULL DEFAULT 1,
  `mapped_owner_type` varchar(16) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `mapped_owner_id` bigint(20) NULL DEFAULT NULL,
  `status` varchar(20) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/SUCCESS/FAILED/SKIPPED',
  `message` varchar(500) CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci NULL DEFAULT NULL,
  `asset_id` bigint(20) NULL DEFAULT NULL,
  `create_time` datetime NOT NULL DEFAULT current_timestamp(),
  `update_time` datetime NOT NULL DEFAULT current_timestamp() ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`) USING BTREE,
  INDEX `idx_upload_task_file_task`(`task_id` ASC) USING BTREE,
  INDEX `idx_upload_task_file_status`(`status` ASC) USING BTREE,
  CONSTRAINT `fk_upload_task_file_task` FOREIGN KEY (`task_id`) REFERENCES `upload_task` (`task_id`) ON DELETE RESTRICT ON UPDATE RESTRICT
) ENGINE = InnoDB AUTO_INCREMENT = 1 CHARACTER SET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT = '上传任务文件明细' ROW_FORMAT = Dynamic;

-- ----------------------------
-- Records of upload_task_file
-- ----------------------------

SET FOREIGN_KEY_CHECKS = 1;
