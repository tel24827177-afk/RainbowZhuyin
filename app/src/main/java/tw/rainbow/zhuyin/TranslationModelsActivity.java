package tw.rainbow.zhuyin;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.graphics.Typeface;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateLanguage;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import java.util.*;

public final class TranslationModelsActivity extends Activity {
    static final java.util.concurrent.atomic.AtomicBoolean modelOperation=new java.util.concurrent.atomic.AtomicBoolean(false);
    private final RemoteModelManager manager=RemoteModelManager.getInstance();
    private final Set<String> downloaded=new HashSet<>();
    private final List<String> codes=new ArrayList<>();
    private LinearLayout rows;
    private TextView status,count;
    private EditText search;
    private CheckBox onlyDownloaded;
    private boolean loaded=false,reading=false;
    private int generation=0;
    private static final Locale TW=Locale.TRADITIONAL_CHINESE;
    private static final List<String> PRIORITY=Arrays.asList("zh","en","vi","th","ja","ko","de","id","ms","fr","es");
    private String label(String code){
        if("zh".equals(code))return "中文（繁簡共用模型）";
        if("en".equals(code))return "英文";
        if("vi".equals(code))return "越南文";
        if("th".equals(code))return "泰文";
        if("ja".equals(code))return "日文";
        if("ko".equals(code))return "韓文";
        if("de".equals(code))return "德文";
        return Locale.forLanguageTag(code).getDisplayLanguage(TW);
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private Button button(String text,Runnable action){
        Button b=new Button(this);b.setText(text);b.setOnClickListener(v->action.run());return b;
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        codes.addAll(TranslateLanguage.getAllLanguages());
        codes.sort((a,b)->{
            int x=PRIORITY.indexOf(a),y=PRIORITY.indexOf(b);
            if(x>=0||y>=0)return Integer.compare(x<0?999:x,y<0?999:y);
            return java.text.Collator.getInstance(TW).compare(label(a),label(b));
        });
        LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setPadding(dp(12),dp(8),dp(12),dp(8));setContentView(page);
        page.addView(button("‹ 返回設定",this::finish));
        TextView title=new TextView(this);title.setText("Google 翻譯語言模型管理");title.setTextSize(23);title.setTypeface(null,Typeface.BOLD);page.addView(title);
        TextView info=new TextView(this);info.setText("依 Google ML Kit 實際支援語言列出。英文由引擎內建，不需另外下載。中文繁簡共用模型。僅管理翻譯模型，不會移除 AI 語音或手寫模型。");page.addView(info);
        count=new TextView(this);page.addView(count);
        status=new TextView(this);status.setText("正在讀取…");page.addView(status);
        search=new EditText(this);search.setSingleLine(true);search.setHint("搜尋語言，例如 越南、vi、德文");page.addView(search);
        onlyDownloaded=new CheckBox(this);onlyDownloaded.setText("只顯示已下載及內建語言");page.addView(onlyDownloaded);
        page.addView(button("重新整理下載狀態",this::refresh));
        ScrollView scroll=new ScrollView(this);rows=new LinearLayout(this);rows.setOrientation(1);scroll.addView(rows);page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){render();}public void afterTextChanged(Editable e){}});
        onlyDownloaded.setOnCheckedChangeListener((v,checked)->render());
        refresh();
    }
    @Override protected void onResume(){super.onResume();if(!reading)refresh();}
    private boolean alive(){return !isDestroyed()&&!isFinishing();}
    private void refresh(){
        if(!alive()||reading)return;
        reading=true;final int token=++generation;
        if(!modelOperation.get())status.setText("正在讀取語言模型狀態…");
        manager.getDownloadedModels(TranslateRemoteModel.class).addOnSuccessListener(models->{
            if(!alive()||generation!=token)return;
            downloaded.clear();for(TranslateRemoteModel model:models)downloaded.add(model.getLanguage());
            loaded=true;reading=false;
            if(!modelOperation.get())status.setText("已讀取最新下載狀態");
            render();
        }).addOnFailureListener(e->{
            if(!alive()||generation!=token)return;
            reading=false;loaded=false;status.setText("讀取失敗，請重新整理");render();
        });
    }
    private void render(){
        if(rows==null)return;
        rows.removeAllViews();
        count.setText(loaded?("已下載 "+downloaded.stream().filter(c->!"en".equals(c)).count()+" 個模型；英文內建；共支援 "+codes.size()+" 種語言"):"下載狀態尚未確認");
        String query=search.getText().toString().trim().toLowerCase(Locale.ROOT);
        for(String code:codes){
            boolean english="en".equals(code),present=downloaded.contains(code);
            if(onlyDownloaded.isChecked()&&!english&&(!loaded||!present))continue;
            if(!query.isEmpty()&&!label(code).toLowerCase(Locale.ROOT).contains(query)&&!code.toLowerCase(Locale.ROOT).contains(query))continue;
            LinearLayout row=new LinearLayout(this);row.setOrientation(0);row.setGravity(android.view.Gravity.CENTER_VERTICAL);row.setPadding(0,dp(5),0,dp(5));
            TextView text=new TextView(this);text.setText(label(code)+" ("+code+")\n"+(english?"引擎內建":!loaded?"狀態未知":present?"已下載":"尚未下載"));
            row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
            if(!english){
                Button action=button(present?"刪除":"下載",()->confirm(code,present));
                action.setEnabled(loaded&&!reading&&!modelOperation.get());row.addView(action);
            }
            rows.addView(row);
            View divider=new View(this);divider.setBackgroundColor(0x22000000);rows.addView(divider,new LinearLayout.LayoutParams(-1,dp(1)));
        }
        if(rows.getChildCount()==0){TextView empty=new TextView(this);empty.setText("沒有符合的語言");rows.addView(empty);}
    }
    private void confirm(String code,boolean remove){
        if(!loaded||modelOperation.get())return;
        boolean wifi=getSharedPreferences("style",0).getBoolean("translationUpdateWifi",true);
        new AlertDialog.Builder(this).setTitle((remove?"刪除":"下載")+label(code))
            .setMessage(remove?"刪除後使用此語言離線翻譯時可能需要重新下載。確定刪除？":wifi?"依目前設定僅使用 Wi-Fi 下載。":"可能使用行動網路下載模型，確定繼續？")
            .setNegativeButton("取消",null).setPositiveButton(remove?"刪除":"下載",(d,w)->operate(code,remove,wifi)).show();
    }
    private void operate(String code,boolean remove,boolean wifi){
        if(!modelOperation.compareAndSet(false,true)){status.setText("其他模型正在處理，請稍後重試");return;}
        status.setText((remove?"正在刪除 ":"正在下載 ")+label(code)+(wifi&&!remove?"（等待 Wi-Fi 如未連線）":"")+"…");render();
        try{
            TranslateRemoteModel model=new TranslateRemoteModel.Builder(code).build();
            DownloadConditions.Builder b=new DownloadConditions.Builder();if(wifi)b.requireWifi();
            com.google.android.gms.tasks.Task<Void> task=remove?manager.deleteDownloadedModel(model):manager.download(model,b.build());
            task.addOnCompleteListener(t->{
                modelOperation.set(false);
                if(!alive())return;
                status.setText(label(code)+(t.isSuccessful()?(remove?" 已刪除":" 已下載"):" 處理未完成，請重試"));
                Toast.makeText(this,status.getText(),Toast.LENGTH_SHORT).show();refresh();
            });
        }catch(RuntimeException e){modelOperation.set(false);status.setText("操作未完成，請重試");refresh();}
    }
}
