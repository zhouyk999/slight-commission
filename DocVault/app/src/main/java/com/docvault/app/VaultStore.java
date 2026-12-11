package com.docvault.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 空间与文件索引的本地持久化层。所有写操作立即落盘。 */
public class VaultStore {
    private static final String PREF = "docvault_data";
    private static final String K_SPACES = "spaces";
    private static final String K_FILES = "files";
    private static final String K_NEXT_SPACE = "next_space";
    private static final String K_NEXT_FILE = "next_file";

    private final SharedPreferences prefs;
    private final File vaultDir;
    private final List<DocSpace> spaces = new ArrayList<>();
    private final List<FileEntry> files = new ArrayList<>();
    private long nextSpaceId = 1;
    private long nextFileId = 1;

    public VaultStore(Context context) {
        Context app = context.getApplicationContext();
        prefs = app.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        vaultDir = new File(app.getFilesDir(), "vault");
        if (!vaultDir.exists() && !vaultDir.mkdirs()) {
            throw new IllegalStateException("无法创建资料库目录");
        }
        load();
    }

    private void load() {
        spaces.clear();
        files.clear();
        try {
            JSONArray arr = new JSONArray(prefs.getString(K_SPACES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                DocSpace s = DocSpace.fromJson(arr.getJSONObject(i));
                if (s.id > 0) {
                    spaces.add(s);
                    if (s.id >= nextSpaceId) {
                        nextSpaceId = s.id + 1;
                    }
                }
            }
            JSONArray fArr = new JSONArray(prefs.getString(K_FILES, "[]"));
            for (int i = 0; i < fArr.length(); i++) {
                FileEntry f = FileEntry.fromJson(fArr.getJSONObject(i));
                if (f.id > 0) {
                    files.add(f);
                    if (f.id >= nextFileId) {
                        nextFileId = f.id + 1;
                    }
                }
            }
        } catch (JSONException e) {
            spaces.clear();
            files.clear();
        }
        nextSpaceId = Math.max(nextSpaceId, prefs.getLong(K_NEXT_SPACE, 1));
        nextFileId = Math.max(nextFileId, prefs.getLong(K_NEXT_FILE, 1));

        // 修复悬挂引用：父空间被删后，子空间与文件回落到根目录
        Set<Long> ids = new HashSet<>();
        for (DocSpace s : spaces) {
            ids.add(s.id);
        }
        for (DocSpace s : spaces) {
            if (s.parentId != 0 && !ids.contains(s.parentId)) {
                s.parentId = 0;
            }
        }
        for (FileEntry f : files) {
            if (f.spaceId != 0 && !ids.contains(f.spaceId)) {
                f.spaceId = 0;
            }
        }

        // 环形引用防护：将环上的节点断到根目录
        for (DocSpace s : spaces) {
            Set<Long> seen = new HashSet<>();
            long p = s.parentId;
            while (p != 0 && seen.add(p)) {
                DocSpace parent = findSpace(p);
                p = parent == null ? 0 : parent.parentId;
            }
            if (p != 0) {
                s.parentId = 0;
            }
        }
    }

    private void persist() {
        JSONArray sa = new JSONArray();
        for (DocSpace s : spaces) {
            sa.put(s.toJson());
        }
        JSONArray fa = new JSONArray();
        for (FileEntry f : files) {
            fa.put(f.toJson());
        }
        prefs.edit()
                .putString(K_SPACES, sa.toString())
                .putString(K_FILES, fa.toString())
                .putLong(K_NEXT_SPACE, nextSpaceId)
                .putLong(K_NEXT_FILE, nextFileId)
                .apply();
    }

    public File vaultDir() {
        return vaultDir;
    }

    public File fileOf(FileEntry entry) {
        return new File(vaultDir, entry.storedName);
    }

    public List<DocSpace> allSpaces() {
        return spaces;
    }

    public List<FileEntry> allFiles() {
        return files;
    }

    public DocSpace findSpace(long id) {
        for (DocSpace s : spaces) {
            if (s.id == id) {
                return s;
            }
        }
        return null;
    }

    public FileEntry findFile(long id) {
        for (FileEntry f : files) {
            if (f.id == id) {
                return f;
            }
        }
        return null;
    }

    public List<DocSpace> spacesIn(long parentId) {
        List<DocSpace> out = new ArrayList<>();
        for (DocSpace s : spaces) {
            if (s.parentId == parentId) {
                out.add(s);
            }
        }
        return out;
    }

    public List<FileEntry> filesIn(long spaceId) {
        List<FileEntry> out = new ArrayList<>();
        for (FileEntry f : files) {
            if (f.spaceId == spaceId) {
                out.add(f);
            }
        }
        return out;
    }

    public long createSpace(String name, long parentId) {
        DocSpace s = new DocSpace(uniqueSpaceName(name, parentId), parentId);
        s.id = nextSpaceId++;
        spaces.add(s);
        persist();
        return s.id;
    }

    public String uniqueSpaceName(String name, long parentId) {
        String base = name.trim();
        String candidate = base;
        int n = 2;
        while (true) {
            boolean clash = false;
            for (DocSpace s : spaces) {
                if (s.parentId == parentId && candidate.equals(s.name)) {
                    clash = true;
                    break;
                }
            }
            if (!clash) {
                return candidate;
            }
            candidate = base + " (" + n++ + ")";
        }
    }

    public void renameSpace(long id, String name) {
        DocSpace s = findSpace(id);
        if (s != null) {
            s.name = uniqueSpaceNameExcludingSelf(name, id, s.parentId);
            persist();
        }
    }

    private String uniqueSpaceNameExcludingSelf(String name, long selfId, long parentId) {
        String base = name.trim();
        String candidate = base;
        int n = 2;
        while (true) {
            boolean clash = false;
            for (DocSpace s : spaces) {
                if (s.id != selfId && s.parentId == parentId && candidate.equals(s.name)) {
                    clash = true;
                    break;
                }
            }
            if (!clash) {
                return candidate;
            }
            candidate = base + " (" + n++ + ")";
        }
    }

    /** 递归删除空间：后代空间、索引、物理副本一并清理。返回删除的文件数。 */
    public int deleteSpace(long id) {
        if (id == 0 || findSpace(id) == null) {
            return 0;
        }
        Set<Long> doomed = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(id);
        while (!queue.isEmpty()) {
            long cur = queue.removeFirst();
            if (!doomed.add(cur)) {
                continue;
            }
            for (DocSpace s : spaces) {
                if (s.parentId == cur) {
                    queue.addLast(s.id);
                }
            }
        }
        int removed = 0;
        for (FileEntry f : new ArrayList<>(files)) {
            if (doomed.contains(f.spaceId)) {
                deletePhysical(f);
                files.remove(f);
                removed++;
            }
        }
        for (int i = spaces.size() - 1; i >= 0; i--) {
            if (doomed.contains(spaces.get(i).id)) {
                spaces.remove(i);
            }
        }
        persist();
        return removed;
    }

    public FileEntry reserveFile(String displayName, String mime, long spaceId) {
        FileEntry f = new FileEntry();
        f.id = nextFileId++;
        f.name = uniqueFileName(displayName, spaceId, -1);
        f.spaceId = spaceId;
        f.mime = mime == null ? "" : mime;
        f.storedName = String.format(Locale.US, "f%08d.bin", f.id);
        f.importedAt = System.currentTimeMillis();
        return f;
    }

    public void commitFile(FileEntry f, long size) {
        f.size = size;
        files.add(f);
        persist();
    }

    public String uniqueFileName(String name, long spaceId, long selfId) {
        String base = name.trim();
        String candidate = base;
        int n = 2;
        int dot = base.lastIndexOf('.');
        String stem = dot > 0 ? base.substring(0, dot) : base;
        String ext = dot > 0 ? base.substring(dot) : "";
        while (true) {
            boolean clash = false;
            for (FileEntry f : files) {
                if (f.id != selfId && f.spaceId == spaceId && candidate.equals(f.name)) {
                    clash = true;
                    break;
                }
            }
            if (!clash) {
                return candidate;
            }
            candidate = stem + " (" + n++ + ")" + ext;
        }
    }

    public void renameFile(long id, String name) {
        FileEntry f = findFile(id);
        if (f != null) {
            f.name = uniqueFileName(name, f.spaceId, f.id);
            persist();
        }
    }

    public void moveFile(long id, long targetSpaceId) {
        FileEntry f = findFile(id);
        if (f == null || (targetSpaceId != 0 && findSpace(targetSpaceId) == null)) {
            return;
        }
        if (f.spaceId == targetSpaceId) {
            return;
        }
        f.name = uniqueFileName(f.name, targetSpaceId, f.id);
        f.spaceId = targetSpaceId;
        persist();
    }

    public void deleteFile(long id) {
        FileEntry f = findFile(id);
        if (f != null) {
            deletePhysical(f);
            files.remove(f);
            persist();
        }
    }

    private void deletePhysical(FileEntry f) {
        File file = fileOf(f);
        if (file.exists() && !file.delete()) {
            file.deleteOnExit();
        }
    }

    /** 根目录 → 当前空间的名称路径，用于面包屑。 */
    public String pathOf(long spaceId) {
        List<String> names = new ArrayList<>();
        long cur = spaceId;
        int guard = 0;
        while (cur != 0 && guard++ < 100) {
            DocSpace s = findSpace(cur);
            if (s == null) {
                break;
            }
            names.add(0, s.name);
            cur = s.parentId;
        }
        if (names.isEmpty()) {
            return "我的资料库";
        }
        StringBuilder sb = new StringBuilder("我的资料库");
        for (String n : names) {
            sb.append(" / ").append(n);
        }
        return sb.toString();
    }

    /** 移动目标选择器：带层级缩进的扁平列表。 */
    public List<String> pickerLabels() {
        List<String> out = new ArrayList<>();
        out.add("我的资料库");
        appendTree(out, 0, 0);
        return out;
    }

    public List<Long> pickerIds() {
        List<Long> out = new ArrayList<>();
        out.add(0L);
        appendTreeIds(out, 0);
        return out;
    }

    private void appendTree(List<String> out, long parentId, int depth) {
        for (DocSpace s : spacesIn(parentId)) {
            StringBuilder indent = new StringBuilder();
            for (int i = 0; i < depth; i++) {
                indent.append("  ");
            }
            out.add(indent + "└ " + s.name);
            appendTree(out, s.id, depth + 1);
        }
    }

    private void appendTreeIds(List<Long> out, long parentId) {
        for (DocSpace s : spacesIn(parentId)) {
            out.add(s.id);
            appendTreeIds(out, s.id);
        }
    }
}
