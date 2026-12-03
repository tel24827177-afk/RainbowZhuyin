package tw.rainbow.zhuyin;
import android.Manifest;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.provider.Settings;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;

public class SettingsActivity extends Activity {
    SharedPreferences p;
    @Override public void onCreate(Bundle b) { super.onCreate(b); p=getSharedPreferences("style",0);
        ScrollView scroll=new ScrollView(this); LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setPadding(24,24,24,24); scroll.addView(l); setContentView(scroll);
        TextView title=new TextView(this); title.setText("七彩注音輸入法 V1.0 TEST03\n獨立鍵盤原型・繁體中文"); title.setTextSize(24); l.addView(title);
        button(l,"1. 啟用七彩注音輸入法",()->startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button(l,"2. 切換目前輸入法",()->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        toggle(l,"整體七彩外框","outer",true); toggle(l,"個別按鍵七彩外框","keys",true); toggle(l,"按鍵音效","sound",false);
        seek(l,"線條寬度","width",1,7,2); seek(l,"流動速度（0 為靜止）","speed",0,10,4); seek(l,"亮度","brightness",30,100,100); seek(l,"按鍵高度","height",75,125,100);
        toggle(l,"七彩手寫筆跡","inkRainbow",true); seek(l,"手寫筆跡粗細","inkWidth",2,12,5); seek(l,"手寫固定色相","inkHue",0,359,180);
        TextView intl=new TextView(this);intl.setText("國際鍵盤：點地球切換 12 種語言。變音鍵提供額外字元；日韓尚未整合完整組字／轉換引擎。Google 翻譯：在鍵盤按翻譯，選原文與譯文語言，輸入草稿、翻譯、確認後插入。首次下載模型需網路，中文模型不區分繁簡。草稿不保存，不讀取聊天紀錄或剪貼簿。\n翻譯技術由 Google 提供。");l.addView(intl);
        TextView info=new TextView(this); info.setText("語音：只在主動按麥克風時啟動 Google 語音服務（若已安裝且可用）。語音可能由該服務傳送至雲端。手寫：Google 台灣中文模型需先主動下載，完成後筆跡在裝置上辨識；百度手寫及語音 SDK 尚未接入，需另確認授權及憑證。此原型只有少量內建注音候選字，未接 Rime 完整詞庫。請勿用於正式輸入或輸入敏感資料測試。"); l.addView(info);
        button(l,"授予語音麥克風權限（選用）",()->requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1));
        EditText e=new EditText(this); e.setHint("空白測試欄：試打你好 ABC 123"); l.addView(e);
    }
    void button(LinearLayout l,String label,Runnable r){Button b=new Button(this);b.setText(label);b.setOnClickListener(v->r.run());l.addView(b);}
    void toggle(LinearLayout l,String label,String key,boolean def){Switch s=new Switch(this);s.setText(label);s.setChecked(p.getBoolean(key,def));s.setOnCheckedChangeListener((v,c)->p.edit().putBoolean(key,c).apply());l.addView(s);}
    void seek(LinearLayout l,String label,String key,int min,int max,int def){TextView t=new TextView(this); int a=p.getInt(key,def);t.setText(label+"："+a);l.addView(t);SeekBar s=new SeekBar(this);s.setMax(max-min);s.setProgress(a-min);l.addView(s);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){} public void onProgressChanged(SeekBar b,int i,boolean u){t.setText(label+"："+(i+min));if(u)p.edit().putInt(key,i+min).apply();}});}
}
