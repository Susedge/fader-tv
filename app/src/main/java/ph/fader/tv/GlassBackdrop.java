package ph.fader.tv;

import android.annotation.TargetApi;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;

/**
 * Tint the guide with a soft sample from the decoded picture. The sample is 64x36,
 * kept in memory only, and refreshed at most once a second while controls are open.
 * No full-size offscreen layer, screen recording, or continuous rendering loop.
 */
final class GlassBackdrop {
    private static final int W = 64, H = 36;
    private final SurfaceView video;
    private final View overlay;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Bitmap sample = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final Bitmap frost = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
    private final int[] pixels = new int[W * H], scratch = new int[W * H];
    private final BitmapShader shader = new BitmapShader(frost, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Matrix transform = new Matrix();
    private boolean visible, ready, pending;
    private int generation;
    private final Runnable refresh = this::samplePicture;

    GlassBackdrop(SurfaceView video, View overlay) {
        this.video = video;
        this.overlay = overlay;
        paint.setShader(shader);
        paint.setAlpha(225);
    }

    void show(boolean active) {
        if (visible == active) return;
        visible = active;
        generation++;
        if (visible) {
            ui.post(refresh);
        } else {
            ui.removeCallbacks(refresh);
            ready = false;
        }
    }

    private void samplePicture() {
        if (!visible || Build.VERSION.SDK_INT < 24) return;
        if (!pending && video.isShown() && video.getHolder().getSurface().isValid()) {
            capture(generation);
        }
        ui.postDelayed(refresh, 1000);
    }

    @TargetApi(24)
    private void capture(int token) {
        pending = true;
        try {
            PixelCopy.request(video, sample, result -> {
                pending = false;
                if (!visible || token != generation || result != PixelCopy.SUCCESS) return;
                sample.getPixels(pixels, 0, W, 0, 0, W, H);
                // Two separable box filters soften text and edges before bilinear upscaling.
                for (int pass = 0; pass < 2; pass++) {
                    blur(pixels, scratch, W, H, 1, W);
                    blur(scratch, pixels, H, W, W, 1);
                }
                frost.setPixels(pixels, 0, W, 0, 0, W, H);
                ready = true;
                overlay.invalidate();
            }, ui);
        } catch (IllegalArgumentException | IllegalStateException unavailable) {
            // A TV may replace the Surface during a tune. The tinted material still works.
            pending = false;
        }
    }

    private static void blur(int[] src, int[] dst, int length, int rows, int along, int across) {
        for (int line = 0; line < rows; line++) {
            int base = line * across;
            for (int i = 0; i < length; i++) {
                int r = 0, g = 0, b = 0;
                for (int offset = -2; offset <= 2; offset++) {
                    int index = Math.min(length - 1, Math.max(0, i + offset));
                    int rgb = src[base + index * along];
                    r += rgb >> 16 & 255;
                    g += rgb >> 8 & 255;
                    b += rgb & 255;
                }
                dst[base + i * along] = 0xff000000 | (r / 5 << 16) | (g / 5 << 8) | b / 5;
            }
        }
    }

    void draw(Canvas c, float l, float t, float r, float b, float radius,
              float scale, float xOffset, float yOffset) {
        if (!ready) return;
        transform.setScale(video.getWidth() / (W * scale), video.getHeight() / (H * scale));
        transform.postTranslate((video.getLeft() - xOffset) / scale, (video.getTop() - yOffset) / scale);
        shader.setLocalMatrix(transform);
        c.drawRoundRect(l, t, r, b, radius, radius, paint);
    }
}
