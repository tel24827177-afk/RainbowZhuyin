package tw.rainbow.zhuyin;

import android.content.*;
import android.graphics.*;
import org.json.*;
import java.io.*;
import java.util.*;

final class ThemeStore {
    static final String[] NAMES={"經典白色","純黑","七彩極光","科技藍","玫瑰金","星空紫","冰藍漸層","夕陽漸層","深海綠","糖果七彩","薄荷綠","櫻花粉","晨曦金","霧灰","深夜藍","森林綠","紫藍霓虹","珊瑚橙","薰衣草","海洋藍"};
    static final int[][] COLORS={
        {0xfff8fafc,0xffdce5ed},{0xff000000,0xff141414},{0xff156b72,0xff53389c,0xffbb396c},
        {0xff081128,0xff1359a5},{0xfff4d8b7,0xffb96b80},{0xff10102c,0xff7431ab},
        {0xffafe8ff,0xffdeeffb},{0xfffc9260,0xffeec4df,0xff8389d9},{0xff0e454d,0xff121e27},
        {0xffffc3dd,0xffc1bcff,0xffaaf5ee},{0xffb3e5c9,0xffdff6ec},{0xfff8d2dd,0xffffeef2},
        {0xfff5d283,0xfffcf1d5},{0xffc6cdd7,0xffeef0f3},{0xff071024,0xff293b72},
        {0xff143d2b,0xff3c7555},{0xff24205f,0xff8534bc,0xff186c9d},{0xffc74e49,0xfff5a873},
        {0xffbdb2e5,0xfff1e8ff},{0xff0d4f82,0xff48a8c3}
    };
    static class Style {
        String id="",name="",photo="";
        int preset=2,brightness=65,opacity=25,zoom=100,x=50,y=50;
        int customBg=0,customKey=0,fixedTextMode=-1; boolean solidBackground=false;
        boolean rainbowBorder=true,rainbowText=true;
        JSONObject json(){JSONObject o=new JSONObject();try{o.put("id",id).put("name",name).put("photo",photo).put("preset",preset).put("brightness",brightness).put("opacity",opacity).put("zoom",zoom).put("x",x).put("y",y).put("rainbowBorder",rainbowBorder).put("rainbowText",rainbowText).put("customBg",customBg).put("customKey",customKey).put("solidBackground",solidBackground).put("fixedTextMode",fixedTextMode);}catch(JSONException ignored){}return o;}
        static Style read(JSONObject o){Style s=new Style();s.id=o.optString("id");s.name=o.optString("name");s.photo=o.optString("photo");if(!validPhoto(s.photo))s.photo="";s.preset=clamp(o.optInt("preset",2),0,COLORS.length-1);s.brightness=clamp(o.optInt("brightness",65),0,100);s.opacity=clamp(o.optInt("opacity",25),0,100);s.zoom=clamp(o.optInt("zoom",100),100,300);s.x=clamp(o.optInt("x",50),0,100);s.y=clamp(o.optInt("y",50),0,100);s.rainbowBorder=o.optBoolean("rainbowBorder",true);s.rainbowText=o.optBoolean("rainbowText",true);s.customBg=o.optInt("customBg",0);s.customKey=o.optInt("customKey",0);s.solidBackground=o.optBoolean("solidBackground",false);s.fixedTextMode=clamp(o.optInt("fixedTextMode",-1),-1,1);return s;}
        Style copy(){return read(json());}
    }
    static int clamp(int a,int min,int max){return Math.min(max,Math.max(min,a));}
    static String slot(boolean inner){return inner?"theme26Inner":"theme26Outer";}
    static Style active(SharedPreferences p,boolean inner){String s=p.getString(slot(inner),"");if(s.isEmpty())return null;try{return Style.read(new JSONObject(s));}catch(Exception e){return null;}}
    static Style preset(SharedPreferences p,int index){Style s=new Style();s.preset=index;s.name=NAMES[index];s.brightness=100;s.opacity=45;s.rainbowBorder=p.getBoolean("rainbowBorder",true);s.rainbowText=p.getBoolean("rainbowText",true);return s;}
    static ArrayList<Style> saved(SharedPreferences p){ArrayList<Style> list=new ArrayList<>();try{JSONArray a=new JSONArray(p.getString("theme26Saved","[]"));for(int i=0;i<a.length()&&i<40;i++)list.add(Style.read(a.getJSONObject(i)));}catch(Exception ignored){}return list;}
    static void saveList(SharedPreferences p,ArrayList<Style> list){JSONArray a=new JSONArray();for(Style s:list)a.put(s.json());p.edit().putString("theme26Saved",a.toString()).apply();}
    static boolean validPhoto(String s){return s!=null&&s.matches("[0-9a-fA-F-]{36}\\.jpg");}
    static File folder(Context c){return new File(c.getFilesDir(),"keyboard-themes");}
    static Bitmap photo(Context c,String name){if(!validPhoto(name))return null;try{return BitmapFactory.decodeFile(new File(folder(c),name).getAbsolutePath());}catch(RuntimeException|OutOfMemoryError e){return null;}}
    static Bitmap thumbnail(Context c,String name){if(!validPhoto(name))return null;try{BitmapFactory.Options o=new BitmapFactory.Options();o.inSampleSize=8;return BitmapFactory.decodeFile(new File(folder(c),name).getAbsolutePath(),o);}catch(RuntimeException|OutOfMemoryError e){return null;}}
    static String savePhoto(Context c,Bitmap bitmap)throws IOException{
        File dir=folder(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("無法建立照片資料夾");
        String name=UUID.randomUUID().toString()+".jpg";File file=new File(dir,name);
        try(FileOutputStream out=new FileOutputStream(file)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException("照片儲存失敗");}catch(IOException e){file.delete();throw e;}
        return name;
    }
    static void cleanup(Context c,SharedPreferences p){Set<String> keep=new HashSet<>();for(Style s:saved(p))keep.add(s.photo);for(boolean inner:new boolean[]{false,true}){Style s=active(p,inner);if(s!=null)keep.add(s.photo);}File[] files=folder(c).listFiles();if(files!=null)for(File f:files)if(validPhoto(f.getName())&&!keep.contains(f.getName()))f.delete();}
    static void saveActive(SharedPreferences p,boolean inner,Style s){p.edit().putString(slot(inner),s.json().toString()).apply();}
    static boolean fixedText(SharedPreferences p,Style s){return s==null||s.fixedTextMode<0?p.getBoolean("fixedText",false):s.fixedTextMode==1;}
    static boolean rainbowText(SharedPreferences p,Style s){return !fixedText(p,s)&&(s==null?p.getBoolean("rainbowText",true):s.rainbowText);}
    static int[] backgroundColors(Style s){
        if(s.solidBackground&&s.customBg!=0)return new int[]{s.customBg,s.customBg};
        if(s.preset==1)return new int[]{0xff202020,0xff414141};
        return COLORS[s.preset];
    }
    static int dim(int color,int percent){return Color.rgb(Color.red(color)*percent/100,Color.green(color)*percent/100,Color.blue(color)*percent/100);}
    static int baseColor(Style s){return dim(s.photo.isEmpty()||s.solidBackground?backgroundColors(s)[0]:0xff202830,s.brightness);}
    static boolean light(Style s){int c=backgroundColors(s)[0];return (s.photo.isEmpty()||s.solidBackground)&&(.299*Color.red(c)+.587*Color.green(c)+.114*Color.blue(c))>140;}
    static int keyColor(Style s){return s.customKey!=0?s.customKey:light(s)?0xff9aaabd:0xff687887;}
    static int foreground(Style s){return light(s)?0xff18212d:Color.WHITE;}
    static float scale(Bitmap b,float w,float h,Style s){return Math.max(w/b.getWidth(),h/b.getHeight())*s.zoom/100f;}
    static void background(Canvas c,Paint p,float w,float h,Style s,Bitmap b){
        if(w<=0||h<=0)return;p.setShader(null);p.setStyle(Paint.Style.FILL);p.setAlpha(255);
        if(!s.solidBackground&&b!=null&&!b.isRecycled()){
            float scale=scale(b,w,h,s),bw=b.getWidth()*scale,bh=b.getHeight()*scale;
            float left=-(bw-w)*s.x/100f,top=-(bh-h)*s.y/100f;
            p.setFilterBitmap(true);c.drawBitmap(b,null,new RectF(left,top,left+bw,top+bh),p);
        }else{
            p.setColor(Color.WHITE);p.setShader(new LinearGradient(0,0,w,h,backgroundColors(s),null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);
        }
        if(s.brightness<100){p.setColor(Color.BLACK);p.setAlpha(Math.round(255*(100-s.brightness)/100f));c.drawRect(0,0,w,h,p);p.setAlpha(255);}
    }
}
