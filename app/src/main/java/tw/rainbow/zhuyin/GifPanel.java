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
    final Button copy,more;
    final ScrollView scroll;
    final ExecutorService requests=Executors.newSingleThreadExecutor();
    final ArrayList<Tile> previews=new ArrayList<>();
    final Set<String> seen=new HashSet<>();
    final ArrayList<Item> all=new ArrayList<>();
    final int columns;
    int nextOffset=0;boolean loading=false,hasMore=false,localList=false;
    String currentQuery="";
    final Runnable visibleTask=()->loadVisible();
    final String apiKey;
    final ArrayList<AnimatedImageDrawable> animations=new ArrayList<>();
    volatile boolean disposed;
    volatile int generation;
    String copyLink="";
    boolean sending;
    GifPanel(RainbowIme host,String query){
        super(host);ime=host;session=host.session;apiKey=host.pref.getString("gifApiKey","").trim();
        setOrientation(VERTICAL);columns=host.inner()?4:2;
        HorizontalScrollView tabs=new HorizontalScrollView(host);tabs.setHorizontalScrollBarEnabled(false);LinearLayout row=host.row();tabs.addView(row,new LayoutParams(-2,-1));addView(tabs,new LayoutParams(-1,host.dp(36)));
        String[] names={"熱門","最近","最愛","開心","尷尬","生氣","可愛","動物","搞笑","謝謝","晚安","愛情"},terms={"","@recent","@favorite","開心","尷尬","生氣","可愛","動物","搞笑","謝謝","晚安","愛情"};
        for(int i=0;i<names.length;i++){final String q=terms[i];Button b=new Button(host);b.setText(names[i]);b.setAllCaps(false);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(host.dp(8),0,host.dp(8),0);row.addView(b,new LayoutParams(-2,-1));b.setOnClickListener(v->load(q));}
        status=new TextView(host);status.setTextColor(host.panelTextColor());status.setTextSize(13);addView(status,new LayoutParams(-1,-2));
        copy=new Button(host);copy.setText("複製選取 GIF 的連結");copy.setVisibility(GONE);addView(copy,new LayoutParams(-1,host.dp(40)));copy.setOnClickListener(v->{if(!active()||copyLink.isEmpty())return;ClipboardManager cm=(ClipboardManager)ime.getSystemService(Context.CLIPBOARD_SERVICE);cm.setPrimaryClip(ClipData.newPlainText("GIF",copyLink));status.setText("已複製 GIF 連結，可自行貼上");});
        scroll=new ScrollView(host);tiles=new LinearLayout(host);tiles.setOrientation(VERTICAL);scroll.addView(tiles);addView(scroll,new LayoutParams(-1,0,1));
        more=new Button(host);more.setText("載入更多 GIF");more.setTextSize(12);more.setVisibility(GONE);addView(more,new LayoutParams(-1,host.dp(32)));more.setOnClickListener(v->requestPage());
        scroll.setOnScrollChangeListener((v,x,y,oldX,oldY)->{scheduleVisible();if(y>oldY&&tiles.getHeight()-y-scroll.getHeight()<ime.dp(160)&&hasMore&&!loading)requestPage();});
        scroll.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->scheduleVisible());
        TextView brand=new TextView(host);brand.setText("Powered by GIPHY");brand.setTextColor(host.panelTextColor());brand.setTextSize(11);brand.setGravity(Gravity.END);addView(brand,new LayoutParams(-1,-2));
        load(query);
    }
    boolean active(){return !disposed&&ime.session==session&&ime.mode==RainbowIme.Mode.GIF&&!ime.sensitive&&ime.isInputViewShown();}
    void stopAnimations(){if(Build.VERSION.SDK_INT>=28){for(AnimatedImageDrawable d:animations)d.stop();animations.clear();}}
    void dispose(){disposed=true;generation++;stopAnimations();pool.shutdownNow();requests.shutdownNow();main.removeCallbacksAndMessages(null);}
    private void post(int token,Runnable action){main.post(()->{if(!disposed&&ime.session==session&&ime.mode==RainbowIme.Mode.GIF&&!ime.sensitive&&generation==token)action.run();});}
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
    String storedKey(boolean favorite){return favorite?"gifFavoriteIds":"gifRecentIds";}
    ArrayList<String> stored(boolean favorite){
        ArrayList<String> out=new ArrayList<>();
        try{JSONArray array=new JSONArray(ime.pref.getString(storedKey(favorite),"[]"));for(int i=0;i<array.length();i++){String id=array.optString(i);if(id.matches("[A-Za-z0-9_-]{1,80}"))out.add(id);}}catch(Exception ignored){}
        return out;
    }
    void saveIds(boolean favorite,ArrayList<String> ids){
        while(ids.size()>50)ids.remove(ids.size()-1);
        ime.pref.edit().putString(storedKey(favorite),new JSONArray(ids).toString()).apply();
    }
    void recent(Item item){if(item.id.isEmpty())return;ArrayList<String> ids=stored(false);ids.remove(item.id);ids.add(0,item.id);saveIds(false,ids);}
    void favorite(Item item){
        if(item.id.isEmpty())return;ArrayList<String> ids=stored(true);boolean removed=ids.remove(item.id);if(!removed)ids.add(0,item.id);saveIds(true,ids);
        Toast.makeText(ime,removed?"已移除最愛":"已加入最愛",Toast.LENGTH_SHORT).show();
        if("@favorite".equals(currentQuery))load(currentQuery);
    }
    void load(String query){
        generation++;stopAnimations();tiles.removeAllViews();previews.clear();seen.clear();all.clear();scroll.scrollTo(0,0);
        copy.setVisibility(GONE);copyLink="";loading=false;nextOffset=0;hasMore=true;currentQuery=query;localList="@recent".equals(query)||"@favorite".equals(query);
        if(apiKey.isEmpty()){hasMore=false;more.setVisibility(GONE);status.setText("尚未設定 GIPHY API 金鑰。請到七彩注音齒輪設定 → 設定 GIF 圖庫 API 金鑰。");return;}
        requestPage();
    }
    void requestPage(){
        if(disposed||loading||!hasMore)return;
        final int token=generation,offset=nextOffset;
        final String query=currentQuery;
        final ArrayList<String> ids=localList?stored("@favorite".equals(query)):null;
        if(ids!=null&&ids.isEmpty()){hasMore=false;more.setVisibility(GONE);status.setText("@favorite".equals(query)?"長按 GIF 加入最愛":"尚無最近使用的 GIF");return;}
        loading=true;more.setVisibility(GONE);status.setText(offset>0?"正在載入更多 GIF…":query.isEmpty()?"載入熱門 GIF…":ids!=null?"載入收藏 GIF…":"搜尋："+query+"…");
        requests.execute(()->{
            try{
                String base="https://api.giphy.com/v1/gifs"+(ids!=null?"":query.isEmpty()?"/trending":"/search");
                Uri.Builder uri=Uri.parse(base).buildUpon().appendQueryParameter("api_key",apiKey);
                if(ids!=null)uri.appendQueryParameter("ids",android.text.TextUtils.join(",",ids));
                else{
                    uri.appendQueryParameter("limit","50").appendQueryParameter("offset",Integer.toString(offset)).appendQueryParameter("rating","g");
                    if(!query.isEmpty())uri.appendQueryParameter("q",query).appendQueryParameter("lang","zh");
                }
                JSONObject response=new JSONObject(new String(bytes(uri.build().toString(),8*1024*1024,true),java.nio.charset.StandardCharsets.UTF_8));
                JSONArray data=response.getJSONArray("data");JSONObject page=response.optJSONObject("pagination");
                int count=data.length(),total=page==null?-1:page.optInt("total_count",-1);
                ArrayList<Item> items=new ArrayList<>();
                for(int i=0;i<count;i++){
                    JSONObject o=data.getJSONObject(i),images=o.optJSONObject("images");if(images==null)continue;
                    JSONObject preview=images.optJSONObject("fixed_width_small"),full=images.optJSONObject("downsized");if(full==null)full=images.optJSONObject("original");if(preview==null||full==null)continue;
                    String p=preview.optString("url"),f=full.optString("url"),link=o.optString("url"),id=o.optString("id");if(!p.isEmpty()&&!f.isEmpty()&&!id.isEmpty())items.add(new Item(id,o.optString("title","GIF"),p,f,link));
                }
                if(ids!=null)items.sort(Comparator.comparingInt(item->ids.indexOf(item.id)));
                final int next=offset+count;final boolean again=ids==null&&count>0&&next<=4999&&(total>=0?next<total:count==50);
                post(token,()->{
                    loading=false;nextOffset=next;hasMore=again;
                    for(Item item:items)if(seen.add(item.id)){all.add(item);append(item,token);}
                    more.setText("載入更多 GIF");more.setVisibility(hasMore?VISIBLE:GONE);
                    status.setText(all.isEmpty()?"沒有搜尋結果":"已載入 "+all.size()+" 張｜點選插入・長按收藏");
                    scheduleVisible();
                });
            }catch(Exception e){post(token,()->{loading=false;more.setText("重新載入");more.setVisibility(VISIBLE);status.setText("GIF 載入失敗：請確認網路、API 金鑰或使用額度。");});}
        });
    }
    static final class Item{final String id,title,preview,full,link;Item(String id,String t,String p,String f,String l){this.id=id;title=t;preview=p;full=f;link=l;}}
    static final class Tile{final Item item;final ImageView image;boolean busy=false;long retryAfter=0;Tile(Item i,ImageView v){item=i;image=v;}}
    void append(Item item,int token){
        LinearLayout row;
        if((all.size()-1)%columns==0){
            row=ime.row();row.setWeightSum(columns);
            tiles.addView(row,new LayoutParams(-1,ime.dp(ime.inner()?116:108)));
        }else row=(LinearLayout)tiles.getChildAt(tiles.getChildCount()-1);
        ImageView image=new ImageView(ime);image.setScaleType(ImageView.ScaleType.CENTER_CROP);image.setContentDescription(item.title);image.setBackgroundColor(ime.keyFill());
        LayoutParams p=new LayoutParams(0,-1,1);p.setMargins(ime.dp(2),ime.dp(2),ime.dp(2),ime.dp(2));row.addView(image,p);
        Tile tile=new Tile(item,image);previews.add(tile);
        image.setOnClickListener(v->send(item));image.setOnLongClickListener(v->{favorite(item);return true;});
    }
    void updatePowerVisibility(){
        if(disposed)return;
        if(!ime.powerVisualsAllowed(this)){main.removeCallbacks(visibleTask);stopAnimations();}
        else scheduleVisible();
    }
    @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(ime!=null&&ime.smartPower())updatePowerVisibility();}
    @Override protected void onVisibilityChanged(View changedView,int visibility){super.onVisibilityChanged(changedView,visibility);if(ime!=null&&ime.smartPower())updatePowerVisibility();}
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(ime!=null&&ime.smartPower())updatePowerVisibility();}
    @Override protected void onDetachedFromWindow(){if(ime!=null&&ime.smartPower()){main.removeCallbacks(visibleTask);stopAnimations();}super.onDetachedFromWindow();}
    void scheduleVisible(){if(disposed)return;main.removeCallbacks(visibleTask);if(!ime.powerVisualsAllowed(this)){stopAnimations();return;}main.postDelayed(visibleTask,100);}
    void loadVisible(){
        if(disposed||scroll.getHeight()==0)return;
        if(!ime.powerVisualsAllowed(this)){stopAnimations();return;}
        int top=scroll.getScrollY(),bottom=top+scroll.getHeight();
        for(Tile tile:previews){
            View parent=(View)tile.image.getParent();int y=parent.getTop();int margin=ime.smartPower()?0:ime.dp(100);boolean visible=y+parent.getHeight()>top-margin&&y<bottom+margin;
            Drawable old=tile.image.getDrawable();
            if(!visible){
                if(Build.VERSION.SDK_INT>=28&&old instanceof AnimatedImageDrawable){((AnimatedImageDrawable)old).stop();animations.remove(old);}
                if(y+parent.getHeight()<top-ime.dp(240)||y>bottom+ime.dp(240))tile.image.setImageDrawable(null);
                continue;
            }
            if(old!=null){if(Build.VERSION.SDK_INT>=28&&old instanceof AnimatedImageDrawable&&!((AnimatedImageDrawable)old).isRunning()){AnimatedImageDrawable anim=(AnimatedImageDrawable)old;if(!animations.contains(anim))animations.add(anim);anim.start();}continue;}
            if(tile.busy||android.os.SystemClock.uptimeMillis()<tile.retryAfter)continue;
            tile.busy=true;final int token=generation;
            pool.execute(()->{
                Drawable drawable=null;
                try{byte[] data=bytes(tile.item.preview,2*1024*1024,false);
                    if(Build.VERSION.SDK_INT>=28)drawable=ImageDecoder.decodeDrawable(ImageDecoder.createSource(java.nio.ByteBuffer.wrap(data)),(decoder,info,source)->{int w=info.getSize().getWidth(),h=info.getSize().getHeight();if(w>240||h>240){float ratio=Math.min(240f/w,240f/h);decoder.setTargetSize(Math.max(1,Math.round(w*ratio)),Math.max(1,Math.round(h*ratio)));}});
                    else{Bitmap bitmap=BitmapFactory.decodeByteArray(data,0,data.length);if(bitmap!=null)drawable=new BitmapDrawable(getResources(),bitmap);}
                }catch(Exception ignored){}
                final Drawable d=drawable;
                post(token,()->{tile.busy=false;if(d==null){tile.retryAfter=android.os.SystemClock.uptimeMillis()+15000;return;}tile.image.setImageDrawable(d);scheduleVisible();});
            });
        }
    }
    void fallback(Item item){recent(item);copyLink=item.link;copy.setVisibility(copyLink.isEmpty()?GONE:VISIBLE);status.setText("目前 APP 不接受 GIF 圖片輸入，可使用下方按鈕複製連結。");}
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
                        if(connection!=null&&connection.commitContent(info,InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION,null)){recent(item);status.setText("GIF 已交給目前 APP，請確認是否需要按送出");}
                        else {ready.delete();fallback(item);}
                    }catch(RuntimeException e){ready.delete();fallback(item);}
                });
            }catch(Exception e){if(file!=null)file.delete();main.post(()->{sending=false;if(active()&&token==generation)status.setText("GIF 下載失敗或超過8MB，請選其他圖片。");});}
        });
    }
}
