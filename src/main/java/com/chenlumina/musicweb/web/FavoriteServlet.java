package com.chenlumina.musicweb.web;

import com.chenlumina.musicweb.dto.FavoriteReq;
import com.chenlumina.musicweb.service.FavoriteService;
import com.chenlumina.musicweb.util.ApiException;
import com.chenlumina.musicweb.util.JsonUtil;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;

/** POST /api/favorites、DELETE /api/favorites/{playlistId}、GET /api/me/favorites（全部须登录） */
@WebServlet(name = "favoriteServlet", urlPatterns = {"/api/favorites/*", "/api/me/favorites"})
public class FavoriteServlet extends HttpServlet {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final FavoriteService favoriteService = new FavoriteService();

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            Long userId = requireLogin(req);
            // 请求体直接映射 FavoriteReq：只认 playlistId，多传 userId 这类未定义字段会被 Jackson 拒掉（400）
            FavoriteReq body = MAPPER.readValue(req.getInputStream(), FavoriteReq.class);
            if (body.getPlaylistId() == null || body.getPlaylistId() < 1) {
                throw new ApiException(400, "playlistId 非法");
            }
            int count = favoriteService.add(userId, body.getPlaylistId());
            JsonUtil.write(resp, JsonUtil.Resp.ok(Map.of(
                    "playlistId", body.getPlaylistId(),
                    "favoriteCount", count)));
        } catch (ApiException e) {
            JsonUtil.error(resp, e.getCode(), e.getMessage());
        } catch (JsonProcessingException e) {
            // 非法 JSON / 未定义字段（Jackson 默认拒绝未知属性）统一按 400 参数错误返回，不再落成 500
            JsonUtil.error(resp, 400, "参数格式错误");
        } catch (Exception e) {
            getServletContext().log("api/favorites 处理失败", e);
            JsonUtil.error(resp, 500, "系统错误");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            Long userId = requireLogin(req);
            String pathInfo = req.getPathInfo();
            if (pathInfo == null || pathInfo.length() < 2) {
                throw new ApiException(400, "缺少 playlistId");
            }
            long playlistId;
            try {
                playlistId = Long.parseLong(pathInfo.substring(1));
            } catch (NumberFormatException e) {
                throw new ApiException(400, "playlistId 非法");
            }
            favoriteService.remove(userId, playlistId);
            JsonUtil.write(resp, JsonUtil.Resp.ok(null));
        } catch (ApiException e) {
            JsonUtil.error(resp, e.getCode(), e.getMessage());
        } catch (Exception e) {
            getServletContext().log("api/favorites 处理失败", e);
            JsonUtil.error(resp, 500, "系统错误");
        }
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            Long userId = requireLogin(req);
            int page = parsePositive(req.getParameter("page"), 1);
            int size = parsePositive(req.getParameter("size"), 10);
            if (size > 50) {
                throw new ApiException(400, "size 不能超过 50");
            }
            JsonUtil.write(resp, JsonUtil.Resp.ok(favoriteService.myList(userId, page, size)));
        } catch (ApiException e) {
            JsonUtil.error(resp, e.getCode(), e.getMessage());
        } catch (Exception e) {
            getServletContext().log("api/me/favorites 处理失败", e);
            JsonUtil.error(resp, 500, "系统错误");
        }
    }

    // 当前用户只从会话里取；请求体/参数里传的 userId 一概不认
    private Long requireLogin(HttpServletRequest req) {
        Long userId = AuthServlet.currentUserId(req);
        if (userId == null) {
            throw new ApiException(401, "请先登录");
        }
        return userId;
    }

    private int parsePositive(String raw, int defaultValue) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        try {
            int v = Integer.parseInt(raw);
            if (v < 1) {
                throw new NumberFormatException();
            }
            return v;
        } catch (NumberFormatException e) {
            throw new ApiException(400, "page/size 必须为正整数");
        }
    }
}