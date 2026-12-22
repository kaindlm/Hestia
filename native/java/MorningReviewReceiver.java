package com.matt.hestia;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Calendar;

/** The morning review: an alarm at the set time posts a notification that opens the review full screen, like an alarm clock does. */
public class MorningReviewReceiver extends BroadcastReceiver {
    static final String ACTION = "com.matt.hestia.MORNING_REVIEW";
    static final String CHANNEL = "morning_review";
    static final int NOTIF_ID = 5300;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (ACTION.equals(a)) show(ctx);
        arm(ctx); // also re-arms after a reboot or an app update
    }

    static SharedPreferences prefs(Context ctx) { return ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE); }

    /** Sets the next alarm, or clears it when the review is off. */
    static void arm(Context ctx) {
        SharedPreferences p = prefs(ctx);
        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        PendingIntent fire = PendingIntent.getBroadcast(ctx, 5301, new Intent(ctx, MorningReviewReceiver.class).setAction(ACTION), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        am.cancel(fire);
        if (!p.getBoolean("mr_on", false)) return;
        String[] hm = p.getString("mr_time", "05:30").split(":");
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, Integer.parseInt(hm[0]));
        c.set(Calendar.MINUTE, Integer.parseInt(hm[1]));
        c.set(Calendar.SECOND, 0); c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= System.currentTimeMillis() + 1000) c.add(Calendar.DAY_OF_MONTH, 1);
        PendingIntent show = PendingIntent.getActivity(ctx, 5302, openIntent(ctx), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try { am.setAlarmClock(new AlarmManager.AlarmClockInfo(c.getTimeInMillis(), show), fire); }
        catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.getTimeInMillis(), fire); } // no exact-alarm permission: close to the time
    }

    static Intent openIntent(Context ctx) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.putExtra("open", "review");
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return i;
    }

    static void show(Context ctx) {
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Morning review", NotificationManager.IMPORTANCE_HIGH);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
            nm.createNotificationChannel(ch);
        }
        PendingIntent open = PendingIntent.getActivity(ctx, 5303, openIntent(ctx), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String body = prefs(ctx).getString("mr_body", "");
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(ctx, CHANNEL) : new Notification.Builder(ctx);
        int icon = ctx.getResources().getIdentifier("ic_stat_hestia", "drawable", ctx.getPackageName());
        b.setSmallIcon(icon != 0 ? icon : ctx.getApplicationInfo().icon)
            .setContentTitle("Morning review")
            .setContentText(body)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setPriority(Notification.PRIORITY_MAX)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .setAutoCancel(true)
            .setOngoing(true);
        nm.notify(NOTIF_ID, b.build());
    }

    static void clear(Context ctx) {
        ((NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE)).cancel(NOTIF_ID);
    }
}
