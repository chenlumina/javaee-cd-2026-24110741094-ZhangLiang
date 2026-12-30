-- music_web 种子数据（在 db/init.sql 之后执行一次）
-- 歌单 / 曲目 / 标签 / 推荐位与两个种子账号（admin、test01；password_hash 为 BCrypt 摘要，不含明文）
-- 有唯一约束（users.username、tags.name），重复执行会报重复键；要重灌数据请先重跑 db/init.sql 再执行本文件
SET NAMES utf8mb4;
USE music_web;

INSERT INTO users (username, password_hash, role) VALUES
('admin', '$2b$10$vtC9psVVFWpv73VXY2jS2eRo8JgKK4qBeSND1j7TdasnIrlE6Qy12', 'ADMIN'),
('test01', '$2b$10$OWouvFrDVDEvgY9oa0a8MOJmEX6n9V1k0IcE5f7yQ3VILqJifJDAy', 'USER');

INSERT INTO tags (name, sort_order) VALUES
('雨声',1),('溪流',2),('鸟鸣',3),('森林',4),('海浪',5),('篝火',6),('白噪音',7),('夜晚',8);

INSERT INTO playlists (title, description, status, favorite_count) VALUES
('雨夜读书','淅淅沥沥的雨声伴你翻过每一页','ONLINE',12),
('山间溪流','清冽的溪水从卵石上流过','ONLINE',8),
('清晨鸟鸣','林间的第一缕鸟叫，唤醒清醒的一天','ONLINE',15),
('深林漫步','参天古木间的风声与叶响','ONLINE',5),
('海浪拍岸','潮起潮落，思绪随浪放空','ONLINE',20),
('篝火之夜','木柴噼啪作响的温暖夜晚','ONLINE',9),
('午后细雨','适合小憩的温柔雨声','ONLINE',3),
('星空营地','旷野、帐篷与远处的虫鸣','ONLINE',7),
('雷雨实验','暴雨与雷鸣的白噪音采样（内部测试）','OFFLINE',0);

INSERT INTO tracks (playlist_id, track_no, title, duration_sec) VALUES
(1,1,'屋檐滴雨',1800),(1,2,'雨打芭蕉',2400),(1,3,'远雷阵阵',2000),
(2,1,'浅滩流水',1800),(2,2,'溪谷回声',2100),
(3,1,'黎明第一声',900),(3,2,'林间合唱',1500),(3,3,'枝头对话',1200),
(4,1,'针叶林风',2400),(4,2,'落叶小径',1800),
(5,1,'平缓浪潮',2700),(5,2,'礁石浪花',1500),(5,3,'退潮时分',2100),
(6,1,'火星噼啪',1200),(6,2,'柴堆低语',1800),
(7,1,'细雨绵绵',3600),
(8,1,'营灯摇曳',1500),(8,2,'虫鸣四野',2400),
(9,1,'雷暴采样',900);

INSERT INTO playlist_tag (playlist_id, tag_id) VALUES
(1,1),(1,8),(2,2),(2,4),(3,3),(3,4),(4,4),(5,5),(5,7),(6,6),(6,8),(7,1),(7,7),(8,6),(8,8),(9,1),(9,7);

INSERT INTO recommendations (title, image_url, playlist_id, sort_order, enabled) VALUES
('今日主打·海浪拍岸', NULL, 5, 1, 1),
('助眠精选·雨夜读书', NULL, 1, 2, 1),
('即将上线·白噪音专栏', NULL, NULL, 3, 0);

-- 数据校验：灌完种子后执行，四行结果应为 playlists=9、tracks=19、tags=8、recommendations=3
-- （对不上说明 seed 没跑完或跑重了；本地手工加过数据的库数字会比这大，属正常）
SELECT COUNT(*) AS playlists FROM playlists;
SELECT COUNT(*) AS tracks FROM tracks;
SELECT COUNT(*) AS tags FROM tags;
SELECT COUNT(*) AS recommendations FROM recommendations;
