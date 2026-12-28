package com.chenlumina.musicweb.service;

import com.chenlumina.musicweb.dao.UserDao;
import com.chenlumina.musicweb.entity.User;
import com.chenlumina.musicweb.util.ApiException;
import com.chenlumina.musicweb.util.DbUtil;
import org.mindrot.jbcrypt.BCrypt;

import java.util.regex.Pattern;

/** 注册登录业务；登录失败统一文案不泄露账号是否存在（开发手册 5.5） */
public class AuthService {

    private static final Pattern USERNAME = Pattern.compile("^[A-Za-z0-9_]{3,20}$");

    /** 用于用户不存在时空跑 BCrypt，抹平响应耗时差异，防时序探测 */
    private static final String DUMMY_HASH = BCrypt.hashpw("timing", BCrypt.gensalt(4));

    private final UserDao userDao = new UserDao();

    public User register(String username, String password) {
        // 格式校验放在最前面，不合法就不碰数据库；也是单测里直接 new AuthService() 就能跑的原因
        if (username == null || !USERNAME.matcher(username).matches()) {
            throw new ApiException(400, "用户名须为 3-20 位字母/数字/下划线");
        }
        if (password == null || password.length() < 6 || password.length() > 64) {
            throw new ApiException(400, "密码长度须为 6-64 位");
        }
        try {
            return DbUtil.inTransaction(conn -> {
                if (userDao.existsByUsername(conn, username)) {
                    throw new ApiException(400, "用户名已被占用");
                }
                User user = new User();
                user.setUsername(username);
                // cost=10 是折中：再高登录变慢，再低不安全；库里只存摘要，不存明文
                user.setPasswordHash(BCrypt.hashpw(password, BCrypt.gensalt(10)));
                user.setRole("USER");
                userDao.insert(conn, user);
                return user;
            });
        } catch (ApiException e) {
            throw e;
        } catch (RuntimeException e) {
            // 并发注册时由 username 唯一约束兜底
            if (DbUtil.isDuplicateKey(e)) {
                throw new ApiException(400, "用户名已被占用");
            }
            throw e;
        }
    }

    public User login(String username, String password) {
        if (username == null || password == null || username.isBlank() || password.isBlank()) {
            throw new ApiException(401, "用户名或密码错误");
        }
        User user = DbUtil.withConnection(conn -> userDao.findByUsername(conn, username.trim()).orElse(null));
        if (user == null) {
            // 用户不存在也跑一次 BCrypt，抹平耗时差异；文案跟密码错完全一样，不让人试出账号在不在
            BCrypt.checkpw(password, DUMMY_HASH);
            throw new ApiException(401, "用户名或密码错误");
        }
        if (!BCrypt.checkpw(password, normalizeHash(user.getPasswordHash()))) {
            throw new ApiException(401, "用户名或密码错误");
        }
        return user;
    }

    /** jBCrypt 0.4 不认 $2b$ 前缀；$2b 与 $2a 对常规密码算法等价，仅版本标志不同 */
    private static String normalizeHash(String hash) {
        if (hash != null && hash.startsWith("$2b$")) {
            return "$2a$" + hash.substring(4);
        }
        return hash;
    }
}