package ph.fader.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.util.Locale;

/** The decoder always fills the TV. This transparent layer paints only transient controls. */
@SuppressLint("ViewConstructor")
final class TvScreen extends View {
    enum State { LOADING, RETRYING, PLAYING, FAILED }
    private static final int INK = 0xff072b2b, WHITE = 0xfff7fbff, MINT = 0xff65eccb,
            MUTED = 0xffbdcbd5, ROW = 0xff182d38, RULE = 0xff354652;
    private static final Typeface NORMAL = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final int[] BADGE_COLORS = {0xff126591, 0xff6751af, 0xff086455,
            0xff864974, 0xff344b92, 0xff90461e, 0xff336036, 0xffa52b45};
    private final LiveDial dial;
    private final Lineup lineup;
    private final LiveDial.Health health;
    private final BayArt art = new BayArt();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Path path = new Path();
    private final LinearGradient drawer = new LinearGradient(0, 0, 470, 0,
            new int[]{0xff071b24, 0xfa081820, 0xf508161e, 0x0008151e},
            new float[]{0, .38f, .87f, 1}, Shader.TileMode.CLAMP);
    private final LinearGradient dim = new LinearGradient(0, 380, 0, 540,
            0x00061018, 0xf3061018, Shader.TileMode.CLAMP);
    private float scale, xOffset, yOffset;
    boolean guide, offline, showInfo;
    State state = State.LOADING;
    String numeric = "", notice = "";

    TvScreen(Context context, LiveDial dial, LiveDial.Health health) {
        super(context);
        this.dial = dial;
        this.lineup = dial.guide;
        this.health = health;
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void describeSelection() {
        Channel c = guide ? lineup.current() : dial.station();
        String label = guide ? Lineup.GROUPS[lineup.group] + ". " : "";
        if (c == null) label += "No favorites yet. Back returns to TV.";
        else {
            label += "Channel " + c.number + ". " + c.name + ". ";
            if (guide) label += (c.embeddedOnly() ? "YouTube. " : "") + c.description
                    + ". OK to watch. Back to return to TV.";
            else label += "Up or down changes channel. OK opens the guide.";
        }
        setContentDescription(label);
        if (isShown()) announceForAccessibility(label);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        scale = Math.min(w / 960f, h / 540f);
        xOffset = (w - 960 * scale) / 2;
        yOffset = (h - 540 * scale) / 2;
    }

    @Override protected void onDraw(Canvas c) {
        if (scale <= 0 || (!guide && state == State.PLAYING && !showInfo
                && numeric.isEmpty() && notice.isEmpty())) return;
        c.save();
        c.translate(xOffset, yOffset);
        c.scale(scale,scale);
        Channel station = dial.station();
        if (state != State.PLAYING) {
            c.save();
            c.scale(960/448f, 540/252f);
            art.draw(c, (station.number+1)%3);
            c.restore();
            c.drawColor(0x72051420);
        }
        if (guide) drawGuide(c);
        else if (showInfo || state != State.PLAYING) drawBanner(c,station);
        if (!numeric.isEmpty()) {
            rect(c, 808, 26, 919, 74, 9, MINT);
            text(c, "CH  " + numeric, 864, 58, 22, INK, BOLD, true);
        }
        if (!notice.isEmpty()) {
            float half = width(notice, 17, MEDIUM)/2 + 24;
            rect(c,480-half,37,480+half,84,12,0xffe9fff8);
            text(c,notice,480,67,17,INK,MEDIUM,true);
        }
        c.restore();
    }

    private void drawBanner(Canvas c, Channel ch) {
        paint.setShader(dim);
        c.drawRect(0,380,960,540,paint);
        paint.setShader(null);
        badge(c,ch,42,433,62);
        String status = offline ? "Offline  •  Check your Wi-Fi" :
                state == State.FAILED ? "Channel unavailable" :
                state == State.RETRYING ? "Reconnecting…" :
                state == State.LOADING ? "Tuning in…" : ch.group;
        text(c, "CH " + ch.digits() + "    /    " + status, 124, 447, 16, MINT, MEDIUM, false);
        text(c, ch.name, 124, 484, fit(ch.name, 29, 565), WHITE, BOLD, false);
        key(c,730,435,"↑ ↓","Change channel");
        key(c,730,472,"OK","Channel guide");
    }

    private void drawGuide(Canvas c) {
        paint.setShader(drawer);
        c.drawRect(-xOffset/scale,-yOffset/scale,470,540+yOffset/scale,paint);
        paint.setShader(null);

        rect(c, 34, 25, 73, 54, 5, MINT);
        rect(c, 40, 32, 42.5f, 47, 1, INK);
        rect(c, 44.5f, 34, 47, 45, 1, INK);
        triangle(c, 51, 32, 63, 47, INK);
        text(c,"Fader",83,49,26,WHITE,BOLD,false);
        text(c,"TV",154,49,21,MINT,BOLD,false);
        int count = lineup.visible.size();
        String pos = count == 0 ? "" : (lineup.index+1) + " of " + count;
        text(c,pos,389-width(pos,16,MEDIUM),47,16,MUTED,MEDIUM,false);

        String title = lineup.group == 0 ? "All channels" : Lineup.GROUPS[lineup.group];
        text(c,"‹",42,92,30,MINT,MEDIUM,true);
        text(c,title,211,89,20,WHITE,BOLD,true);
        text(c,"›",382,92,30,MINT,MEDIUM,true);
        if (count == 0) {
            star(c,211,211,30,MINT);
            boolean favorites = lineup.group == Lineup.FAVORITES;
            text(c,favorites ? "No favorites yet" : "No channels here",211,272,23,WHITE,BOLD,true);
            text(c,favorites ? "Hold OK on a channel to save it." : "Use left or right to change group.",
                    211,305,16,MUTED,NORMAL,true);
        } else {
            int rows = Lineup.PAGE_SIZE;
            int start = Math.max(0,Math.min(lineup.index-2,count-rows));
            for (int i=start;i<Math.min(count,start+rows);i++) {
                drawRow(c,lineup.visible.get(i),105+(i-start)*54,i==lineup.index);
            }
            if (count > rows) {
                rect(c,397,108,400,420,1.5f,RULE);
                float top = 108+312f*start/count;
                rect(c,397,top,400,top+312f*rows/count,1.5f,0xff9db5be);
            }
            Channel focused = lineup.current();
            String source;
            if (health.unavailable(focused)) source = "Unavailable  •  OK to retry";
            else if (focused.embeddedOnly()) {
                source = focused.youtube.endsWith("/streams") || focused.youtube.endsWith("/videos")
                        ? "YouTube  •  Recent programs" : "YouTube  •  In-app player";
            } else if (focused == dial.station() && state == State.PLAYING) source = "Now watching";
            else source = "Live TV";
            text(c,source,34,449,14.5f,MINT,MEDIUM,false);
            if (!focused.embeddedOnly() && !focused.embedTarget().isEmpty()) {
                text(c,"Menu: Backup",284,449,14,MUTED,MEDIUM,false);
            }
        }
        rect(c,34,462,390,463,0,RULE);
        key(c,34,477,"OK",count == 0 ? "TV" : "Watch");
        key(c,148,477,"← →","Group");
        key(c,272,477,"Back","TV");
        if (count > 0) {
            text(c,lineup.favorites.contains(lineup.current().id) ? "Hold OK to remove favorite" : "Hold OK to save a favorite",
                    34,524,14,MUTED,NORMAL,false);
        }
    }

    private void drawRow(Canvas c, Channel ch, float top, boolean focused) {
        int color = focused ? INK : WHITE;
        rect(c,34,top,389,top+48,8,focused ? MINT : ROW);
        text(c,ch.digits(),56,top+30,16,focused ? INK : MUTED,MEDIUM,true);
        badge(c,ch,77,top+7,34);
        boolean saved = lineup.favorites.contains(ch.id);
        text(c,ch.name,122,top+30,fit(ch.name,18,saved?207:228),color,BOLD,false);
        if (saved) star(c,342,top+24,9.5f,focused ? INK : 0xffffc765);
        if (health.unavailable(ch)) {
            circle(c,367,top+24,9,focused ? INK : 0xffffbd69);
            text(c,"!",367,top+29,14,focused ? MINT : INK,BOLD,true);
        } else if (ch.embeddedOnly()) {
            rect(c,357,top+16,378,top+32,4,focused ? INK : 0xffbdcbd5);
            triangle(c,365,top+19.5f,372,top+28.5f,focused ? MINT : ROW);
        } else if (ch==dial.station() && state==State.PLAYING) {
            for (int i=0;i<4;i++) {
                float h = i==1 ? 18 : (i==2 ? 11 : 7);
                rect(c,359+i*5,top+24-h/2,362+i*5,top+24+h/2,2,focused ? INK : MINT);
            }
        }
    }

    private void key(Canvas c, float x, float y, String button, String label) {
        float w = Math.max(35,width(button,14,BOLD)+14);
        rect(c,x,y,x+w,y+26,5,0xff2a404d);
        text(c,button,x+w/2,y+18,14,WHITE,BOLD,true);
        text(c,label,x+w+8,y+19,16,WHITE,MEDIUM,false);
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
