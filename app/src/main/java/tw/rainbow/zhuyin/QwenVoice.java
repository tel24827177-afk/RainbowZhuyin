package tw.rainbow.zhuyin;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Build;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

final class QwenVoice {
    static final String BASE="https://huggingface.co/csukuangfj/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-2024-07-17/resolve/2365baeacb507f821a0c8120fcee3d484dba7a07/";
    static final String[] FILES={"model.int8.onnx","tokens.txt"};
    static final String[] HASHES={"c71f0ce00bec95b07744e116345e33d8cbbe08cef896382cf907bf4b51a2cd51",""};
    static final long[] MIN={239233841,315894};
    static final long[] MAX={239233841,315894};
    static final AtomicBoolean downloading=new AtomicBoolean(false), running=new AtomicBoolean(false);
    interface Progress { void show(String text); }
    interface Done { void finish(String text,String error); }
    static File dir(Context c){return new File(c.getFilesDir(),"sensevoice-small-int8");}
    static boolean ready(Context c){
        File root=dir(c);
        if(!new File(root,"verified-v1").isFile())return false;
        for(int i=0;i<FILES.length;i++){File f=new File(root,FILES[i]);if(!f.isFile()||f.length()<MIN[i]||f.length()>MAX[i])return false;}
        return true;
    }
    static String hex(byte[] data){StringBuilder b=new StringBuilder();for(byte x:data)b.append(String.format(java.util.Locale.ROOT,"%02x",x&255));return b.toString();}
    static boolean verified(File f,int i) throws Exception{
        if(!f.isFile()||f.length()<MIN[i]||f.length()>MAX[i])return false;
        if(HASHES[i].isEmpty())return true; // tokenizer merges is pinned to the exact upstream revision
        MessageDigest d=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
        return HASHES[i].equals(hex(d.digest()));
    }
    static void download(Context c,AtomicBoolean cancel,Progress p) throws Exception{
        clearIdleCache();
        File root=dir(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("無法建立模型資料夾");
        new File(root,"verified-v1").delete();
        if(root.getUsableSpace()<260000000L)throw new IOException("手機空間不足");
        for(int i=0;i<FILES.length;i++){
            if(cancel.get())throw new InterruptedIOException("下載已取消");
            File dst=new File(root,FILES[i]);if(verified(dst,i))continue;
            File parent=dst.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("無法建立資料夾");
            File tmp=new File(parent,dst.getName()+".part");tmp.delete();
            HttpsURLConnection h=(HttpsURLConnection)new URL(BASE+FILES[i]).openConnection();
            h.setConnectTimeout(20000);h.setReadTimeout(20000);h.setInstanceFollowRedirects(true);
            try{
                if(h.getResponseCode()!=200)throw new IOException("HTTP "+h.getResponseCode());
                if(!"https".equalsIgnoreCase(h.getURL().getProtocol()))throw new IOException("非 HTTPS 下載");
                long total=h.getContentLengthLong(), count=0, last=0;
                if(total>MAX[i]||(total>0&&total<MIN[i]))throw new IOException("模型大小不符");
                try(InputStream in=h.getInputStream();OutputStream out=new FileOutputStream(tmp)){
                    byte[] b=new byte[65536];int n;
                    while((n=in.read(b))!=-1){
                        if(cancel.get())throw new InterruptedIOException("下載已取消");
                        count+=n;if(count>MAX[i])throw new IOException("模型大小超出限制");
                        out.write(b,0,n);
                        if(count-last>=4000000||last==0){last=count;p.show("下載 "+(i+1)+"/2："+FILES[i]+" "+(count/1000000)+" MB"+(total>0?" / "+(total/1000000)+" MB":""));}
                    }
                }
                if(cancel.get())throw new InterruptedIOException("下載已取消");
                p.show("驗證 "+(i+1)+"/2："+FILES[i]);
                if(!verified(tmp,i))throw new IOException("模型完整性驗證失敗："+FILES[i]);
                if(dst.exists()&&!dst.delete())throw new IOException("無法取代舊模型");
                if(!tmp.renameTo(dst))throw new IOException("無法儲存模型");
            }finally{h.disconnect();tmp.delete();}
        }
        if(cancel.get())throw new InterruptedIOException("下載已取消");
        if(!new File(root,"verified-v1").createNewFile())throw new IOException("無法完成模型安裝");
    }
    static boolean removeOldModel(Context c){
        if(running.get()||downloading.get())return false;
        return deleteTree(new File(c.getFilesDir(),"qwen3-asr-0.6b-int8"));
    }
    private static boolean deleteTree(File f){
        if(!f.exists())return true;
        if(f.isDirectory()){File[] children=f.listFiles();if(children==null)return false;for(File child:children)if(!deleteTree(child))return false;}
        return f.delete();
    }
    static final int RATE=16000;
    private static final Object cacheLock=new Object();
    private static final android.os.Handler cacheHandler=new android.os.Handler(android.os.Looper.getMainLooper());
    private static OfflineRecognizer cachedRecognizer;
    private static volatile boolean releaseRequested;
    private static final Runnable expireCache=()->{if(running.get())return;synchronized(cacheLock){if(!running.get())clearCacheLocked();}};
    // Do not release a recognizer while native decoding is in progress.
    static void requestIdleRelease(){releaseRequested=true;cacheHandler.removeCallbacks(expireCache);cacheHandler.post(expireCache);}
    private static void clearCacheLocked(){
        cacheHandler.removeCallbacks(expireCache);
        if(cachedRecognizer!=null){try{cachedRecognizer.release();}finally{cachedRecognizer=null;}}
    }
    static void clearIdleCache(){synchronized(cacheLock){if(!running.get())clearCacheLocked();}}
    private static OfflineRecognizer obtain(OfflineRecognizerConfig cfg,boolean reuse){
        synchronized(cacheLock){
            cacheHandler.removeCallbacks(expireCache);
            if(!reuse)clearCacheLocked();
            if(cachedRecognizer!=null)return cachedRecognizer;
            OfflineRecognizer r=new OfflineRecognizer(null,cfg);
            if(reuse)cachedRecognizer=r;
            return r;
        }
    }
    private static void finishRecognizer(OfflineRecognizer r,boolean reusable){
        synchronized(cacheLock){
            if(r==null)return;
            if(r==cachedRecognizer){
                if(reusable&&!releaseRequested){cacheHandler.removeCallbacks(expireCache);cacheHandler.postDelayed(expireCache,45000);}
                else clearCacheLocked();
            }else r.release();
        }
    }
    // For extended recordings, choose a quiet boundary near the end of each 30-second chunk.
    private static int segmentEnd(float[] data,int start,int count){
        int limit=Math.min(count,start+RATE*30);
        if(limit==count)return count;
        int window=RATE/10,best=limit;double lowest=Double.MAX_VALUE;
        for(int i=limit-RATE*3;i<=limit-window;i+=window){
            double energy=0;for(int j=i;j<i+window;j++)energy+=data[j]*data[j];
            if(energy<=lowest){lowest=energy;best=i+window/2;}
        }
        return best;
    }
    volatile boolean stop=false,cancel=false;
    void end(){stop=true;}
    void cancel(){cancel=true;stop=true;}
    void record(Context context,boolean traditional,int silenceSeconds,int maxSeconds,boolean reuse,Progress progress,Done done){
        final int silence=Math.max(1,Math.min(10,silenceSeconds));
        final int duration=maxSeconds==120?120:maxSeconds==60?60:30;
        if(!running.compareAndSet(false,true)){done.finish("","上一段 AI 語音仍在處理");return;}
        releaseRequested=false;
        new Thread(()->{
            AudioRecord mic=null;float[] data=null;int count=0;String result="",error=null;
            OfflineRecognizer recognizer=null;boolean healthy=false;
            try{
                if(cancel)return;
                if(downloading.get())throw new IOException("AI 模型正在下載或驗證，請稍後重試");
                if(!ready(context))throw new IOException("請先下載 AI 語音模型");
                data=new float[RATE*duration];
                int buf=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(buf<=0)throw new IOException("麥克風格式不支援");
                mic=new AudioRecord(MediaRecorder.AudioSource.MIC,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(buf,6400));
                if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("麥克風無法初始化");
                if(stop||cancel)return;
                mic.startRecording();
                if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("麥克風未開始錄音");
                progress.show("AI 語音錄音中｜停頓"+silence+"秒或再按結束（最長"+duration+"秒）");
                short[] samples=new short[1600];
                int lastVoice=0,lastMeter=0;float peakRms=0;boolean heard=false;
                while(!stop&&!cancel&&count<data.length){
                    int n=mic.read(samples,0,Math.min(samples.length,data.length-count));
                    if(n<0)throw new IOException("錄音錯誤 "+n);
                    if(n==0)continue;
                    double energy=0;
                    for(int i=0;i<n;i++){float f=samples[i]/32768f;data[count++]=f;energy+=f*f;}
                    float rms=(float)Math.sqrt(energy/n);
                    peakRms=Math.max(peakRms,rms);
                    if(rms>=0.008f){heard=true;lastVoice=count;}
                    if(count-lastMeter>=RATE/5){
                        lastMeter=count;
                        int bars=Math.max(0,Math.min(10,(int)Math.round(10*(Math.log10(Math.max(rms,0.001))+3)/2)));
                        StringBuilder meter=new StringBuilder();
                        for(int j=0;j<10;j++)meter.append(j<bars?"▰":"▱");
                        progress.show("AI 錄音 "+String.format(java.util.Locale.ROOT,"%.1f",count/(float)RATE)+"秒｜"+meter+" "+(heard?"已收音":"請說話"));
                    }
                    if(heard&&count-lastVoice>=RATE*silence&&count>=RATE*silence)break;
                }
                Arrays.fill(samples,(short)0);
                mic.stop();mic.release();mic=null;
                if(cancel)return;
                if(count<RATE/3)throw new IOException("錄音太短，請再試一次");
                double sum=0;for(int i=0;i<count;i++)sum+=data[i]*data[i];
                if(peakRms<0.002f||Math.sqrt(sum/count)<0.0005)throw new IOException("收音音量過低，請靠近麥克風再試");
                progress.show("AI 語音：本機辨識中…");
                File root=dir(context);
                OfflineSenseVoiceModelConfig sense=new OfflineSenseVoiceModelConfig();
                sense.setModel(new File(root,FILES[0]).getAbsolutePath());
                sense.setLanguage("zh");
                sense.setUseInverseTextNormalization(true);
                OfflineModelConfig model=new OfflineModelConfig();
                model.setSenseVoice(sense);
                model.setTokens(new File(root,FILES[1]).getAbsolutePath());
                model.setNumThreads(4);
                model.setProvider("cpu");
                model.setDebug(false);
                OfflineRecognizerConfig cfg=new OfflineRecognizerConfig();
                cfg.setFeatConfig(new FeatureConfig(RATE,80,0.0f));
                cfg.setModelConfig(model);
                cfg.setDecodingMethod("greedy_search");
                if(cancel)return;
                recognizer=obtain(cfg,reuse);
                if(cancel)return;
                StringBuilder combined=new StringBuilder();
                int start=0,part=0;
                while(start<count){
                    if(cancel)return;
                    int end=segmentEnd(data,start,count);
                    if(count>RATE*30)progress.show("AI 語音：本機辨識中…第 "+(++part)+" 段");
                    float[] audio=Arrays.copyOfRange(data,start,end);
                    OfflineStream stream=null;
                    try{
                        stream=recognizer.createStream();
                        stream.acceptWaveform(audio,RATE);
                        if(cancel)return;
                        recognizer.decode(stream);
                        String piece=recognizer.getResult(stream).getText();
                        if(piece!=null&&!piece.trim().isEmpty()){
                            String clean=piece.trim();
                            if(combined.length()>0&&combined.charAt(combined.length()-1)<128&&clean.charAt(0)<128&&Character.isLetterOrDigit(combined.charAt(combined.length()-1))&&Character.isLetterOrDigit(clean.charAt(0)))combined.append(' ');
                            combined.append(clean);
                        }
                    }finally{
                        Arrays.fill(audio,0f);
                        if(stream!=null)stream.release();
                    }
                    start=end;
                }
                healthy=true;
                result=combined.toString();
                if(traditional&&Build.VERSION.SDK_INT>=29){
                    try{result=android.icu.text.Transliterator.getInstance("Simplified-Traditional").transliterate(result);}catch(RuntimeException ignored){}
                }
                result=result.trim();
                if(result.isEmpty())error="已收到聲音，但 SenseVoice 無文字結果（"+String.format(java.util.Locale.ROOT,"%.1f",count/(float)RATE)+"秒）";
            }catch(Exception|LinkageError e){error="AI 語音失敗："+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
            catch(OutOfMemoryError e){error="手機記憶體不足，請改用 Google 語音";}
            finally{
                if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
                if(data!=null)Arrays.fill(data,0f);
                try{finishRecognizer(recognizer,healthy&&reuse&&!cancel);}catch(RuntimeException|LinkageError ignored){}
                running.set(false);
                // If a recording ended before acquiring a recognizer, expire any previous cache too.
                if(releaseRequested){cacheHandler.removeCallbacks(expireCache);cacheHandler.post(expireCache);}
                else if(recognizer==null){synchronized(cacheLock){if(!running.get()){cacheHandler.removeCallbacks(expireCache);cacheHandler.postDelayed(expireCache,45000);}}}
                if(!cancel)done.finish(result,error);
            }
        },"sensevoice-offline-voice").start();
    }
}
