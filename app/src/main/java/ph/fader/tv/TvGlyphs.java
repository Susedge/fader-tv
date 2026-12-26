package ph.fader.tv;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

/** Stroke-based TV controls. All icons use the same 24-unit grid and rounded ends. */
final class TvGlyphs {
    enum Icon { LEFT, RIGHT, UP, DOWN, BACK, STAR, PLAY, CHECK, ALERT, SIGNAL,
        ALL, LOCAL, NEWS, MOVIES, SPORTS, SHOWS, CARTOONS, NATURE }
    private static final Icon[] GROUP_ICON = {
            Icon.ALL, Icon.LOCAL, Icon.NEWS, Icon.MOVIES, Icon.SPORTS,
            Icon.SHOWS, Icon.CARTOONS, Icon.NATURE, Icon.STAR
    };

    private final Path path = new Path();
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Shader logo = new LinearGradient(0,0,31,29,0xffa1ffdf,0xff31ddcd,Shader.TileMode.CLAMP);

    TvGlyphs() {
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeJoin(Paint.Join.ROUND);
    }

    static Icon forGroup(int group) { return GROUP_ICON[group]; }

    void brand(Canvas c, float left, float top, float size) {
        c.save();
        c.translate(left,top);
        c.scale(size/34f,size/34f);
        ink.setStyle(Paint.Style.FILL);
        ink.setColor(0xffffffff);
        ink.setShader(logo);
        // A tapered set of faders with a forward cut, also used on the TV launcher.
        path.rewind();
        path.moveTo(1,8); path.quadTo(1,5,4,5); path.lineTo(11,5);
        path.lineTo(6,28); path.quadTo(5.5f,30,3.5f,30);
        path.quadTo(1,30,1,27.5f); path.close();
        path.moveTo(14,5); path.lineTo(21,5); path.lineTo(16.5f,25);
        path.quadTo(16,27,14,27); path.lineTo(9,27); path.close();
        path.moveTo(24,5); path.lineTo(33,13);
        path.quadTo(35,15,32.5f,16.8f); path.lineTo(19.8f,24); path.close();
        c.drawPath(path,ink);
        ink.setShader(null);
        c.restore();
    }

    void draw(Canvas c, Icon icon, float cx, float cy, float size, int color) {
        draw(c,icon,cx,cy,size,color,false);
    }

    void draw(Canvas c, Icon icon, float cx, float cy, float size, int color, boolean solid) {
        c.save();
        c.translate(cx,cy);
        c.scale(size/24f,size/24f);
        c.translate(-12,-12);
        ink.setColor(color);
        ink.setStyle(Paint.Style.STROKE);
        ink.setStrokeWidth(2.1f);
        path.rewind();
        switch (icon) {
            case LEFT: case RIGHT: case UP: case DOWN:
                if (icon == Icon.LEFT) c.rotate(180,12,12);
                if (icon == Icon.UP) c.rotate(-90,12,12);
                if (icon == Icon.DOWN) c.rotate(90,12,12);
                ink.setStrokeWidth(2.7f);
                path.moveTo(9,5); path.lineTo(16,12); path.lineTo(9,19);
                break;
            case BACK:
                ink.setStrokeWidth(2.35f);
                path.moveTo(9,4); path.lineTo(3,10); path.lineTo(9,16);
                path.moveTo(4,10); path.lineTo(15,10);
                path.cubicTo(19,10,21,12,21,15);
                path.cubicTo(21,18,19,20,15,20); path.lineTo(12,20);
                break;
            case STAR:
                if (solid) ink.setStyle(Paint.Style.FILL_AND_STROKE);
                ink.setStrokeWidth(solid ? 1.25f : 1.9f);
                path.moveTo(12,2); path.lineTo(15.2f,8.3f); path.lineTo(22,9.3f);
                path.lineTo(17,14.1f); path.lineTo(18.25f,21.1f); path.lineTo(12,17.8f);
                path.lineTo(5.75f,21.1f); path.lineTo(7,14.1f); path.lineTo(2,9.3f);
                path.lineTo(8.8f,8.3f); path.close();
                break;
            case PLAY:
                ink.setStyle(Paint.Style.FILL);
                path.moveTo(6,5); path.quadTo(6,2,8.4f,3.6f); path.lineTo(20,10.5f);
                path.quadTo(22.5f,12,20,13.5f); path.lineTo(8.4f,20.4f);
                path.quadTo(6,22,6,19); path.close();
                break;
            case CHECK:
                ink.setStrokeWidth(2.6f);
                path.moveTo(3,13); path.lineTo(9,18); path.lineTo(21,6);
                break;
            case ALERT:
                c.drawCircle(12,12,9.5f,ink);
                c.drawLine(12,7,12,12.5f,ink); c.drawPoint(12,16.5f,ink);
                break;
            case SIGNAL:
                ink.setStrokeWidth(3);
                c.drawLine(3,10,3,14,ink); c.drawLine(9,3,9,21,ink);
                c.drawLine(15,6,15,18,ink); c.drawLine(21,9,21,15,ink);
                break;
            case ALL:
                ink.setStrokeWidth(1.8f);
                for (int x=3;x<22;x+=11) for (int y=3;y<22;y+=11) {
                    c.drawRoundRect(x,y,x+7,y+7,1.8f,1.8f,ink);
                }
                break;
            case LOCAL:
                c.drawCircle(12,10,3,ink);
                path.moveTo(12,22); path.cubicTo(9,19,4,15,4,10);
                path.cubicTo(4,-.5f,20,-.5f,20,10); path.cubicTo(20,15,15,19,12,22);
                break;
            case NEWS:
                c.drawCircle(12,12,9.8f,ink);
                rect.set(8,2.2f,16,21.8f); c.drawOval(rect,ink);
                c.drawLine(2.5f,12,21.5f,12,ink);
                break;
            case MOVIES:
                c.drawRoundRect(2,4,22,20,3,3,ink);
                c.drawLine(7,4,7,20,ink); c.drawLine(17,4,17,20,ink);
                for (int y=9;y<=15;y+=6) {
                    c.drawLine(2,y,7,y,ink); c.drawLine(17,y,22,y,ink);
                }
                break;
            case SPORTS:
                c.drawCircle(12,12,9.8f,ink);
                c.rotate(32,12,12); c.drawLine(12,2.2f,12,21.8f,ink);
                c.drawLine(2.2f,12,21.8f,12,ink);
                path.moveTo(5,5); path.quadTo(12,12,5,19);
                path.moveTo(19,5); path.quadTo(12,12,19,19);
                break;
            case SHOWS:
                c.drawRoundRect(2,4,22,17,3,3,ink);
                c.drawLine(8,21,16,21,ink);
                path.moveTo(10,8); path.lineTo(14,10.5f); path.lineTo(10,13); path.close();
                break;
            case CARTOONS:
                c.drawCircle(12,12,9.8f,ink); c.drawPoint(9,9,ink); c.drawPoint(15,9,ink);
                path.moveTo(7.5f,14); path.quadTo(12,20,16.5f,14);
                break;
            case NATURE:
                path.moveTo(2,19); path.lineTo(10,5); path.lineTo(18,19); path.close();
                path.moveTo(13,10); path.lineTo(16.5f,8); path.lineTo(22,19); path.lineTo(17,19);
                path.moveTo(7,11); path.lineTo(10,13); path.lineTo(13,11);
                break;
        }
        if (!path.isEmpty()) c.drawPath(path,ink);
        c.restore();
    }
}
