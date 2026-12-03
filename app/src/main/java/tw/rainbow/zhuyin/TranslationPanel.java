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
    Translator client;
    String result="";
    int revision=0;
    boolean disposed=false;
    TranslationPanel(RainbowIme ime){super(ime);this.ime=ime;setOrientation(VERTICAL);setBackgroundColor(0xff252a32);setPadding(ime.dp(5),0,ime.dp(5),ime.dp(3));
        codes.addAll(TranslateLanguage.getAllLanguages());Collections.sort(codes,(a,b)->label(a).compareTo(label(b)));
        ArrayList<String> labels=new ArrayList<>();for(String code:codes)labels.add(label(code));
        LinearLayout pair=ime.row();addView(pair,new LayoutParams(-1,ime.dp(35)));source=spinner(pair,labels);target=spinner(pair,labels);
        source.setContentDescription("原文語言");target.setContentDescription("譯文語言");source.setSelection(Math.max(0,codes.indexOf("zh")));target.setSelection(Math.max(0,codes.indexOf("vi")));
        input=line("原文：",2);output=line("譯文：",2);status=line("Google 翻譯｜首次需下載模型",1);line("翻譯技術由 Google 提供",1);
        LinearLayout actions=ime.row();addView(actions,new LayoutParams(-1,ime.dp(38)));button(actions,"翻譯",()->translate());insert=button(actions,"插入譯文",()->send());insert.setEnabled(false);button(actions,"清除",()->{draft.setLength(0);changed();});button(actions,"關閉",()->ime.toggleTranslation());
        android.widget.AdapterView.OnItemSelectedListener listener=new android.widget.AdapterView.OnItemSelectedListener(){public void onItemSelected(android.widget.AdapterView<?> p,android.view.View v,int pos,long id){changed();}public void onNothingSelected(android.widget.AdapterView<?> p){changed();}};source.setOnItemSelectedListener(listener);target.setOnItemSelectedListener(listener);
    }
    static String label(String code){return code.equals("zh")?"中文（不分繁簡）":Locale.forLanguageTag(code).getDisplayLanguage(Locale.TRADITIONAL_CHINESE)+" ("+code+")";}
    Spinner spinner(LinearLayout row,ArrayList<String> labels){Spinner s=new Spinner(ime);ArrayAdapter<String> a=new ArrayAdapter<>(ime,android.R.layout.simple_spinner_dropdown_item,labels);s.setAdapter(a);s.setBackgroundColor(0xffdddddd);row.addView(s,new LayoutParams(0,-1,1));return s;}
    TextView line(String text,int n){TextView t=new TextView(ime);t.setTextColor(Color.WHITE);t.setTextSize(13);t.setMaxLines(n);if(n>1)t.setMovementMethod(android.text.method.ScrollingMovementMethod.getInstance());t.setText(text);addView(t,new LayoutParams(-1,-2));return t;}
    Button button(LinearLayout row,String label,Runnable action){Button b=new Button(ime);b.setText(label);b.setTextSize(12);b.setPadding(0,0,0,0);row.addView(b,new LayoutParams(0,-1,1));b.setOnClickListener(v->action.run());return b;}
    void append(String s){if(disposed)return;if(draft.length()+s.length()>1000){status.setText("原文上限 1000 字元");return;}draft.append(s);changed();}
    void backspace(){if(draft.length()>0){int i=draft.offsetByCodePoints(draft.length(),-1);draft.delete(i,draft.length());changed();}}
    void closeClient(){if(client!=null){client.close();client=null;}}
    void changed(){revision++;closeClient();result="";insert.setEnabled(false);input.setText("原文："+draft);output.setText("譯文：");status.setText("Google 翻譯｜按翻譯開始");}
    boolean active(int token){return !disposed && ime.translation==this && !ime.sensitive && token==revision && ime.isInputViewShown();}
    void translate(){if(disposed||ime.sensitive||draft.length()==0)return;closeClient();result="";insert.setEnabled(false);output.setText("譯文：");final int token=++revision;final String text=draft.toString(),from=codes.get(source.getSelectedItemPosition()),to=codes.get(target.getSelectedItemPosition());if(from.equals(to)){complete(text,token);return;}try{final Translator task=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build());client=task;status.setText("正在檢查／下載語言模型…");task.downloadModelIfNeeded(new DownloadConditions.Builder().build()).addOnSuccessListener(v->{if(!active(token))return;status.setText("裝置端翻譯中…");task.translate(text).addOnSuccessListener(s->complete(s,token)).addOnFailureListener(e->failed(token));}).addOnFailureListener(e->failed(token));}catch(RuntimeException e){failed(token);}}
    void complete(String s,int token){if(!active(token))return;result=s;output.setText("譯文："+s);status.setText("請確認譯文後再插入");insert.setEnabled(!s.isEmpty());closeClient();}
    void failed(int token){if(!active(token))return;status.setText("翻譯失敗，請確認模型下載及網路後重試");closeClient();}
    void send(){if(disposed||ime.sensitive||result.isEmpty()||!ime.isInputViewShown())return;InputConnection ic=ime.getCurrentInputConnection();if(ic!=null&&ic.commitText(result,1)){draft.setLength(0);changed();}}
    void dispose(){disposed=true;revision++;closeClient();draft.setLength(0);result="";}
}
