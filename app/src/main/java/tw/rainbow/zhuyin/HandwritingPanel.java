package tw.rainbow.zhuyin;

import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.vision.digitalink.recognition.*;
import java.util.ArrayList;

/** Explicit model download; only strokes drawn in this IME panel are recognized. */
final class HandwritingPanel extends LinearLayout {
    private final RainbowIme ime;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final TextView status;
    private final LinearLayout results;
    private final Pad pad;
    private DigitalInkRecognitionModel model;
    private DigitalInkRecognizer recognizer;
    private boolean ready, disposed, downloading;
    private int revision;
    private final int session;
    private final Runnable autoRecognize=()->recognize();
    HandwritingPanel(RainbowIme ime) {
        super(ime); this.ime=ime; session=ime.session; setOrientation(VERTICAL);
        LinearLayout tools=ime.row(); addView(tools,new LayoutParams(-1,ime.dp(34)));
        ime.add(tools,"Google 手寫",2,38,()->prepare(true));
        status=new TextView(ime);status.setTextColor(ime.panelTextColor());status.setTextSize(13);status.setGravity(Gravity.CENTER);addView(status,new LayoutParams(-1,ime.dp(21)));
        HorizontalScrollView scroll=new HorizontalScrollView(ime);results=ime.row();scroll.addView(results);addView(scroll,new LayoutParams(-1,ime.dp(35)));
        // Independent foldable handwriting sizes, preserving the legacy outer setting.
        boolean inner=ime.inner();
        int scale=ime.pref.getInt(inner?"handHeightInner":"handHeightOuter",ime.pref.getInt("handHeight",130));
        int requested=Math.round((inner?290:225)*scale/100f);
        int limit=ime.getResources().getConfiguration().screenHeightDp-(ime.translation!=null?355:215);
        pad=new Pad();addView(pad,new LayoutParams(-1,ime.dp(Math.max(85,Math.min(requested,limit)))));
        LinearLayout controls=ime.row();addView(controls,new LayoutParams(-1,ime.dp(40)));
        ime.add(controls,"清除",1,40,()->clear());ime.add(controls,"退一筆",1,40,()->{pad.undo();changed();});ime.add(controls,"辨識",1,40,()->recognize());ime.add(controls,"下載模型",1.5f,40,()->prepare(true));
        prepare(false);
    }
    private boolean active(){return !disposed && session==ime.session && !ime.sensitive && ime.mode==RainbowIme.Mode.HAND;}
    private void prepare(boolean allowDownload){
        if(!active()||downloading)return;
        try {
            if(model==null){DigitalInkRecognitionModelIdentifier id=DigitalInkRecognitionModelIdentifier.fromLanguageTag("zh-Hani-TW");if(id==null){status.setText("找不到台灣中文手寫模型");return;} model=DigitalInkRecognitionModel.builder(id).build();}
            if(ready){status.setText("Google 繁體手寫已就緒");return;}
            status.setText("檢查手寫模型…");
            RemoteModelManager.getInstance().isModelDownloaded(model).addOnSuccessListener(found->{if(!active())return;if(found){initRecognizer();}else if(allowDownload){download();}else status.setText("首次使用請點下載模型（需網路）");}).addOnFailureListener(e->{if(active())status.setText("模型檢查失敗，請重試");});
        } catch(Exception e){status.setText("手寫引擎初始化失敗");}
    }
    private void download(){if(downloading)return;downloading=true;status.setText("下載 Google 台灣中文模型中…");RemoteModelManager.getInstance().download(model,new DownloadConditions.Builder().build()).addOnSuccessListener(v->{downloading=false;if(active())initRecognizer();}).addOnFailureListener(e->{downloading=false;if(active())status.setText("下載失敗，請確認網路後重試");});}
    private void initRecognizer(){try{if(recognizer==null)recognizer=DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build());ready=true;status.setText("Google 繁體手寫：請書寫");if(!pad.strokes.isEmpty())recognize();}catch(RuntimeException e){status.setText("無法啟動手寫模型");}}
    private void changed(){revision++;results.removeAllViews();handler.removeCallbacks(autoRecognize);if(ready&&!pad.strokes.isEmpty())handler.postDelayed(autoRecognize,ime.pref.getInt("handIdle",800));}
    private void clear(){pad.reset();changed();status.setText(ready?"Google 繁體手寫：請書寫":"請先下載手寫模型");}
    private void recognize(){
        if(!active()||pad.current!=null)return;
        handler.removeCallbacks(autoRecognize);if(!ready||recognizer==null){status.setText("請先下載手寫模型");return;}if(pad.strokes.isEmpty())return;
        Ink.Builder builder=Ink.builder();for(ArrayList<Ink.Point> points:pad.strokes){Ink.Stroke.Builder stroke=Ink.Stroke.builder();for(Ink.Point point:points)stroke.addPoint(point);builder.addStroke(stroke.build());}
        final int token=++revision;status.setText("辨識中…");results.removeAllViews();
        recognizer.recognize(builder.build()).addOnSuccessListener(r->{if(!active()||token!=revision)return;status.setText(r.getCandidates().isEmpty()?"未辨識，請重寫":"請選擇候選字");if(!r.getCandidates().isEmpty()&&ime.pref.getBoolean("handAutoClear",true))pad.reset();int count=0;for(var c:r.getCandidates()){if(count++>=10)break;String word=c.getText();TextView t=new TextView(ime);t.setText(word);t.setTextColor(ime.panelTextColor());t.setTextSize(23);t.setGravity(Gravity.CENTER);t.setPadding(ime.dp(14),0,ime.dp(14),0);results.addView(t,new LayoutParams(-2,-1));t.setOnClickListener(v->{if(active()&&token==revision){ime.commit(word);clear();}});}}).addOnFailureListener(e->{if(active()&&token==revision)status.setText("辨識失敗，請重試");});
    }
    void dispose(){disposed=true;revision++;handler.removeCallbacksAndMessages(null);pad.reset();results.removeAllViews();if(recognizer!=null){recognizer.close();recognizer=null;}}
    private final class Pad extends View {
        final ArrayList<ArrayList<Ink.Point>> strokes=new ArrayList<>();final ArrayList<Path> paths=new ArrayList<>();
        ArrayList<Ink.Point> current;Path path;float x,y;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Pad(){super(ime);setBackgroundColor(ime.keyFill());setContentDescription("手寫區");}
        void reset(){strokes.clear();paths.clear();current=null;path=null;invalidate();}
        void undo(){if(!strokes.isEmpty()){strokes.remove(strokes.size()-1);paths.remove(paths.size()-1);}invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(ime.dp(ime.pref.getInt("inkWidth",5)));for(int i=0;i<paths.size();i++){paint.setColor(color(i));c.drawPath(paths.get(i),paint);}if(path!=null){paint.setColor(color(paths.size()));c.drawPath(path,paint);}if(paths.isEmpty()&&path==null){paint.setStyle(Paint.Style.FILL);paint.setColor(ime.readable(ime.keyFill()));paint.setTextSize(ime.dp(19));paint.setTextAlign(Paint.Align.CENTER);c.drawText("在此手寫繁體中文",getWidth()/2f,getHeight()/2f,paint);}float line=ime.dp(ime.pref.getInt("handBorder",4));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(line);paint.setShader(new SweepGradient(getWidth()/2f,getHeight()/2f,new int[]{ime.hue(0),ime.hue(60),ime.hue(120),ime.hue(180),ime.hue(240),ime.hue(300),ime.hue(0)},null));c.drawRoundRect(line/2,line/2,getWidth()-line/2,getHeight()-line/2,ime.dp(8),ime.dp(8),paint);paint.setShader(null);if(ime.pref.getInt("speed",4)>0&&ime.pref.getBoolean("rainbowBorder",true))postInvalidateDelayed(45);}
        int color(int i){return Color.HSVToColor(new float[]{ime.pref.getBoolean("inkRainbow",true)?(i*55+180)%360:ime.pref.getInt("inkHue",180),.85f,1f});}
        void point(float a,float b,long time){current.add(Ink.Point.create(a,b,time));path.lineTo(a,b);x=a;y=b;}
        @Override public boolean onTouchEvent(MotionEvent e){if(!active())return false;switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN: if(strokes.size()>=128)clear();handler.removeCallbacks(autoRecognize);revision++;results.removeAllViews();current=new ArrayList<>();path=new Path();path.moveTo(e.getX(),e.getY());point(e.getX(),e.getY(),e.getEventTime());path.lineTo(x+.01f,y+.01f);break;
            case MotionEvent.ACTION_MOVE: if(current!=null&&current.size()<8192){for(int i=0;i<e.getHistorySize()&&current.size()<8192;i++)point(e.getHistoricalX(i),e.getHistoricalY(i),e.getHistoricalEventTime(i));point(e.getX(),e.getY(),e.getEventTime());}break;
            case MotionEvent.ACTION_UP: if(current!=null){point(e.getX(),e.getY(),e.getEventTime());strokes.add(current);paths.add(path);current=null;path=null;changed();performClick();}break;
            case MotionEvent.ACTION_CANCEL:current=null;path=null;changed();break;
            default:return true;
        }invalidate();return true;}
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
