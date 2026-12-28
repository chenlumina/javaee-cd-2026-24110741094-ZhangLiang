-- music_web 建库建表脚本（结构 + 索引，不含数据）
-- 含 7 张表、唯一约束与索引；可重复执行（会 DROP 并重建全部表）
-- 种子数据在 db/seed.sql，执行顺序：db/init.sql -> db/seed.sql
SET NAMES utf8mb4;
CREATE DATABASE IF NOT EXISTS music_web DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE music_web;

DROP TABLE IF EXISTS recommendations;
DROP TABLE IF EXISTS favorites;
DROP TABLE IF EXISTS playlist_tag;
DROP TABLE IF EXISTS tracks;
DROP TABLE IF EXISTS tags;
DROP TABLE IF EXISTS playlists;
DROP TABLE IF EXISTS users;

CREATE TABLE users (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  role VARCHAR(20) NOT NULL DEFAULT 'USER' COMMENT 'USER=注册用户 ADMIN=运营管理员',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT uq_username UNIQUE (username)
) COMMENT='用户';

CREATE TABLE playlists (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  title VARCHAR(100) NOT NULL,
  description TEXT,
  cover_url VARCHAR(255),
  status VARCHAR(20) NOT NULL DEFAULT 'ONLINE' COMMENT 'ONLINE=上架 OFFLINE=下架',
  favorite_count INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  KEY idx_status (status)
) COMMENT='歌单';

CREATE TABLE tracks (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  playlist_id BIGINT NOT NULL,
  track_no INT NOT NULL DEFAULT 1,
  title VARCHAR(100) NOT NULL,
  duration_sec INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_track_playlist FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE
) COMMENT='曲目';

CREATE TABLE tags (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  name VARCHAR(50) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT uq_tag_name UNIQUE (name)
) COMMENT='标签';

CREATE TABLE playlist_tag (
  playlist_id BIGINT NOT NULL,
  tag_id BIGINT NOT NULL,
  PRIMARY KEY (playlist_id, tag_id),
  CONSTRAINT fk_pt_playlist FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE,
  CONSTRAINT fk_pt_tag FOREIGN KEY (tag_id) REFERENCES tags(id)
) COMMENT='歌单-标签关联';

CREATE TABLE favorites (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  playlist_id BIGINT NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_fav_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
  CONSTRAINT fk_fav_playlist FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE CASCADE,
  CONSTRAINT uq_user_playlist UNIQUE (user_id, playlist_id)
) COMMENT='收藏';
-- 我的收藏按用户 + 时间倒序分页查（where user_id = ? order by created_at desc, id desc），
-- 复合索引 (user_id, created_at) 比单列 created_at 更贴这个查询，也顶掉了原来的单列 user_id 索引
CREATE INDEX idx_fav_user_created ON favorites(user_id, created_at);

CREATE TABLE recommendations (
  id BIGINT PRIMARY KEY AUTO_INCREMENT,
  title VARCHAR(100) NOT NULL,
  image_url VARCHAR(255),
  playlist_id BIGINT,
  sort_order INT NOT NULL DEFAULT 0,
  enabled TINYINT(1) NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  CONSTRAINT fk_rec_playlist FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON DELETE SET NULL
) COMMENT='推荐位';


