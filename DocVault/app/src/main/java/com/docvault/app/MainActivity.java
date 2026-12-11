package com.docvault.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_IMPORT = 7;

    private VaultStore store;
    private LibraryAdapter adapter;
    private long currentSpace = 0;
    private String query = "";
    private TextView tvPath;
    private TextView emptyView;
    private EditText etSearch;
    private View drawer;
    private View drawerShade;
    private ListView drawerList;
    private ArrayAdapter<String> drawerAdapter;
    private final List<DocSpace> drawerSpaces = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new VaultStore(this);
        tvPath = findViewById(R.id.tvPath);
        emptyView = findViewById(R.id.emptyView);
        etSearch = findViewById(R.id.etSearch);

        adapter = new LibraryAdapter(this, store, new LibraryAdapter.OnAction() {
            @Override
            public void onSpaceClick(DocSpace space) {
                currentSpace = space.id;
                clearSearch();
                refresh();
            }

            @Override
            public void onFileClick(FileEntry file) {
                Intent intent = new Intent(MainActivity.this, PreviewActivity.class);
                intent.putExtra("file_id", file.id);
                try {
                    startActivity(intent);
                } catch (ActivityNotFoundException e) {
                    Toast.makeText(MainActivity.this, R.string.preview_error, Toast.LENGTH_SHORT).show();
                }
            }

            @Override
            public void onSpaceLong(DocSpace space) {
                spaceMenu(space);
            }

            @Override
            public void onFileLong(FileEntry file) {
                fileMenu(file);
            }
        });
        ((ListView) findViewById(R.id.listView)).setAdapter(adapter);
        setupDrawer();

        findViewById(R.id.btnImport).setOnClickListener(v -> importFiles());
        findViewById(R.id.btnNewSpace).setOnClickListener(v -> nameDialog(R.string.new_space, "", name -> {
            long id = store.createSpace(name, currentSpace);
            currentSpace = id;
            clearSearch();
            refresh();
        }));

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                query = s.toString().trim().toLowerCase(Locale.US);
                refresh();
            }
        });

        refresh();
    }

    private void setupDrawer() {
        drawer = findViewById(R.id.drawer);
        drawerShade = findViewById(R.id.drawerShade);
        drawerList = findViewById(R.id.drawerList);
        drawerAdapter = new ArrayAdapter<>(this, R.layout.item_drawer,
                R.id.tvDrawerItem, new ArrayList<>());
        drawerList.setAdapter(drawerAdapter);
        drawerList.setOnItemClickListener((parent, view, position, id) -> {
            if (position == 0) {
                currentSpace = 0;
            } else if (position - 1 < drawerSpaces.size()) {
                currentSpace = drawerSpaces.get(position - 1).id;
            }
            clearSearch();
            refresh();
            closeDrawer();
        });
        findViewById(R.id.btnDrawer).setOnClickListener(v -> openDrawer());
        drawerShade.setOnClickListener(v -> closeDrawer());
    }

    private void refreshDrawer() {
        drawerSpaces.clear();
        drawerSpaces.addAll(store.spacesIn(0));
        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.root_name));
        for (DocSpace space : drawerSpaces) {
            labels.add(space.name);
        }
        drawerAdapter.clear();
        drawerAdapter.addAll(labels);
        drawerAdapter.notifyDataSetChanged();
    }

    private void openDrawer() {
        drawerShade.setVisibility(View.VISIBLE);
        drawer.setVisibility(View.VISIBLE);
        drawer.setTranslationX(-screenWidth());
        drawer.animate().translationX(0).setDuration(200).start();
    }

    private void closeDrawer() {
        if (drawer.getVisibility() != View.VISIBLE) {
            return;
        }
        drawer.animate().translationX(-screenWidth()).setDuration(180).withEndAction(() -> {
            drawer.setVisibility(View.GONE);
            drawerShade.setVisibility(View.GONE);
            drawer.setTranslationX(0);
        }).start();
    }

    private int screenWidth() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private void clearSearch() {
        etSearch.setText("");
        query = "";
    }

    private void refresh() {
        List<DocSpace> spaces = query.isEmpty() ? store.spacesIn(currentSpace) : new ArrayList<>();
        List<FileEntry> files = store.filesIn(currentSpace);
        if (!query.isEmpty()) {
            List<FileEntry> matched = new ArrayList<>();
            for (FileEntry f : files) {
                if (f.name.toLowerCase(Locale.US).contains(query)) {
                    matched.add(f);
                }
            }
            files = matched;
        }
        adapter.set(spaces, files);
        tvPath.setText(store.pathOf(currentSpace));
        emptyView.setText(query.isEmpty() ? R.string.empty_title : R.string.no_result);
        emptyView.setVisibility(spaces.isEmpty() && files.isEmpty() ? View.VISIBLE : View.GONE);
        refreshDrawer();
    }

    private void importFiles() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        try {
            startActivityForResult(intent, REQ_IMPORT);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "设备没有文件选择器", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_IMPORT || resultCode != RESULT_OK || data == null) {
            return;
        }
        List<Uri> uris = new ArrayList<>();
        ClipData clip = data.getClipData();
        if (clip != null) {
            for (int i = 0; i < clip.getItemCount(); i++) {
                uris.add(clip.getItemAt(i).getUri());
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) {
            return;
        }

        int ok = 0;
        int fail = 0;
        int tooLarge = 0;
        for (Uri uri : uris) {
            FileEntry entry = null;
            try {
                String name = ImportHelper.displayName(this, uri);
                String mime = ImportHelper.mime(this, uri);
                entry = store.reserveFile(name, mime, currentSpace);
                long size = ImportHelper.copy(this, uri, store.fileOf(entry));
                store.commitFile(entry, size);
                ok++;
            } catch (ImportHelper.TooLargeException e) {
                tooLarge++;
                fail++;
            } catch (Exception e) {
                fail++;
            }
        }
        refresh();
        if (ok > 0) {
            Toast.makeText(this, getString(R.string.import_done, ok), Toast.LENGTH_SHORT).show();
        }
        if (tooLarge > 0) {
            Toast.makeText(this, R.string.too_large, Toast.LENGTH_LONG).show();
        } else if (fail > 0) {
            Toast.makeText(this, getString(R.string.import_fail, fail), Toast.LENGTH_SHORT).show();
        }
    }

    private void spaceMenu(DocSpace space) {
        String[] options = {getString(R.string.rename), getString(R.string.delete)};
        new AlertDialog.Builder(this, R.style.LightDialog).setTitle(space.name).setItems(options, (dialog, which) -> {
            if (which == 0) {
                nameDialog(R.string.rename, space.name, name -> {
                    store.renameSpace(space.id, name);
                    refresh();
                });
            } else {
                new AlertDialog.Builder(this, R.style.LightDialog)
                        .setTitle(R.string.delete)
                        .setMessage(getString(R.string.delete_space_confirm, space.name))
                        .setPositiveButton(R.string.confirm, (d, w) -> {
                            store.deleteSpace(space.id);
                            if (store.findSpace(currentSpace) == null) {
                                currentSpace = 0;
                            }
                            clearSearch();
                            refresh();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            }
        }).show();
    }

    private void fileMenu(FileEntry file) {
        String[] options = {getString(R.string.rename), getString(R.string.move), getString(R.string.delete)};
        new AlertDialog.Builder(this, R.style.LightDialog).setTitle(file.name).setItems(options, (dialog, which) -> {
            if (which == 0) {
                nameDialog(R.string.rename, file.name, name -> {
                    store.renameFile(file.id, name);
                    refresh();
                });
            } else if (which == 1) {
                moveDialog(file);
            } else {
                new AlertDialog.Builder(this, R.style.LightDialog)
                        .setTitle(R.string.delete)
                        .setMessage(getString(R.string.delete_file_confirm, file.name))
                        .setPositiveButton(R.string.confirm, (d, w) -> {
                            store.deleteFile(file.id);
                            refresh();
                        })
                        .setNegativeButton(R.string.cancel, null)
                        .show();
            }
        }).show();
    }

    private void moveDialog(FileEntry file) {
        final List<Long> ids = store.pickerIds();
        List<String> labels = store.pickerLabels();
        String[] array = labels.toArray(new String[0]);
        int selected = ids.indexOf(file.spaceId);
        if (selected < 0) {
            selected = 0;
        }
        new AlertDialog.Builder(this, R.style.LightDialog)
                .setTitle(R.string.move)
                .setSingleChoiceItems(array, selected, (dialog, which) -> {
                    store.moveFile(file.id, ids.get(which));
                    dialog.dismiss();
                    refresh();
                    Toast.makeText(this, R.string.moved, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private interface NameCallback {
        void onName(String name);
    }

    private void nameDialog(int titleRes, String initial, NameCallback callback) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_input, null);
        final EditText input = view.findViewById(R.id.etInput);
        input.setText(initial);
        input.setSelection(input.getText().length());

        AlertDialog dialog = new AlertDialog.Builder(this, R.style.LightDialog)
                .setTitle(titleRes)
                .setView(view)
                .setNegativeButton(R.string.cancel, null)
                .create();
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, getString(titleRes == R.string.rename
                ? R.string.confirm : R.string.create), (d, which) -> {
            String name = input.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, R.string.name_hint, Toast.LENGTH_SHORT).show();
                return;
            }
            if (name.contains("/") || name.contains("\\")) {
                Toast.makeText(this, "名称不能包含斜杠", Toast.LENGTH_SHORT).show();
                return;
            }
            callback.onName(name);
            dialog.dismiss();
        });
        dialog.show();
    }

    @Override
    public void onBackPressed() {
        if (drawer != null && drawer.getVisibility() == View.VISIBLE) {
            closeDrawer();
        } else if (currentSpace != 0) {
            DocSpace space = store.findSpace(currentSpace);
            currentSpace = space == null ? 0 : space.parentId;
            clearSearch();
            refresh();
        } else {
            super.onBackPressed();
        }
    }
}
