package ph.fader.tv;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.RectF;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import java.util.Collections;
import java.util.HashSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static ph.fader.tv.TvScreen.State;

public final class MainActivity extends Activity implements LivePlayer.Listener {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newFixedThreadPool(2);
    private SharedPreferences prefs;
    private Lineup lineup;
    private TvScreen screen;
    private SurfaceView surface;
    private LivePlayer player;
    private ConnectivityManager network;
    private Future<?> resolving;
    private int request;
    private float videoRatio = 16f / 9;
    private boolean centerHeld, centerDown;
    private Channel resumeChannel;
    private final Runnable startPreview = this::startPreview;
    private final Runnable endNotice = () -> { screen.notice = ""; screen.invalidate(); };
    private final Runnable endInfo = () -> { screen.showInfo = false; screen.invalidate(); };
    private final Runnable enterNumber = this::enterNumber;
    private final Runnable favorite = this::toggleFavorite;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (screen.guide) screen.invalidate();
            ui.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000);
        }
    };

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("viewing", Context.MODE_PRIVATE);
        String last = prefs.getString("last", "");
        lineup = new Lineup(Sources.load(this, prefs),
                prefs.getStringSet("favorites", Collections.emptySet()), last);
        network = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new SurfaceView(this);
        screen = new TvScreen(this, lineup,
                channel -> player != null && player.recentlyUnavailable(channel.streams));
        screen.guide = !lineup.current().id.equals(last) || lineup.current().external();
        root.addView(surface, new FrameLayout.LayoutParams(1,1));
        root.addView(screen, new FrameLayout.LayoutParams(-1,-1));
        screen.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB) -> fitPicture());
        setContentView(root);
        screen.requestFocus();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        }
        if (!BuildConfig.CATALOG_URL.isEmpty()) worker.execute(() -> Sources.update(prefs));
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        } else {
            cancelHold();
        }
    }

    @Override protected void onStart() {
        super.onStart();
        player = new LivePlayer(this,surface,this);
        screen.offline = !online();
        if (Build.VERSION.SDK_INT >= 24) network.registerDefaultNetworkCallback(networkEvents);
        else network.registerNetworkCallback(new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), networkEvents);
        tune(0);
        ui.post(tick);
    }

    @Override protected void onStop() {
        network.unregisterNetworkCallback(networkEvents);
        cancelHold();
        cancelOpen();
        ui.removeCallbacksAndMessages(null);
        screen.numeric = screen.notice = "";
        player.release();
        player = null;
        super.onStop();
    }

    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private final ConnectivityManager.NetworkCallback networkEvents = new ConnectivityManager.NetworkCallback() {
        @Override public void onAvailable(Network n) { ui.post(MainActivity.this::networkChanged); }
        @Override public void onLost(Network n) { ui.post(MainActivity.this::networkChanged); }
        @Override public void onCapabilitiesChanged(Network n, NetworkCapabilities caps) {
            ui.post(MainActivity.this::networkChanged);
        }
    };

    private boolean online() {
        NetworkCapabilities caps = network.getNetworkCapabilities(network.getActiveNetwork());
        return caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private void networkChanged() {
        if (player == null) return;
        boolean offline = !online();
        if (offline != screen.offline) {
            screen.offline = offline;
            tune(0);
        }
    }

    // A single SurfaceView is re-positioned (not recreated) when opening and closing the guide.
    private void fitPicture() {
        RectF bounds = screen.pictureBounds();
        if (bounds.isEmpty()) return;
        float w = Math.min(bounds.width(),bounds.height()*videoRatio);
        float h = Math.min(bounds.height(),bounds.width()/videoRatio);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(Math.round(w), Math.round(h));
        p.leftMargin = Math.round(bounds.centerX()-w/2);
        p.topMargin = Math.round(bounds.centerY()-h/2);
        surface.setLayoutParams(p);
    }

    private void tune(int debounce) {
        cancelOpen();
        ui.removeCallbacks(startPreview);
        if (player == null) return;
        player.stop();
        videoRatio = 16f/9;
        fitPicture();
        Channel c = lineup.current();
        boolean nativeVideo = c != null && !c.external();
        screen.state = !nativeVideo ? State.EXTERNAL : screen.offline ? State.FAILED : State.LOADING;
        screen.showInfo = false;
        surface.setKeepScreenOn(nativeVideo && !screen.offline);
        if (nativeVideo && !screen.offline) ui.postDelayed(startPreview, debounce);
        screen.describeSelection();
        screen.invalidate();
    }

    private void startPreview() {
        Channel c = lineup.current();
        if (player != null && c != null && !c.external()) player.play(c.streams);
    }

    @Override public void onLoading(boolean retrying) {
        screen.state = retrying ? State.RETRYING : State.LOADING;
        screen.invalidate();
    }

    @Override public void onPlaying() {
        screen.state = State.PLAYING;
        if (!screen.guide) {
            remember();
            showInfo();
        }
        screen.invalidate();
    }

    @Override public void onVideoSize(int width, int height, float pixelRatio) {
        if (height > 0 && width > 0 && pixelRatio > 0) {
            videoRatio = width * pixelRatio / height;
            fitPicture();
        }
    }

    @Override public void onUnavailable() {
        screen.state = State.FAILED;
        surface.setKeepScreenOn(false);
        screen.invalidate();
    }

    private void showInfo() {
        screen.showInfo = true;
        ui.removeCallbacks(endInfo);
        ui.postDelayed(endInfo, 3500);
        screen.invalidate();
    }

    private void remember() {
        prefs.edit().putString("last",lineup.current().id).apply();
    }

    private void showGuide(boolean preserve) {
        screen.guide = true;
        resumeChannel = preserve ? lineup.current() : null;
        screen.canResume = resumeChannel != null;
        fitPicture();
        screen.describeSelection();
        screen.invalidate();
    }

    private void fullscreen() {
        screen.guide = screen.canResume = false;
        resumeChannel = null;
        fitPicture();
        if (screen.state == State.PLAYING) remember();
        showInfo();
    }

    private void select() {
        Channel c = lineup.current();
        if (c == null || screen.resolving) return;
        if (screen.offline) {
            if (online()) {
                screen.offline = false;
                tune(0);
            } else notice("Check Wi-Fi. We’ll reconnect automatically.");
            return;
        }
        if (c.external() || (screen.state == State.FAILED && !c.youtube.isEmpty())) {
            openYouTube(c);
        } else if (screen.state == State.FAILED) {
            tune(0);
        } else if (screen.guide) {
            fullscreen();
        } else {
            showGuide(true);
        }
    }

    private void openYouTube(Channel c) {
        if (!screen.guide) showGuide(false);
        screen.resolving = true;
        screen.invalidate();
        int token = ++request;
        resolving = worker.submit(() -> {
            String link = Sources.watchLink(c.youtube);
            ui.post(() -> {
                if (player == null || request != token) return;
                screen.resolving = false;
                screen.invalidate();
                for (String pkg : new String[]{"com.google.android.youtube.tv", "com.google.android.youtube", null}) {
                    try {
                        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(link)).setPackage(pkg);
                        if (pkg == null) {
                            // Android TV can advertise a browser placeholder that only shows an error.
                            ResolveInfo target = getPackageManager().resolveActivity(intent,
                                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
                            if (target == null || "com.android.tv.frameworkpackagestubs".equals(
                                    target.activityInfo.packageName)) continue;
                        }
                        startActivity(intent);
                        remember();
                        return;
                    } catch (ActivityNotFoundException | SecurityException ignored) {
                        // Fall through to the next installed YouTube handler.
                    }
                }
                notice("Install YouTube on this TV to watch this channel.");
            });
        });
    }

    private void cancelOpen() {
        request++;
        if (resolving != null) resolving.cancel(true);
        resolving = null;
        screen.resolving = false;
    }

    private void toggleFavorite() {
        centerHeld = true;
        Channel c = lineup.current();
        if (c == null) return;
        boolean added = lineup.toggleFavorite();
        prefs.edit().putStringSet("favorites",new HashSet<>(lineup.favorites)).apply();
        if (lineup.current() != c) {
            if (lineup.current() == null) showGuide(false);
            tune(250);
        }
        notice(added ? "Added to favorites" : "Removed from favorites");
    }

    private void notice(String message) {
        screen.notice = message;
        screen.announceForAccessibility(message);
        ui.removeCallbacks(endNotice);
        ui.postDelayed(endNotice, 2400);
        screen.invalidate();
    }

    private void digit(int value) {
        ui.removeCallbacks(enterNumber);
        screen.numeric += value;
        screen.invalidate();
        if (screen.numeric.length() == 2) enterNumber();
        else ui.postDelayed(enterNumber, 1250);
    }

    private void enterNumber() {
        if (screen.numeric.isEmpty()) return;
        int number = Integer.parseInt(screen.numeric);
        screen.numeric = "";
        if (lineup.number(number)) {
            fullscreen();
            tune(0);
        } else notice("Channel " + number + " is not in the guide");
    }

    private void cancelHold() {
        ui.removeCallbacks(favorite);
        centerDown = centerHeld = false;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (player == null) return super.dispatchKeyEvent(event);
        int key = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER
                || key == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (down && event.getRepeatCount() == 0) {
                centerDown = true;
                centerHeld = false;
                ui.postDelayed(favorite, ViewConfiguration.getLongPressTimeout());
            } else if (down && event.isLongPress() && centerDown && !centerHeld) {
                ui.removeCallbacks(favorite);
                toggleFavorite();
            } else if (!down) {
                boolean activate = centerDown && !centerHeld && !event.isCanceled();
                cancelHold();
                if (activate) {
                    if (screen.numeric.isEmpty()) select();
                    else { ui.removeCallbacks(enterNumber); enterNumber(); }
                }
            }
            return true;
        }
        if (!down) return super.dispatchKeyEvent(event);
        if (key >= KeyEvent.KEYCODE_0 && key <= KeyEvent.KEYCODE_9) {
            if (event.getRepeatCount()==0) digit(key-KeyEvent.KEYCODE_0);
            return true;
        }
        if ((key >= KeyEvent.KEYCODE_DPAD_UP
                && key <= KeyEvent.KEYCODE_DPAD_RIGHT)
                || key == KeyEvent.KEYCODE_CHANNEL_UP || key == KeyEvent.KEYCODE_CHANNEL_DOWN
                || key == KeyEvent.KEYCODE_PAGE_UP || key == KeyEvent.KEYCODE_PAGE_DOWN) {
            ui.removeCallbacks(enterNumber);
            screen.numeric = "";
        }
        switch (key) {
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                cancelHold();
                if (!screen.guide) showGuide(true);
                int oldIndex = lineup.index;
                lineup.page(key == KeyEvent.KEYCODE_PAGE_DOWN ? 1 : -1);
                if (lineup.index != oldIndex) tune(350);
                else screen.invalidate();
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                if (lineup.current() == null) return true;
                cancelHold();
                boolean next = key == KeyEvent.KEYCODE_DPAD_DOWN || key == KeyEvent.KEYCODE_CHANNEL_UP;
                if (lineup.visible.size() > 1) {
                    lineup.move(next ? 1 : -1);
                    tune(screen.guide ? 350 : 175);
                } else screen.invalidate();
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                cancelHold();
                if (screen.guide) {
                    Channel previous = lineup.current();
                    lineup.changeGroup(key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                    if (lineup.current() != previous) tune(300);
                    else {
                        screen.describeSelection();
                        screen.invalidate();
                    }
                } else showGuide(true);
                return true;
            case KeyEvent.KEYCODE_MENU:
                if (event.getRepeatCount() != 0 || screen.resolving) return true;
                Channel selected = lineup.current();
                if (screen.state == State.FAILED && !screen.offline) tune(0);
                else if (!screen.guide) showGuide(true);
                else if (selected != null && !selected.external() && !selected.youtube.isEmpty()
                        && !screen.offline) openYouTube(selected);
                return true;
            case KeyEvent.KEYCODE_INFO:
            case KeyEvent.KEYCODE_GUIDE:
                if (!screen.guide) showGuide(true);
                return true;
            case KeyEvent.KEYCODE_BOOKMARK:
            case KeyEvent.KEYCODE_PROG_YELLOW:
                if (event.getRepeatCount()==0) toggleFavorite();
                return true;
            default: return super.dispatchKeyEvent(event);
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { back(); }

    private void back() {
        if (screen.resolving) {
            cancelOpen();
            screen.invalidate();
        } else if (!screen.numeric.isEmpty()) {
            screen.numeric = "";
            ui.removeCallbacks(enterNumber);
            screen.invalidate();
        } else if (!screen.guide) {
            showGuide(false);
        } else if (resumeChannel != null) {
            boolean changed = lineup.current() != resumeChannel;
            lineup.select(resumeChannel);
            if (changed) tune(0);
            fullscreen();
        } else finish();
    }
}
