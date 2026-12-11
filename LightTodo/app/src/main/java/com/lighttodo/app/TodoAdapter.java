package com.lighttodo.app;

import android.content.Context;
import android.graphics.Paint;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TodoAdapter extends BaseAdapter {
    private static final SimpleDateFormat DF = new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA);

    public interface OnAction {
        void onToggle(Todo todo, boolean checked);
        void onEdit(Todo todo);
        void onDelete(Todo todo);
    }

    private final Context context;
    private final List<Todo> items;
    private final OnAction action;

    public TodoAdapter(Context context, List<Todo> items, OnAction action) {
        this.context = context;
        this.items = items;
        this.action = action;
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public Object getItem(int position) {
        return items.get(position);
    }

    @Override
    public long getItemId(int position) {
        return items.get(position).id;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        View view = convertView;
        ViewHolder holder;
        if (view == null) {
            view = LayoutInflater.from(context).inflate(R.layout.item_todo, parent, false);
            holder = new ViewHolder();
            holder.root = view.findViewById(R.id.itemRoot);
            holder.check = view.findViewById(R.id.cbDone);
            holder.title = view.findViewById(R.id.tvTitle);
            holder.meta = view.findViewById(R.id.tvMeta);
            holder.delete = view.findViewById(R.id.btnDelete);
            view.setTag(holder);
        } else {
            holder = (ViewHolder) view.getTag();
        }

        final Todo todo = items.get(position);

        holder.check.setOnCheckedChangeListener(null);
        holder.check.setChecked(todo.done);
        holder.check.setOnCheckedChangeListener((buttonView, checked) -> action.onToggle(todo, checked));

        holder.title.setText(todo.title);
        if (todo.done) {
            holder.title.setPaintFlags(holder.title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            holder.title.setAlpha(0.55f);
        } else {
            holder.title.setPaintFlags(holder.title.getPaintFlags() & ~Paint.STRIKE_THRU_TEXT_FLAG);
            holder.title.setAlpha(1f);
        }

        holder.meta.setText(buildMeta(todo));
        holder.root.setOnClickListener(v -> action.onEdit(todo));
        holder.delete.setOnClickListener(v -> action.onDelete(todo));
        return view;
    }

    private String buildMeta(Todo t) {
        StringBuilder sb = new StringBuilder();
        if (t.hasDeadline) {
            sb.append("截止 ").append(DF.format(new Date(t.deadline)));
            if (!t.done && t.deadline < System.currentTimeMillis()) {
                sb.append(" · 已逾期");
            }
        } else {
            sb.append("无时限");
        }
        if (t.repeatType != 0) {
            String repeat;
            switch (t.repeatType) {
                case 1:
                    repeat = "每天";
                    break;
                case 2:
                    repeat = "每周";
                    break;
                case 3:
                    repeat = "每月";
                    break;
                case 4:
                    repeat = "每" + Math.max(1, t.repeatInterval) + "天";
                    break;
                default:
                    repeat = "";
            }
            sb.append(" · ").append(repeat);
        }
        if (t.doneCount > 0) {
            sb.append(" · 已完成").append(t.doneCount).append("次");
        }
        return sb.toString();
    }

    static class ViewHolder {
        View root;
        CheckBox check;
        TextView title;
        TextView meta;
        View delete;
    }
}
