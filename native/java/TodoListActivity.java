package com.matt.hestia;

import android.app.Activity;
import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** The to-do widget's list menu: Today, All tasks, then each bucket. */
public class TodoListActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int widgetId = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return; }
        SharedPreferences p = getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE);
        List<String> ids = new ArrayList<>(), names = new ArrayList<>();
        try {
            JSONArray ls = new JSONObject(p.getString("data", "{}")).optJSONArray("lists");
            if (ls != null) for (int i = 0; i < ls.length(); i++) { JSONObject o = ls.getJSONObject(i); ids.add(o.optString("id")); names.add(o.optString("n")); }
        } catch (Exception ignored) { }
        if (ids.isEmpty()) { ids.add("today"); names.add("Today"); ids.add("all"); names.add("All tasks"); }
        int current = Math.max(0, ids.indexOf(TodoWidget.listOf(this, widgetId)));
        new AlertDialog.Builder(this)
            .setSingleChoiceItems(names.toArray(new String[0]), current, (dlg, which) -> {
                p.edit().putString("todoList_" + widgetId, ids.get(which)).apply();
                TodoWidget.update(this, AppWidgetManager.getInstance(this), widgetId);
                dlg.dismiss();
            })
            .setOnDismissListener(d -> finish())
            .show();
    }
}
