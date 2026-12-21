package tw.rainbow.zhuyin;

import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;

final class KeyFont {
    static final int[] DEFAULTS = {0xff00eaff, 0xffff64c8, 0xffffed67};
    static final String[] MODES = {"沿用主題", "七彩流動", "三色流動", "固定單色（第一色）", "固定三色漸層"};
    static final int[] RAINBOW = {0xffff425a,0xffff9429,0xffffed45,0xff46ff93,
            0xff38ebff,0xff668aff,0xffd16aff};
    static final String[] DIRECTIONS = {"向右","向左","向下","向上","順時針旋轉","逆時針旋轉"};
    final int mode, direction, speed, alpha, weight;
    final int[] colors;
    final Matrix matrix = new Matrix();
    final Shader shader, sweep;
    final int[] stops;

    static int inkDefault(SharedPreferences p,int i){
        if(i==0&&!p.getBoolean("inkRainbow",true))
            return Color.HSVToColor(new float[]{p.getInt("inkHue",180),.85f,1f});
        return DEFAULTS[i];
    }

    KeyFont(SharedPreferences p) { this(p,"font",ThemeStore.rainbowText(p,null)?1:0); }
    KeyFont(SharedPreferences p,String prefix,int defaultMode) {
        mode = p.getInt(prefix+"Mode", defaultMode);
        direction = p.getInt(prefix+"Direction", 0);
        speed = p.getInt(prefix+"Speed", 4);
        alpha = p.getInt(prefix+"Opacity", 100)*255/100;
        weight = p.getInt("fontWeight", 400);
        colors = DEFAULTS.clone();
        for (int i=0; i<3; i++) colors[i] = p.getInt(prefix+"Color"+i, prefix.equals("ink")?inkDefault(p,i):colors[i]);
        if (mode==1) {
            stops = new int[RAINBOW.length+1];
            for(int i=0;i<RAINBOW.length;i++)
                stops[i]=p.getInt(prefix+"Rainbow"+i,RAINBOW[i]);
            stops[RAINBOW.length]=stops[0];
        } else {
            stops = mode==2 ? new int[]{colors[0],colors[1],colors[2],colors[0]} : colors;
        }
        sweep = new SweepGradient(0,0,mode==4 ?
                new int[]{colors[0],colors[1],colors[2],colors[0]} : stops,null);
        shader = new LinearGradient(0,0,1,0,stops,null,
                mode==4 ? Shader.TileMode.CLAMP : Shader.TileMode.REPEAT);
    }

    boolean moving() { return (mode==1 || mode==2) && speed>0; }

    void prepare(Paint paint) {
        if (android.os.Build.VERSION.SDK_INT>=28)
            paint.setTypeface(Typeface.create(Typeface.DEFAULT, weight, false));
        else paint.setFakeBoldText(weight>=600);
    }

    void apply(Paint paint,float cx,float cy,float width,float height) {
        apply(paint,cx,cy,width,height,direction);
    }

    void apply(Paint paint,float cx,float cy,float width,float height,int dir) {
        paint.setShader(null);
        float phase = moving() ? (SystemClock.uptimeMillis()*speed%12000)/12000f : 0;
        if (mode==3) paint.setColor(colors[0]);
        else if (mode!=0 && dir>=4) {
            matrix.setRotate((dir==4?360:-360)*phase);
            matrix.postTranslate(cx,cy);
            sweep.setLocalMatrix(matrix);
            paint.setShader(sweep);
        } else if (mode!=0) {
            boolean vertical = dir>=2;
            float sign = dir%2==0 ? 1 : -1;
            float span = Math.max(1, vertical ? height : width);
            if(mode==1) span *= .82f;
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
