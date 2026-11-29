package com.yourname.atlas;

import android.content.Context;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

// Atlas saves a short summary here; AtlasSummaryProvider hands it to Hestia
@CapacitorPlugin(name = "AtlasLink")
public class AtlasLinkPlugin extends Plugin {
    @PluginMethod
    public void save(PluginCall call) {
        String json = call.getString("json");
        if (json == null || json.length() > 100000) { call.reject("bad summary"); return; }
        getContext().getSharedPreferences(AtlasSummaryProvider.PREFS, Context.MODE_PRIVATE).edit().putString("json", json).apply();
        call.resolve();
    }
}
