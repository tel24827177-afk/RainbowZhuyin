package tw.rainbow.zhuyin;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

public final class ThemeActivity extends Activity {
    android.content.SharedPreferences p;
    boolean inner,editing=false,importing=false;
    LinearLayout page; ScrollView scroll; Preview preview;
    ThemeStore.Style draft; Bitmap photo; boolean freshPhoto=false;
    final int PICK=2601;
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){super.onCreate(b);p=getSharedPreferences("style",0);inner=getResources().getConfiguration().screenWidthDp>=600;gallery();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(preview!=null)preview.invalidate();}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    void layout(){scroll=new ScrollView(this);page=column();page.setPadding(dp(14),dp(12),dp(14),dp(20));scroll.addView(page);setContentView(scroll);}
    TextView label(LinearLayout l,String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setPadding(0,dp(6),0,dp(6));l.addView(v);return v;}
    Button button(LinearLayout l,String text,Runnable click){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->click.run());l.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
    String target(){return inner?"內螢幕":"外螢幕";}
    void gallery(){
        editing=false;draft=null;photo=null;freshPhoto=false;preview=null;layout();
        button(page,"‹ 返回鍵盤設定",this::finish);label(page,"鍵盤主題",27);
        label(page,"選擇要套用的螢幕（內外分開儲存）",15);
        RadioGroup group=new RadioGroup(this);group.setOrientation(RadioGroup.HORIZONTAL);
        RadioButton out=new RadioButton(this),in=new RadioButton(this);out.setId(2611);in.setId(2612);out.setText("外螢幕");in.setText("內螢幕");group.addView(out);group.addView(in);group.check(inner?2612:2611);page.addView(group);
        group.setOnCheckedChangeListener((g,id)->{inner=id==2612;gallery();});
        ThemeStore.Style active=ThemeStore.active(p,inner);label(page,"目前："+(active==null?"原本設定":active.name),16);
        button(page,"＋ 三星相簿（直接選照片）",this::pickGallery);
        button(page,"系統照片選擇器",this::pickSystemPhotos);
        button(page,"我的檔案／資料夾選照片",this::pick);
        if(active!=null)button(page,"調整目前主題",()->edit(active.copy(),ThemeStore.photo(this,active.photo),false));
        button(page,"恢復原本設定（僅"+target()+"）",()->{p.edit().remove(ThemeStore.slot(inner)).apply();ThemeStore.cleanup(this,p);gallery();});
        label(page,"我的主題（長按可刪除）",19);
        ArrayList<ThemeStore.Style> saved=ThemeStore.saved(p);if(saved.isEmpty())label(page,"尚無自訂主題，可新增照片或儲存調整後的主題。",14);
        ArrayList<ThemeStore.Style> presets=new ArrayList<>();for(int i=0;i<ThemeStore.NAMES.length;i++)presets.add(ThemeStore.preset(p,i));
        grid(saved,true,active);
        label(page,"內建主題 · 20 款",19);grid(presets,false,active);
        label(page,"照片只儲存在七彩注音的私人空間，不會上傳。原本七彩設定和下載模型不受影響。",13);
    }
    void grid(ArrayList<ThemeStore.Style> list,boolean saved,ThemeStore.Style active){
        for(int i=0;i<list.size();i+=3){LinearLayout row=new LinearLayout(this);page.addView(row,new LinearLayout.LayoutParams(-1,-2));
            for(int j=i;j<i+3;j++){
                if(j>=list.size()){row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));continue;}
                ThemeStore.Style s=list.get(j);LinearLayout tile=column();LinearLayout.LayoutParams cell=new LinearLayout.LayoutParams(0,-2,1);cell.setMargins(dp(3),dp(3),dp(3),dp(5));row.addView(tile,cell);
                View sample=new View(this){final Paint paint=new Paint(3);final Bitmap thumb=ThemeStore.thumbnail(ThemeActivity.this,s.photo);@Override protected void onDraw(Canvas c){ThemeStore.background(c,paint,getWidth(),getHeight(),s,thumb);paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(ThemeStore.keyColor(s));paint.setAlpha(s.opacity*255/100);float w=getWidth(),h=getHeight();for(int y=0;y<3;y++)for(int x=0;x<8;x++)c.drawRoundRect(x*w/8+2,h*.25f+y*h*.18f,x*w/8+w/8-2,h*.25f+(y+1)*h*.18f-2,4,4,paint);paint.setAlpha(255);}};
                tile.addView(sample,new LinearLayout.LayoutParams(-1,dp(76)));
                boolean selected=active!=null&&(saved?!s.id.isEmpty()&&s.id.equals(active.id):active.id.isEmpty()&&active.photo.isEmpty()&&s.preset==active.preset);
                TextView t=label(tile,(selected?"✓ ":"")+s.name,13);t.setGravity(Gravity.CENTER);
                tile.setOnClickListener(v->edit(s.copy(),ThemeStore.photo(this,s.photo),false));sample.setOnClickListener(v->tile.performClick());
                if(saved){View.OnLongClickListener delete=v->{new AlertDialog.Builder(this).setTitle("刪除主題").setMessage("只從我的主題移除；目前正在使用的背景仍會保留。").setNegativeButton("取消",null).setPositiveButton("刪除",(d,w)->{ArrayList<ThemeStore.Style> a=ThemeStore.saved(p);a.removeIf(x->x.id.equals(s.id));ThemeStore.saveList(p,a);ThemeStore.cleanup(this,p);gallery();}).show();return true;};tile.setOnLongClickListener(delete);sample.setOnLongClickListener(delete);}
            }
        }
    }
    private boolean launchPhotoPicker(Intent i){
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try{startActivityForResult(i,PICK);return true;}
        catch(ActivityNotFoundException|SecurityException e){return false;}
    }
    void pickGallery(){
        if(importing)return;
        Intent gallery=new Intent(Intent.ACTION_GET_CONTENT);
        gallery.setType("image/*");gallery.setPackage("com.sec.android.gallery3d");
        if(launchPhotoPicker(gallery))return;
        Intent alternate=new Intent(Intent.ACTION_PICK);
        alternate.setDataAndType(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI,"image/*");
        alternate.setPackage("com.sec.android.gallery3d");
        if(launchPhotoPicker(alternate))return;
        Toast.makeText(this,"三星相簿未提供選圖入口，改用系統照片選擇器",Toast.LENGTH_SHORT).show();
        pickSystemPhotos();
    }
    void pickSystemPhotos(){
        if(importing)return;
        if(Build.VERSION.SDK_INT>=33){
            Intent photos=new Intent(android.provider.MediaStore.ACTION_PICK_IMAGES);
            photos.setType("image/*");
            if(launchPhotoPicker(photos))return;
        }
        Intent photos=new Intent(Intent.ACTION_GET_CONTENT);
        photos.setType("image/*");photos.addCategory(Intent.CATEGORY_OPENABLE);
        if(!launchPhotoPicker(photos))pick();
    }
    void pick(){
        if(importing)return;
        Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");
        if(!launchPhotoPicker(i))Toast.makeText(this,"找不到檔案選擇器",Toast.LENGTH_SHORT).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);if(request!=PICK||result!=RESULT_OK||data==null||importing)return;
        Uri selected=data.getData();
        if(selected==null&&data.getClipData()!=null&&data.getClipData().getItemCount()>0)selected=data.getClipData().getItemAt(0).getUri();
        if(selected==null){Toast.makeText(this,"相簿未回傳照片，請改用系統照片選擇器",Toast.LENGTH_LONG).show();return;}
        final Uri uri=selected;importing=true;Toast.makeText(this,"正在讀取照片…",0).show();
        new Thread(()->{
            Bitmap b=null;
            try{
                if(Build.VERSION.SDK_INT>=28){
                    b=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();float ratio=Math.min(1f,1600f/Math.max(w,h));decoder.setTargetSize(Math.max(1,Math.round(w*ratio)),Math.max(1,Math.round(h*ratio)));decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);});
                }else{
                    BitmapFactory.Options opt=new BitmapFactory.Options();opt.inJustDecodeBounds=true;try(InputStream in=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(in,null,opt);}
                    opt.inSampleSize=1;while(Math.max(opt.outWidth,opt.outHeight)/opt.inSampleSize>1600)opt.inSampleSize*=2;opt.inJustDecodeBounds=false;try(InputStream in=getContentResolver().openInputStream(uri)){b=BitmapFactory.decodeStream(in,null,opt);}
                }
            }catch(Exception|OutOfMemoryError ignored){}
            final Bitmap loaded=b;runOnUiThread(()->{importing=false;if(isFinishing()||isDestroyed())return;if(loaded==null){Toast.makeText(this,"無法讀取照片，請改選其他圖片",1).show();return;}ThemeStore.Style s=ThemeStore.preset(p,2);s.name="我的照片";s.brightness=65;s.opacity=25;edit(s,loaded,true);});
        },"keyboard-theme-import").start();
    }
    void edit(ThemeStore.Style style,Bitmap bitmap,boolean fresh){
        editing=true;draft=style;photo=bitmap;freshPhoto=fresh;layout();button(page,"‹ 返回主題",this::gallery);
        label(page,"主題預覽 · "+target(),23);label(page,"拖曳照片調整位置，使用雙指或滑桿縮放。",14);
        preview=new Preview();page.addView(preview,new LinearLayout.LayoutParams(-1,dp(inner?150:190)));
        slider("背景亮度（0最暗／100最亮）",0,100,draft.brightness,v->draft.brightness=v);
        slider("按鍵底色不透明度（0透明／100實色）",0,100,draft.opacity,v->draft.opacity=v);
        if(draft.preset==1&&photo==null&&!draft.solidBackground)label(page,"純黑主題的亮度可在黑色與炭灰之間調整，方便看出變化。",13);
        if(draft.solidBackground||draft.customKey!=0)button(page,"恢復主題原本背景及按鍵顏色",()->{draft.solidBackground=false;draft.customBg=0;draft.customKey=0;preview.invalidate();});
        if(photo!=null){slider("照片縮放",100,300,draft.zoom,v->draft.zoom=v);button(page,"照片位置置中",()->{draft.x=50;draft.y=50;preview.invalidate();});}
        Switch border=new Switch(this);border.setText("七彩流動邊框（關閉使用固定色）");border.setChecked(draft.rainbowBorder);page.addView(border);border.setOnCheckedChangeListener((v,on)->{draft.rainbowBorder=on;preview.invalidate();});
        Switch text=new Switch(this);text.setText("七彩文字");text.setChecked(ThemeStore.rainbowText(p,draft));page.addView(text);
        Switch fixed=new Switch(this);fixed.setText("使用自訂固定文字色");fixed.setChecked(ThemeStore.fixedText(p,draft));page.addView(fixed);
        text.setOnCheckedChangeListener((v,on)->{draft.rainbowText=on;if(on){draft.fixedTextMode=0;fixed.setChecked(false);}preview.invalidate();});
        fixed.setOnCheckedChangeListener((v,on)->{draft.fixedTextMode=on?1:0;if(on){draft.rainbowText=false;text.setChecked(false);}preview.invalidate();});
        label(page,"亮度與不透明度會即時預覽，按套用後才會儲存。固定文字色與七彩文字互斥；固定文字色可在主設定修改。實際按鍵尺寸仍依原本設定。",13);
        button(page,"套用至"+target(),()->apply(false,null));
        button(page,"儲存到我的主題並套用",()->{
            if(ThemeStore.saved(p).size()>=40){Toast.makeText(this,"已達40組上限，請先刪除不需要的主題",1).show();return;}
            EditText name=new EditText(this);name.setSingleLine(true);name.setText(draft.name);new AlertDialog.Builder(this).setTitle("自訂主題名稱").setView(name).setNegativeButton("取消",null).setPositiveButton("儲存",(d,w)->{String n=name.getText().toString().trim();apply(true,n.isEmpty()?"我的主題":n.substring(0,Math.min(40,n.length())));}).show();
        });
    }
    void slider(String title,int min,int max,int initial,java.util.function.IntConsumer action){TextView v=label(page,title+"："+initial+"%",15);SeekBar b=new SeekBar(this);b.setMax(max-min);b.setProgress(initial-min);page.addView(b);b.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}public void onProgressChanged(SeekBar s,int value,boolean user){int n=value+min;v.setText(title+"："+n+"%");action.accept(n);if(preview!=null)preview.invalidate();}});}
    void apply(boolean save,String name){
        if(draft==null)return;ThemeStore.Style s=draft.copy();
        try{if(freshPhoto&&photo!=null)s.photo=ThemeStore.savePhoto(this,photo);if(save){s.id=UUID.randomUUID().toString();s.name=name;ArrayList<ThemeStore.Style> a=ThemeStore.saved(p);a.add(0,s.copy());ThemeStore.saveList(p,a);}p.edit().putString(ThemeStore.slot(inner),s.json().toString()).apply();ThemeStore.cleanup(this,p);Toast.makeText(this,target()+"主題已套用，重新叫出鍵盤即可查看",1).show();gallery();}
        catch(Exception e){Toast.makeText(this,"照片儲存失敗，請確認手機空間",1).show();}
    }
    @Override public void onBackPressed(){if(editing)gallery();else super.onBackPressed();}
    final class Preview extends View{
        final Paint paint=new Paint(3);float lastX,lastY;final ScaleGestureDetector pinch;
        Preview(){super(ThemeActivity.this);pinch=new ScaleGestureDetector(ThemeActivity.this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){public boolean onScale(ScaleGestureDetector d){draft.zoom=ThemeStore.clamp(Math.round(draft.zoom*d.getScaleFactor()),100,300);invalidate();return true;}});}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();ThemeStore.background(c,paint,w,h,draft,photo);String[] rows={"ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦ","ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ","ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ","ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ⌫"};
            for(int y=0;y<rows.length;y++){String row=rows[y];float cell=w/row.length();for(int x=0;x<row.length();x++)key(c,cell*x,h*y/5,cell,h/5,row.substring(x,x+1),x);}
            String[] bottom={"123","符","注音","空白","。","↵"};float[] widths={1,1,1.3f,3,1,1.3f};float x=0;for(int i=0;i<bottom.length;i++){float width=w*widths[i]/8.6f;key(c,x,h*.8f,width,h/5,bottom[i],i*2);x+=width;}
        }
        void key(Canvas c,float x,float y,float w,float h,String text,int i){
            float gap=dp(2);RectF r=new RectF(x+gap,y+gap,x+w-gap,y+h-gap);paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(ThemeStore.keyColor(draft));paint.setAlpha(draft.opacity*255/100);c.drawRoundRect(r,dp(5),dp(5),paint);paint.setAlpha(255);
            int rainbow=Color.HSVToColor(new float[]{(i*30+90)%360,.85f,1f});int edge=draft.rainbowBorder?rainbow:p.getInt("customBorder",0xff00e5ff);
            if(p.getBoolean("keys",true)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.3f));paint.setColor(edge);c.drawRoundRect(r,dp(5),dp(5),paint);}
            paint.setStyle(Paint.Style.FILL);paint.setColor(ThemeStore.rainbowText(p,draft)&&p.getBoolean("keys",true)?edge:ThemeStore.fixedText(p,draft)?p.getInt("customText",Color.WHITE):ThemeStore.foreground(draft));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(Math.min(dp(text.length()>1?13:20),h*.56f));c.drawText(text,x+w/2,y+h/2-(paint.ascent()+paint.descent())/2,paint);
        }
        @Override public boolean onTouchEvent(MotionEvent e){if(photo==null)return false;pinch.onTouchEvent(e);getParent().requestDisallowInterceptTouchEvent(true);
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){lastX=e.getX();lastY=e.getY();}
            else if(e.getActionMasked()==MotionEvent.ACTION_MOVE){float x=e.getX(),y=e.getY();if(!pinch.isInProgress()&&e.getPointerCount()==1){float scale=ThemeStore.scale(photo,getWidth(),getHeight(),draft);float dx=photo.getWidth()*scale-getWidth(),dy=photo.getHeight()*scale-getHeight();if(dx>1)draft.x=ThemeStore.clamp(Math.round(draft.x-(x-lastX)*100/dx),0,100);if(dy>1)draft.y=ThemeStore.clamp(Math.round(draft.y-(y-lastY)*100/dy),0,100);invalidate();}lastX=x;lastY=y;}
            else if(e.getActionMasked()==MotionEvent.ACTION_POINTER_UP){int other=e.getActionIndex()==0?1:0;if(other<e.getPointerCount()){lastX=e.getX(other);lastY=e.getY(other);}}
            else if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){getParent().requestDisallowInterceptTouchEvent(false);performClick();}
            return true;
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
