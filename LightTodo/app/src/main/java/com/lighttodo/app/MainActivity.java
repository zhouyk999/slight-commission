package com.lighttodo.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.Dialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int FILTER_ALL = 0;
    private static final int FILTER_TODAY = 1;
    private static final int FILTER_DONE = 2;
    private static final SimpleDateFormat DAY_FMT = new SimpleDateFormat("M月d日 E", Locale.CHINA);
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("HH:mm", Locale.CHINA);
    private static final SimpleDateFormat FULL_FMT = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA);

    private TodoStore store;
    private TodoAdapter adapter;
    private final List<Todo> visible = new ArrayList<>();
    private int filter = FILTER_ALL;

    private EditText etQuick;
    private TextView tvStats;
    private View emptyView;
    private Button btnAll;
    private Button btnToday;
    private Button btnDone;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        store = new TodoStore(this);
        etQuick = findViewById(R.id.etQuick);
        tvStats = findViewById(R.id.tvStats);
        emptyView = findViewById(R.id.emptyView);
        btnAll = findViewById(R.id.btnAll);
        btnToday = findViewById(R.id.btnToday);
        btnDone = findViewById(R.id.btnDone);

        TextView title = findViewById(R.id.tvTitle);
        title.setText(getString(R.string.app_name) + " · " + DAY_FMT.format(new Date()));

        adapter = new TodoAdapter(this, visible, new TodoAdapter.OnAction() {
            @Override
            public void onToggle(Todo todo, boolean checked) {
                handleToggle(todo, checked);
            }

            @Override
            public void onEdit(Todo todo) {
                openEditor(todo);
            }

            @Override
            public void onDelete(Todo todo) {
                confirmDelete(todo);
            }
        });
        ((ListView) findViewById(R.id.listView)).setAdapter(adapter);

        findViewById(R.id.btnAdd).setOnClickListener(v -> quickAdd());
        findViewById(R.id.btnAdvanced).setOnClickListener(v -> openEditor(null));
        etQuick.setOnEditorActionListener((v, actionId, event) -> {
            quickAdd();
            return true;
        });

        btnAll.setOnClickListener(v -> setFilter(FILTER_ALL));
        btnToday.setOnClickListener(v -> setFilter(FILTER_TODAY));
        btnDone.setOnClickListener(v -> setFilter(FILTER_DONE));

        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void setFilter(int value) {
        filter = value;
        refresh();
    }

    private void quickAdd() {
        String text = etQuick.getText().toString().trim();
        if (TextUtils.isEmpty(text)) {
            Toast.makeText(this, R.string.title_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        Todo todo = new Todo(text);
        store.add(todo);
        etQuick.setText("");
        hideKeyboard();
        filter = FILTER_ALL;
        refresh();
        Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(etQuick.getWindowToken(), 0);
        }
    }

    private void handleToggle(Todo todo, boolean checked) {
        if (checked) {
            if (todo.repeatType != 0) {
                todo.deadline = Todo.nextOccurrence(todo);
                todo.hasDeadline = true;
                todo.doneCount++;
                todo.done = false;
                ReminderScheduler.schedule(this, todo);
                Toast.makeText(this, "已完成，下一次截止 " + FULL_FMT.format(new Date(todo.deadline)),
                        Toast.LENGTH_SHORT).show();
            } else {
                todo.done = true;
                todo.completedAt = System.currentTimeMillis();
                ReminderScheduler.cancel(this, todo);
            }
        } else {
            todo.done = false;
            todo.completedAt = 0;
            ReminderScheduler.schedule(this, todo);
        }
        store.update(todo);
        refresh();
    }

    private void confirmDelete(Todo todo) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete)
                .setMessage(getString(R.string.delete_confirm, todo.title))
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    store.remove(todo.id);
                    ReminderScheduler.cancel(this, todo);
                    refresh();
                    Toast.makeText(this, R.string.deleted, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void openEditor(final Todo existing) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_edit, null);
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(view);

        Window w = dialog.getWindow();
        if (w != null) {
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92);
            w.setAttributes(lp);
        }

        final TextView tvDialogTitle = view.findViewById(R.id.tvDialogTitle);
        final EditText etTitle = view.findViewById(R.id.etTitle);
        final Switch swDeadline = view.findViewById(R.id.swDeadline);
        final View rowDeadline = view.findViewById(R.id.rowDeadline);
        final Button btnDate = view.findViewById(R.id.btnDate);
        final Button btnTime = view.findViewById(R.id.btnTime);
        final Spinner spRepeat = view.findViewById(R.id.spRepeat);
        final View rowCustom = view.findViewById(R.id.rowCustom);
        final EditText etInterval = view.findViewById(R.id.etInterval);

        Calendar def = Calendar.getInstance();
        def.add(Calendar.DAY_OF_MONTH, 1);
        def.set(Calendar.HOUR_OF_DAY, 9);
        def.set(Calendar.MINUTE, 0);
        def.set(Calendar.SECOND, 0);
        def.set(Calendar.MILLISECOND, 0);
        final long[] deadline = {existing != null && existing.hasDeadline && existing.deadline > 0
                ? existing.deadline : def.getTimeInMillis()};

        tvDialogTitle.setText(existing == null ? R.string.new_todo : R.string.edit_todo);
        etTitle.setText(existing == null ? "" : existing.title);
        etTitle.setSelection(etTitle.getText().length());
        boolean hasDeadline = existing != null && existing.hasDeadline;
        swDeadline.setChecked(hasDeadline);
        rowDeadline.setVisibility(hasDeadline ? View.VISIBLE : View.GONE);
        spRepeat.setSelection(existing == null ? 0 : existing.repeatType);
        etInterval.setText(String.valueOf(existing != null && existing.repeatInterval > 0
                ? existing.repeatInterval : 3));
        rowCustom.setVisibility(spRepeat.getSelectedItemPosition() == 4 ? View.VISIBLE : View.GONE);

        final Runnable updateDeadlineButtons = () -> {
            btnDate.setText(DATE_FMT.format(new Date(deadline[0])));
            btnTime.setText(TIME_FMT.format(new Date(deadline[0])));
        };
        updateDeadlineButtons.run();

        swDeadline.setOnCheckedChangeListener((button, checked) -> {
            rowDeadline.setVisibility(checked ? View.VISIBLE : View.GONE);
            if (checked && deadline[0] <= System.currentTimeMillis()) {
                deadline[0] = def.getTimeInMillis();
                updateDeadlineButtons.run();
            }
        });

        btnDate.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(deadline[0]);
            DatePickerDialog picker = new DatePickerDialog(this,
                    (view1, year, month, day) -> {
                        Calendar cal = Calendar.getInstance();
                        cal.setTimeInMillis(deadline[0]);
                        cal.set(year, month, day);
                        deadline[0] = cal.getTimeInMillis();
                        updateDeadlineButtons.run();
                    }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH));
            picker.show();
        });

        btnTime.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(deadline[0]);
            TimePickerDialog picker = new TimePickerDialog(this,
                    (view1, hour, minute) -> {
                        Calendar cal = Calendar.getInstance();
                        cal.setTimeInMillis(deadline[0]);
                        cal.set(Calendar.HOUR_OF_DAY, hour);
                        cal.set(Calendar.MINUTE, minute);
                        deadline[0] = cal.getTimeInMillis();
                        updateDeadlineButtons.run();
                    }, c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE), true);
            picker.show();
        });

        spRepeat.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                rowCustom.setVisibility(position == 4 ? View.VISIBLE : View.GONE);
                if (position != 0 && !swDeadline.isChecked()) {
                    swDeadline.setChecked(true);
                }
            }

            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {
            }
        });

        view.findViewById(R.id.btnCancel).setOnClickListener(v -> dialog.dismiss());
        view.findViewById(R.id.btnSave).setOnClickListener(v -> {
            String title = etTitle.getText().toString().trim();
            if (TextUtils.isEmpty(title)) {
                Toast.makeText(this, R.string.title_empty, Toast.LENGTH_SHORT).show();
                return;
            }
            int repeat = spRepeat.getSelectedItemPosition();
            boolean useDeadline = swDeadline.isChecked();
            if (!useDeadline) {
                repeat = 0;
            }
            int interval;
            try {
                interval = Integer.parseInt(etInterval.getText().toString().trim());
            } catch (NumberFormatException e) {
                interval = 3;
            }
            interval = Math.max(1, Math.min(365, interval));

            Todo todo = existing == null ? new Todo(title) : existing;
            todo.title = title;
            todo.hasDeadline = useDeadline;
            todo.deadline = useDeadline ? deadline[0] : 0;
            todo.repeatType = repeat;
            todo.repeatInterval = interval;
            todo.done = false;
            todo.completedAt = 0;

            if (existing == null) {
                store.add(todo);
            } else {
                store.update(todo);
            }
            ReminderScheduler.cancel(this, todo);
            ReminderScheduler.schedule(this, todo);
            if (useDeadline) {
                ReminderScheduler.requestPermission(this);
            }
            dialog.dismiss();
            refresh();
            Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
        });

        dialog.show();
    }

    private void refresh() {
        List<Todo> all = store.all();
        long endToday = endOfToday();
        List<Todo> list = new ArrayList<>();
        for (Todo t : all) {
            if (filter == FILTER_ALL) {
                list.add(t);
            } else if (filter == FILTER_DONE && t.done) {
                list.add(t);
            } else if (filter == FILTER_TODAY && !t.done && (!t.hasDeadline || t.deadline <= endToday)) {
                list.add(t);
            }
        }
        Collections.sort(list, (a, b) -> {
            if (a.done != b.done) {
                return a.done ? 1 : -1;
            }
            if (!a.done) {
                if (a.hasDeadline != b.hasDeadline) {
                    return a.hasDeadline ? -1 : 1;
                }
                if (a.hasDeadline && a.deadline != b.deadline) {
                    return Long.compare(a.deadline, b.deadline);
                }
            } else {
                return Long.compare(b.completedAt, a.completedAt);
            }
            return Long.compare(b.createdAt, a.createdAt);
        });

        visible.clear();
        visible.addAll(list);
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(list.isEmpty() ? View.VISIBLE : View.GONE);

        int pending = 0;
        int done = 0;
        for (Todo t : all) {
            if (t.done) {
                done++;
            } else if (!t.hasDeadline || t.deadline <= endToday) {
                pending++;
            }
        }
        tvStats.setText(getString(R.string.today_count, pending, done));
        updateFilterButtons();
    }

    private long endOfToday() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 23);
        c.set(Calendar.MINUTE, 59);
        c.set(Calendar.SECOND, 59);
        c.set(Calendar.MILLISECOND, 999);
        return c.getTimeInMillis();
    }

    @SuppressWarnings("deprecation")
    private void updateFilterButtons() {
        Button[] buttons = {btnAll, btnToday, btnDone};
        for (int i = 0; i < buttons.length; i++) {
            boolean selected = i == filter;
            buttons[i].setBackgroundColor(getResources().getColor(
                    selected ? R.color.primary : R.color.chip_off));
            buttons[i].setTextColor(getResources().getColor(
                    selected ? android.R.color.white : R.color.text_secondary));
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 101 && grantResults.length > 0
                && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, R.string.permission_msg, Toast.LENGTH_SHORT).show();
        }
    }
}
