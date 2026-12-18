package de.germanpvp.claudephone;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.IOException;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

final class Cfg {
    static SharedPreferences p(Context c) {
        return c.getSharedPreferences("cfg", Context.MODE_PRIVATE);
    }

    /** Topic-URL, z. B. https://ntfy.sh/claude-abc. Antworten gehen an base + "-r". */
    static String base(Context c) {
        SharedPreferences p = p(c);
        return p.getString("server", "https://ntfy.sh").replaceAll("/+$", "") + "/" + p.getString("topic", "");
    }

    /** Nur aus Hintergrund-Threads aufrufen. */
    static void post(String url, String body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        try {
            c.setConnectTimeout(5000);
            c.setReadTimeout(5000);
            c.setDoOutput(true);
            c.setRequestMethod("POST");
            try (OutputStream o = c.getOutputStream()) {
                o.write(body.getBytes("UTF-8"));
            }
            int code = c.getResponseCode();
            if (code >= 300) throw new IOException("HTTP " + code);
        } finally {
            c.disconnect();
        }
    }
}
