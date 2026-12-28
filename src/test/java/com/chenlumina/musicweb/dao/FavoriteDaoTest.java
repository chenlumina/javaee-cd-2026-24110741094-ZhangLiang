package com.chenlumina.musicweb.dao;

import com.chenlumina.musicweb.entity.Favorite;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** FavoriteDao 的 SQL 与参数绑定（JDK 动态代理桩，不连库） */
class FavoriteDaoTest {

    private final FavoriteDao dao = new FavoriteDao();

    @Test
    void existsBindsUserAndPlaylistAndReturnsTrueWhenRowFound() throws SQLException {
        JdbcStub db = new JdbcStub().row("one", 1);
        assertTrue(dao.exists(db.connection(), 7L, 3L));

        JdbcStub.Call c = db.single();
        assertEquals("select 1 from favorites where user_id = ? and playlist_id = ? limit 1", c.sql);
        assertEquals(Arrays.asList(7L, 3L), c.paramsInOrder());
        assertEquals(1, c.executeQueryCalls);
    }

    @Test
    void existsReturnsFalseWhenNoRow() throws SQLException {
        JdbcStub db = new JdbcStub();
        assertFalse(dao.exists(db.connection(), 7L, 3L));
        assertEquals(1, db.calls.size());
    }

    @Test
    void insertBindsUserIdAndPlaylistId() throws SQLException {
        JdbcStub db = new JdbcStub();
        dao.insert(db.connection(), 5L, 11L);

        JdbcStub.Call c = db.single();
        assertEquals("insert into favorites (user_id, playlist_id, created_at) values (?, ?, now())", c.sql);
        assertEquals(Arrays.asList(5L, 11L), c.paramsInOrder());
        assertEquals(1, c.executeUpdateCalls);
    }

    @Test
    void deleteReturnsAffectedRowsSoCallerCanTellNotFavorited() throws SQLException {
        JdbcStub removed = new JdbcStub().updateCount(1);
        assertEquals(1, dao.delete(removed.connection(), 5L, 11L));
        JdbcStub.Call c = removed.single();
        assertEquals("delete from favorites where user_id = ? and playlist_id = ?", c.sql);
        assertEquals(Arrays.asList(5L, 11L), c.paramsInOrder());

        JdbcStub notFound = new JdbcStub().updateCount(0);
        assertEquals(0, dao.delete(notFound.connection(), 5L, 11L));
    }

    @Test
    void pageByUserBindsUserSizeAndOffsetAndMapsRows() throws SQLException {
        LocalDateTime t2 = LocalDateTime.of(2026, 12, 28, 10, 30, 0);
        LocalDateTime t1 = LocalDateTime.of(2026, 12, 27, 9, 0, 0);
        JdbcStub db = new JdbcStub()
                .row("id", 101L, "user_id", 5L, "playlist_id", 3L, "created_at", t2)
                .row("id", 100L, "user_id", 5L, "playlist_id", 1L, "created_at", t1);

        List<Favorite> list = dao.pageByUser(db.connection(), 5L, 2, 2);

        JdbcStub.Call c = db.single();
        assertEquals("select id, user_id, playlist_id, created_at from favorites "
                + "where user_id = ? order by created_at desc, id desc limit ? offset ?", c.sql);
        // page=2,size=2 -> limit 2 offset 2
        assertEquals(Arrays.<Object>asList(5L, 2, 2), c.paramsInOrder());

        assertEquals(2, list.size());
        assertEquals(101L, list.get(0).getId());
        assertEquals(5L, list.get(0).getUserId());
        assertEquals(3L, list.get(0).getPlaylistId());
        assertEquals(t2, list.get(0).getCreatedAt());
        assertEquals(1L, list.get(1).getPlaylistId());
        assertEquals(t1, list.get(1).getCreatedAt());
    }

    @Test
    void pageByUserNeverSendsNegativeOffset() throws SQLException {
        JdbcStub db = new JdbcStub();
        dao.pageByUser(db.connection(), 5L, 0, 10);
        // page 从 1 起，传 0 也得兜底成 offset 0，不能拼出负数
        assertEquals(Arrays.<Object>asList(5L, 10, 0), db.single().paramsInOrder());
    }

    @Test
    void countByUserBindsUserIdAndReadsFirstColumn() throws SQLException {
        JdbcStub db = new JdbcStub().row("c", 4L);
        assertEquals(4L, dao.countByUser(db.connection(), 9L));

        JdbcStub.Call c = db.single();
        assertEquals("select count(*) from favorites where user_id = ?", c.sql);
        assertEquals(List.of(9L), c.paramsInOrder());
    }
}
