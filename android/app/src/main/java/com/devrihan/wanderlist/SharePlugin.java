package com.devrihan.wanderlist;

import android.content.Intent;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Receives text shared to Wanderlist from other apps (Instagram, Google Maps, Zomato…).
 * A share that launches the app is kept until the web side asks for it; one that arrives
 * while the app is open is pushed as a "shared" event.
 */
@CapacitorPlugin(name = "ShareTarget")
public class SharePlugin extends Plugin {
    private String pending;

    @Override
    public void load() {
        pending = textOf(getActivity().getIntent());
    }

    @Override
    protected void handleOnNewIntent(Intent intent) {
        super.handleOnNewIntent(intent);
        String text = textOf(intent);
        if (text == null) return;
        if (hasListeners("shared")) {
            JSObject data = new JSObject();
            data.put("text", text);
            notifyListeners("shared", data);
        } else {
            pending = text;
        }
    }

    @PluginMethod
    public void takePending(PluginCall call) {
        JSObject ret = new JSObject();
        ret.put("text", pending);
        pending = null;
        call.resolve(ret);
    }

    private static String textOf(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return null;
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        String subject = intent.getStringExtra(Intent.EXTRA_SUBJECT);
        if (text == null || text.trim().isEmpty()) return null;
        // Consume it so a config change or resume doesn't deliver the same share twice.
        intent.setAction(Intent.ACTION_MAIN);
        return subject != null && !text.contains(subject) ? subject + "\n" + text : text;
    }
}
