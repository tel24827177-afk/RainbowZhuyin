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
    // Candidates share the IME toolbar slot.
    private final Pad pad;
    private DigitalInkRecognitionModel model;
    private DigitalInkRecognizer recognizer;
    private boolean ready, disposed, downloading;
    private int revision;
    private final int session;
    private final Runnable autoRecognize=()->recognize();
    HandwritingPanel(RainbowIme ime) {
        super(ime); this.ime=ime; session=ime.session; setOrientation(VERTICAL);
        status=new TextView(ime);status.setTextColor(ime.panelTextColor());status.setTextSize(13);status.setGravity(Gravity.CENTER);status.setVisibility(GONE);addView(status,new LayoutParams(-1,ime.dp(21)));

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
    private void showStatus(String message){status.setText(message);status.setVisibility(message.isEmpty()?GONE:VISIBLE);}
    private boolean active(){return !disposed && session==ime.session && !ime.sensitive && ime.mode==RainbowIme.Mode.HAND;}
    private void prepare(boolean allowDownload){
        if(!active()||downloading)return;
        try {
            if(model==null){DigitalInkRecognitionModelIdentifier id=DigitalInkRecognitionModelIdentifier.fromLanguageTag("zh-Hani-TW");if(id==null){showStatus("找不到台灣中文手寫模型");return;} model=DigitalInkRecognitionModel.builder(id).build();}
            if(ready){showStatus("");return;}
            showStatus("檢查手寫模型…");
            RemoteModelManager.getInstance().isModelDownloaded(model).addOnSuccessListener(found->{if(!active())return;if(found){initRecognizer();}else if(allowDownload){download();}else showStatus("首次使用請點下載模型（需網路）");}).addOnFailureListener(e->{if(active())showStatus("模型檢查失敗，請重試");});
        } catch(Exception e){showStatus("手寫引擎初始化失敗");}
    }
    private void download(){if(downloading)return;downloading=true;showStatus("下載 Google 台灣中文模型中…");RemoteModelManager.getInstance().download(model,new DownloadConditions.Builder().build()).addOnSuccessListener(v->{downloading=false;if(active())initRecognizer();}).addOnFailureListener(e->{downloading=false;if(active())showStatus("下載失敗，請確認網路後重試");});}
    private void initRecognizer(){try{if(recognizer==null)recognizer=DigitalInkRecognition.getClient(DigitalInkRecognizerOptions.builder(model).build());ready=true;showStatus("");if(!pad.strokes.isEmpty())recognize();}catch(RuntimeException e){showStatus("無法啟動手寫模型");}}
    private void changed(){revision++;ime.clearHandCandidates();handler.removeCallbacks(autoRecognize);if(ready&&!pad.strokes.isEmpty())handler.postDelayed(autoRecognize,ime.pref.getInt("handIdle",800));}
    private void clear(){pad.reset();changed();showStatus(ready?"":"請先下載手寫模型");}
    private void recognize(){
        if(!active()||pad.current!=null)return;
        handler.removeCallbacks(autoRecognize);if(!ready||recognizer==null){showStatus("請先下載手寫模型");return;}if(pad.strokes.isEmpty())return;
        Ink.Builder builder=Ink.builder();for(ArrayList<Ink.Point> points:pad.strokes){Ink.Stroke.Builder stroke=Ink.Stroke.builder();for(Ink.Point point:points)stroke.addPoint(point);builder.addStroke(stroke.build());}
        final int token=++revision;showStatus("辨識中…");ime.clearHandCandidates();
        recognizer.recognize(builder.build()).addOnSuccessListener(r->{if(!active()||token!=revision)return;showStatus(r.getCandidates().isEmpty()?"未辨識，請重寫":"");if(!r.getCandidates().isEmpty()&&ime.pref.getBoolean("handAutoClear",true)&&!ime.pref.getBoolean("handContinuous",false))pad.reset();ArrayList<String> words=new ArrayList<>();for(var c:r.getCandidates()){if(words.size()>=10)break;words.add(c.getText());}ime.showHandCandidates(words,word->{if(active()&&token==revision){clear();ime.commitChineseCandidate(word);}});}).addOnFailureListener(e->{if(active()&&token==revision)showStatus("辨識失敗，請重試");});
    }
    void dispose(){disposed=true;revision++;handler.removeCallbacksAndMessages(null);pad.reset();ime.clearHandCandidates();if(recognizer!=null){recognizer.close();recognizer=null;}}
    private final class Pad extends View {
        final ArrayList<ArrayList<Ink.Point>> strokes=new ArrayList<>();final ArrayList<Path> paths=new ArrayList<>();
        ArrayList<Ink.Point> current;Path path;float x,y;final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        final KeyFont ink=new KeyFont(ime.pref,"ink",0);
        Pad(){super(ime);int color=ime.keyFill();setBackgroundColor(Color.argb(ime.themedKeyAlpha(),Color.red(color),Color.green(color),Color.blue(color)));setContentDescription("手寫區");}
        void reset(){strokes.clear();paths.clear();current=null;path=null;invalidate();}
        void undo(){if(!strokes.isEmpty()){strokes.remove(strokes.size()-1);paths.remove(paths.size()-1);}invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeWidth(ime.dp(ime.pref.getInt("inkWidth",5)));
            boolean visibleInk=!paths.isEmpty()||path!=null;
            if(visibleInk){
                if(ink.mode!=0 && ink.mode!=2)
                    ink.apply(paint,getWidth()/2f,getHeight()/2f,getWidth(),getHeight());
                for(int i=0;i<paths.size();i++)drawStroke(c,paths.get(i),i);
                if(path!=null)drawStroke(c,path,paths.size());
                paint.setShader(null);
                paint.setAlpha(255);
            }
            if(paths.isEmpty()&&path==null){paint.setStyle(Paint.Style.FILL);paint.setColor(ime.textColor());paint.setTextSize(ime.dp(19));paint.setTextAlign(Paint.Align.CENTER);c.drawText("在這裡手寫輸入文字！",getWidth()/2f,getHeight()/2f,paint);}float line=ime.dp(ime.pref.getInt("handBorder",4));paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(line);ime.applyBorder(paint,getWidth(),getHeight(),ime.hue(0));c.drawRoundRect(line/2,line/2,getWidth()-line/2,getHeight()-line/2,ime.dp(8),ime.dp(8),paint);paint.setShader(null);paint.setAlpha(255);if((ime.borderMoving() || (visibleInk && ink.mode==1 && ink.moving()))
                    && ime.borderVisible(this))postInvalidateOnAnimation();
        }
        void drawStroke(Canvas canvas,Path stroke,int index){
            if(ink.mode==0 || ink.mode==2){
                paint.setColor(ink.mode==0?color(index):ink.colors[index%ink.colors.length]);
                paint.setAlpha(ink.alpha);
            }
            canvas.drawPath(stroke,paint);
        }
        int color(int i){return Color.HSVToColor(new float[]{ime.pref.getBoolean("inkRainbow",true)?(i*55+180)%360:ime.pref.getInt("inkHue",180),.85f,1f});}
        void point(float a,float b,long time){current.add(Ink.Point.create(a,b,time));path.lineTo(a,b);x=a;y=b;}
        @Override public boolean onTouchEvent(MotionEvent e){if(!active())return false;switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN: if(strokes.size()>=128)clear();handler.removeCallbacks(autoRecognize);revision++;ime.clearHandCandidates();current=new ArrayList<>();path=new Path();path.moveTo(e.getX(),e.getY());point(e.getX(),e.getY(),e.getEventTime());path.lineTo(x+.01f,y+.01f);break;
            case MotionEvent.ACTION_MOVE: if(current!=null&&current.size()<8192){for(int i=0;i<e.getHistorySize()&&current.size()<8192;i++)point(e.getHistoricalX(i),e.getHistoricalY(i),e.getHistoricalEventTime(i));point(e.getX(),e.getY(),e.getEventTime());}break;
            case MotionEvent.ACTION_UP: if(current!=null){point(e.getX(),e.getY(),e.getEventTime());strokes.add(current);paths.add(path);current=null;path=null;changed();performClick();}break;
            case MotionEvent.ACTION_CANCEL:current=null;path=null;changed();break;
            default:return true;
        }invalidate();return true;}
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
