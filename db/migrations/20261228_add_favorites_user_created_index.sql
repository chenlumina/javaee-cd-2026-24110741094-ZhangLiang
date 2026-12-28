-- 2026-12-28 favorites 补 (user_id, created_at) 复合索引
-- 适用：已经用旧版 db/init.sql 建过库的环境；只改索引，不重建表、不动数据
-- 执行一次即可：mysql -u<数据库用户名> -p music_web < db/migrations/20261228_add_favorites_user_created_index.sql
-- 新库直接跑 db/init.sql 就已经带这个索引，不用再执行本文件
-- 说明：复合索引最左前缀就是 user_id，原来的单列 idx_fav_user 被它覆盖，一并删掉（MySQL 8 加/删二级索引都是在线 DDL）
ALTER TABLE favorites
  ADD INDEX idx_fav_user_created (user_id, created_at),
  DROP INDEX idx_fav_user;

-- 回滚（真要退回去再执行）：
-- ALTER TABLE favorites
--   ADD INDEX idx_fav_user (user_id),
--   DROP INDEX idx_fav_user_created;
