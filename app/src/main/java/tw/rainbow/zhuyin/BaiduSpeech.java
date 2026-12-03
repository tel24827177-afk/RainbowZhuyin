package tw.rainbow.zhuyin;
import android.media.*;
import android.os.*;
import android.util.Base64;
import java.io.*;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

/** Explicitly started short recording; audio sent only after manual stop, never stored. */
final class BaiduSpeech {
    static volatile String accessToken="";
    interface Callback {void done(String text,String error);}
    final RainbowIme ime;final Callback cb;final Handler main=new Handler(Looper.getMainLooper());
    volatile boolean stop=false,cancelled=false,submit=false;volatile AudioRecord recorder;volatile HttpsURLConnection connection;
    BaiduSpeech(RainbowIme ime,Callback cb){this.ime=ime;this.cb=cb;}
    void start(){new Thread(this::run,"BaiduVoice").start();}
    void finish(){submit=true;stop=true;}
    void cancel(){cancelled=true;stop=true;HttpsURLConnection c=connection;if(c!=null)c.disconnect();}
    void deliver(String text,String error){main.post(()->{if(!cancelled)cb.done(text,error);});}
    void run(){AudioRecord rec=null;ByteArrayOutputStream audio=new ByteArrayOutputStream();String token=accessToken;
        try{int min=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);if(min<=0)throw new IOException();rec=new AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,Math.max(min,4096));recorder=rec;if(rec.getState()!=AudioRecord.STATE_INITIALIZED)throw new IOException();if(cancelled)return;rec.startRecording();byte[] buf=new byte[3200];long end=SystemClock.elapsedRealtime()+55000;
            while(!stop&&SystemClock.elapsedRealtime()<end&&audio.size()<1760000){int n=rec.read(buf,0,buf.length);if(n<0)throw new IOException();if(n>0)audio.write(buf,0,Math.min(n,1760000-audio.size()));}
        }catch(Exception e){deliver(null,"百度錄音失敗");return;}finally{if(rec!=null){try{rec.stop();}catch(Exception ignored){}rec.release();}recorder=null;}
        if(cancelled)return;if(!submit){deliver(null,"已達錄音上限，未傳送；請重新錄音並按停止");return;}if(audio.size()<1600){deliver(null,"錄音太短");return;}
        try{byte[] data=audio.toByteArray();JSONObject body=new JSONObject();body.put("format","pcm");body.put("rate",16000);body.put("channel",1);body.put("cuid","rainbowzhuyin");body.put("token",token);body.put("dev_pid",1537);body.put("len",data.length);body.put("speech",Base64.encodeToString(data,Base64.NO_WRAP));
            HttpsURLConnection c=(HttpsURLConnection)new URL("https://vop.baidu.com/server_api").openConnection();connection=c;if(cancelled)return;c.setInstanceFollowRedirects(false);c.setConnectTimeout(12000);c.setReadTimeout(20000);c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=UTF-8");byte[] bytes=body.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);try(OutputStream out=c.getOutputStream()){out.write(bytes);}if(cancelled)return;if(c.getResponseCode()!=200){deliver(null,"百度連線失敗，請確認授權及網路");return;}ByteArrayOutputStream reply=new ByteArrayOutputStream();try(InputStream in=c.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(reply.size()+n>65536)throw new IOException();reply.write(b,0,n);}}JSONObject res=new JSONObject(reply.toString("UTF-8"));if(res.optInt("err_no",-1)!=0){deliver(null,"百度辨識失敗（代碼 "+res.optInt("err_no",-1)+"）");return;}JSONArray a=res.optJSONArray("result");deliver(a==null?"":a.optString(0),null);
        }catch(Exception e){deliver(null,"百度網路或授權錯誤");}finally{if(connection!=null)connection.disconnect();connection=null;audio.reset();}
    }
}