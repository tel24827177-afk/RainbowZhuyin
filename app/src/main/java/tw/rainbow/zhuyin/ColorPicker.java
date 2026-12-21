package tw.rainbow.zhuyin;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.function.IntConsumer;

final class ColorPicker {
    private final SeekBar[] bars = new SeekBar[3];
    private final TextView[] labels = new TextView[3];
    private final EditText hex;
    private final TextView preview;
    private final AlertDialog dialog;
    private boolean syncing;
    private int selected;

    ColorPicker(Context context, String title, int original, int defaultColor, IntConsumer save) {
        int unit = Math.round(4 * context.getResources().getDisplayMetrics().density);
        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(unit*4,unit,unit*4,unit);
        ScrollView scroll = new ScrollView(context);
        scroll.addView(panel);
        preview = new TextView(context);
        preview.setGravity(Gravity.CENTER);
        preview.setTextSize(18);
        panel.addView(preview,-1,unit*12);
        for(int row=0;row<6;row++){
            LinearLayout line = new LinearLayout(context);
            panel.addView(line);
            for(int col=0;col<6;col++){
                int color = row==5 ? Color.rgb(col*51,col*51,col*51)
                        : Color.HSVToColor(new float[]{col*60+(row%2)*30,
                            row<2 ? .45f : 1f, row==4 ? .62f : 1f});
                View tile = new View(context);
                tile.setContentDescription(code(color));
                tile.setBackgroundColor(color);
                tile.setOnClickListener(v->update(color,true));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,unit*10,1);
                lp.setMargins(unit/2,unit/2,unit/2,unit/2);
                line.addView(tile,lp);
            }
        }
        hex = new EditText(context);
        hex.setHint("#RRGGBB");
        hex.setSingleLine();
        panel.addView(hex);
        hex.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable value){
                if(syncing)return;
                String input=value.toString().trim();
                if(input.matches("#?[0-9a-fA-F]{6}")){
                    update(Color.parseColor(input.startsWith("#")?input:"#"+input),false);
                }else{
                    hex.setError("請輸入六位色碼，例如 #00EAFF");
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                }
            }
        });
        for(int i=0;i<3;i++){
            LinearLayout line = new LinearLayout(context);
            line.setGravity(Gravity.CENTER_VERTICAL);
            labels[i]=new TextView(context);
            line.addView(labels[i],unit*16,-2);
            bars[i]=new SeekBar(context);
            bars[i].setMax(255);
            bars[i].setContentDescription("RGB".substring(i,i+1));
            line.addView(bars[i],new LinearLayout.LayoutParams(0,unit*12,1));
            panel.addView(line);
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
                public void onStartTrackingTouch(SeekBar bar){}
                public void onStopTrackingTouch(SeekBar bar){}
                public void onProgressChanged(SeekBar bar,int progress,boolean user){
                    if(user&&!syncing)update(Color.rgb(bars[0].getProgress(),
                            bars[1].getProgress(),bars[2].getProgress()),true);
                }
            });
        }
        LinearLayout reset = new LinearLayout(context);
        panel.addView(reset);
        Button restore = new Button(context);
        restore.setText("還原原色");
        restore.setOnClickListener(v->update(original,true));
        reset.addView(restore);
        Button defaults = new Button(context);
        defaults.setText("恢復預設色");
        defaults.setOnClickListener(v->update(defaultColor,true));
        reset.addView(defaults);
        dialog = new AlertDialog.Builder(context).setTitle(title).setView(scroll)
                .setNegativeButton("取消",null)
                .setPositiveButton("儲存",(d,w)->save.accept(selected)).show();
        update(original,true);
    }

    static String code(int color){return String.format("#%06X",color&0xffffff);}

    private void update(int color,boolean writeHex){
        syncing=true;
        selected=color;
        preview.setBackgroundColor(color);
        preview.setTextColor(Color.luminance(color)>.18 ? Color.BLACK : Color.WHITE);
        preview.setText(code(color));
        for(int i=0;i<3;i++){
            int value=(color>>(16-i*8))&255;
            bars[i].setProgress(value);
            labels[i].setText("RGB".charAt(i)+"  "+value);
        }
        if(writeHex)hex.setText(code(color));
        hex.setError(null);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
        syncing=false;
    }
}
