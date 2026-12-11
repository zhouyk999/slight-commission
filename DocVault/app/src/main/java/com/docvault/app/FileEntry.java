package com.docvault.app;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/** 文件索引。二进制副本存放在 APP 私有目录，此处只记录元信息。 */
public class FileEntry {
    public static final int KIND_OTHER = 0;
    public static final int KIND_IMAGE = 1;
    public static final int KIND_TEXT = 2;
    public static final int KIND_PDF = 3;
    public static final int KIND_OFFICE = 4;

    public long id;
    public String name;
    public long spaceId;
    public String storedName;
    public String mime;
    public long size;
    public long importedAt;

    public FileEntry() {
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("spaceId", spaceId);
            o.put("storedName", storedName);
            o.put("mime", mime);
            o.put("size", size);
            o.put("importedAt", importedAt);
        } catch (JSONException e) {
            throw new RuntimeException(e);
        }
        return o;
    }

    public static FileEntry fromJson(JSONObject o) {
        FileEntry f = new FileEntry();
        f.id = o.optLong("id", 0);
        f.name = o.optString("name", "未命名文件");
        f.spaceId = o.optLong("spaceId", 0);
        f.storedName = o.optString("storedName", "");
        f.mime = o.optString("mime", "");
        f.size = o.optLong("size", 0);
        f.importedAt = o.optLong("importedAt", 0);
        return f;
    }

    public int kind() {
        String lower = name.toLowerCase(Locale.US);
        if (lower.matches(".*\\.(docx|xlsx|pptx)$")) {
            return KIND_OFFICE;
        }
        if (lower.endsWith(".pdf") || "application/pdf".equals(mime)) {
            return KIND_PDF;
        }
        if (mime != null && mime.startsWith("image/")) {
            return KIND_IMAGE;
        }
        if (lower.matches(".*\\.(png|jpg|jpeg|gif|webp|bmp)$")) {
            return KIND_IMAGE;
        }
        if ((mime != null && mime.startsWith("text/"))
                || lower.matches(".*\\.(txt|md|csv|log|json|xml|java|c|h|cpp|py|js|html|css|ini|yaml|yml|kt|sql)$")) {
            return KIND_TEXT;
        }
        return KIND_OTHER;
    }

    /** 优先使用导入时记录的 MIME；缺失或通用类型时按扩展名推断。 */
    public String bestMime() {
        if (mime != null && !mime.isEmpty() && !"application/octet-stream".equals(mime)) {
            return mime;
        }
        String n = name == null ? "" : name.toLowerCase(Locale.US);
        if (n.endsWith(".docx")) {
            return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        }
        if (n.endsWith(".xlsx")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        if (n.endsWith(".pptx")) {
            return "application/vnd.openxmlformats-officedocument.presentationml.presentation";
        }
        if (n.endsWith(".pdf")) {
            return "application/pdf";
        }
        if (n.endsWith(".png")) {
            return "image/png";
        }
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (n.endsWith(".gif")) {
            return "image/gif";
        }
        if (n.endsWith(".webp")) {
            return "image/webp";
        }
        if (n.endsWith(".bmp")) {
            return "image/bmp";
        }
        if (kind() == KIND_TEXT) {
            return "text/plain";
        }
        return "application/octet-stream";
    }

    public String kindLabel() {
        switch (kind()) {
            case KIND_IMAGE:
                return "图片";
            case KIND_TEXT:
                return "文本";
            case KIND_PDF:
                return "PDF";
            case KIND_OFFICE:
                return "文档";
            default:
                return "文件";
        }
    }
}
