package com.lighttodo.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/** 基于 SharedPreferences + JSON 的轻量本地存储，无数据库依赖。 */
public class TodoStore {
    private static final String PREF_NAME = "lighttodo_data";
    private static final String KEY_TODOS = "todos";

    private final SharedPreferences prefs;
    private final List<Todo> todos = new ArrayList<>();
    private long nextId = 1;

    public TodoStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        todos.clear();
        String raw = prefs.getString(KEY_TODOS, "[]");
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                Todo t = Todo.fromJson(arr.getJSONObject(i));
                todos.add(t);
                if (t.id >= nextId) {
                    nextId = t.id + 1;
                }
            }
        } catch (JSONException e) {
            // 数据损坏时以空列表启动，避免崩溃
        }
    }

    private void persist() {
        JSONArray arr = new JSONArray();
        for (Todo t : todos) {
            arr.put(t.toJson());
        }
        prefs.edit().putString(KEY_TODOS, arr.toString()).apply();
    }

    public List<Todo> all() {
        return todos;
    }

    public Todo find(long id) {
        for (Todo t : todos) {
            if (t.id == id) {
                return t;
            }
        }
        return null;
    }

    public void add(Todo t) {
        t.id = nextId++;
        if (t.createdAt == 0) {
            t.createdAt = System.currentTimeMillis();
        }
        todos.add(t);
        persist();
    }

    public void update(Todo t) {
        for (int i = 0; i < todos.size(); i++) {
            if (todos.get(i).id == t.id) {
                todos.set(i, t);
                break;
            }
        }
        persist();
    }

    public void remove(long id) {
        for (int i = 0; i < todos.size(); i++) {
            if (todos.get(i).id == id) {
                todos.remove(i);
                break;
            }
        }
        persist();
    }
}
