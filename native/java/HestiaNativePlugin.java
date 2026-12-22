package com.matt.hestia;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;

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
        }
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        String t = intent.getStringExtra("open");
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
