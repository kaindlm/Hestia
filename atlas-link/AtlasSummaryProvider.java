package com.yourname.atlas;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;

// Read-only. The manifest guards it with a signature permission, so only apps built with the same key (Hestia) can read it.
public class AtlasSummaryProvider extends ContentProvider {
    static final String PREFS = "hestia_link";

    @Override public boolean onCreate() { return true; }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Context ctx = getContext();
        MatrixCursor c = new MatrixCursor(new String[] { "json" });
        if (ctx != null) c.addRow(new Object[] { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("json", "") });
        return c;
    }

    @Override public String getType(Uri uri) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
