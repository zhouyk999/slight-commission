package com.docvault.app;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.UriMatcher;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

/**
 * 把私有目录中的文件以 content:// 形式临时授权给系统浏览器 / WPS 等应用。
 * 只接受 app 自己生成的文件 ID，不暴露任意路径。
 */
public class ShareProvider extends ContentProvider {
    public static final String AUTHORITY = "com.docvault.app.files";
    private static final String SEGMENT = "f";
    private static final int MATCH_FILE = 1;
    private static final UriMatcher MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        MATCHER.addURI(AUTHORITY, SEGMENT + "/#", MATCH_FILE);
    }

    public static Uri uriFor(long fileId) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(SEGMENT)
                .appendPath(Long.toString(fileId))
                .build();
    }

    private static long idOf(Uri uri) {
        if (uri == null || MATCHER.match(uri) != MATCH_FILE) {
            return -1;
        }
        List<String> parts = uri.getPathSegments();
        try {
            long id = Long.parseLong(parts.get(1));
            return id > 0 ? id : -1;
        } catch (NumberFormatException | IndexOutOfBoundsException e) {
            return -1;
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        long id = idOf(uri);
        if (id < 0) {
            throw new FileNotFoundException("无效的文件地址");
        }
        VaultStore store = new VaultStore(getContext());
        FileEntry entry = store.findFile(id);
        if (entry == null) {
            throw new FileNotFoundException("索引中不存在该文件");
        }
        File file = store.fileOf(entry);
        if (!file.exists() || !file.isFile()) {
            throw new FileNotFoundException("文件副本已丢失");
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        long id = idOf(uri);
        if (id < 0) {
            return "application/octet-stream";
        }
        FileEntry entry = new VaultStore(getContext()).findFile(id);
        return entry == null ? "application/octet-stream" : entry.bestMime();
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
