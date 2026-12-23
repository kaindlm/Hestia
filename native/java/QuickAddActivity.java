package com.matt.hestia;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.UUID;

/** The widget's +: one line, type, Enter. The task goes on the widget's To do right away and into Hestia next time it opens. */
public class QuickAddActivity extends Activity {
    private boolean saved = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("Add a task");
        EditText in = new EditText(this);
        in.setSingleLine(true);
        in.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        in.setImeOptions(EditorInfo.IME_ACTION_DONE);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        in.setPadding(pad, pad / 2, pad, pad);
        in.setMinWidth((int) (280 * getResources().getDisplayMetrics().density));
        in.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE || (ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN)) { add(in.getText().toString()); return true; }
            return false;
        });
        setContentView(in);
        in.requestFocus();
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
    }

    private void add(String text) {
        String title = text.trim();
        if (title.length() > 200) title = title.substring(0, 200);
        if (!title.isEmpty() && !saved) {
            saved = true;
            String id = "w" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
            SharedPreferences p = getSharedPreferences(HestiaNativePlugin.PREFS, Context.MODE_PRIVATE);
            try {
                JSONArray adds = new JSONArray(p.getString("adds", "[]"));
                String b = getIntent().getStringExtra("b");
                boolean today = getIntent().getBooleanExtra("today", false);
                JSONObject add = new JSONObject().put("id", id).put("title", title);
                if (b != null && b.length() < 60) add.put("b", b);
                if (today) add.put("today", true);
                adds.put(add);
                JSONObject data = new JSONObject(p.getString("data", "{}"));
                JSONArray todos = data.optJSONArray("todos");
                if (todos == null) todos = new JSONArray();
                if (b == null && !today) todos.put(new JSONObject().put("id", id).put("title", title));
                data.put("todos", todos);
                JSONArray tasks = data.optJSONArray("tasks");
                if (tasks == null) tasks = new JSONArray();
                JSONObject t = new JSONObject().put("id", id).put("t", title).put("d", today ? new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date()) : "").put("b", b == null ? "" : b);
                tasks.put(t);
                data.put("tasks", tasks);
                p.edit().putString("adds", adds.toString()).putString("data", data.toString()).apply();
            } catch (Exception ignored) { }
            HestiaWidget.updateAll(this);
        }
        finish();
    }
}
