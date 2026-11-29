package com.matt.hestia;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Invisible. Handles taps on the widget's scrolling list: Done marks the item, a tap on the text opens it in Hestia. */
public class WidgetTapActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent in = getIntent();
        String done = in.getStringExtra("done"), open = in.getStringExtra("open");
        if (done != null && done.length() < 100) HestiaWidget.markDone(this, done);
        else if (open != null && open.length() < 120) {
            Intent i = new Intent(this, MainActivity.class);
            i.putExtra("open", open);
            i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            startActivity(i);
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
