package ph.fader.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/** Isolate the optional, hardware-accelerated YouTube player from the native channel guide. */
public final class EmbeddedActivity extends Activity {
    static final int GUIDE = 1, UP = 2, DOWN = 3, UNAVAILABLE = 4, NUMBER = 100;
    private static final Pattern TARGET = Pattern.compile(
            "[A-Za-z0-9_-]{11}|live_stream\\?channel=UC[A-Za-z0-9_-]{22}|videoseries\\?list=UU[A-Za-z0-9_-]{22}");
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable timeout = () -> leave(UNAVAILABLE);
    private WebView web;
    private boolean started;
    private String digits = "";
    private final Runnable changeNumber = () -> leave(NUMBER + Integer.parseInt(digits));

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        String target = getIntent().getStringExtra("embed");
        if (target == null || !TARGET.matcher(target).matches()
                || !getPackageManager().hasSystemFeature(PackageManager.FEATURE_WEBVIEW)) {
            leave(UNAVAILABLE);
            return;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, () -> leave(RESULT_CANCELED));
        }
        try {
            open(target);
        } catch (IOException | RuntimeException | LinkageError unavailableProvider) {
            // Some TV builds report WebView support even when its provider is disabled.
            leave(UNAVAILABLE);
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void open(String target) throws IOException {
        StringBuilder page = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                getAssets().open("embedded.html"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) page.append(line).append('\n');
        }
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setKeepScreenOn(true);
        WebSettings settings = web.getSettings();
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setGeolocationEnabled(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setSupportMultipleWindows(true); // The default WebChromeClient rejects new windows.
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, false);
        web.setWebViewClient(new Navigation());
        web.setWebChromeClient(new WebChromeClient() {
            // The local top-level page signals player state without a native JavaScript bridge.
            @Override public void onReceivedTitle(WebView view, String title) {
                if (view != web) return;
                if ("playing".equals(title)) {
                    started = true;
                    ui.removeCallbacks(timeout);
                } else if ("failed".equals(title)) {
                    ui.post(timeout);
                } else if (started && "waiting".equals(title)) {
                    ui.removeCallbacks(timeout);
                    ui.postDelayed(timeout, 18_000);
                } else if (started && "paused".equals(title)) {
                    ui.removeCallbacks(timeout);
                }
            }
        });
        setContentView(web);
        web.requestFocus();
        ui.postDelayed(timeout, 18_000);
        // YouTube requires the installed app's HTTPS identifier as its embedding origin.
        String station = getIntent().getStringExtra("station");
        String html = page.toString().replace("__TARGET__", target)
                .replace("__STATION__", TextUtils.htmlEncode(station == null ? "Fader TV" : station));
        web.loadDataWithBaseURL("https://" + getPackageName() + "/", html, "text/html", "UTF-8", null);
    }

    private final class Navigation extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return request.isForMainFrame() || !"https".equals(request.getUrl().getScheme());
        }

        @SuppressWarnings("deprecation")
        @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
            // API 23 does not distinguish subframes here.
            Uri uri = Uri.parse(url);
            return !"https".equals(uri.getScheme()) || !"www.youtube-nocookie.com".equals(uri.getHost())
                    || uri.getPath() == null || !uri.getPath().startsWith("/embed/");
        }

        @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (view == web && request.isForMainFrame()) ui.post(timeout);
        }

        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            if (view == web) leave(UNAVAILABLE);
            return true;
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (focused && web != null) {
            web.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }

    private void command(String action) {
        if (web != null) web.evaluateJavascript("window.media && media('" + action + "')", null);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (code >= KeyEvent.KEYCODE_0 && code <= KeyEvent.KEYCODE_9) {
            if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                ui.removeCallbacks(changeNumber);
                digits += code - KeyEvent.KEYCODE_0;
                if (digits.length() >= 2) changeNumber.run();
                else ui.postDelayed(changeNumber, 1400);
            }
            return true;
        }
        int result;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_BACK: result = RESULT_CANCELED; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_GUIDE:
            case KeyEvent.KEYCODE_MENU: result = GUIDE; break;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_CHANNEL_UP: result = UP; break;
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_DOWN: result = DOWN; break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
            case KeyEvent.KEYCODE_SPACE:
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    command(event.getKeyCode() == KeyEvent.KEYCODE_MEDIA_PLAY ? "play"
                            : event.getKeyCode() == KeyEvent.KEYCODE_MEDIA_PAUSE ? "pause" : "toggle");
                }
                return true;
            default: return super.dispatchKeyEvent(event);
        }
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) leave(result);
        return true;
    }

    private void leave(int result) {
        if (isFinishing()) return;
        setResult(result);
        dispose();
        finish();
    }

    private void dispose() {
        ui.removeCallbacksAndMessages(null);
        WebView view = web;
        web = null;
        if (view == null) return;
        if (view.getParent() instanceof ViewGroup) ((ViewGroup) view.getParent()).removeView(view);
        view.destroy();
    }

    @Override protected void onPause() {
        if (web != null) {
            command("suspend");
            web.onPause();
        }
        super.onPause();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) {
            web.onResume();
            command("resume");
        }
    }

    @Override protected void onStop() {
        if (!isChangingConfigurations()) leave(RESULT_CANCELED);
        super.onStop();
    }

    @Override protected void onDestroy() {
        dispose();
        super.onDestroy();
    }
}
