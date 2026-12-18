package de.germanpvp.claudephone;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.math.BigInteger;
import java.security.SecureRandom;

public class MainActivity extends Activity {
    private EditText server, topic;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences p = Cfg.p(this);
        if (p.getString("topic", "").isEmpty()) {
            p.edit().putString("topic", "claude-" + new BigInteger(100, new SecureRandom()).toString(36)).apply();
        }

        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setFitsSystemWindows(true);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        l.setPadding(pad, pad, pad, pad);

        TextView t = new TextView(this);
        t.setTextSize(18);
        t.setText("Claude Phone\n\nErlaubnis-Anfragen von Claude Code per Knopfdruck beantworten und eine Meldung bekommen, wenn Claude fertig ist.");
        l.addView(t);

        server = field(l, "Server", p.getString("server", "https://ntfy.sh"));
        topic = field(l, "Topic (geheim halten – wer es kennt, kann antworten)", p.getString("topic", ""));

        button(l, "Speichern & starten", v -> start());
        button(l, "Stoppen", v -> stop());
        button(l, "PC-Konfiguration kopieren", v -> copyConfig());
        button(l, "Akku-Optimierung ausschalten", v -> startActivity(new Intent(
                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))));
        button(l, "Test-Benachrichtigung", v -> ListenService.showAsk(this, "test", "Claude fragt: Test", "Tippe Erlauben oder Ablehnen."));

        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);
    }

    private EditText field(LinearLayout l, String label, String value) {
        TextView t = new TextView(this);
        t.setText(label);
        l.addView(t);
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setText(value);
        l.addView(e);
        return e;
    }

    private void button(LinearLayout l, String text, View.OnClickListener c) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(c);
        l.addView(b);
    }

    private void save() {
        Cfg.p(this).edit()
                .putString("server", server.getText().toString().trim().replaceAll("/+$", ""))
                .putString("topic", topic.getText().toString().trim())
                .apply();
    }

    private void start() {
        save();
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Cfg.p(this).edit().putBoolean("on", true).apply();
        stopService(new Intent(this, ListenService.class)); // neue Einstellungen -> frischer Start
        startForegroundService(new Intent(this, ListenService.class));
        Toast.makeText(this, "Läuft", Toast.LENGTH_SHORT).show();
    }

    private void stop() {
        Cfg.p(this).edit().putBoolean("on", false).apply();
        stopService(new Intent(this, ListenService.class));
    }

    private void copyConfig() {
        save();
        SharedPreferences p = Cfg.p(this);
        String json = "{\"server\":\"" + p.getString("server", "") + "\",\"topic\":\"" + p.getString("topic", "") + "\"}";
        getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("claude-phone", json));
        Toast.makeText(this, "Kopiert – am PC als ~/.claude/phone.json speichern", Toast.LENGTH_LONG).show();
    }
}
