package com.lighttodo.app;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Calendar;

/** 待办数据模型。repeatType: 0=不重复 1=每天 2=每周 3=每月 4=自定义天数 */
public class Todo {
    public long id;
    public String title;
    public boolean hasDeadline;
    public long deadline;
    public int repeatType;
    public int repeatInterval;
    public boolean done;
    public long createdAt;
    public long completedAt;
    public int doneCount;

    public Todo() {
    }

    public Todo(String title) {
        this.title = title;
        this.createdAt = System.currentTimeMillis();
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", id);
            o.put("title", title);
            o.put("hasDeadline", hasDeadline);
            o.put("deadline", deadline);
            o.put("repeatType", repeatType);
            o.put("repeatInterval", repeatInterval);
            o.put("done", done);
            o.put("createdAt", createdAt);
            o.put("completedAt", completedAt);
            o.put("doneCount", doneCount);
        } catch (JSONException e) {
            throw new RuntimeException(e);
        }
        return o;
    }

    public static Todo fromJson(JSONObject o) {
        Todo t = new Todo();
        t.id = o.optLong("id", 0);
        t.title = o.optString("title", "");
        t.hasDeadline = o.optBoolean("hasDeadline", false);
        t.deadline = o.optLong("deadline", 0);
        t.repeatType = o.optInt("repeatType", 0);
        t.repeatInterval = o.optInt("repeatInterval", 1);
        t.done = o.optBoolean("done", false);
        t.createdAt = o.optLong("createdAt", 0);
        t.completedAt = o.optLong("completedAt", 0);
        t.doneCount = o.optInt("doneCount", 0);
        return t;
    }

    /** 计算下一次截止时刻，保证结果一定在未来。 */
    public static long nextOccurrence(Todo t) {
        Calendar cal = Calendar.getInstance();
        long base = (t.hasDeadline && t.deadline > 0) ? t.deadline : System.currentTimeMillis();
        cal.setTimeInMillis(base);
        int guard = 0;
        do {
            switch (t.repeatType) {
                case 1:
                    cal.add(Calendar.DAY_OF_MONTH, 1);
                    break;
                case 2:
                    cal.add(Calendar.WEEK_OF_YEAR, 1);
                    break;
                case 3:
                    cal.add(Calendar.MONTH, 1);
                    break;
                case 4:
                    cal.add(Calendar.DAY_OF_MONTH, Math.max(1, t.repeatInterval));
                    break;
                default:
                    return base;
            }
            guard++;
        } while (cal.getTimeInMillis() <= System.currentTimeMillis() && guard < 10000);
        return cal.getTimeInMillis();
    }
}
