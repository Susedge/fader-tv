package ph.fader.tv;

import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.LruCache;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.Set;

/** Local artwork only. A small cache covers the guide and the next page. */
final class StationMarks {
    private final LruCache<String, Bitmap> decoded = new LruCache<>(12);
    private final Set<String> missing = new HashSet<>();
    private final AssetManager assets;
    private final RectF bounds = new RectF();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Typeface bold;

    StationMarks(AssetManager assets, Typeface bold) {
        this.assets = assets;
        this.bold = bold;
    }

    private Bitmap logo(String id) {
        Bitmap cached = decoded.get(id);
        if (cached != null || missing.contains(id)) return cached;
        try (InputStream in = assets.open("stations/" + id + ".webp")) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap != null) {
                decoded.put(id, bitmap);
                return bitmap;
            }
        } catch (IOException ignored) {
            // Owner-defined stations need no bundled artwork.
        }
        missing.add(id);
        return null;
    }

    void draw(Canvas canvas, Channel channel, float cx, float cy, float w, float h) {
        Bitmap bitmap = logo(channel.id);
        if (bitmap != null) {
            float scale = Math.min(w / bitmap.getWidth(), h / bitmap.getHeight());
            float dx = bitmap.getWidth() * scale / 2, dy = bitmap.getHeight() * scale / 2;
            bounds.set(cx - dx, cy - dy, cx + dx, cy + dy);
            paint.setColor(0xffffffff);
            canvas.drawBitmap(bitmap, null, bounds, paint);
            return;
        }

        String label;
        switch (channel.id) {
            case "abante": label = "AN"; break;
            case "inc-radio-tv": label = "954"; break;
            case "mux-juan": label = "JUAN"; break;
            case "mux-sports": label = "MUX"; break;
            case "premier-sports-ph": label = "PS"; break;
            case "premier-sports-2-ph": label = "PS2"; break;
            case "cltv36": label = "36"; break;
            case "cinema-one": label = "C1"; break;
            case "cctn47": label = "47"; break;
            case "smni": label = "SMNI"; break;
            case "tom-jerry": label = "T&J"; break;
            default: label = channel.monogram;
        }
        paint.setColor(0xffeefffc);
        paint.setTypeface(bold);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTextSize(h * .60f);
        if (paint.measureText(label) > w) paint.setTextSize(paint.getTextSize() * w / paint.measureText(label));
        canvas.drawText(label, cx, cy - (paint.ascent() + paint.descent()) / 2, paint);
    }
}
