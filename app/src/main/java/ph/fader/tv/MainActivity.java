package ph.fader.tv;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static ph.fader.tv.TvScreen.State;

public final class MainActivity extends Activity implements LivePlayer.Listener {
    private static final int EMBEDDED = 10;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private Lineup lineup;
    private LiveDial dial;
    private TvScreen screen;
    private SurfaceView surface;
    private LivePlayer player;
    private ConnectivityManager network;
    private float videoRatio = 16f / 9;
    private boolean centerHeld, centerDown, exitArmed, launching;
    private final Map<String, Long> blockedUntil = new HashMap<>();
    private Channel embedded;
    private final Runnable startPlayback = this::startPlayback;
    private final Runnable endNotice = () -> { screen.notice = ""; exitArmed = false; screen.invalidate(); };
    private final Runnable endInfo = () -> { screen.showInfo = false; screen.invalidate(); };
    private final Runnable enterNumber = this::enterNumber;
    private final Runnable favorite = this::toggleFavorite;
    private final Runnable hideGuide = this::closeGuide;
    private final Runnable recover = this::recoverStation;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("viewing", Context.MODE_PRIVATE);
        String last = prefs.getString("last", "");
        lineup = new Lineup(Sources.load(this, prefs),
                prefs.getStringSet("favorites", Collections.emptySet()), last);
        dial = new LiveDial(lineup, last, this::unavailable);
        network = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        surface = new SurfaceView(this);
        screen = new TvScreen(this, dial, this::unavailable);
        root.addView(surface, new FrameLayout.LayoutParams(1, 1));
        root.addView(screen, new FrameLayout.LayoutParams(-1, -1));
        screen.addOnLayoutChangeListener((v,l,t,r,b,oldL,oldT,oldR,oldB) -> fitPicture());
        setContentView(root);
        screen.requestFocus();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::back);
        }
        if (!BuildConfig.CATALOG_URL.isEmpty()) worker.execute(() -> Sources.update(prefs));
    }

    @Override public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (!focus) {
            cancelHold();
            return;
        }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override protected void onStart() {
        super.onStart();
        player = new LivePlayer(this, surface, this);
        screen.offline = !online();
        if (Build.VERSION.SDK_INT >= 24) network.registerDefaultNetworkCallback(networkEvents);
        else network.registerNetworkCallback(new NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build(), networkEvents);
        dial.resetFailures();
        tune(0);
        if (screen.guide) resetGuideTimer();
    }

    @Override protected void onStop() {
        network.unregisterNetworkCallback(networkEvents);
        cancelHold();
        ui.removeCallbacksAndMessages(null);
        screen.numeric = screen.notice = "";
        exitArmed = false;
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
        if (player == null || launching) return;
        boolean offline = !online();
        if (offline != screen.offline) {
            screen.offline = offline;
            dial.resetFailures();
            tune(0);
        }
    }

    // The guide never shrinks the picture, restarts a station, or changes its aspect ratio.
    private void fitPicture() {
        int width = screen.getWidth(), height = screen.getHeight();
        if (width == 0 || height == 0) return;
        int w = Math.min(width, Math.round(height * videoRatio));
        int h = Math.min(height, Math.round(width / videoRatio));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w,h);
        p.leftMargin = (width - w) / 2;
        p.topMargin = (height - h) / 2;
        surface.setLayoutParams(p);
    }

    private void tune(int delay) {
        ui.removeCallbacks(startPlayback);
        ui.removeCallbacks(recover);
        if (player == null) return;
        player.stop();
        videoRatio = 16f/9;
        fitPicture();
        screen.state = screen.offline ? State.FAILED : State.LOADING;
        screen.showInfo = false;
        surface.setKeepScreenOn(!screen.offline);
        if (!screen.offline && !launching) ui.postDelayed(startPlayback, delay);
        screen.describeSelection();
        screen.invalidate();
    }

    private void startPlayback() {
        if (player != null && !launching && !screen.offline) player.play(dial.station().streams);
    }

    @Override public void onLoading(boolean retrying) {
        screen.state = retrying ? State.RETRYING : State.LOADING;
        screen.invalidate();
    }

    @Override public void onPlaying() {
        ui.removeCallbacks(recover);
        screen.state = State.PLAYING;
        dial.playing();
        prefs.edit().putString("last", dial.station().id).apply();
        if (!screen.guide) showInfo();
        else screen.invalidate();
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
        // Permanent audio focus loss is not evidence of a broken stream.
        if (!screen.offline && player != null && player.recentlyUnavailable(dial.station().streams)) {
            ui.postDelayed(recover, 1200);
        }
    }

    private void recoverStation() {
        if (player == null || screen.offline || launching) return;
        String old = dial.station().digits();
        if (dial.recover(screen.guide)) {
            tune(0);
            notice("Channel " + old + " unavailable. Trying " + dial.station().digits() + ".");
        }
    }

    private void showInfo() {
        screen.showInfo = true;
        ui.removeCallbacks(endInfo);
        ui.postDelayed(endInfo, 3000);
        screen.invalidate();
    }

    private void resetGuideTimer() {
        ui.removeCallbacks(hideGuide);
        ui.postDelayed(hideGuide, 20_000);
    }

    private void showGuide() {
        if (!screen.guide) dial.restore();
        screen.guide = true;
        screen.showInfo = false;
        resetGuideTimer();
        screen.describeSelection();
        screen.invalidate();
    }

    private void closeGuide() {
        ui.removeCallbacks(hideGuide);
        screen.guide = false;
        dial.restore();
        screen.describeSelection();
        screen.invalidate();
    }

    private void browse() {
        resetGuideTimer();
        screen.describeSelection();
        screen.invalidate();
    }

    private void select() {
        if (!screen.guide) {
            showGuide();
            return;
        }
        Channel choice = lineup.current();
        if (choice == null) {
            closeGuide();
            return;
        }
        watch(choice);
    }

    private void watch(Channel choice) {
        if (choice.embeddedOnly()) {
            openEmbedded(choice);
            return;
        }
        boolean changed = dial.station() != choice;
        dial.tune(choice);
        closeGuide();
        if (changed || screen.state != State.PLAYING) tune(0);
        else showInfo();
    }

    private boolean unavailable(Channel c) {
        if (!c.embeddedOnly()) return player != null && player.recentlyUnavailable(c.streams);
        Long until = blockedUntil.get(c.id);
        return until != null && SystemClock.elapsedRealtime() < until;
    }

    private void surf(int direction, boolean fromEmbedded) {
        ui.removeCallbacks(hideGuide);
        screen.guide = false;
        Channel next = dial.nextBroadcast(direction, fromEmbedded);
        if (next == null) {
            closeGuide();
            if (fromEmbedded || screen.state == State.FAILED) tune(0);
            else showInfo();
        } else if (next.embeddedOnly()) {
            openEmbedded(next);
        } else {
            dial.tune(next);
            tune(175);
        }
    }

    /** Only an explicit in-package activity can take over the picture. Never dispatch a URL. */
    @SuppressWarnings("deprecation")
    private void openEmbedded(Channel channel) {
        if (launching) return;
        if (screen.offline || channel.embedTarget().isEmpty()) {
            if (!screen.guide) dial.restore();
            notice(screen.offline ? "Check your Wi-Fi connection." : "This program is unavailable.");
            return;
        }
        embedded = channel;
        launching = true;
        ui.removeCallbacks(hideGuide);
        ui.removeCallbacks(startPlayback);
        ui.removeCallbacks(recover);
        if (player != null) player.stop();
        startActivityForResult(new Intent(this, EmbeddedActivity.class)
                .putExtra("station", "CH " + channel.digits() + "  •  " + channel.name)
                .putExtra("embed", channel.embedTarget()), EMBEDDED);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != EMBEDDED) return;
        launching = false;
        if (embedded != null && embedded.embeddedOnly()) {
            if (resultCode == EmbeddedActivity.UNAVAILABLE) {
                blockedUntil.put(embedded.id, SystemClock.elapsedRealtime() + 120_000L);
            } else blockedUntil.remove(embedded.id);
        }
        embedded = null;
        if (resultCode == EmbeddedActivity.UP || resultCode == EmbeddedActivity.DOWN) {
            surf(resultCode == EmbeddedActivity.UP ? 1 : -1, true);
            return;
        }
        if (resultCode >= EmbeddedActivity.NUMBER && resultCode < EmbeddedActivity.NUMBER + 100) {
            if (lineup.number(resultCode - EmbeddedActivity.NUMBER)) {
                watch(lineup.current());
                return;
            }
            notice("Channel not in the guide");
        }
        if (resultCode == EmbeddedActivity.GUIDE) {
            screen.guide = true;
            browse();
        } else {
            closeGuide();
            if (resultCode == EmbeddedActivity.UNAVAILABLE) notice("Program unavailable. Returning to live TV.");
        }
        if (player != null) tune(0);
    }

    private void toggleFavorite() {
        centerHeld = true;
        Channel c = screen.guide ? lineup.current() : dial.station();
        if (c == null) return;
        if (!screen.guide) dial.restore();
        boolean added = lineup.toggleFavorite();
        prefs.edit().putStringSet("favorites",new HashSet<>(lineup.favorites)).apply();
        if (!screen.guide) dial.restore();
        else browse();
        notice(added ? "Added to favorites" : "Removed from favorites");
    }

    private void notice(String message) {
        screen.notice = message;
        screen.announceForAccessibility(message);
        ui.removeCallbacks(endNotice);
        ui.postDelayed(endNotice, 3000);
        screen.invalidate();
    }

    private void digit(int value) {
        ui.removeCallbacks(enterNumber);
        screen.numeric += value;
        screen.invalidate();
        if (screen.numeric.length() == 2) enterNumber();
        else ui.postDelayed(enterNumber, 1400);
    }

    private void enterNumber() {
        if (screen.numeric.isEmpty()) return;
        int number = Integer.parseInt(screen.numeric);
        screen.numeric = "";
        screen.invalidate();
        if (lineup.number(number)) watch(lineup.current());
        else notice("Channel " + number + " is not in the guide");
    }

    private void cancelHold() {
        ui.removeCallbacks(favorite);
        centerDown = centerHeld = false;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (player == null || launching) return super.dispatchKeyEvent(event);
        int key = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        if (down && key != KeyEvent.KEYCODE_BACK && exitArmed) endNotice.run();
        if (down && screen.guide) resetGuideTimer();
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
            if (event.getRepeatCount()==0) digit(key - KeyEvent.KEYCODE_0);
            return true;
        }
        if (key != KeyEvent.KEYCODE_BACK && !screen.numeric.isEmpty()) {
            ui.removeCallbacks(enterNumber);
            screen.numeric = "";
            screen.invalidate();
        }
        switch (key) {
            case KeyEvent.KEYCODE_PAGE_UP:
            case KeyEvent.KEYCODE_PAGE_DOWN:
                cancelHold();
                if (!screen.guide) showGuide();
                lineup.page(key == KeyEvent.KEYCODE_PAGE_DOWN ? 1 : -1);
                browse();
                return true;
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
                cancelHold();
                surf(key == KeyEvent.KEYCODE_CHANNEL_UP ? 1 : -1, false);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
            case KeyEvent.KEYCODE_DPAD_DOWN:
                cancelHold();
                boolean up = key == KeyEvent.KEYCODE_DPAD_UP;
                if (!screen.guide) surf(up ? 1 : -1, false);
                else {
                    lineup.move(up ? -1 : 1);
                    browse();
                }
                return true;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                cancelHold();
                if (screen.guide) {
                    lineup.changeGroup(key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                    browse();
                } else showGuide();
                return true;
            case KeyEvent.KEYCODE_MENU:
                if (event.getRepeatCount() != 0) return true;
                if (!screen.guide) showGuide();
                else if (lineup.current() != null && !lineup.current().embedTarget().isEmpty()) {
                    openEmbedded(lineup.current());
                } else closeGuide();
                return true;
            case KeyEvent.KEYCODE_INFO:
                if (!screen.guide && screen.state == State.PLAYING) showInfo();
                else showGuide();
                return true;
            case KeyEvent.KEYCODE_GUIDE:
                if (screen.guide) closeGuide();
                else showGuide();
                return true;
            case KeyEvent.KEYCODE_BOOKMARK:
            case KeyEvent.KEYCODE_PROG_YELLOW:
                if (event.getRepeatCount() == 0) toggleFavorite();
                return true;
            default: return super.dispatchKeyEvent(event);
        }
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { back(); }

    private void back() {
        cancelHold();
        if (!screen.numeric.isEmpty()) {
            screen.numeric = "";
            ui.removeCallbacks(enterNumber);
            screen.invalidate();
        } else if (screen.guide) {
            closeGuide();
        } else if (exitArmed) {
            finish();
        } else {
            exitArmed = true;
            notice("Press Back again to exit Fader TV");
        }
    }
}
