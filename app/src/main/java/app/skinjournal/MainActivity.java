package app.skinjournal;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.io.File;

/**
 * Hosts the Skin Journal web app in a WebView.
 * The page always lives at https://appassets.androidplatform.net so that
 * localStorage and IndexedDB (routine data and progress photos) persist
 * like on a normal website. Its files come from the published site when
 * online (see SiteCache), so web updates reach the app without a reinstall.
 */
public class MainActivity extends Activity {
    private static final String HOME = "https://appassets.androidplatform.net/assets/index.html";
    private static final int REQ_FILES = 1;
    private static final int REQ_NOTIFY = 2;

    private WebView web;
    private ValueCallback<Uri[]> pendingFiles;
    private File cameraFile;
    private Uri cameraUri;
    private Object backCallback; // OnBackInvokedCallback on API 33+
    private boolean backRegistered;
    private long pausedAt;
    private static final long RELOAD_AFTER_MS = 60 * 60 * 1000L;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        boolean night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;

        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat bars =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(!night);
        bars.setAppearanceLightNavigationBars(!night);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        View statusBg = new View(this);
        statusBg.setBackgroundColor(getColor(R.color.blush));
        root.addView(statusBg, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0));
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.bg));
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            ViewGroup.LayoutParams lp = statusBg.getLayoutParams();
            if (lp.height != sys.top) {
                lp.height = sys.top;
                statusBg.setLayoutParams(lp);
            }
            v.setPadding(sys.left, 0, sys.right, Math.max(sys.bottom, ime.bottom));
            return WindowInsetsCompat.CONSUMED;
        });

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true); // needed for photos picked from the gallery or camera

        SiteCache site = new SiteCache(this);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                String path = u.getPath();
                if (!"appassets.androidplatform.net".equals(u.getHost()) || path == null
                        || !path.startsWith("/assets/")) return null;
                return site.load(path.substring("/assets/".length()));
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                Uri u = req.getUrl();
                if ("appassets.androidplatform.net".equals(u.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, u));
                } catch (ActivityNotFoundException ignored) {
                }
                return true;
            }

            @Override
            public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
                updateBackHandling();
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                return openPhotoPicker(callback,
                        params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
            }
        });

        // The page is bundled in the APK and never navigates to other sites.
        web.addJavascriptInterface(new Bridge(), "SkinApp");

        if (state != null) {
            web.restoreState(state);
        } else {
            web.loadUrl(HOME + hashFrom(getIntent()));
        }
        clearOldCameraFiles();
        Reminders.scheduleAll(this);
    }

    @Override
    protected void onPause() {
        super.onPause();
        pausedAt = System.currentTimeMillis();
    }

    /** After an hour in the background, reload so a newer published version is picked up. */
    @Override
    protected void onResume() {
        super.onResume();
        if (pausedAt > 0 && System.currentTimeMillis() - pausedAt > RELOAD_AFTER_MS) web.reload();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String h = hashFrom(intent);
        if (!h.isEmpty()) web.evaluateJavascript("location.hash='" + h + "'", null);
    }

    /** Only accept known section names from notifications. */
    private static String hashFrom(Intent i) {
        String h = i == null ? null : i.getStringExtra("hash");
        if (h == null) return "";
        switch (h) {
            case "today":
            case "progress":
            case "products":
            case "tips":
            case "treatments":
            case "profile":
                return "#" + h;
            default:
                return "";
        }
    }

    // ---------- back navigation (moves between sections, then leaves) ----------

    /** Android 12 and older; Android 13+ uses the OnBackInvokedCallback below. */
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private void updateBackHandling() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean want = web.canGoBack();
        OnBackInvokedDispatcher d = getOnBackInvokedDispatcher();
        if (backCallback == null) {
            backCallback = (OnBackInvokedCallback) () -> {
                if (web.canGoBack()) web.goBack();
                updateBackHandling();
            };
        }
        if (want && !backRegistered) {
            d.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    (OnBackInvokedCallback) backCallback);
            backRegistered = true;
        } else if (!want && backRegistered) {
            d.unregisterOnBackInvokedCallback((OnBackInvokedCallback) backCallback);
            backRegistered = false;
        }
    }

    // ---------- progress photos: camera or gallery ----------

    private boolean openPhotoPicker(ValueCallback<Uri[]> callback, boolean multiple) {
        if (pendingFiles != null) pendingFiles.onReceiveValue(null);
        pendingFiles = callback;

        Intent pick = new Intent(Intent.ACTION_GET_CONTENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);

        Intent chooser = Intent.createChooser(pick, "Add a progress photo");
        try {
            File dir = new File(getCacheDir(), "camera");
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
            cameraFile = new File(dir, "photo-" + System.currentTimeMillis() + ".jpg");
            cameraUri = FileProvider.getUriForFile(this, getPackageName() + ".files", cameraFile);
            Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            cam.putExtra(MediaStore.EXTRA_OUTPUT, cameraUri);
            cam.setClipData(ClipData.newRawUri("photo", cameraUri));
            cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, new Intent[]{cam});
        } catch (Exception e) {
            cameraFile = null;
            cameraUri = null;
        }

        try {
            startActivityForResult(chooser, REQ_FILES);
            return true;
        } catch (ActivityNotFoundException e) {
            pendingFiles = null;
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_FILES || pendingFiles == null) return;
        Uri[] picked = null;
        if (result == RESULT_OK) {
            if (data != null && data.getClipData() != null
                    && data.getClipData().getItemCount() > 0
                    && data.getClipData().getItemAt(0).getUri() != null
                    && !data.getClipData().getItemAt(0).getUri().equals(cameraUri)) {
                ClipData c = data.getClipData();
                picked = new Uri[c.getItemCount()];
                for (int i = 0; i < c.getItemCount(); i++) picked[i] = c.getItemAt(i).getUri();
            } else if (data != null && data.getData() != null) {
                picked = new Uri[]{data.getData()};
            } else if (cameraFile != null && cameraFile.length() > 0) {
                picked = new Uri[]{cameraUri};
            }
        }
        pendingFiles.onReceiveValue(picked);
        pendingFiles = null;
    }

    private void clearOldCameraFiles() {
        File[] old = new File(getCacheDir(), "camera").listFiles();
        if (old == null) return;
        long cutoff = System.currentTimeMillis() - 24L * 60 * 60 * 1000;
        for (File f : old) {
            //noinspection ResultOfMethodCallIgnored
            if (f.lastModified() < cutoff) f.delete();
        }
    }

    // ---------- bridge used by the page (window.SkinApp) ----------

    private class Bridge {
        @JavascriptInterface
        public void setReminders(String json) {
            Reminders.save(MainActivity.this, json);
            Reminders.scheduleAll(MainActivity.this);
            if (Reminders.anyOn(MainActivity.this)) runOnUiThread(MainActivity.this::askNotifyOnce);
        }

        @JavascriptInterface
        public int version() {
            return BuildConfig.VERSION_CODE;
        }

        @JavascriptInterface
        public void share(String text) {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "Skin Journal backup");
            send.putExtra(Intent.EXTRA_TEXT, text);
            runOnUiThread(() -> {
                try {
                    startActivity(Intent.createChooser(send, "Save your backup"));
                } catch (ActivityNotFoundException ignored) {
                }
            });
        }
    }

    private void askNotifyOnce() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        if (getPreferences(MODE_PRIVATE).getBoolean("askedNotify", false)) return;
        getPreferences(MODE_PRIVATE).edit().putBoolean("askedNotify", true).apply();
        requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
    }
}
