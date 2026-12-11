package com.lighttodo.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        long id = intent.getLongExtra("todo_id", -1);
        TodoStore store = new TodoStore(context);
        Todo todo = store.find(id);
        if (todo == null || todo.done || !todo.hasDeadline) {
            return;
        }
        ReminderScheduler.showNotification(context, todo);
        if (todo.repeatType != 0) {
            todo.deadline = Todo.nextOccurrence(todo);
            store.update(todo);
            ReminderScheduler.schedule(context, todo);
        }
    }
}
