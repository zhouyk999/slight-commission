package com.docvault.app;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;

/** 导入工具：文件名清洗、大小限制、流式复制。 */
public final class ImportHelper {
    public static final long MAX_BYTES = 100L * 1024 * 1024;

    public static class TooLargeException extends IOException {
        TooLargeException() {
            super("too large");
        }
    }

    private ImportHelper() {
    }

    public static String sanitize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "未命名文件";
        }
        String name = raw.trim().replace('\\', '_').replace('/', '_')
                .replaceAll("[\\x00-\\x1f:*?\"<>|]", "_");
        if (name.length() > 120) {
            int dot = name.lastIndexOf('.');
            if (dot > 100) {
                name = name.substring(0, 110) + name.substring(dot);
            } else {
                name = name.substring(0, 120);
            }
        }
        return name.isEmpty() ? "未命名文件" : name;
    }

    public static String displayName(Context context, Uri uri) {
        String name = null;
        try (Cursor cursor = context.getContentResolver().query(
                uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    name = cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {
        }
        if (name == null || name.trim().isEmpty()) {
            String last = uri.getLastPathSegment();
            name = last == null ? "未命名文件" : last;
        }
        return sanitize(name);
    }

    public static String mime(Context context, Uri uri) {
        try {
            String type = context.getContentResolver().getType(uri);
            return type == null ? "" : type;
        } catch (Exception e) {
            return "";
        }
    }

    /** 复制 SAF URI 内容到目标文件；中途失败会删除已写入的残片。 */
    public static long copy(Context context, Uri uri, File dest) throws IOException {
        InputStream in = null;
        FileOutputStream out = null;
        boolean ok = false;
        try {
            in = context.getContentResolver().openInputStream(uri);
            if (in == null) {
                throw new IOException("无法读取文件");
            }
            out = new FileOutputStream(dest, false);
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_BYTES) {
                    throw new TooLargeException();
                }
                out.write(buffer, 0, read);
            }
            out.flush();
            ok = true;
            return total;
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (IOException ignored) {
                }
            }
            if (in != null) {
                try {
                    in.close();
                } catch (IOException ignored) {
                }
            }
            if (!ok && dest.exists() && !dest.delete()) {
                dest.deleteOnExit();
            }
        }
    }
}
