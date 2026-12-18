package de.germanpvp.claudephone;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.drawable.Icon;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.IBinder;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

/** Haelt EINE Streaming-Verbindung zum Topic offen (kein Polling) und zeigt Benachrichtigungen. */
public class ListenService extends Service {
    private static final String CH_SVC = "svc", CH_ASK = "ask", CH_DONE = "done";

    private volatile boolean run;
    private volatile HttpURLConnection conn;
    private Thread worker;
    private ConnectivityManager cm;
    private ConnectivityManager.NetworkCallback netCb;
    private boolean firstNet = true;
    // erst Startzeit (unix s), danach ID der letzten Nachricht -> nach Verbindungsabbruch nichts verpasst
    private String since = String.valueOf(System.currentTimeMillis() / 1000);

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        channels(this);
        Notification n = svcNotif("Verbinde …");
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        if (worker == null) {
            run = true;
            worker = new Thread(this::loop, "listen");
            worker.start();
            cm = getSystemService(ConnectivityManager.class);
            netCb = new ConnectivityManager.NetworkCallback() {
                @Override public void onAvailable(Network net) {
                    // erster Aufruf kommt direkt bei der Registrierung -> ignorieren
                    if (firstNet) { firstNet = false; return; }
                    kick(); // Netzwechsel: tote Verbindung sofort verwerfen, neu aufbauen
                }
            };
            cm.registerDefaultNetworkCallback(netCb);
        }
        return START_STICKY;
    }

    @Override public void onDestroy() {
        run = false;
        if (netCb != null) cm.unregisterNetworkCallback(netCb);
        kick();
    }

    private void kick() {
        new Thread(() -> {
            HttpURLConnection c = conn;
            if (c != null) c.disconnect();
            Thread w = worker;
            if (w != null) w.interrupt();
        }).start();
    }

    private void loop() {
        long wait = 2000;
        while (run) {
            try {
                HttpURLConnection c = (HttpURLConnection)
                        new URL(Cfg.base(this) + "/json?since=" + since).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(120000); // ntfy schickt alle ~45 s ein Keepalive
                conn = c;
                BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                status("Verbunden");
                wait = 2000;
                for (String line; run && (line = r.readLine()) != null; ) handle(line);
            } catch (Exception e) {
                // Verbindung weg -> unten neu aufbauen
            }
            if (!run) break;
            status("Getrennt – neuer Versuch …");
            try { Thread.sleep(wait); } catch (InterruptedException ignored) { }
            wait = Math.min(wait * 2, 60000);
        }
    }

    private void handle(String line) throws Exception {
        JSONObject o = new JSONObject(line);
        if (!"message".equals(o.optString("event"))) return;
        since = o.optString("id", since);
        JSONArray tags = o.optJSONArray("tags");
        String kind = tags == null ? "" : tags.optString(0);
        String title = o.optString("title", "Claude");
        String msg = o.optString("message");
        if ("ask".equals(kind)) {
            // alte Anfragen (Hook hat laengst aufgegeben) nicht mehr anzeigen
            if (System.currentTimeMillis() / 1000 - o.optLong("time") < 600) {
                showAsk(this, tags.optString(1), title, msg);
            }
        } else {
            showInfo(this, title, msg);
        }
    }

    // ---- Benachrichtigungen ----

    static void channels(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CH_SVC, "Verbindung", NotificationManager.IMPORTANCE_MIN));
        nm.createNotificationChannel(new NotificationChannel(CH_ASK, "Rückfragen", NotificationManager.IMPORTANCE_HIGH));
        nm.createNotificationChannel(new NotificationChannel(CH_DONE, "Fertig / Info", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static void showAsk(Context c, String rid, String title, String msg) {
        channels(c);
        int nid = rid.hashCode();
        Notification n = new Notification.Builder(c, CH_ASK)
                .setSmallIcon(R.drawable.ic)
                .setContentTitle(title)
                .setContentText(msg)
                .setStyle(new Notification.BigTextStyle().bigText(msg))
                .setTimeoutAfter(600_000)
                .addAction(action(c, rid, nid, "allow", "Erlauben"))
                .addAction(action(c, rid, nid, "deny", "Ablehnen"))
                .build();
        c.getSystemService(NotificationManager.class).notify(nid, n);
    }

    static void showInfo(Context c, String title, String msg) {
        channels(c);
        Notification n = new Notification.Builder(c, CH_DONE)
                .setSmallIcon(R.drawable.ic)
                .setContentTitle(title)
                .setContentText(msg)
                .setStyle(new Notification.BigTextStyle().bigText(msg))
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build();
        c.getSystemService(NotificationManager.class).notify((int) System.nanoTime(), n);
    }

    private static Notification.Action action(Context c, String rid, int nid, String decision, String label) {
        Intent i = new Intent(c, ActionReceiver.class)
                .putExtra("rid", rid).putExtra("d", decision).putExtra("nid", nid);
        // requestCode muss je Knopf eindeutig sein, Extras zaehlen fuer PendingIntent-Gleichheit nicht
        PendingIntent pi = PendingIntent.getBroadcast(c, (rid + decision).hashCode(), i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(Icon.createWithResource(c, R.drawable.ic), label, pi).build();
    }

    private Notification svcNotif(String text) {
        return new Notification.Builder(this, CH_SVC)
                .setSmallIcon(R.drawable.ic)
                .setContentTitle("Claude Phone")
                .setContentText(text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE))
                .build();
    }

    private void status(String s) {
        getSystemService(NotificationManager.class).notify(1, svcNotif(s));
    }
}
