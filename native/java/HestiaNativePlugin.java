package com.matt.hestia;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;

import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import org.json.JSONArray;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Bridge between the HTML app and Android: calendar reading, widget data, widget taps. */
@CapacitorPlugin(
    name = "HestiaNative",
    permissions = { @Permission(alias = "calendar", strings = { Manifest.permission.READ_CALENDAR }) }
)
public class HestiaNativePlugin extends Plugin {

    public static final String PREFS = "hestia_widget";
    private String launchTarget = null;
    private String sharedText = null;

    @Override
    public void load() {
        Intent i = getActivity().getIntent();
        if (i != null) {
            launchTarget = i.getStringExtra("open");
            sharedText = sharedTextOf(i);
            if ("review".equals(launchTarget)) wakeForReview();
        }
        MorningReviewReceiver.arm(getContext());
    }

    /** Opened by the morning review: light the screen and ask for the fingerprint, so nothing shows over the lock screen. */
    private void wakeForReview() {
        android.app.Activity a = getActivity();
        if (a == null) return;
        a.runOnUiThread(() -> {
            if (Build.VERSION.SDK_INT >= 27) {
                a.setTurnScreenOn(true);
                android.app.KeyguardManager km = (android.app.KeyguardManager) a.getSystemService(Context.KEYGUARD_SERVICE);
                if (km != null && km.isKeyguardLocked()) km.requestDismissKeyguard(a, null);
            }
        });
        MorningReviewReceiver.clear(getContext());
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        String t = intent.getStringExtra("open");
        if ("review".equals(t)) wakeForReview();
        if (t != null) {
            JSObject d = new JSObject();
            d.put("target", t);
            notifyListeners("open", d);
        }
        String shared = sharedTextOf(intent);
        if (shared != null) {
            JSObject d = new JSObject();
            d.put("text", shared);
            notifyListeners("share", d);
        }
    }

    /** Text sent from another app's Share menu, such as Demeter's grocery list. */
    private static String sharedTextOf(Intent i) {
        if (!Intent.ACTION_SEND.equals(i.getAction())) return null;
        if (i.getType() == null || !i.getType().startsWith("text/")) return null;
        CharSequence t = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
        return t == null ? null : t.toString();
    }

    private SharedPreferences prefs() {
        return getContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @PluginMethod
    public void calendarStatus(PluginCall call) {
        JSObject r = new JSObject();
        r.put("granted", getPermissionState("calendar") == PermissionState.GRANTED);
        call.resolve(r);
    }

    @PluginMethod
    public void requestCalendar(PluginCall call) {
        if (getPermissionState("calendar") == PermissionState.GRANTED) {
            calendarStatus(call);
        } else {
            requestPermissionForAlias("calendar", call, "calendarPermCallback");
        }
    }

    @PermissionCallback
    private void calendarPermCallback(PluginCall call) {
        HestiaWidget.updateAll(getContext());
        calendarStatus(call);
    }

    @PluginMethod
    public void listCalendars(PluginCall call) {
        JSArray arr = new JSArray();
        for (CalendarReader.Cal c : CalendarReader.calendars(getContext())) {
            JSObject o = new JSObject();
            o.put("id", c.id);
            o.put("name", c.name);
            o.put("accountName", c.accountName);
            o.put("accountType", c.accountType);
            o.put("color", c.color);
            arr.put(o);
        }
        JSObject r = new JSObject();
        r.put("calendars", arr);
        call.resolve(r);
    }

    @PluginMethod
    public void listEvents(PluginCall call) {
        Long from = call.getLong("from");
        Long to = call.getLong("to");
        if (from == null || to == null) { call.reject("from and to are required"); return; }
        Set<String> ids = null;
        JSArray idArr = call.getArray("calendarIds");
        if (idArr != null) {
            ids = new HashSet<>();
            for (int i = 0; i < idArr.length(); i++) ids.add(idArr.optString(i));
        }
        List<CalendarReader.Ev> evs = CalendarReader.events(getContext(), from, to, ids);
        JSArray arr = new JSArray();
        for (CalendarReader.Ev e : evs) {
            JSObject o = new JSObject();
            o.put("calendarId", e.calendarId);
            o.put("title", e.title);
            o.put("begin", e.begin);
            o.put("end", e.end);
            o.put("allDay", e.allDay);
            o.put("color", e.color);
            o.put("calendarName", e.calendarName);
            arr.put(o);
        }
        JSObject r = new JSObject();
        r.put("events", arr);
        call.resolve(r);
    }

    /** The app hands the widget a small JSON summary: today's date, calendar modes and Hestia items. */
    @PluginMethod
    public void setWidgetData(PluginCall call) {
        String json = call.getString("json", "{}");
        prefs().edit().putString("data", json).apply();
        HestiaWidget.updateAll(getContext());
        call.resolve();
    }

    /** Card ids tapped Done on the widget, and tasks added with the widget's +, since the app last asked. */
    @PluginMethod
    public void takeWidgetActions(PluginCall call) {
        String s = prefs().getString("pending", "[]"), adds = prefs().getString("adds", "[]");
        prefs().edit().putString("pending", "[]").putString("adds", "[]").apply();
        JSObject r = new JSObject();
        try { r.put("done", new JSArray(s)); } catch (Exception e) { r.put("done", new JSArray()); }
        try { r.put("adds", new JSArray(adds)); } catch (Exception e) { r.put("adds", new JSArray()); }
        call.resolve(r);
    }

    /** The morning review: on or off, its time, and the line its notification shows. */
    @PluginMethod
    public void setMorningReview(PluginCall call) {
        String time = call.getString("time", "05:30");
        if (time == null || !time.matches("\\d{2}:\\d{2}")) time = "05:30";
        String body = call.getString("body", "");
        if (body != null && body.length() > 200) body = body.substring(0, 200);
        prefs().edit().putBoolean("mr_on", Boolean.TRUE.equals(call.getBoolean("on", true))).putString("mr_time", time).putString("mr_body", body == null ? "" : body).apply();
        MorningReviewReceiver.arm(getContext());
        JSObject r = new JSObject();
        boolean full = true;
        if (Build.VERSION.SDK_INT >= 34) full = ((android.app.NotificationManager) getContext().getSystemService(Context.NOTIFICATION_SERVICE)).canUseFullScreenIntent();
        r.put("fullScreen", full);
        call.resolve(r);
    }

    /** Android 14 lets people turn full-screen alerts off per app; this opens that switch. */
    @PluginMethod
    public void openFullScreenSettings(PluginCall call) {
        Intent i = Build.VERSION.SDK_INT >= 34 ? new Intent(android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getContext().getPackageName()))
            : new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, getContext().getPackageName());
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { getContext().startActivity(i); } catch (Exception e) { }
        call.resolve();
    }

    @PluginMethod
    public void takeSharedText(PluginCall call) {
        JSObject r = new JSObject();
        r.put("text", sharedText);
        sharedText = null;
        call.resolve(r);
    }

    @PluginMethod
    public void takeLaunchTarget(PluginCall call) {
        JSObject r = new JSObject();
        r.put("target", launchTarget);
        launchTarget = null;
        call.resolve(r);
    }

    // Atlas's summary (weight pace, last weigh-in, workout days). Empty if Atlas isn't installed or wasn't built on this PC.
    @PluginMethod
    public void readAtlas(PluginCall call) {
        JSObject r = new JSObject();
        r.put("json", "");
        try (Cursor c = getContext().getContentResolver().query(Uri.parse("content://com.yourname.atlas.hestialink/summary"), null, null, null, null)) {
            if (c != null && c.moveToFirst()) r.put("json", c.getString(0));
        } catch (Exception e) { /* not installed, or no permission */ }
        call.resolve(r);
    }
}
