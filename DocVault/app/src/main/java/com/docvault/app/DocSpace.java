package com.docvault.app;

import org.json.JSONException;
import org.json.JSONObject;

/** 文档空间：parentId = 0 表示位于根目录。 */
public class DocSpace {
    public long id;
    public String name;
    public long parentId;

    public DocSpace() {
    }

    public DocSpace(String name, long parentId) {
        this.name = name;
        this.parentId = parentId;
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("name", name);
            o.put("parentId", parentId);
        } catch (JSONException e) {
            throw new RuntimeException(e);
        }
        return o;
    }

    public static DocSpace fromJson(JSONObject o) {
        DocSpace s = new DocSpace();
        s.id = o.optLong("id", 0);
        s.name = o.optString("name", "未命名空间");
        s.parentId = o.optLong("parentId", 0);
        if (s.id == 0 || s.id == s.parentId) {
            s.id = 0;
            s.parentId = 0;
        }
        return s;
    }
}
