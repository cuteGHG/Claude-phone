package de.germanpvp.claudephone;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Cfg.p(c).getBoolean("on", false)) {
            c.startForegroundService(new Intent(c, ListenService.class));
        }
    }
}
