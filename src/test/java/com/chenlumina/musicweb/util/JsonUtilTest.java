package com.chenlumina.musicweb.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** 统一响应封装：code/message/data 约定 */
class JsonUtilTest {

    @Test
    void okWrapsDataWithCodeZero() {
        JsonUtil.Resp r = JsonUtil.Resp.ok("hello");
        assertEquals(0, r.getCode());
        assertEquals("ok", r.getMessage());
        assertEquals("hello", r.getData());
    }

    @Test
    void errorCarriesCodeAndNoData() {
        JsonUtil.Resp r = JsonUtil.Resp.error(404, "歌单不存在或已下架");
        assertEquals(404, r.getCode());
        assertNull(r.getData());
    }
}
