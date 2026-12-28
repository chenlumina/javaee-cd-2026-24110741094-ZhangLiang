package com.chenlumina.musicweb.web;

import com.chenlumina.musicweb.util.JsonUtil;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/** 后台权限入口：/api/admin/** 仅 ADMIN 角色可访问（开发手册 5.6/9.1，必测用例 7） */
@WebFilter("/api/admin/*")
public class AdminAuthFilter implements Filter {

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        Long userId = AuthServlet.currentUserId(req);
        // 没登录是 401（前端跳登录页），登录了但不是 ADMIN 才是 403（前端显示无权限）
        if (userId == null) {
            JsonUtil.error(resp, 401, "请先登录");
            return;
        }
        // role 是登录时写进 session 的，这里只读 session 不查库，每个后台请求过一遍也不慢
        if (!"ADMIN".equals(req.getSession(false).getAttribute("role"))) {
            JsonUtil.error(resp, 403, "无权限访问后台");
            return;
        }
        chain.doFilter(request, response);
    }
}