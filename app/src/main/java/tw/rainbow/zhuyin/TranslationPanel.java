package tw.rainbow.zhuyin;
import android.graphics.Color;
import android.view.Gravity;
import android.view.inputmethod.InputConnection;
import android.widget.*;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import java.util.*;

/** Only explicitly typed draft text is translated. No surrounding text or clipboard access. */
final class TranslationPanel extends LinearLayout {
    final RainbowIme ime;
    final StringBuilder draft=new StringBuilder();
    final TextView input,output,status;
    final Spinner source,target;
    final Button insert;
    final List<String> codes=new ArrayList<>();
    final android.os.Handler previewHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable previewTask=()->translate(false);
    Translator client;
    String result="";
    int revision=0;
    boolean disposed=false;
    TranslationPanel(RainbowIme ime){super(ime);this.ime=ime;setOrientation(VERTICAL);setBackgroundColor(ime.backgroundColor());setPadding(ime.dp(4),0,ime.dp(4),ime.dp(2));
        codes.addAll(TranslateLanguage.getAllLanguages());Collections.sort(codes,(a,b)->label(a).compareTo(label(b)));
        ArrayList<String> labels=new ArrayList<>();for(String code:codes)labels.add(label(code));
        LinearLayout pair=ime.row();addView(pair,new LayoutParams(-1,ime.dp(36)));
        buttonWeighted(pair,"‹",()->ime.toggleTranslation(),.6f);
        source=spinner(pair,labels);
        buttonWeighted(pair,"⇄",()->{int a=source.getSelectedItemPosition(),b=targetSelection();source.setSelection(b);setTargetSelection(a);changed();},.65f);
        target=spinner(pair,labels);
        source.setContentDescription("原文語言");target.setContentDescription("譯文語言");source.setSelection(Math.max(0,codes.indexOf("zh")));target.setSelection(Math.max(0,codes.indexOf("vi")));
        LinearLayout draftRow=ime.row();addView(draftRow,new LayoutParams(-1,ime.dp(36)));
        input=new TextView(ime);input.setTextColor(ime.panelTextColor());input.setTextSize(14);input.setGravity(Gravity.CENTER_VERTICAL);input.setSingleLine(true);input.setEllipsize(android.text.TextUtils.TruncateAt.START);input.setPadding(ime.dp(8),0,ime.dp(4),0);input.setText("在這裡輸入要翻譯的內容");android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(ime.keyFill());bg.setCornerRadius(ime.dp(16));bg.setStroke(ime.dp(1),0xff36a3d0);input.setTextColor(ime.readable(ime.keyFill()));input.setBackground(bg);draftRow.addView(input,new LayoutParams(0,-1,4));buttonWeighted(draftRow,"清除",()->{draft.setLength(0);changed();},1);
        LinearLayout resultRow=ime.row();addView(resultRow,new LayoutParams(-1,ime.dp(35)));
        output=new TextView(ime);output.setTextColor(ime.panelTextColor());output.setTextSize(13);output.setGravity(Gravity.CENTER_VERTICAL);output.setSingleLine(true);output.setEllipsize(android.text.TextUtils.TruncateAt.END);output.setText("譯文預覽");resultRow.addView(output,new LayoutParams(0,-1,3));buttonWeighted(resultRow,"翻譯",()->translate(true),1);insert=buttonWeighted(resultRow,"插入",()->send(),1);insert.setEnabled(false);
        status=line("Google 翻譯｜首次按翻譯下載模型",1);status.setTextSize(11);
        android.widget.AdapterView.OnItemSelectedListener listener=new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,android.view.View v,int pos,long id){changed();}public void onNothingSelected(android.widget.AdapterView<?> p){changed();}};source.setOnItemSelectedListener(listener);target.setOnItemSelectedListener(listener);
    }
    int targetSelection(){return target.getSelectedItemPosition();}
    void setTargetSelection(int value){target.setSelection(value);}
    Button buttonWeighted(LinearLayout row,String label,Runnable action,float weight){Button b=new Button(ime);b.setText(label);b.setTextSize(12);b.setPadding(0,0,0,0);row.addView(b,new LayoutParams(0,-1,weight));b.setOnClickListener(v->action.run());return b;}
    static String label(String code){return code.equals("zh")?"中文（不分繁簡）":Locale.forLanguageTag(code).getDisplayLanguage(Locale.TRADITIONAL_CHINESE)+" ("+code+")";}
    Spinner spinner(LinearLayout row,ArrayList<String> labels){Spinner s=new Spinner(ime);ArrayAdapter<String> a=new ArrayAdapter<>(ime,android.R.layout.simple_spinner_dropdown_item,labels);s.setAdapter(a);s.setBackgroundColor(0xffdddddd);row.addView(s,new LayoutParams(0,-1,1));return s;}
    TextView line(String text,int n){TextView t=new TextView(ime);t.setTextColor(ime.panelTextColor());t.setTextSize(13);t.setMaxLines(n);if(n>1)t.setMovementMethod(android.text.method.ScrollingMovementMethod.getInstance());t.setText(text);addView(t,new LayoutParams(-1,-2));return t;}
    Button button(LinearLayout row,String label,Runnable action){Button b=new Button(ime);b.setText(label);b.setTextSize(12);b.setPadding(0,0,0,0);row.addView(b,new LayoutParams(0,-1,1));b.setOnClickListener(v->action.run());return b;}
    void append(String s){if(disposed)return;if(draft.length()+s.length()>1000){status.setText("原文上限 1000 字元");return;}draft.append(s);changed();}
    void backspace(){if(draft.length()>0){int i=draft.offsetByCodePoints(draft.length(),-1);draft.delete(i,draft.length());changed();}}
    void closeClient(){if(client!=null){client.close();client=null;}}
    void changed(){previewHandler.removeCallbacks(previewTask);revision++;closeClient();result="";insert.setEnabled(false);input.setText(draft.length()==0?"在這裡輸入要翻譯的內容":draft.toString());output.setText("譯文預覽");status.setText("Google 翻譯｜首次按翻譯下載模型");if(draft.length()>0)previewHandler.postDelayed(previewTask,850);}
    boolean active(int token){return !disposed && ime.translation==this && !ime.sensitive && token==revision && ime.isInputViewShown();}
    void translate(){translate(true);}
    void translate(boolean allowDownload){previewHandler.removeCallbacks(previewTask);if(disposed||ime.sensitive||draft.length()==0||!ime.isInputViewShown())return;closeClient();result="";insert.setEnabled(false);output.setText("譯文：");final int token=++revision;final String text=draft.toString(),from=codes.get(source.getSelectedItemPosition()),to=codes.get(target.getSelectedItemPosition());if(from.equals(to)){complete(text,token);return;}try{final Translator task=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build());client=task;if(allowDownload){status.setText("正在檢查／下載語言模型…");task.downloadModelIfNeeded(new DownloadConditions.Builder().build()).addOnSuccessListener(v->runTranslation(task,text,token)).addOnFailureListener(e->failed(token));}else{com.google.mlkit.common.model.RemoteModelManager manager=com.google.mlkit.common.model.RemoteModelManager.getInstance();manager.isModelDownloaded(new TranslateRemoteModel.Builder(from).build()).addOnSuccessListener(a->{if(!active(token))return;manager.isModelDownloaded(new TranslateRemoteModel.Builder(to).build()).addOnSuccessListener(b->{if(!active(token))return;if(a&&b)runTranslation(task,text,token);else{status.setText("首次請按翻譯下載模型");closeClient();}}).addOnFailureListener(e->failed(token));}).addOnFailureListener(e->failed(token));}}catch(RuntimeException e){failed(token);}}
    void runTranslation(Translator task,String text,int token){if(!active(token))return;status.setText("Google 裝置端翻譯中…");task.translate(text).addOnSuccessListener(s->complete(s,token)).addOnFailureListener(e->failed(token));}
    void complete(String s,int token){if(!active(token))return;result=s;output.setText("譯文："+s);status.setText("翻譯技術由 Google 提供｜按插入確認");insert.setEnabled(!s.isEmpty());closeClient();}
    void failed(int token){if(!active(token))return;status.setText("翻譯失敗，請確認模型下載及網路後重試");closeClient();}
    void send(){if(disposed||ime.sensitive||result.isEmpty()||!ime.isInputViewShown())return;InputConnection ic=ime.getCurrentInputConnection();if(ic!=null&&ic.commitText(result,1)){draft.setLength(0);changed();}}
    void dispose(){previewHandler.removeCallbacksAndMessages(null);disposed=true;revision++;closeClient();draft.setLength(0);result="";}
}
