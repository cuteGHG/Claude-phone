package de.germanpvp.claudephone;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Knopf "Erlauben"/"Ablehnen" in der Benachrichtigung -> Antwort ans Reply-Topic. */
public class ActionReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String rid = i.getStringExtra("rid");
        String decision = i.getStringExtra("d");
        int nid = i.getIntExtra("nid", 0);
        PendingResult pr = goAsync();
        new Thread(() -> {
            try {
                Cfg.post(Cfg.base(c) + "-r", rid + " " + decision);
                c.getSystemService(NotificationManager.class).cancel(nid);
            } catch (Exception e) {
                // Senden fehlgeschlagen: Benachrichtigung bleibt, einfach nochmal tippen
            } finally {
                pr.finish();
            }
        }).start();
    }
}
