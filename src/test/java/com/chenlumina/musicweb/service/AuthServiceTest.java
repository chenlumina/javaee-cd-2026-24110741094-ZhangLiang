package com.chenlumina.musicweb.service;

import com.chenlumina.musicweb.util.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 注册参数校验：非法输入应在碰数据库之前被拒绝 */
class AuthServiceTest {

    private final AuthService auth = new AuthService();

    @Test
    void registerRejectsShortUsername() {
        ApiException e = assertThrows(ApiException.class, () -> auth.register("ab", "secret123"));
        assertEquals(400, e.getCode());
    }

    @Test
    void registerRejectsUsernameWithSpecialChars() {
        ApiException e = assertThrows(ApiException.class, () -> auth.register("a b!", "secret123"));
        assertEquals(400, e.getCode());
    }

    @Test
    void registerRejectsShortPassword() {
        ApiException e = assertThrows(ApiException.class, () -> auth.register("valid_user", "12345"));
        assertEquals(400, e.getCode());
    }

    @Test
    void loginRejectsBlankCredentials() {
        ApiException e = assertThrows(ApiException.class, () -> auth.login("", ""));
        assertEquals(401, e.getCode());
    }
}
