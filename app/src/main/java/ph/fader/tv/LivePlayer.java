package ph.fader.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.SurfaceView;

import androidx.media3.common.AudioAttributes;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.dash.DashMediaSource;
import androidx.media3.exoplayer.hls.HlsMediaSource;
import androidx.media3.exoplayer.source.MediaSource;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import ph.fader.tv.StreamHealth.Result;

/** One foreground HLS or DASH channel. Calls and callbacks are on the main thread. */
@SuppressLint("UnsafeOptInUsageError")
final class LivePlayer {
    interface Listener {
        void onLoading(boolean retrying);
        void onPlaying();
        void onUnavailable();
        void onVideoSize(int width, int height, float pixelRatio);
    }

    private static final int STALL_MS = 14_000;
    private static final int STABLE_MS = 30_000;
    private static final int PROBE_BUDGET_MS = 750;
    private static final StreamHealth HEALTH = new StreamHealth();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Context context;
    private final SurfaceView surface;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
            .setConnectTimeoutMs(5000)
            .setReadTimeoutMs(7000)
            .setUserAgent(ManifestProbe.USER_AGENT);
    private final HlsMediaSource.Factory hls = new HlsMediaSource.Factory(http);
    private DashMediaSource.Factory dash;

    private List<String> sources = Collections.emptyList();
    private Future<?> probe;
    private int generation;
    private StreamAttempts attempts;
    private ExoPlayer player;
    private boolean released;

    LivePlayer(Context context, SurfaceView surface, Listener listener) {
        this.context = context.getApplicationContext();
        this.surface = surface;
        this.listener = listener;
    }

    public void play(List<String> urls) {
        if (released) return;
        stop();
        if (urls.isEmpty()) {
            listener.onUnavailable();
            return;
        }
        sources = new ArrayList<>(urls);
        retry();
    }

    public void retry() {
        if (sources.isEmpty()) return;
        clearAttempt();
        listener.onLoading(false);
        long now = SystemClock.elapsedRealtime();
        String preferred = HEALTH.ordered(sources, now).get(0);
        if (HEALTH.cached(preferred, now) != null) {
            beginPlayback();
            return;
        }

        // Only the selected channel's first candidate. Never wait on slow DNS or an old tune.
        int token = generation;
        handler.postDelayed(() -> checked(token, preferred, Result.UNKNOWN), PROBE_BUDGET_MS);
        probe = worker.submit(() -> {
            Result result = ManifestProbe.check(preferred);
            if (!Thread.currentThread().isInterrupted()) {
                handler.post(() -> checked(token, preferred, result));
            }
        });
    }

    private void checked(int token, String url, Result result) {
        if (token != generation) return;
        clearAttempt();
        HEALTH.record(url, result, SystemClock.elapsedRealtime());
        beginPlayback();
    }

    private void beginPlayback() {
        sources = HEALTH.ordered(sources, SystemClock.elapsedRealtime());
        attempts = new StreamAttempts(sources.size());
        startAttempt();
    }

    public boolean recentlyUnavailable(List<String> urls) {
        return HEALTH.unavailable(urls, SystemClock.elapsedRealtime());
    }

    private void record(Result result) {
        HEALTH.record(sources.get(attempts.index()), result, SystemClock.elapsedRealtime());
    }

    private void startAttempt() {
        // Resolve each URL separately; a station can mix HLS and DASH mirrors.
        String source = sources.get(attempts.index());
        boolean isDash = Channel.isDash(source);
        if (isDash && dash == null) dash = new DashMediaSource.Factory(http);
        MediaSource.Factory factory = isDash ? dash : hls;
        // No player UI or back buffer. Bound prefetch on low-memory TV boxes.
        DefaultLoadControl buffers = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(4000, 12_000, 750, 1500)
                .setTargetBufferBytes(16 * 1024 * 1024)
                .build();
        ExoPlayer active = new ExoPlayer.Builder(context, factory)
                .setLoadControl(buffers)
                .setAudioAttributes(AudioAttributes.DEFAULT, true)
                .build();
        player = active;
        if (isDash) {
            // Some regional multiplexes put a local dub ahead of the original audio.
            active.setTrackSelectionParameters(active.getTrackSelectionParameters().buildUpon()
                    .setPreferredAudioLanguages("fil", "tl", "en")
                    .build());
        }
        // On Abante the opening spot and program may disagree about frame size.
        // Stick to a single rendition on this feed to avoid stale borders on TV decoders.
        if (source.startsWith("https://amg19223-amg19223c12-amgplt0352.playout.now3.amagi.tv/")) {
            active.setTrackSelectionParameters(active.getTrackSelectionParameters().buildUpon()
                    .setMaxVideoSize(1280, 720)
                    .setForceHighestSupportedBitrate(true)
                    .build());
        }
        active.addListener(new Events(active));
        active.setVideoSurfaceView(surface);
        active.setMediaItem(new MediaItem.Builder()
                .setUri(source)
                .setMimeType(isDash ? MimeTypes.APPLICATION_MPD : MimeTypes.APPLICATION_M3U8)
                .build());
        handler.postDelayed(this::failOver, STALL_MS);
        active.prepare();
        active.play();
    }

    private void failOver() {
        record(Result.FAILED);
        clearAttempt();
        int delayMs = attempts.nextDelayMs();
        if (delayMs == StreamAttempts.EXHAUSTED) {
            listener.onUnavailable();
        } else {
            handler.postDelayed(this::startAttempt, delayMs);
            listener.onLoading(true);
        }
    }

    private void clearAttempt() {
        generation++;
        if (probe != null) {
            probe.cancel(true);
            probe = null;
        }
        // This private handler owns only the current tune's probe and playback timers.
        handler.removeCallbacksAndMessages(null);
        ExoPlayer old = player;
        player = null; // Disregard callbacks during release and after fast channel changes.
        if (old != null) old.release();
    }

    public void stop() {
        if (player != null && player.isPlaying()) record(Result.PLAYED);
        clearAttempt();
        sources = Collections.emptyList();
    }

    public void release() {
        released = true;
        stop();
        worker.shutdownNow();
    }

    private final class Events implements Player.Listener {
        private final ExoPlayer owner;
        private boolean rendered;
        private boolean waiting = true;

        Events(ExoPlayer owner) {
            this.owner = owner;
        }

        @Override public void onVideoSizeChanged(VideoSize size) {
            if (owner == player && size.width > 0 && size.height > 0) {
                listener.onVideoSize(size.width, size.height, size.pixelWidthHeightRatio);
            }
        }

        @Override public void onPlayerError(PlaybackException error) {
            if (owner == player) handler.post(LivePlayer.this::failOver);
        }

        @Override public void onRenderedFirstFrame() {
            if (owner != player) return;
            rendered = true;
            signalIfReady();
        }

        @Override public void onPlaybackStateChanged(int state) {
            if (owner != player) return;
            if (state == Player.STATE_ENDED) {
                handler.post(LivePlayer.this::failOver);
            } else if (state == Player.STATE_BUFFERING && !waiting) {
                waiting = true;
                handler.removeCallbacksAndMessages(null);
                handler.postDelayed(LivePlayer.this::failOver, STALL_MS);
                listener.onLoading(true);
            } else if (state == Player.STATE_READY) {
                signalIfReady();
            }
        }

        private void signalIfReady() {
            if (!waiting || !rendered || owner.getPlaybackState() != Player.STATE_READY) return;
            waiting = false;
            record(Result.PLAYED);
            handler.removeCallbacksAndMessages(null);
            handler.postDelayed(attempts::markStable, STABLE_MS);
            listener.onPlaying();
        }

        @Override public void onPlayWhenReadyChanged(boolean play, int reason) {
            if (owner != player || play || reason != Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                return;
            }
            // Do not fight another app for permanent audio focus. A manual retry can resume.
            handler.post(() -> {
                clearAttempt();
                listener.onUnavailable();
            });
        }
    }
}
