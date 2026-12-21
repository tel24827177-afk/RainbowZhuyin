package tw.rainbow.zhuyin;

import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;

final class KeyFont {
    static final int[] DEFAULTS = {0xff00eaff, 0xffff64c8, 0xffffed67};
    static final String[] MODES = {"沿用主題", "七彩流動", "三色流動", "固定單色（第一色）", "固定三色漸層"};
    static final String[] DIRECTIONS = {"向右", "向左", "向下", "向上"};
    static final String[] BORDER_DIRECTIONS = {"向右","向左","向下","向上","順時針旋轉","逆時針旋轉"};
    final int mode, direction, speed, alpha, weight;
    final int[] colors;
    final Matrix matrix = new Matrix();
    final Shader shader;
    final int[] stops;

    KeyFont(SharedPreferences p) { this(p,"font",0); }
    KeyFont(SharedPreferences p,String prefix,int defaultMode) {
        mode = p.getInt(prefix+"Mode", defaultMode);
        direction = p.getInt(prefix+"Direction", 0);
        speed = p.getInt(prefix+"Speed", 4);
        alpha = p.getInt(prefix+"Opacity", 100)*255/100;
        weight = p.getInt("fontWeight", 400);
        colors = DEFAULTS.clone();
        for (int i=0; i<3; i++) colors[i] = p.getInt(prefix+"Color"+i, colors[i]);
        stops = mode==1 ? new int[]{0xffff425a,0xffff9429,0xffffed45,0xff46ff93,
                0xff38ebff,0xff668aff,0xffd16aff,0xffff425a}
                : mode==2 ? new int[]{colors[0],colors[1],colors[2],colors[0]} : colors;
        shader = new LinearGradient(0,0,1,0,stops,null,
                mode==4 ? Shader.TileMode.CLAMP : Shader.TileMode.REPEAT);
    }

    boolean moving() { return (mode==1 || mode==2) && speed>0; }

    void prepare(Paint paint) {
        if (android.os.Build.VERSION.SDK_INT>=28)
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        else paint.setFakeBoldText(weight>=600);
    }

    void applyBorder(Paint paint,float cx,float cy,float width,float height,int dir) {
        if(dir<4 || mode==0 || mode==3){apply(paint,cx,cy,width,height);return;}
        int[] ring=mode==4?new int[]{colors[0],colors[1],colors[2],colors[0]}:stops;
        SweepGradient sweep=new SweepGradient(cx,cy,ring,null);
        float phase=moving()?(SystemClock.uptimeMillis()*speed%12000)/12000f:0;
        matrix.setRotate((dir==4?1:-1)*phase*360,cx,cy);sweep.setLocalMatrix(matrix);paint.setShader(sweep);paint.setAlpha(alpha);
    }
    void apply(Paint paint, float cx, float cy, float width, float height) {
        if (mode==3) paint.setColor(colors[0]);
        else if (mode!=0) {
            boolean vertical = direction>=2;
            float sign = direction%2==0 ? 1 : -1;
            float span = Math.max(1, vertical ? height : width);
            float phase = moving() ? (SystemClock.uptimeMillis()*speed%12000)/12000f : 0;
            float shift = sign*span*(phase-.5f);
            matrix.setScale(sign*span,1);
            if (vertical) matrix.postRotate(90);
            matrix.postTranslate(cx+(vertical?0:shift),cy+(vertical?shift:0));
            shader.setLocalMatrix(matrix);
            paint.setShader(shader);
        }
        paint.setAlpha(alpha);
    }
}
