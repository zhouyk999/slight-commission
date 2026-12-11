package com.docvault.app;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class LibraryAdapter extends BaseAdapter {
    public interface OnAction {
        void onSpaceClick(DocSpace space);

        void onFileClick(FileEntry file);

        void onSpaceLong(DocSpace space);

        void onFileLong(FileEntry file);
    }

    static class Item {
        final int type;
        final Object object;

        Item(int type, Object object) {
            this.type = type;
            this.object = object;
        }
    }

    private final Context context;
    private final VaultStore store;
    private final OnAction action;
    private final List<Item> items = new ArrayList<>();

    LibraryAdapter(Context context, VaultStore store, OnAction action) {
        this.context = context;
        this.store = store;
        this.action = action;
    }

    void set(List<DocSpace> spaces, List<FileEntry> files) {
        items.clear();
        for (DocSpace s : spaces) {
            items.add(new Item(0, s));
        }
        for (FileEntry f : files) {
            items.add(new Item(1, f));
        }
        notifyDataSetChanged();
    }

    @Override
    public int getCount() {
        return items.size();
    }

    @Override
    public Object getItem(int position) {
        return items.get(position).object;
    }

    @Override
    public long getItemId(int position) {
        Item item = items.get(position);
        return item.type == 0 ? ((DocSpace) item.object).id : ((FileEntry) item.object).id;
    }

    @Override
    public int getViewTypeCount() {
        return 2;
    }

    @Override
    public int getItemViewType(int position) {
        return items.get(position).type;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Item item = items.get(position);
        if (item.type == 0) {
            return spaceView(convertView, parent, (DocSpace) item.object);
        }
        return fileView(convertView, parent, (FileEntry) item.object);
    }

    private View spaceView(View convertView, ViewGroup parent, DocSpace space) {
        View view = convertView;
        if (view == null || !(view.getTag() instanceof Holder)) {
            view = LayoutInflater.from(context).inflate(R.layout.item_space, parent, false);
            view.setTag(new Holder(view));
        }
        Holder h = (Holder) view.getTag();
        h.name.setText(space.name);
        h.meta.setText("空间 · " + store.filesIn(space.id).size() + " 个文件");
        view.setOnClickListener(v -> action.onSpaceClick(space));
        view.setOnLongClickListener(v -> {
            action.onSpaceLong(space);
            return true;
        });
        return view;
    }

    private View fileView(View convertView, ViewGroup parent, FileEntry file) {
        View view = convertView;
        if (view == null || !(view.getTag() instanceof FileHolder)) {
            view = LayoutInflater.from(context).inflate(R.layout.item_file, parent, false);
            FileHolder h = new FileHolder();
            h.kind = view.findViewById(R.id.tvKind);
            h.name = view.findViewById(R.id.tvName);
            h.meta = view.findViewById(R.id.tvMeta);
            view.setTag(h);
        }
        FileHolder h = (FileHolder) view.getTag();
        h.kind.setText(file.kindLabel());
        h.name.setText(file.name);
        h.meta.setText(formatSize(file.size));
        view.setOnClickListener(v -> action.onFileClick(file));
        view.setOnLongClickListener(v -> {
            action.onFileLong(file);
            return true;
        });
        return view;
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    static class Holder {
        TextView name;
        TextView meta;

        Holder(View view) {
            name = view.findViewById(R.id.tvName);
            meta = view.findViewById(R.id.tvMeta);
        }
    }

    static class FileHolder {
        TextView kind;
        TextView name;
        TextView meta;
    }
}
