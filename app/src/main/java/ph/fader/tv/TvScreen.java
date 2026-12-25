package ph.fader.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * One overlay above the decoder surface. A fixed TV design grid keeps the controls
 * inside the overscan margins at 720p, 1080p and 4K without a long list of views.
 */
@SuppressLint("ViewConstructor") // Built directly with the lineup, never inflated from XML.
final class TvScreen extends View {
    interface Health { boolean unavailable(Channel channel); }
    enum State { EXTERNAL, LOADING, RETRYING, PLAYING, FAILED }
    static final RectF PREVIEW = new RectF(470, 111, 918, 363);
    private static final int BG = 0xff09141b, INK = 0xff072b2b, WHITE = 0xfff6f9fc,
            MINT = 0xff65eccb, MUTED = 0xffa3b4bf, ROW = 0xff13232e, RULE = 0xff24353f;
    private static final Typeface NORMAL = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final String[] TABS = Lineup.GROUPS;
    private static final int ROWS = Lineup.PAGE_SIZE;
    private static final int[] BADGE_COLORS = {0xff126591, 0xff6751af, 0xff086455,
            0xff864974, 0xff344b92, 0xff90461e, 0xff336036, 0xffa52b45};
    private final float[] tabWidths = new float[TABS.length];
    private final float tabSpacing;
    private final Health health;

    final Lineup lineup;
    boolean guide = true, canResume, offline, resolving, showInfo;
    State state = State.EXTERNAL;
    String notice = "", numeric = "";

    private final BayArt art = new BayArt();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF box = new RectF();
    private final Path path = new Path();
    private final SimpleDateFormat date = new SimpleDateFormat("EEE, MMM d", Locale.ENGLISH);
    private final SimpleDateFormat time = new SimpleDateFormat("h:mm a", Locale.ENGLISH);
    private final LinearGradient background = new LinearGradient(0, 0, 960, 540,
            new int[]{0xff0e2229, BG, 0xff0a1620}, new float[]{0, .55f, 1}, Shader.TileMode.CLAMP);
    private final LinearGradient scrim = new LinearGradient(0, 329, 0, 540,
            0x00071018, 0xef071018, Shader.TileMode.CLAMP);
    private float scale, xOffset, yOffset;

    TvScreen(Context context, Lineup lineup, Health health) {
        super(context);
        this.lineup = lineup;
        this.health = health;
        float available = 868;
        for (int i = 0; i < TABS.length; i++) {
            tabWidths[i] = width(TABS[i], 16, BOLD);
            available -= tabWidths[i];
        }
        tabSpacing = available / (TABS.length - 1);
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void describeSelection() {
        Channel c = lineup.current();
        String s = TABS[lineup.group] + ". " + (c == null ? emptyMessage() :
                "Channel " + c.number + ". " + c.name + ". " + c.description +
                (c.external() ? ". Press OK to open YouTube." : ". Press OK to watch."));
        setContentDescription(s);
        if (isShown()) announceForAccessibility(s);
    }

    private String emptyMessage() {
        return lineup.group == Lineup.FAVORITES ? "No favorites yet" : "No channels here";
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        scale = Math.min(w / 960f, h / 540f);
        xOffset = (w - 960 * scale) / 2;
        yOffset = (h - 540 * scale) / 2;
    }

    RectF pictureBounds() {
        if (!guide) return new RectF(0, 0, getWidth(), getHeight());
        return new RectF(xOffset + PREVIEW.left * scale, yOffset + PREVIEW.top * scale,
                xOffset + PREVIEW.right * scale, yOffset + PREVIEW.bottom * scale);
    }

    private int firstRow() {
        return Math.max(0, Math.min(lineup.index - 2, lineup.visible.size() - ROWS));
    }

    @Override protected void onDraw(Canvas c) {
        if (scale <= 0) return;
        c.save();
        c.translate(xOffset, yOffset);
        c.scale(scale, scale);
        Channel channel = lineup.current();
        if (guide) {
            drawGuide(c, channel);
        } else if (channel != null) {
            if (state != State.PLAYING || resolving) {
                c.drawColor(BG);
                c.save();
                c.translate(256, 90);
                poster(c, channel);
                c.restore();
                text(c, channel.name, 480, 389, 27, WHITE, BOLD, true);
                text(c, action(channel) + "    •    Back for guide", 480, 426, 17, MUTED, MEDIUM, true);
            } else if (showInfo) {
                paint.setShader(scrim);
                c.drawRect(0, 329, 960, 540, paint);
                paint.setShader(null);
                badge(c, channel, 46, 433, 59);
                text(c, "CH " + channel.digits() + "    /    " + channel.group, 125, 447, 15, MINT, MEDIUM, false);
                text(c, channel.name, 125, 483, fit(channel.name, 28, 610), WHITE, BOLD, false);
                text(c, "OK   Channel guide", 762, 482, 17, WHITE, MEDIUM, false);
            }
        }
        if (!numeric.isEmpty()) {
            rect(c, 814, 24, 917, 69, 12, MINT);
            text(c, "CH  " + numeric, 865, 54, 19, INK, BOLD, true);
        }
        if (!notice.isEmpty()) {
            float half = width(notice, 16, MEDIUM) / 2 + 25;
            rect(c, 480-half, 416, 480+half, 460, 22, 0xfae9fff8);
            text(c, notice, 480, 444, 16, INK, MEDIUM, true);
        }
        c.restore();
    }

    private void drawGuide(Canvas c, Channel ch) {
        path.rewind();
        path.setFillType(Path.FillType.EVEN_ODD);
        path.addRect(-xOffset/scale, -yOffset/scale, 960+xOffset/scale, 540+yOffset/scale, Path.Direction.CW);
        if (ch != null && state == State.PLAYING && !resolving) {
            path.addRoundRect(PREVIEW, 14, 14, Path.Direction.CW);
        }
        paint.setShader(background);
        c.drawPath(path, paint);
        paint.setShader(null);
        drawHeader(c);
        float x = 46;
        for (int i = 0; i < TABS.length; i++) {
            boolean selected = lineup.group == i;
            text(c, TABS[i], x + tabWidths[i] / 2, 86, 16, selected ? MINT : MUTED,
                    selected ? BOLD : MEDIUM, true);
            if (selected) rect(c, x-4, 94, x+tabWidths[i]+4, 97, 2, MINT);
            x += tabWidths[i] + tabSpacing;
        }

        if (ch == null) {
            star(c, 241, 237, 28, MINT);
            text(c, emptyMessage(), 241, 294, 23, WHITE, BOLD, true);
            text(c, "Use left or right to switch groups.", 241, 323, 16, MUTED, NORMAL, true);
            text(c, "Hold OK on a channel to save it.", 241, 347, 16, MUTED, NORMAL, true);
            c.save();
            c.translate(PREVIEW.left, PREVIEW.top);
            scene(c, 1);
            c.restore();
        } else {
            int start = firstRow(), count = lineup.visible.size();
            for (int i=start; i<Math.min(count,start+ROWS); i++) {
                drawRow(c, lineup.visible.get(i), 111 + (i-start)*59, i==lineup.index);
            }
            if (count > ROWS) {
                rect(c, 449, 113, 452, 455, 2, RULE);
                float top = 113 + 342f * start / count;
                rect(c, 449, top, 452, top + 342f * ROWS / count, 2, 0xff587782);
            }
            if (state != State.PLAYING || resolving) {
                c.save();
                c.translate(PREVIEW.left, PREVIEW.top);
                poster(c, ch);
                c.restore();
            }
            if (state == State.PLAYING && !resolving) {
                rect(c, 484, 124, 549, 149, 6, 0xde0a1922);
                circle(c, 497, 136.5f, 3.5f, MINT);
                text(c, "LIVE", 508, 141, 13, WHITE, BOLD, false);
            }
            text(c, "CH " + ch.digits() + "   /   " + ch.group.toUpperCase(Locale.ENGLISH),
                    470, 386, 13, MINT, BOLD, false);
            String position = (lineup.index+1) + " of " + count;
            text(c, position, 918 - width(position,14,MEDIUM), 386, 14, MUTED, MEDIUM, false);
            float titleSize = fit(ch.name, 26, 448);
            text(c, ch.name, 469, 416, titleSize, WHITE, BOLD, false);
            description(c, ch.description);
        }
        drawFooter(c, ch);
    }

    private void drawHeader(Canvas c) {
        rect(c, 42, 28, 81, 57, 5, MINT);
        rect(c, 48, 35, 50.5f, 50, 1, INK);
        rect(c, 52.5f, 37, 55, 48, 1, INK);
        triangle(c, 59, 35, 71, 50, INK);
        text(c, "Fader", 91, 52, 26, WHITE, BOLD, false);
        text(c, "TV", 162, 52, 21, MINT, BOLD, false);
        rect(c, 210, 32, 211, 54, 0, 0xff38505c);
        text(c, "Channel guide", 229, 49, 17, MUTED, MEDIUM, false);
        Date now = new Date();
        String clock = time.format(now);
        float x = 918 - width(clock, 19, MEDIUM);
        text(c, clock, x, 50, 19, WHITE, MEDIUM, false);
        String day = offline ? "Offline" : date.format(now);
        text(c, day, x-22-width(day,16,NORMAL), 49, 16, offline ? 0xffffaf88 : MUTED, NORMAL, false);
    }

    private void drawRow(Canvas c, Channel ch, float top, boolean focused) {
        int color = focused ? INK : WHITE;
        rect(c, 42, top, 439, top+51, 9, focused ? MINT : ROW);
        text(c, ch.digits(), 67, top+31, 15, focused ? INK : MUTED, MEDIUM, true);
        badge(c, ch, 91, top+8, 35);
        text(c, ch.name, 140, top+32, fit(ch.name, 18, 223), color, BOLD, false);
        if (lineup.favorites.contains(ch.id)) star(c, 381, top+25, 9.5f, focused ? INK : 0xffffc765);
        if (ch.external()) {
            rect(c, 402, top+18, 423, top+33, 4, focused ? INK : 0xff90a8b6);
            triangle(c, 410, top+21.5f, 416, top+29.5f, focused ? MINT : ROW);
        } else if (health.unavailable(ch) && (!focused || state == State.FAILED)) {
            circle(c, 412, top+25, 9, focused ? INK : 0xffffbd69);
            text(c, "!", 412, top+30, 14, focused ? MINT : INK, BOLD, true);
        } else if (focused) {
            for (int i=0; i<4; i++) {
                float h = (i==1 ? 18 : (i==2 ? 11 : 7));
                rect(c, 403+i*5, top+25-h/2, 406+i*5, top+25+h/2, 2, INK);
            }
        }
    }

    private void description(Canvas c, String label) {
        paint.setTypeface(NORMAL);
        paint.setTextSize(17);
        int cut = paint.breakText(label,true,444,null);
        if (cut == label.length()) {
            text(c, label, 470, 442, 17, MUTED, NORMAL, false);
            return;
        }
        int split = label.lastIndexOf(' ',cut);
        if (split <= 0) split = cut;
        text(c, label.substring(0,split), 470, 441, 17, MUTED, NORMAL, false);
        String rest = label.substring(split).trim();
        cut = paint.breakText(rest,true,428,null);
        text(c, cut==rest.length() ? rest : rest.substring(0,cut) + "…", 470, 462, 17, MUTED, NORMAL, false);
    }

    private void drawFooter(Canvas c, Channel ch) {
        rect(c, 42, 478, 918, 479, 0, RULE);
        key(c, 42, "↑ ↓", "Channel");
        key(c, 185, "← →", "Group");
        if (ch != null) {
            key(c, 318, "OK", resolving ? "Opening…" : state == State.FAILED ?
                    (ch.youtube.isEmpty() ? "Retry" : "YouTube") : ch.external() ? "YouTube" : "Watch");
            key(c, 461, "Hold OK", lineup.favorites.contains(ch.id) ? "Unfavorite" : "Favorite");
            if (!offline && !resolving && !ch.external() && !ch.youtube.isEmpty()) {
                key(c, 628, "Menu", state == State.FAILED ? "Retry" : "YouTube");
            }
        }
        key(c, 778, "Back", canResume ? "Resume" : "Exit");
    }

    private void key(Canvas c, float x, String button, String label) {
        float w = Math.max(33, width(button, 13.5f, BOLD)+16);
        rect(c, x, 492, x+w, 517, 5, 0xff243740);
        text(c, button, x+w/2, 509, 13.5f, WHITE, BOLD, true);
        text(c, label, x+w+9, 510, 15.5f, MUTED, MEDIUM, false);
    }

    private String action(Channel ch) {
        if (resolving) return "Opening YouTube…";
        if (state == State.FAILED) return ch.youtube.isEmpty() ? "OK to retry" : "OK for YouTube";
        return ch.external() ? "OK for YouTube" : "↑ ↓ Change channel";
    }

    private void scene(Canvas c, int variation) {
        path.rewind();
        box.set(0, 0, 448, 252);
        path.addRoundRect(box, 14, 14, Path.Direction.CW);
        c.clipPath(path);
        art.draw(c, variation);
    }

    private void poster(Canvas c, Channel ch) {
        scene(c, (ch.number+1)%3);
        boolean ready = ch.external() && !resolving && !offline;
        if (ready) {
            circle(c, 224, 126, 32, 0xb0081726);
            triangle(c, 216, 112, 238, 140, WHITE);
            rect(c, 18, 214, 42, 231, 4, 0xffed303d);
            triangle(c, 28, 218, 35, 227, WHITE);
            String source = ch.youtube.endsWith("/videos") ? "Episodes on YouTube" :
                    ch.youtube.endsWith("/streams") ? "Live & replays on YouTube" : "Watch on YouTube";
            text(c, source, 51, 228, 15.5f, WHITE, MEDIUM, false);
        } else {
            c.drawColor(0x98051420);
            String message = offline ? "No internet connection" : resolving ? "Opening YouTube…"
                    : state == State.FAILED ? "Channel unavailable" :
                    state == State.RETRYING ? "Reconnecting…" : "Tuning in…";
            text(c, message, 224, 125, 22, WHITE, BOLD, true);
            String hint = offline ? "Check your Wi-Fi connection" :
                    state == State.FAILED ? (ch.youtube.isEmpty() ? "Press OK to retry" : "OK for YouTube   •   Menu to retry") : ch.name;
            text(c, hint, 224, 153, fit(hint,16,402), WHITE, NORMAL, true);
        }
    }

    private void badge(Canvas c, Channel ch, float x, float y, float size) {
        String label;
        int color;
        switch (ch.id) {
            case "kapamilya": label="ABS"; color=0xff1956ab; break;
            case "ptv": label="PTV"; color=0xff195883; break;
            case "tv5": label="5"; color=0xffdc302d; break;
            case "gma": label="GMA"; color=0xff0064b0; break;
            case "dzrh": label="RH"; color=0xffa52b45; break;
            case "gma-news": label="GN"; color=0xff0b6094; break;
            case "untv": label="UN"; color=0xff285dc9; break;
            case "inc-tv": label="INC"; color=0xff197348; break;
            case "filamtv": label="FA"; color=0xffbf3739; break;
            case "hope-ph": label="PH"; color=0xffac5d06; break;
            case "net25": label="25"; color=0xff0f5b89; break;
            case "cltv36": label="36"; color=0xff217145; break;
            case "al-jazeera": label="AJ"; color=0xff996406; break;
            case "dw": label="DW"; color=0xff1260af; break;
            case "cna": label="cna"; color=0xffc41e27; break;
            case "france24": label="24"; color=0xff037cb4; break;
            case "nhk-world": label="NHK"; color=0xffae213f; break;
            case "bloomberg": label="B"; color=0xff38456d; break;
            case "living-asia": label="LA"; color=0xff247368; break;
            case "wildearth": label="WE"; color=0xff56642c; break;
            case "cgtn-doc": label="DOC"; color=0xff946042; break;
            case "red-bull": label="RB"; color=0xff363c98; break;
            case "abc-us": label="abc"; color=0xff060b13; break;
            case "abc-au": label="ABC"; color=0xff225382; break;
            case "cartoon-network": label="CN"; color=0xff101016; break;
            case "wb-kids": label="WB"; color=0xff034dbb; break;
            case "disney-jr": label="Jr"; color=0xffbb2c44; break;
            case "disney-channel": label="DC"; color=0xff305ebb; break;
            case "metv-toons": label="Me"; color=0xff9d6500; break;
            case "nba": label="NBA"; color=0xff1f438d; break;
            case "one-sports": label="ONE"; color=0xff9b4625; break;
            case "bbc-earth": label="BBC"; color=0xff17624d; break;
            default:
                label=ch.monogram;
                color=BADGE_COLORS[Math.abs(ch.id.hashCode() % BADGE_COLORS.length)];
        }
        rect(c,x,y,x+size,y+size,size*.2f,color);
        float font=size*(label.length()>2 ? .34f : label.length()==2 ? .44f : .71f);
        text(c,label,x+size/2,y+size/2+font*.35f,font,WHITE,BOLD,true);
    }

    private void rect(Canvas c, float l, float t, float r, float b, float radius, int color) {
        paint.setColor(color);
        c.drawRoundRect(l,t,r,b,radius,radius,paint);
    }

    private void circle(Canvas c, float x, float y, float radius, int color) {
        paint.setColor(color);
        c.drawCircle(x,y,radius,paint);
    }

    private void triangle(Canvas c, float l, float t, float r, float b, int color) {
        path.rewind();
        path.moveTo(l,t);
        path.lineTo(r,(b+t)/2);
        path.lineTo(l,b);
        path.close();
        paint.setColor(color);
        c.drawPath(path,paint);
    }

    private void star(Canvas c, float x, float y, float radius, int color) {
        path.rewind();
        for (int i=0;i<10;i++) {
            double a = i*Math.PI/5;
            float r = (i%2==0 ? radius : radius*.49f);
            float dx = x+(float)Math.sin(a)*r, dy = y-(float)Math.cos(a)*r;
            if (i==0) path.moveTo(dx,dy); else path.lineTo(dx,dy);
        }
        path.close();
        paint.setColor(color);
        c.drawPath(path,paint);
    }

    private float fit(String value, float maxSize, float room) {
        return maxSize * Math.min(1, room / width(value,maxSize,BOLD));
    }

    private float width(String value, float size, Typeface face) {
        paint.setTypeface(face);
        paint.setTextSize(size);
        return paint.measureText(value);
    }

    private void text(Canvas c, String value, float x, float y, float size, int color, Typeface face, boolean center) {
        paint.setColor(color);
        paint.setTypeface(face);
        paint.setTextSize(size);
        paint.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
        c.drawText(value,x,y,paint);
    }
}
