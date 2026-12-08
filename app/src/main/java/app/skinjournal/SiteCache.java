package app.skinjournal;

import android.content.Context;
import android.webkit.WebResourceResponse;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Serves the page's files, newest first:
 *   1. the published site (HTML, CSS and JS are always checked online first),
 *   2. the last copy saved on the phone,
 *   3. the copy built into the APK.
 * So the app updates itself when online and still opens offline.
 */
final class SiteCache {
    static final String SITE = "https://marinaor.github.io/skin-journal/";

    private final Context context;
    private final File dir;

    SiteCache(Context context) {
        this.context = context.getApplicationContext();
        this.dir = new File(this.context.getFilesDir(), "site");
    }

    WebResourceResponse load(String rel) {
        if (rel.isEmpty()) rel = "index.html";
        if (!rel.matches("[A-Za-z0-9._/-]+") || rel.contains("..")) return null;
        String mime = mime(rel);
        File saved = new File(dir, rel);
        boolean networkFirst = mime.startsWith("text/") || mime.endsWith("javascript");

        if (networkFirst || !saved.exists()) {
            byte[] fresh = fetch(SITE + rel);
            if (fresh != null && looksRight(rel, fresh)) {
                save(saved, fresh);
                return respond(mime, new ByteArrayInputStream(fresh));
            }
        }
        if (saved.exists()) {
            try {
                return respond(mime, new FileInputStream(saved));
            } catch (IOException ignored) {
            }
        }
        try {
            return respond(mime, context.getAssets().open(rel));
        } catch (IOException e) {
            return null;
        }
    }

    /** Guards against caching a Wi-Fi login page or an error page as the app. */
    private static boolean looksRight(String rel, byte[] body) {
        if (!rel.endsWith(".html")) return body.length > 0;
        String s = new String(body, StandardCharsets.UTF_8);
        return s.contains("<title>Skin Journal</title>") && s.contains("</html>");
    }

    private static byte[] fetch(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(3000);
            c.setReadTimeout(6000);
            c.setUseCaches(false);
            c.setRequestProperty("Cache-Control", "no-cache");
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return out.toByteArray();
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static void save(File f, byte[] body) {
        File parent = f.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) return;
        File tmp = new File(f.getPath() + ".tmp");
        try (FileOutputStream out = new FileOutputStream(tmp)) {
            out.write(body);
        } catch (IOException e) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        tmp.renameTo(f);
    }

    private static WebResourceResponse respond(String mime, InputStream in) {
        WebResourceResponse r = new WebResourceResponse(mime, "utf-8", in);
        java.util.Map<String, String> h = new java.util.HashMap<>();
        h.put("Cache-Control", "no-cache");
        r.setResponseHeaders(h);
        return r;
    }

    private static String mime(String rel) {
        String r = rel.toLowerCase(java.util.Locale.ROOT);
        if (r.endsWith(".html")) return "text/html";
        if (r.endsWith(".css")) return "text/css";
        if (r.endsWith(".js")) return "text/javascript";
        if (r.endsWith(".json") || r.endsWith(".webmanifest")) return "application/json";
        if (r.endsWith(".woff2")) return "font/woff2";
        if (r.endsWith(".svg")) return "image/svg+xml";
        if (r.endsWith(".png")) return "image/png";
        if (r.endsWith(".jpg") || r.endsWith(".jpeg")) return "image/jpeg";
        if (r.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }
}
