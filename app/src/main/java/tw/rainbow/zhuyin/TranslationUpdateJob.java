package tw.rainbow.zhuyin;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.TranslateRemoteModel;
import java.text.DateFormat;
import java.util.Date;
import java.util.Set;
import java.util.concurrent.TimeUnit;

public final class TranslationUpdateJob extends JobService {
    private static final int PERIODIC=19001, MANUAL=19002;
    private static final long WEEK=7L*24*60*60*1000;
    private final Handler main=new Handler(Looper.getMainLooper());
    private Run active;
    private static SharedPreferences prefs(Context c){return c.getSharedPreferences("style",0);}
    private static JobScheduler scheduler(Context c){return c.getSystemService(JobScheduler.class);}
    private static JobInfo.Builder builder(Context c,int id){
        boolean wifi=prefs(c).getBoolean("translationUpdateWifi",true);
        return new JobInfo.Builder(id,new ComponentName(c,TranslationUpdateJob.class))
            .setRequiredNetworkType(wifi?JobInfo.NETWORK_TYPE_UNMETERED:JobInfo.NETWORK_TYPE_ANY)
            .setRequiresBatteryNotLow(true);
    }
    public static void ensurePeriodic(Context c){
        JobScheduler s=scheduler(c);
        if(!prefs(c).getBoolean("translationAutoUpdate",false)){s.cancel(PERIODIC);return;}
        if(s.getPendingJob(PERIODIC)==null)configurePeriodic(c);
    }
    public static void configurePeriodic(Context c){
        JobScheduler s=scheduler(c);s.cancel(PERIODIC);
        if(!prefs(c).getBoolean("translationAutoUpdate",false))return;
        try{
            int result=s.schedule(builder(c,PERIODIC).setPeriodic(WEEK).setPersisted(true).build());
            if(result!=JobScheduler.RESULT_SUCCESS)prefs(c).edit().putString("translationUpdateResult","自動排程建立失敗").apply();
        }catch(RuntimeException e){prefs(c).edit().putString("translationUpdateResult","自動排程建立失敗").apply();}
    }
    public static void cancelManual(Context c){scheduler(c).cancel(MANUAL);}
    public static void requestManual(Context c){
        JobScheduler s=scheduler(c);
        if(s.getPendingJob(MANUAL)!=null)return;
        try{
            int result=s.schedule(builder(c,MANUAL).build());
            prefs(c).edit().putString("translationUpdateResult",result==JobScheduler.RESULT_SUCCESS?"等待符合網路及電量條件":"手動排程建立失敗").apply();
        }catch(RuntimeException e){prefs(c).edit().putString("translationUpdateResult","手動排程建立失敗").apply();}
    }
    public static String describe(Context c){
        SharedPreferences p=prefs(c);long time=p.getLong("translationLastCheck",0);
        String when=time==0?"尚未完成":DateFormat.getDateTimeInstance().format(new Date(time));
        return "上次檢查時間："+when+"\n"+p.getString("translationUpdateResult","尚未檢查");
    }
    private final class Run implements Runnable {
        final JobParameters params;final boolean wifi;volatile boolean stopped;
        Thread thread;
        Run(JobParameters p){params=p;wifi=prefs(TranslationUpdateJob.this).getBoolean("translationUpdateWifi",true);}
        void status(String s){if(!stopped)prefs(TranslationUpdateJob.this).edit().putString("translationUpdateResult",s).apply();}
        @Override public void run(){
            int total=0,ok=0,failed=0;boolean retry=false;String result;
            try{
                RemoteModelManager manager=RemoteModelManager.getInstance();
                status("正在取得已下載語言模型…");
                Set<TranslateRemoteModel> models=Tasks.await(manager.getDownloadedModels(TranslateRemoteModel.class),30,TimeUnit.SECONDS);
                total=models.size();
                DownloadConditions.Builder b=new DownloadConditions.Builder();if(wifi)b.requireWifi();
                DownloadConditions conditions=b.build();
                long deadline=android.os.SystemClock.elapsedRealtime()+7*60*1000L;
                for(TranslateRemoteModel model:models){
                    if(stopped||Thread.currentThread().isInterrupted())return;
                    long remaining=deadline-android.os.SystemClock.elapsedRealtime();
                    if(remaining<=0){failed+=total-ok-failed;break;}
                    status("正在檢查語言模型 "+(ok+failed+1)+"/"+total+"…");
                    try{Tasks.await(manager.download(model,conditions),Math.min(remaining,120000L),TimeUnit.MILLISECONDS);ok++;}
                    catch(InterruptedException e){Thread.currentThread().interrupt();return;}
                    catch(Exception e){failed++;}
                }
                retry=failed>0;
                result=total==0?"目前沒有已下載的翻譯模型":("已檢查 "+total+" 個模型；成功 "+ok+"，未完成 "+failed+"。Google 未提供新版號或是否下載新版的回傳值。");
            }catch(InterruptedException e){Thread.currentThread().interrupt();return;}
            catch(Exception e){retry=true;result="檢查未完成，請稍後重試（"+e.getClass().getSimpleName()+"）";}
            final boolean again=retry;final String summary=result;
            main.post(()->{
                if(active!=this||stopped)return;
                prefs(TranslationUpdateJob.this).edit().putLong("translationLastCheck",System.currentTimeMillis()).putString("translationUpdateResult",summary).apply();
                active=null;TranslationModelsActivity.modelOperation.set(false);jobFinished(params,again);
            });
        }
    }
    @Override public boolean onStartJob(JobParameters p){
        if(p.getJobId()==PERIODIC&&!prefs(this).getBoolean("translationAutoUpdate",false))return false;
        if(active!=null||!TranslationModelsActivity.modelOperation.compareAndSet(false,true)){main.post(()->jobFinished(p,true));return true;}
        Run run=new Run(p);active=run;run.thread=new Thread(run,"translation-model-update");run.thread.start();return true;
    }
    @Override public boolean onStopJob(JobParameters p){
        if(active!=null&&active.params.getJobId()==p.getJobId()){
            Run r=active;r.stopped=true;active=null;r.thread.interrupt();TranslationModelsActivity.modelOperation.set(false);
            prefs(this).edit().putString("translationUpdateResult","檢查中斷，系統可能稍後重試").apply();
        }
        return p.getJobId()==MANUAL||prefs(this).getBoolean("translationAutoUpdate",false);
    }
}
