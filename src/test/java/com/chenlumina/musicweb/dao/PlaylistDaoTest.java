package com.chenlumina.musicweb.dao;

import com.chenlumina.musicweb.entity.Playlist;
import com.chenlumina.musicweb.entity.ShelfStatus;
import com.chenlumina.musicweb.entity.Tag;
import com.chenlumina.musicweb.entity.Track;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** PlaylistDao 的动态 SQL 拼接、参数绑定与行映射（JDK 动态代理桩，不连库） */
class PlaylistDaoTest {

    private static final String COLS =
            "p.id, p.title, p.description, p.cover_url, p.status, p.favorite_count, p.created_at, p.updated_at";

    private final PlaylistDao dao = new PlaylistDao();

    private static JdbcStub dbWithRow() {
        LocalDateTime created = LocalDateTime.of(2026, 10, 26, 9, 0, 0);
        LocalDateTime updated = LocalDateTime.of(2026, 12, 28, 8, 0, 0);
        return new JdbcStub().row(
                "id", 3L, "title", "清晨鸟鸣", "description", "林间的第一缕鸟叫",
                "cover_url", "/javaee-cd/covers/1b0c9f0e-2c4d-4e6f-9a1b-2c3d4e5f6a7b.jpg",
                "status", "ONLINE", "favorite_count", 15,
                "created_at", created, "updated_at", updated);
    }

    // ---------- 前台查询：标签筛选 + 上架过滤 + 分页 ----------

    @Test
    void searchWithTagBindsStatusTagSizeAndOffset() throws SQLException {
        JdbcStub db = dbWithRow();

        List<Playlist> list = dao.search(db.connection(), ShelfStatus.ONLINE, " 雨声 ", 2, 5);

        JdbcStub.Call c = db.single();
        assertEquals("select distinct " + COLS + " from playlists p "
                + "left join playlist_tag pt on pt.playlist_id = p.id "
                + "left join tags t on t.id = pt.tag_id "
                + "where p.status = ? and t.name = ? order by p.id desc limit ? offset ?", c.sql);
        // 标签值去空格后走占位符，page=2,size=5 -> offset 5
        assertEquals(Arrays.<Object>asList("ONLINE", "雨声", 5, 5), c.paramsInOrder());
        assertEquals(1, list.size());
    }

    @Test
    void searchWithoutTagHasNoTagCondition() throws SQLException {
        JdbcStub db = dbWithRow();

        dao.search(db.connection(), ShelfStatus.ONLINE, "   ", 1, 8);

        JdbcStub.Call c = db.single();
        assertTrue(c.sql.endsWith("where p.status = ? order by p.id desc limit ? offset ?"), c.sql);
        assertEquals(Arrays.<Object>asList("ONLINE", 8, 0), c.paramsInOrder());
    }

    @Test
    void searchMapsAllPlaylistColumns() throws SQLException {
        JdbcStub db = dbWithRow();

        Playlist p = dao.search(db.connection(), ShelfStatus.ONLINE, null, 1, 10).get(0);

        assertEquals(3L, p.getId());
        assertEquals("清晨鸟鸣", p.getTitle());
        assertEquals("林间的第一缕鸟叫", p.getDescription());
        assertEquals("/javaee-cd/covers/1b0c9f0e-2c4d-4e6f-9a1b-2c3d4e5f6a7b.jpg", p.getCoverUrl());
        assertEquals(ShelfStatus.ONLINE, p.getStatus());
        assertEquals(15, p.getFavoriteCount());
        assertEquals(LocalDateTime.of(2026, 10, 26, 9, 0, 0), p.getCreatedAt());
        assertEquals(LocalDateTime.of(2026, 12, 28, 8, 0, 0), p.getUpdatedAt());
    }

    @Test
    void countDistinctsPlaylistIdsAndBindsTag() throws SQLException {
        JdbcStub db = new JdbcStub().row("cnt", 4L);

        long total = dao.count(db.connection(), ShelfStatus.ONLINE, "雨声");

        JdbcStub.Call c = db.single();
        assertEquals("select count(distinct p.id) from playlists p "
                + "left join playlist_tag pt on pt.playlist_id = p.id "
                + "left join tags t on t.id = pt.tag_id where p.status = ? and t.name = ?", c.sql);
        assertEquals(Arrays.<Object>asList("ONLINE", "雨声"), c.paramsInOrder());
        assertEquals(4L, total);

        JdbcStub noTag = new JdbcStub().row("cnt", 9L);
        assertEquals(9L, dao.count(noTag.connection(), ShelfStatus.ONLINE, ""));
        assertTrue(noTag.single().sql.endsWith("where p.status = ?"));
    }

    // ---------- 详情 / 批量 ----------

    @Test
    void findOnlineByIdAddsOnlineConditionAndReturnsNullWhenMissing() throws SQLException {
        JdbcStub hit = dbWithRow();
        Playlist p = dao.findOnlineById(hit.connection(), 3L);
        assertNotNull(p);
        assertEquals("select " + COLS + " from playlists p where p.id = ? and p.status = 'ONLINE'",
                hit.single().sql);
        assertEquals(List.of(3L), hit.single().paramsInOrder());

        JdbcStub miss = new JdbcStub();
        assertNull(dao.findOnlineById(miss.connection(), 99L));
    }

    @Test
    void findByIdsGeneratesOnePlaceholderPerIdAndSkipsEmptyInput() throws SQLException {
        JdbcStub db = dbWithRow();
        dao.findByIds(db.connection(), List.of(3L, 1L, 9L));

        JdbcStub.Call c = db.single();
        assertEquals("select " + COLS + " from playlists p where p.id in (?,?,?)", c.sql);
        assertEquals(List.of(3L, 1L, 9L), c.paramsInOrder());

        JdbcStub empty = new JdbcStub();
        assertTrue(dao.findByIds(empty.connection(), Collections.emptyList()).isEmpty());
        assertEquals(0, empty.calls.size(), "空 id 列表不该发 SQL");
    }

    @Test
    void existsUsesLimitOneAndBindsId() throws SQLException {
        JdbcStub db = new JdbcStub().row("one", 1);
        assertTrue(dao.exists(db.connection(), 6L));
        assertEquals("select 1 from playlists where id = ? limit 1", db.single().sql);
        assertEquals(List.of(6L), db.single().paramsInOrder());
    }

    // ---------- 后台查询：关键字 + 状态动态拼 where ----------

    @Test
    void searchAdminBindsStatusLoweredKeywordAndPaging() throws SQLException {
        JdbcStub db = dbWithRow();

        dao.searchAdmin(db.connection(), " 雨 ", ShelfStatus.OFFLINE, 1, 10);

        JdbcStub.Call c = db.single();
        assertEquals("select " + COLS + " from playlists p"
                + " where 1=1 and p.status = ? and lower(p.title) like ?"
                + " order by p.id desc limit ? offset ?", c.sql);
        // 关键字拼成 %雨% 走占位符，不直接进 SQL 文本
        assertEquals(Arrays.<Object>asList("OFFLINE", "%雨%", 10, 0), c.paramsInOrder());
    }

    @Test
    void searchAdminWithoutFiltersKeepsWhereOneEqualsOne() throws SQLException {
        JdbcStub db = dbWithRow();

        dao.searchAdmin(db.connection(), null, null, 3, 20);

        JdbcStub.Call c = db.single();
        assertEquals("select " + COLS + " from playlists p where 1=1 order by p.id desc limit ? offset ?", c.sql);
        assertEquals(Arrays.<Object>asList(20, 40), c.paramsInOrder());

        JdbcStub cnt = new JdbcStub().row("cnt", 7L);
        assertEquals(7L, dao.countAdmin(cnt.connection(), "  ", null));
        assertEquals("select count(*) from playlists p where 1=1", cnt.single().sql);
    }

    // ---------- 写操作 ----------

    @Test
    void insertReturnsGeneratedKeyAndBindsAllColumns() throws SQLException {
        JdbcStub db = new JdbcStub().generatedKey(42L);
        Playlist p = new Playlist();
        p.setTitle("新歌单");
        p.setDescription("草稿");
        p.setCoverUrl("/javaee-cd/covers/x.jpg");
        p.setStatus(ShelfStatus.OFFLINE);
        p.setFavoriteCount(0);

        long id = dao.insert(db.connection(), p);

        assertEquals(42L, id);
        assertEquals(42L, p.getId());
        JdbcStub.Call c = db.single();
        assertEquals("insert into playlists (title, description, cover_url, status, favorite_count, "
                + "created_at, updated_at) values (?, ?, ?, ?, ?, now(), now())", c.sql);
        assertEquals(Arrays.<Object>asList("新歌单", "草稿", "/javaee-cd/covers/x.jpg", "OFFLINE", 0),
                c.paramsInOrder());
    }

    @Test
    void updateOnlyTouchesContentColumns() throws SQLException {
        JdbcStub db = new JdbcStub();
        Playlist p = new Playlist();
        p.setId(8L);
        p.setTitle("改名");
        p.setDescription("改描述");
        p.setCoverUrl(null);

        dao.update(db.connection(), p);

        JdbcStub.Call c = db.single();
        assertEquals("update playlists set title = ?, description = ?, cover_url = ?, updated_at = now() "
                + "where id = ?", c.sql);
        assertEquals(Arrays.<Object>asList("改名", "改描述", null, 8L), c.paramsInOrder());
    }

    @Test
    void updateStatusBindsEnumName() throws SQLException {
        JdbcStub db = new JdbcStub();
        dao.updateStatus(db.connection(), 8L, ShelfStatus.ONLINE);

        JdbcStub.Call c = db.single();
        assertEquals("update playlists set status = ?, updated_at = now() where id = ?", c.sql);
        assertEquals(Arrays.<Object>asList("ONLINE", 8L), c.paramsInOrder());
    }

    @Test
    void adjustFavoriteCountUsesAtomicPlusMinus() throws SQLException {
        JdbcStub inc = new JdbcStub();
        dao.adjustFavoriteCount(inc.connection(), 7L, 1);
        assertEquals("update playlists set favorite_count = favorite_count + ? where id = ?",
                inc.single().sql);
        assertEquals(Arrays.<Object>asList(1, 7L), inc.single().paramsInOrder());

        JdbcStub dec = new JdbcStub();
        dao.adjustFavoriteCount(dec.connection(), 7L, -1);
        // 写的是 favorite_count = favorite_count + (?) 而不是先读再写，乐观锁不丢更新
        assertTrue(dec.single().sql.contains("favorite_count = favorite_count + ?"));
        assertEquals(Arrays.<Object>asList(-1, 7L), dec.single().paramsInOrder());
    }

    // ---------- 关联表整体替换 / 批量读 ----------

    @Test
    void replaceTagsDeletesOldRowsThenBatchInsertsPairs() throws SQLException {
        JdbcStub db = new JdbcStub();
        dao.replaceTags(db.connection(), 9L, List.of(2L, 5L));

        assertEquals(2, db.calls.size());
        JdbcStub.Call del = db.calls.get(0);
        assertEquals("delete from playlist_tag where playlist_id = ?", del.sql);
        assertEquals(List.of(9L), del.paramsInOrder());

        JdbcStub.Call ins = db.calls.get(1);
        assertEquals("insert into playlist_tag (playlist_id, tag_id) values (?, ?)", ins.sql);
        assertEquals(2, ins.addBatchCalls);
        assertEquals(1, ins.executeBatchCalls);
        assertEquals(2, ins.batch.size());
        assertEquals(Arrays.<Object>asList(9L, 2L), new java.util.ArrayList<>(ins.batch.get(0).values()));
        assertEquals(Arrays.<Object>asList(9L, 5L), new java.util.ArrayList<>(ins.batch.get(1).values()));

        // 清空标签时只删不插
        JdbcStub only = new JdbcStub();
        dao.replaceTags(only.connection(), 9L, Collections.emptyList());
        assertEquals(1, only.calls.size());
    }

    @Test
    void replaceTracksRenumbersBySubmittedOrderInOneBatch() throws SQLException {
        Track t1 = new Track();
        t1.setTrackNo(1);
        t1.setTitle("屋檐滴雨");
        t1.setDurationSec(1800);
        Track t2 = new Track();
        t2.setTrackNo(2);
        t2.setTitle("雨打芭蕉");
        t2.setDurationSec(2400);

        JdbcStub db = new JdbcStub();
        dao.replaceTracks(db.connection(), 9L, List.of(t1, t2));

        JdbcStub.Call ins = db.calls.get(1);
        assertEquals("insert into tracks (playlist_id, track_no, title, duration_sec, created_at) "
                + "values (?, ?, ?, ?, now())", ins.sql);
        assertEquals(2, ins.addBatchCalls);
        assertEquals(Arrays.<Object>asList(9L, 1, "屋檐滴雨", 1800),
                new java.util.ArrayList<>(ins.batch.get(0).values()));
        assertEquals(Arrays.<Object>asList(9L, 2, "雨打芭蕉", 2400),
                new java.util.ArrayList<>(ins.batch.get(1).values()));
    }

    @Test
    void tagsOfReadsColumnsByIndexAndGroupsByPlaylist() throws SQLException {
        JdbcStub db = new JdbcStub()
                .row("playlist_id", 1L, "id", 1L, "name", "雨声", "sort_order", 1)
                .row("playlist_id", 1L, "id", 8L, "name", "夜晚", "sort_order", 8)
                .row("playlist_id", 5L, "id", 5L, "name", "海浪", "sort_order", 5);

        Map<Long, List<Tag>> tags = dao.tagsOf(db.connection(), List.of(1L, 5L));

        JdbcStub.Call c = db.single();
        assertEquals("select pt.playlist_id, t.id, t.name, t.sort_order "
                + "from playlist_tag pt join tags t on t.id = pt.tag_id "
                + "where pt.playlist_id in (?,?) "
                + "order by pt.playlist_id asc, t.sort_order asc, t.id asc", c.sql);
        assertEquals(List.of(1L, 5L), c.paramsInOrder());

        assertEquals(2, tags.get(1L).size());
        assertEquals("雨声", tags.get(1L).get(0).getName());
        assertEquals(8, tags.get(1L).get(1).getSortOrder());
        assertEquals(1, tags.get(5L).size());
        assertEquals("海浪", tags.get(5L).get(0).getName());
    }

    @Test
    void tracksOfBindsPlaylistIdAndMapsColumns() throws SQLException {
        JdbcStub db = new JdbcStub()
                .row("id", 11L, "track_no", 1, "title", "屋檐滴雨", "duration_sec", 1800)
                .row("id", 12L, "track_no", 2, "title", "雨打芭蕉", "duration_sec", 2400);

        List<Track> tracks = dao.tracksOf(db.connection(), 9L);

        JdbcStub.Call c = db.single();
        assertEquals("select id, track_no, title, duration_sec from tracks "
                + "where playlist_id = ? order by track_no asc, id asc", c.sql);
        assertEquals(List.of(9L), c.paramsInOrder());
        assertEquals(2, tracks.size());
        assertEquals(11L, tracks.get(0).getId());
        assertEquals(1, tracks.get(0).getTrackNo());
        assertEquals("雨打芭蕉", tracks.get(1).getTitle());
        assertEquals(2400, tracks.get(1).getDurationSec());
    }
}
