package tw.rainbow.zhuyin;

import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.net.*;
import javax.net.ssl.HttpsURLConnection;
import java.util.*;
import java.util.concurrent.*;

final class GifPanel extends LinearLayout {
    final RainbowIme ime;
    final int session;
    final Handler main=new Handler(Looper.getMainLooper());
    final ExecutorService pool=Executors.newFixedThreadPool(3);
    final TextView status;
    final LinearLayout tiles;
    final Button copy;
    final String apiKey;
    final ArrayList<AnimatedImageDrawable> animations=new ArrayList<>();
    volatile boolean disposed;
    volatile int generation;
    String copyLink="";
    boolean sending;
    GifPanel(RainbowIme host,String query){
        super(host);ime=host;session=host.session;apiKey=host.pref.getString("gifApiKey","").trim();
        setOrientation(VERTICAL);
        HorizontalScrollView tabs=new HorizontalScrollView(host);tabs.setHorizontalScrollBarEnabled(false);LinearLayout row=host.row();tabs.addView(row,new LayoutParams(-2,-1));addView(tabs,new LayoutParams(-1,host.dp(36)));
        String[] names={"熱門","開心","尷尬","生氣","可愛","動物","謝謝"},terms={"","開心","尷尬","生氣","可愛","動物","謝謝"};
        for(int i=0;i<names.length;i++){final String q=terms[i];Button b=new Button(host);b.setText(names[i]);b.setAllCaps(false);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(host.dp(8),0,host.dp(8),0);row.addView(b,new LayoutParams(-2,-1));b.setOnClickListener(v->load(q));}
        status=new TextView(host);status.setTextColor(host.panelTextColor());status.setTextSize(13);addView(status,new LayoutParams(-1,-2));
        copy=new Button(host);copy.setText("複製選取 GIF 的連結");copy.setVisibility(GONE);addView(copy,new LayoutParams(-1,host.dp(40)));copy.setOnClickListener(v->{if(!active()||copyLink.isEmpty())return;ClipboardManager cm=(ClipboardManager)ime.getSystemService(Context.CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("GIF",copyLink));status.setText("已複製 GIF 連結，可自行貼上");});
        ScrollView scroll=new ScrollView(host);tiles=new LinearLayout(host);tiles.setOrientation(VERTICAL);scroll.addView(tiles);addView(scroll,new LayoutParams(-1,0,1));
        TextView brand=new TextView(host);brand.setText("Powered by GIPHY");brand.setTextColor(host.panelTextColor());brand.setTextSize(11);brand.setGravity(Gravity.END);addView(brand,new LayoutParams(-1,-2));
        load(query);
    }
    boolean active(){return !disposed&&ime.session==session&&ime.mode==RainbowIme.Mode.GIF&&!ime.sensitive&&ime.isInputViewShown();}
    void stopAnimations(){if(Build.VERSION.SDK_INT>=28){for(AnimatedImageDrawable d:animations)d.stop();animations.clear();}}
    void dispose(){disposed=true;generation++;stopAnimations();pool.shutdownNow();main.removeCallbacksAndMessages(null);}
    private void post(int token,Runnable action){main.post(()->{if(active()&&generation==token)action.run();});}
    private static boolean allowed(URL u,boolean api){
        if(!"https".equalsIgnoreCase(u.getProtocol()))return false;String h=u.getHost().toLowerCase(Locale.ROOT);
        return api?h.equals("api.giphy.com"):h.equals("giphy.com")||h.endsWith(".giphy.com");
    }
    private static byte[] bytes(String address,int max,boolean api)throws Exception{
        URL u=new URL(address);
        for(int redirects=0;redirects<4;redirects++){
            if(!allowed(u,api))throw new IOException("不支援的圖庫網址");
            HttpsURLConnection c=(HttpsURLConnection)u.openConnection();c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
            try{
                int code=c.getResponseCode();
                if(code>=300&&code<400){String location=c.getHeaderField("Location");if(location==null)throw new IOException("圖庫轉址失敗");u=new URL(u,location);continue;}
                if(code!=200)throw new IOException("HTTP "+code);
                long len=c.getContentLengthLong();if(len>max)throw new IOException("圖片超過大小限制");
                try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                    byte[] buf=new byte[8192];int n,total=0;while((n=in.read(buf))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException();total+=n;if(total>max)throw new IOException("圖片超過大小限制");out.write(buf,0,n);}return out.toByteArray();
                }
            }finally{c.disconnect();}
        }
        throw new IOException("圖庫轉址過多");
    }
    void load(String query){
        final int token=++generation;stopAnimations();tiles.removeAllViews();copy.setVisibility(GONE);copyLink="";
        if(apiKey.isEmpty()){status.setText("尚未設定 GIPHY API 金鑰。請到七彩注音齒輪設定 → 設定 GIF 圖庫 API 金鑰。");return;}
        status.setText(query.isEmpty()?"載入熱門 GIF…":"搜尋："+query+"…");
        pool.execute(()->{
            try{
                String base="https://api.giphy.com/v1/gifs/"+(query.isEmpty()?"trending":"search");
                Uri.Builder uri=Uri.parse(base).buildUpon().appendQueryParameter("api_key",apiKey).appendQueryParameter("limit","12").appendQueryParameter("rating","g");
                if(!query.isEmpty())uri.appendQueryParameter("q",query).appendQueryParameter("lang","zh-TW");
                JSONArray data=new JSONObject(new String(bytes(uri.build().toString(),2*1024*1024,true),java.nio.charset.StandardCharsets.UTF_8)).getJSONArray("data");
                ArrayList<Item> items=new ArrayList<>();
                for(int i=0;i<data.length();i++){JSONObject o=data.getJSONObject(i),images=o.getJSONObject("images");JSONObject preview=images.optJSONObject("fixed_width_small"),full=images.optJSONObject("downsized");if(full==null)full=images.optJSONObject("original");if(preview==null||full==null)continue;String p=preview.optString("url"),f=full.optString("url"),link=o.optString("url");if(!p.isEmpty()&&!f.isEmpty())items.add(new Item(o.optString("title","GIF"),p,f,link));}
                post(token,()->render(items,token));
            }catch(Exception e){post(token,()->status.setText("GIF 載入失敗：請確認網路、API 金鑰或使用額度。"));}
        });
    }
    static final class Item{final String title,preview,full,link;Item(String t,String p,String f,String l){title=t;preview=p;full=f;link=l;}}
    void render(List<Item> items,int token){
        status.setText(items.isEmpty()?"沒有搜尋結果":"點選 GIF 插入；不支援圖片輸入的 APP 可改複製連結。");
        for(int i=0;i<items.size();i+=2){LinearLayout row=ime.row();tiles.addView(row,new LayoutParams(-1,ime.dp(105)));
            for(int j=i;j<Math.min(i+2,items.size());j++){
                Item item=items.get(j);ImageView image=new ImageView(ime);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setContentDescription(item.title);image.setBackgroundColor(ime.keyFill());image.setPadding(ime.dp(3),ime.dp(3),ime.dp(3),ime.dp(3));row.addView(image,new LayoutParams(0,-1,1));image.setOnClickListener(v->send(item));
                pool.execute(()->{try{byte[] data=bytes(item.preview,2*1024*1024,false);Drawable d;
                    if(Build.VERSION.SDK_INT>=28){d=ImageDecoder.decodeDrawable(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(data)),(decoder,info,source)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();if(w>240||h>240){float ratio=Math.min(240f/w,240f/h);decoder.setTargetSize(Math.max(1,Math.round(w*ratio)),Math.max(1,Math.round(h*ratio)));}});}
                    else{BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=2;Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length,options);d=bitmap==null?null:new BitmapDrawable(getResources(),bitmap);}
                    if(d!=null)post(token,()->{image.setImageDrawable(d);if(Build.VERSION.SDK_INT>=28&&d instanceof AnimatedImageDrawable){AnimatedImageDrawable anim=(AnimatedImageDrawable)d;animations.add(anim);anim.start();}});
                }catch(Exception ignored){}});
            }
        }
    }
    void fallback(Item item){copyLink=item.link;copy.setVisibility(copyLink.isEmpty()?GONE:VISIBLE);status.setText("目前 APP 不接受 GIF 圖片輸入，可使用下方按鈕複製連結。");}
    void send(Item item){
        if(!active()||sending)return;EditorInfo editor=ime.getCurrentInputEditorInfo();boolean supported=false;
        if(editor!=null&&editor.contentMimeTypes!=null)for(String type:editor.contentMimeTypes)if(type!=null&&ClipDescription.compareMimeTypes("image/gif",type)){supported=true;break;}
        if(!supported){fallback(item);return;}
        final int token=generation;sending=true;status.setText("下載並準備插入 GIF…");
        pool.execute(()->{
            File file=null;
            try{
                byte[] gif=bytes(item.full,8*1024*1024,false);
                if(gif.length<6||gif[0]!='G'||gif[1]!='I'||gif[2]!='F')throw new IOException("不是 GIF 圖片");
                file=GifShareProvider.save(ime,gif);
                final File ready=file;
                main.post(()->{
                    sending=false;
                    if(!active()||token!=generation){ready.delete();return;}
                    try{
                        InputConnection connection=ime.getCurrentInputConnection();
                        Uri content=Uri.parse("content://"+ime.getPackageName()+".gifshare/"+ready.getName());
                        InputContentInfo info=new InputContentInfo(content,new ClipDescription(item.title,new String[]{"image/gif"}),null);
                        if(connection!=null&&connection.commitContent(info,InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,null)){status.setText("GIF 已交給目前 APP，請確認是否需要按送出");}
                        else {ready.delete();fallback(item);}
                    }catch(RuntimeException e){ready.delete();fallback(item);}
                });
            }catch(Exception e){if(file!=null)file.delete();main.post(()->{sending=false;if(active()&&token==generation)status.setText("GIF 下載失敗或超過8MB，請選其他圖片。");});}
        });
    }
}
