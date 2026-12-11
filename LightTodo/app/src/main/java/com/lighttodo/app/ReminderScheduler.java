package com.lighttodo.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.List;

/** 到点提醒：使用系统 AlarmManager + 通知，无后台常驻服务。 */
public final class ReminderScheduler {
    private static final String CHANNEL_ID = "todo_reminder";

    private ReminderScheduler() {
    }

    public static boolean canNotify(Context c) {
        return Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    public static void requestPermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33 && !canNotify(activity)) {
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
        }
    }

    public static void ensureChannel(Context c) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, c.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_HIGH);
            channel.enableVibration(true);
            nm.createNotificationChannel(channel);
        }
    }

    public static void schedule(Context c, Todo t) {
        cancel(c, t);
        if (t == null || t.done || !t.hasDeadline || t.deadline <= System.currentTimeMillis()) {
            return;
        }
        ensureChannel(c);
        Intent intent = new Intent(c, ReminderReceiver.class);
        intent.putExtra("todo_id", t.id);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(c, (int) t.id, intent, flags);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (Build.VERSION.SDK_INT >= 23) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t.deadline, pi);
        } else {
            am.setExact(AlarmManager.RTC_WAKEUP, t.deadline, pi);
        }
    }

    public static void cancel(Context c, Todo t) {
        if (t == null) {
            return;
        }
        Intent intent = new Intent(c, ReminderReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pi = PendingIntent.getBroadcast(c, (int) t.id, intent, flags);
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        am.cancel(pi);
    }

    public static void scheduleAll(Context c, List<Todo> todos) {
        ensureChannel(c);
        for (Todo t : todos) {
            schedule(c, t);
        }
    }

    public static void showNotification(Context c, Todo t) {
        if (!canNotify(c)) {
            return;
        }
        ensureChannel(c);
        Notification.Builder builder;
        if (Build.VERSION.SDK_INT >= 26) {
            builder = new Notification.Builder(c, CHANNEL_ID);
        } else {
            builder = new Notification.Builder(c);
        }
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent open = PendingIntent.getActivity(c, 200, new Intent(c, MainActivity.class), flags);
        builder.setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(c.getString(R.string.reminder_title))
                .setContentText(t.title + " · " + c.getString(R.string.notification_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setDefaults(Notification.DEFAULT_ALL);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.notify((int) t.id, builder.build());
    }
}
