package ph.fader.tv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.SurfaceView;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Transparent controls over one full-screen decoder surface. */
@SuppressLint("ViewConstructor")
final class TvScreen extends View {
    enum State { LOADING, RETRYING, PLAYING, FAILED }
    private static final int INK = 0xff0b2029, WHITE = 0xfff9fbff,
            PEARL = 0xffd2ddeb, MINT = 0xff9ef1dd, GOLD = 0xffffd28e;
    private static final Typeface NORMAL = Typeface.create("sans-serif", Typeface.NORMAL);
    private static final Typeface MEDIUM = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface BOLD = Typeface.create("sans-serif", Typeface.BOLD);
    private static final int[] COLORS = {0xff1b5474,0xff574381,0xff135953,0xff683c64,
            0xff2f477c,0xff7f422b,0xff245644,0xff7a3548};

    private final LiveDial dial;
    private final Lineup lineup;
    private final LiveDial.Health health;
    private final GlassBackdrop backdrop;
    private final BayArt art = new BayArt();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Path path = new Path();
    private final SimpleDateFormat clock = new SimpleDateFormat("h:mm a", Locale.ENGLISH);
    private final Date now = new Date();

    // All gradients are created once, not once per key press or per video frame.
    private final Shader tint = new LinearGradient(30, 16, 350, 523,
            new int[]{0xb414283a,0xb9111e31,0xc40c1423,0xb11b273c},
            new float[]{0,.36f,.72f,1}, Shader.TileMode.CLAMP);
    private final Shader rim = new LinearGradient(20, 8, 380, 517,
            new int[]{0xc8ebffff,0x48d8e4fc,0x29e4ffff,0x76b5dbff},
            new float[]{0,.25f,.71f,1}, Shader.TileMode.CLAMP);
    private final Shader glint = new LinearGradient(40, 20, 190, 258,
            0x1ec8f8ff,0x00ffffff,Shader.TileMode.CLAMP);
    private final Shader selection = new LinearGradient(40,0,399,0,
            new int[]{0xffe1fff9,0xffd6f5f0,0xffbbeae7},null,Shader.TileMode.CLAMP);
    private final Shader banner = new LinearGradient(30,410,760,523,
            new int[]{0xd7102734,0xcb0c1729,0xb81c2e42},null,Shader.TileMode.CLAMP);
    private float scale, xOffset, yOffset;
    boolean guide, offline, showInfo;
    State state = State.LOADING;
    String numeric = "", notice = "";

    TvScreen(Context context, LiveDial dial, LiveDial.Health health, SurfaceView video) {
        super(context);
        this.dial = dial;
        this.lineup = dial.guide;
        this.health = health;
        backdrop = new GlassBackdrop(video,this);
        setFocusable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    void clearGlass() { backdrop.show(false); }

    @Override protected void onDetachedFromWindow() {
        clearGlass();
        super.onDetachedFromWindow();
    }

    void describeSelection() {
        Channel ch = guide ? lineup.current() : dial.station();
        String label = guide ? Lineup.GROUPS[lineup.group] + ". " : "";
        if (ch == null) label += "No channels in this group. Back returns to TV.";
        else {
            label += "Channel " + ch.number + ". " + ch.name + ". ";
            label += guide ? ch.description + ". OK to watch. Back to return to TV."
                    : "Up or down changes channel. OK opens the guide.";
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
        boolean playing = state == State.PLAYING;
        backdrop.show(playing && (guide || showInfo) && getWindowVisibility() == VISIBLE);
        if (scale <= 0 || (!guide && playing && !showInfo && numeric.isEmpty() && notice.isEmpty())) return;
        c.save();
        c.translate(xOffset, yOffset);
        c.scale(scale,scale);
        if (!playing) {
            c.save();
            c.scale(960/448f,540/252f);
            art.draw(c,(dial.station().number+1)%3);
            c.restore();
            c.drawColor(0x54081422);
        }
        if (guide) drawGuide(c);
        else if (showInfo || !playing) drawBanner(c,dial.station());
        if (!numeric.isEmpty()) {
            glass(c,805,27,925,77,18,banner);
            text(c,"CH  " + numeric,865,60,22,WHITE,BOLD,true);
        }
        if (!notice.isEmpty()) {
            float half = width(notice,17,MEDIUM)/2+24;
            glass(c,480-half,33,480+half,82,20,banner);
            text(c,notice,480,64,17,WHITE,MEDIUM,true);
        }
        c.restore();
    }

    private void glass(Canvas c, float l, float t, float r, float b, float radius, Shader fill) {
        // A thin light-catching rim and layered dark tint remain legible on a bright broadcast.
        for (int i=4;i>0;i--) {
            float spread=i*1.65f;
            rect(c,l-spread,t+3-spread,r+spread,b+3+spread,radius+spread,0x0b000612);
        }
        backdrop.draw(c,l,t,r,b,radius,scale,xOffset,yOffset);
        gradient(c,l,t,r,b,radius,fill);
        gradient(c,l,t,r,b,radius,glint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1);
        gradient(c,l+.5f,t+.5f,r-.5f,b-.5f,radius,rim);
        paint.setStyle(Paint.Style.FILL);
    }

    private void gradient(Canvas c, float l, float t, float r, float b, float radius, Shader shader) {
        paint.setColor(WHITE);
        paint.setShader(shader);
        c.drawRoundRect(l,t,r,b,radius,radius,paint);
        paint.setShader(null);
    }

    private void outline(Canvas c, float l, float t, float r, float b, float radius, int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.85f);
        rect(c,l,t,r,b,radius,color);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawBanner(Canvas c, Channel ch) {
        glass(c,33,407,927,509,25,banner);
        badge(c,ch,54,429,58);
        String status = offline ? "Offline  ·  Check Wi-Fi" : state == State.FAILED ? "Not available"
                : state == State.RETRYING ? "Reconnecting…" : state == State.LOADING ? "Tuning in…" : ch.group;
        text(c,"CH " + ch.digits() + "    /    " + status,131,445,16,MINT,MEDIUM,false);
        text(c,ch.name,130,481,fit(ch.name,28,547),WHITE,BOLD,false);
        rect(c,695,428,696,488,.5f,0x33ffffff);
        key(c,720,427,"↑ ↓","Channel");
        key(c,720,461,"OK","Guide");
    }

    private void drawGuide(Canvas c) {
        glass(c,25,20,412,520,27,tint);
        // Compact tuning-fader mark, consistent with the launcher icon.
        rect(c,49,42,85,68,7,MINT);
        rect(c,55,48,57.5f,62,1,INK);
        rect(c,59.5f,50,62,60,1,INK);
        triangle(c,66,48,77,62,INK);
        text(c,"Fader",95,64,24,WHITE,BOLD,false);
        text(c,"TV",161,64,20,MINT,MEDIUM,false);
        now.setTime(System.currentTimeMillis());
        String time = offline ? "Offline" : clock.format(now);
        text(c,time,388-width(time,16,MEDIUM),61,16,offline ? GOLD : PEARL,MEDIUM,false);
        rect(c,49,84,388,85,0,0x35ffffff);
        chevron(c,62,111,-1);
        chevron(c,375,111,1);
        String title = lineup.group == 0 ? "All channels" : Lineup.GROUPS[lineup.group];
        text(c,title,218,118,21,WHITE,BOLD,true);

        int count = lineup.visible.size(), rows = Lineup.PAGE_SIZE;
        if (count == 0) {
            star(c,218,237,25,MINT);
            boolean favorites = lineup.group == Lineup.FAVORITES;
            text(c,favorites ? "No favorites yet" : "No channels here",218,292,23,WHITE,BOLD,true);
            text(c,favorites ? "Hold OK on a channel to save it." : "Press left or right to switch groups.",
                    218,323,16,PEARL,NORMAL,true);
        } else {
            int first = Math.max(0,Math.min(lineup.index-2,count-rows));
            for (int i=first; i<Math.min(count,first+rows); i++) {
                drawRow(c,lineup.visible.get(i),136+(i-first)*49,i==lineup.index);
            }
            if (count>rows) {
                rect(c,402,142,404.5f,421,1.25f,0x2fffffff);
                float thumb = Math.max(18,279f*rows/count);
                float top = 142+(279-thumb)*first/(count-rows);
                rect(c,402,top,404.5f,top+thumb,1.25f,0xb0d9fcff);
            }
            String pos = (lineup.index+1) + " of " + count;
            text(c,pos,388-width(pos,14,MEDIUM),453,14,PEARL,MEDIUM,false);
            Channel selected = lineup.current();
            String action = health.unavailable(selected) ? "Unavailable  ·  OK to retry" :
                    lineup.favorites.contains(selected.id) ? "Hold OK to remove favorite" : "Hold OK to save a favorite";
            text(c,action,49,453,14,PEARL,MEDIUM,false);
        }
        rect(c,49,466,388,467,0,0x35ffffff);
        key(c,49,478,"OK",count==0 ? "TV" : "Watch");
        key(c,162,478,"← →","Group");
        key(c,286,478,"Back","TV");
    }

    private void chevron(Canvas c,float x,float y,int direction) {
        circle(c,x,y,13,0x15ffffff);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(MINT);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2);
        path.rewind();
        path.moveTo(x-direction*2,y-4.5f);
        path.lineTo(x+direction*2.5f,y);
        path.lineTo(x-direction*2,y+4.5f);
        c.drawPath(path,paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawRow(Canvas c, Channel ch, float y, boolean selected) {
        boolean saved = lineup.favorites.contains(ch.id);
        boolean failed = health.unavailable(ch);
        boolean live = ch==dial.station() && state==State.PLAYING;
        if (selected) {
            rect(c,39,y+2,397,y+48,14,0x38000816);
            gradient(c,39,y,397,y+46,14,selection);
            outline(c,39.5f,y+.5f,396.5f,y+45.5f,13,0xcaffffff);
        }
        int detail = selected ? 0xff28545b : PEARL;
        text(c,ch.digits(),61,y+29,16,detail,MEDIUM,true);
        badge(c,ch,83,y+7,32);
        float room = (saved ? 337 : live || failed ? 359 : 384)-128;
        text(c,ch.name,128,y+29.5f,fit(ch.name,18,room),selected ? INK : WHITE,BOLD,false);
        if (saved) star(c,live || failed ? 349 : 375,y+23,9,selected ? INK : GOLD);
        if (failed) {
            circle(c,375,y+23,9,selected ? INK : GOLD);
            text(c,"!",375,y+28,14,selected ? MINT : INK,BOLD,true);
        } else if (live) {
            for (int i=0;i<4;i++) {
                float height = i==1 ? 18 : i==2 ? 12 : 7;
                rect(c,366+i*5,y+23-height/2,369+i*5,y+23+height/2,2,selected ? INK : MINT);
            }
        }
    }

    private void key(Canvas c,float x,float y,String button,String label) {
        float w = Math.max(33,width(button,13.5f,BOLD)+15);
        rect(c,x,y,x+w,y+25,8,0x21ffffff);
        outline(c,x+.5f,y+.5f,x+w-.5f,y+24.5f,7.5f,0x3fffffff);
        text(c,button,x+w/2,y+17.5f,13.5f,WHITE,BOLD,true);
        text(c,label,x+w+8,y+18,15,WHITE,MEDIUM,false);
    }

    private void badge(Canvas c,Channel ch,float x,float y,float size) {
        String label;
        int color;
        switch (ch.id) {
            case "inc-tv": label="INC"; color=0xff197348; break;
            case "filamtv": label="FA"; color=0xffb73344; break;
            case "tfc": label="TFC"; color=0xff264a87; break;
            case "cinema-one": label="C1"; color=0xff744caf; break;
            case "abante": label="AN"; color=0xffaf243c; break;
            case "bnc": label="BNC"; color=0xff1b4d98; break;
            case "inc-radio-tv": label="954"; color=0xff156049; break;
            case "mux-juan": label="MJ"; color=0xff6853a3; break;
            case "mux-sports": label="MS"; color=0xff36559e; break;
            case "premier-sports-ph": label="PS"; color=0xff8d5209; break;
            case "premier-sports-2-ph": label="PS2"; color=0xff754514; break;
            case "tap-sports-ph": label="TAP"; color=0xffa42944; break;
            case "cltv36": label="36"; color=0xff217145; break;
            case "cctn47": label="47"; color=0xff83612b; break;
            case "al-jazeera": label="AJ"; color=0xff97620a; break;
            case "bbc-news": label="BBC"; color=0xffb51c31; break;
            case "hbo-asia": label="HBO"; color=0xff171925; break;
            case "cinemax-asia": label="MAX"; color=0xff8a4904; break;
            case "dw": label="DW"; color=0xff1260af; break;
            case "cna": label="cna"; color=0xffc41e27; break;
            case "france24": label="24"; color=0xff03799c; break;
            case "nhk-world": label="NHK"; color=0xffae213f; break;
            case "abc-us": case "abc-network": label="abc"; color=0xff12151e; break;
            case "abc-au": label="ABC"; color=0xff225382; break;
            case "cartoon-network": label="CN"; color=0xff101016; break;
            case "disney-jr": label="Jr"; color=0xffbb2c44; break;
            case "disney-channel": label="DC"; color=0xff305ebb; break;
            case "metv-toons": label="Me"; color=0xff996106; break;
            case "nba": label="NBA"; color=0xff224e9a; break;
            case "tom-jerry": label="TJ"; color=0xffb52245; break;
            case "nickelodeon": label="N"; color=0xffaf4a0c; break;
            case "nick-jr": label="Jr"; color=0xff00689a; break;
            case "smni": label="SM"; color=0xff284d76; break;
            case "bbc-earth": label="BBC"; color=0xff17624d; break;
            default: label=ch.monogram; color=COLORS[Math.abs(ch.id.hashCode() % COLORS.length)];
        }
        rect(c,x,y,x+size,y+size,size*.29f,color);
        outline(c,x+.45f,y+.45f,x+size-.45f,y+size-.45f,size*.28f,0x5ce1ecff);
        float font=size*(label.length()>2 ? .35f : label.length()==2 ? .45f : .65f);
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
