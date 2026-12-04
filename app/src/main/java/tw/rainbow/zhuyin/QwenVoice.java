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
    static final String BASE="https://huggingface.co/csukuangfj2/sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25/resolve/68818b2313fe77bd06f6a7c5068ff3ef59d02b8a/";
    static final String[] FILES={"conv_frontend.onnx","encoder.int8.onnx","decoder.int8.onnx","tokenizer/merges.txt","tokenizer/tokenizer_config.json","tokenizer/vocab.json"};
    static final String[] HASHES={"d22dc4423e0940e49884e903d2ea2f7e5567c14fc1aed97e4e26d6b8f208ef9e","60748d3e6744a57c9c91e1b17424a6c2990567e8adceb0783940c03ed98fa9d9","4f6885be5959ae26af3089d38ee7972c5fafbeeb1cf8d5e76eab6d8b61ca5771","","4942d005604266809309cabc9f4e9cb89ce855d59b14681fdc0e1cc62ea26c4c","ca10d7e9fb3ed18575dd1e277a2579c16d108e32f27439684afa0e10b1440910"};
    static final long[] MIN={40000000,170000000,700000000,1000000,10000,2000000};
    static final long[] MAX={50000000,200000000,800000000,3000000,100000,5000000};
    static final AtomicBoolean downloading=new AtomicBoolean(false), running=new AtomicBoolean(false);
    interface Progress { void show(String text); }
    interface Done { void finish(String text,String error); }
    static File dir(Context c){return new File(c.getFilesDir(),"qwen3-asr-0.6b-int8");}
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
        File root=dir(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("無法建立模型資料夾");
        new File(root,"verified-v1").delete();
        if(root.getUsableSpace()<100000000L)throw new IOException("手機空間不足");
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
                        if(count-last>=4000000||last==0){last=count;p.show("下載 "+(i+1)+"/6："+FILES[i]+" "+(count/1000000)+" MB"+(total>0?" / "+(total/1000000)+" MB":""));}
                    }
                }
                if(cancel.get())throw new InterruptedIOException("下載已取消");
                p.show("驗證 "+(i+1)+"/6："+FILES[i]);
                if(!verified(tmp,i))throw new IOException("模型完整性驗證失敗："+FILES[i]);
                if(dst.exists()&&!dst.delete())throw new IOException("無法取代舊模型");
                if(!tmp.renameTo(dst))throw new IOException("無法儲存模型");
            }finally{h.disconnect();tmp.delete();}
        }
        if(cancel.get())throw new InterruptedIOException("下載已取消");
        if(!new File(root,"verified-v1").createNewFile())throw new IOException("無法完成模型安裝");
    }
    static final int RATE=16000, MAX_SECONDS=30;
    volatile boolean stop=false,cancel=false;
    void end(){stop=true;}
    void cancel(){cancel=true;stop=true;}
    void record(Context context,boolean traditional,Progress progress,Done done){
        if(!running.compareAndSet(false,true)){done.finish("","上一段 AI 語音仍在處理");return;}
        new Thread(()->{
            AudioRecord mic=null;float[] data=new float[RATE*MAX_SECONDS];int count=0;String result="",error=null;
            try{
                if(cancel)return;
                if(!ready(context))throw new IOException("請先下載 AI 語音模型");
                int buf=AudioRecord.getMinBufferSize(RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);
                if(buf<=0)throw new IOException("麥克風格式不支援");
                mic=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,RATE,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(buf,6400));
                if(mic.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException("麥克風無法初始化");
                if(stop||cancel)return;
                mic.startRecording();
                if(mic.getRecordingState()!=AudioRecord.RECORDSTATE_RECORDING)throw new IOException("麥克風未開始錄音");
                progress.show("AI 語音錄音中｜再按一次結束（最長30秒）");
                short[] samples=new short[1600];
                while(!stop&&!cancel&&count<data.length){
                    int n=mic.read(samples,0,Math.min(samples.length,data.length-count));
                    if(n<0)throw new IOException("錄音錯誤 "+n);
                    for(int i=0;i<n;i++)data[count++]=samples[i]/32768f;
                }
                Arrays.fill(samples,(short)0);
                mic.stop();mic.release();mic=null;
                if(cancel)return;
                if(count<RATE/3)throw new IOException("錄音太短，請再試一次");
                double sum=0;for(int i=0;i<count;i++)sum+=data[i]*data[i];
                if(Math.sqrt(sum/count)<0.001)throw new IOException("未偵測到聲音");
                progress.show("AI 語音：本機辨識中…");
                File root=dir(context);
                OfflineQwen3AsrModelConfig q=new OfflineQwen3AsrModelConfig();
                q.setConvFrontend(new File(root,FILES[0]).getAbsolutePath());
                q.setEncoder(new File(root,FILES[1]).getAbsolutePath());
                q.setDecoder(new File(root,FILES[2]).getAbsolutePath());
                q.setTokenizer(new File(root,"tokenizer").getAbsolutePath());
                q.setMaxNewTokens(256);
                q.setMaxTotalLen(512);
                OfflineModelConfig model=new OfflineModelConfig();
                model.setQwen3Asr(q);
                model.setNumThreads(4);
                model.setProvider("cpu");
                model.setDebug(false);
                OfflineRecognizerConfig cfg=new OfflineRecognizerConfig();
                cfg.setFeatConfig(new FeatureConfig(RATE,80,0.0f));
                cfg.setModelConfig(model);
                cfg.setDecodingMethod("greedy_search");
                OfflineRecognizer recognizer=null;OfflineStream stream=null;
                float[] audio=Arrays.copyOf(data,count);
                try{
                    if(cancel)return;
                    recognizer=new OfflineRecognizer(null,cfg);
                    if(cancel)return;
                    stream=recognizer.createStream();
                    stream.acceptWaveform(audio,RATE);
                    if(cancel)return;
                    recognizer.decode(stream);
                    result=recognizer.getResult(stream).getText();
                    if(result==null)result="";
                    if(traditional&&Build.VERSION.SDK_INT>=29){
                        try{result=android.icu.text.Transliterator.getInstance("Simplified-Traditional").transliterate(result);}catch(RuntimeException ignored){}
                    }
                }finally{
                    Arrays.fill(audio,0f);
                    if(stream!=null)stream.release();
                    if(recognizer!=null)recognizer.release();
                }
                result=result.trim();
                if(result.isEmpty())error="未辨識到文字，請再試一次";
            }catch(Exception|LinkageError e){error="AI 語音失敗："+(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}
            catch(OutOfMemoryError e){error="手機記憶體不足，請改用 Google 語音";}
            finally{
                if(mic!=null){try{mic.stop();}catch(Exception ignored){}mic.release();}
                Arrays.fill(data,0f);running.set(false);
                if(!cancel)done.finish(result,error);
            }
        },"qwen-offline-voice").start();
    }
}
