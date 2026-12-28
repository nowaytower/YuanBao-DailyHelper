package local.yuanbao.helper;

import android.accessibilityservice.*;
import android.content.*;
import android.graphics.Path;
import android.graphics.Bitmap;
import android.os.*;
import android.view.accessibility.*;
import java.util.*;
import java.util.concurrent.*;

public class TaskService extends AccessibilityService {
    static volatile TaskService current;
    volatile boolean running,cancelled,checking;
    volatile String lastActivity="";
    private final Handler main=new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock wake;
    static final long REWARD_INTERVAL_MS=1250;
    private long lastRewardShot,lastShotErrLog;
    private boolean lastRewardVisible,rewardInvalidated;
    private RewardPattern.Hit lastRewardHit;
    private final BroadcastReceiver screenReceiver=new BroadcastReceiver(){
        @Override public void onReceive(Context c,Intent i){if(Intent.ACTION_USER_PRESENT.equals(i.getAction())){
            Schedule.resume(c);if(!running)State.presentReport(c);
        }}
    };
    @Override protected void onServiceConnected(){
        current=this;
        IntentFilter filter=new IntentFilter(Intent.ACTION_USER_PRESENT);
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screenReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
        else registerReceiver(screenReceiver,filter);
        refreshTargetPackages();
        State.log(this,"无障碍服务已连接");Schedule.set(this);Schedule.resume(this);
    }
    /** 把已安装的元宝/元宝2/元宝3… 分身包名并入无障碍监听范围（accessibility.xml 只写了主元宝）。 */
    void refreshTargetPackages(){
        try{
            AccessibilityServiceInfo info=getServiceInfo();
            if(info==null)return;
            LinkedHashSet<String> names=new LinkedHashSet<>();
            names.add(getPackageName());
            names.add(Engine.DEFAULT_TARGET);
            for(Targets.Target t:Targets.discover(this))names.add(t.pkg);
            info.packageNames=names.toArray(new String[0]);
            setServiceInfo(info);
        }catch(Throwable ignored){}
    }
    static void refreshTargetPackagesIfReady(){
        TaskService svc=current;
        if(svc!=null)svc.refreshTargetPackages();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event){
        if(event.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED&&event.getClassName()!=null){
            String name=event.getClassName().toString();
            if(name.endsWith("Activity")||name.endsWith("ActivityV2"))lastActivity=name;
        }
    }
    @Override public void onInterrupt(){stopTasks();}
    @Override public void onDestroy(){
        stopTasks();current=null;try{unregisterReceiver(screenReceiver);}catch(Exception ignored){}
        super.onDestroy();
    }
    void bringYuanbaoForward()throws Exception{
        onMain(()->{
            if(cancelled)return null;
            Intent launch=getPackageManager().getLaunchIntentForPackage(Engine.TARGET);
            if(launch==null)throw new IllegalStateException("没有安装元宝 App");
            try{
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                startActivity(launch);
            }catch(Exception ignored){
                startActivity(new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("launch_target",true));
            }
            return null;
        });
    }
    static boolean shouldMarkAutoDone(boolean automatic,boolean checkOnly,Engine.Summary summary){
        return automatic&&!checkOnly&&summary!=null&&summary.scanComplete&&summary.completed>0&&
                summary.failed==0&&summary.switchFailure.isEmpty();
    }

    static String reportReason(boolean checkOnly,Engine.Summary summary){
        if(!summary.scanComplete)return "成长中心扫描不完整，未确认全部任务。下方保留已有进度，请稍后重试。";
        if(checkOnly)return "已完成成长中心扫描与进度核对。";
        int failures=summary.failed-(summary.switchFailure.isEmpty()?0:1);
        if(failures>0)return summary.switchFailure+"有 "+failures+" 项任务未完成，可点“运行”补跑。";
        if(!summary.switchFailure.isEmpty())return summary.switchFailure;
        return summary.completed>0?"今日上架任务已全部核验完成。":"未找到已勾选的上架任务。";
    }

    synchronized void startTasks(boolean checkOnly,boolean automatic){
        if(running){State.log(this,"已有任务运行中");return;}
        boolean any=false;for(String id:Rules.IDS)if(State.prefs(this).getBoolean("selected_"+id,Rules.defaultSelected(id)))any=true;
        if(!any){State.log(this,"请至少勾选一项任务");State.publishReport(this,"任务未启动","请至少勾选一项任务。");return;}
        if(!State.unlocked(this)){
            if(automatic)State.prefs(this).edit().putString("pending",State.day()).putBoolean("pending_check",checkOnly).apply();
            State.publishReport(this,"任务等待解锁","手机处于锁屏状态，解锁后继续。");return;
        }
        running=true;cancelled=false;checking=checkOnly;
        android.content.SharedPreferences.Editor reset=State.prefs(this).edit().remove("pending").putBoolean("report_pending",false);
        reset.apply();
        State.startRunSession(this,checkOnly?"进度核对":"每日任务");
        State.log(this,checkOnly?"开始检查今日进度":"开始扫描成长中心并执行任务");
        State.notify(this,checkOnly?"正在检查进度，可从通知停止。":"正在完成每日任务，可从通知停止。",true);
        OverlayNotice.showLiveConsole(this,checkOnly?"元宝助手 · 检查进度":"元宝助手 · 运行中",this::stopTasks);
        new Thread(()->{
            String reportTitle=checkOnly?"今日进度检查结果":"任务运行结果";
            String reportReason="";
            try{
                refreshTargetPackages();
                List<Targets.Target> targets=Targets.runTargets(this);
                PowerManager pm=getSystemService(PowerManager.class);
                wake=pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK,"YuanbaoHelper:run");
                long minutes=(Accounts.isDualSwitchEnabled(this)&&!checkOnly?31:15);
                if(targets.size()>1)minutes+=(targets.size()-1)*20L;
                wake.acquire(minutes*60*1000L);
                Engine.Summary total=new Engine.Summary();
                total.scanComplete=true;
                StringBuilder perTarget=new StringBuilder();
                boolean multi=targets.size()>1;
                boolean autoDoneOk=automatic&&!checkOnly;
                for(int i=0;i<targets.size();i++){
                    if(cancelled)break;
                    Targets.Target t=targets.get(i);
                    Engine.useTarget(t.pkg);
                    if(multi)State.log(this,"── 分身 "+(i+1)+"/"+targets.size()+"："+t.label+" ──");
                    bringYuanbaoForward();
                    Engine.Summary one=new Engine(this).run(checkOnly);
                    if(!shouldMarkAutoDone(true,checkOnly,one))autoDoneOk=false;
                    total.completed+=one.completed;
                    total.skipped+=one.skipped;
                    total.failed+=one.failed;
                    if(!one.scanComplete)total.scanComplete=false;
                    if(total.switchFailure.isEmpty())total.switchFailure=one.switchFailure;
                    if(multi)perTarget.append("· ").append(t.label).append("：完成 ").append(one.completed).append(" 项")
                        .append(one.failed>0?"（"+one.failed+" 项未完成）":"").append('\n');
                    if(!one.scanComplete)break;
                }
                if(autoDoneOk&&total.completed>0&&total.failed==0&&total.switchFailure.isEmpty())
                    State.prefs(this).edit().putString("auto_done",State.day()).apply();
                reportReason=reportReason(checkOnly,total);
                if(multi&&perTarget.length()>0)reportReason=perTarget.toString()+reportReason;
                if(!total.scanComplete)reportTitle="任务扫描中断";
                else if(!total.switchFailure.isEmpty())reportTitle="第二账号未执行";
                else if(total.failed>0)reportTitle="任务运行完成（部分未完成）";
                State.log(this,reportReason);
            }catch(Engine.Locked e){
                if(automatic)State.prefs(this).edit().putString("pending",State.day()).putBoolean("pending_check",checkOnly).apply();
                reportTitle="任务等待解锁";reportReason="手机锁屏，已暂停；解锁后可继续。";
                State.log(this,reportReason);
            }catch(Exception e){
                Throwable cause=e;while((cause instanceof ExecutionException||cause instanceof CompletionException)&&cause.getCause()!=null)cause=cause.getCause();
                reportReason=cancelled?"你已停止本次运行。":(cause.getMessage()==null?cause.getClass().getSimpleName():cause.getMessage());
                reportTitle=cancelled?"运行已停止":"任务运行出错";
                State.log(this,reportReason);
            }finally{
                Engine.useTarget(Engine.DEFAULT_TARGET);
                OverlayNotice.dismiss(this);
                try{if(wake!=null&&wake.isHeld())wake.release();}catch(RuntimeException ignored){}
                finishRun(reportTitle,reportReason);
            }
        },"yuanbao-tasks").start();
    }
    private synchronized void finishRun(String title,String reason){
        wake=null;
        try{State.saveReport(this,title,reason);}
        finally{checking=false;running=false;}
        State.presentReport(this);
    }

    void stopTasks(){cancelled=true;State.prefs(this).edit().remove("pending").apply();OverlayNotice.dismiss(this);}

    synchronized void startRecordCurrentAccount(){
        if(running){State.log(this,"已有任务运行中");return;}
        if(!State.unlocked(this)){State.publishReport(this,"等待解锁","请先解锁屏幕再录入账号。");return;}
        Engine.useTarget(Engine.DEFAULT_TARGET);
        refreshTargetPackages();
        running=true;cancelled=false;checking=true;
        State.prefs(this).edit().putBoolean("report_pending",false).apply();
        State.startRunSession(this,"录入当前账号");
        State.log(this,"开始识别并录入当前元宝账号");
        State.notify(this,"正在识别当前元宝账号的头像与登录方式…",true);
        OverlayNotice.showLiveConsole(this,"元宝助手 · 录入账号",this::stopTasks);
        new Thread(()->{
            String title="账号录入结果",reason="";
            try{
                PowerManager pm=getSystemService(PowerManager.class);
                wake=pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK,"YuanbaoHelper:record");
                wake.acquire(3*60*1000L);
                bringYuanbaoForward();
                Engine engine=new Engine(this);
                String active=engine.syncCurrentAccount("");
                Accounts.Profile p=Accounts.get(this,active);
                if(p!=null){
                    try{
                        engine.center(false);
                        engine.scrollWelfareToTop();
                        Ui top=engine.waitPage(4000);
                        if(top!=null){
                            int pts=top.readPoints(engine.metrics().heightPixels);
                            if(pts>=0)State.setLastPoints(this,pts);
                        }
                    }catch(Engine.Locked locked){throw locked;}
                    catch(Exception failure){
                        if(cancelled)throw failure;
                        State.log(this,"账号已录入，暂未能读取积分");
                    }
                    engine.check();
                    reason="已录入 "+p.providerLabel()+" 账号「"+p.nickname+"」。";
                }else{
                    title="暂未录入账号";
                    reason="未能确认当前账号的微信/QQ登录方式，请确认元宝已登录后重试。";
                }
            }catch(Exception e){
                reason=cancelled?"你已停止本次录入。":e instanceof Engine.Locked?"录入时手机已锁屏，请解锁后重试。":(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
                title=cancelled?"录入已停止":"录入出错";
            }finally{
                OverlayNotice.dismiss(this);
                try{if(wake!=null&&wake.isHeld())wake.release();}catch(RuntimeException ignored){}
                finishRun(title,reason);
            }
        },"yuanbao-record").start();
    }

    synchronized void startSwitchAndRecord(String targetProvider){
        if(running){State.log(this,"已有任务运行中");return;}
        if(!State.unlocked(this)){State.publishReport(this,"等待解锁","请先解锁屏幕再切换账号。");return;}
        Engine.useTarget(Engine.DEFAULT_TARGET);
        refreshTargetPackages();
        running=true;cancelled=false;checking=true;
        State.prefs(this).edit().putBoolean("report_pending",false).apply();
        String label=Accounts.providerLabel(targetProvider);
        State.startRunSession(this,"切换账号 · "+label);
        State.log(this,"手动触发切号录入：目标 "+label);
        State.notify(this,"正在切换至 "+label+" 账号并录入档案…",true);
        OverlayNotice.showLiveConsole(this,"元宝助手 · 切换"+label,this::stopTasks);
        new Thread(()->{
            String title="账号切换结果",reason="";
            try{
                PowerManager pm=getSystemService(PowerManager.class);
                wake=pm.newWakeLock(PowerManager.SCREEN_DIM_WAKE_LOCK,"YuanbaoHelper:switch");
                wake.acquire(5*60*1000L);
                bringYuanbaoForward();
                Engine engine=new Engine(this);
                boolean ok=engine.switchToAccount(targetProvider);
                if(ok){
                    if(!targetProvider.equals(engine.syncCurrentAccount(targetProvider)))
                        throw new IllegalStateException("未确认切换后的账号，未写入积分");
                    engine.center(false);
                    engine.scrollWelfareToTop();
                    Ui top=engine.waitPage(4000);
                    if(top!=null){
                        int pts=top.readPoints(engine.metrics().heightPixels);
                        if(pts>=0)State.setLastPoints(this,pts);
                    }
                    Accounts.Profile p=Accounts.get(this,targetProvider);
                    reason=p!=null?("已成功切换并录入 "+p.providerLabel()+" 账号「"+p.nickname+"」。"):"已切换至 "+label+" 账号。";
                }else{
                    title="账号切换未完成";
                    reason="未能完成切换至 "+label+"，可查看运行记录。";
                }
            }catch(Exception e){
                reason=cancelled?"你已停止本次切号。":(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());
                title=cancelled?"切号已停止":"切号出错";
            }finally{
                OverlayNotice.dismiss(this);
                try{if(wake!=null&&wake.isHeld())wake.release();}catch(RuntimeException ignored){}
                finishRun(title,reason);
            }
        },"yuanbao-switch").start();
    }

    /** Captures a cropped region of the screen (e.g. sidebar avatar) and saves it as a local PNG. */
    boolean captureRegionToFile(android.graphics.Rect rect,java.io.File outFile)throws Exception{
        if(Build.VERSION.SDK_INT<30||rect==null||rect.width()<10||rect.height()<10)return false;
        long since=SystemClock.uptimeMillis()-lastRewardShot;
        if(since<1150)Thread.sleep(1150-since);
        lastRewardShot=SystemClock.uptimeMillis();
        CountDownLatch done=new CountDownLatch(1);
        boolean[] saved={false};
        onMain(()->{takeScreenshot(0,getMainExecutor(),new TakeScreenshotCallback(){
            @Override public void onSuccess(ScreenshotResult result){
                Bitmap hw=null,sw=null,crop=null;
                try{
                    hw=Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(),result.getColorSpace());
                    if(hw!=null){
                        sw=hw.copy(Bitmap.Config.ARGB_8888,false);
                        if(sw!=null){
                            int l=Math.max(0,Math.min(sw.getWidth()-1,rect.left));
                            int t=Math.max(0,Math.min(sw.getHeight()-1,rect.top));
                            int w=Math.max(1,Math.min(sw.getWidth()-l,rect.width()));
                            int h=Math.max(1,Math.min(sw.getHeight()-t,rect.height()));
                            crop=Bitmap.createBitmap(sw,l,t,w,h);
                            try(java.io.FileOutputStream fos=new java.io.FileOutputStream(outFile)){
                                saved[0]=crop.compress(Bitmap.CompressFormat.PNG,90,fos);
                            }
                        }
                    }
                }catch(Exception ignored){}
                finally{
                    if(crop!=null)crop.recycle();
                    if(sw!=null)sw.recycle();
                    if(hw!=null)hw.recycle();
                    result.getHardwareBuffer().close();
                    done.countDown();
                }
            }
            @Override public void onFailure(int errorCode){done.countDown();}
        });return null;});
        done.await(3,TimeUnit.SECONDS);
        return saved[0];
    }
    boolean rewardVisible()throws Exception{
        if(Build.VERSION.SDK_INT<30)return false;
        for(int attempt=0;attempt<2;attempt++){
            // Android 11 enforces a 1000ms minimum interval for AccessibilityService.takeScreenshot.
            long remaining=REWARD_INTERVAL_MS-(SystemClock.uptimeMillis()-lastRewardShot);
            if(remaining>0){
                if(!rewardInvalidated&&attempt==0)return lastRewardVisible;
                Thread.sleep(remaining);
            }
            if(cancelled)throw new IllegalStateException("已停止运行");
            lastRewardShot=SystemClock.uptimeMillis();
            CountDownLatch done=new CountDownLatch(1);
            boolean[] match={false};
            boolean[] sampled={false};
            String[] failReason={null};
            int[] shotSize={0,0};
            RewardPattern.Hit[] hitOut={null};
            onMain(()->{takeScreenshot(0,getMainExecutor(),new TakeScreenshotCallback(){
                @Override public void onSuccess(ScreenshotResult result){
                    Bitmap hardware=null,software=null;
                    android.hardware.HardwareBuffer buf=null;
                    try{
                        buf=result.getHardwareBuffer();
                        if(buf!=null){
                            hardware=Bitmap.wrapHardwareBuffer(buf,result.getColorSpace());
                            if(hardware==null)hardware=Bitmap.wrapHardwareBuffer(buf,null);
                        }
                        if(hardware==null){
                            failReason[0]="hardware=null";
                        }else{
                            software=hardware.copy(Bitmap.Config.ARGB_8888,false);
                            final Bitmap pixels=software;
                            if(pixels==null){
                                failReason[0]="software=null";
                            }else{
                                shotSize[0]=pixels.getWidth();
                                shotSize[1]=pixels.getHeight();
                                RewardPattern.Hit hit=RewardPattern.detect(pixels.getWidth(),pixels.getHeight(),pixels::getPixel);
                                hitOut[0]=hit;
                                lastRewardHit=hit;
                                match[0]=hit!=null;
                                sampled[0]=true;
                            }
                        }
                    }catch(Exception ex){
                        failReason[0]=ex.getClass().getSimpleName()+":"+ex.getMessage();
                    }finally{
                        if(software!=null)software.recycle();
                        if(hardware!=null)hardware.recycle();
                        if(buf!=null)buf.close();
                        done.countDown();
                    }
                }
                @Override public void onFailure(int errorCode){
                    failReason[0]="onFailure("+errorCode+")";
                    done.countDown();
                }
            });return null;});
            boolean finished=done.await(3,TimeUnit.SECONDS);
            if(finished&&sampled[0]){
                RewardPattern.Hit h=hitOut[0];
                android.util.Log.d("YuanbaoHelper","rewardShot ok "+shotSize[0]+"x"+shotSize[1]
                        +(h!=null?" hit=("+h.claimX+","+h.claimY+")/("+h.closeX+","+h.closeY+")":" miss"));
                lastRewardVisible=match[0];
                rewardInvalidated=false;
                return lastRewardVisible;
            }
            String reason=!finished?"timeout":(failReason[0]!=null?failReason[0]:"unknown");
            android.util.Log.w("YuanbaoHelper","rewardShot fail "+reason);
            long nowMs=SystemClock.uptimeMillis();
            if(nowMs-lastShotErrLog>=15000){
                lastShotErrLog=nowMs;
                State.log(this,"截图诊断："+reason);
            }
            if(!lastRewardVisible)return false;
        }
        rewardInvalidated=true;
        throw new IllegalStateException("奖励弹窗截图核验失败，暂停操作");
    }
    void clearRewardCache(){rewardInvalidated=true;lastRewardHit=null;}
    RewardPattern.Hit rewardHit(){return lastRewardHit;}
    private int[] sampleImportPixels(boolean radioMode,int topAnchorY)throws Exception{
        if(Build.VERSION.SDK_INT<30)return null;
        long remaining=REWARD_INTERVAL_MS-(SystemClock.uptimeMillis()-lastRewardShot);
        if(remaining>0)Thread.sleep(remaining);
        if(cancelled)throw new IllegalStateException("已停止运行");
        lastRewardShot=SystemClock.uptimeMillis();
        CountDownLatch done=new CountDownLatch(1);
        int[][] out={null};
        onMain(()->{takeScreenshot(0,getMainExecutor(),new TakeScreenshotCallback(){
            @Override public void onSuccess(ScreenshotResult result){
                Bitmap hardware=null,software=null;
                android.hardware.HardwareBuffer buf=null;
                try{
                    buf=result.getHardwareBuffer();
                    if(buf!=null){
                        hardware=Bitmap.wrapHardwareBuffer(buf,result.getColorSpace());
                        if(hardware==null)hardware=Bitmap.wrapHardwareBuffer(buf,null);
                    }
                    if(hardware!=null){
                        software=hardware.copy(Bitmap.Config.ARGB_8888,false);
                        final Bitmap pixels=software;
                        if(pixels!=null){
                            out[0]=radioMode
                                ?ImportPattern.detectFirstRadio(pixels.getWidth(),pixels.getHeight(),topAnchorY,pixels::getPixel)
                                :ImportPattern.detectEnabledImportButton(pixels.getWidth(),pixels.getHeight(),pixels::getPixel);
                        }
                    }
                }catch(Exception ignored){}
                finally{
                    if(software!=null)software.recycle();
                    if(hardware!=null)hardware.recycle();
                    if(buf!=null)buf.close();
                    done.countDown();
                }
            }
            @Override public void onFailure(int errorCode){done.countDown();}
        });return null;});
        done.await(3,TimeUnit.SECONDS);
        return out[0];
    }
    int[] detectImportRadio(int topAnchorY)throws Exception{return sampleImportPixels(true,topAnchorY);}
    int[] detectImportConfirm()throws Exception{return sampleImportPixels(false,0);}
    <T>T onMain(Callable<T> action)throws Exception{
        if(Looper.myLooper()==Looper.getMainLooper())return action.call();
        FutureTask<T> f=new FutureTask<>(action);main.post(f);
        try{return f.get(10,TimeUnit.SECONDS);}
        catch(TimeoutException|InterruptedException e){f.cancel(false);main.removeCallbacks(f);throw e;}
    }
    boolean tryGesture(float x1,float y1,float x2,float y2,long duration)throws Exception{
        if(cancelled)return false;
        CountDownLatch latch=new CountDownLatch(1);boolean[] ok={false};
        onMain(()->{
            if(cancelled||!Engine.TARGET.equals(Ui.activePackage(this))){latch.countDown();return null;}
            Path path=new Path();path.moveTo(x1,y1);if(x1!=x2||y1!=y2)path.lineTo(x2,y2);
            GestureDescription gd=new GestureDescription.Builder().addStroke(new GestureDescription.StrokeDescription(path,0,duration)).build();
            if(!dispatchGesture(gd,new GestureResultCallback(){
                @Override public void onCompleted(GestureDescription d){ok[0]=true;latch.countDown();}
                @Override public void onCancelled(GestureDescription d){latch.countDown();}
            },null))latch.countDown();return null;
        });
        return latch.await(5,TimeUnit.SECONDS)&&ok[0];
    }
    boolean gesture(float x1,float y1,float x2,float y2,long duration)throws Exception{
        if(tryGesture(x1,y1,x2,y2,duration))return true;
        // Retrying old coordinates after a cancellation may hit a different window.
        if(!cancelled)State.log(this,"手势未能完成，需重新定位");
        return false;
    }
}
