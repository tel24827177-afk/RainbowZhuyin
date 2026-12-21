package tw.rainbow.zhuyin;
import android.Manifest;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.inputmethodservice.InputMethodService;
import android.os.*;
import android.speech.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.*;

public class RainbowIme extends InputMethodService {
    enum Mode { ZH, EN, NUM, SYMBOL, EMOJI, HAND, INTL, LANG, ACCENT, MORE, GIF }
    Mode mode=Mode.ZH, lastLetters=Mode.ZH; int language=0; TranslationPanel translation; boolean caps=false, sensitive=false, forcedEditorMode=false; int emojiPage=0; int symbolPage=0;
    LinearLayout root, candidates, tools; HorizontalScrollView candidateScroll; FrameLayout toolbarSlot;
    ThemeStore.Style appearance; Bitmap themePhoto; String loadedThemePhoto="";
    Mode auxiliaryReturn=Mode.ZH;
    GifPanel gifPanel; boolean gifSearching=false; final StringBuilder gifQuery=new StringBuilder(); TextView gifQueryLabel; Mode gifReturn=Mode.ZH; FrameLayout keyboardHost; final ArrayList<View> keyRows=new ArrayList<>();
    ResizeOverlay resizeOverlay; boolean resizing=false; String resizeProfile;
    int draftHeight,draftWidth,draftX,draftY;
    StringBuilder composing=new StringBuilder();
    String predictionContext=""; boolean showingPrediction=false; int predictionExpected=-1;
    HandwritingPanel handwriting; QwenVoice qwenVoice; SpeechRecognizer speech; VoicePanel voicePanel; int speechGeneration=0; int session=0; int selectionStart=-1,selectionEnd=-1; SharedPreferences pref; final Map<String,String> dict=new HashMap<>(); volatile ZhuyinLexicon lexicon;
    private boolean screenInteractive=true,imeWindowActive=false,powerReceiverRegistered=false;
    private GoogleSession googleSession;
    private final Handler googleHandler=new Handler(Looper.getMainLooper());
    private final BroadcastReceiver powerReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){
            String action=intent.getAction();
            if(Intent.ACTION_SCREEN_OFF.equals(action)){screenInteractive=false;if(googleSession!=null)stopSpeech();if(smartPower()){if(gifPanel!=null)gifPanel.updatePowerVisibility();QwenVoice.requestIdleRelease();}}
            else if(Intent.ACTION_SCREEN_ON.equals(action)){screenInteractive=true;if(smartPower())resumePowerVisuals();}
        }
    };
    boolean smartPower(){return pref!=null&&pref.getBoolean("smartPower",true);}
    boolean powerVisualsAllowed(View view){return !smartPower()||(screenInteractive&&imeWindowActive&&view.isAttachedToWindow()&&view.isShown()&&view.getWindowVisibility()==View.VISIBLE);}
    private void invalidatePowerTree(View view){
        view.invalidate();
        if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)invalidatePowerTree(group.getChildAt(i));}
    }
    private void resumePowerVisuals(){
        final View current=root;
        if(current!=null){current.post(()->{if(root==current&&powerVisualsAllowed(current)){invalidatePowerTree(current);if(gifPanel!=null)gifPanel.updatePowerVisibility();}});}
    }
    private void initPowerReceiver(){
        PowerManager manager=(PowerManager)getSystemService(POWER_SERVICE);
        screenInteractive=manager==null||manager.isInteractive();
        IntentFilter filter=new IntentFilter(Intent.ACTION_SCREEN_ON);filter.addAction(Intent.ACTION_SCREEN_OFF);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(powerReceiver,filter,Context.RECEIVER_NOT_EXPORTED);else registerReceiver(powerReceiver,filter);
        powerReceiverRegistered=true;
    }
    @Override public void onWindowShown(){super.onWindowShown();imeWindowActive=true;if(smartPower())resumePowerVisuals();}
    @Override public void onWindowHidden(){imeWindowActive=false;if(googleSession!=null)stopSpeech();if(smartPower()){if(gifPanel!=null)gifPanel.updatePowerVisibility();QwenVoice.requestIdleRelease();}super.onWindowHidden();}
    @Override public void onCreate(){super.onCreate();pref=getSharedPreferences("style",0);initPowerReceiver();restorePreferredLanguage();mode=preferredKeyboardMode();auxiliaryReturn=mode;
        String[] data={"ㄋㄧˇ=你妳擬","ㄋㄧ=你妳","ㄏㄠˇ=好","ㄏㄠ=好號","ㄨㄛˇ=我","ㄨㄛ=我","ㄕˋ=是事市式試","ㄕ=是十時","ㄉㄜ˙=的得地","ㄉㄜ=的得地","ㄗㄞˋ=在再","ㄗㄞ=在再","ㄐㄧㄢˋ=見件建","ㄒㄧㄝˋ=謝卸","ㄒㄧㄝ=些謝","ㄇㄚ˙=嗎嘛","ㄇㄚ=嗎媽","ㄏㄣˇ=很","ㄏㄣ=很","ㄉㄨㄛ=多","ㄅㄨˋ=不步部","ㄅㄨ=不布","ㄧ=一衣依","ㄦˋ=二","ㄙㄢ=三","ㄓㄨㄥ=中鐘","ㄨㄣˊ=文聞","ㄊㄞˊ=台臺","ㄨㄢ=灣彎","ㄇㄠ=貓","ㄍㄨㄥ=工公功","ㄙ=司思","ㄏㄨㄟˋ=會匯","ㄊㄧㄢ=天","ㄐㄧㄣ=今金","ㄑㄧㄥˇ=請","ㄒㄧㄤˇ=想響","ㄔㄧ=吃","ㄈㄢˋ=飯犯","ㄎㄜˇ=可","ㄧˇ=以已","ㄌㄜ˙=了","ㄌㄜ=了樂","ㄧㄡˇ=有友","ㄇㄟˊ=沒梅","ㄕㄨㄟˇ=水","ㄒㄧㄣ=心新","ㄖㄣˊ=人仁","ㄏㄨㄚˋ=話畫","ㄉㄚˋ=大","ㄒㄧㄠˇ=小","ㄉㄧㄢˋ=電店","ㄏㄠˋ=號","ㄎㄨㄞˋ=快塊","ㄌㄞˊ=來","ㄑㄩˋ=去","ㄗㄡˇ=走","ㄋㄧㄠˇ=鳥","ㄨㄣˋ=問"}; for(String s:data){String[] t=s.split("=");dict.put(t[0],t[1]);} new Thread(()->{try{lexicon=ZhuyinLexicon.load(this);new Handler(Looper.getMainLooper()).post(()->{if(isInputViewShown())refreshCandidates();});}catch(java.io.IOException e){android.util.Log.e("RainbowZhuyin","Offline lexicon unavailable",e);}},"zhuyin-dictionary").start();}
    // TEST41: persist only the explicitly selected primary keyboard, not transient pages
    // or a layout forced by an editor. Keep the existing language preference compatible.
    void restorePreferredLanguage(){language=Math.max(0,Math.min(InternationalLayouts.NAMES.length-1,pref.getInt("language",0)));lastLetters=language==0?Mode.ZH:language==1?Mode.EN:Mode.INTL;}
    boolean primaryKeyboard(Mode m){return m==Mode.ZH||m==Mode.EN||m==Mode.HAND||m==Mode.INTL;}
    Mode preferredKeyboardMode(){
        if(!pref.getBoolean("rememberKeyboardMode",true))return lastLetters;
        String saved=pref.getString("lastPrimaryKeyboardMode","");
        if("HAND".equals(saved))return Mode.HAND;
        // The existing language preference is the source of truth for letter layouts.
        return lastLetters;
    }
    boolean inner(){return getResources().getConfiguration().screenWidthDp>=600;}
    boolean englishNumberRow(){return mode==Mode.EN&&pref.getBoolean("englishNumberRow",true);}
    int sizePref(String key,int fallback){return pref.getInt(key+(inner()?"Inner":"Outer"),fallback);}
    @Override public View onCreateInputView(){build();return keyboardHost;}
    @Override public boolean onEvaluateFullscreenMode(){return false;}
    @Override public void onStartInput(EditorInfo e,boolean restarting){super.onStartInput(e,restarting);selectionStart=e.initialSelStart;selectionEnd=e.initialSelEnd;resetPrediction();session++;stopSpeech();resetGif();closeHandwriting();closeTranslation();composing.setLength(0);int c=e.inputType&InputType.TYPE_MASK_CLASS;int v=e.inputType&InputType.TYPE_MASK_VARIATION;sensitive=(c==InputType.TYPE_CLASS_TEXT&&(v==InputType.TYPE_TEXT_VARIATION_PASSWORD||v==InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD||v==InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))||(c==InputType.TYPE_CLASS_NUMBER&&v==InputType.TYPE_NUMBER_VARIATION_PASSWORD);restorePreferredLanguage();Mode preferred=preferredKeyboardMode();boolean numeric=c==InputType.TYPE_CLASS_NUMBER||c==InputType.TYPE_CLASS_PHONE;forcedEditorMode=numeric||sensitive;mode=numeric?Mode.NUM:sensitive?Mode.EN:preferred;auxiliaryReturn=forcedEditorMode?lastLetters:preferred;}
    @Override public void onUpdateSelection(int oldStart,int oldEnd,int newStart,int newEnd,int candidatesStart,int candidatesEnd){super.onUpdateSelection(oldStart,oldEnd,newStart,newEnd,candidatesStart,candidatesEnd);selectionStart=newStart;selectionEnd=newEnd;if(!predictionContext.isEmpty()&&(newStart!=newEnd||(predictionExpected>=0&&newStart!=predictionExpected&&(newStart!=oldStart||newEnd!=oldEnd)))){resetPrediction();}}
    @Override public void onStartInputView(EditorInfo e,boolean r){super.onStartInputView(e,r);imeWindowActive=true;build();setInputView(keyboardHost);if(smartPower())resumePowerVisuals();}
    @Override public void onFinishInputView(boolean f){imeWindowActive=false;resetPrediction();cancelResize();stopSpeech();resetGif();closeHandwriting();closeTranslation();if(smartPower())QwenVoice.requestIdleRelease();session++;super.onFinishInputView(f);}
    @Override public void onFinishInput(){imeWindowActive=false;resetPrediction();cancelResize();stopSpeech();resetGif();closeHandwriting();closeTranslation();if(smartPower())QwenVoice.requestIdleRelease();session++;composing.setLength(0);super.onFinishInput();}
    @Override public void onDestroy(){imeWindowActive=false;if(powerReceiverRegistered){unregisterReceiver(powerReceiver);powerReceiverRegistered=false;}cancelResize();stopSpeech();resetGif();closeHandwriting();closeTranslation();if(smartPower())QwenVoice.requestIdleRelease();super.onDestroy();}
    int dp(float a){return Math.round(a*getResources().getDisplayMetrics().density);}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER);return l;}
    void closeGifPanel(){if(gifPanel!=null){gifPanel.dispose();gifPanel=null;}gifQueryLabel=null;}
    void resetGif(){closeGifPanel();gifSearching=false;gifQuery.setLength(0);}
    void closeHandwriting(){if(handwriting!=null){handwriting.dispose();handwriting=null;}}
    void closeTranslation(){if(translation!=null){translation.dispose();translation=null;}}
    void build(){if(googleSession!=null)stopSpeech();resetPrediction();cancelResize();closeGifPanel();closeHandwriting();keyRows.clear();loadAppearance();root=new LinearLayout(this){final Paint p=new Paint(3);final Paint bgPaint=new Paint(3);@Override protected void onDraw(Canvas c){super.onDraw(c);if(appearance!=null)ThemeStore.background(c,bgPaint,getWidth(),getHeight(),appearance,themePhoto);}@Override protected void dispatchDraw(Canvas c){super.dispatchDraw(c);if(pref.getBoolean("outer",true)){float w=dp(pref.getInt("width",2));p.setShader(new SweepGradient(getWidth()/2f,getHeight()/2f,new int[]{hue(0),hue(60),hue(120),hue(180),hue(240),hue(300),hue(0)},null));p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(w);c.drawRoundRect(w/2,w/2,getWidth()-w/2,getHeight()-w/2,dp(8),dp(8),p);p.setShader(null);}if(rainbowBorderEnabled()&&pref.getInt("speed",4)>0&&(!smartPower()||pref.getBoolean("outer",true))&&powerVisualsAllowed(this))postInvalidateOnAnimation();}};root.setOrientation(1);root.setBackgroundColor(backgroundColor());root.setWillNotDraw(false);root.setPadding(dp(3),dp(3),dp(3),dp(sizePref("bottomSpace",3)));
        if(translation!=null&&!sensitive){if(translation.getParent() instanceof ViewGroup)((ViewGroup)translation.getParent()).removeView(translation);root.addView(translation,new LinearLayout.LayoutParams(-1,-2));}
        toolbarSlot=new FrameLayout(this);root.addView(toolbarSlot,new LinearLayout.LayoutParams(-1,dp(36)));
        tools=row();toolbarSlot.addView(tools,new FrameLayout.LayoutParams(-1,-1));
        if(gifSearching){
            gifQueryLabel=new TextView(this);gifQueryLabel.setTextColor(panelTextColor());gifQueryLabel.setTextSize(14);gifQueryLabel.setSingleLine(true);gifQueryLabel.setEllipsize(android.text.TextUtils.TruncateAt.START);gifQueryLabel.setGravity(Gravity.CENTER_VERTICAL);tools.addView(gifQueryLabel,new LinearLayout.LayoutParams(0,-1,4));updateGifQuery();
            add(tools,"Google 🎙",1.65f,36,()->voice());add(tools,"AI 🎙",1.1f,36,()->qwen());add(tools,"搜尋",1.1f,36,()->submitGifSearch());add(tools,"取消",1.1f,36,()->exitGif());
        }else if(mode==Mode.GIF){add(tools,"返回",1.5f,36,()->exitGif());add(tools,"搜尋 GIF",2.4f,36,()->startGifSearch());add(tools,"Google 🎙",1.7f,36,()->startGifVoice(false));add(tools,"AI 🎙",1.2f,36,()->startGifVoice(true));add(tools,"⌄",.7f,36,()->requestHideSelf(0));}
        else{add(tools,"⚙",1,36,()->{Intent i=new Intent(this,SettingsActivity.class);i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);startActivity(i);});
        add(tools,"🌐",1,36,()->{if(!sensitive)switchMode(Mode.LANG);});
        add(tools,"翻譯",1.3f,36,()->toggleTranslation());add(tools,"☺",1,36,()->switchMode(Mode.EMOJI));add(tools,"GIF",1,36,()->openGif());
        add(tools,"Google 🎙",1.85f,36,()->voice());add(tools,"AI 🎙",1.3f,36,()->qwen());add(tools,"⋯",.9f,36,()->switchMode(Mode.MORE));add(tools,"⌄",.8f,36,()->requestHideSelf(0));}
        candidateScroll=new HorizontalScrollView(this);candidateScroll.setHorizontalScrollBarEnabled(false);candidates=row();candidateScroll.addView(candidates,new HorizontalScrollView.LayoutParams(-2,-1));toolbarSlot.addView(candidateScroll,new FrameLayout.LayoutParams(-1,-1));candidateVisibility(false);refreshCandidates();
        if(voicePanel!=null){if(voicePanel.getParent() instanceof ViewGroup)((ViewGroup)voicePanel.getParent()).removeView(voicePanel);root.addView(voicePanel,0,new LinearLayout.LayoutParams(-1,-2));}

        int h=keyHeight(sizePref("height",pref.getInt("height",100)));
        if(mode==Mode.GIF){gifPanel=new GifPanel(this,gifQuery.toString());int gifHeight=Math.max(170,Math.min(340,h*5));if(inner()){int available=getResources().getConfiguration().screenHeightDp-180;gifHeight+=Math.max(0,Math.min(110,available-gifHeight));}root.addView(gifPanel,new LinearLayout.LayoutParams(-1,dp(gifHeight)));}
        else if(mode==Mode.LANG){for(int i=0;i<InternationalLayouts.NAMES.length;i+=3){LinearLayout r=row();root.addView(r,new LinearLayout.LayoutParams(-1,dp(42)));for(int k=i;k<Math.min(i+3,InternationalLayouts.NAMES.length);k++){final int idx=k;add(r,InternationalLayouts.NAMES[k],1,42,()->selectLanguage(idx));}}bottom(new String[]{"返回"},new float[]{1},h);}
        else if(mode==Mode.INTL||mode==Mode.ACCENT){for(String a:mode==Mode.ACCENT?InternationalLayouts.extras(language,caps):InternationalLayouts.rows(language,caps))letters(a,h);bottom(new String[]{"⇧",mode==Mode.ACCENT?"字母":"變音","123","空白","符","⌫","↵"},new float[]{1,1.2f,1,3,1,1,1},h);}
        else if(mode==Mode.HAND){handwriting=new HandwritingPanel(this);root.addView(handwriting,new LinearLayout.LayoutParams(-1,-2));bottom(new String[]{"123","符","手寫","空白","。","⌫","↵"},new float[]{1.05f,1,1.35f,3.2f,1,1.15f,1.35f},h);}
        else if(mode==Mode.ZH){hintRow("ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦ","1234567890-",h,0);hintRow("ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ","qwertyuiop",h,.18f);hintRow("ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ","asdfghjkl:",h,.38f);hintRow("ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ⌫","zxcvbnm;!? ",h,0);
            bottom(new String[]{"123","符","注音","空白","。","↵"},new float[]{1.05f,1,1.35f,3.2f,1,1.35f},h);}
        else if(mode==Mode.EN){if(englishNumberRow())letters("1234567890",h);hintRow(caps?"QWERTYUIOP":"qwertyuiop","%\\|=[ ]<>{}".replace(" ",""),h,0);hintRow(caps?"ASDFGHJKL":"asdfghjkl","@#$-&+()_",h,.5f);hintRow("⇧"+(caps?"ZXCVBNM":"zxcvbnm")+"⌫"," *\"':;!? ",h,0);
            bottom(new String[]{"123","符","英文","空白",".","↵"},new float[]{1.05f,1,1.35f,3.2f,1,1.35f},h);}
        else if(mode==Mode.NUM){for(String s:new String[]{"+123⌫","-456@","×789.","/ 0符↵"})letters(s,h);bottom(new String[]{"返回"},new float[]{1},h);}
        else if(mode==Mode.SYMBOL){for(String a:EXTRA_SYMBOLS[symbolPage])letters(a,h);LinearLayout nav=row();root.addView(nav,new LinearLayout.LayoutParams(-1,dp(h)));add(nav,"返回",1, h,()->switchMode(auxiliaryReturn));add(nav,"符號 "+(symbolPage+1)+"/3",2,h,()->{symbolPage=(symbolPage+1)%EXTRA_SYMBOLS.length;build();setInputView(keyboardHost);});add(nav,"空白",2,h,()->key("空白"));add(nav,"⌫",1,h,()->key("⌫"));add(nav,"↵",1,h,()->key("↵"));}
        else if(mode==Mode.MORE){
            LinearLayout resizeRow=row();root.addView(resizeRow,new LinearLayout.LayoutParams(-1,dp(h)));
            add(resizeRow,"調整大小",1,h,()->startResize());
            bottom(new String[]{"←","→","↑","↓"},new float[]{1,1,1,1},h);
            bottom(new String[]{"行首","行尾","全選","⌫"},new float[]{1,1,1,1},h);
            bottom(new String[]{"，","。","？","！","、","…"},new float[]{1,1,1,1,1,1},h);
            bottom(new String[]{"返回","空白","↵"},new float[]{1,3,1},h);
        }else{
            LinearLayout tabs=row();root.addView(tabs,new LinearLayout.LayoutParams(-1,dp(34)));
            String[] names={"笑臉","手勢","動物","生活","符號","顏文字"};
            for(int i=0;i<names.length;i++){final int page=i;add(tabs,names[i],1,34,()->{emojiPage=page;build();setInputView(keyboardHost);});}
            String[] list=EMOJIS[emojiPage].split(" ");
            int columns=emojiPage==5?3:8;
            for(int i=0;i<list.length;i+=columns){String[] a=Arrays.copyOfRange(list,i,Math.min(i+columns,list.length));float[] w=new float[a.length];Arrays.fill(w,1);bottom(a,w,h);}
            bottom(new String[]{"返回","空白","⌫","↵"},new float[]{1,3,1,1},h);
        }
        keyboardHost=new FrameLayout(this){
            @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
                super.onSizeChanged(w,h,oldw,oldh);
                if(w!=oldw){final FrameLayout self=this;post(()->{if(keyboardHost==self)applySize();});}
            }
        };
        keyboardHost.setClipChildren(true);keyboardHost.addView(root,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        applySize();
    }
    int clamp(int value,int min,int max){return Math.max(min,Math.min(max,value));}
    int keyHeight(int percent){int screen=getResources().getConfiguration().screenHeightDp;
        return Math.max(24,Math.min(Math.round((inner()?45:49)*clamp(percent,55,155)/100f),(screen-(translation!=null?180:100))/6));}
    int widthPx(){return keyboardHost!=null&&keyboardHost.getWidth()>0?keyboardHost.getWidth():getResources().getDisplayMetrics().widthPixels;}
    int maxLift(){return Math.max(0,Math.min(100,getResources().getConfiguration().screenHeightDp/8));}
    void applySize(){
        if(keyboardHost==null||root==null)return;
        int w=widthPx(), pct=clamp(resizing?draftWidth:sizePref("areaWidth",pref.getInt("keyAreaWidth",100)),60,100);
        int free=Math.max(0,w-Math.round(w*pct/100f));
        int left=Math.round(free*clamp(resizing?draftX:sizePref("positionX",50),0,100)/100f);
        int bottom=dp(clamp(resizing?draftY:sizePref("positionY",0),0,maxLift()));
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);p.setMargins(left,0,free-left,bottom);root.setLayoutParams(p);
        if(resizing){int h=dp(keyHeight(draftHeight));for(View r:keyRows){ViewGroup.LayoutParams lp=r.getLayoutParams();if(lp.height!=h){lp.height=h;r.setLayoutParams(lp);}}
            if(resizeOverlay!=null){FrameLayout.LayoutParams o=new FrameLayout.LayoutParams(-1,-1,Gravity.BOTTOM);o.setMargins(left,0,free-left,bottom);resizeOverlay.setLayoutParams(o);resizeOverlay.invalidate();}
        }
    }
    void startResize(){
        if(sensitive){Toast.makeText(this,"請在一般文字欄調整鍵盤",Toast.LENGTH_SHORT).show();return;}
        if(mode==Mode.MORE)switchMode(primaryKeyboard(auxiliaryReturn)?auxiliaryReturn:preferredKeyboardMode());
        if(keyboardHost==null||resizing)return;
        resizeProfile=inner()?"Inner":"Outer";
        draftHeight=clamp(sizePref("height",pref.getInt("height",100)),55,155);
        draftWidth=clamp(sizePref("areaWidth",pref.getInt("keyAreaWidth",100)),60,100);
        draftX=clamp(sizePref("positionX",50),0,100);draftY=clamp(sizePref("positionY",0),0,maxLift());
        resizing=true;root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        resizeOverlay=new ResizeOverlay();keyboardHost.addView(resizeOverlay,new FrameLayout.LayoutParams(-1,-1,Gravity.BOTTOM));applySize();
    }
    void cancelResize(){if(!resizing)return;resizing=false;if(keyboardHost!=null&&resizeOverlay!=null)keyboardHost.removeView(resizeOverlay);resizeOverlay=null;if(root!=null)root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);}
    void finishResize(){if(!resizing)return;if(resizeProfile.equals(inner()?"Inner":"Outer")){
        pref.edit().putInt("height"+resizeProfile,draftHeight).putInt("areaWidth"+resizeProfile,draftWidth)
            .putInt("positionX"+resizeProfile,draftX).putInt("positionY"+resizeProfile,draftY).apply();}
        cancelResize();build();setInputView(keyboardHost);
    }
    class ResizeOverlay extends FrameLayout {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);final int blue=0xff1689e5;
        ResizeOverlay(){super(RainbowIme.this);setWillNotDraw(false);setClickable(true);
            setBackgroundColor(0x66ffffff);setContentDescription("鍵盤大小調整；拖曳四邊或中央移動按鈕");
            LinearLayout controls=row();FrameLayout.LayoutParams center=new FrameLayout.LayoutParams(-2,dp(48),Gravity.CENTER);addView(controls,center);
            Button reset=control("重設",()->{draftHeight=100;draftWidth=100;draftX=50;draftY=0;applySize();});
            Button move=control("✥",null);move.setContentDescription("拖曳移動鍵盤");drag(move,4);
            Button done=control("完成",()->finishResize());
            for(Button b:new Button[]{reset,move,done}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(b==move?42:66),-1);lp.setMargins(dp(2),0,dp(2),0);controls.addView(b,lp);}
            handle(Gravity.TOP|Gravity.CENTER_HORIZONTAL,0,true);handle(Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL,1,true);
            handle(Gravity.LEFT|Gravity.CENTER_VERTICAL,2,false);handle(Gravity.RIGHT|Gravity.CENTER_VERTICAL,3,false);
        }
        android.graphics.drawable.GradientDrawable shape(int color,int stroke,int radius){android.graphics.drawable.GradientDrawable g=new android.graphics.drawable.GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));if(stroke!=0)g.setStroke(dp(2),stroke);return g;}
        Button control(String label,Runnable action){Button b=new Button(RainbowIme.this);b.setText(label);b.setTextSize(15);b.setTextColor(Color.WHITE);b.setAllCaps(false);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);b.setBackground(shape(blue,0,24));if(action!=null)b.setOnClickListener(v->action.run());return b;}
        void handle(int gravity,int edge,boolean horizontal){FrameLayout hit=new FrameLayout(RainbowIme.this);hit.setClickable(true);
            String[] names={"上邊：調整高度","下邊：調整高度","左邊：調整寬度","右邊：調整寬度"};hit.setContentDescription(names[edge]);
            View grip=new View(RainbowIme.this);grip.setBackground(shape(Color.WHITE,blue,8));
            hit.addView(grip,new FrameLayout.LayoutParams(dp(horizontal?38:12),dp(horizontal?12:38),Gravity.CENTER));
            addView(hit,new FrameLayout.LayoutParams(dp(horizontal?64:30),dp(horizontal?30:64),gravity));drag(hit,edge);}
        @Override protected void onDraw(Canvas c){super.onDraw(c);paint.setColor(blue);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(3));float m=dp(2);c.drawRoundRect(m,m,getWidth()-m,getHeight()-m,dp(10),dp(10),paint);}
        void drag(View v,int edge){v.setOnTouchListener(new View.OnTouchListener(){float x,y;int h,w,lift,left,screenW,initialKeyHeight;
            @Override public boolean onTouch(View view,MotionEvent e){
                switch(e.getActionMasked()){
                    case MotionEvent.ACTION_DOWN:x=e.getRawX();y=e.getRawY();h=draftHeight;w=draftWidth;lift=draftY;screenW=Math.max(1,widthPx());
                        left=Math.round((screenW-Math.round(screenW*w/100f))*draftX/100f);
                        initialKeyHeight=keyHeight(h);view.getParent().requestDisallowInterceptTouchEvent(true);return true;
                    case MotionEvent.ACTION_MOVE:
                        if(!resizing||!resizeProfile.equals(inner()?"Inner":"Outer"))return true;
                        float dx=e.getRawX()-x,dy=e.getRawY()-y;
                        if(edge==0||edge==1){
                            int rows=Math.max(1,keyRows.size());float density=getResources().getDisplayMetrics().density;
                            float delta=(edge==0?-dy:dy)/density/rows;
                            draftHeight=clamp(Math.round((initialKeyHeight+delta)*100f/(inner()?45:49)),55,155);
                            if(edge==1)draftY=clamp(lift-Math.round(dy/density),0,maxLift());
                        }else if(edge==2||edge==3){
                            int right=left+Math.round(screenW*w/100f);
                            int minW=Math.round(screenW*.6f);
                            int newLeft=edge==2?clamp(left+Math.round(dx),0,Math.max(0,right-minW)):left;
                            int newRight=edge==3?clamp(right+Math.round(dx),Math.min(screenW,left+minW),screenW):right;
                            draftWidth=clamp(Math.round((newRight-newLeft)*100f/screenW),60,100);
                            int free=screenW-Math.round(screenW*draftWidth/100f);draftX=free>0?clamp(Math.round(newLeft*100f/free),0,100):50;
                        }else{
                            int free=screenW-Math.round(screenW*w/100f);
                            draftX=free>0?clamp(Math.round((left+dx)*100f/free),0,100):50;
                            draftY=clamp(lift-Math.round(dy/getResources().getDisplayMetrics().density),0,maxLift());
                        }
                        applySize();return true;
                    case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:view.getParent().requestDisallowInterceptTouchEvent(false);return true;
                    default:return true;
                }
            }});}
    }
    static final String[][] EXTRA_SYMBOLS={
        {"，。？！：；、…","（）「」『』《》","@#$%&*+-","/\\_=~<>"},
        {"1234567890","～·•–—±×÷","【】〔〕〈〉〖〗","‘’“”＃％＆＊"},
        {"€£¥₩₹¢°℃","←→↑↓↔↕✓✗","★☆●○◆◇■□","♠♣♥♦♪♫※〒"}
    };
    static final String[] EMOJIS={
        "😀 😃 😄 😁 😆 😅 😂 🤣 🙂 🙃 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😋 😛 😜 🤪 😝 🤗 🤔 🤭 😴 😎 🥳 😢 😭 😤 😡 😱 😳 🥺 😌 😬 🤣",
        "👍 👎 👏 🙌 🤝 🙏 💪 ✌️ 🤞 🤟 🤘 🤙 👋 🤚 ✋ 🖐️ 👌 🤏 👈 👉 👆 👇 ☝️ ✊ 👊 🤛 🤜 🫶 🫰 👀 💅 🫡",
        "🐱 😺 😸 😹 😻 😽 🙀 😿 😾 🐈 🐈‍⬛ 🐾 🐶 🐕 🐩 🐺 🐹 🐭 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🐧 🐦 🦋",
        "🎉 🎊 🎁 🎂 🎈 🎄 🎃 🎆 🌈 ☀️ 🌙 ⭐ 🌟 ✨ 🔥 💧 🍎 🍓 🍉 🍇 🍔 🍟 🍕 🍜 ☕ 🧋 🍰 🏠 🚗 ✈️ 💰 💎",
        "❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💖 💗 💓 💞 💕 💘 💝 💔 ✅ ❌ ⚠️ ❗ ❓ 💯 🔔 🎵 🎶 📌 📍 🔒 🔑 💡 📱 ⏰",
        "(≧▽≦) (｡♥‿♥｡) (づ￣³￣)づ (^_^) (^▽^) (｡◕‿◕｡) (╥﹏╥) (T_T) (¬_¬) (ง'̀-'́)ง (●'◡'●) (￣▽￣)"
    };
    KeyFont keyFont, borderFont;
    boolean borderMoving(){return rainbowBorderEnabled() && borderFont!=null && borderFont.moving();}
    void applyBorder(Paint paint,float w,float h,int fallback){paint.setShader(null);paint.setColor(fallback);paint.setAlpha(255);if(rainbowBorderEnabled() && borderFont!=null)borderFont.apply(paint,w/2,h/2,w,h,pref.getInt("borderDirection",0));}
    boolean borderVisible(View v){return screenInteractive&&imeWindowActive&&v.isAttachedToWindow()&&v.isShown()&&v.getWindowVisibility()==View.VISIBLE;}
    void loadAppearance(){appearance=ThemeStore.active(pref,inner());keyFont=new KeyFont(pref,"font",rainbowTextEnabled()?1:0);borderFont=pref.getBoolean("borderFollowFont",false)&&keyFont.mode!=0?keyFont:new KeyFont(pref,"border",1);String name=appearance==null?"":appearance.photo;if(!name.equals(loadedThemePhoto)||(themePhoto==null&&!name.isEmpty())){themePhoto=ThemeStore.photo(this,name);loadedThemePhoto=name;}}
    boolean rainbowBorderEnabled(){return appearance==null?pref.getBoolean("rainbowBorder",true):appearance.rainbowBorder;}
    boolean rainbowTextEnabled(){return ThemeStore.rainbowText(pref,appearance);}
    int themedKeyAlpha(){return appearance==null?255:Math.round(appearance.opacity*2.55f);}
    int backgroundColor(){if(appearance!=null)return ThemeStore.baseColor(appearance);if(pref.getBoolean("overrideBackground",false))return pref.getInt("customBackground",0xff202b40);int theme=pref.getInt("theme",0);return theme==1?0xffeeeeee:theme==2?pref.getInt("customBackground",0xff202b40):0xff12151b;}
    int keyFill(){if(appearance!=null)return ThemeStore.keyColor(appearance);if(pref.getBoolean("legacyCustomKeyEnabled",false))return pref.getInt("customKey",0xff34445a);int theme=pref.getInt("theme",0);return theme==1?Color.WHITE:theme==2?pref.getInt("customKey",0xff34445a):0xff252a32;}
    int readable(int bg){return (.299f*Color.red(bg)+.587f*Color.green(bg)+.114f*Color.blue(bg))>150?0xff161616:Color.WHITE;}
    int textColor(){return ThemeStore.fixedText(pref,appearance)?pref.getInt("customText",Color.WHITE):appearance!=null?ThemeStore.foreground(appearance):readable(keyFill());}
    int panelTextColor(){return readable(backgroundColor());}
    void feedback(View v){
        if(pref.getBoolean("sound",false)){android.media.AudioManager audio=(android.media.AudioManager)getSystemService(AUDIO_SERVICE);if(audio!=null)audio.playSoundEffect(android.media.AudioManager.FX_KEYPRESS_STANDARD,pref.getInt("soundVolume",60)/100f);}
        if(pref.getBoolean("vibration",false)&&android.provider.Settings.System.getInt(getContentResolver(),android.provider.Settings.System.HAPTIC_FEEDBACK_ENABLED,1)!=0){
            Vibrator vib=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(vib!=null&&vib.hasVibrator()){int ms=pref.getInt("vibrationMs",18);int amp=Math.max(1,Math.round(pref.getInt("vibrationStrength",50)*255/100f));vib.vibrate(VibrationEffect.createOneShot(ms,vib.hasAmplitudeControl()?amp:VibrationEffect.DEFAULT_AMPLITUDE));}
        }
    }

    void hintRow(String text,String hints,int h,float inset){
        String[] keys=text.codePoints().mapToObj(cp->new String(Character.toChars(cp))).toArray(String[]::new);
        LinearLayout l=row();root.addView(l,new LinearLayout.LayoutParams(-1,dp(h)));keyRows.add(l);
        if(inset>0)l.addView(new View(this),new LinearLayout.LayoutParams(0,1,inset));
        for(int i=0;i<keys.length;i++){String k=keys[i];String hint=i<hints.length()?hints.substring(i,i+1).trim():"";
            GlowKey g=add(l,k,k.equals("⇧")||k.equals("⌫")?1.25f:1,h,()->key(k));g.hint=hint;
            if(!hint.isEmpty()&&!k.equals("⌫")&&!k.equals("⇧"))g.setOnLongClickListener(v->{feedback(v);key(hint);return true;});
        }
        if(inset>0)l.addView(new View(this),new LinearLayout.LayoutParams(0,1,inset));
    }
    void letters(String s,int h){String[] a=s.codePoints().mapToObj(cp->new String(Character.toChars(cp))).toArray(String[]::new);float[] w=new float[a.length];Arrays.fill(w,1);bottom(a,w,h);}
    void bottom(String[] a,float[] w,int h){LinearLayout l=row();root.addView(l,new LinearLayout.LayoutParams(-1,dp(h)));keyRows.add(l);for(int i=0;i<a.length;i++){final String k=a[i];add(l,k,w[i],h,()->key(k));}}
    GlowKey add(LinearLayout l,String s,float weight,int height,Runnable r){GlowKey k=new GlowKey(s);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,weight);int gap=dp(pref.getInt("keyGap",2));p.setMargins(gap,gap,gap,gap);l.addView(k,p);k.setSoundEffectsEnabled(false);k.setOnClickListener(v->{feedback(v);r.run();});if(s.equals("⌫"))installRepeat(k,r);if(l.getParent()==root&&l.getLayoutParams().height<0)l.getLayoutParams().height=dp(height);return k;}
    void installRepeat(GlowKey k,Runnable action){
        final Handler handler=new Handler(Looper.getMainLooper());final int[] token={-1};final boolean[] held={false};
        final Runnable repeat=new Runnable(){public void run(){if(!held[0]||!k.isAttachedToWindow()||!isInputViewShown()||token[0]!=session){held[0]=false;return;}action.run();handler.postDelayed(this,Math.max(35,pref.getInt("repeatInterval",65)));}};
        Runnable stop=()->{held[0]=false;handler.removeCallbacks(repeat);k.setPressed(false);k.invalidate();};
        k.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){public void onViewAttachedToWindow(View v){}public void onViewDetachedFromWindow(View v){stop.run();}});
        k.setOnTouchListener((v,e)->{switch(e.getActionMasked()){case MotionEvent.ACTION_DOWN:stop.run();held[0]=true;token[0]=session;k.setPressed(true);k.invalidate();feedback(k);action.run();handler.postDelayed(repeat,pref.getInt("repeatDelay",350));return true;case MotionEvent.ACTION_MOVE:if(e.getX()<0||e.getY()<0||e.getX()>k.getWidth()||e.getY()>k.getHeight())stop.run();return true;case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:stop.run();return true;default:return true;}});
    }
    int hue(float x){if(!rainbowBorderEnabled())return pref.getInt("customBorder",0xff00e5ff);float speed=pref.getInt("speed",4);float phase=speed==0?0:(SystemClock.uptimeMillis()%(long)(20000/Math.max(1,speed)))/(20000f/Math.max(1,speed))*360f;return Color.HSVToColor(new float[]{(phase+x+360)%360,0.9f,pref.getInt("brightness",100)/100f});}
    int blend(int a,int b){return Color.rgb((Color.red(a)*3+Color.red(b))/4,(Color.green(a)*3+Color.green(b))/4,(Color.blue(a)*3+Color.blue(b))/4);}
    class GlowKey extends View {final String label;String hint="";final Paint p=new Paint(3);GlowKey(String s){super(RainbowIme.this);label=s;keyFont.prepare(p);setContentDescription(s);setFocusable(true);setClickable(true);}
      @Override protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();float line=dp(pref.getInt("width",2));RectF r=new RectF(line/2,line/2,w-line/2,h-line/2);float radius=dp(7);p.setStyle(Paint.Style.FILL);int fill=keyFill();p.setAlpha(255);if(appearance==null&&pref.getInt("theme",0)==0&&!pref.getBoolean("legacyCustomKeyEnabled",false))p.setShader(new LinearGradient(0,0,0,h,isPressed()?0xff5a6573:0xff404650,0xff101318,Shader.TileMode.CLAMP));else {p.setColor(isPressed()?blend(fill,readable(fill)):fill);p.setAlpha(isPressed()?Math.max(100,themedKeyAlpha()):themedKeyAlpha());}c.drawRoundRect(r,radius,radius,p);p.setShader(null);p.setAlpha(255);int color=hue((getLeft()/(float)Math.max(1,root.getWidth()))*300+getTop()*0.35f);if(pref.getBoolean("keys",true)){applyBorder(p,w,h,color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(line);c.drawRoundRect(r,radius,radius,p);p.setShader(null);p.setAlpha(255);}p.setStyle(Paint.Style.FILL);p.setColor(rainbowTextEnabled()&&pref.getBoolean("keys",true)?color:textColor());p.setTextAlign(Paint.Align.CENTER);p.setTextSize(dp((label.length()>4?12:label.length()>2?15:23)*pref.getInt("fontScale",100)/100f));float max=w-dp(6);if(p.measureText(label)>max&&max>0)p.setTextSize(p.getTextSize()*max/p.measureText(label));p.setTextSize(Math.min(p.getTextSize(),h*.65f));
          keyFont.apply(p,w/2,h/2,p.measureText(label),p.getTextSize());
          if(label.equals("↵")){
              float a=.85f*Math.min(w*.60f,h*.68f),cx=w/2,cy=h/2, left=cx-a*.5f,right=cx+a*.5f,mid=cy+a*.06f;
              keyFont.apply(p,cx,cy,a,a);
              p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(dp(2.3f)*.85f,a*.095f));p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
              Path arrow=new Path();arrow.moveTo(right,cy-a*.40f);arrow.lineTo(right,mid);arrow.lineTo(left,mid);arrow.moveTo(left+a*.37f,mid-a*.34f);arrow.lineTo(left,mid);arrow.lineTo(left+a*.37f,mid+a*.34f);c.drawPath(arrow,p);p.setStyle(Paint.Style.FILL);
          }else{
              c.drawText(label,w/2,h/2-(p.ascent()+p.descent())/2+(hint.isEmpty()?0:dp(2)),p);
              if(!hint.isEmpty()){p.setTextAlign(Paint.Align.RIGHT);p.setTextSize(Math.min(dp(10),h*.24f));p.setAlpha(keyFont.alpha*175/255);c.drawText(hint,w-dp(4),dp(3)-p.ascent(),p);p.setAlpha(255);p.setTextAlign(Paint.Align.CENTER);}
          }
          p.setShader(null);
          if((keyFont.moving() || (borderMoving()&&borderVisible(this)) || (pref.getInt("speed",4)>0&&(!smartPower()||(rainbowBorderEnabled()&&pref.getBoolean("keys",true)))))&&powerVisualsAllowed(this))postInvalidateOnAnimation();}
      @Override public boolean onTouchEvent(android.view.MotionEvent e){boolean b=super.onTouchEvent(e);invalidate();return b;}}
    void switchMode(Mode m){
        if(sensitive&&(m==Mode.HAND||m==Mode.GIF))return;
        if(gifSearching&&(m==Mode.LANG||m==Mode.INTL||m==Mode.MORE||m==Mode.EMOJI||m==Mode.GIF))return;
        if(primaryKeyboard(mode))auxiliaryReturn=mode;
        session++;stopSpeech();clearComposition();mode=m;
        if(!gifSearching&&primaryKeyboard(m)){
            if(m!=Mode.HAND){
                lastLetters=m;
                if(m==Mode.ZH)language=0;else if(m==Mode.EN)language=1;
            }
            if(!forcedEditorMode&&!sensitive){
                SharedPreferences.Editor edit=pref.edit().putString("lastPrimaryKeyboardMode",m.name());
                if(m!=Mode.HAND)edit.putInt("language",language);
                edit.apply();
            }
        }
        build();setInputView(keyboardHost);
    }
    void selectLanguage(int i){language=i;caps=false;switchMode(i==0?Mode.ZH:i==1?Mode.EN:Mode.INTL);}
    void toggleTranslation(){if(sensitive){Toast.makeText(this,"密碼欄不啟用翻譯",0).show();return;}session++;stopSpeech();clearComposition();if(translation==null)translation=new TranslationPanel(this);else closeTranslation();build();setInputView(keyboardHost);}
    void writeText(String s){resetPrediction();if(gifSearching){if(gifQuery.codePointCount(0,gifQuery.length())+s.codePointCount(0,s.length())<=50)gifQuery.append(s);updateGifQuery();return;}if(translation!=null&&!translation.editingMessage()){translation.append(s);return;}InputConnection ic=getCurrentInputConnection();if(ic!=null)ic.commitText(s,1);}
    void clearComposition(){resetPrediction();composing.setLength(0);InputConnection ic=getCurrentInputConnection();if(ic!=null)ic.finishComposingText();}
    void key(String k){if(k.equals("⌫")){deleteCurrent();return;}InputConnection ic=getCurrentInputConnection();if(ic==null)return;switch(k){case "←":case "→":case "↑":case "↓":case "行首":case "行尾":if(mode!=Mode.MORE){writeText(k);return;}if(translation==null||translation.editingMessage()){int code=k.equals("←")?KeyEvent.KEYCODE_DPAD_LEFT:k.equals("→")?KeyEvent.KEYCODE_DPAD_RIGHT:k.equals("↑")?KeyEvent.KEYCODE_DPAD_UP:k.equals("↓")?KeyEvent.KEYCODE_DPAD_DOWN:k.equals("行首")?KeyEvent.KEYCODE_MOVE_HOME:KeyEvent.KEYCODE_MOVE_END;ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));}return;case "全選":if(!sensitive&&(translation==null||translation.editingMessage()))ic.performContextMenuAction(android.R.id.selectAll);return;case "變音":switchMode(Mode.ACCENT);return;case "字母":switchMode(Mode.INTL);return;case "123":switchMode(Mode.NUM);return;case "符":switchMode(Mode.SYMBOL);return;case "返回":switchMode(auxiliaryReturn);return;case "中/英":case "注音":case "英文":case "手寫":switchMode(mode==Mode.ZH?Mode.EN:mode==Mode.EN&&!sensitive?Mode.HAND:Mode.ZH);return;case "abc":switchMode(Mode.EN);return;case "⇧":caps=!caps;build();setInputView(keyboardHost);return;case "↵":if(composing.length()>0){commitBest();return;}resetPrediction();if(gifSearching){submitGifSearch();return;}if(translation!=null&&!translation.editingMessage()){translation.translate();return;}if(!sendDefaultEditorAction(true))ic.commitText("\n",1);return;case "空白":case " ":if(composing.length()>0){commitBest();}else writeText(" ");return;default:if(mode==Mode.ZH&&k.length()==1&&"ㄅㄆㄇㄈㄉㄊㄋㄌㄍㄎㄏㄐㄑㄒㄓㄔㄕㄖㄗㄘㄙㄧㄨㄩㄚㄛㄜㄝㄞㄟㄠㄡㄢㄣㄤㄥㄦˊˇˋ˙".contains(k)){if(composing.length()<20)composing.append(k);refreshCandidates();}else{if(composing.length()>0){if(!commitBest())return;}writeText(k);}}}
    void deleteCurrent(){resetPrediction();if(composing.length()>0){composing.deleteCharAt(composing.length()-1);refreshCandidates();return;}if(gifSearching){if(gifQuery.length()>0){int end=gifQuery.length();gifQuery.delete(gifQuery.offsetByCodePoints(end,-1),end);updateGifQuery();}return;}if(translation!=null&&!translation.editingMessage()){translation.backspace();return;}InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        // Office editors may accept an InputConnection deletion request without applying it.
        // Choose only one deletion path per press to avoid deleting two characters.
        EditorInfo editor=getCurrentInputEditorInfo();
        String pkg=editor==null?"":editor.packageName;
        if("com.microsoft.office.excel".equals(pkg)||"com.microsoft.office.officehubrow".equals(pkg)||"com.microsoft.office.officehub".equals(pkg)){
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);return;
        }
        if(selectionStart>=0&&selectionEnd>=0&&selectionStart!=selectionEnd){if(ic.commitText("",1)){selectionEnd=selectionStart=Math.min(selectionStart,selectionEnd);return;}}
        if(!ic.deleteSurroundingTextInCodePoints(1,0)){ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DEL));ic.sendKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_DEL));}}
    void commit(String s){writeText(s);composing.setLength(0);refreshCandidates();}
    void openGif(){
        if(sensitive||translation!=null){Toast.makeText(this,"請先離開密碼欄或翻譯面板",0).show();return;}
        gifReturn=primaryKeyboard(mode)?mode:primaryKeyboard(auxiliaryReturn)?auxiliaryReturn:preferredKeyboardMode();
        gifQuery.setLength(0);switchMode(Mode.GIF);
    }
    void startGifSearch(){if(mode!=Mode.GIF)return;gifSearching=true;switchMode(Mode.ZH);}
    void startGifVoice(boolean ai){if(mode!=Mode.GIF||sensitive)return;startGifSearch();if(ai)qwen();else voice();}
    void finishGifVoice(String text){if(!gifSearching||sensitive||!isInputViewShown())return;composing.setLength(0);gifQuery.setLength(0);String q=text.trim();int count=q.codePointCount(0,q.length());if(count>50)q=q.substring(0,q.offsetByCodePoints(0,50));gifQuery.append(q);stopSpeech();submitGifSearch();}
    void updateGifQuery(){if(gifQueryLabel!=null)gifQueryLabel.setText("GIF："+(gifQuery.length()==0?"輸入搜尋文字":gifQuery.toString()));}
    void submitGifSearch(){if(!gifSearching)return;if(composing.length()>0&&!commitBest())return;gifSearching=false;switchMode(Mode.GIF);}
    void exitGif(){gifSearching=false;gifQuery.setLength(0);switchMode(gifReturn);}
    void resetPrediction(){
        predictionContext="";predictionExpected=-1;
        if(showingPrediction){showingPrediction=false;if(candidates!=null){candidates.removeAllViews();candidateVisibility(false);}}
    }
    boolean predictionAllowed(){
        EditorInfo e=getCurrentInputEditorInfo();
        return !sensitive&&!gifSearching&&translation==null&&(mode==Mode.ZH||mode==Mode.HAND)&&pref.getBoolean("chinesePrediction",true)
                &&e!=null&&(e.inputType&InputType.TYPE_MASK_CLASS)==InputType.TYPE_CLASS_TEXT
                &&(e.imeOptions&EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)==0
                &&(e.inputType&InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS)==0;
    }
    String hanTail(String text){
        int start=text.length(),count=0;
        while(start>0&&count<3){int cp=text.codePointBefore(start);if(Character.UnicodeScript.of(cp)!=Character.UnicodeScript.HAN)break;start-=Character.charCount(cp);count++;}
        return text.substring(start);
    }
    void commitChineseCandidate(String word){
        if(!predictionAllowed()){commit(word);return;}
        InputConnection ic=getCurrentInputConnection();if(ic==null)return;
        String next=hanTail(predictionContext+word);
        int start=selectionStart>=0&&selectionEnd>=0?Math.min(selectionStart,selectionEnd):-1;
        if(predictionExpected>=0&&selectionStart==selectionEnd&&predictionExpected>=selectionStart)start=predictionExpected;
        if(!ic.commitText(word,1)){resetPrediction();return;}
        composing.setLength(0);predictionContext=next;predictionExpected=start<0?-1:start+word.length();
        showPredictions();
    }
    void showPredictions(){
        if(candidates==null)return;
        candidates.removeAllViews();showingPrediction=false;
        ZhuyinLexicon l=lexicon;
        List<String> words=predictionAllowed()&&l!=null&&!predictionContext.isEmpty()?l.predict(predictionContext):Collections.emptyList();
        if(words.isEmpty()){candidateVisibility(false);return;}
        TextView back=new TextView(this);back.setText("☰");back.setTextColor(panelTextColor());back.setTextSize(20);back.setGravity(Gravity.CENTER);back.setContentDescription("返回功能工具列");back.setPadding(dp(10),0,dp(10),0);candidates.addView(back,new LinearLayout.LayoutParams(-2,-1));back.setSoundEffectsEnabled(false);back.setOnClickListener(v->{feedback(v);resetPrediction();});
        for(String word:words)candidate(word);
        showingPrediction=true;candidateVisibility(true);
    }
    void candidateVisibility(boolean showing){
        if(tools!=null)tools.setVisibility(showing?View.GONE:View.VISIBLE);
        if(candidateScroll!=null){candidateScroll.setVisibility(showing?View.VISIBLE:View.GONE);if(showing)candidateScroll.scrollTo(0,0);}
    }
    void clearHandCandidates(){if(mode==Mode.HAND&&candidates!=null){showingPrediction=false;candidates.removeAllViews();candidateVisibility(false);}}
    void showHandCandidates(List<String> words,java.util.function.Consumer<String> selected){
        if(mode!=Mode.HAND||candidates==null)return;showingPrediction=false;candidates.removeAllViews();
        for(String word:words){TextView t=new TextView(this);t.setText(word);t.setTextColor(panelTextColor());t.setTextSize(21);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),0,dp(12),0);candidates.addView(t,new LinearLayout.LayoutParams(-2,-1));t.setSoundEffectsEnabled(false);t.setOnClickListener(v->{feedback(v);selected.accept(word);});}
        candidateVisibility(!words.isEmpty());
    }
    void refreshCandidates(){if(candidates==null||mode==Mode.HAND)return;showingPrediction=false;candidates.removeAllViews();String z=composing.toString();candidateVisibility(!z.isEmpty()&&mode==Mode.ZH);if(z.isEmpty()||mode!=Mode.ZH)return;for(String word:zhuyinCandidates(z))candidate(word);candidate(z);}
    List<String> zhuyinCandidates(String z){ZhuyinLexicon l=lexicon;if(l!=null)return l.lookup(z);String s=dict.get(z);if(s==null)s=dict.get(z.replaceAll("[ˊˇˋ˙]",""));ArrayList<String> out=new ArrayList<>();if(s!=null)s.codePoints().forEach(cp->out.add(new String(Character.toChars(cp))));return out;}
    boolean commitBest(){List<String> options=zhuyinCandidates(composing.toString());if(options.isEmpty())return false;commitChineseCandidate(options.get(0));return true;}
    void candidate(String s){TextView t=new TextView(this);t.setText(s);t.setTextSize(20);t.setGravity(Gravity.CENTER);t.setTextColor(panelTextColor());t.setPadding(dp(12),0,dp(12),0);candidates.addView(t,new LinearLayout.LayoutParams(-2,-1));t.setSoundEffectsEnabled(false);t.setOnClickListener(v->{feedback(v);commitChineseCandidate(s);});}
    void qwen(){
        if(!canVoice())return;
        EditorInfo editorInfo=getCurrentInputEditorInfo();
        if(editorInfo!=null&&(editorInfo.imeOptions&EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING)!=0){
            Toast.makeText(this,"此文字欄不啟用 AI 語音",Toast.LENGTH_SHORT).show();return;
        }
        if(qwenVoice!=null){
            if(voicePanel!=null&&voicePanel.listening){qwenVoice.end();voicePanel.listening=false;voicePanel.waiting=true;voicePanel.status.setText("AI 語音：本機辨識中…");}
            else stopSpeech();
            return;
        }
        if(!QwenVoice.ready(this)){Toast.makeText(this,"請先至齒輪設定下載 AI 語音模型（約240MB）",Toast.LENGTH_LONG).show();return;}
        if(QwenVoice.running.get()){Toast.makeText(this,"上一段 AI 語音尚在處理",Toast.LENGTH_SHORT).show();return;}
        stopSpeech();
        final VoicePanel p=panel();
        final QwenVoice v=new QwenVoice();qwenVoice=v;
        final int token=session;
        final TranslationPanel target=translation;
        final boolean message=target==null||target.editingMessage();
        final Handler main=new Handler(Looper.getMainLooper());
        final boolean traditional=pref.getBoolean("qwenTraditional",true);
        final boolean autoInsert=pref.getBoolean("aiAutoInsert",false);
        final int silence=Math.max(1,Math.min(10,pref.getInt("aiSilence",2)));
        final int duration=pref.getInt("aiDuration",30);
        final boolean reuse=pref.getBoolean("aiReuseModel",true);
        final int initialStart=selectionStart,initialEnd=selectionEnd;
        p.listening=true;p.status.setText("AI 語音：準備錄音…（停頓"+silence+"秒自動結束）");
        v.record(getApplicationContext(),traditional,silence,duration,reuse,
            status->main.post(()->{
                if(qwenVoice==v&&voicePanel==p&&session==token&&isInputViewShown()){
                    if(status.contains("辨識中")){p.listening=false;p.waiting=true;}
                    p.status.setText(status);
                }
            }),
            (result,error)->main.post(()->{
                if(qwenVoice!=v||voicePanel!=p||session!=token||sensitive||!isInputViewShown())return;
                p.listening=false;p.waiting=false;
                if(error!=null){qwenVoice=null;p.status.setText(error+"｜再按 AI 重試");return;}
                if(translation!=target||(target!=null&&target.editingMessage()!=message)){stopSpeech();return;}
                // Never automatically write into a different editor or a moved selection.
                if(gifSearching){finishGifVoice(result);return;}
                if(autoInsert&&initialStart>=0&&initialEnd>=0&&selectionStart==initialStart&&selectionEnd==initialEnd&&getCurrentInputConnection()!=null&&(target==null||message)){
                    commit(result);stopSpeech();return;
                }
                p.status.setText(autoInsert?"AI 語音完成｜編輯位置需確認，點文字插入":"AI 語音完成｜點文字插入，再按 AI 取消");
                p.partial(result);p.preview.setMaxLines(4);p.preview.setOnClickListener(view->{
                    if(qwenVoice==v&&voicePanel==p&&session==token&&!sensitive&&isInputViewShown()&&translation==target&&(target==null||target.editingMessage()==message)){
                        commit(result);stopSpeech();
                    }
                });
            }));
    }
    void releaseGoogle(){if(googleSession!=null){GoogleSession g=googleSession;googleSession=null;g.clearTimers();}releaseGoogleRecognizer();}
    void releaseGoogleRecognizer(){speechGeneration++;if(speech!=null){SpeechRecognizer x=speech;speech=null;try{x.cancel();}catch(RuntimeException ignored){}try{x.destroy();}catch(RuntimeException ignored){}}}
    void stopSpeech(){if(qwenVoice!=null){qwenVoice.cancel();qwenVoice=null;}releaseGoogle();if(voicePanel!=null){if(voicePanel.getParent() instanceof ViewGroup)((ViewGroup)voicePanel.getParent()).removeView(voicePanel);voicePanel=null;}}
    boolean canVoice(){if(sensitive||!isInputViewShown()){return false;}if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){Toast.makeText(this,"請先在設定頁授予麥克風權限",0).show();return false;}return true;}
    VoicePanel panel(){if(voicePanel==null){stopSpeech();voicePanel=new VoicePanel();root.addView(voicePanel,0,new LinearLayout.LayoutParams(-1,-2));}return voicePanel;}
    class VoicePanel extends LinearLayout{
        final TextView status,preview;boolean listening=false,waiting=false;
        VoicePanel(){super(RainbowIme.this);setOrientation(VERTICAL);setPadding(dp(4),dp(2),dp(4),dp(2));status=new TextView(RainbowIme.this);status.setTextColor(panelTextColor());status.setTextSize(12);addView(status,new LinearLayout.LayoutParams(-1,-2));preview=new TextView(RainbowIme.this);preview.setTextColor(panelTextColor());preview.setTextSize(15);preview.setMaxLines(2);preview.setVisibility(GONE);addView(preview,new LinearLayout.LayoutParams(-1,-2));}
        void partial(String text){preview.setText(text);preview.setVisibility(text.isEmpty()?GONE:VISIBLE);}
        void result(String text){listening=false;waiting=false;if(text==null||text.trim().isEmpty()){error("未辨識到文字，請再按 Google 麥克風");return;}if(gifSearching){finishGifVoice(text);return;}commit(text);stopSpeech();}
        void error(String message){releaseGoogle();listening=false;waiting=false;preview.setText("");preview.setVisibility(GONE);status.setText(message);}
    }
    // Resolve recognition locale from the active input target, not the last letter keyboard.
    String googleVoiceLanguage(){
        if(gifSearching)return mode==Mode.EN?"en-US":"zh-TW";
        if(translation!=null&&!translation.editingMessage())return translation.voiceLanguage();
        if(mode==Mode.HAND||mode==Mode.ZH)return "zh-TW";
        if(mode==Mode.EN)return "en-US";
        return InternationalLayouts.TAGS[language];
    }
    // TEST40: bounded, user-initiated Google speech session; only restart after
    // a terminal callback. Keep confirmed segments in memory until insertion.
    void voice(){
        if(!canVoice()||!screenInteractive||!imeWindowActive)return;
        if(googleSession!=null){googleSession.requestStop();return;}
        if(qwenVoice!=null)stopSpeech();
        stopSpeech();
        VoicePanel p=panel();
        ComponentName google=null;
        for(ResolveInfo ri:getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE),0)){
            if(ri.serviceInfo!=null&&(ri.serviceInfo.packageName.equals("com.google.android.googlequicksearchbox")||ri.serviceInfo.packageName.equals("com.google.android.tts"))){
                google=new ComponentName(ri.serviceInfo.packageName,ri.serviceInfo.name);break;
            }
        }
        if(google==null){p.error("未找到可用 Google 語音服務");return;}
        GoogleSession g=new GoogleSession(p,google);
        googleSession=g;g.begin();
    }
    private final class GoogleSession {
        final VoicePanel p;
        final ComponentName service;
        final int editor=session,initialStart=selectionStart,initialEnd=selectionEnd;
        final TranslationPanel target=translation;
        final boolean message=target==null||target.editingMessage(),gif=gifSearching;
        final String locale=googleVoiceLanguage();
        final boolean continuous=!gif&&pref.getBoolean("googleContinuousSafe",false);
        final boolean useSilenceHints=pref.getBoolean("googleSilenceHints",false);
        final int silence=Math.max(2000,Math.min(15000,pref.getInt("voiceSilence",8000)));
        final int duration=Math.max(30,Math.min(120,pref.getInt("googleDuration",120)));
        final StringBuilder confirmed=new StringBuilder();
        // TEST40: preserve distinct phrases across recognizer snapshot resets.
        final GooglePhraseBuffer phraseBuffer=new GooglePhraseBuffer();
        String roundPartial="";
        final long deadline=SystemClock.elapsedRealtime()+duration*1000L;
        long idleUntil=SystemClock.elapsedRealtime()+silence;
        boolean inSpeech=false,awaiting=false,stopping=false,heard=false;
        int attempts=0;
        final Runnable restart=()->startRound();
        final Runnable idle=()->checkIdle();
        final Runnable limit=()->{if(googleSession==this){if(active())requestStop();else stopSpeech();}};
        final Runnable resultTimeout=()->{if(googleSession==this){if(active())finish("Google 回傳逾時");else stopSpeech();}};
        GoogleSession(VoicePanel p,ComponentName service){this.p=p;this.service=service;}
        boolean sameTarget(){return session==editor&&translation==target&&gifSearching==gif&&(target==null||target.editingMessage()==message)&&locale.equals(googleVoiceLanguage());}
        boolean active(){return googleSession==this&&voicePanel==p&&p.getParent()==root&&!sensitive&&screenInteractive&&imeWindowActive&&isInputViewShown()&&sameTarget();}
        void clearTimers(){googleHandler.removeCallbacks(restart);googleHandler.removeCallbacks(idle);googleHandler.removeCallbacks(limit);googleHandler.removeCallbacks(resultTimeout);}
        void begin(){
            p.listening=true;p.waiting=false;
            // Reserve the same area for status and partial results throughout a session.
            p.status.setSingleLine(true);p.status.setEllipsize(android.text.TextUtils.TruncateAt.END);
            p.preview.setMinLines(2);p.preview.setMaxLines(2);p.preview.setEllipsize(android.text.TextUtils.TruncateAt.END);
            p.preview.setVisibility(View.INVISIBLE);
            p.preview.setOnClickListener(v->{
                if(active()&&!gif&&(!roundPartial.isEmpty()||confirmed.length()>0))finish("手動插入已辨識文字");
            });
            googleHandler.postDelayed(limit,duration*1000L);
            startRound();
        }
        void scheduleIdle(){
            googleHandler.removeCallbacks(idle);
            if(continuous&&!inSpeech&&!awaiting&&!stopping)
                googleHandler.postDelayed(idle,Math.max(1,idleUntil-SystemClock.elapsedRealtime()));
        }
        void checkIdle(){
            if(!active()){if(googleSession==this)stopSpeech();return;}
            if(!inSpeech&&!awaiting&&SystemClock.elapsedRealtime()>=idleUntil)requestStop();
            else scheduleIdle();
        }
        void startRound(){
            if(!active()){if(googleSession==this)stopSpeech();return;}
            if(stopping||SystemClock.elapsedRealtime()>=deadline||attempts>=20){finish("語音結束");return;}
            if(continuous&&attempts>0&&SystemClock.elapsedRealtime()>=idleUntil){finish("停頓時間已到");return;}
            releaseGoogleRecognizer();
            final int token=speechGeneration;
            attempts++;inSpeech=false;awaiting=false;heard=false;roundPartial="";phraseBuffer.reset();
            p.listening=true;p.waiting=false;
            p.status.setText(continuous?"Google 連續語音：請說話（再按停止）":"Google 語音：請說話（再按停止）");
            showPartial("");
            try{
                speech=SpeechRecognizer.createSpeechRecognizer(RainbowIme.this,service);
                speech.setRecognitionListener(new RecognitionListener(){
                    boolean valid(){
                        if(token!=speechGeneration||googleSession!=GoogleSession.this)return false;
                        if(!active()){stopSpeech();return false;}
                        return true;
                    }
                    public void onReadyForSpeech(Bundle b){if(valid()&&!stopping&&!awaiting)p.status.setText(continuous?"Google 連續語音：請說話（再按停止）":"Google 語音：請說話（再按停止）");}
                    public void onBeginningOfSpeech(){if(valid()&&!stopping){if(continuous&&awaiting){phraseBuffer.markBoundary();awaiting=false;googleHandler.removeCallbacks(resultTimeout);}if(!awaiting){heard=true;inSpeech=true;googleHandler.removeCallbacks(idle);}}}
                    public void onRmsChanged(float f){}
                    public void onBufferReceived(byte[] b){}
                    public void onEndOfSpeech(){
                        if(!valid())return;
                        if(awaiting)return; // Do not repeatedly postpone the final-result timeout.
                        if(continuous)phraseBuffer.markBoundary();
                        if(heard&&!stopping)idleUntil=SystemClock.elapsedRealtime()+silence;
                        inSpeech=false;awaiting=true;googleHandler.removeCallbacks(idle);
                        p.status.setText("Google 語音：等待本段辨識…");
                        googleHandler.removeCallbacks(resultTimeout);googleHandler.postDelayed(resultTimeout,4000);
                    }
                    public void onError(int e){
                        if(!valid())return;
                        // Never restart on an empty or failed recognition; prevents repeated mic toggles.
                        terminal("",false,(e==SpeechRecognizer.ERROR_NO_MATCH||e==SpeechRecognizer.ERROR_SPEECH_TIMEOUT)?"未辨識到文字":"Google 語音結束（"+e+"）");
                    }
                    public void onResults(Bundle b){
                        if(!valid())return;
                        ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        terminal(a==null||a.isEmpty()?"":a.get(0),true,"");
                    }
                    public void onPartialResults(Bundle b){
                        if(!valid())return;
                        ArrayList<String> a=b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                        if(a!=null&&!a.isEmpty()&&!a.get(0).trim().isEmpty()){
                            heard=true;
                            if(!awaiting&&!stopping){inSpeech=true;googleHandler.removeCallbacks(idle);}
                            String snapshot=a.get(0).trim();
                            if(continuous){phraseBuffer.accept(snapshot,SystemClock.elapsedRealtime(),false);roundPartial=phraseBuffer.text();}else roundPartial=snapshot;
                            showPartial(roundPartial);
                        }
                    }
                    public void onEvent(int i,Bundle b){}
                });
                Intent i=new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE,locale);
                i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS,true);
                // Native timing is the compatibility default. These hints are optional
                // because Google may ignore them or behave unexpectedly on some devices.
                if(useSilenceHints){
                    i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,silence);
                    i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS,silence);
                }
                speech.startListening(i);scheduleIdle();
            }catch(RuntimeException ex){finish("Google 語音無法啟動");}
        }
        String join(String a,String b){
            if(a.isEmpty())return b;
            if(b.isEmpty())return a;
            int left=a.codePointBefore(a.length()),right=b.codePointAt(0);
            boolean space=Character.isLetterOrDigit(left)&&Character.isLetterOrDigit(right)
                &&Character.UnicodeScript.of(left)==Character.UnicodeScript.LATIN
                &&Character.UnicodeScript.of(right)==Character.UnicodeScript.LATIN;
            return a+(space?" ":"")+b;
        }
        void showPartial(String part){String display=join(confirmed.toString(),part);p.preview.setText(display);p.preview.setVisibility(display.isEmpty()?View.INVISIBLE:View.VISIBLE);}
        void terminal(String text,boolean retry,String reason){
            googleHandler.removeCallbacks(resultTimeout);googleHandler.removeCallbacks(idle);
            String result=text==null?"":text.trim();
            if(!result.isEmpty()){
                if(continuous){phraseBuffer.accept(result,SystemClock.elapsedRealtime(),true);result=phraseBuffer.text();}
                String next=join(confirmed.toString(),result);confirmed.setLength(0);confirmed.append(next);
                roundPartial="";phraseBuffer.reset(); // Merged final supersedes this round.
                if(!awaiting&&!stopping)idleUntil=SystemClock.elapsedRealtime()+silence;
            }
            inSpeech=false;awaiting=false;releaseGoogleRecognizer();
            if(!continuous||stopping||!retry||result.isEmpty()||SystemClock.elapsedRealtime()>=idleUntil||SystemClock.elapsedRealtime()>=deadline){
                finish(reason.isEmpty()?"語音完成":reason);return;
            }
            p.listening=true;p.waiting=false;p.status.setText("Google 連續語音：接續收音中…（再按停止）");
            googleHandler.postDelayed(restart,800);scheduleIdle();
        }
        void requestStop(){
            if(!active()){stopSpeech();return;}
            if(stopping)return;
            stopping=true;googleHandler.removeCallbacks(restart);googleHandler.removeCallbacks(idle);
            p.listening=false;p.waiting=true;p.status.setText("Google 語音：辨識中…");
            if(speech==null){finish("語音完成");return;}
            try{
                boolean alreadyEnded=awaiting;awaiting=true;
                googleHandler.removeCallbacks(resultTimeout);googleHandler.postDelayed(resultTimeout,3000);
                if(!alreadyEnded)speech.stopListening();
            }catch(RuntimeException ex){finish("Google 語音已停止");}
        }
        void finish(String reason){
            if(!active()){if(googleSession==this)stopSpeech();return;}
            boolean fallback=!gif&&!roundPartial.isEmpty();
            String text=join(confirmed.toString(),fallback?roundPartial:"");
            releaseGoogle();p.listening=false;p.waiting=false;
            p.preview.setOnClickListener(null);
            if(text.isEmpty()){p.error(reason+"｜請再按 Google");p.preview.setVisibility(View.INVISIBLE);return;}
            if(gif){finishGifVoice(text);return;}
            boolean stable=(initialStart<0||initialEnd<0||selectionStart<0||selectionEnd<0)|| (selectionStart==initialStart&&selectionEnd==initialEnd);
            if(((target!=null&&!message)||stable)&&insertText(text)){
                stopSpeech();return;
            }
            p.status.setText(fallback?"Google 暫時結果｜點文字插入":"Google 語音完成｜點文字插入");
            p.partial(text);
            p.preview.setOnClickListener(v->{
                if(voicePanel==p&&p.getParent()==root&&screenInteractive&&imeWindowActive&&!sensitive&&isInputViewShown()&&sameTarget()){
                    if(insertText(text))stopSpeech();
                    else p.status.setText("插入未成功｜請確認輸入欄，再點文字");
                }
            });
        }
        boolean insertText(String text){
            if(!sameTarget()||sensitive||!screenInteractive||!imeWindowActive||!isInputViewShown())return false;
            if(target!=null&&!message){commit(text);return true;}
            InputConnection ic=getCurrentInputConnection();
            if(ic==null)return false;
            try{if(!ic.commitText(text,1))return false;}catch(RuntimeException ex){return false;}
            resetPrediction();composing.setLength(0);refreshCandidates();return true;
        }
    }
}
