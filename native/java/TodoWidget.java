package com.matt.hestia;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The to-do widget: a list name you tap to switch lists, a +, and tasks you tick off. No calendar. */
public class TodoWidget extends AppWidgetProvider {

    public static void updateAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        int[] ids = m.getAppWidgetIds(new ComponentName(ctx, TodoWidget.class));
        for (int id : ids) update(ctx, m, id);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) { for (int id : ids) update(ctx, m, id); }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager m, int id, Bundle opts) { update(ctx, m, id); }

    @Override
    public void onDeleted(Context ctx, int[] ids) {
        SharedPreferences.Editor e = ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE).edit();
        for (int id : ids) e.remove("todoList_" + id);
        e.apply();
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        if (Intent.ACTION_DATE_CHANGED.equals(intent.getAction()) || Intent.ACTION_TIME_CHANGED.equals(intent.getAction())) updateAll(ctx);
    }

    static String listOf(Context ctx, int widgetId) {
        return ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE).getString("todoList_" + widgetId, "today");
    }

    private static String ymd(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    static void update(Context ctx, AppWidgetManager m, int widgetId) {
        SharedPreferences p = ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE);
        String list = listOf(ctx, widgetId), listName = "Today", theme = "auto";
        JSONArray tasks = new JSONArray();
        Set<String> hidden = new HashSet<>();
        try {
            JSONArray pend = new JSONArray(p.getString("pending", "[]"));
            for (int i = 0; i < pend.length(); i++) hidden.add(pend.getString(i));
            JSONObject d = new JSONObject(p.getString("data", "{}"));
            theme = d.optString("theme", "auto");
            JSONArray t = d.optJSONArray("tasks");
            if (t != null) tasks = t;
            JSONArray ls = d.optJSONArray("lists");
            if (ls != null) for (int i = 0; i < ls.length(); i++) { JSONObject o = ls.getJSONObject(i); if (list.equals(o.optString("id"))) listName = o.optString("n", listName); }
        } catch (Exception ignored) { }

        boolean systemDark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = theme.equals("dark") || (theme.equals("auto") && systemDark);
        int bg = dark ? 0xFF1C1F23 : 0xFFFFFFFF, fg = dark ? 0xFFECEDEE : 0xFF181818, muted = dark ? 0xFFA3A7AD : 0xFF5C5C5C;
        int accent = dark ? 0xFF1B96FF : 0xFF0176D3, late = dark ? 0xFFF5A623 : 0xFFA96404;

        Calendar c = Calendar.getInstance();
        String today = ymd(c);
        c.add(Calendar.DAY_OF_MONTH, 1);
        String tomorrow = ymd(c);

        List<JSONObject> rows = new ArrayList<>();
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject o = tasks.optJSONObject(i);
            if (o == null || hidden.contains(o.optString("id"))) continue;
            String due = o.optString("d", "");
            boolean keep;
            if (list.equals("today")) keep = due.isEmpty() || due.compareTo(today) <= 0;
            else if (list.equals("all")) keep = true;
            else keep = list.equals(o.optString("b"));
            if (keep) rows.add(o);
        }

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.todo_widget);
        rv.setInt(android.R.id.background, "setBackgroundColor", bg);
        rv.setTextViewText(R.id.t_list, listName + " \u25BE");
        rv.setTextColor(R.id.t_list, fg);
        rv.setTextColor(R.id.t_add, accent);
        rv.setTextColor(R.id.t_empty, muted);
        rv.setViewVisibility(R.id.t_empty, rows.isEmpty() ? View.VISIBLE : View.GONE);

        Intent pick = new Intent(ctx, TodoListActivity.class);
        pick.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId);
        pick.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        rv.setOnClickPendingIntent(R.id.t_list, PendingIntent.getActivity(ctx, 6000 + widgetId, pick, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        Intent qa = new Intent(ctx, QuickAddActivity.class);
        if (list.equals("today")) qa.putExtra("today", true);
        else if (!list.equals("all")) qa.putExtra("b", list);
        qa.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        rv.setOnClickPendingIntent(R.id.t_add, PendingIntent.getActivity(ctx, 7000 + widgetId, qa, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

        if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1);
            for (JSONObject o : rows) {
                RemoteViews row = row(ctx, o, list, today, tomorrow, dark, fg, muted, late, accent);
                row.setOnClickFillInIntent(R.id.tr_done, new Intent().putExtra("done", o.optString("id")));
                row.setOnClickFillInIntent(R.id.tr_text, new Intent().putExtra("open", "card:" + o.optString("id")));
                b.addItem(o.optString("id").hashCode(), row);
            }
            rv.setRemoteAdapter(R.id.t_scroll, b.build());
            Intent t = new Intent(ctx, WidgetTapActivity.class);
            t.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            rv.setPendingIntentTemplate(R.id.t_scroll, PendingIntent.getActivity(ctx, 51, t, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
            rv.setViewVisibility(R.id.t_scroll, rows.isEmpty() ? View.GONE : View.VISIBLE);
        } else {
            rv.setViewVisibility(R.id.t_scroll, View.GONE);
            rv.setViewVisibility(R.id.t_static, View.VISIBLE);
            rv.removeAllViews(R.id.t_static);
            int n = 0;
            for (JSONObject o : rows) {
                if (n >= 6) break;
                RemoteViews row = row(ctx, o, list, today, tomorrow, dark, fg, muted, late, accent);
                Intent t = new Intent(ctx, WidgetTapActivity.class).putExtra("done", o.optString("id"));
                t.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
                row.setOnClickPendingIntent(R.id.tr_done, PendingIntent.getActivity(ctx, 8000 + (o.optString("id").hashCode() & 0xffff), t, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
                rv.addView(R.id.t_static, row);
                n++;
            }
        }
        m.updateAppWidget(widgetId, rv);
    }

    private static RemoteViews row(Context ctx, JSONObject o, String list, String today, String tomorrow, boolean dark, int fg, int muted, int late, int accent) {
        RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.todo_widget_row);
        row.setTextViewText(R.id.tr_title, o.optString("t"));
        row.setTextColor(R.id.tr_title, fg);
        row.setTextColor(R.id.tr_done, parseColor(dark ? o.optString("cd") : o.optString("c"), accent));
        String due = o.optString("d", ""), when = "";
        boolean isLate = !due.isEmpty() && due.compareTo(today) < 0;
        if (isLate) {
            long days = daysBetween(due, today);
            when = days == 1 ? "Yesterday" : days + " days late";
        } else if (due.equals(today)) when = list.equals("today") ? "" : "Today";
        else if (due.equals(tomorrow)) when = "Tomorrow";
        else if (!due.isEmpty()) {
            try { when = new SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(due)); } catch (Exception ignored) { }
        }
        String bucket = list.equals("today") || list.equals("all") ? o.optString("bn", "") : "";
        String meta = when.isEmpty() ? bucket : (bucket.isEmpty() ? when : when + " \u00B7 " + bucket);
        row.setTextViewText(R.id.tr_meta, meta);
        row.setTextColor(R.id.tr_meta, isLate ? late : muted);
        row.setViewVisibility(R.id.tr_meta, meta.isEmpty() ? View.GONE : View.VISIBLE);
        return row;
    }

    private static long daysBetween(String a, String b) {
        try {
            SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            return Math.round((f.parse(b).getTime() - f.parse(a).getTime()) / 86400000.0);
        } catch (Exception e) { return 1; }
    }

    private static int parseColor(String hex, int fallback) {
        try { return hex == null || hex.isEmpty() ? fallback : Color.parseColor(hex.length() == 4 ? "#" + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2) + hex.charAt(3) + hex.charAt(3) : hex); }
        catch (Exception e) { return fallback; }
    }
}
