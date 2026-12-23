package com.matt.hestia;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

/** Full-screen home widget: month grid with labels on top, upcoming Hestia items with Done buttons below. */
public class HestiaWidget extends AppWidgetProvider {

    public static final String ACTION_DONE = "com.matt.hestia.WIDGET_DONE";
    public static final String ACTION_NAV = "com.matt.hestia.WIDGET_NAV";
    private static final int MAX_ROWS = 7;

    public static void updateAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        int[] ids = m.getAppWidgetIds(new ComponentName(ctx, HestiaWidget.class));
        for (int id : ids) update(ctx, m, id);
        TodoWidget.updateAll(ctx);
    }

    @Override
    public void onUpdate(Context ctx, AppWidgetManager m, int[] ids) {
        for (int id : ids) update(ctx, m, id);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context ctx, AppWidgetManager m, int id, Bundle opts) {
        update(ctx, m, id);
    }

    @Override
    public void onReceive(Context ctx, Intent intent) {
        super.onReceive(ctx, intent);
        // the receiver has to be exported for the launcher, so only our own taps (which carry the token) count
        if ((ACTION_DONE.equals(intent.getAction()) || ACTION_NAV.equals(intent.getAction())) && !token(ctx).equals(intent.getStringExtra("tok"))) return;
        if (ACTION_DONE.equals(intent.getAction())) {
            String cardId = intent.getStringExtra("cardId");
            if (cardId == null) return;
            markDone(ctx, cardId);
        } else if (ACTION_NAV.equals(intent.getAction())) {
            SharedPreferences p = ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE);
            int d = intent.getIntExtra("d", 0);
            int off = d == 0 ? 0 : p.getInt("monthOffset", 0) + d;
            p.edit().putInt("monthOffset", off).putString("monthOffsetDay", ymd(Calendar.getInstance())).apply();
            updateAll(ctx);
        } else if (Intent.ACTION_DATE_CHANGED.equals(intent.getAction()) || Intent.ACTION_TIME_CHANGED.equals(intent.getAction())) {
            updateAll(ctx);
        }
    }

    // ---------- data ----------

    static class Item {
        String id, title, date, time, kind;
        boolean repeat, overdue, pinned;
        int color, colorDark, onColor;
    }

    private static String ymd(Calendar c) {
        return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH));
    }

    // ---------- render ----------

    static void update(Context ctx, AppWidgetManager m, int widgetId) {
        SharedPreferences p = ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE);
        String theme = "auto";
        try { theme = new JSONObject(p.getString("data", "{}")).optString("theme", "auto"); } catch (Exception ignored) { }
        boolean systemDark = (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = theme.equals("dark") || (theme.equals("auto") && systemDark); // follows the app's Light / Dark / Match phone setting
        int bg = dark ? 0xFF1C1F23 : 0xFFFFFFFF;
        int fg = dark ? 0xFFECEDEE : 0xFF181818;
        int muted = dark ? 0xFFA3A7AD : 0xFF5C5C5C;
        int line = dark ? 0xFF33383E : 0xFFDDDBDA;
        int accent = dark ? 0xFF1B96FF : 0xFF0176D3;
        int task = dark ? 0xFF45C65A : 0xFF2E844A;
        int busy = dark ? 0xFF25292E : 0xFFECEBEA;

        List<Item> items = new ArrayList<>(), todos = new ArrayList<>();
        Map<String, String> modes = new HashMap<>();
        Set<String> hidden = new HashSet<>();
        Map<String, List<Integer>> barsByDay = new HashMap<>(); // day markers: her work days (bar) and trips (tint)
        Map<String, Integer> tintByDay = new HashMap<>();
        int shopCount = 0, shopStoreCount = 0;
        String win = "";
        JSONArray hist = null, later = null, rules = null, mrules = null; // done history, far tasks, repeat rules, marker rules
        String shopStore = "";
        try {
            JSONArray pend = new JSONArray(p.getString("pending", "[]"));
            for (int i = 0; i < pend.length(); i++) hidden.add(pend.getString(i));
            JSONObject d = new JSONObject(p.getString("data", "{}"));
            JSONArray arr = d.optJSONArray("items");
            if (arr != null) for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Item it = new Item();
                it.id = o.optString("id");
                it.title = o.optString("title");
                it.date = o.optString("date");
                it.time = o.isNull("time") ? null : o.optString("time", null);
                it.kind = o.optString("kind");
                it.repeat = o.optBoolean("repeat");
                it.overdue = o.optBoolean("overdue");
                it.pinned = o.optBoolean("pinned");
                it.color = parseColor(o.optString("color"), task);
                it.colorDark = parseColor(o.optString("colorDark"), task);
                it.onColor = parseColor(o.optString("onColor"), Color.WHITE);
                items.add(it);
            }
            JSONArray td = d.optJSONArray("todos"); // quick to-dos, no date: listed first
            if (td != null) for (int i = 0; i < td.length(); i++) {
                JSONObject o = td.getJSONObject(i);
                Item it = new Item();
                it.id = o.optString("id"); it.title = o.optString("title"); it.date = ""; it.kind = "todo";
                it.color = accent; it.colorDark = accent; it.onColor = Color.WHITE;
                todos.add(it);
            }
            JSONObject sh = d.optJSONObject("shop"); // gift items are already left out by the app
            if (sh != null) { shopCount = sh.optInt("count"); shopStore = sh.optString("store", ""); shopStoreCount = sh.optInt("storeCount"); }
            win = d.optString("win", "");
            hist = d.optJSONArray("hist");
            later = d.optJSONArray("later");
            rules = d.optJSONArray("rules");
            mrules = d.optJSONArray("mrules");
            JSONObject mk = d.optJSONObject("markers");
            if (mrules == null && mk != null && mk.names() != null) for (int i = 0; i < mk.names().length(); i++) {
                String day = mk.names().getString(i);
                JSONArray ms = mk.getJSONArray(day);
                for (int k = 0; k < ms.length(); k++) {
                    JSONObject mo = ms.getJSONObject(k);
                    int col = parseColor(dark ? mo.optString("cd") : mo.optString("c"), accent);
                    if ("tint".equals(mo.optString("k"))) { if (!tintByDay.containsKey(day)) tintByDay.put(day, col); }
                    else addBar(barsByDay, day, col);
                }
            }
            JSONObject cm = d.optJSONObject("calModes");
            if (cm != null) {
                JSONArray names = cm.names();
                if (names != null) for (int i = 0; i < names.length(); i++) modes.put(names.getString(i), cm.getString(names.getString(i)));
            }
        } catch (Exception ignored) { }

        Calendar now = Calendar.getInstance();
        String today = ymd(now);

        // size in px (portrait: min width, max height)
        Bundle o = m.getAppWidgetOptions(widgetId);
        float density = ctx.getResources().getDisplayMetrics().density;
        int wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 320);
        int hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 560);
        if (wDp < 200) wDp = 320;
        if (hDp < 250) hDp = 560;
        int padPx = Math.round(12 * density);
        int wPx = Math.round(wDp * density) - padPx * 2;
        int rows = Math.max(3, Math.min(MAX_ROWS, (int) ((hDp * 0.38f - 30) / 40)));
        int listHDp = 28 + rows * 40 + (shopCount > 0 ? 30 : 0);
        int gridHPx = Math.max(Math.round(180 * density), Math.round((hDp - listHDp - 40) * density) - padPx * 2);

        // month range
        Calendar first = Calendar.getInstance();
        first.set(Calendar.DAY_OF_MONTH, 1);
        first.set(Calendar.HOUR_OF_DAY, 0); first.set(Calendar.MINUTE, 0); first.set(Calendar.SECOND, 0); first.set(Calendar.MILLISECOND, 0);
        int monthOffset = today.equals(p.getString("monthOffsetDay", "")) ? p.getInt("monthOffset", 0) : 0; // a new day starts on this month
        first.add(Calendar.MONTH, monthOffset);
        int month = first.get(Calendar.MONTH);
        Calendar start = (Calendar) first.clone();
        start.add(Calendar.DAY_OF_MONTH, -(first.get(Calendar.DAY_OF_WEEK) - 1));
        int daysInMonth = first.getActualMaximum(Calendar.DAY_OF_MONTH);
        int weeks = (int) Math.ceil((first.get(Calendar.DAY_OF_WEEK) - 1 + daysInMonth) / 7.0);
        Calendar end = (Calendar) start.clone();
        end.add(Calendar.DAY_OF_MONTH, weeks * 7);

        // calendar events, honoring Show / Busy only / Hide (Google shows, work Exchange/Outlook is busy-only, others hidden unless chosen)
        Set<String> showIds = new HashSet<>();
        Set<String> busyIds = new HashSet<>();
        Set<String> markerIds = new HashSet<>();
        for (CalendarReader.Cal c : CalendarReader.calendars(ctx)) {
            String mode = modes.get(c.id);
            if (mode == null) {
                String t = c.accountType == null ? "" : c.accountType.toLowerCase(Locale.US);
                if (t.contains("google")) mode = "show";
                else if (t.contains("exchange") || t.contains("outlook") || t.contains("microsoft") || t.contains("office")) mode = "busy";
                else mode = "hide";
            }
            if (mode.equals("show")) showIds.add(c.id);
            else if (mode.equals("busy")) busyIds.add(c.id);
            else if (mode.equals("marker")) markerIds.add(c.id);
        }
        Set<String> wanted = new HashSet<>(showIds);
        wanted.addAll(busyIds);
        wanted.addAll(markerIds);
        List<CalendarReader.Ev> evs = wanted.isEmpty() ? new ArrayList<>() :
                CalendarReader.events(ctx, start.getTimeInMillis(), end.getTimeInMillis(), wanted);

        // labels per day
        Map<String, List<int[]>> colorsByDay = new HashMap<>();
        Map<String, List<String>> textByDay = new HashMap<>();
        SimpleDateFormat utcDay = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        utcDay.setTimeZone(TimeZone.getTimeZone("UTC"));
        SimpleDateFormat localDay = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        for (CalendarReader.Ev e : evs) {
            boolean isMarker = markerIds.contains(e.calendarId);
            boolean isBusy = busyIds.contains(e.calendarId);
            String label = isBusy ? "Busy" : (e.title == null || e.title.isEmpty() ? "(No title)" : e.title);
            int color = isBusy ? busy : (e.color != 0 ? (e.color | 0xFF000000) : accent);
            int textColor = isBusy ? muted : Color.WHITE;
            SimpleDateFormat f = e.allDay ? utcDay : localDay;
            Calendar c = Calendar.getInstance(e.allDay ? TimeZone.getTimeZone("UTC") : TimeZone.getDefault());
            c.setTimeInMillis(e.begin);
            String last = f.format(new java.util.Date(Math.max(e.begin, e.end - 1)));
            int mcol = e.color != 0 ? (e.color | 0xFF000000) : accent;
            for (int guard = 0; guard < 14; guard++) {
                String day = f.format(c.getTime());
                if (isMarker) { if (e.allDay) { if (!tintByDay.containsKey(day)) tintByDay.put(day, mcol); } else addBar(barsByDay, day, mcol); }
                else addLabel(colorsByDay, textByDay, day, label, color, textColor);
                if (day.compareTo(last) >= 0) break;
                c.add(Calendar.DAY_OF_MONTH, 1);
            }
        }
        for (Item it : items) {
            if (hidden.contains(it.id) && !it.repeat) continue;
            addLabel(colorsByDay, textByDay, it.date, it.title, dark ? it.colorDark : it.color, dark ? 0xFF111315 : it.onColor);
        }

        // any month: what was done (grey), far-off tasks, repeats past the app's window, and markers from their rules
        long g0 = dayNum(ymd(start)), g1 = g0 + weeks * 7 - 1, tNum = dayNum(today), wNum = win.isEmpty() ? tNum + 45 : dayNum(win);
        try {
            if (hist != null) for (int i = 0; i < hist.length(); i++) {
                JSONObject h = hist.getJSONObject(i); long n = dayNum(h.optString("d"));
                if (n >= g0 && n <= g1 && n <= tNum) addLabel(colorsByDay, textByDay, h.optString("d"), h.optString("t"), busy, muted);
            }
            if (later != null) for (int i = 0; i < later.length(); i++) {
                JSONObject jo = later.getJSONObject(i); long n = dayNum(jo.optString("d"));
                if (n >= g0 && n <= g1 && n > wNum) addLabel(colorsByDay, textByDay, jo.optString("d"), jo.optString("t"), parseColor(dark ? jo.optString("cd") : jo.optString("c"), task), dark ? 0xFF111315 : parseColor(jo.optString("o"), Color.WHITE));
            }
            if (rules != null) for (int i = 0; i < rules.length(); i++) {
                JSONObject jo = rules.getJSONObject(i); long n0 = dayNum(jo.optString("n")); int every = Math.max(1, jo.optInt("e", 7));
                Set<String> skip = new HashSet<>(); JSONArray sk = jo.optJSONArray("s"); if (sk != null) for (int k = 0; k < sk.length(); k++) skip.add(sk.getString(k));
                long from = Math.max(g0, wNum + 1); if (from > g1) continue;
                long n = n0 >= from ? n0 : n0 + ((from - n0 + every - 1) / every) * every;
                for (; n <= g1; n += every) { String day = dayStr(n); if (!skip.contains(day)) addLabel(colorsByDay, textByDay, day, jo.optString("t"), parseColor(dark ? jo.optString("cd") : jo.optString("c"), task), dark ? 0xFF111315 : parseColor(jo.optString("o"), Color.WHITE)); }
            }
            if (mrules != null) for (long n = g0; n <= g1; n++) {
                String day = dayStr(n);
                for (int i = 0; i < mrules.length(); i++) {
                    JSONObject mr = mrules.getJSONObject(i);
                    if (!markerOn(mr, day, n)) continue;
                    int col = parseColor(dark ? mr.optString("cd") : mr.optString("c"), accent);
                    if ("trip".equals(mr.optString("type"))) { if (!tintByDay.containsKey(day)) tintByDay.put(day, col); } else addBar(barsByDay, day, col);
                }
            }
        } catch (Exception ignored) { }

        Bitmap bmp = drawMonth(start, weeks, month, today, wPx, gridHPx, density, colorsByDay, textByDay, barsByDay, tintByDay, fg, muted, line, accent, bg);

        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.hestia_widget);
        rv.setInt(android.R.id.background, "setBackgroundColor", bg);
        rv.setTextViewText(R.id.w_month, new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(first.getTime()));
        rv.setTextColor(R.id.w_month, fg);
        rv.setTextColor(R.id.w_add, accent);
        rv.setTextColor(R.id.w_prev, accent);
        rv.setTextColor(R.id.w_next, accent);
        rv.setTextColor(R.id.w_today, accent);
        rv.setViewVisibility(R.id.w_today, monthOffset != 0 ? View.VISIBLE : View.GONE);
        rv.setOnClickPendingIntent(R.id.w_prev, navIntent(ctx, -1));
        rv.setOnClickPendingIntent(R.id.w_next, navIntent(ctx, 1));
        rv.setOnClickPendingIntent(R.id.w_today, navIntent(ctx, 0));
        rv.setTextColor(R.id.w_upcoming, fg);
        rv.setTextColor(R.id.w_empty, muted);
        rv.setInt(R.id.w_divider, "setBackgroundColor", line);
        rv.setImageViewBitmap(R.id.w_grid, bmp);

        rv.setOnClickPendingIntent(R.id.w_grid, openApp(ctx, "calendar", 1));
        rv.setOnClickPendingIntent(R.id.w_month, openApp(ctx, "calendar", 2));
        { Intent qa = new Intent(ctx, QuickAddActivity.class); qa.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
          rv.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(ctx, 3, qa, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE)); }
        rv.setOnClickPendingIntent(R.id.w_upcoming, openApp(ctx, "day", 4));

        // one shopping line: "Shopping · 6 items (Home Depot 3)"
        if (shopCount > 0) {
            String shopLine = "Shopping · " + shopCount + (shopCount == 1 ? " item" : " items");
            if (!shopStore.isEmpty()) shopLine += " (" + shopStore + " " + shopStoreCount + ")";
            rv.setTextViewText(R.id.w_shop, shopLine);
            rv.setTextColor(R.id.w_shop, accent);
            rv.setViewVisibility(R.id.w_shop, View.VISIBLE);
            rv.setOnClickPendingIntent(R.id.w_shop, openApp(ctx, "shop", 6));
        } else {
            rv.setViewVisibility(R.id.w_shop, View.GONE);
        }

        // upcoming list: overdue and pinned first, then by date and time, next 14 days, first occurrence only
        Calendar lim = Calendar.getInstance();
        lim.add(Calendar.DAY_OF_MONTH, 14);
        String limit = ymd(lim);
        List<Item> up = new ArrayList<>();
        for (Item it : items) if (!it.repeat && !hidden.contains(it.id) && it.date.compareTo(limit) <= 0 && (it.overdue || it.date.compareTo(today) >= 0)) up.add(it);
        up.sort((a, b) -> {
            if (a.overdue != b.overdue) return a.overdue ? -1 : 1;
            if (a.pinned != b.pinned) return a.pinned ? -1 : 1;
            int c = a.date.compareTo(b.date);
            if (c != 0) return c;
            String ta = a.time == null ? "99:99" : a.time, tb = b.time == null ? "99:99" : b.time;
            return ta.compareTo(tb);
        });

        List<Item> rowsList = new ArrayList<>();
        for (Item it : todos) if (!hidden.contains(it.id)) rowsList.add(it);
        rowsList.addAll(up);
        rv.removeAllViews(R.id.w_list);
        rv.setViewVisibility(R.id.w_empty, rowsList.isEmpty() ? View.VISIBLE : View.GONE);
        if (Build.VERSION.SDK_INT >= 31) {
            // Android 12+: one scrolling list. Taps go through a small invisible activity that marks done or opens the item.
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1);
            long n = 0;
            for (Item it : rowsList) {
                RemoteViews row = row(ctx, it, today, dark, fg, muted);
                if (!"event".equals(it.kind) && !"birthday".equals(it.kind)) row.setOnClickFillInIntent(R.id.r_done, new Intent().putExtra("done", it.id));
                row.setOnClickFillInIntent(R.id.r_text, new Intent().putExtra("open", target(it)));
                b.addItem(n++, row);
            }
            rv.setRemoteAdapter(R.id.w_scroll, b.build());
            Intent t = new Intent(ctx, WidgetTapActivity.class);
            t.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
            rv.setPendingIntentTemplate(R.id.w_scroll, PendingIntent.getActivity(ctx, 50, t, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
            rv.setViewLayoutHeight(R.id.w_scroll, rows * 40, TypedValue.COMPLEX_UNIT_DIP);
            rv.setViewVisibility(R.id.w_scroll, rowsList.isEmpty() ? View.GONE : View.VISIBLE);
            rv.setViewVisibility(R.id.w_list, View.GONE);
            rv.setTextViewText(R.id.w_upcoming, "Upcoming");
        } else {
            int shown = 0;
            for (Item it : rowsList) {
                if (shown >= rows) break;
                RemoteViews row = row(ctx, it, today, dark, fg, muted);
                if (!"event".equals(it.kind) && !"birthday".equals(it.kind)) row.setOnClickPendingIntent(R.id.r_done, doneIntent(ctx, it.id));
                row.setOnClickPendingIntent(R.id.r_text, openApp(ctx, target(it), 100 + shown));
                rv.addView(R.id.w_list, row);
                shown++;
            }
            rv.setTextViewText(R.id.w_upcoming, rowsList.size() > shown ? "Upcoming · " + (rowsList.size() - shown) + " more" : "Upcoming");
        }
        m.updateAppWidget(widgetId, rv);
    }

    private static String target(Item it) { return ("todo".equals(it.kind) ? "todo:" : "card:") + it.id; }

    private static RemoteViews row(Context ctx, Item it, String today, boolean dark, int fg, int muted) {
        RemoteViews row = new RemoteViews(ctx.getPackageName(), R.layout.hestia_widget_row);
        row.setTextViewText(R.id.r_title, it.title);
        row.setTextColor(R.id.r_title, fg);
        row.setTextViewText(R.id.r_meta, "todo".equals(it.kind) ? "To do" : meta(it, today));
        row.setTextColor(R.id.r_meta, it.overdue ? (dark ? 0xFFF5A623 : 0xFFA96404) : muted);
        // same as the app: tasks get a ring to check off, events a solid bar
        row.setTextViewText(R.id.r_done, "event".equals(it.kind) || "birthday".equals(it.kind) ? "\u258C" : "\u25EF");
        row.setTextColor(R.id.r_done, it.pinned ? (dark ? 0xFFFE8A8A : 0xFFBA0517) : (dark ? it.colorDark : it.color));
        return row;
    }

    // a Done tap from the scrolling list (WidgetTapActivity) or a static row
    static void markDone(Context ctx, String id) {
        SharedPreferences p = ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE);
        try {
            JSONArray a = new JSONArray(p.getString("pending", "[]"));
            a.put(id);
            p.edit().putString("pending", a.toString()).apply();
        } catch (Exception ignored) { }
        updateAll(ctx);
    }

    private static int parseColor(String hex, int fallback) {
        try { return hex == null || hex.isEmpty() ? fallback : Color.parseColor(hex.length() == 4 ? "#" + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2) + hex.charAt(3) + hex.charAt(3) : hex); }
        catch (Exception e) { return fallback; }
    }

    private static void addBar(Map<String, List<Integer>> bars, String day, int color) {
        List<Integer> l = bars.get(day);
        if (l == null) { l = new ArrayList<>(); bars.put(day, l); }
        l.add(color);
    }

    private static void addLabel(Map<String, List<int[]>> colors, Map<String, List<String>> texts, String day, String text, int color, int textColor) {
        List<int[]> c = colors.get(day);
        if (c == null) { c = new ArrayList<>(); colors.put(day, c); texts.put(day, new ArrayList<>()); }
        c.add(new int[] { color, textColor });
        texts.get(day).add(text);
    }

    private static String meta(Item it, String today) {
        String when;
        if (it.overdue) when = "Overdue";
        else if (it.date.equals(today)) when = "Today";
        else {
            try {
                SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                java.util.Date d = in.parse(it.date);
                Calendar tm = Calendar.getInstance(); tm.add(Calendar.DAY_OF_MONTH, 1);
                if (it.date.equals(ymd(tm))) when = "Tomorrow";
                else when = new SimpleDateFormat("EEE MMM d", Locale.getDefault()).format(d);
            } catch (Exception e) { when = it.date; }
        }
        if (it.time != null && !it.time.isEmpty()) {
            try {
                String[] hm = it.time.split(":");
                int h = Integer.parseInt(hm[0]);
                String ap = h >= 12 ? "PM" : "AM";
                int h12 = h % 12 == 0 ? 12 : h % 12;
                when += " · " + h12 + ":" + hm[1] + " " + ap;
            } catch (Exception ignored) { }
        }
        if (it.pinned) when += " · must answer";
        return when;
    }

    private static Bitmap drawMonth(Calendar start, int weeks, int month, String today, int w, int h, float dp,
                                    Map<String, List<int[]>> colors, Map<String, List<String>> texts,
                                    Map<String, List<Integer>> bars, Map<String, Integer> tints,
                                    int fg, int muted, int line, int accent, int bg) {
        Bitmap bmp = Bitmap.createBitmap(Math.max(w, 10), Math.max(h, 10), Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(bmp);
        cv.drawColor(bg);
        Paint ln = new Paint(Paint.ANTI_ALIAS_FLAG); ln.setColor(line); ln.setStrokeWidth(Math.max(1, dp));
        TextPaint dow = new TextPaint(Paint.ANTI_ALIAS_FLAG); dow.setColor(muted); dow.setTextSize(10 * dp); dow.setTypeface(Typeface.DEFAULT_BOLD); dow.setTextAlign(Paint.Align.CENTER);
        TextPaint num = new TextPaint(Paint.ANTI_ALIAS_FLAG); num.setTextSize(11 * dp); num.setTypeface(Typeface.DEFAULT_BOLD); num.setTextAlign(Paint.Align.CENTER);
        TextPaint lbl = new TextPaint(Paint.ANTI_ALIAS_FLAG); lbl.setTextSize(9 * dp);
        Paint chip = new Paint(Paint.ANTI_ALIAS_FLAG);

        float headH = 18 * dp;
        float cw = w / 7f, ch = (h - headH) / weeks;
        String[] names = { "S", "M", "T", "W", "T", "F", "S" };
        for (int i = 0; i < 7; i++) cv.drawText(names[i], cw * i + cw / 2, headH - 5 * dp, dow);
        cv.drawLine(0, headH, w, headH, ln);
        for (int r = 1; r < weeks; r++) cv.drawLine(0, headH + ch * r, w, headH + ch * r, ln);
        for (int c = 1; c < 7; c++) cv.drawLine(cw * c, headH, cw * c, h, ln);

        float numH = 17 * dp, chipH = 12 * dp, gap = 2 * dp;
        Calendar d = (Calendar) start.clone();
        for (int r = 0; r < weeks; r++) {
            for (int c = 0; c < 7; c++) {
                String key = ymd(d);
                float x = cw * c, y = headH + ch * r;
                boolean inMonth = d.get(Calendar.MONTH) == month;
                boolean isToday = key.equals(today);
                Integer tint = tints.get(key);
                if (tint != null) { // trip: light tint across the day cell
                    chip.setColor(tint); chip.setAlpha(inMonth ? 48 : 28);
                    cv.drawRect(x + ln.getStrokeWidth(), y + ln.getStrokeWidth(), x + cw, y + ch, chip);
                    chip.setAlpha(255);
                }
                float cx = x + 3 * dp + 8 * dp, cy = y + 3 * dp + 8 * dp;
                if (isToday) {
                    chip.setColor(accent);
                    cv.drawCircle(cx, cy, 8.5f * dp, chip);
                    num.setColor(Color.WHITE);
                } else {
                    num.setColor(inMonth ? fg : muted);
                }
                num.setAlpha(inMonth || isToday ? 255 : 120);
                cv.drawText(String.valueOf(d.get(Calendar.DAY_OF_MONTH)), cx, cy + 4 * dp, num);

                // work days: thin bars under the day number
                List<Integer> bs = bars.get(key);
                float barsH = 0;
                if (bs != null && !bs.isEmpty()) {
                    float bw = (cw - 4 * dp - (bs.size() - 1) * 2 * dp) / bs.size(), bx = x + 2 * dp, by = y + numH + 3 * dp;
                    for (int bc : bs) {
                        chip.setColor(bc); chip.setAlpha(inMonth ? 255 : 120);
                        cv.drawRoundRect(new RectF(bx, by, bx + bw, by + 3 * dp), 1.5f * dp, 1.5f * dp, chip);
                        bx += bw + 2 * dp;
                    }
                    chip.setAlpha(255);
                    barsH = 5 * dp;
                }
                List<int[]> cs = colors.get(key);
                List<String> ts = texts.get(key);
                if (cs != null) {
                    int n = cs.size();
                    int fitChips = Math.max(0, (int) ((ch - numH - 3 * dp - barsH) / (chipH + gap)));
                    int fit = n > fitChips ? Math.max(0, fitChips - 1) : n;
                    float cyTop = y + numH + 2 * dp + barsH;
                    for (int i = 0; i < fit; i++) {
                        RectF rr = new RectF(x + 2 * dp, cyTop, x + cw - 2 * dp, cyTop + chipH);
                        chip.setColor(cs.get(i)[0]);
                        chip.setAlpha(inMonth ? 255 : 130);
                        cv.drawRoundRect(rr, 2.5f * dp, 2.5f * dp, chip);
                        lbl.setColor(cs.get(i)[1]);
                        CharSequence t = TextUtils.ellipsize(ts.get(i), lbl, rr.width() - 4 * dp, TextUtils.TruncateAt.END);
                        cv.drawText(t, 0, t.length(), rr.left + 2 * dp, rr.bottom - 3 * dp, lbl);
                        cyTop += chipH + gap;
                    }
                    if (n > fit && fitChips > 0) {
                        lbl.setColor(muted);
                        cv.drawText("+" + (n - fit), x + 4 * dp, cyTop + chipH - 3 * dp, lbl);
                    }
                }
                d.add(Calendar.DAY_OF_MONTH, 1);
            }
        }
        return bmp;
    }

    private static PendingIntent openApp(Context ctx, String target, int req) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.putExtra("open", target);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    // whole days since 1970 for a yyyy-MM-dd string, and back
    private static long dayNum(String ymd) {
        try {
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC")); c.clear();
            c.set(Integer.parseInt(ymd.substring(0, 4)), Integer.parseInt(ymd.substring(5, 7)) - 1, Integer.parseInt(ymd.substring(8, 10)));
            return Math.floorDiv(c.getTimeInMillis(), 86400000L);
        } catch (Exception e) { return Long.MIN_VALUE / 4; }
    }
    private static String dayStr(long n) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC")); c.setTimeInMillis(n * 86400000L);
        return ymd(c);
    }
    private static boolean inList(JSONArray a, String v) {
        if (a == null) return false;
        for (int i = 0; i < a.length(); i++) if (v.equals(a.optString(i))) return true;
        return false;
    }
    // same rules as markerOn() in the app: trips, weekly or every other week on chosen days, or N on / M off
    private static boolean markerOn(JSONObject m, String day, long n) {
        String start = m.optString("start", ""), end = m.optString("end", "");
        if ("trip".equals(m.optString("type"))) return !start.isEmpty() && day.compareTo(start) >= 0 && day.compareTo(end.isEmpty() ? start : end) <= 0;
        if (inList(m.optJSONArray("skip"), day)) return false;
        if (inList(m.optJSONArray("add"), day)) return true;
        String every = m.optString("every", "0");
        if (every.equals("0") || every.isEmpty() || start.isEmpty() || day.compareTo(start) < 0 || (!end.isEmpty() && day.compareTo(end) > 0)) return false;
        long s0 = dayNum(start);
        if (every.equals("cycle")) { int on = m.optInt("on"), len = on + m.optInt("off"); return len > 0 && Math.floorMod(n - s0, (long) len) < on; }
        int dow = (int) Math.floorMod(n + 4, 7L); // 1970-01-01 was a Thursday; 0 = Sunday like JavaScript
        if (!inList(m.optJSONArray("days"), String.valueOf(dow))) return false;
        if (!every.equals("2")) return true;
        long ws = n - dow, ws0 = s0 - Math.floorMod(s0 + 4, 7L);
        return Math.floorMod((ws - ws0) / 7, 2L) == 0;
    }

    /** A random value made once per install; widget taps carry it so other apps can't fake them. */
    private static String token(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE);
        String t = p.getString("tok", null);
        if (t == null) { t = java.util.UUID.randomUUID().toString(); p.edit().putString("tok", t).commit(); }
        return t;
    }

    private static PendingIntent navIntent(Context ctx, int d) {
        Intent i = new Intent(ctx, HestiaWidget.class);
        i.setAction(ACTION_NAV);
        i.putExtra("d", d);
        i.putExtra("tok", token(ctx));
        return PendingIntent.getBroadcast(ctx, 2001 + d, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent doneIntent(Context ctx, String cardId) {
        Intent i = new Intent(ctx, HestiaWidget.class);
        i.setAction(ACTION_DONE);
        i.putExtra("cardId", cardId);
        i.putExtra("tok", token(ctx));
        return PendingIntent.getBroadcast(ctx, 1000 + (cardId.hashCode() & 0xfffff), i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
