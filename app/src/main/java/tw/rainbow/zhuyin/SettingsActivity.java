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
    Switch rainbowTextSwitch,fixedTextSwitch,backgroundSwitch,borderSwitch;
    boolean syncingColors=false;
    boolean innerTheme(){return getResources().getConfiguration().screenWidthDp>=600;}
    ThemeStore.Style currentStyle(){return ThemeStore.active(p,innerTheme());}
    void changeStyle(java.util.function.Consumer<ThemeStore.Style> action){ThemeStore.Style s=currentStyle();if(s!=null){action.accept(s);ThemeStore.saveActive(p,innerTheme(),s);}}
    void syncColorSwitches(){syncingColors=true;ThemeStore.Style s=currentStyle();if(rainbowTextSwitch!=null)rainbowTextSwitch.setChecked(ThemeStore.rainbowText(p,s));if(fixedTextSwitch!=null)fixedTextSwitch.setChecked(ThemeStore.fixedText(p,s));if(backgroundSwitch!=null)backgroundSwitch.setChecked(s==null?p.getBoolean("overrideBackground",false):s.solidBackground);if(borderSwitch!=null)borderSwitch.setChecked(s==null?p.getBoolean("rainbowBorder",true):s.rainbowBorder);syncingColors=false;}
    TextView translationUpdateState;
    final android.os.Handler translationStatusHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable translationStatusRefresh=new Runnable(){public void run(){
        if(translationUpdateState!=null)translationUpdateState.setText(TranslationUpdateJob.describe(SettingsActivity.this));
        translationStatusHandler.postDelayed(this,1500);
    }};
    @Override protected void onResume(){super.onResume();TranslationUpdateJob.ensurePeriodic(this);translationStatusHandler.removeCallbacks(translationStatusRefresh);translationStatusHandler.post(translationStatusRefresh);syncColorSwitches();}
    @Override protected void onPause(){translationStatusHandler.removeCallbacks(translationStatusRefresh);super.onPause();}
    void translationUpdates(LinearLayout l){
        TextView heading=new TextView(this);heading.setText("Google 翻譯語言模型更新");heading.setTextSize(20);l.addView(heading);
        TextView description=new TextView(this);description.setText("翻譯 SDK：17.0.3。只檢查已下載的語言模型；有新版時由 Google ML Kit 嘗試下載，不會預先刪除模型。每7天排程一次，實際時間由 Android 決定。SDK 更新仍須安裝新版 APK。");l.addView(description);
        Switch automatic=new Switch(this);automatic.setText("每7天自動檢查及更新語言模型");automatic.setChecked(p.getBoolean("translationAutoUpdate",false));l.addView(automatic);
        Switch wifi=new Switch(this);wifi.setText("僅使用 Wi-Fi 更新");wifi.setChecked(p.getBoolean("translationUpdateWifi",true));l.addView(wifi);
        translationUpdateState=new TextView(this);translationUpdateState.setText(TranslationUpdateJob.describe(this));l.addView(translationUpdateState);
        automatic.setOnCheckedChangeListener((v,enabled)->{p.edit().putBoolean("translationAutoUpdate",enabled).apply();TranslationUpdateJob.configurePeriodic(this);translationUpdateState.setText(TranslationUpdateJob.describe(this));});
        wifi.setOnCheckedChangeListener((v,enabled)->{p.edit().putBoolean("translationUpdateWifi",enabled).apply();TranslationUpdateJob.configurePeriodic(this);TranslationUpdateJob.cancelManual(this);translationUpdateState.setText(TranslationUpdateJob.describe(this));});
        button(l,"管理各國翻譯語言模型",()->startActivity(new Intent(this,TranslationModelsActivity.class)));
        button(l,"立即檢查／更新已下載語言",()->{
            if(!p.getBoolean("translationUpdateWifi",true)){
                new android.app.AlertDialog.Builder(this).setTitle("更新翻譯模型").setMessage("可能使用行動數據。是否開始檢查及下載新版模型？").setNegativeButton("取消",null).setPositiveButton("開始",(d,w)->TranslationUpdateJob.requestManual(this)).show();
            }else TranslationUpdateJob.requestManual(this);
            translationUpdateState.setText(TranslationUpdateJob.describe(this));
        });
    }
    final java.util.concurrent.atomic.AtomicBoolean cancelQwenDownload=new java.util.concurrent.atomic.AtomicBoolean(false);
    @Override protected void onDestroy(){cancelQwenDownload.set(true);super.onDestroy();}
    @Override public void onCreate(Bundle b) { super.onCreate(b); p=getSharedPreferences("style",0);
        ScrollView scroll=new ScrollView(this); LinearLayout l=new LinearLayout(this); l.setOrientation(1); l.setPadding(24,24,24,24); scroll.addView(l); setContentView(scroll);
        TextView title=new TextView(this); title.setText("Fold8 Ultr七彩高級注音鍵盤 "+versionLabel()+"\n獨立鍵盤原型・繁體中文"); title.setTextSize(24); l.addView(title);
        button(l,"1. 啟用七彩注音輸入法",()->startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        button(l,"2. 切換目前輸入法",()->((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker());
        toggle(l,"智慧省電（鍵盤隱藏／熄屏優化）","smartPower",true);
        TextView powerNote=new TextView(this);powerNote.setText("獨立於手機省電模式。隱藏鍵盤或熄屏時停止不必要的七彩動畫與 GIF 播放；固定配色不持續重繪，GIF 僅播放可見圖片。離開鍵盤時提前釋放閒置 AI 語音模型記憶體，不刪除模型；亮屏動畫速度、辨識設定與每7天翻譯模型更新維持原樣。重新叫出鍵盤後套用。");l.addView(powerNote);
        toggle(l,"整體七彩外框","outer",true); toggle(l,"個別按鍵七彩外框","keys",true); toggle(l,"按鍵音效","sound",false); seek(l,"音效音量（受系統音效設定影響）","soundVolume",0,100,60); toggle(l,"按鍵震動","vibration",false); seek(l,"震動時間（毫秒）","vibrationMs",5,60,18); seek(l,"震動強度（硬體支援時）","vibrationStrength",1,100,50);
        seek(l,"整體外框／舊主題流動速度","speed",0,10,4); seek(l,"亮度","brightness",30,100,100); seek(l,"內螢幕鍵盤高度（%）","heightInner",55,155,p.getInt("height",100)); seek(l,"外螢幕鍵盤高度（%）","heightOuter",55,155,p.getInt("height",100)); seek(l,"內螢幕鍵盤寬度（%）","areaWidthInner",60,100,p.getInt("keyAreaWidth",100)); seek(l,"外螢幕鍵盤寬度（%）","areaWidthOuter",60,100,p.getInt("keyAreaWidth",100)); seek(l,"內螢幕底部留白（dp）","bottomSpaceInner",0,35,3); seek(l,"外螢幕底部留白（dp）","bottomSpaceOuter",0,35,3); seek(l,"退格長按啟動時間（毫秒）","repeatDelay",200,650,350); seek(l,"退格連續刪除間隔（毫秒）","repeatInterval",35,150,65); seek(l,"按鍵間距（dp）","keyGap",1,5,2); seek(l,"按鍵文字大小（%）","fontScale",70,150,100);
        toggle(l,"記憶上次使用的鍵盤模式（跨 APP）","rememberKeyboardMode",true);
        TextView rememberInfo=new TextView(this);rememberInfo.setText("記憶手寫、注音、英文及其他語言鍵盤；切換 APP 或重啟手機後恢復。數字、符號、表情、GIF 等暫時頁面不覆蓋記憶；特殊數字／電話／密碼欄仍使用原有相容布局。關閉後依原本語言設定開啟鍵盤。");l.addView(rememberInfo);
        toggle(l,"英文鍵盤頂部數字列（1–0）","englishNumberRow",true);
        button(l,"🎨 鍵盤主題／相簿照片背景",()->startActivity(new Intent(this,ThemeActivity.class)));
        TextView themeNote=new TextView(this);themeNote.setText("下方配色可直接修改目前螢幕的主題，不會刪除照片或收藏。選擇黑色／白色／自訂顏色可切回原本主題；關閉獨立背景可恢復主題照片或漸層。");l.addView(themeNote);
        chooseTheme(l); toggle(l,"獨立自訂整片鍵盤背景（不改按鍵底色）","overrideBackground",false); toggle(l,"七彩邊框（關閉使用自訂固定色）","rainbowBorder",true); button(l,"按鍵邊框・七彩流動設定",this::borderDialog); toggle(l,"主題文字使用七彩","rainbowText",true); button(l,"按鍵字體・漸層與粗細",this::fontDialog); toggle(l,"使用自訂固定文字色","fixedText",false); color(l,"自訂鍵盤底色","customBackground",0xff202b40); color(l,"自訂按鍵底色","customKey",0xff34445a); color(l,"自訂固定邊框色","customBorder",0xff00e5ff); color(l,"自訂固定文字色","customText",0xffffffff);
        TextView tips=new TextView(this);tips.setText("配色及尺寸設定於重新叫出鍵盤時套用。白色主題建議關閉七彩文字；開啟獨立自訂整片鍵盤背景即可保留現有按鍵皮膚，單獨更換整片底色。自訂按鍵色可直接使用；固定文字色與七彩文字互斥。⋯ → 調整大小：拖曳四邊及中央移動鍵，重設或完成；內外螢幕分開儲存。原有高度及寬度滑桿仍可使用。⋯ 也提供游標、全選、快速標點；表情頁可切換六類 Unicode 表情／顏文字。");l.addView(tips);
        seek(l,"內螢幕手寫區高度（%）","handHeightInner",80,200,p.getInt("handHeight",130)); seek(l,"外螢幕手寫區高度（%）","handHeightOuter",80,175,p.getInt("handHeight",130)); toggle(l,"中文連貫字／詞語聯想（注音及手寫）","chinesePrediction",true); toggle(l,"連續多字手寫（選字後才清除筆跡）","handContinuous",false); toggle(l,"手寫辨識成功後自動清除筆跡（保留候選字）","handAutoClear",true); seek(l,"停筆後自動辨識時間（毫秒）","handIdle",400,1800,800); seek(l,"手寫區外框粗細（dp）","handBorder",1,10,4); toggle(l,"七彩手寫筆跡","inkRainbow",true); seek(l,"手寫筆跡粗細","inkWidth",2,12,5); seek(l,"手寫固定色相","inkHue",0,359,180);
        TextView intl=new TextView(this);intl.setText("國際鍵盤：點地球切換 12 種語言。變音鍵提供額外字元；日韓尚未整合完整組字／轉換引擎。Google 翻譯：在鍵盤按翻譯，選原文與譯文語言，在鍵盤上方小型翻譯欄輸入草稿，停頓後自動預覽，按插入譯文才寫入聊天框。插入後自動切至訊息編輯；點原文框或編輯切換鈕可回到原文，退格與長按刪除只作用在目前編輯目標。首次下載模型需網路，中文模型不區分繁簡。草稿不保存，不讀取聊天紀錄或剪貼簿。\n翻譯技術由 Google 提供。");l.addView(intl);translationUpdates(l);
        TextView gifInfo=new TextView(this);gifInfo.setText("GIF 網路圖庫（GIPHY）：需要自己的 Android API 金鑰。只在開啟 GIF 面板或主動搜尋時連網，搜尋詞會送至 GIPHY；不讀取聊天內容。");l.addView(gifInfo);
        button(l,"設定 GIF 圖庫 API 金鑰",()->{
            EditText input=new EditText(this);input.setSingleLine(true);input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);input.setHint("GIPHY Android API key");input.setText(p.getString("gifApiKey",""));
            new android.app.AlertDialog.Builder(this).setTitle("GIPHY API 金鑰").setMessage("在 developers.giphy.com 申請 Android API key，貼上後儲存。金鑰只儲存在本機設定，不寫入原始碼。").setView(input).setNegativeButton("取消",null).setNeutralButton("清除",(d,w)->p.edit().remove("gifApiKey").apply()).setPositiveButton("儲存",(d,w)->p.edit().putString("gifApiKey",input.getText().toString().trim()).apply()).show();
        });
        button(l,"開啟 GIPHY 開發者網站",()->{try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse("https://developers.giphy.com/dashboard/")));}catch(Exception e){Toast.makeText(this,"請使用瀏覽器開啟 developers.giphy.com",0).show();}});
        TextView info=new TextView(this); info.setText("語音：只在主動按麥克風時啟動 Google 語音服務（若已安裝且可用）。語音可能由該服務傳送至雲端。手寫：Google 台灣中文模型需先主動下載，完成後筆跡在裝置上辨識。Google 語音辨識完成後自動插入目前文字欄，翻譯開啟時則填入原文草稿；再按麥克風可結束錄音。翻譯：選語言後可直接按下載（不需輸入文字），也可按翻譯下載所需模型；支援行動網路，模型就緒後在裝置端翻譯。已加入小麥注音離線字詞資料；目前支援單字及最多四字的詞組查詢，非完整 Rime 引擎。請勿用於正式輸入或輸入敏感資料測試。"); l.addView(info);
        TextView qwenInfo=new TextView(this);qwenInfo.setText("AI 語音（SenseVoice Small INT8，實驗）：初次下載約240MB，建議 Wi-Fi，預留至少500MB空間。按 AI 麥克風開始錄音，依設定的停頓時間自動停止，或再按停止（最長30／60／120秒），顯示即時收音強度，手機離線辨識，可選自動插入或點結果插入。長錄音會分段辨識。音訊只在記憶體中處理，不上傳或儲存。離開鍵盤即取消錄音。");l.addView(qwenInfo);
        toggle(l,"AI 語音中文轉繁體（Android 10以上）","qwenTraditional",true);
        toggle(l,"AI 語音辨識後自動插入文字（編輯位置不變時）","aiAutoInsert",false);
        seek(l,"AI 語音停頓等待（秒）","aiSilence",1,10,2);
        TextView durationTitle=new TextView(this);durationTitle.setText("AI 語音單次最長錄音時間");l.addView(durationTitle);
        RadioGroup durations=new RadioGroup(this);int[] seconds={30,60,120};
        for(int i=0;i<seconds.length;i++){RadioButton choice=new RadioButton(this);choice.setId(410+i);choice.setText(seconds[i]+" 秒");durations.addView(choice);}
        int savedDuration=p.getInt("aiDuration",30);durations.check(savedDuration==120?412:savedDuration==60?411:410);
        durations.setOnCheckedChangeListener((g,id)->{if(id>=410&&id<=412)p.edit().putInt("aiDuration",seconds[id-410]).apply();});l.addView(durations);
        Switch reuseAi=new Switch(this);reuseAi.setText("AI 語音模型短暫保留（45秒內重複使用）");reuseAi.setChecked(p.getBoolean("aiReuseModel",true));
        reuseAi.setOnCheckedChangeListener((v,checked)->{p.edit().putBoolean("aiReuseModel",checked).apply();if(!checked)QwenVoice.clearIdleCache();});l.addView(reuseAi);
        TextView cacheInfo=new TextView(this);cacheInfo.setText("短暫保留可減少連續語音輸入重新載入模型的時間，但會暫時占用記憶體。自動插入在翻譯原文草稿或游標位置無法確認時仍會要求手動點選。");l.addView(cacheInfo);
        TextView qwenState=new TextView(this);qwenState.setText(QwenVoice.ready(this)?"AI 語音模型：已下載":"AI 語音模型：尚未下載");l.addView(qwenState);
        button(l,"下載／驗證 AI 語音模型（約240MB）",()->{
            if(QwenVoice.running.get()||QwenVoice.downloading.get()){qwenState.setText("AI 語音正在處理，請勿重複啟動");return;}
            new android.app.AlertDialog.Builder(this).setTitle("下載 AI 語音模型").setMessage("將從 Hugging Face 下載約240MB模型至 APP 私人空間，可能使用行動數據。建議 Wi-Fi，下載時保持設定頁開啟。").setNegativeButton("取消",null).setPositiveButton("開始下載",(d,w)->{
                if(!QwenVoice.downloading.compareAndSet(false,true))return;
                cancelQwenDownload.set(false);qwenState.setText("開始下載…");
                new Thread(()->{
                    try{QwenVoice.download(getApplicationContext(),cancelQwenDownload,t->runOnUiThread(()->{if(!isDestroyed())qwenState.setText(t);}));
                        runOnUiThread(()->{if(!isDestroyed())qwenState.setText("AI 語音模型：已下載，可使用 AI 麥克風");});
                    }catch(Exception ex){runOnUiThread(()->{if(!isDestroyed())qwenState.setText("下載未完成："+ex.getMessage()+"；可再按下載重試");});}
                    finally{QwenVoice.downloading.set(false);}
                },"qwen-model-download").start();
            }).show();
        });
        button(l,"取消 AI 模型下載",()->{cancelQwenDownload.set(true);qwenState.setText("已要求取消下載");});
        button(l,"刪除舊 Qwen3-ASR 模型（釋放約1GB）",()->new android.app.AlertDialog.Builder(this).setTitle("刪除舊模型").setMessage("只刪除 TEST16 的 Qwen3-ASR 模型，不影響 SenseVoice、Google 語音或鍵盤設定。").setNegativeButton("取消",null).setPositiveButton("刪除",(d,w)->{boolean ok=QwenVoice.removeOldModel(this);android.widget.Toast.makeText(this,ok?"舊模型已移除":"目前無法刪除，請停止語音或下載後重試",0).show();}).show());
        toggle(l,"Google 語音連續辨識（實驗；預設關閉）","googleContinuousSafe",false);
        toggle(l,"Google 延長停頓提示（實驗；預設關閉）","googleSilenceHints",false);
        seek(l,"Google 語音停頓等待（毫秒；實驗功能）","voiceSilence",2000,15000,8000);
        TextView googleDurationLabel=new TextView(this);googleDurationLabel.setText("Google 語音單次最長輸入時間");l.addView(googleDurationLabel);
        RadioGroup googleDurations=new RadioGroup(this);int[] googleSeconds={30,60,120};
        for(int j=0;j<googleSeconds.length;j++){RadioButton choice=new RadioButton(this);choice.setId(510+j);choice.setText(googleSeconds[j]+" 秒");googleDurations.addView(choice);}
        int savedGoogleDuration=p.getInt("googleDuration",120);googleDurations.check(savedGoogleDuration==30?510:savedGoogleDuration==60?511:512);
        googleDurations.setOnCheckedChangeListener((group,id)->{if(id>=510&&id<=512)p.edit().putInt("googleDuration",googleSeconds[id-510]).apply();});l.addView(googleDurations);
        TextView googleInfo=new TextView(this);googleInfo.setText("預設使用 Google 原生單次辨識，避免反覆跳動。延長停頓提示需另行開啟，Google 可能不採用。連續辨識會嘗試保留停頓前的句子並合併新句；同一句的暫時結果仍可修正。僅在取得最終文字後嘗試接續收音，未辨識到文字或發生錯誤即停止。再次按麥克風、離開鍵盤、熄屏或達時間上限即停止。若 Google 最終結果逾時或未回傳，保留最後一次暫時文字並嘗試插入；暫時文字可能未完全辨識，也可點選預覽提早插入。插入失敗時保留文字供點選。GIF 維持單次辨識。");l.addView(googleInfo);
        seek(l,"翻譯按鈕大小（%）","translateButtonScale",65,110,80);
        button(l,"授予語音麥克風權限（選用）",()->requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},1));
        EditText e=new EditText(this); e.setHint("空白測試欄：試打你好 ABC 123"); l.addView(e);
    }
    void fontChoice(LinearLayout panel,String key,String[] options) {
        RadioGroup group=new RadioGroup(this);
        for(int i=0;i<options.length;i++){
            RadioButton b=new RadioButton(this);
            b.setText(options[i]);
            b.setChecked(i==p.getInt(key,key.equals("borderMode")?1:key.equals("fontMode")?new KeyFont(p).mode:0));
            final int value=i;
            b.setOnClickListener(v->p.edit().putInt(key,value).apply());
            group.addView(b);
        }
        panel.addView(group);
    }

    String versionLabel(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){return "";}}
    void gradientControls(LinearLayout panel,String prefix,String title){
        fontChoice(panel,prefix+"Mode",KeyFont.MODES);
        seek(panel,title+"流動速度（0 靜止）",prefix+"Speed",0,10,4);
        fontChoice(panel,prefix+"Direction",KeyFont.DIRECTIONS);
        seek(panel,title+"不透明度（%）",prefix+"Opacity",0,100,100);
        for(int i=0;i<KeyFont.RAINBOW.length;i++)
            color(panel,title+"七彩色盤 "+(i+1),prefix+"Rainbow"+i,KeyFont.RAINBOW[i]);
        for(int i=0;i<3;i++)
            color(panel,title+"單色／三色色盤 "+(i+1),prefix+"Color"+i,KeyFont.DEFAULTS[i]);
    }

    void borderDialog(){
        ScrollView scroll=new ScrollView(this);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(32,20,32,20);scroll.addView(panel);
        class BorderSample extends android.view.View implements SharedPreferences.OnSharedPreferenceChangeListener {
            final android.graphics.Paint paint=new android.graphics.Paint(3);
            KeyFont font;
            BorderSample(){super(SettingsActivity.this);setBackgroundColor(0xff222938);onSharedPreferenceChanged(p,"");}
            public void onSharedPreferenceChanged(SharedPreferences prefs,String key){KeyFont f=new KeyFont(p);font=p.getBoolean("borderFollowFont",false)&&f.mode!=0?f:new KeyFont(p,"border",1);invalidate();}
            protected void onDraw(android.graphics.Canvas c){float w=getWidth()/3f,h=getHeight(),d=getResources().getDisplayMetrics().density;
                int dir=p.getInt("borderDirection",0);
                for(int j=0;j<3;j++){c.save();c.translate(j*w,0);paint.setShader(null);paint.setColor(0xff343a40);paint.setStyle(android.graphics.Paint.Style.FILL);
                    android.graphics.RectF r=new android.graphics.RectF(5*d,5*d,w-5*d,h-5*d);c.drawRoundRect(r,8*d,8*d,paint);
                    paint.setColor(0xff00e5ff);paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(p.getInt("width",2)*d);font.apply(paint,w/2,h/2,w,h,dir);c.drawRoundRect(r,8*d,8*d,paint);
                    paint.setShader(null);paint.setColor(-1);paint.setStyle(android.graphics.Paint.Style.FILL);paint.setTextAlign(android.graphics.Paint.Align.CENTER);paint.setTextSize(22*d);c.drawText(new String[]{"ㄅ","ㄆ","空白"}[j],w/2,h/2-(paint.ascent()+paint.descent())/2,paint);c.restore();}
                if(font.moving()&&isShown())postInvalidateOnAnimation();}
        }
        BorderSample sample=new BorderSample();panel.addView(sample,-1,Math.round(76*getResources().getDisplayMetrics().density));
        toggle(panel,"跟隨字體漸層設定（方向仍可獨立選擇）","borderFollowFont",false);
        gradientControls(panel,"border","邊框");
        seek(panel,"按鍵邊框粗細","width",1,8,2);
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this).setTitle("按鍵邊框七彩流動").setView(scroll).setPositiveButton("完成",null).create();p.registerOnSharedPreferenceChangeListener(sample);dialog.setOnDismissListener(d->p.unregisterOnSharedPreferenceChangeListener(sample));dialog.show();
    }
    void fontDialog(){
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        class Sample extends android.view.View implements SharedPreferences.OnSharedPreferenceChangeListener {
            final android.graphics.Paint paint=new android.graphics.Paint(3);
            KeyFont font;
            Sample(){super(SettingsActivity.this);setBackgroundColor(0xff222938);onSharedPreferenceChanged(p,"");}
            public void onSharedPreferenceChanged(SharedPreferences prefs,String key){
                font=new KeyFont(p);
                font.prepare(paint);
                invalidate();
            }
            protected void onDraw(android.graphics.Canvas canvas){
                String text="ㄅ ㄆ ㄇ  注音  Ab";
                paint.setTextAlign(android.graphics.Paint.Align.CENTER);
                paint.setTextSize(getHeight()*.45f);
                paint.setTextSize(Math.min(paint.getTextSize(),paint.getTextSize()*getWidth()*.9f/paint.measureText(text)));
                paint.setColor(android.graphics.Color.WHITE);
                float x=getWidth()/2f,y=getHeight()/2f;
                font.apply(paint,x,y,paint.measureText(text),paint.getTextSize());
                canvas.drawText(text,x,y-(paint.ascent()+paint.descent())/2,paint);
                paint.setShader(null);
                if(font.moving() && isShown())postInvalidateOnAnimation();
            }
        }
        Sample sample=new Sample();
        box.addView(sample,-1,Math.round(76*getResources().getDisplayMetrics().density));
        ScrollView scroll=new ScrollView(this);
        box.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout panel=new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(32,20,32,20);
        scroll.addView(panel);
        TextView tips=new TextView(this);
        tips.setText("自動儲存，重新叫出鍵盤後套用。沿用主題時以白字示範粗細與透明度。其他模式優先於主題文字色。");
        panel.addView(tips);
        gradientControls(panel,"font","字體");
        seek(panel,"字體粗細（標準 400）","fontWeight",100,900,400);
        android.app.AlertDialog dialog=new android.app.AlertDialog.Builder(this)
            .setTitle("按鍵字體與漸層").setView(box).setPositiveButton("完成",null).create();
        p.registerOnSharedPreferenceChangeListener(sample);
        dialog.setOnDismissListener(d->p.unregisterOnSharedPreferenceChangeListener(sample));
        dialog.show();
    }
    void chooseTheme(LinearLayout l){TextView t=new TextView(this);t.setText("原本鍵盤主題（舊版配色）");l.addView(t);RadioGroup group=new RadioGroup(this);String[] names={"黑色","白色","自訂顏色"};for(int i=0;i<names.length;i++){RadioButton b=new RadioButton(this);b.setId(310+i);b.setText(names[i]);group.addView(b);}group.check(310+Math.max(0,Math.min(2,p.getInt("theme",0))));for(int i=0;i<group.getChildCount();i++){final int index=i;group.getChildAt(i).setOnClickListener(v->{p.edit().putInt("theme",index).putBoolean("legacyCustomKeyEnabled",false).remove(ThemeStore.slot(innerTheme())).apply();syncColorSwitches();});}l.addView(group);}
    void color(LinearLayout l,String label,String key,int def){Button b=new Button(this);b.setText(label+"  "+String.format("#%06X",p.getInt(key,def)&0xffffff));b.setOnClickListener(v->{LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);panel.setPadding(24,16,24,16);int c=p.getInt(key,def);TextView sample=new TextView(this);sample.setText("色彩預覽");sample.setTextSize(20);sample.setPadding(12,12,12,12);panel.addView(sample);SeekBar[] bars=new SeekBar[3];String[] labels={"紅 R","綠 G","藍 B"};int[] vals={android.graphics.Color.red(c),android.graphics.Color.green(c),android.graphics.Color.blue(c)};for(int i=0;i<3;i++){TextView t=new TextView(this);t.setText(labels[i]);panel.addView(t);bars[i]=new SeekBar(this);bars[i].setMax(255);bars[i].setProgress(vals[i]);panel.addView(bars[i]);}Runnable refresh=()->{int col=android.graphics.Color.rgb(bars[0].getProgress(),bars[1].getProgress(),bars[2].getProgress());sample.setBackgroundColor(col);sample.setTextColor((.299*android.graphics.Color.red(col)+.587*android.graphics.Color.green(col)+.114*android.graphics.Color.blue(col))>150?0xff000000:0xffffffff);sample.setText(String.format("#%06X",col&0xffffff));};for(SeekBar bar:bars)bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int value,boolean user){refresh.run();}});refresh.run();new android.app.AlertDialog.Builder(this).setTitle(label).setView(panel).setNegativeButton("取消",null).setPositiveButton("儲存",(d,w)->{int col=android.graphics.Color.rgb(bars[0].getProgress(),bars[1].getProgress(),bars[2].getProgress());SharedPreferences.Editor changes=p.edit().putInt(key,col);
        if(key.equals("customBackground")){changes.putBoolean("overrideBackground",true);changeStyle(s->{s.customBg=col;s.solidBackground=true;});}
        else if(key.equals("customKey")){changes.putBoolean("legacyCustomKeyEnabled",true);changeStyle(s->s.customKey=col);}
        else if(key.equals("customBorder")){changes.putBoolean("rainbowBorder",false);changeStyle(s->s.rainbowBorder=false);}
        else if(key.equals("customText")){changes.putBoolean("fixedText",true).putBoolean("rainbowText",false);changeStyle(s->{s.fixedTextMode=1;s.rainbowText=false;});}
        changes.apply();syncColorSwitches();b.setText(label+"  "+String.format("#%06X",col&0xffffff));}).show();});l.addView(b);}
    void button(LinearLayout l,String label,Runnable r){Button b=new Button(this);b.setText(label);b.setOnClickListener(v->r.run());l.addView(b);}
    void toggle(LinearLayout l,String label,String key,boolean def){
        Switch s=new Switch(this);s.setText(label);s.setChecked(p.getBoolean(key,def));l.addView(s);
        if(key.equals("rainbowText"))rainbowTextSwitch=s;else if(key.equals("fixedText"))fixedTextSwitch=s;else if(key.equals("overrideBackground"))backgroundSwitch=s;else if(key.equals("rainbowBorder"))borderSwitch=s;
        syncColorSwitches();
        s.setOnCheckedChangeListener((v,c)->{
            if(syncingColors)return;SharedPreferences.Editor e=p.edit().putBoolean(key,c);
            if(key.equals("overrideBackground"))changeStyle(a->{a.solidBackground=c;if(c&&a.customBg==0)a.customBg=p.getInt("customBackground",0xff202b40);});
            else if(key.equals("rainbowBorder"))changeStyle(a->a.rainbowBorder=c);
            else if(key.equals("rainbowText")){if(c)e.putBoolean("fixedText",false);changeStyle(a->{a.rainbowText=c;if(c)a.fixedTextMode=0;});}
            else if(key.equals("fixedText")){if(c)e.putBoolean("rainbowText",false);changeStyle(a->{a.fixedTextMode=c?1:0;if(c)a.rainbowText=false;});}
            e.apply();syncColorSwitches();
        });
    }
    void seek(LinearLayout l,String label,String key,int min,int max,int def){TextView t=new TextView(this); int a=p.getInt(key,def);t.setText(label+"："+a);l.addView(t);SeekBar s=new SeekBar(this);s.setMax(max-min);s.setProgress(a-min);l.addView(s);s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){} public void onProgressChanged(SeekBar b,int i,boolean u){t.setText(label+"："+(i+min));if(u)p.edit().putInt(key,i+min).apply();}});}
}
