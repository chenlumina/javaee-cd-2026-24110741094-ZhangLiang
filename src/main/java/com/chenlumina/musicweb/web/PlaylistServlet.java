package com.chenlumina.musicweb.web;

import com.chenlumina.musicweb.dto.PageDto;
import com.chenlumina.musicweb.dto.PlaylistDetailDto;
import com.chenlumina.musicweb.entity.ShelfStatus;
import com.chenlumina.musicweb.service.PlaylistService;
import com.chenlumina.musicweb.util.JsonUtil;

import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;

/** GET /api/playlists?tag=&page=&size= 与 GET /api/playlists/{id} */
@WebServlet(name = "playlistServlet", urlPatterns = "/api/playlists/*")
public class PlaylistServlet extends HttpServlet {

    private final PlaylistService playlistService = new PlaylistService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            String pathInfo = req.getPathInfo();
            if (pathInfo == null || pathInfo.equals("/")) {
                list(req, resp);
            } else {
                detail(pathInfo.substring(1), resp);
            }
        } catch (IllegalArgumentException e) {
            // 参数校验抛的 IllegalArgumentException 当 400 用（文案是我们自己写的），其它异常记日志回 500
            JsonUtil.error(resp, 400, e.getMessage());
        } catch (Exception e) {
            getServletContext().log("api/playlists 处理失败", e);
            JsonUtil.error(resp, 500, "系统错误");
        }
    }

    /** 前台固定只展示上架歌单（开发手册 4.3） */
    private void list(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String tag = req.getParameter("tag");
        int page = parsePositive(req.getParameter("page"), 1);
        int size = parsePositive(req.getParameter("size"), 10);
        // 页大小封顶 50，免得有人传 size=100000 一次把整张表拖出来
        if (size > 50) {
            throw new IllegalArgumentException("size 不能超过 50");
        }
        PageDto<com.chenlumina.musicweb.dto.PlaylistCardDto> data =
                playlistService.search(ShelfStatus.ONLINE, tag, page, size);
        JsonUtil.write(resp, JsonUtil.Resp.ok(data));
    }

    private void detail(String idStr, HttpServletResponse resp) throws IOException {
        long id = parseId(idStr);
        Optional<PlaylistDetailDto> detail = playlistService.detail(id);
        if (!detail.isPresent()) {
            JsonUtil.error(resp, 404, "歌单不存在或已下架");
            return;
        }
        JsonUtil.write(resp, JsonUtil.Resp.ok(detail.get()));
    }

    /** page/size 缺省走默认值；非法值统一抛 400（不透传 NumberFormatException 的原生消息） */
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
            throw new IllegalArgumentException("page/size 必须为正整数");
        }
    }

    private long parseId(String raw) {
        try {
            long id = Long.parseLong(raw);
            if (id < 1) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("歌单 id 非法");
        }
    }
}