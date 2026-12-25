package ph.fader.tv;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;

/** Original vector intermission card. Drawn only while no TV picture is present. */
final class BayArt {
    private final Paint ink = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF frame = new RectF(0, 0, 448, 252);
    private final LinearGradient[] skies = {
        sky(0xff284195, 0xffad709e, 0xffff9879, 0xffffd19a),
        sky(0xff084875, 0xff1c92a9, 0xff6bc8c1, 0xffffda97),
        sky(0xff312962, 0xff915ba3, 0xffee7a98, 0xffffc789)
    };
    private final LinearGradient sea = new LinearGradient(0, 152, 0, 252,
            new int[]{0xffd9887b, 0xff805c8c, 0xff304b77, 0xff102c48},
            new float[]{0, .25f, .67f, 1}, Shader.TileMode.CLAMP);
    private final RadialGradient glow = new RadialGradient(296, 111, 114,
            0x73ffcc80, 0x00ffb867, Shader.TileMode.CLAMP);
    private final LinearGradient shade = new LinearGradient(0, 171, 0, 252,
            0x0003101d, 0xb3071220, Shader.TileMode.CLAMP);

    private static LinearGradient sky(int a, int b, int c, int d) {
        return new LinearGradient(0, 0, 0, 154, new int[]{a,b,c,d},
                new float[]{0,.48f,.79f,1}, Shader.TileMode.CLAMP);
    }

    void draw(Canvas canvas, int variation) {
        ink.setShader(skies[variation % skies.length]);
        canvas.drawRect(frame, ink);
        ink.setShader(glow);
        canvas.drawRect(frame, ink);
        ink.setShader(null);
        ink.setColor(0xffffe9b7);
        canvas.drawCircle(296, 111, 34, ink);

        // Long thin clouds and distant birds.
        ink.setColor(0x48ffdbc0);
        cloud(canvas, 60, 62, 106);
        cloud(canvas, 17, 70, 81);
        cloud(canvas, 318, 92, 79);
        cloud(canvas, 263, 101, 103);
        cloud(canvas, 178, 42, 60);
        ink.setColor(0xff353258);
        bird(canvas, 162, 69, 7);
        bird(canvas, 180, 58, 5);
        bird(canvas, 189, 73, 4);

        shape(canvas, 0xffa56783, 0,126, 38,107, 70,109, 92,100, 115,104, 141,119,
                159,116, 194,139, 218,127, 248,132, 264,144, 300,137, 335,118,
                352,120, 399,100, 448,108, 448,160, 0,160);
        shape(canvas, 0xff654d7a, 0,89, 21,84, 44,95, 84,110, 117,109, 145,127,
                162,128, 182,143, 220,145, 253,155, 0,158);
        shape(canvas, 0xff604771, 274,155, 302,145, 321,144, 338,136, 352,122,
                369,119, 411,95, 448,90, 448,157);
        ink.setShader(sea);
        canvas.drawRect(0,152,448,252,ink);
        ink.setShader(null);
        for (int i=0; i<50; i++) {
            float y = 153 + i * 1.75f;
            float w = (i * 19 % 44 + 4) * (1 - i * .012f);
            float x = 296 - w/2 + (i * 29 % 19 - 9);
            ink.setColor(0x92ffcf99);
            canvas.drawRect(x,y,x+w,y+.9f,ink);
            ink.setColor(0x38fdb698);
            x = i * 73 % 438;
            canvas.drawRect(x,y+1,x+w,y+1.8f,ink);
        }
        shape(canvas, 0xff29365b, 0,109, 41,115, 53,124, 87,127, 117,144,
                161,152, 187,160, 0,162);
        shape(canvas, 0xff1b304f, 311,162, 334,155, 356,154, 376,141, 391,130,
                419,124, 448,105, 448,165);
        // A paraw silhouetted against the sun's reflection.
        shape(canvas, 0xff102638, 271,188, 310,188, 304,192, 277,192);
        shape(canvas, 0xff19324b, 290,185, 290,151, 275,185);
        shape(canvas, 0xffefbf91, 292,185, 292,155, 305,185);
        ink.setColor(0xff0c2034);
        canvas.drawRect(290,150,291,190,ink);
        shape(canvas, 0xff0d2339, 0,174, 21,177, 53,198, 85,203, 104,211,
                141,221, 182,252, 0,252);
        shape(canvas, 0xff0c2030, 312,252, 354,224, 370,221, 402,203, 448,190, 448,252);
        palm(canvas, 397, 91, 1.03f, -1);
        palm(canvas, 429, 125, .69f, 1);
        palm(canvas, 31, 120, .58f, 1);
        ink.setShader(shade);
        canvas.drawRect(frame, ink);
        ink.setShader(null);
    }

    private void shape(Canvas c, int color, float... points) {
        path.rewind();
        path.moveTo(points[0],points[1]);
        for (int i=2;i<points.length;i+=2) path.lineTo(points[i],points[i+1]);
        path.close();
        ink.setColor(color);
        c.drawPath(path, ink);
    }

    private void cloud(Canvas c, float x, float y, float width) {
        path.rewind();
        path.moveTo(x,y);
        path.quadTo(x+width*.3f,y-2,x+width*.45f,y-2);
        path.quadTo(x+width*.58f,y-7,x+width*.7f,y-2);
        path.lineTo(x+width,y);
        c.drawPath(path,ink);
    }

    private void bird(Canvas c, float x, float y, float r) {
        path.rewind();
        path.moveTo(x-r,y);
        path.quadTo(x-r/3,y-1,x,y+2);
        path.quadTo(x+r/2,y-2,x+r,y-1);
        path.quadTo(x+r/2,y,x,y+4);
        c.drawPath(path,ink);
    }

    private void palm(Canvas c, float x, float y, float scale, int direction) {
        c.save();
        c.translate(x,y);
        c.scale(scale*direction,scale);
        ink.setColor(0xff0b2030);
        path.rewind();
        path.moveTo(-24,132);
        path.quadTo(0,68,-2,0);
        path.lineTo(1,0);
        path.quadTo(5,68,-16,132);
        c.drawPath(path,ink);
        for (int i=0;i<9;i++) {
            c.save();
            if (i>=5) c.scale(-1,1);
            c.rotate(-71+(i%5)*29+(i>=5?11:0));
            float len = 44+(i*13%21);
            path.rewind();
            path.moveTo(0,0);
            path.quadTo(len*.55f,-26,len,7);
            for (int k=10;k>=1;k--) {
                float t=k/11f;
                float a=len*t;
                float b=7*t*t-19*t*(1-t);
                path.lineTo(a,b);
                path.lineTo(a-5,b-5);
                path.lineTo(a-2,b+1);
            }
            c.drawPath(path,ink);
            c.restore();
        }
        c.restore();
    }
}
