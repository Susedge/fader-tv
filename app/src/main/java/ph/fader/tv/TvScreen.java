package ph.fader.tv;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import ph.fader.tv.TvGlyphs.Icon;
import static ph.fader.tv.GuideLayout.*;

/** One transparent UI layer: no playback controls survive after the banner times out. */
@SuppressLint("ViewConstructor")
final class TvScreen extends View {
    interface Actions { void activate(int target); }
    enum State { LOADING, RETRYING, PLAYING, FAILED }

    private static final int INK = 0xff081c20, WHITE = 0xfffafcff, MUTED = 0xffc3cdda,
            MINT = 0xff7ff4ce, GOLD = 0xffffcf77, LIGHT = 0xffe5ebf4;
    private final LiveDial dial;
    private final Lineup lineup;
    private final LiveDial.Health health;
    private final Actions actions;
    private final Runnable guideTouch;
    private final ViewConfiguration config;
    private final GlassBackdrop backdrop;
    private final TvGlyphs icons = new TvGlyphs();
    private final BayArt art = new BayArt();
    private final StationMarks marks;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF arc = new RectF();
    private final Typeface medium, strong, heavy;
    private final Date now = new Date();
    private final SimpleDateFormat clock = new SimpleDateFormat("h:mm", Locale.ENGLISH);
    private final SimpleDateFormat meridiem = new SimpleDateFormat("a", Locale.ENGLISH);
    private String clockText, amPm;
    private long clockMinute = -1;

    // Reused material layers. The dark face supports white lettering even against a white scene.
    private final Shader panel = linear(24,20,409,522,0xd00d1824,0xca0e1220,0xe0070d18);
    private final Shader light = new RadialGradient(40,5,330,0x30379892,0x00379892,Shader.TileMode.CLAMP);
    private final Shader rim = linear(25,15,289,530,0x6ef2ffff,0x24d5e9ff,0x35badaff);
    private final Shader onAir = linear(40,419,900,515,0xe10a1822,0xc6081220,0xe207101b);
    private final Shader active = linear(39,0,409,34,0xfff9fffe,0xffe5fbf6,0xffc7f4ec);
    private final Shader accent = linear(45,455,142,500,0xffa0ffdf,0xff72f3d1,0xff54e2c3);
    private final Shader controls = linear(0,455,0,502,0x33e3f3ff,0x23c6daee,0x1dabc6e6);
    private final Shader chip = linear(0,0,0,56,0xff223443,0xff131f30,0xff101927);
    private final Shader dim = new LinearGradient(0,0,680,0,0x4202050b,0x0002050b,Shader.TileMode.CLAMP);

    private final ValueAnimator reveal = ValueAnimator.ofFloat(0, 1);
    private final ValueAnimator feedback = ValueAnimator.ofFloat(1, 0);
    private final ValueAnimator hold = ValueAnimator.ofFloat(0, 1);
    private final ValueAnimator glide = new ValueAnimator();
    private VelocityTracker velocity;
    private float downX, downY, lastY, scrollOffset = -1;
    private boolean dragging;
    private float scale, xOffset, yOffset, entering = 1, pulse, holdProgress;
    private int pressed = NONE, hovered = NONE, feedbackTarget = NONE;
    private boolean holding;
    boolean guide, offline, showInfo;
    State state = State.LOADING;
    String numeric = "", notice = "";

    TvScreen(Context context, LiveDial dial, LiveDial.Health health, SurfaceView video,
             Actions actions, Runnable guideTouch) {
        super(context);
        this.dial = dial;
        this.lineup = dial.guide;
        this.health = health;
        this.actions = actions;
        this.guideTouch = guideTouch;
        config = ViewConfiguration.get(context);
        medium = font(540, "sans-serif-medium");
        strong = font(675, "sans-serif-medium");
        heavy = font(800, "sans-serif");
        marks = new StationMarks(context.getAssets(), heavy);
        backdrop = new GlassBackdrop(video, this);
        reveal.setDuration(185);
        reveal.setInterpolator(new DecelerateInterpolator(1.6f));
        reveal.addUpdateListener(a -> { entering = (float) a.getAnimatedValue(); invalidate(); });
        feedback.setDuration(145);
        feedback.setInterpolator(new DecelerateInterpolator());
        feedback.addUpdateListener(a -> { pulse = (float) a.getAnimatedValue(); invalidate(); });
        hold.setDuration(ViewConfiguration.getLongPressTimeout());
        hold.setInterpolator(null);
        hold.addUpdateListener(a -> { holdProgress = (float) a.getAnimatedValue(); invalidate(); });
        glide.setInterpolator(new DecelerateInterpolator());
        glide.addUpdateListener(a -> scrollList((float) a.getAnimatedValue()));
        glide.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (scrollOffset < 0) return; // Canceled by new input.
                scrollOffset = -1;
                describeSelection();
                invalidate();
            }
        });
        // Keep focus after touch so the first remote OK still reaches the activity.
        setFocusableInTouchMode(true);
        setClickable(true);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
    }

    private Typeface font(int weight, String fallback) {
        if (Build.VERSION.SDK_INT >= 26) {
            try {
                Typeface face = new Typeface.Builder(getContext().getAssets(), "fonts/manrope.ttf")
                        .setFontVariationSettings("'wght' " + weight).build();
                if (face != null) return face;
            } catch (RuntimeException ignored) {
                // Some vendor builds cannot interpret variable font axes.
            }
        }
        return Typeface.create(fallback, weight > 700 ? Typeface.BOLD : Typeface.NORMAL);
    }

    private static Shader linear(float x, float y, float x2, float y2, int a, int b, int d) {
        return new LinearGradient(x,y,x2,y2,new int[]{a,b,d},null,Shader.TileMode.CLAMP);
    }

    void enter() {
        endHold();
        hovered = pressed = NONE;
        feedback.cancel();
        pulse = 0;
        reveal.start();
    }

    void hint(int target) {
        feedbackTarget = target;
        feedback.start();
    }

    void startHold() {
        if (!guide || lineup.current() == null || !numeric.isEmpty()) return;
        holding = true;
        hold.start();
    }

    void endHold() {
        if (!holding) return;
        holding = false;
        hold.cancel();
        holdProgress = 0;
        invalidate();
    }

    void clearGlass() {
        stopScroll();
        backdrop.show(false);
        reveal.cancel();
        feedback.cancel();
        endHold();
        entering = 1;
        pulse = 0;
        hovered = pressed = NONE;
    }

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
            if (guide) {
                label += ch.description + (lineup.favorites.contains(ch.id) ? ". Favorite." : ".");
                label += " OK to watch. Hold OK to change favorite. Back to return to TV.";
            } else label += "Up or down changes channel. OK opens the guide.";
        }
        setContentDescription(label);
        if (isShown()) announceForAccessibility(label);
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        stopScroll();
        scale = Math.min(w / 960f, h / 540f);
        xOffset = (w - 960 * scale) / 2;
        yOffset = (h - 540 * scale) / 2;
    }

    private int target(MotionEvent event) {
        float x = (event.getX() - xOffset) / scale, y = (event.getY() - yOffset) / scale;
        return guide ? hit(x, y, lineup.index, lineup.visible.size())
                : bannerHit(x, y, showInfo || state != State.PLAYING);
    }

    @Override public boolean onHoverEvent(MotionEvent event) {
        // Only preview the pointer target. Never move focus or change channels on hover.
        int next = event.getActionMasked() == MotionEvent.ACTION_HOVER_EXIT ? NONE : target(event);
        if (next != hovered) {
            hovered = next;
            invalidate();
        }
        return super.onHoverEvent(event);
    }

    private float listOffset() {
        return scrollOffset >= 0 ? scrollOffset : first(lineup.index, lineup.visible.size()) * PITCH;
    }

    private void scrollList(float offset) {
        int count = lineup.visible.size();
        scrollOffset = clampScroll(offset, count);
        lineup.index = scrollIndex(scrollOffset, lineup.index, count);
        invalidate();
    }

    private void releaseTracker() {
        if (velocity != null) velocity.recycle();
        velocity = null;
        dragging = false;
    }

    void stopScroll() {
        releaseTracker();
        pressed = NONE;
        scrollOffset = -1;
        glide.cancel();
        invalidate();
    }

    private void settleList() {
        velocity.computeCurrentVelocity(1000, config.getScaledMaximumFlingVelocity());
        float speed = -velocity.getYVelocity();
        if (Math.abs(speed) < config.getScaledMinimumFlingVelocity()) speed = 0;
        // Project a short decelerating fling, then land on a whole row.
        float travel = Math.max(-15 * PITCH, Math.min(15 * PITCH, speed * .15f / scale));
        float end = clampScroll(scrollOffset + travel, lineup.visible.size());
        float snapped = Math.round(end / PITCH) * PITCH;
        glide.setFloatValues(scrollOffset, snapped);
        glide.setDuration(Math.abs(snapped - scrollOffset) > PITCH ? 300 : 120);
        glide.start();
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (scale <= 0) return false;
        float x = event.getX(), y = event.getY();
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                boolean listTouch = guide && inList((x - xOffset) / scale, (y - yOffset) / scale);
                boolean braking = listTouch && glide.isRunning();
                stopScroll();
                downX = x;
                downY = lastY = y;
                pressed = braking ? NONE : target(event);
                if (guide) {
                    guideTouch.run();
                    if (listTouch && lineup.visible.size() > Lineup.PAGE_SIZE) {
                        velocity = VelocityTracker.obtain();
                        velocity.addMovement(event);
                    }
                }
                return true;
            case MotionEvent.ACTION_MOVE:
            case MotionEvent.ACTION_UP:
                if (pressed == NONE && velocity == null) return true;
                float dx = Math.abs(x - downX), dy = Math.abs(y - downY);
                if (!dragging && Math.max(dx, dy) > config.getScaledTouchSlop()) {
                    pressed = NONE;
                    if (velocity != null && dy > dx) {
                        dragging = true;
                        hovered = NONE;
                    } else releaseTracker();
                    invalidate();
                }
                if (velocity != null) velocity.addMovement(event);
                if (dragging) {
                    guideTouch.run();
                    scrollList(listOffset() + (lastY - y) / scale);
                    lastY = y;
                } else if (pressed != NONE && pressed != target(event)) {
                    pressed = NONE;
                    invalidate();
                }
                if (action == MotionEvent.ACTION_UP) {
                    if (dragging) settleList();
                    releaseTracker();
                    if (pressed != NONE) return performClick();
                }
                return true;
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                stopScroll();
                return true;
            default: return true;
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        int action = pressed == NONE ? (guide ? WATCH : SHOW) : pressed;
        pressed = NONE;
        actions.activate(action);
        invalidate();
        return true;
    }

    @Override protected void onDraw(Canvas c) {
        boolean playing = state == State.PLAYING;
        backdrop.show(playing && (guide || showInfo) && getWindowVisibility() == VISIBLE);
        if (scale <= 0 || (!guide && playing && !showInfo && numeric.isEmpty() && notice.isEmpty())) return;
        c.save();
        c.translate(xOffset,yOffset);
        c.scale(scale,scale);
        if (!playing) {
            c.save();
            c.scale(960/448f,540/252f);
            art.draw(c,(dial.station().number+1)%3);
            c.restore();
            c.drawColor(0x54081422);
        }
        if (guide) {
            c.save();
            c.translate((entering - 1) * 23, 0);
            drawGuide(c);
            c.restore();
        } else if (showInfo || !playing) {
            c.save();
            c.translate(0, 14 * (1 - entering));
            drawBanner(c,dial.station());
            c.restore();
        }
        if (!numeric.isEmpty()) {
            glass(c,804,28,925,76,24,onAir);
            text(c,"CH",841,52,13,MINT,heavy,true);
            text(c,numeric,883,52,23,WHITE,heavy,true);
        }
        if (!notice.isEmpty()) drawNotice(c);
        c.restore();
    }

    private void drawNotice(Canvas c) {
        boolean saved = notice.equals("Added to favorites"), removed = notice.equals("Removed from favorites");
        float w = width(notice,16,strong) + 78;
        float cx = guide ? 685 : 480;
        float left = Math.min(cx - w/2, 926 - w);
        glass(c,left,33,left+w,83,25,onAir);
        icons.draw(c,saved || removed ? Icon.STAR : Icon.ALERT,left+27,58,20,
                saved ? GOLD : removed ? LIGHT : MINT,saved);
        text(c,notice,left+48,58,16,WHITE,strong,false);
    }

    private void glass(Canvas c, float l, float t, float r, float b, float radius, Shader fill) {
        for (int i=4; i>0; i--) {
            float d = i*1.9f;
            rect(c,l-d,t+3-d,r+d,b+3+d,radius+d,0x0c000410);
        }
        backdrop.draw(c,l,t,r,b,radius,scale,xOffset,yOffset);
        gradient(c,l,t,r,b,radius,fill);
        if (fill == panel) gradient(c,l,t,r,b,radius,light);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.85f);
        gradient(c,l+.5f,t+.5f,r-.5f,b-.5f,radius,rim);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawGuide(Canvas c) {
        gradient(c,-xOffset/scale,-yOffset/scale,680,540+yOffset/scale,0,dim);
        glass(c,LEFT,TOP,RIGHT,BOTTOM,26,panel);
        icons.brand(c,47,35,31);
        text(c,"Fader",85,50,23,WHITE,heavy,false);
        text(c,"TV",88+width("Fader",23,heavy),51,18,MINT,heavy,false);
        drawTime(c);

        int count = lineup.visible.size();
        String title = lineup.group == 0 ? "All channels" : Lineup.GROUPS[lineup.group];
        icons.draw(c,TvGlyphs.forGroup(lineup.group),60,97,22,MINT);
        float fontSize = fit(title,22,163,heavy);
        text(c,title,81,96,fontSize,WHITE,heavy,false);
        if (count > 0) {
            float x = 93 + width(title,fontSize,heavy);
            String position = (lineup.index+1) + " / " + count;
            text(c,position,x,98,fit(position,13,301-x,medium),MUTED,medium,false);
        }
        drawPager(c);

        if (count == 0) {
            icons.draw(c,Icon.STAR,226,240,46,MINT);
            boolean favorites = lineup.group == Lineup.FAVORITES;
            text(c,favorites ? "No favorites yet" : "No channels here",226,299,23,WHITE,heavy,true);
            text(c,favorites ? "Hold OK on a channel to save it." : "Use left or right to switch groups.",
                    226,333,16,MUTED,medium,true);
        } else {
            float offset = listOffset();
            int first = (int) (offset / PITCH);
            c.save();
            if (scrollOffset >= 0) c.clipRect(LEFT, LIST_TOP, RIGHT, LIST_BOTTOM);
            for (int i=first; i<count && rowY(i)-offset < LIST_BOTTOM; i++) {
                drawRow(c,lineup.visible.get(i),rowY(i)-offset,i);
            }
            c.restore();
            if (count > Lineup.PAGE_SIZE) {
                float top = LIST_TOP+6, total = PITCH*Lineup.PAGE_SIZE-15;
                float thumb = Math.max(22,total*Lineup.PAGE_SIZE/count);
                float y = top+(total-thumb)*offset/(PITCH*(count-Lineup.PAGE_SIZE));
                rect(c,415,top,417.5f,top+total,2,0x1affffff);
                rect(c,415,y,417.5f,y+thumb,2,0x8edadfe7);
            }
        }
        rect(c,46,443,406,444,0,0x26ffffff);
        footer(c,lineup.current());
    }

    private void drawTime(Canvas c) {
        if (offline) {
            text(c,"Offline",402-width("Offline",15,strong),50,15,GOLD,strong,false);
            return;
        }
        long ms = System.currentTimeMillis();
        if (clockMinute != ms / 60000) {
            clockMinute = ms / 60000;
            now.setTime(ms);
            clockText = clock.format(now);
            amPm = meridiem.format(now);
        }
        float suffix = 402-width(amPm,11.5f,heavy);
        text(c,clockText,suffix-4-width(clockText,16,strong),50,16,WHITE,strong,false);
        text(c,amPm,suffix,51,11.5f,MUTED,heavy,false);
    }

    private void drawPager(Canvas c) {
        rect(c,308,78,408,116,19,0x32ffffff);
        rect(c,309,79,407,115,18,0xc60c1522);
        rect(c,357.5f,87,358.5f,107,.5f,0x38ffffff);
        arrow(c,PREVIOUS,333,97,Icon.LEFT);
        arrow(c,NEXT,383,97,Icon.RIGHT);
    }

    private void arrow(Canvas c, int target, float x, float y, Icon icon) {
        float amount = feedback(target);
        if (amount > 0) circle(c,x,y,16,alpha(MINT,amount*.32f));
        icons.draw(c,icon,x,y,20-3*amount,amount>0 ? MINT : WHITE);
    }

    private void drawRow(Canvas c, Channel ch, float y, int position) {
        boolean selected = position == lineup.index, saved = lineup.favorites.contains(ch.id);
        boolean failed = health.unavailable(ch);
        boolean playing = ch == dial.station() && state == State.PLAYING;
        float cy = y + ROW_HEIGHT/2f;
        float bump = selected && feedbackTarget == WATCH ? pulse : 0;
        boolean pushed = pressed == position || (selected && holding);
        if (selected) {
            for (int i = 1; i <= 4; i++) {
                float d = i * 1.6f;
                rect(c,41-d,y-d,409+d,y+ROW_HEIGHT+d,15+d,0x089dffdf);
            }
            float pad = pushed ? 3 : 2*bump;
            rect(c,41+pad,y+3,409-pad,y+ROW_HEIGHT+3,15,0x32000711);
            gradient(c,41+pad,y+pad*.4f,409-pad,y+ROW_HEIGHT-pad*.4f,15,active);
            outline(c,41.5f+pad,y+.5f+pad*.4f,408.5f-pad,y+ROW_HEIGHT-.5f-pad*.4f,14.5f,0xbfffffff);
        } else if (pushed || hovered == position) {
            rect(c,41,y,409,y+ROW_HEIGHT,15,pushed ? 0x42ffffff : 0x20ffffff);
        }
        text(c,ch.digits(),64,cy,15,selected ? 0xff365057 : MUTED,strong,true);
        // A consistent dark plate gives both white and color station marks a quiet background.
        c.save();
        c.translate(86,cy-17.5f);
        gradient(c,0,0,54,35,10,chip);
        outline(c,.5f,.5f,53.5f,34.5f,9.5f,selected ? 0x33000000 : 0x27ffffff);
        marks.draw(c,ch,27,17.5f,43,26);
        c.restore();
        boolean status = playing || failed || selected;
        float end = status ? (saved ? 343 : 364) : (saved ? 362 : 394);
        Typeface face = selected ? heavy : strong;
        float fontSize = fit(ch.name,17.7f,end-152,face);
        text(c,ch.name,152,cy,fontSize,selected ? INK : WHITE,face,false);
        if (saved) icons.draw(c,Icon.STAR,status ? 354 : 383,cy,16,selected ? 0xff126551 : GOLD,true);
        if (failed) {
            icons.draw(c,Icon.ALERT,384,cy,20,selected ? INK : GOLD);
        } else if (playing) {
            icons.draw(c,Icon.SIGNAL,384,cy,19,selected ? 0xff076450 : MINT);
        } else if (selected) {
            circle(c,384,cy,12,0x17052e2f);
            icons.draw(c,Icon.PLAY,384,cy,14,0xff10423d);
        }
    }

    private void footer(Canvas c, Channel channel) {
        boolean saved = channel != null && lineup.favorites.contains(channel.id);
        boolean failed = channel != null && health.unavailable(channel);
        float mid = FOOTER + BUTTON_HEIGHT/2f;
        float inset = pressed == WATCH || holding ? 2 : hovered == WATCH ? -1 : 0;
        gradient(c,ACTION_X+inset,FOOTER+inset,ACTION_END-inset,FOOTER+BUTTON_HEIGHT-inset,21,accent);
        outline(c,ACTION_X+.5f+inset,FOOTER+.5f+inset,ACTION_END-.5f-inset,
                FOOTER+BUTTON_HEIGHT-.5f-inset,20.5f,0x90ffffff);
        okDisc(c,68,mid,INK,MINT);
        text(c,channel == null ? "TV" : failed ? "Retry" : "Watch",89,mid,15.5f,INK,heavy,false);

        if (channel != null) {
            capsule(c,SAVE_X,SAVE_END,FAVORITE);
            icons.draw(c,Icon.STAR,189,mid,21,saved ? GOLD : WHITE,saved);
            if (holding) {
                arc.set(174,mid-15,204,mid+15);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(2.3f);
                paint.setColor(MINT);
                c.drawArc(arc,-90,360*holdProgress,false,paint);
                paint.setStyle(Paint.Style.FILL);
            }
            text(c,saved ? "Unfavorite" : "Favorite",210,mid-7,14.5f,WHITE,heavy,false);
            text(c,"Hold OK",210,mid+8.5f,11.8f,MUTED,strong,false);
        }
        capsule(c,CLOSE_X,CLOSE_END,BACK);
        icons.draw(c,Icon.BACK,339,mid,19,WHITE);
        text(c,"Back",355,mid,15,WHITE,strong,false);
    }

    private void capsule(Canvas c, float l, float r, int target) {
        float amount = feedback(target), pad = amount*1.8f;
        float top = FOOTER+pad, bottom = FOOTER+BUTTON_HEIGHT-pad;
        gradient(c,l+pad,top,r-pad,bottom,21,controls);
        outline(c,l+.5f+pad,top+.5f,r-.5f-pad,bottom-.5f,20.5f,0x3affffff);
        if (amount>0) rect(c,l+pad,top,r-pad,bottom,21,alpha(MINT,.25f*amount));
    }

    private void okDisc(Canvas c, float x, float y, int bg, int fg) {
        circle(c,x,y,13,bg);
        text(c,"OK",x,y,11.3f,fg,heavy,true);
    }

    private void drawBanner(Canvas c, Channel ch) {
        glass(c,38,414,922,507,26,onAir);
        rect(c,55,430,139,491,16,0x92080e1a);
        outline(c,55.5f,430.5f,138.5f,490.5f,16,0x2fffffff);
        marks.draw(c,ch,97,460.5f,68,46);
        boolean live = !offline && state == State.PLAYING;
        String status = offline ? "Check Wi-Fi" : state == State.FAILED ? "Unavailable"
                : state == State.RETRYING ? "Reconnecting…" : live ? "Live" : "Tuning in…";
        int accentColor = offline || state == State.FAILED ? GOLD : MINT;
        circle(c,166,443,4,accentColor);
        text(c,status,178,443,14,accentColor,heavy,false);
        float next = 194 + width(status,14,heavy);
        rect(c,next,436,next+1,450,0,0x4fffffff);
        text(c,"CH " + ch.digits() + "   ·   " + ch.group,next+15,443,14,LIGHT,strong,false);
        text(c,ch.name,161,474,fit(ch.name,26,461,heavy),WHITE,heavy,false);

        rect(c,650,440,752,481,21,0x25ffffff);
        outline(c,650.5f,440.5f,751.5f,480.5f,20.5f,0x38ffffff);
        rect(c,700.5f,449,701.5f,472,.5f,0x38ffffff);
        arrow(c,CHANNEL_DOWN,676,460.5f,Icon.DOWN);
        arrow(c,CHANNEL_UP,726,460.5f,Icon.UP);
        rect(c,764,440,900,481,21,pressed==SHOW ? WHITE : MINT);
        okDisc(c,790,460.5f,INK,MINT);
        text(c,"Guide",813,460.5f,16,INK,heavy,false);
    }

    private float feedback(int target) {
        if (pressed == target) return 1;
        return Math.max(hovered == target ? .48f : 0, feedbackTarget == target ? pulse : 0);
    }

    private static int alpha(int color, float amount) {
        return (color & 0xffffff) | (Math.round(255*amount) << 24);
    }

    private void gradient(Canvas c,float l,float t,float r,float b,float radius,Shader shader) {
        paint.setColor(0xffffffff);
        paint.setShader(shader);
        c.drawRoundRect(l,t,r,b,radius,radius,paint);
        paint.setShader(null);
    }

    private void outline(Canvas c,float l,float t,float r,float b,float radius,int color) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(.95f);
        rect(c,l,t,r,b,radius,color);
        paint.setStyle(Paint.Style.FILL);
    }

    private void rect(Canvas c,float l,float t,float r,float b,float radius,int color) {
        paint.setColor(color);
        c.drawRoundRect(l,t,r,b,radius,radius,paint);
    }

    private void circle(Canvas c,float x,float y,float radius,int color) {
        paint.setColor(color);
        c.drawCircle(x,y,radius,paint);
    }

    private float fit(String value,float maxSize,float room,Typeface face) {
        return maxSize * Math.min(1, room / width(value,maxSize,face));
    }

    private float width(String value,float size,Typeface face) {
        paint.setTypeface(face);
        paint.setTextSize(size);
        return paint.measureText(value);
    }

    // Center each line optically on the cap height, independent of Android font metrics.
    private void text(Canvas c,String value,float x,float y,float size,int color,Typeface face,boolean center) {
        paint.setColor(color);
        paint.setTypeface(face);
        paint.setTextSize(size);
        paint.setTextAlign(center ? Paint.Align.CENTER : Paint.Align.LEFT);
        c.drawText(value,x,y+size*.35f,paint);
    }
}
