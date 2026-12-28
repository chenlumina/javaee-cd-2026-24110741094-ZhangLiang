package com.chenlumina.musicweb.web;

import com.chenlumina.musicweb.util.ApiException;
import com.chenlumina.musicweb.util.JsonUtil;
import com.chenlumina.musicweb.util.UploadUtil;

import javax.servlet.ServletException;
import javax.servlet.annotation.MultipartConfig;
import javax.servlet.annotation.WebServlet;
import javax.servlet.http.HttpServlet;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import javax.servlet.http.Part;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** 封面上传：限制格式/大小并校验文件头，文件名服务端生成，防路径穿越（开发手册 4.3/9.1） */
@WebServlet(name = "adminUploadServlet", urlPatterns = "/api/admin/upload")
@MultipartConfig(maxFileSize = 2 * 1024 * 1024)
public class AdminUploadServlet extends HttpServlet {

    private static final Set<String> ALLOWED = Set.of("jpg", "jpeg", "png", "webp");
    private static final long MAX_SIZE = 2 * 1024 * 1024;

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            Part part = req.getPart("file");
            if (part == null || part.getSize() == 0) {
                throw new ApiException(400, "请选择要上传的图片");
            }
            if (part.getSize() > MAX_SIZE) {
                throw new ApiException(400, "图片不能超过 2MB");
            }
            // 扩展名只用来决定后缀和查白名单；落盘文件名用 UUID，不拿用户提交的名字拼路径
            String ext = extOf(part.getSubmittedFileName());
            if (!ALLOWED.contains(ext)) {
                throw new ApiException(400, "仅支持 jpg/png/webp 图片");
            }
            byte[] data = part.getInputStream().readAllBytes();
            // 后缀随手能改，所以再按文件头校验一遍（改后缀的假图片就是在这被拦下的）
            checkMagic(data, ext);
            String name = UUID.randomUUID() + "." + ext;
            Path target = UploadUtil.coverDir().resolve(name);
            Files.write(target, data);
            JsonUtil.write(resp, JsonUtil.Resp.ok(Map.of(
                    "url", req.getContextPath() + "/covers/" + name)));
        } catch (ApiException e) {
            JsonUtil.error(resp, e.getCode(), e.getMessage());
        } catch (IllegalStateException e) {
            // 超限文件在 getPart() 阶段就被容器（@MultipartConfig maxFileSize）拦下并抛 IllegalStateException，
            // 走不到下面的 part.getSize() 判断；这里按大小超限映射为约定的 400，其余视为请求格式不对
            if (isSizeLimitExceeded(e)) {
                JsonUtil.error(resp, 400, "图片不能超过 2MB");
            } else {
                JsonUtil.error(resp, 400, "请使用 multipart/form-data 上传 file 字段");
            }
        } catch (ServletException e) {
            // 非 multipart 请求（getPart 直接拒绝）属于客户端错误，按 400 返回
            JsonUtil.error(resp, 400, "请使用 multipart/form-data 上传 file 字段");
        } catch (Exception e) {
            getServletContext().log("封面上传失败", e);
            JsonUtil.error(resp, 500, "上传失败");
        }
    }

    /** 沿 cause 链找 FileSizeLimitExceededException / SizeLimitExceededException（commons-fileupload，Tomcat 内置） */
    private boolean isSizeLimitExceeded(Throwable t) {
        for (Throwable cur = t; cur != null; cur = cur.getCause()) {
            String name = cur.getClass().getSimpleName();
            if (name.contains("SizeLimitExceeded")) {
                return true;
            }
            String msg = cur.getMessage();
            if (msg != null && (msg.contains("SizeLimitExceeded") || msg.contains("exceeds its maximum permitted size"))) {
                return true;
            }
        }
        return false;
    }

    private String extOf(String submittedName) {
        if (submittedName == null) {
            return "";
        }
        int dot = submittedName.lastIndexOf('.');
        if (dot < 0 || dot == submittedName.length() - 1) {
            return "";
        }
        return submittedName.substring(dot + 1).toLowerCase();
    }

    /** 文件头校验：防改后缀伪装（jpg=FFD8FF，png=89504E47，webp=RIFF…WEBP） */
    private void checkMagic(byte[] head, String ext) {
        boolean ok = false;
        if ("jpg".equals(ext) || "jpeg".equals(ext)) {
            ok = head.length >= 3 && (head[0] & 0xFF) == 0xFF
                    && (head[1] & 0xFF) == 0xD8 && (head[2] & 0xFF) == 0xFF;
        } else if ("png".equals(ext)) {
            ok = head.length >= 8 && (head[0] & 0xFF) == 0x89 && head[1] == 0x50
                    && head[2] == 0x4E && head[3] == 0x47;
        } else if ("webp".equals(ext)) {
            ok = head.length >= 12 && head[0] == 'R' && head[1] == 'I' && head[2] == 'F'
                    && head[3] == 'F' && head[8] == 'W' && head[9] == 'E' && head[10] == 'B' && head[11] == 'P';
        }
        if (!ok) {
            throw new ApiException(400, "文件内容不是有效图片");
        }
    }
}