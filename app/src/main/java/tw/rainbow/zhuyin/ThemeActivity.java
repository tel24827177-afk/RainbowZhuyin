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
    boolean inner,editing=false,importing=false,cropping=false;
    CropView cropView; ThemeStore.Style beforeCrop; boolean cropFromPreview; SeekBar cropZoom; TextView cropZoomText; boolean syncingCropZoom;
    LinearLayout page; ScrollView scroll; Preview preview;
    ThemeStore.Style draft; Bitmap photo; boolean freshPhoto=false;
    final int PICK=2601;
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle b){super.onCreate(b);p=getSharedPreferences("style",0);inner=getResources().getConfiguration().screenWidthDp>=600;gallery();}
    @Override public void onConfigurationChanged(Configuration c){super.onConfigurationChanged(c);if(preview!=null)preview.invalidate();if(cropView!=null)cropView.invalidate();}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
    void layout(){scroll=new ScrollView(this);page=column();page.setPadding(dp(14),dp(12),dp(14),dp(20));scroll.addView(page);setContentView(scroll);}
    TextView label(LinearLayout l,String text,int size){TextView v=new TextView(this);v.setText(text);v.setTextSize(size);v.setPadding(0,dp(6),0,dp(6));l.addView(v);return v;}
    Button button(LinearLayout l,String text,Runnable click){Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setOnClickListener(v->click.run());l.addView(b,new LinearLayout.LayoutParams(-1,-2));return b;}
    String target(){return inner?"內螢幕":"外螢幕";}
    void gallery(){
        editing=false;cropping=false;cropView=null;beforeCrop=null;cropZoom=null;cropZoomText=null;draft=null;photo=null;freshPhoto=false;preview=null;layout();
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
            final Bitmap loaded=b;runOnUiThread(()->{importing=false;if(isFinishing()||isDestroyed())return;if(loaded==null){Toast.makeText(this,"無法讀取照片，請改選其他圖片",1).show();return;}ThemeStore.Style s=ThemeStore.preset(p,2);s.name="我的照片";s.brightness=65;s.opacity=25;draft=s;photo=loaded;freshPhoto=true;startCrop(false);});
        },"keyboard-theme-import").start();
    }
    void edit(ThemeStore.Style style,Bitmap bitmap,boolean fresh){
        editing=true;cropping=false;cropView=null;beforeCrop=null;cropZoom=null;cropZoomText=null;draft=style;photo=bitmap;freshPhoto=fresh;layout();button(page,"‹ 返回主題",this::gallery);
        label(page,"主題預覽 · "+target(),23);label(page,photo==null?"調整背景亮度及按鍵不透明度。":"已選擇照片範圍，可重新裁切或調整亮度。",14);
        preview=new Preview();float ratio=cropRatio();int pw=Math.min(getResources().getDisplayMetrics().widthPixels-dp(28),Math.round(dp(255)*ratio));LinearLayout.LayoutParams pv=new LinearLayout.LayoutParams(Math.max(dp(100),pw),Math.max(dp(80),Math.round(pw/ratio)));pv.gravity=Gravity.CENTER_HORIZONTAL;page.addView(preview,pv);
        slider("背景亮度（0最暗／100最亮）",0,100,draft.brightness,v->draft.brightness=v);
        slider("按鍵底色不透明度（0透明／100實色）",0,100,draft.opacity,v->draft.opacity=v);
        if(draft.preset==1&&photo==null&&!draft.solidBackground)label(page,"純黑主題的亮度可在黑色與炭灰之間調整，方便看出變化。",13);
        if(draft.solidBackground||draft.customKey!=0)button(page,"恢復主題原本背景及按鍵顏色",()->{draft.solidBackground=false;draft.customBg=0;draft.customKey=0;preview.invalidate();});
        if(photo!=null){button(page,"重新裁切照片／雙指縮放",()->startCrop(true));}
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
    @Override public void onBackPressed(){if(cropping)cancelCrop();else if(editing)gallery();else super.onBackPressed();}
    // Estimate the normal five-row Zhuyin keyboard aspect using the same sizing rules as the IME.
    // When editing the other display, use a representative width until that display is opened.
    float cropRatio(){
        Configuration c=getResources().getConfiguration();boolean currentInner=c.screenWidthDp>=600;
        String suffix=inner?"Inner":"Outer";
        int sw=inner==currentInner?c.screenWidthDp:inner?720:360;
        int sh=inner==currentInner?c.screenHeightDp:inner?780:800;
        int widthPct=ThemeStore.clamp(p.getInt("areaWidth"+suffix,p.getInt("keyAreaWidth",100)),60,100);
        int heightPct=ThemeStore.clamp(p.getInt("height"+suffix,p.getInt("height",100)),55,155);
        int row=Math.max(24,Math.min(Math.round((inner?45:49)*heightPct/100f),(sh-100)/6));
        int bottom=ThemeStore.clamp(p.getInt("bottomSpace"+suffix,3),0,35);
        return Math.max(.8f,Math.min(5f,sw*widthPct/100f/(36+row*5+3+bottom)));
    }
    void startCrop(boolean fromPreview){
        if(photo==null)return;
        cropFromPreview=fromPreview;beforeCrop=draft.copy();cropping=true;editing=true;preview=null;
        draft.solidBackground=false;draft.customBg=0;
        LinearLayout panel=column();panel.setBackgroundColor(Color.BLACK);panel.setPadding(dp(12),dp(44),dp(12),dp(56));
        LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);panel.addView(top,new LinearLayout.LayoutParams(-1,-2));
        Button back=new Button(this);back.setText("‹ 返回");back.setAllCaps(false);top.addView(back,new LinearLayout.LayoutParams(-2,dp(48)));back.setOnClickListener(v->cancelCrop());
        TextView heading=new TextView(this);heading.setText("裁切照片 · "+target());heading.setTextColor(Color.WHITE);heading.setTextSize(20);heading.setGravity(Gravity.CENTER);top.addView(heading,new LinearLayout.LayoutParams(0,-2,1));
        TextView help=new TextView(this);help.setText("雙指撥動縮放，拖曳即可移動\n白色框內為鍵盤背景範圍");help.setTextColor(Color.WHITE);help.setTextSize(15);help.setGravity(Gravity.CENTER);help.setPadding(0,dp(8),0,dp(8));panel.addView(help);
        cropView=new CropView();panel.addView(cropView,new LinearLayout.LayoutParams(-1,0,1));
        cropZoomText=new TextView(this);cropZoomText.setTextColor(Color.WHITE);cropZoomText.setGravity(Gravity.CENTER);panel.addView(cropZoomText,new LinearLayout.LayoutParams(-1,dp(26)));
        cropZoom=new SeekBar(this);cropZoom.setMax(200);panel.addView(cropZoom,new LinearLayout.LayoutParams(-1,-2));cropZoom.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int v,boolean user){if(!syncingCropZoom&&cropView!=null)cropView.zoomTo(v+100,cropView.frame.centerX(),cropView.frame.centerY());}
        });
        LinearLayout actions=new LinearLayout(this);panel.addView(actions,new LinearLayout.LayoutParams(-1,dp(52)));
        Button reset=new Button(this);reset.setText("重設");actions.addView(reset,new LinearLayout.LayoutParams(0,-1,1));reset.setOnClickListener(v->{if(cropView!=null)cropView.resetPosition();});
        Button next=new Button(this);next.setText("下一步");actions.addView(next,new LinearLayout.LayoutParams(0,-1,2));next.setOnClickListener(v->{if(cropView!=null)cropView.savePosition();ThemeStore.Style chosen=draft;Bitmap image=photo;boolean fresh=freshPhoto;edit(chosen,image,fresh);});
        // Keep the TEST31 Activity lifecycle and window behavior unchanged.
        // Reserve conservative padding even if a vendor does not deliver insets.
        panel.setOnApplyWindowInsetsListener((v,insets)->{
            int left=insets.getSystemWindowInsetLeft(),topInset=insets.getSystemWindowInsetTop();
            int right=insets.getSystemWindowInsetRight(),bottom=insets.getSystemWindowInsetBottom();
            int l=Math.max(dp(12),left+dp(8)),t=Math.max(dp(44),topInset+dp(10));
            int r=Math.max(dp(12),right+dp(8)),b=Math.max(dp(56),bottom+dp(12));
            if(v.getPaddingLeft()!=l||v.getPaddingTop()!=t||v.getPaddingRight()!=r||v.getPaddingBottom()!=b)v.setPadding(l,t,r,b);
            return insets;
        });
        setContentView(panel);
        panel.post(()->{if(panel.isAttachedToWindow())panel.requestApplyInsets();});
        updateCropZoom();
    }
    void updateCropZoom(){if(cropZoom==null||draft==null)return;int zoom=cropView==null?draft.zoom:Math.round(cropView.liveZoom);syncingCropZoom=true;if(cropZoom.getProgress()!=zoom-100)cropZoom.setProgress(zoom-100);String title="照片縮放："+zoom+"%";if(!title.contentEquals(cropZoomText.getText()))cropZoomText.setText(title);syncingCropZoom=false;}
    void cancelCrop(){if(cropFromPreview&&beforeCrop!=null){ThemeStore.Style previous=beforeCrop;Bitmap image=photo;boolean fresh=freshPhoto;edit(previous,image,fresh);}else gallery();}
    final class CropView extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
        final RectF frame=new RectF(), image=new RectF();
        final ScaleGestureDetector pinch;
        float liveZoom=draft.zoom,liveX=draft.x/100f,liveY=draft.y/100f;
        float lastX,lastY,lastFocusX,lastFocusY;
        boolean skipMove,scaling;
        final Runnable syncControls=()->updateCropZoom();
        CropView(){super(ThemeActivity.this);
            setContentDescription("照片裁切區，雙指縮放，單指拖曳");
            pinch=new ScaleGestureDetector(ThemeActivity.this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
                @Override public boolean onScaleBegin(ScaleGestureDetector d){
                    scaling=true;lastFocusX=d.getFocusX();lastFocusY=d.getFocusY();return true;
                }
                @Override public boolean onScale(ScaleGestureDetector d){
                    float fx=d.getFocusX(),fy=d.getFocusY();
                    transform(liveZoom*d.getScaleFactor(),lastFocusX,lastFocusY,fx,fy);
                    lastFocusX=fx;lastFocusY=fy;return true;
                }
                @Override public void onScaleEnd(ScaleGestureDetector d){scaling=false;savePosition();updateCropZoom();}
            });
            pinch.setQuickScaleEnabled(false);
        }
        float bound(float v,float lo,float hi){return Math.max(lo,Math.min(hi,v));}
        void geometry(){
            float ratio=cropRatio(),w=getWidth()*.92f,h=w/ratio;
            if(h>getHeight()*.72f){h=getHeight()*.72f;w=h*ratio;}
            frame.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
            if(photo==null||w<=0||h<=0){image.setEmpty();return;}
            float scale=Math.max(w/photo.getWidth(),h/photo.getHeight())*liveZoom/100f;
            float bw=photo.getWidth()*scale,bh=photo.getHeight()*scale;
            float left=frame.left-(bw-w)*liveX,top=frame.top-(bh-h)*liveY;
            image.set(left,top,left+bw,top+bh);
        }
        void position(float left,float top){
            float dx=image.width()-frame.width(),dy=image.height()-frame.height();
            if(dx>0.01f)liveX=bound((frame.left-left)/dx,0f,1f);
            if(dy>0.01f)liveY=bound((frame.top-top)/dy,0f,1f);
        }
        void savePosition(){
            draft.zoom=ThemeStore.clamp(Math.round(liveZoom),100,300);
            draft.x=ThemeStore.clamp(Math.round(liveX*100),0,100);
            draft.y=ThemeStore.clamp(Math.round(liveY*100),0,100);
        }
        void resetPosition(){liveZoom=100;liveX=.5f;liveY=.5f;savePosition();postInvalidateOnAnimation();updateCropZoom();}
        void queueControls(){removeCallbacks(syncControls);postOnAnimation(syncControls);}
        void transform(float zoom,float oldX,float oldY,float newX,float newY){
            geometry();if(image.isEmpty())return;
            float u=(oldX-image.left)/image.width(),v=(oldY-image.top)/image.height();
            liveZoom=bound(zoom,100f,300f);geometry();
            position(newX-u*image.width(),newY-v*image.height());
            postInvalidateOnAnimation();queueControls();
        }
        void zoomTo(int zoom,float fx,float fy){
            geometry();if(image.isEmpty())return;
            fx=bound(fx,frame.left,frame.right);fy=bound(fy,frame.top,frame.bottom);
            transform(zoom,fx,fy,fx,fy);savePosition();
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);c.drawColor(Color.BLACK);geometry();if(image.isEmpty())return;
            paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);paint.setAlpha(255);c.drawBitmap(photo,null,image,paint);
            paint.setColor(0x99000000);c.drawRect(0,0,getWidth(),frame.top,paint);c.drawRect(0,frame.bottom,getWidth(),getHeight(),paint);c.drawRect(0,frame.top,frame.left,frame.bottom,paint);c.drawRect(frame.right,frame.top,getWidth(),frame.bottom,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setColor(Color.WHITE);paint.setStrokeWidth(dp(1.5f));c.drawRect(frame,paint);paint.setStyle(Paint.Style.FILL);
        }
        @Override public boolean onTouchEvent(MotionEvent e){
            if(photo==null)return false;
            int action=e.getActionMasked();
            if(action==MotionEvent.ACTION_DOWN){getParent().requestDisallowInterceptTouchEvent(true);lastX=e.getX();lastY=e.getY();skipMove=false;scaling=false;}
            pinch.onTouchEvent(e);
            switch(action){
                case MotionEvent.ACTION_POINTER_DOWN:skipMove=true;break;
                case MotionEvent.ACTION_POINTER_UP:{
                    int other=e.getActionIndex()==0?1:0;
                    if(other<e.getPointerCount()){lastX=e.getX(other);lastY=e.getY(other);}
                    skipMove=true;break;
                }
                case MotionEvent.ACTION_MOVE:
                    if(e.getPointerCount()==1&&!scaling&&!pinch.isInProgress()){
                        float x=e.getX(),y=e.getY();
                        if(!skipMove){geometry();if(!image.isEmpty()){position(image.left+x-lastX,image.top+y-lastY);postInvalidateOnAnimation();}}
                        lastX=x;lastY=y;skipMove=false;
                    }else skipMove=true;
                    break;
                case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:
                    savePosition();updateCropZoom();getParent().requestDisallowInterceptTouchEvent(false);
                    if(action==MotionEvent.ACTION_UP)performClick();break;
                default:break;
            }return true;
        }
        @Override protected void onDetachedFromWindow(){removeCallbacks(syncControls);super.onDetachedFromWindow();}
        @Override public boolean performClick(){super.performClick();return true;}
    }
    final class Preview extends View{
        final Paint paint=new Paint(3);
        final KeyFont font=new KeyFont(p);
        Preview(){super(ThemeActivity.this);font.prepare(paint);}
        @Override protected void onDraw(Canvas c){
            float w=getWidth(),h=getHeight();ThemeStore.background(c,paint,w,h,draft,photo);String[] rows={"ㄅㄉˇˋㄓˊ˙ㄚㄞㄢㄦ","ㄆㄊㄍㄐㄔㄗㄧㄛㄟㄣ","ㄇㄋㄎㄑㄕㄘㄨㄜㄠㄤ","ㄈㄌㄏㄒㄖㄙㄩㄝㄡㄥ⌫"};
            for(int y=0;y<rows.length;y++){String row=rows[y];float cell=w/row.length();for(int x=0;x<row.length();x++)key(c,cell*x,h*y/5,cell,h/5,row.substring(x,x+1),x);}
            String[] bottom={"123","符","注音","空白","。","↵"};float[] widths={1,1,1.3f,3,1,1.3f};float x=0;for(int i=0;i<bottom.length;i++){float width=w*widths[i]/8.6f;key(c,x,h*.8f,width,h/5,bottom[i],i*2);x+=width;}
            if(font.moving() && isShown()) postInvalidateDelayed(45);
        }
        void key(Canvas c,float x,float y,float w,float h,String text,int i){
            float gap=dp(2);RectF r=new RectF(x+gap,y+gap,x+w-gap,y+h-gap);paint.setShader(null);paint.setStyle(Paint.Style.FILL);paint.setColor(ThemeStore.keyColor(draft));paint.setAlpha(draft.opacity*255/100);c.drawRoundRect(r,dp(5),dp(5),paint);paint.setAlpha(255);
            int rainbow=Color.HSVToColor(new float[]{(i*30+90)%360,.85f,1f});int edge=draft.rainbowBorder?rainbow:p.getInt("customBorder",0xff00e5ff);
            if(p.getBoolean("keys",true)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.3f));paint.setColor(edge);c.drawRoundRect(r,dp(5),dp(5),paint);}
            paint.setStyle(Paint.Style.FILL);paint.setColor(ThemeStore.rainbowText(p,draft)&&p.getBoolean("keys",true)?edge:ThemeStore.fixedText(p,draft)?p.getInt("customText",Color.WHITE):ThemeStore.foreground(draft));paint.setTextAlign(Paint.Align.CENTER);paint.setTextSize(Math.min(dp(text.length()>1?13:20),h*.56f));font.apply(paint,x+w/2,y+h/2,paint.measureText(text),paint.getTextSize());c.drawText(text,x+w/2,y+h/2-(paint.ascent()+paint.descent())/2,paint);paint.setShader(null);paint.setAlpha(255);
        }
        @Override public boolean performClick(){super.performClick();return true;}
    }
}
