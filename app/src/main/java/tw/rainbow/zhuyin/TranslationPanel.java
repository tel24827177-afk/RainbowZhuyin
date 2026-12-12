package tw.rainbow.zhuyin;
import android.graphics.Color;
import android.view.Gravity;
import android.view.inputmethod.InputConnection;
import android.widget.*;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.common.model.DownloadConditions;
import java.util.*;

/** Only typed or explicitly pasted draft text is translated. No surrounding text or background clipboard access. */
final class TranslationPanel extends LinearLayout {
    final RainbowIme ime;
    final StringBuilder draft=new StringBuilder();
    final TextView input,output,status;
    final Button source,target;
    final HorizontalScrollView picker;
    final LinearLayout choices;
    int fromIndex,toIndex; boolean choosingSource;
    final Button insert, editTarget, translateButton, copyResult;
    private boolean messageEditing=false;
    final int buttonScale, availableDp;
    final List<String> codes=new ArrayList<>();
    final android.os.Handler previewHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    final Runnable previewTask=()->translate(false);
    Translator client;
    String result="";
    int revision=0;
    boolean disposed=false;
    int modelGeneration=0; boolean modelBusy=false; Runnable modelTimeout; String modelStatus="";
    TranslationPanel(RainbowIme ime){super(ime);this.ime=ime;buttonScale=Math.max(65,Math.min(110,ime.pref.getInt("translateButtonScale",80)));availableDp=Math.max(140,Math.round(ime.getResources().getConfiguration().screenWidthDp*ime.sizePref("areaWidth",ime.pref.getInt("keyAreaWidth",100))/100f)-14);setOrientation(VERTICAL);setBackgroundColor(ime.backgroundColor());setPadding(ime.dp(4),0,ime.dp(4),ime.dp(2));
        codes.addAll(TranslateLanguage.getAllLanguages());Collections.sort(codes,(a,b)->label(a).compareTo(label(b)));
        ArrayList<String> labels=new ArrayList<>();for(String code:codes)labels.add(label(code));
        LinearLayout pair=ime.row();addView(pair,new LayoutParams(-1,ime.dp(buttonHeight(42))));
        buttonWeighted(pair,"‹",()->ime.toggleTranslation(),40);
        fromIndex=index(ime.pref.getString("translateFrom","zh"));toIndex=index(ime.pref.getString("translateTo","vi"));
        source=buttonWeighted(pair,label(codes.get(fromIndex)),()->pick(true),112);
        buttonWeighted(pair,"⇄",()->{int a=fromIndex;fromIndex=toIndex;toIndex=a;updatePair();},42);
        target=buttonWeighted(pair,label(codes.get(toIndex)),()->pick(false),112);
        source.setContentDescription("原文語言");target.setContentDescription("譯文語言");
        picker=new HorizontalScrollView(ime);picker.setHorizontalScrollBarEnabled(true);choices=ime.row();picker.addView(choices,new android.widget.FrameLayout.LayoutParams(-2,-1));addView(picker,new LayoutParams(-1,ime.dp(buttonHeight(44))));picker.setVisibility(GONE);
        LinearLayout draftRow=ime.row();addView(draftRow,new LayoutParams(-1,ime.dp(buttonHeight(44))));
        input=new TextView(ime);input.setTextColor(ime.panelTextColor());input.setTextSize(scaledText(14));input.setIncludeFontPadding(false);input.setGravity(Gravity.CENTER_VERTICAL);input.setSingleLine(true);input.setEllipsize(android.text.TextUtils.TruncateAt.START);input.setPadding(ime.dp(8),0,ime.dp(4),0);input.setText("在這裡輸入要翻譯的內容");android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();bg.setColor(ime.keyFill());bg.setCornerRadius(ime.dp(16));bg.setStroke(ime.dp(1),0xff36a3d0);input.setTextColor(ime.readable(ime.keyFill()));input.setBackground(bg);input.setOnClickListener(v->setMessageEditing(false));input.setContentDescription("翻譯原文，點一下切換至原文編輯，長按複製原文");input.setOnLongClickListener(v->{copyText(draft.toString(),"原文");return true;});draftRow.addView(input,new LayoutParams(0,-1,1));Button paste=buttonWeighted(draftRow,"貼上",()->pasteText(false),66);paste.setContentDescription("貼上剪貼簿文字至原文末端，長按取代原文");paste.setOnLongClickListener(v->{pasteText(true);return true;});buttonWeighted(draftRow,"清除",()->{setMessageEditing(false);ime.clearComposition();ime.refreshCandidates();draft.setLength(0);changed();},66);
        LinearLayout resultRow=ime.row();addView(resultRow,new LayoutParams(-1,ime.dp(Math.max(36,buttonHeight(46)))));
        output=new TextView(ime);output.setTextColor(ime.panelTextColor());output.setTextSize(scaledText(13));output.setIncludeFontPadding(false);output.setGravity(Gravity.CENTER_VERTICAL);output.setMaxLines(2);output.setEllipsize(android.text.TextUtils.TruncateAt.END);output.setText("譯文預覽");output.setContentDescription("譯文預覽，長按複製完整譯文");output.setOnLongClickListener(v->{copyText(result,"譯文");return true;});resultRow.addView(output,new LayoutParams(0,-1,1));translateButton=buttonWeighted(resultRow,"翻譯",()->translate(true),66);copyResult=buttonWeighted(resultRow,"複製",()->copyText(result,"譯文"),66);copyResult.setContentDescription("複製完整譯文");copyResult.setEnabled(false);insert=buttonWeighted(resultRow,"插入",()->send(),66);insert.setEnabled(false);
        LinearLayout footer=ime.row();addView(footer,new LayoutParams(-1,ime.dp(Math.max(30,buttonHeight(38)))));status=new TextView(ime);status.setTextColor(ime.panelTextColor());status.setTextSize(scaledText(11));status.setIncludeFontPadding(false);status.setMaxLines(2);status.setGravity(Gravity.CENTER_VERTICAL);footer.addView(status,new LayoutParams(0,-1,1));editTarget=buttonWeighted(footer,"原文編輯",()->setMessageEditing(!messageEditing),110);
        updatePair();updateEditTarget();
    }
    // TEST42: explicit clipboard actions only, no listeners or automatic reads.
    boolean clipboardAllowed(){return !disposed&&ime.translation==this&&!ime.sensitive&&ime.isInputViewShown()&&isShown()&&screenOn();}
    boolean screenOn(){android.os.PowerManager pm=(android.os.PowerManager)ime.getSystemService(android.content.Context.POWER_SERVICE);return pm!=null&&pm.isInteractive();}
    android.content.ClipboardManager clipboard(){return (android.content.ClipboardManager)ime.getSystemService(android.content.Context.CLIPBOARD_SERVICE);}
    void pasteText(boolean replace){
        if(!clipboardAllowed())return;
        String text;
        try{
            android.content.ClipboardManager manager=clipboard();
            android.content.ClipData clip=manager==null?null:manager.getPrimaryClip();
            if(clip==null||clip.getItemCount()==0){status.setText("剪貼簿沒有文字");return;}
            CharSequence value=clip.getItemAt(0).getText();
            if(value==null||value.length()==0){status.setText("請先複製純文字");return;}
            text=value.toString();
        }catch(RuntimeException e){status.setText("無法讀取剪貼簿，請重新複製");return;}
        if((long)(replace?0:draft.length())+text.length()>1000){status.setText("原文上限 1000 字元，未變更原文");return;}
        if(!clipboardAllowed())return;
        ime.stopSpeech();setMessageEditing(false);ime.clearComposition();ime.refreshCandidates();
        if(replace)draft.setLength(0);
        draft.append(text);changed(); // Existing automatic translation and model checks.
    }
    void copyText(String text,String label){
        if(!clipboardAllowed())return;
        if(text==null||text.isEmpty()){status.setText(label+"沒有可複製的文字");return;}
        try{
            android.content.ClipboardManager manager=clipboard();
            if(manager==null){status.setText("剪貼簿無法使用");return;}
            manager.setPrimaryClip(android.content.ClipData.newPlainText(label,text));
            status.setText("已複製"+label+"，可到其他 APP 貼上");
        }catch(RuntimeException e){status.setText("複製失敗，請重試");}
    }
    boolean editingMessage(){return messageEditing;}
    void setMessageEditing(boolean value){if(disposed)return;if(messageEditing!=value){ime.stopSpeech();ime.clearComposition();ime.refreshCandidates();messageEditing=value;}updateEditTarget();}
    void updateEditTarget(){editTarget.setText(messageEditing?"編輯：訊息":"編輯：原文");editTarget.setContentDescription(messageEditing?"目前編輯訊息框，點擊切換原文":"目前編輯翻譯原文，點擊切換訊息框");android.graphics.drawable.GradientDrawable border=new android.graphics.drawable.GradientDrawable();border.setColor(ime.keyFill());border.setCornerRadius(ime.dp(16));border.setStroke(ime.dp(messageEditing?1:2),messageEditing?0xff89939c:0xff36a3d0);input.setBackground(border);}
    int index(String code){return Math.max(0,codes.indexOf(code));}
    void updatePair(){resetModelRequest();source.setText(label(codes.get(fromIndex))+" ▾");target.setText(label(codes.get(toIndex))+" ▾");ime.pref.edit().putString("translateFrom",codes.get(fromIndex)).putString("translateTo",codes.get(toIndex)).apply();picker.setVisibility(GONE);changed();}
    void pick(boolean src){if(picker.getVisibility()==VISIBLE&&choosingSource==src){picker.setVisibility(GONE);return;}choosingSource=src;choices.removeAllViews();LinkedHashSet<String> ordered=new LinkedHashSet<>(Arrays.asList("zh","vi","en","th","id","ja","ko"));ordered.addAll(codes);for(String code:ordered){if(!codes.contains(code))continue;Button b=new Button(ime);configureButton(b,label(code),13);int textWidth=(int)Math.ceil(b.getPaint().measureText(label(code)));LayoutParams option=new LayoutParams(Math.max(ime.dp(48),textWidth+ime.dp(20)),-1);option.setMargins(ime.dp(2),ime.dp(2),ime.dp(2),ime.dp(2));choices.addView(b,option);b.setOnClickListener(v->{if(src)fromIndex=index(code);else toIndex=index(code);updatePair();});}picker.setVisibility(VISIBLE);picker.scrollTo(0,0);}
    float scaledText(float base){return base*buttonScale/100f;}
    int buttonHeight(int base){return Math.max(32,Math.round(base*buttonScale/100f));}
    // Use a plain rounded background without the platform Button's built-in vertical insets.
    android.graphics.drawable.GradientDrawable pill(int color){
        android.graphics.drawable.GradientDrawable d=new android.graphics.drawable.GradientDrawable();
        d.setColor(color);d.setCornerRadius(ime.dp(18));return d;
    }
    void configureButton(Button b,String label,float baseText){
        b.setText(label);b.setAllCaps(false);b.setSingleLine(true);
        b.setGravity(Gravity.CENTER);b.setIncludeFontPadding(false);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);
        b.setBackgroundTintList(null);
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{-android.R.attr.state_enabled},pill(0xff777777));
        states.addState(new int[]{android.R.attr.state_pressed},pill(0xffbccbd4));
        states.addState(new int[]{},pill(0xffe5e5e5));b.setBackground(states);
        b.setTextColor(new android.content.res.ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{0xffdddddd,0xff171717}));
        b.setPadding(ime.dp(4),0,ime.dp(4),0);
        b.setTextSize(scaledText(baseText));
        // Keep a full one-line label inside the measured bounds, including after language changes.
        int maxPx=Math.max(1,Math.round(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,scaledText(baseText),getResources().getDisplayMetrics())));
        int minPx=Math.min(maxPx,Math.max(1,Math.round(android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP,6,getResources().getDisplayMetrics()))));
        if(maxPx>minPx)b.setAutoSizeTextTypeUniformWithConfiguration(minPx,maxPx,1,android.util.TypedValue.COMPLEX_UNIT_PX);
        b.setEllipsize(android.text.TextUtils.TruncateAt.END);
    }
    String voiceLanguage(){String code=codes.get(fromIndex);return code.equals("zh")?"zh-TW":code;}
    Button buttonWeighted(LinearLayout row,String label,Runnable action,float base){Button b=new Button(ime);configureButton(b,label,14);float factor=Math.min(buttonScale/100f,Math.max(.4f,(availableDp-16)/306f));LayoutParams lp=new LayoutParams(ime.dp(Math.max(28,Math.round(base*factor))),-1);lp.setMargins(ime.dp(2),ime.dp(2),ime.dp(2),ime.dp(2));row.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
    static String label(String code){return code.equals("zh")?"中文":code.equals("vi")?"越南文":code.equals("en")?"英文":code.equals("th")?"泰文":Locale.forLanguageTag(code).getDisplayLanguage(Locale.TRADITIONAL_CHINESE);}
    Spinner spinner(LinearLayout row,ArrayList<String> labels){Spinner s=new Spinner(ime);ArrayAdapter<String> a=new ArrayAdapter<>(ime,android.R.layout.simple_spinner_dropdown_item,labels);s.setAdapter(a);s.setBackgroundColor(0xffdddddd);row.addView(s,new LayoutParams(0,-1,1));return s;}
    TextView line(String text,int n){TextView t=new TextView(ime);t.setTextColor(ime.panelTextColor());t.setTextSize(13);t.setMaxLines(n);if(n>1)t.setMovementMethod(android.text.method.ScrollingMovementMethod.getInstance());t.setText(text);addView(t,new LayoutParams(-1,-2));return t;}
    Button button(LinearLayout row,String label,Runnable action){Button b=new Button(ime);b.setText(label);b.setTextSize(12);b.setPadding(0,0,0,0);row.addView(b,new LayoutParams(0,-1,1));b.setOnClickListener(v->action.run());return b;}
    void append(String s){if(disposed)return;if(draft.length()+s.length()>1000){status.setText("原文上限 1000 字元");return;}draft.append(s);changed();}
    void backspace(){if(disposed||messageEditing)return;if(draft.length()>0){int i=draft.offsetByCodePoints(draft.length(),-1);draft.delete(i,draft.length());changed();}}
    void closeClient(){if(client!=null){client.close();client=null;}}
    void resetModelRequest(){modelGeneration++;modelBusy=false;modelStatus="";if(modelTimeout!=null){previewHandler.removeCallbacks(modelTimeout);modelTimeout=null;}}
    void changed(){previewHandler.removeCallbacks(previewTask);revision++;closeClient();result="";insert.setEnabled(false);copyResult.setEnabled(false);input.setText(draft.length()==0?"在這裡輸入要翻譯的內容":draft.toString());output.setText("譯文預覽");translateButton.setText(draft.length()==0?"下載":"翻譯");status.setText(modelBusy?modelStatus:"Google 翻譯｜可先下載語言模型");if(draft.length()>0&&!modelBusy)previewHandler.postDelayed(previewTask,850);}
    boolean active(int token){return !disposed && ime.translation==this && !ime.sensitive && token==revision && ime.isInputViewShown();}
    boolean modelActive(int id){return !disposed&&ime.translation==this&&!ime.sensitive&&id==modelGeneration;}
    void translate(){translate(true);}
    void translate(boolean allowDownload){previewHandler.removeCallbacks(previewTask);if(disposed||ime.sensitive||!ime.isInputViewShown())return;if(modelBusy){status.setText(modelStatus);return;}if(allowDownload){startModels();return;}if(draft.length()==0)return;closeClient();result="";insert.setEnabled(false);copyResult.setEnabled(false);output.setText("譯文：");final int token=++revision;final String text=draft.toString(),from=codes.get(fromIndex),to=codes.get(toIndex);if(from.equals(to)){complete(text,token);return;}try{final com.google.mlkit.common.model.RemoteModelManager manager=com.google.mlkit.common.model.RemoteModelManager.getInstance();downloaded(manager,from).addOnSuccessListener(a->{if(!active(token))return;downloaded(manager,to).addOnSuccessListener(b->{if(!active(token))return;if(a&&b){try{Translator task=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(from).setTargetLanguage(to).build());client=task;runTranslation(task,text,token);}catch(RuntimeException e){failed(token,e);}}else status.setText("請按翻譯下載語言模型");}).addOnFailureListener(e->failed(token,e));}).addOnFailureListener(e->failed(token,e));}catch(RuntimeException e){failed(token,e);}}
    void startModels(){previewHandler.removeCallbacks(previewTask);revision++;closeClient();result="";insert.setEnabled(false);copyResult.setEnabled(false);output.setText("譯文預覽");resetModelRequest();final int id=modelGeneration;String from=codes.get(fromIndex),to=codes.get(toIndex);if(from.equals(to)){if(draft.length()>0)complete(draft.toString(),revision);else status.setText("相同語言不需下載");return;}ArrayList<String> needed=new ArrayList<>();if(!from.equals("en"))needed.add(from);if(!to.equals("en")&&!needed.contains(to))needed.add(to);modelBusy=true;modelStatus="正在檢查語言模型…";status.setText(modelStatus);try{ensureModel(com.google.mlkit.common.model.RemoteModelManager.getInstance(),needed,0,id);}catch(RuntimeException e){modelFailed(id,e);}}
    void ensureModel(com.google.mlkit.common.model.RemoteModelManager manager,List<String> needed,int i,int id){if(!modelActive(id))return;if(i>=needed.size()){resetModelRequest();status.setText("語言模型已就緒");if(draft.length()>0)translate(false);return;}String code=needed.get(i);String step="（"+(i+1)+"/"+needed.size()+"）"+label(code);modelStatus="檢查"+step+"模型…";status.setText(modelStatus);if(modelTimeout!=null)previewHandler.removeCallbacks(modelTimeout);modelTimeout=()->{if(modelActive(id)){resetModelRequest();status.setText(step+" 等待逾時，可按翻譯／下載重試或改用 Wi-Fi；系統下載可能仍在進行");}};previewHandler.postDelayed(modelTimeout,90000);try{TranslateRemoteModel model=new TranslateRemoteModel.Builder(code).build();manager.isModelDownloaded(model).addOnSuccessListener(found->{if(!modelActive(id))return;if(found){ensureModel(manager,needed,i+1,id);return;}modelStatus="正在下載"+step+"（支援行動網路）…";status.setText(modelStatus);try{manager.download(model,new DownloadConditions.Builder().build()).addOnSuccessListener(v->{if(modelActive(id))ensureModel(manager,needed,i+1,id);}).addOnFailureListener(e->modelFailed(id,e));}catch(RuntimeException e){modelFailed(id,e);}}).addOnFailureListener(e->modelFailed(id,e));}catch(RuntimeException e){modelFailed(id,e);}}
    void modelFailed(int id,Exception e){if(!modelActive(id))return;String phase=modelStatus;resetModelRequest();String code=e instanceof com.google.mlkit.common.MlKitException?"（代碼 "+((com.google.mlkit.common.MlKitException)e).getErrorCode()+"）":"（"+e.getClass().getSimpleName()+"）";status.setText(phase+"失敗"+code+"，請重試或切換 Wi-Fi");}
    com.google.android.gms.tasks.Task<Boolean> downloaded(com.google.mlkit.common.model.RemoteModelManager manager,String code){return code.equals("en")?com.google.android.gms.tasks.Tasks.forResult(true):manager.isModelDownloaded(new TranslateRemoteModel.Builder(code).build());}
    void runTranslation(Translator task,String text,int token){if(!active(token))return;status.setText("Google 裝置端翻譯中…");task.translate(text).addOnSuccessListener(s->complete(s,token)).addOnFailureListener(e->failed(token,e));}
    void complete(String s,int token){if(!active(token))return;result=s;output.setText("譯文："+s);status.setText("翻譯技術由 Google 提供｜可複製或插入");insert.setEnabled(!s.isEmpty());copyResult.setEnabled(!s.isEmpty());closeClient();}
    void failed(int token,Exception e){if(!active(token))return;String code=e instanceof com.google.mlkit.common.MlKitException?("（代碼 "+((com.google.mlkit.common.MlKitException)e).getErrorCode()+"）"):"";status.setText("翻譯失敗"+code+"，請確認網路及模型");closeClient();}
    void send(){if(disposed||ime.sensitive||result.isEmpty()||!ime.isInputViewShown())return;InputConnection ic=ime.getCurrentInputConnection();if(ic!=null&&ic.commitText(result,1)){draft.setLength(0);changed();setMessageEditing(true);}}
    void dispose(){resetModelRequest();previewHandler.removeCallbacksAndMessages(null);disposed=true;revision++;closeClient();draft.setLength(0);result="";}
}
