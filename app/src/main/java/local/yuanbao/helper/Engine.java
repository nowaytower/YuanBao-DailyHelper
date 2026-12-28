package local.yuanbao.helper;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Rect;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import java.util.*;

class Engine {
    static final String DEFAULT_TARGET="com.tencent.hunyuan.app.chat";
    // 当前运行目标（主元宝或「元宝2/元宝3…」分身包名）；默认主元宝，分身顺序运行见 TaskService.startTasks。
    static volatile String TARGET=DEFAULT_TARGET;
    static final String FUN="点击查看趣味内容";
    static void useTarget(String pkg){TARGET=(pkg==null||pkg.isEmpty())?DEFAULT_TARGET:pkg;}
    static boolean isCloneTarget(){return !DEFAULT_TARGET.equals(TARGET);}
    static String cloneAcctKey(){return Targets.acctKey(TARGET);}

    static class Locked extends Exception{}
    static class Summary {
        int completed,skipped,failed;
        boolean scanComplete;
        String switchFailure="";
    }
    static class TaskInfo {
        boolean present;
        int done=-1,total=-1;
        boolean hasProgress(){return done>=0&&total>0;}
        boolean isDone(){return hasProgress()&&done>=total;}
    }

    private final android.content.Context context;
    private final TaskService service;
    private static final long ACCOUNT_MS=14*60_000L,TASK_MS=3*60_000L;
    private long deadline,taskDeadline=Long.MAX_VALUE;
    private long nullSince=-1;
    private boolean inDismissOverlays,inPressBack,overlayBlocked,inRedeemFlow;
    private String lastTemplateTitle="";
    private boolean awaitingExternalAuth=false;
    private long lastBringForwardMs=-5500;
    private int overlayStreak=0;
    private long overlayMutedUntil=Long.MIN_VALUE;

    Engine(TaskService s){this(s,s,System.nanoTime()/1_000_000L);}

    // Package-visible device operations let offline flows replay frames and advance a virtual clock.
    Engine(android.content.Context context,TaskService service,long started){
        this.context=context;
        this.service=service;
        deadline=started+ACCOUNT_MS;
        lastBringForwardMs=started-5500;
    }

    long now(){return System.nanoTime()/1_000_000L;}
    void pause(long ms)throws InterruptedException{Thread.sleep(ms);}
    void log(String message){State.log(context,message);}
    boolean cancelled(){return service.cancelled;}
    boolean unlocked(){return State.unlocked(context);}
    Ui snapshot()throws Exception{return Ui.read(service);}
    boolean rewardVisible()throws Exception{return service.rewardVisible();}
    RewardPattern.Hit rewardHit(){return service==null?null:service.rewardHit();}
    void clearRewardCache(){service.clearRewardCache();}
    int[] detectImportRadio(int topAnchorY)throws Exception{return service==null?null:service.detectImportRadio(topAnchorY);}
    int[] detectImportConfirm()throws Exception{return service==null?null:service.detectImportConfirm();}
    void bringForward()throws Exception{service.bringYuanbaoForward();}
    String lastActivity(){return service.lastActivity;}
    void back()throws Exception{
        service.onMain(()->!service.cancelled&&service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK));
        service.lastActivity="";
    }
    private void requireUnblocked(){
        if(overlayBlocked)throw new IllegalStateException("弹窗仍未关闭，暂停页面操作");
    }
    boolean gesture(float x,float y,float x2,float y2,long duration)throws Exception{
        check();
        requireUnblocked();
        return service.gesture(x,y,x2,y2,duration);
    }
    boolean tryTap(float x,float y)throws Exception{
        check();
        return service.tryGesture(x,y,x,y,65);
    }

    void check()throws Exception{
        if(cancelled())throw new IllegalStateException("已停止运行");
        if(!unlocked())throw new Locked();
        if(now()>=deadline)throw new IllegalStateException("运行时间超限，已停止");
        if(now()>=taskDeadline)throw new IllegalStateException("单项任务超时");
    }

    void sleep(long ms)throws Exception{
        for(long end=now()+ms;now()<end;){
            check();
            pause(Math.min(150,Math.max(1,end-now())));
        }
    }

    Ui read()throws Exception{
        check();
        Ui page=snapshot();
        if(page!=null||awaitingExternalAuth)nullSince=-1;
        else if(nullSince<0)nullSince=now();
        return page;
    }

    DisplayMetrics metrics(){
        DisplayMetrics dm=new DisplayMetrics();
        service.getSystemService(WindowManager.class).getDefaultDisplay().getRealMetrics(dm);
        return dm;
    }

    int statusBarHeight(){
        int id=service.getResources().getIdentifier("status_bar_height","dimen","android");
        return id>0?service.getResources().getDimensionPixelSize(id):Math.round(28f*metrics().density);
    }

    boolean dismissOverlays()throws Exception{return dismissOverlays(read());}
    private boolean dismissOverlays(Ui u)throws Exception{
        if(inDismissOverlays||inPressBack||awaitingExternalAuth||u==null)return false;
        inDismissOverlays=true;
        try{
            if(inRedeemFlow&&(u.has("去使用")||u.has("立即兑换")||u.contains("兑换成功")||u.orderDetailPage())){
                overlayStreak=0;
                overlayBlocked=false;
                overlayMutedUntil=Long.MIN_VALUE;
                return false;
            }
            // 通知权限/消息通知提示：只能点否定按钮或返回，绝不能去点“去开启”（会跳系统设置→回头再弹→死循环）。
            if(!inRedeemFlow&&u.notificationPrompt()){
                if(now()<overlayMutedUntil){
                    overlayBlocked=true;
                    return false;
                }
                if(++overlayStreak>3){
                    overlayBlocked=true;
                    overlayMutedUntil=now()+25_000;
                    overlayStreak=0;
                    log("通知权限提示多次关闭无响应，暂停处理 25 秒");
                    return false;
                }
                overlayBlocked=false;
                Ui.Node no=u.findNoticeDismissButton();
                DisplayMetrics dm=metrics();
                log("弹窗自愈：关闭通知权限提示（第 "+overlayStreak+" 次，点暂不开启/返回）");
                try{
                    if(no!=null&&Ui.safeCloseTarget(no,dm.widthPixels,dm.heightPixels)){
                        if(overlayStreak==1)tapFresh(no,95);
                        else if(!tapNative(no,true))tapFresh(no,110);
                    }else pressBack();
                }catch(Exception ignored){
                    try{pressBack();}catch(Exception ignored2){}
                }
                clearRewardCache();
                sleep(650);
                return true;
            }
            Ui.Node close=u.findRewardCloseButton(inRedeemFlow);
            boolean shot=close==null&&rewardVisible();
            if(close==null&&!shot&&!u.hasRewardPopupText(inRedeemFlow)){
                overlayStreak=0;
                overlayBlocked=false;
                overlayMutedUntil=Long.MIN_VALUE;
                return false;
            }
            String key=close!=null?"关闭:"+Rules.normalized(close.text+close.desc):shot?"奖励截图":"奖励文案";
            if(now()<overlayMutedUntil){
                overlayBlocked=true;
                return false;
            }
            // The same sheet can alternate between bitmap and text while loading.
            if(++overlayStreak>3){
                overlayBlocked=true;
                overlayMutedUntil=now()+25_000;
                overlayStreak=0;
                log("弹窗多次关闭无响应，暂停处理 25 秒："+key);
                return false;
            }
            overlayBlocked=false;
            log("弹窗自愈："+key+"（第 "+overlayStreak+" 次）");
            if(close!=null&&overlayStreak<3){
                DisplayMetrics dm=metrics();
                if(!Ui.safeCloseTarget(close,dm.widthPixels,dm.heightPixels)){
                    pressBack();
                }else if(overlayStreak==1){
                    tapFresh(close,95);
                }else if(!tapNative(close,true)){
                    tapFresh(close,110);
                }
            }else if(shot&&(overlayStreak==1||(overlayStreak==2&&rewardHit()!=null))){
                Ui latest=read();
                if(latest==null||!latest.stableDescribe().equals(u.stableDescribe())){
                    // The background changed. Discard the coordinates and resample before proceeding.
                    overlayBlocked=true;
                }else{
                    DisplayMetrics dm=metrics();
                    RewardPattern.Hit hit=rewardHit();
                    float x=hit!=null?(overlayStreak==1?hit.claimX:hit.closeX):dm.widthPixels*.5f;
                    float y=hit!=null?(overlayStreak==1?hit.claimY:hit.closeY):dm.heightPixels*(1213f/1600);
                    if(!gesture(x,y,x,y,95))log("奖励关闭手势未完成");
                }
            }else pressBack();
            clearRewardCache();
            sleep(shot?TaskService.REWARD_INTERVAL_MS:650);
            return true;
        }finally{inDismissOverlays=false;}
    }

    /** 当前前台若是系统设置/权限页（点了“去开启通知”后跳到的地方），按返回键即可回到元宝。 */
    private boolean onSystemSettings(){
        try{
            String pkg=Ui.activePackage(service);
            if(pkg==null||pkg.isEmpty())return false;
            String low=pkg.toLowerCase();
            return low.contains("settings")||low.contains("permissioncontroller");
        }catch(Exception e){return false;}
    }

    Ui waitPage(long timeout)throws Exception{
        long end=now()+timeout;
        do{
            Ui u=read();
            while(u!=null&&dismissOverlays(u)){
                check();
                u=read();
            }
            if(overlayBlocked)return null;
            if(u!=null){
                if(!u.loading())return u;
            }else if(!awaitingExternalAuth){
                if(onSystemSettings()){
                    log("全局自愈：停留在系统设置/通知权限页，按返回键回元宝");
                    pressBack();
                    sleep(900);
                    continue;
                }
                long now=now();
                if(now-nullSince>=5000&&now-lastBringForwardMs>=5500){
                    lastBringForwardMs=now;
                    nullSince=now;
                    log("全局自愈：已离开元宝超过 5 秒，自动拉回元宝前台");
                    bringForward();
                    sleep(1600);
                    continue;
                }
            }
            sleep(400);
        }while(now()<end);
        Ui tail=read();
        while(tail!=null&&dismissOverlays(tail)){
            check();
            tail=read();
        }
        return !overlayBlocked?tail:null;
    }

    /** Safely backs out of any stuck sub-page or external app back to Yuanbao home / welfare center. */
    boolean recoverToHome()throws Exception{
        log("异常自救：尝试退出当前卡住页面并返回元宝主页");
        for(int i=0;i<=7;i++){
            check();
            if(awaitingExternalAuth)return false;
            if(dismissOverlays())continue;
            if(overlayBlocked)return false;
            Ui u=read();
            if(u!=null&&(u.welfare()||u.drawerOpen()||u.chatReady())){
                if(u.chatReady()&&dismissChatKeyboard(u))continue;
                return true;
            }
            if(i==7)break;
            if(u==null){
                if(onSystemSettings()){
                    log("异常自救：停留在系统设置/权限页，按返回键回元宝");
                    pressBack();
                    sleep(900);
                    continue;
                }
                bringForward();
                lastBringForwardMs=now();
                sleep(1800);
            }else pressBack();
        }
        return false;
    }

    void tap(Ui.Node n)throws Exception{tapNode(n,.5f,true);}
    void tap(Ui.Node n,float y)throws Exception{tapNode(n,y,true);}
    boolean tapNative(Ui.Node n)throws Exception{return tapNative(n,false);}
    boolean tapNative(Ui.Node n,boolean closing)throws Exception{
        check();
        requireUnblocked();
        if(n==null)return false;
        final Ui.Node target=n;
        Boolean clicked=service.onMain(()->{
            AccessibilityNodeInfo root=Ui.targetRoot(service);
            if(root==null)return false;
            try{return !service.cancelled&&Boolean.TRUE.equals(Ui.nativeClick(root,target,closing));}finally{root.recycle();}
        });
        if(Boolean.TRUE.equals(clicked)){sleep(750);return true;}
        return false;
    }

    private Ui.Node refreshed(Ui.Node n,Ui page){
        requireUnblocked();
        if(page==null)throw new IllegalStateException("元宝已离开前台，取消点击");
        Ui.Node current=page.current(n);
        if(current==null)throw new IllegalStateException("目标已消失或位置变化，取消点击");
        return current;
    }

    // No page waits here: BACK and overlay dismissal must never re-enter the dispatcher.
    void tapFresh(Ui.Node n,long duration)throws Exception{
        Ui.Node current=refreshed(n,read());
        DisplayMetrics dm=metrics();
        if((inDismissOverlays||inPressBack)&&!Ui.safeCloseTarget(current,dm.widthPixels,dm.heightPixels)){
            if(!inPressBack)pressBack();
            return;
        }
        if(!current.onScreen(dm.widthPixels,dm.heightPixels))throw new IllegalStateException("目标按钮越界");
        float x=current.rect.exactCenterX(),y=current.rect.exactCenterY();
        if(!gesture(x,y,x,y,duration))throw new IllegalStateException("点击手势未完成");
        sleep(800);
    }

    void tapGesture(Ui.Node n)throws Exception{
        tapFresh(refreshed(n,waitPage(4000)),70);
    }

    void tapNode(Ui.Node n,float y,boolean refresh)throws Exception{
        if(n==null||!n.shown())throw new IllegalStateException("目标按钮不可见");
        n=refreshed(n,refresh?waitPage(5000):read());
        DisplayMetrics dm=metrics();
        float tx=n.rect.exactCenterX(),ty=n.rect.top+n.rect.height()*y;
        if(tx<=2||tx>=dm.widthPixels-2||ty<=2||ty>=dm.heightPixels-2)
            throw new IllegalStateException("目标按钮越界");
        boolean editor="android.widget.EditText".equals(n.cls);
        if(!editor&&tryTap(tx,ty)){sleep(750);return;}
        if(tapNative(n))return;
        tapFresh(n,70);
    }

    Ui.Node find(String value,boolean desc,long timeout,int scroll)throws Exception{
        long end=now()+timeout;
        do{
            Ui u=waitPage(5000);
            if(u!=null){
                Ui.Node n=u.find(value,desc);
                if(n!=null)return n;
                if(scroll-->0){swipeUp();continue;}
            }
            sleep(450);
        }while(now()<end);
        return null;
    }

    Ui.Node findEither(String value,long timeout,int scroll)throws Exception{
        long end=now()+timeout;
        do{
            Ui u=waitPage(5000);
            if(u!=null){
                Ui.Node n=u.either(value);
                if(n!=null)return n;
                if(scroll-->0){swipeUp();continue;}
            }
            sleep(450);
        }while(now()<end);
        return null;
    }

    Ui.Node findOrThrow(String value,boolean desc,long timeout,int scroll)throws Exception{
        Ui.Node n=find(value,desc,timeout,scroll);
        if(n==null){
            Ui cur=read();
            log("未找到「"+value+"」，当前界面："+(cur!=null?cur.describe():"无"));
            throw new IllegalStateException("未找到按钮："+value);
        }
        return n;
    }

    Ui.Node findOrThrowEither(String value,long timeout,int scroll)throws Exception{
        Ui.Node n=findEither(value,timeout,scroll);
        if(n==null){
            Ui cur=read();
            log("未找到「"+value+"」，当前界面："+(cur!=null?cur.describe():"无"));
            throw new IllegalStateException("未找到按钮："+value);
        }
        return n;
    }

    Ui.Node findChatSendButton(long timeout)throws Exception{
        DisplayMetrics dm=metrics();
        long end=now()+timeout;
        do{
            Ui u=waitPage(5000);
            if(u!=null){
                Ui.Node btn=u.findChatSendButton(dm.widthPixels,dm.heightPixels);
                if(btn!=null)return btn;
            }
            sleep(450);
        }while(now()<end);
        Ui cur=read();
        log("未找到发送按钮，当前界面："+(cur!=null?cur.describe():"无"));
        throw new IllegalStateException("未找到按钮：发送消息");
    }

    void swipeUp()throws Exception{swipe(true);}
    void swipeDown()throws Exception{swipe(false);}
    void swipeUpAlternate()throws Exception{
        DisplayMetrics dm=metrics();
        if(read()==null)throw new IllegalStateException("元宝已离开前台，取消滑动");
        if(!gesture(dm.widthPixels*.18f,dm.heightPixels*.82f,
                dm.widthPixels*.18f,dm.heightPixels*.24f,460))
            throw new IllegalStateException("滑动未完成，需重新定位");
        sleep(700);
    }
    private void swipe(boolean up)throws Exception{
        DisplayMetrics dm=metrics();
        if(read()==null)throw new IllegalStateException("元宝已离开前台，取消滑动");
        if(!gesture(dm.widthPixels*.49f,dm.heightPixels*(up?.78f:.30f),
                dm.widthPixels*.49f,dm.heightPixels*(up?.30f:.82f),up?420:380))
            throw new IllegalStateException("滑动未完成，需重新定位");
        sleep(up?600:550);
    }

    void pressBack()throws Exception{
        if(inPressBack||overlayBlocked)return;
        inPressBack=true;
        try{
            Ui before=read();
            if(before==null)return;
            back();
            sleep(850);
            if(inDismissOverlays||overlayBlocked||before.chatReady()||before.drawerOpen())return;
            Ui after=read();
            if(after==null||after.chatReady()||!before.stableDescribe().equals(after.stableDescribe()))return;
            DisplayMetrics dm=metrics();
            boolean tapped=false;
            for(String label:new String[]{"退出设置页面","返回","返回上一页","关闭"}){
                Ui.Node btn=after.either(label);
                if(btn!=null&&Ui.safeCloseTarget(btn,dm.widthPixels,dm.heightPixels)){
                    tapFresh(btn,70);tapped=true;break;
                }
            }
            if(!tapped&&!inDismissOverlays){
                Ui.Node fallback=null;
                for(Ui.Node n:after.nodes){
                    if(n.shown()&&n.clickable&&n.text.isEmpty()&&n.desc.isEmpty()
                            &&n.rect.top<dm.heightPixels*0.16f&&n.rect.left<dm.widthPixels*0.20f
                            &&n.rect.width()<dm.widthPixels*0.20f&&n.rect.height()<dm.heightPixels*0.10f
                            &&Ui.safeCloseTarget(n,dm.widthPixels,dm.heightPixels)){
                        fallback=n;break;
                    }
                }
                if(fallback!=null)tapFresh(fallback,70);
            }
        }finally{inPressBack=false;}
    }

    boolean dismissChatKeyboard(Ui page)throws Exception{
        Ui.Node editor=page.inputEditor();
        if(editor==null||!editor.focused)return false;
        boolean visible=service.onMain(()->{
            for(android.view.accessibility.AccessibilityWindowInfo window:service.getWindows()){
                if(window.getType()==android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD)return true;
            }
            return false;
        });
        if(visible){
            log("返回成长中心：收起输入法");
            pressBack();
        }
        return visible;
    }

    Ui center(boolean forceReenter)throws Exception{
        boolean keyboardDismissed=false;
        int nullCount=0,pillTries=0,reenterDone=0,stuckCount=0,drawerClickTries=0;
        String lastPage="";
        for(int i=0;i<26;i++){
            check();
            if(dismissOverlays())continue;
            requireUnblocked();
            Ui u=read();
            if(u==null){
                nullCount++;
                if(nullCount==4||nullCount==9){
                    log("页面恢复：元宝未在前台，重新拉起元宝");
                    bringForward();
                    sleep(2500);
                }else sleep(600);
                continue;
            }
            nullCount=0;
            if(u.loading()){sleep(500);continue;}
            if(u.welfare()){
                if(forceReenter&&reenterDone==0){
                    reenterDone++;
                    log("刷新成长中心：先退回再重进以刷新进度");
                    pressBack();
                    continue;
                }
                return u;
            }
            if(u.chatReady()){
                if(!keyboardDismissed&&dismissChatKeyboard(u)){keyboardDismissed=true;continue;}
                learningDrafts.remember(u);
            }
            String page=u.describe();
            if(!page.equals(lastPage)){
                log("前往成长中心："+page);
                lastPage=page;stuckCount=0;
            }else stuckCount++;

            if(!awaitingExternalAuth&&(u.loginPage()||u.visitorHome())){
                throw new IllegalStateException("元宝未登录或登录已失效，请先在元宝内完成登录");
            }
            if(u.contains("确认放弃当前对话")&&u.either("确认")!=null){
                tap(u.either("确认"));continue;
            }
            if(u.contains("继续登录")&&u.either("坚持退出")!=null){
                tap(u.either("坚持退出"));continue;
            }
            if(u.minePage()){
                log("页面恢复：退出「我的」页面");
                pressBack();continue;
            }
            if(u.mallPage()||u.orderDetailPage()){
                log("页面恢复：退出兑换商城/订单页，返回成长中心");
                pressBack();continue;
            }
            if(u.settingsPage()||u.accountSettingsPage()){
                log("页面恢复：退出设置页，返回侧边栏");
                leaveSettings();continue;
            }
            // 侧边栏（抽屉）打开时底层仍可能是拍题/P图子页；必须先走侧边栏入口，不能先按返回键把抽屉关掉。
            boolean drawerNow=u.drawerOpen();
            if(drawerNow){
                DisplayMetrics dm=metrics();
                Ui.Node entry=u.findSidebarWelfareEntry(dm.widthPixels,dm.heightPixels);
                if(entry!=null){
                    drawerClickTries++;
                    if(drawerClickTries==1){
                        log("进入成长中心：点击侧边栏入口");
                        tap(entry);clearRewardCache();sleep(800);continue;
                    }else if(drawerClickTries==2){
                        log("进入成长中心：侧边栏入口未跳转（"+entry.brief()+"），改用无障碍点击");
                        if(!tapNative(entry))tapGesture(entry);
                        clearRewardCache();sleep(800);continue;
                    }else{
                        log("页面恢复：侧边栏入口多次点击无响应（"+entry.brief()+"），关闭侧边栏重试");
                        drawerClickTries=0;
                        pressBack();sleep(600);continue;
                    }
                }
            }else{
                drawerClickTries=0;
            }
            if(!drawerNow&&!u.chatReady()&&(u.camera()||u.contains("一次框选一道题")||u.photoEditor()||u.has("智能P图")||lastActivity().endsWith("CameraCaptureActivity"))){
                log("页面恢复：退出拍题/P图子页");
                pressBack();continue;
            }
            if(!drawerNow&&!u.chatReady()&&(u.mistakeBookPage()||u.learningImportPage())){
                log("页面恢复：退出错题本/学习记录导入页，返回福利中心");
                pressBack();continue;
            }
            if(u.contains("新版本")&&u.contains("立即更新")){
                log("弹窗自愈：关闭版本更新提示");
                pressBack();continue;
            }
            if(u.has("快速")&&u.has("深度")&&u.has("专家")){
                pressBack();continue;
            }
            Ui.Node drawer=u.either("抽屉页入口");
            if(drawer!=null){
                DisplayMetrics dm=metrics();
                Ui.Node pill=u.findWelfarePill(dm.heightPixels);
                if(pill!=null&&pillTries<2){
                    pillTries++;
                    log("进入成长中心：点击主页入口");
                    tap(pill);clearRewardCache();sleep(800);continue;
                }
                if(stuckCount>=2){
                    log("页面恢复：侧边栏无响应，返回上一页重试");
                    pressBack();stuckCount=0;continue;
                }
                log("进入成长中心：打开侧边栏");
                tap(drawer);sleep(600);continue;
            }
            Ui.Node backWelfare=u.either("返回成长中心");
            if(backWelfare==null)backWelfare=u.either("返回福利中心");
            if(backWelfare!=null){
                log("进入成长中心：点击返回成长中心");
                tap(backWelfare);clearRewardCache();sleep(800);continue;
            }
            if(stuckCount>=5){
                throw new IllegalStateException("页面持续无变化，已自动中止（停留在："+lastPage+"）");
            }
            if(stuckCount>=1&&!u.chatReady()&&!u.drawerOpen()){
                log("页面恢复：按返回键回到主界面");
                pressBack();continue;
            }
            sleep(600);
        }
        throw new IllegalStateException("多次自救后仍未能进入成长中心；当前页面："+lastPage);
    }

    private static final class ScrollTracker {
        String previous;
        int unchanged;
        boolean stopped(Ui page){
            String key=page.scrollFingerprint();
            unchanged=key.equals(previous)?unchanged+1:0;
            previous=key;
            return unchanged>=2;
        }
    }

    void scrollWelfareToTop()throws Exception{
        ScrollTracker tracker=new ScrollTracker();
        for(int i=0;i<4;i++){
            Ui u=waitPage(4000);
            if(u!=null&&u.atWelfareTop())return;
            if(u==null||tracker.stopped(u))return;
            swipeDown();
        }
    }

    Map<String,TaskInfo> scanWelfare()throws Exception{
        boolean interrupted=false;
        for(int round=0;round<2;round++){
            if(round>0){
                log((interrupted?"扫描中途丢失成长中心":"未识别到任何任务")+"，重新进入成长中心扫描");
                if(!recoverToHome())break;
                center(!interrupted);
            }
            Map<String,TaskInfo> map=scanFrames();
            if(map==null){interrupted=true;continue;}
            for(TaskInfo info:map.values())if(info.present)return map;
        }
        if(interrupted)return null;
        throw new IllegalStateException("成长中心扫描未识别到任何任务，请检查页面或稍后重试");
    }

    private static boolean isBottomCoreTask(String id){
        return "writing".equals(id)||"photo_question".equals(id)||"photo_edit".equals(id);
    }

    private int mergeScanFrame(Ui u,Map<String,TaskInfo> map){
        int foundAll=0;
        for(String id:Rules.IDS){
            TaskInfo info=map.get(id);
            if(u.hasTaskMarker(id))info.present=true;
            int[] p=u.progressForId(id);
            if(p!=null){info.present=true;info.done=p[0];info.total=p[1];}
            if(info.hasProgress())foundAll++;
        }
        return foundAll;
    }

    private static String scanSignature(Map<String,TaskInfo> map){
        StringBuilder b=new StringBuilder();
        for(String id:Rules.IDS){
            TaskInfo i=map.get(id);
            b.append(id).append(i.present?1:0).append(':').append(i.done).append('/').append(i.total).append(';');
        }
        return b.toString();
    }

    private Map<String,TaskInfo> scanFrames()throws Exception{
        Map<String,TaskInfo> map=new LinkedHashMap<>();
        for(String id:Rules.IDS)map.put(id,new TaskInfo());
        // Wait briefly for WebView task cards to hydrate before scanning.
        long readyEnd=now()+6000;
        while(now()<readyEnd){
            Ui u=waitPage(3000);
            if(u!=null&&u.hasAnyTaskMarker())break;
            sleep(450);
        }
        scrollWelfareToTop();
        ScrollTracker tracker=new ScrollTracker();
        boolean sawMergedFun=false,sawStandaloneSameTemplate=false;
        int steps=0;
        String stopReason="max_steps";
        String lastSig="";
        int stall=0;
        for(int step=0;step<=19;step++){
            steps=step+1;
            Ui u=waitPage(5000);
            requireUnblocked();
            if(u==null||u.loading()||(!u.welfare()&&!u.hasAnyTaskMarker()))return null;
            if(u.hasMergedFunSection())sawMergedFun=true;
            if(u.hasStandaloneSameTemplateSection())sawStandaloneSameTemplate=true;
            if(step==0){
                log("首屏控件："+u.describe());
                int pts=u.readPoints(metrics().heightPixels);
                if(pts>=0)State.setLastPoints(context,pts);
            }
            int foundAll=mergeScanFrame(u,map);
            String sig=scanSignature(map);
            if(sig.equals(lastSig))stall++; else {lastSig=sig;stall=0;}
            if(foundAll==Rules.IDS.length){
                stopReason="all";
                break;
            }
            if(tracker.stopped(u)){
                stopReason="bottom";
                break;
            }
            if(stall>=5){
                // Page may keep animating (countdowns/refresh) so the pixel/text fingerprint never
                // settles; having discovered nothing new for 5 swipes in a row means we've seen the
                // whole task list. Stop as "bottom" and keep every absent task as 今日无此任务.
                stopReason="bottom_stall";
                break;
            }
            if(step==19){
                // Only treat missing cards as incomplete scan if the page was still moving.
                if(tracker.unchanged==0){
                    stopReason="incomplete";
                    map.values().removeIf(info->!info.present);
                }
                break;
            }
            if(tracker.unchanged>=1)swipeUpAlternate();
            else swipeUp();
        }
        if(map.size()==Rules.IDS.length
                &&!map.get("writing").present&&!map.get("photo_question").present&&!map.get("photo_edit").present){
            for(int extraStep=0;extraStep<4;extraStep++){
                sleep(850);
                swipeUpAlternate();
                steps++;
                Ui extra=waitPage(4000);
                requireUnblocked();
                if(extra==null||extra.loading()||(!extra.welfare()&&!extra.hasAnyTaskMarker()))break;
                if(extra.hasMergedFunSection())sawMergedFun=true;
                if(extra.hasStandaloneSameTemplateSection())sawStandaloneSameTemplate=true;
                mergeScanFrame(extra,map);
                if(map.get("writing").present||map.get("photo_question").present||map.get("photo_edit").present){
                    stopReason="bottom_fallback";
                    break;
                }
            }
        }
        if(sawMergedFun&&!sawStandaloneSameTemplate){
            TaskInfo tpl=map.get("same_template");
            if(tpl!=null){tpl.present=false;tpl.done=-1;tpl.total=-1;}
        }
        int presentCount=0;
        for(TaskInfo info:map.values())if(info.present)presentCount++;
        log("扫描完成（共 "+steps+" 步，"+stopReason+"）：已发现 "+presentCount+" 项任务");
        return map;
    }

    int[] locateProgress(String id)throws Exception{
        for(int round=0;round<2;round++){
            Ui u=center(round==1);
            int[] p=u.progressForId(id);
            if(p!=null)return p;
            scrollWelfareToTop();
            ScrollTracker tracker=new ScrollTracker();
            for(int s=0;s<=10;s++){
                u=waitPage(4000);
                if(u==null)break;
                p=u.progressForId(id);
                if(p!=null)return p;
                if(s==5||tracker.stopped(u))break;
                if(tracker.unchanged>=1)swipeUpAlternate();
                else swipeUp();
            }
        }
        return null;
    }

    private Ui.LearningDrafts learningDrafts=new Ui.LearningDrafts();

    void waitChat()throws Exception{waitChat(null);}

    void waitChat(Ui.LearningTurn learning)throws Exception{
        long end=now()+120000;
        long started=now();
        int nullStreak=0;
        do{
            Ui u=waitPage(6000);
            if(u!=null){
                nullStreak=0;
                boolean welfare=u.welfare();
                // A stale WebView frame after a card tap is not a return from chat.
                if(learning!=null && learning.awaitingExit(welfare,now()-started)){
                    sleep(200);
                    continue;
                }
                if(welfare)return;
                if(learning!=null && sendLearningDraft(learning,u))continue;
                if(u.chatReady()&&!u.generating()){
                    sleep(1400);
                    Ui next=waitPage(5000);
                    if(learning!=null && sendLearningDraft(learning,next))continue;
                    if(next!=null&&(next.welfare()||(next.chatReady()&&!next.generating())))return;
                }
            }else{
                if(learning!=null)learning.closed=true;
                nullStreak++;
                if(nullStreak==2||nullStreak==4){
                    log("等待生成自救：元宝不在前台，重新拉起元宝");
                    bringForward();
                    sleep(1800);
                }else if(nullStreak>=6){
                    log("等待生成自救：前台持续无元宝窗口，提前返回核对进度");
                    return;
                }
            }
            sleep(600);
        }while(now()<end);
        log("等待生成已达上限（"+((now()-started)/1000)+"s），直接返回成长中心核对进度");
    }

    void input(String value)throws Exception{
        Ui page=read();
        for(int attempt=0;attempt<2;attempt++){
            check();
            requireUnblocked();
            Ui.Node editor=page==null?null:page.inputEditor();
            if(editor!=null){
                if(page.inputMatches(value))return;
                boolean accepted=service.onMain(()->{
                    AccessibilityNodeInfo root=Ui.targetRoot(service);
                    if(root==null)return false;
                    try{
                        return !service.cancelled&&TARGET.equals(Ui.value(root.getPackageName()))&&setText(root,editor,value);
                    }finally{root.recycle();}
                });
                sleep(500);
                page=waitPage(4000);
                if(page!=null&&page.inputMatches(value))return;
                log("输入框未回显：焦点="+editor.focused+"，系统接受写入="+accepted);
            }
            if(attempt==0){
                Ui.Node retry=page==null?null:page.inputEditor();
                if(retry!=null)tapGesture(retry);
                page=waitPage(4000);
            }
        }
        throw new IllegalStateException("输入框写入失败");
    }

    boolean appendTextPreservingChip(AccessibilityNodeInfo n,Ui.Node target,String text){
        if(target.text.contains("\ufffc")){
            if(n.isVisibleToUser()&&n.isEnabled()&&!n.isPassword()&&"android.widget.EditText".equals(Ui.value(n.getClassName()))){
                Rect bounds=new Rect();
                n.getBoundsInScreen(bounds);
                if(n.getWindowId()==target.windowId&&bounds.equals(target.rect)&&(!target.focused||n.isFocused())){
                    int len=Ui.value(n.getText()).length();
                    Bundle sel=new Bundle();
                    sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT,len);
                    sel.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT,len);
                    n.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION,sel);
                    android.content.ClipboardManager cm=service.getSystemService(android.content.ClipboardManager.class);
                    if(cm!=null){
                        cm.setPrimaryClip(android.content.ClipData.newPlainText("photo_prompt",text));
                        if(n.performAction(AccessibilityNodeInfo.ACTION_PASTE))return true;
                    }
                    return false;
                }
            }
            for(int i=0;i<n.getChildCount();i++){
                AccessibilityNodeInfo c=n.getChild(i);
                if(c!=null){try{if(appendTextPreservingChip(c,target,text))return true;}finally{c.recycle();}}
            }
            return false;
        }
        return false;
    }

    boolean setText(AccessibilityNodeInfo n,Ui.Node target,String text){
        if(n.isVisibleToUser()&&n.isEnabled()&&!n.isPassword()&&"android.widget.EditText".equals(Ui.value(n.getClassName()))){
            Rect bounds=new Rect();
            n.getBoundsInScreen(bounds);
            if(n.getWindowId()==target.windowId&&bounds.equals(target.rect)&&(!target.focused||n.isFocused())){
                Bundle args=new Bundle();
                args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);
                return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,args);
            }
        }
        for(int i=0;i<n.getChildCount();i++){
            AccessibilityNodeInfo c=n.getChild(i);
            if(c!=null){try{if(setText(c,target,text))return true;}finally{c.recycle();}}
        }
        return false;
    }

    void status(String acct,String id,String value){
        State.saveTaskValue(context,acct,id,value);
        String prefix=acct.isEmpty()?"":"["+Accounts.providerLabel(acct)+"] ";
        log(prefix+value);
    }

    Summary run(boolean checkOnly)throws Exception{
        Summary first=runSingleAccount(checkOnly,"");
        if(!first.scanComplete)return first;
        if(!checkOnly&&!isCloneTarget()&&Accounts.isDualSwitchEnabled(context)){
            String firstId=Accounts.activeId(context);
            if(!firstId.isEmpty()){
                String secondId=Accounts.otherId(firstId);
                if(Accounts.get(context,secondId)!=null){
                    log("── 自动切换账号："+Accounts.providerLabel(firstId)+" → "+Accounts.providerLabel(secondId)+" ──");
                    deadline=now()+ACCOUNT_MS;
                    boolean switched;
                    try{switched=switchToAccount(secondId);}
                    catch(Locked e){throw e;}
                    catch(Exception e){
                        if(cancelled())throw e;
                        log("切号遇阻："+e.getMessage());
                        switched=false;
                    }
                    if(switched){
                        Summary second=runSingleAccount(false,secondId);
                        first.completed+=second.completed;
                        first.skipped+=second.skipped;
                        first.failed+=second.failed;
                        first.scanComplete=second.scanComplete;
                    }else{
                        first.failed++;
                        first.switchFailure="第二账号（"+Accounts.providerLabel(secondId)+"）切换失败，未执行该账号任务。";
                        log(first.switchFailure);
                    }
                }
            }
        }
        return first;
    }

    Summary runSingleAccount(boolean checkOnly,String hintProvider)throws Exception{
        Summary summary=new Summary();
        // Cold launch wait with one relaunch fallback.
        Ui init=waitPage(12000);
        if(init==null){
            log("冷启动等待：重新拉起元宝");
            bringForward();
            init=waitPage(18000);
        }
        if(init==null)throw new IllegalStateException("未读到元宝页面，请确认元宝已登录且未被系统拦截");
        if(init.loginPage()||init.visitorHome()){
            throw new IllegalStateException("元宝未登录或登录已失效，请先在元宝内完成登录");
        }

        learningDrafts=new Ui.LearningDrafts();
        if(init.chatReady())learningDrafts.remember(init);

        // 分身 App（元宝2/元宝3…）有自己独立的登录态，不参与主 App 的微信/QQ 双号槽位匹配；
        // 状态键用「c:<包名>」隔离，避免清空/覆盖主账号进度。
        final boolean cloneInstance=isCloneTarget();
        // Fast passive account sync: match greeting nickname on current page, or sidebar nickname when 2 slots exist.
        String fastNick=cloneInstance?"":init.homeGreetingNickname();
        boolean singleSlotNickMismatch=false;
        if(!cloneInstance&&init.drawerOpen()){
            String sidebar=init.findSidebarNickname(init.findSidebarAvatar(metrics().heightPixels));
            if(!sidebar.isEmpty()){
                if(!fastNick.isEmpty()&&!Rules.normalized(sidebar).equals(Rules.normalized(fastNick)))
                    throw new IllegalStateException("首页与侧边栏昵称不符，暂停任务");
                int slotCount=Accounts.slotIds(context).size();
                if(slotCount>=2&&Accounts.findSlotByNickname(context,sidebar).isEmpty())
                    throw new IllegalStateException("无法唯一确认侧边栏账号，暂停任务");
                if(slotCount==1&&Accounts.findSlotByNickname(context,sidebar).isEmpty())
                    singleSlotNickMismatch=true;
                fastNick=sidebar;
            }
        }
        if(!cloneInstance&&hintProvider!=null&&!hintProvider.isEmpty()){
            if(!fastNick.isEmpty()&&!canAccept(hintProvider,fastNick))
                throw new IllegalStateException("切换后昵称与目标账号不符");
            Accounts.setActiveId(context,hintProvider);
        }else if(!cloneInstance){
            String matched=!fastNick.isEmpty()?Accounts.findSlotByNickname(context,fastNick):"";
            if(!matched.isEmpty()){
                Accounts.setActiveId(context,matched);
            }else if(Accounts.slotIds(context).size()>=2){
                Ui drawer=init.drawerOpen()?init:openSidebar();
                String nick=drawer==null?"":drawer.findSidebarNickname(drawer.findSidebarAvatar(metrics().heightPixels));
                if(nick.isEmpty())nick=fastNick;
                else if(!fastNick.isEmpty()&&!Rules.normalized(nick).equals(Rules.normalized(fastNick)))
                    throw new IllegalStateException("首页与侧边栏昵称不符，暂停双号任务");
                String current=Accounts.findSlotByNickname(context,nick);
                if(current.isEmpty()){
                    if(!nick.isEmpty()&&canAccept(Accounts.WX,nick)&&canAccept(Accounts.QQ,nick))
                        throw new IllegalStateException("两个账号昵称相同，无法唯一确认当前账号");
                    current=detectProvider(drawer);
                    if(current.isEmpty()||!canAccept(current,nick))
                        throw new IllegalStateException("无法确认当前账号或昵称与已录入账号不符，暂停双号任务");
                }
                Accounts.setActiveId(context,current);
            }else if(!fastNick.isEmpty()&&!Accounts.slotIds(context).isEmpty()){
                singleSlotNickMismatch=true;
                log("提示：当前元宝昵称「"+fastNick+"」与已录入账号不一致，继续执行每日任务（本次跳过自动兑换，如已换号请重新录入）");
            }
        }

        try{center(false);}
        catch(IllegalStateException blocked){
            check();
            if(!recoverToHome())throw blocked;
            center(false);
        }
        final String acct=cloneInstance?cloneAcctKey():Accounts.activeId(context);
        String tag=acct.isEmpty()?"":"["+Accounts.providerLabel(acct)+"] ";
        log(tag+"正在扫描今日成长中心任务列表…");
        Map<String,TaskInfo> scanned=scanWelfare();
        if(scanned==null||scanned.size()!=Rules.IDS.length){
            log(tag+"成长中心扫描不完整，保留已有进度并停止本轮任务");
            summary.failed++;
            return summary;
        }
        summary.scanComplete=true;
        State.clearTodayTasksFor(context,acct);

        int activeCount=0,doneCount=0;
        boolean rescannedMissing=false,ranAnyTask=false;
        for(int index=0;index<Rules.IDS.length;index++){
            check();
            String id=Rules.IDS[index];
            String name=Rules.NAMES[index];
            if(!State.prefs(context).getBoolean("selected_"+id,Rules.defaultSelected(id)))continue;

            TaskInfo info=scanned.get(id);
            if((info==null||!info.present)&&!checkOnly&&ranAnyTask&&!rescannedMissing&&isBottomCoreTask(id)){
                rescannedMissing=true;
                log(tag+"复核未识别到的核心任务（"+name+"），重新扫描成长中心…");
                center(false);
                Map<String,TaskInfo> refreshed=scanFrames();
                if(refreshed!=null){
                    for(Map.Entry<String,TaskInfo> e:refreshed.entrySet()){
                        TaskInfo rv=e.getValue();
                        TaskInfo cur=scanned.get(e.getKey());
                        if(rv!=null&&rv.present&&(cur==null||!cur.present)){
                            scanned.put(e.getKey(),rv);
                        }
                    }
                }
                info=scanned.get(id);
            }
            if(info==null||!info.present){
                status(acct,id,name+"：今日无此任务（已跳过）");
                summary.skipped++;
                continue;
            }
            activeCount++;
            if(checkOnly){
                String v=info.isDone()?"已完成":(info.hasProgress()?format(info.done,info.total):"尚未完成");
                status(acct,id,name+"："+v);
                if(info.isDone()){summary.completed++;doneCount++;}
                continue;
            }
            if(info.isDone()){
                status(acct,id,name+"：已完成");
                summary.completed++;
                doneCount++;
                continue;
            }

            ranAnyTask=true;
            log(tag+"匹配到技能并开始执行："+name);
            taskDeadline=now()+TASK_MS;
            boolean completed;
            try{completed=executeTask(acct,id,name,info);}
            finally{taskDeadline=Long.MAX_VALUE;}
            if(completed){summary.completed++;doneCount++;}
            else summary.failed++;
        }
        check();
        if(Targets.isCloneAcct(acct)){
            State.saveCloneSummary(context,acct,doneCount,activeCount);
        }else if(!acct.isEmpty()){
            Accounts.updateTaskSummary(context,acct,doneCount,activeCount);
        }
        if(singleSlotNickMismatch){
            if(Accounts.isAutoRedeemFor(context,acct)){
                log("积分兑换：当前昵称与已录入账号不一致，为防误兑本次已跳过自动兑换");
            }
        }else if(acct.equals(Accounts.activeId(context))&&Accounts.isAutoRedeemFor(context,acct)){
            try{
                if(checkOnly)checkMallStatus();
                else runAutoRedeem();
            }catch(Locked e){
                throw e;
            }catch(Exception e){
                if(cancelled())throw e;
                String msg=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
                log(tag+(checkOnly?"商城状态检查异常：":"积分兑换异常，已安全跳过：")+msg);
                State.setLastRedeemSummary(context,(checkOnly?"查询异常：":"兑换异常：")+msg);
            }
        }
        return summary;
    }

    private boolean executeTask(String acct,String id,String name,TaskInfo info)throws Exception{
        String error="本轮未完全完成";
        for(int retry=0;retry<2&&now()<taskDeadline;retry++){
            try{
                if(retry==1){
                    if(!recoverToHome())throw new IllegalStateException("未能恢复到元宝主页");
                    center(false);
                    log(name+" 已回主页恢复，自动重试（第 2 次）");
                }
                if("daily".equals(id)?runDaily():runCounted(id,info)){
                    status(acct,id,name+"：已完成");
                    return true;
                }
                error="未核验到进度变化";
            }catch(Locked e){throw e;}
            catch(Exception e){
                if(cancelled()||now()>=deadline)throw e;
                error=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();
                log(name+" 遇到异常（第"+(retry+1)+"次）："+error);
            }
        }
        int[] latest=null;
        if(now()<taskDeadline){
            try{if(recoverToHome())latest=locateProgress(id);}
            catch(Locked e){throw e;}
            catch(Exception e){
                if(cancelled()||now()>=deadline)throw e;
                log(name+" 最终核验未完成："+e.getMessage());
            }
        }
        if(latest!=null&&latest[0]>=latest[1]){
            status(acct,id,name+"：已完成");
            return true;
        }
        if(now()>=taskDeadline)error="单项任务超时";
        String detail=latest!=null?format(latest[0],latest[1])+"（"+error+"）":error;
        status(acct,id,name+"：未完成（"+detail+"）");
        return false;
    }

    String format(int done,int total){return done+"/"+total;}

    boolean waitDailyChat(long timeoutMs)throws Exception{
        long end=now()+timeoutMs;
        while(now()<end){
            Ui cur=waitPage(2000);
            if(cur!=null && cur.dailyChatComposer()!=null)return true;
            sleep(350);
        }
        return false;
    }

    boolean openVoiceKeyboard(Ui page)throws Exception{
        if(page==null||!page.chatVoiceMode())return false;
        Ui.Node toggle=page.chatVoiceSwitchButton();
        if(toggle==null){log("每日提问：语音输入对话页未找到键盘切换入口");return false;}
        DisplayMetrics dm=metrics();
        if(!toggle.onScreen(dm.widthPixels,dm.heightPixels)){
            log("每日提问：键盘切换入口越界（"+toggle.brief()+"）");
            return false;
        }
        log("每日提问：对话页处于语音输入态，切换为键盘输入（"+toggle.brief()+"）");
        float x=toggle.rect.exactCenterX(),y=toggle.rect.exactCenterY();
        if(gesture(x,y,x,y,70)){
            sleep(600);
            if(waitDailyChat(4000))return true;
        }
        if(tapNative(toggle)&&waitDailyChat(3500))return true;
        return false;
    }

    boolean openDailyChat(Ui page)throws Exception{
        int voiceTries=0;
        for(int step=0;step<4;step++){
            if(page==null)return false;
            if(page.dailyChatComposer()!=null)return step>0;
            if(page.chatVoiceMode()){
                if(voiceTries++>=2)return false;
                if(openVoiceKeyboard(page))return true;
                page=waitPage(2500);
                continue;
            }
            DisplayMetrics dm=metrics();
            Ui.Node ask=page.findDailyAskButton(dm.widthPixels,dm.heightPixels);
            if(ask==null && step==0){
                Ui.Node hint=page.findDailyAskButton();
                if(hint==null){log("每日提问：未找到去提问入口");return false;}
                log("每日提问：去提问按钮越界，尝试调整位置");
                if(hint.rect.bottom>dm.heightPixels*.94f)swipeUp();
                else if(hint.rect.top<dm.heightPixels*.08f)swipeDown();
                else throw new IllegalStateException("去提问按钮横向越界");
                page=waitPage(3000);
                if(page==null)return false;
                dm=metrics();
                ask=page.findDailyAskButton(dm.widthPixels,dm.heightPixels);
            }
            if(ask==null){
                if(page.findDailyAskButton()!=null)throw new IllegalStateException("去提问按钮越界");
                return false;
            }
            ask=refreshed(ask,read());
            check();
            if(step==1){
                log("每日提问：未进入聊天页，改用无障碍点击（"+ask.brief()+"）");
                if(tapNative(ask) && waitDailyChat(3500))return true;
            }else{
                float x=step==2 && ask.rect.width()>dm.widthPixels*.5f
                    ?ask.rect.left+ask.rect.width()*.85f:ask.rect.exactCenterX();
                float y=ask.rect.exactCenterY();
                if(x<=2 || x>=dm.widthPixels-2 || y<=2 || y>=dm.heightPixels-2)return false;
                if(!gesture(x,y,x,y,step==0?70:110))throw new IllegalStateException("去提问手势未完成");
                sleep(800);
                if(waitDailyChat(step==0?5000:4000))return true;
            }
            // A failed click can move the page. Never reuse coordinates from the previous frame.
            if(step<3)page=waitPage(3000);
        }
        return false;
    }

    boolean runDaily()throws Exception{
        for(int attempt=0;attempt<2;attempt++){
            center(attempt>0);
            scrollWelfareToTop();
            Ui u=waitPage(5000);
            if(u!=null&&u.dailyCompleted())return true;
            if(!openDailyChat(u)){
                Ui latest=read();
                if(latest!=null && latest.dailyCompleted())return true;
                log("每日提问：未找到可点的去提问按钮或未进入聊天页");
                if(attempt==1)throw new IllegalStateException("去提问未进入可输入的聊天页");
                continue;
            }
            waitChat();
            Ui chat=read();
            Ui.Node inputBox=chat==null?null:chat.dailyChatComposer();
            if(inputBox==null || chat.generating())continue;
            tapNode(inputBox,.5f,false);
            Ui focused=read();
            if(focused==null || focused.dailyChatComposer()==null || focused.generating())continue;
            String prompt="请分享一个今天可以实践的生活小建议。";
            input(prompt);
            Ui.Node send=findChatSendButton(12000);
            Ui ready=read();
            if(ready==null||ready.dailyChatComposer()==null||!ready.inputMatches(prompt))
                throw new IllegalStateException("每日提问发送前输入状态已变化");
            tapNode(send,.5f,false);
            long sentEnd=now()+5000;
            boolean sent=false;
            while(now()<sentEnd){
                Ui after=read();
                if(after!=null&&(after.generating()||after.dailyCompleted()||
                        (after.dailyChatComposer()!=null&&!after.inputMatches(prompt)))){
                    sent=true;break;
                }
                sleep(300);
            }
            if(!sent)throw new IllegalStateException("每日提问发送后未确认草稿已提交");
            waitChat();

            // Check completion; if WebView hasn't refreshed yet, wait and force re-enter once.
            for(int checkTry=0;checkTry<2;checkTry++){
                Ui after=center(checkTry==1);
                scrollWelfareToTop();
                after=waitPage(5000);
                if(after!=null&&after.dailyCompleted())return true;
                sleep(1500);
            }
        }
        return false;
    }

    boolean runCounted(String id,TaskInfo initial)throws Exception{
        // Some accounts/A-B variants omit the "(0/3)" fraction on template/fun tasks (1-shot task with "已领取" when done).
        if(!initial.hasProgress()){
            Ui cur=waitPage(4000);
            if(cur!=null){
                int[] quick=cur.progressForId(id);
                if(quick!=null){
                    if(quick[0]>=quick[1])return true;
                    initial.done=quick[0];initial.total=quick[1];
                }
            }
            if(!initial.hasProgress()){
                log(Rules.nameOf(id)+"：未显示次数上限，按单次任务直接执行");
                Ui current=waitPage(4000);
                Ui.LearningTurn turn=null;
                if("same_template".equals(id))sameTemplate();
                else if("fun".equals(id))turn=fun(current);
                else if("experience".equals(id))experience();
                else if("writing".equals(id))writing(0);
                else if("photo_question".equals(id))photo();
                else if("mistake_record".equals(id))mistakeRecord();
                else edit(0);
                if(!"mistake_record".equals(id))waitChat(turn);
                int[] verified=null;
                boolean expGone=false;
                for(int verify=0;verify<3;verify++){
                    center(verify==2);
                    verified=locateProgress(id);
                    if(verified!=null&&verified[0]>=verified[1])return true;
                    if("experience".equals(id)&&verified==null){
                        Map<String,TaskInfo> recheck=scanFrames();
                        if(recheck!=null){
                            boolean anyOther=false;
                            for(Map.Entry<String,TaskInfo> e:recheck.entrySet()){
                                if(!"experience".equals(e.getKey())&&e.getValue().present){anyOther=true;break;}
                            }
                            TaskInfo expAfter=recheck.get("experience");
                            if(anyOther&&(expAfter==null||!expAfter.present)){expGone=true;break;}
                        }
                    }
                    sleep(1500);
                }
                if(expGone){
                    log(Rules.nameOf(id)+"：卡片已从成长中心消失，视为已完成");
                    return true;
                }
                log(Rules.nameOf(id)+"：未确认任务完成或已领取");
                return false;
            }
        }
        int expectedTotal=initial.total;
        int maxAttempts=expectedTotal+2;
        int stalled=0;

        for(int attempt=0;attempt<maxAttempts;attempt++){
            check();
            int[] p=locateProgress(id);
            if(p==null){
                Ui snap=read();
                log(Rules.nameOf(id)+"：暂未读到进度，刷新成长中心后重试（"+(snap!=null?snap.describe():"无页面")+"）");
                p=locateProgress(id);
                if(p==null)throw new IllegalStateException("未能定位任务进度");
            }
            log(Rules.nameOf(id)+" 当前进度："+format(p[0],p[1]));
            if(p[0]>=p[1])return true;

            Ui current=waitPage(5000);
            Ui.LearningTurn turn=null;
            if("same_template".equals(id))sameTemplate();
            else if("fun".equals(id))turn=fun(current);
            else if("experience".equals(id))experience();
            else if("writing".equals(id))writing(p[0]);
            else if("photo_question".equals(id))photo();
            else if("mistake_record".equals(id))mistakeRecord();
            else edit(p[0]);

            if(!"mistake_record".equals(id))waitChat(turn);

            int[] next=null;
            for(int verify=0;verify<3;verify++){
                center(verify==2);
                next=locateProgress(id);
                if(next!=null&&next[0]>p[0])break;
                sleep(1500);
            }
            if(next!=null&&next[0]>=next[1])return true;
            if(next!=null&&next[0]>p[0]){
                stalled=0;
            }else{
                stalled++;
                log(Rules.nameOf(id)+" 提交后进度暂未变化（第"+stalled+"次）");
                if("same_template".equals(id)&&!lastTemplateTitle.isEmpty()){
                    State.addIgnoredTemplate(context,lastTemplateTitle);
                    lastTemplateTitle="";
                }
                if(stalled>=2)return false;
            }
        }
        int[] finalP=locateProgress(id);
        return finalP!=null&&finalP[0]>=finalP[1];
    }

    void sameTemplate()throws Exception{
        DisplayMetrics dm=metrics();
        Set<String> triedCards=new HashSet<>();
        for(int pickTry=0;pickTry<6;pickTry++){
            check();
            log("同款模版：寻找可用做同款卡片（第"+(pickTry+1)+"次挑选）");
            Ui.Node target=null;
            int rowCenterY=Math.round(dm.heightPixels*0.62f);
            long findEnd=now()+20000;
            boolean resetTop=false;
            int moves=0;
            while(now()<findEnd){
                if(dismissOverlays())continue;
                Ui u=waitPage(5000);
                if(u==null)continue;
                if(!u.welfare()){
                    center(false);
                    resetTop=false;
                    moves=0;
                    continue;
                }
                List<Ui.Node> candidates=new ArrayList<>();
                for(Ui.Node n:u.nodes){
                    if(!n.shown()||Ui.promotional(n))continue;
                    String t=Rules.normalized(n.text);
                    String d=Rules.normalized(n.desc);
                    if((t.contains("做同款")&&!t.contains("得积分"))||d.contains("做同款")){
                        candidates.add(n);
                    }
                }
                boolean anchorVisible=false;
                int anchorBottom=0;
                for(Ui.Node n:u.nodes){
                    if(!n.shown())continue;
                    String nt=Rules.normalized(n.text+" "+n.desc);
                    if(Rules.hasStandaloneSameTemplateTitle(nt)){
                        anchorVisible=true;
                        anchorBottom=Math.max(anchorBottom,n.rect.bottom);
                    }
                }
                if(candidates.isEmpty()&&anchorVisible){
                    int tol=Math.round(12*dm.density);
                    int rightSafe=dm.widthPixels-Math.round(12*dm.density);
                    int lowerBound=dm.heightPixels-Math.round(16*dm.density);
                    for(Ui.Node n:u.nodes){
                        if(!n.shown()||n.rect.top<=anchorBottom)continue;
                        String nt=Rules.normalized(n.text+" "+n.desc);
                        if(nt.contains("趣问元宝")||nt.contains("点击查看趣味内容")||nt.contains("趣味内容得积分")
                                ||nt.contains("体验功能得积分")||nt.contains("探索更多任务")||nt.contains("当日凌晨0点更新任务")
                                ||nt.contains("使用写作能力")||nt.contains("使用拍题能力")||nt.contains("使用P图能力")
                                ||nt.contains("邀2名新用户")){
                            lowerBound=Math.min(lowerBound,n.rect.top+Math.round(8*dm.density));
                        }
                    }
                    for(Ui.Node n:u.nodes){
                        if(!n.shown()||Ui.promotional(n))continue;
                        if(!(n.clickable||"android.widget.Button".equals(n.cls)))continue;
                        if(n.rect.top<anchorBottom-tol||n.rect.bottom>lowerBound)continue;
                        if(n.rect.width()<=Math.round(60*dm.density)||n.rect.height()<=Math.round(90*dm.density))continue;
                        if(n.rect.centerX()<=0||n.rect.centerX()>=rightSafe)continue;
                        String nt=Rules.normalized(n.text+" "+n.desc);
                        if(nt.contains("得积分")||nt.equals("已领取")||nt.equals("已完成")
                                ||nt.equals("换一波")||nt.equals("换一换")||nt.equals("去参加")
                                ||nt.equals("去邀请")||nt.equals("去提问")||nt.equals("去体验")
                                ||nt.equals("功能讲解"))continue;
                        candidates.add(n);
                    }
                }
                Collections.sort(candidates,(a,b)->Integer.compare(a.rect.left,b.rect.left));
                for(Ui.Node c:candidates){
                    rowCenterY=c.rect.centerY();
                    String cardLabel=(c.text+" "+c.desc).replace("做同款","").trim();
                    if(!cardLabel.isEmpty()&&State.isTemplateIgnored(context,cardLabel)){
                        log("同款模版：跳过已忽略卡片「"+cardLabel+"」");
                        continue;
                    }
                    String key=cardLabel.isEmpty()?c.rect.toShortString():Rules.normalized(cardLabel);
                    if(triedCards.contains(key))continue;
                    triedCards.add(key);
                    target=c;
                    break;
                }
                if(target!=null)break;
                if(!candidates.isEmpty()){
                    // Visible cards are all ignored or already tried; swipe carousel left to reveal more.
                    log("同款模版：当前卡片均已忽略，横向左滑换下一批模版");
                    gesture(dm.widthPixels*0.84f,rowCenterY,dm.widthPixels*0.16f,rowCenterY,420);
                    sleep(800);
                    continue;
                }
                if(anchorVisible&&Rules.cardsBelowHeading(anchorBottom,dm.heightPixels)&&moves++<4){
                    log("同款模版：标题靠近底部，向上滚动显示卡片");
                    gesture(dm.widthPixels*.5f,dm.heightPixels*.85f,dm.widthPixels*.5f,dm.heightPixels*.53f,450);
                    sleep(800);
                    continue;
                }
                if(moves++<4){
                    if(!resetTop){scrollWelfareToTop();resetTop=true;}
                    else swipeUp();
                }else sleep(600);
            }
            if(target==null)throw new IllegalStateException("未找到可用的做同款卡片");
            tap(target,target.rect.height()>Math.round(90*dm.density)?.85f:.5f);

            long end=now()+15000;
            Ui detail=null;
            Ui.Node sendBtn=null;
            while(now()<end){
                detail=waitPage(5000);
                if(detail!=null&&!detail.welfare()){
                    sendBtn=detail.findTemplateSendButton(dm.widthPixels,dm.heightPixels);
                    if(sendBtn!=null)break;
                }
                sleep(450);
            }
            if(sendBtn==null||detail==null)throw new IllegalStateException("未找到同款模版发送按钮");

            String title=detail.templateTitle(dm.heightPixels);
            String prompt=detail.templatePromptText(dm.heightPixels);
            String inspectText=title+" "+prompt;
            if(!title.isEmpty()&&State.isTemplateIgnored(context,title)){
                log("同款模版：详情页命中忽略名单「"+title+"」，退回换卡");
                pressBack();
                continue;
            }
            if(Rules.isVideoTemplate(inspectText)){
                String tag=!title.isEmpty()?title:(prompt.length()>14?prompt.substring(0,14):prompt);
                log("同款模版：检测到视频/动效提示词，拦截不发并拉黑「"+tag+"」");
                State.addIgnoredTemplate(context,tag);
                pressBack();
                continue;
            }
            lastTemplateTitle=title;
            log("同款模版：安检通过（"+(title.isEmpty()?"默认模版":title)+"），直接提交");
            tap(sendBtn);
            return;
        }
        throw new IllegalStateException("连续尝试多个同款模版均被过滤，请检查忽略名单");
    }

    private static boolean hasFunAnchor(Ui ui){
        return ui!=null&&(ui.contains(FUN)||ui.contains("趣味内容得积分")||ui.contains("趣问元宝得积分")||ui.contains("趣问元宝"));
    }

    Ui.LearningTurn fun(Ui ui)throws Exception{
        long end=now()+25000;int moves=0;boolean resetTop=false;
        while(now()<end){
            if(dismissOverlays()){ui=waitPage(5000);continue;}
            if(!hasFunAnchor(ui)){
                if(moves++<4){
                    if(!resetTop){scrollWelfareToTop();resetTop=true;}
                    else swipeUp();
                }else sleep(700);
                ui=waitPage(5000);
                continue;
            }
            DisplayMetrics screen=metrics();
            boolean anchorVisible=false;
            int anchorBottom=0;
            int lowerBound=screen.heightPixels-Math.round(32*screen.density);
            for(Ui.Node n:ui.nodes){
                if(!n.shown())continue;
                String t=Rules.normalized(n.text+" "+n.desc);
                if(t.contains(Rules.normalized(FUN))||t.contains("趣味内容得积分")||t.contains("趣问元宝得积分")||t.contains("趣问元宝")){
                    anchorVisible=true;
                    anchorBottom=Math.max(anchorBottom,n.rect.bottom);
                }
            }
            if(anchorVisible){
                for(Ui.Node n:ui.nodes){
                    if(!n.shown()||n.rect.top<=anchorBottom)continue;
                    String t=Rules.normalized(n.text+" "+n.desc);
                    if(t.equals("换一波")||t.equals("换一换")||t.contains("体验功能得积分")
                            ||t.equals("每日任务")||t.equals("探索更多任务")||t.contains("当日凌晨0点更新任务")){
                        lowerBound=Math.min(lowerBound,n.rect.top+Math.round(8*screen.density));
                    }
                }
            }
            List<Ui.Node> cards=new ArrayList<>();
            boolean mergedMode=ui.isMergedFunOnly();
            if(anchorVisible){
                int tol=Math.round(12*screen.density);
                int minW=Math.round(45*screen.density);
                int minH=Math.round(24*screen.density);
                for(Ui.Node n:ui.nodes){
                    if(!n.shown())continue;
                    if(Ui.promotional(n)||n.rect.top<anchorBottom-tol||n.rect.bottom>lowerBound)continue;
                    String nt=Rules.normalized(n.text);
                    String nd=Rules.normalized(n.desc);
                    if(nt.equals("换一波")||nt.equals("换一换")||nt.equals("领取")||nt.equals("已领取")
                            ||nt.equals("已对话")||nt.equals("功能讲解")||nt.equals("去体验")
                            ||nt.contains("做同款")||nd.contains("做同款")
                            ||nt.matches("[\\d\\s()/]+")||nt.matches("已对话\\(?\\d+/\\d+\\)?"))continue;
                    boolean isAsk=nt.equals("去提问")||nd.equals("去提问")||nt.contains("去提问")||nd.contains("去提问");
                    // Real TBS WebView exposes the left 做同款 card without "做同款" text and the two right
                    // question buttons without "去提问" text; keep only right-column cards in merged mode.
                    if(mergedMode&&!isAsk&&n.rect.centerX()<=screen.widthPixels*0.50f)continue;
                    boolean isCard=(n.cls.equals("android.widget.Button")||n.clickable)&&n.rect.width()>=minW&&n.rect.height()>=minH&&(!nt.isEmpty()||!nd.isEmpty());
                    if(isAsk||isCard)cards.add(n);
                }
            }
            if(!cards.isEmpty()){
                Collections.sort(cards,(a,b)->{
                    boolean aAsk=Rules.normalized(a.text+a.desc).contains("去提问");
                    boolean bAsk=Rules.normalized(b.text+b.desc).contains("去提问");
                    if(aAsk!=bAsk)return aAsk?-1:1;
                    int row=Integer.compare(a.rect.top,b.rect.top);
                    return Math.abs(a.rect.top-b.rect.top)>Math.round(20*screen.density)?row:Integer.compare(a.rect.left,b.rect.left);
                });
                Ui.Node pick=cards.get(0);
                log("趣味问答：打开任务卡片");
                boolean exactAsk=Rules.normalized(pick.text).equals("去提问")||Rules.normalized(pick.desc).equals("去提问");
                Ui.LearningTurn turn=new Ui.LearningTurn(learningDrafts,pick);
                tap(pick,exactAsk?.5f:.83f);
                return turn;
            }
            if(anchorVisible&&Rules.cardsBelowHeading(anchorBottom,screen.heightPixels)&&moves++<4){
                log("趣味问答：标题靠近底部，向上滚动显示卡片");
                gesture(screen.widthPixels*.5f,screen.heightPixels*.85f,screen.widthPixels*.5f,screen.heightPixels*.53f,450);
                sleep(800);ui=waitPage(5000);continue;
            }
            if(moves++<4)swipeUp();
            else sleep(900);
            ui=waitPage(5000);
        }
        throw new IllegalStateException("趣味卡片未加载出来");
    }

    boolean sendLearningDraft(Ui.LearningTurn turn,Ui page)throws Exception{
        Ui.Node send=turn.observe(page);
        for(int i=0;send==null && !turn.closed && turn.candidate!=null && i<5;i++){
            sleep(300);
            send=turn.observe(read());
        }
        if(send==null){
            if(turn.candidate!=null)turn.closed=true;
            return false;
        }
        tapNode(send,.5f,false);
        log("趣味问答：检测到新预填题目，已点击发送，等待核验");
        return true;
    }

    private Ui.Node welfareAction(String label,int scroll)throws Exception{
        for(int pass=0;pass<2;pass++){
            if(pass==1)scrollWelfareToTop();
            ScrollTracker tracker=new ScrollTracker();
            for(int i=0;i<=scroll;i++){
                Ui page=waitPage(4000);
                if(page==null||(!page.welfare()&&!page.hasAnyTaskMarker()))break;
                Ui.Node btn=page.either(label);
                if(btn!=null&&!Ui.promotional(btn))return btn;
                if(i==scroll||tracker.stopped(page))break;
                if(tracker.unchanged>=1)swipeUpAlternate();
                else swipeUp();
            }
        }
        throw new IllegalStateException("未找到任务入口："+label);
    }

    void tapWelfareAction(String label,int scroll)throws Exception{
        DisplayMetrics dm=metrics();
        Ui.Node btn=welfareAction(label,scroll);
        if(!btn.onScreen(dm.widthPixels,dm.heightPixels)||btn.rect.bottom>dm.heightPixels*.90f){
            swipeUp();
            Ui afterScroll=waitPage(3000);
            btn=afterScroll==null?null:afterScroll.either(label);
            if(btn==null||Ui.promotional(btn))throw new IllegalStateException("滚动后任务入口消失："+label);
        }else if(btn.rect.top<dm.heightPixels*.08f){
            swipeDown();
            Ui afterScroll=waitPage(3000);
            btn=afterScroll==null?null:afterScroll.either(label);
            if(btn==null||Ui.promotional(btn))throw new IllegalStateException("滚动后任务入口消失："+label);
        }
        tap(btn);
        long leaveEnd=now()+4500;
        while(now()<leaveEnd){
            Ui cur=waitPage(2000);
            if(cur!=null&&!cur.welfare())return;
            sleep(300);
        }
        Ui retryUi=read();
        Ui.Node retryBtn=retryUi!=null?retryUi.either(label):null;
        if(retryBtn!=null&&!Ui.promotional(retryBtn)){
            if(!tapNative(retryBtn))tapGesture(retryBtn);
            sleep(800);
        }
    }

    void writing(int done)throws Exception{
        tapWelfareAction("去写作",6);
        long end=now()+15000;
        Ui page;
        do{
            page=waitPage(2000);
            if(page!=null&&(page.writingMode()||page.either("请输入你要写的主题")!=null))break;
            sleep(350);
        }while(now()<end);
        if(page==null||(!page.writingMode()&&page.either("请输入你要写的主题")==null))
            throw new IllegalStateException("未进入写作页，取消输入");
        Ui.Node topic=page.either("请输入你要写的主题");
        if(topic!=null)tap(topic);
        page=read();
        if(page==null||page.welfare()||page.mallPage()
                ||(!page.writingMode()&&page.either("请输入你要写的主题")==null&&page.inputEditor()==null))
            throw new IllegalStateException("未进入写作页，取消输入");
        String[] themes={"写一首关于清晨阳光的简短小诗。","写一段描写安静小花园的短文。","写一个关于友善小猫的简短故事。"};
        input(themes[done%themes.length]);
        tap(findChatSendButton(12000));
    }

    void photo()throws Exception{
        log("拍题：打开相机入口");
        tapWelfareAction("去拍题",6);
        runCameraSampleFlow("拍题",true);
    }

    void runCameraSampleFlow(String tag,boolean requireConfirm)throws Exception{
        long end=now()+8000;
        Ui camera=waitPage(6000);
        while((camera==null||!camera.camera())&&!lastActivity().endsWith("CameraCaptureActivity")&&now()<end){
            sleep(400);camera=waitPage(5000);
        }
        if(camera==null||(!camera.camera()&&!lastActivity().endsWith("CameraCaptureActivity"))){
            throw new IllegalStateException(tag+"相机未打开，请检查相机权限");
        }
        boolean sample=camera.sampleReady();
        for(int attempt=0;!sample&&attempt<3;attempt++){
            log(tag+"：打开案例演示，第"+(attempt+1)+"次");
            if(camera==null||!camera.camera())camera=waitPage(4000);
            if(camera==null||(!camera.camera()&&!lastActivity().endsWith("CameraCaptureActivity")))continue;
            if(camera.sampleReady()){sample=true;break;}
            Ui.Node entry=camera.either("案例演示");
            if(entry==null)entry=camera.findContains("案例");
            if(entry==null)entry=camera.findContains("示例");
            if(entry!=null&&attempt<2)tap(entry);
            else{
                DisplayMetrics dm=metrics();
                float tapX=dm.widthPixels*(540f/720f);
                float tapY=statusBarHeight()+dm.density*46f;
                check();
                gesture(tapX,tapY,tapX,tapY,80);
                sleep(900);
            }
            long sampleDeadline=now()+6500;
            do{
                camera=waitPage(5000);
                sample=camera!=null&&camera.sampleReady();
                if(sample)break;
                sleep(400);
            }while(now()<sampleDeadline);
        }
        if(!sample)throw new IllegalStateException(tag+"案例页未打开");
        log(tag+"：已确认内置示例，提交示例题");
        tap(findOrThrow("拍摄",true,10000,0));
        if(requireConfirm){
            log(tag+"：等待裁剪确认");
            tap(findOrThrow("确认",false,15000,0));
            log(tag+"：示例已发送，等待解析");
            return;
        }
        long confirmEnd=now()+15000;
        while(now()<confirmEnd){
            Ui u=waitPage(2000);
            if(u!=null){
                for(String label:new String[]{"确认","开始批改","立即批改","确定"}){
                    Ui.Node btn=u.either(label);
                    if(btn!=null&&!Ui.promotional(btn)){
                        tap(btn);
                        log(tag+"：示例已提交，等待解析");
                        return;
                    }
                }
                if(u.generating()||u.chatReady()||u.welfare()){
                    log(tag+"：示例已直接提交，等待解析");
                    return;
                }
            }
            sleep(400);
        }
        throw new IllegalStateException(tag+"：拍摄示例后未确认提交");
    }

    void experience()throws Exception{
        DisplayMetrics dm=metrics();
        Ui.Node btn=null;
        String feature="";
        for(int pass=0;pass<2&&btn==null;pass++){
            if(pass==1)scrollWelfareToTop();
            ScrollTracker tracker=new ScrollTracker();
            for(int i=0;i<=10;i++){
                Ui page=waitPage(4000);
                if(page==null||(!page.welfare()&&!page.hasAnyTaskMarker()))break;
                btn=page.findExperienceButton(dm.widthPixels,dm.heightPixels);
                if(btn!=null){
                    feature=page.experienceFeatureText(dm.heightPixels);
                    break;
                }
                if(i==6||tracker.stopped(page))break;
                if(tracker.unchanged>=1)swipeUpAlternate();
                else swipeUp();
            }
        }
        if(btn==null)throw new IllegalStateException("未找到任务入口：去体验");
        if(btn.rect.bottom>dm.heightPixels*.90f){
            swipeUp();
            Ui afterScroll=waitPage(3000);
            btn=afterScroll==null?null:afterScroll.findExperienceButton(dm.widthPixels,dm.heightPixels);
            if(btn==null)throw new IllegalStateException("滚动后任务入口消失：去体验");
            if(feature.isEmpty()&&afterScroll!=null)feature=afterScroll.experienceFeatureText(dm.heightPixels);
        }
        log("体验功能：点击去体验"+(feature.isEmpty()?"":"（"+feature+"）"));
        tap(btn);
        long leaveEnd=now()+4500;
        boolean left=false;
        while(now()<leaveEnd){
            Ui cur=waitPage(2000);
            if(cur!=null&&!cur.welfare()){left=true;break;}
            sleep(300);
        }
        if(!left){
            Ui retryUi=read();
            Ui.Node retryBtn=retryUi!=null?retryUi.findExperienceButton(dm.widthPixels,dm.heightPixels):null;
            if(retryBtn!=null){
                if(!tapNative(retryBtn))tapGesture(retryBtn);
                sleep(800);
            }
        }
        long end=now()+8000;
        Ui last=null;
        while(now()<end){
            Ui page=waitPage(2000);
            if(page!=null&&!page.welfare()){
                last=page;
                if(page.camera()||lastActivity().endsWith("CameraCaptureActivity")){
                    runCameraSampleFlow("体验功能",false);
                    return;
                }
                if(page.writingMode()||page.either("请输入你要写的主题")!=null){
                    Ui.Node topic=page.either("请输入你要写的主题");
                    if(topic!=null)tap(topic);
                    input("写一段关于清晨阳光的简短随笔。");
                    tap(findChatSendButton(12000));
                    return;
                }
                if(page.photoEditor()||page.either("IP角色")!=null){
                    Ui.Node ip=findEither("IP角色",10000,0);
                    if(ip!=null)tap(ip);
                    Ui.Node tomato=findOrThrowEither("小番茄",12000,0);
                    tap(tomato);
                    Ui.PhotoPlan plan=new Ui.PhotoPlan(0,dm.widthPixels,dm.heightPixels);
                    sendPhotoEdit(plan,dm.density);
                    return;
                }
                Ui.Node tplSend=page.findTemplateSendButton(dm.widthPixels,dm.heightPixels);
                if(tplSend!=null){
                    String inspect=page.templateTitle(dm.heightPixels)+" "+page.templatePromptText(dm.heightPixels);
                    if(Rules.isVideoTemplate(inspect))throw new IllegalStateException("体验功能打开了视频模版，已安全跳过");
                    tap(tplSend);
                    return;
                }
                if(page.generating())return;
                // 2.98+ 语音输入首页兜底：先切回键盘输入，再用发送框提交示例。
                if(page.chatVoiceMode()&&openVoiceKeyboard(page)){
                    Ui switched=waitPage(2500);
                    if(switched!=null)page=switched;
                }
                Ui.Node composer=page.dailyChatComposer();
                if(composer!=null){
                    tapNode(composer,.5f,false);
                    input("请简单演示一下这个功能。");
                    tap(findChatSendButton(12000));
                    return;
                }
            }
            sleep(350);
        }
        throw new IllegalStateException("体验功能：未进入可识别的功能页（"+(last!=null?last.describe():"无页面")+"）");
    }

    private Ui.Node findSettledNode(String[] labels,long timeoutMs)throws Exception{
        DisplayMetrics dm=metrics();
        int margin=Math.round(12*dm.density);
        long end=now()+timeoutMs;
        Ui.Node prev=null;
        while(now()<end){
            Ui cur=waitPage(2000);
            if(cur!=null&&!cur.welfare()){
                Ui.Node cand=null;
                for(String lbl:labels){
                    cand=cur.either(lbl);
                    if(cand==null)cand=cur.findContains(lbl);
                    if(cand!=null)break;
                }
                if(cand!=null&&cand.onScreen(dm.widthPixels,dm.heightPixels)
                        &&cand.rect.top>=margin&&cand.rect.bottom<=dm.heightPixels-margin){
                    if(prev!=null&&Math.abs(cand.rect.top-prev.rect.top)<=6
                            &&Math.abs(cand.rect.left-prev.rect.left)<=6){
                        return cand;
                    }
                    prev=cand;
                    sleep(280);
                    continue;
                }
                prev=null;
            }
            sleep(300);
        }
        return null;
    }

    void mistakeRecord()throws Exception{
        log("错题录题：点击去录题入口");
        tapWelfareAction("去录题",6);
        long landEnd=now()+8000;
        Ui page=null;
        boolean landed=false;
        while(now()<landEnd){
            page=waitPage(2000);
            if(page!=null&&!page.welfare()){
                if(page.learningImportPage()||lastActivity().endsWith("LearningRecordImportActivity")
                        ||page.either("从学习记录导入")!=null||page.either("选择已搜过的题目")!=null
                        ||page.mistakeBookPage()||page.either("录题")!=null||page.either("去录题")!=null){
                    landed=true;break;
                }
            }
            sleep(350);
        }
        if(!landed||page==null)throw new IllegalStateException("未进入错题本页面");

        // On populated or empty mistake book, tap 录题/去录题 to open the import method sheet (retry once for guide tooltips).
        for(int attempt=0;attempt<2;attempt++){
            if(page.learningImportPage()||lastActivity().endsWith("LearningRecordImportActivity"))break;
            if(!page.welfare()&&(page.either("从学习记录导入")!=null||page.either("选择已搜过的题目")!=null))break;
            Ui.Node recBtn=findSettledNode(new String[]{"录题","去录题"},4000);
            Ui fresh=read();
            if(fresh!=null){
                page=fresh;
                if(fresh.learningImportPage()||lastActivity().endsWith("LearningRecordImportActivity"))break;
                if(!fresh.welfare()&&(fresh.either("从学习记录导入")!=null||fresh.either("选择已搜过的题目")!=null))break;
            }
            if(recBtn==null)break;
            log("错题录题：已进入错题本，点击「"+recBtn.brief()+"」");
            tap(recBtn);
            long sheetEnd=now()+4500;
            while(now()<sheetEnd){
                Ui cur=waitPage(2000);
                if(cur!=null&&!cur.welfare()){
                    page=cur;
                    if(cur.learningImportPage()||lastActivity().endsWith("LearningRecordImportActivity")
                            ||cur.either("从学习记录导入")!=null||cur.either("选择已搜过的题目")!=null)break;
                }
                sleep(350);
            }
        }

        if(!page.learningImportPage()&&!lastActivity().endsWith("LearningRecordImportActivity")){
            Ui.Node fromHistory=findSettledNode(new String[]{"从学习记录导入","选择已搜过的题目"},5000);
            if(fromHistory==null){
                Ui cur=read();
                if(cur==null||(!cur.learningImportPage()&&!lastActivity().endsWith("LearningRecordImportActivity"))){
                    throw new IllegalStateException("未找到稳定可见的「从学习记录导入」入口");
                }
            }else{
                log("错题录题：点击「"+fromHistory.brief()+"」");
                tap(fromHistory);
            }
        }

        long importEnd=now()+8000;
        boolean onImport=false;
        while(now()<importEnd){
            Ui cur=waitPage(2000);
            if(cur!=null&&(cur.learningImportPage()||lastActivity().endsWith("LearningRecordImportActivity"))){
                onImport=true;break;
            }
            sleep(350);
        }
        if(!onImport)throw new IllegalStateException("未进入从学习记录导入页");
        sleep(1500);

        Ui importPage=waitPage(4000);
        if(importPage==null)throw new IllegalStateException("学习记录导入页读取失败");
        DisplayMetrics dm=metrics();
        Ui.Node tab=importPage.either("拍题答疑");
        int tabBottom=tab!=null?tab.rect.bottom:Math.round(dm.heightPixels*0.14f);
        log("错题录题：已进入学习记录导入页（节点="+importPage.nodes.size()+"，"+importPage.describe()+"）");

        // Priority 1: Pure accessibility element selection & confirmation.
        Ui.Node sel=importPage.findImportSelectable(tabBottom,dm.heightPixels);
        if(sel!=null){
            log("错题录题：优先通过无障碍元素勾选第 1 条记录（"+sel.brief()+"）");
            tap(sel);
            sleep(700);
            Ui afterSel=waitPage(3000);
            Ui.Node imp=afterSel==null?null:afterSel.findImportAction(dm.heightPixels);
            if(imp!=null){
                tap(imp);
                log("错题录题：已通过无障碍元素点击导入");
                long waitDone=now()+4500;
                while(now()<waitDone){
                    sleep(500);
                    Ui cur=read();
                    if(cur==null||!cur.learningImportPage())break;
                    Ui.Node curImp=cur.findImportAction(dm.heightPixels);
                    if(curImp!=null&&"导入".equals(Rules.normalized(curImp.text+curImp.desc)))break;
                }
                return;
            }
        }

        // Priority 2: Dynamic visual element detection (zero hardcoded coordinates) when Compose list omits semantics.
        log("错题录题：导入页列表未暴露无障碍子节点，启用动态视觉元素检测");
        int[] radio=detectImportRadio(tabBottom);
        if(radio==null){
            sleep(1200);
            radio=detectImportRadio(tabBottom);
        }
        if(radio==null)throw new IllegalStateException("未检测到可导入的学习记录（请先完成拍题任务）");
        log("错题录题：检测到第 1 条记录选框["+radio[0]+","+radio[1]+"]，点击勾选");
        if(!gesture(radio[0],radio[1],radio[0],radio[1],70))
            throw new IllegalStateException("勾选学习记录手势未完成");
        sleep(850);
        int[] confirm=detectImportConfirm();
        if(confirm==null){
            sleep(600);
            confirm=detectImportConfirm();
        }
        if(confirm==null)throw new IllegalStateException("勾选后未检测到亮起的导入按钮");
        log("错题录题：检测到高亮导入按钮["+confirm[0]+","+confirm[1]+"]，点击导入");
        if(!gesture(confirm[0],confirm[1],confirm[0],confirm[1],75))
            throw new IllegalStateException("点击导入手势未完成");
        sleep(1800);
        long waitEnd=now()+3500;
        while(now()<waitEnd){
            Ui cur=read();
            if(cur==null||!cur.learningImportPage()||detectImportConfirm()==null)break;
            sleep(700);
        }
        sleep(500);
    }

    void edit(int done)throws Exception{
        tapWelfareAction("去P图",6);
        Ui.Node ip=findEither("IP角色",15000,0);
        if(ip==null)throw new IllegalStateException("未找到 IP角色（请先允许元宝访问相册）");
        tap(ip);
        Ui.Node tomato=findEither("小番茄",5000,0);
        if(tomato==null){
            // First-time gallery permission popup may have swallowed the IP tab tap; retry tapping IP角色 once.
            Ui retryIp=waitPage(3000);
            if(retryIp!=null){
                Ui.Node ip2=retryIp.either("IP角色");
                if(ip2!=null)tap(ip2);
            }
            tomato=findOrThrowEither("小番茄",12000,0);
        }
        tap(tomato);
        DisplayMetrics dm=metrics();
        Ui.PhotoPlan plan=new Ui.PhotoPlan(done,dm.widthPixels,dm.heightPixels);
        try{
            sendPhotoEdit(plan,dm.density);
        }catch(IllegalStateException failure){
            log("P图排查："+plan.diagnostic(read()));
            throw failure;
        }
    }

    void sendPhotoEdit(Ui.PhotoPlan plan,float density)throws Exception{
        long end=now()+15000;
        long stableSince=0;
        boolean prepared=false;
        while(now()<end){
            Ui sheet=waitPage(2000);
            Ui.Node item=plan.next(sheet);
            if(item!=null){
                tapNode(item,.5f,false);
                if(plan.effect!=null){prepared=true;break;}
                stableSince=0;
                continue;
            }
            if(!plan.scrolled&&plan.swipeY>0){
                plan.scrolled=true;
                gesture(plan.w*.80f,plan.swipeY,plan.w*.25f,plan.swipeY,380);
                sleep(450);
                continue;
            }
            if(plan.visited.isEmpty()&&plan.tabSwipes<2){
                int tabY=plan.tabBarY(sheet);
                if(tabY>0){
                    plan.tabSwipes++;
                    gesture(plan.w*.80f,tabY,plan.w*.25f,tabY,350);
                    sleep(450);
                    stableSince=0;
                    continue;
                }
            }
            if(plan.canWrite(sheet)){
                if(stableSince==0)stableSince=now();
                if(now()-stableSince>=800){
                    log("P图：当前未找到可用预设，改用小番茄和文字修图指令");
                    if(!plan.promptMatches(sheet)){
                        Ui.Node editor=plan.field(sheet);
                        if(editor==null)throw new IllegalStateException("P图输入框消失");
                        if(!editor.focused)tapNode(editor,.5f,false);
                        Ui focused=read();
                        if(!plan.canWrite(focused))throw new IllegalStateException("P图输入框或角色已变化");
                        Ui.Node target=plan.field(focused);
                        boolean written=service.onMain(()->{
                            AccessibilityNodeInfo root=Ui.targetRoot(service);
                            if(root==null)return false;
                            try{
                                if(!TARGET.equals(Ui.value(root.getPackageName())))return false;
                                if(target.text.contains("\ufffc")&&appendTextPreservingChip(root,target,plan.prompt()))return true;
                                return setText(root,target,plan.prompt());
                            }
                            finally{root.recycle();}
                        });
                        if(!written)throw new IllegalStateException("P图输入框未接受修图指令");
                    }
                    prepared=true;
                    break;
                }
            }else stableSince=0;
            sleep(400);
        }
        if(!prepared)throw new IllegalStateException("未找到可用P图特效或安全的角色输入框");
        long chipEnd=now()+10000;
        while(now()<chipEnd){
            Ui page=waitPage(2000);
            if(plan.ready(page)){
                Ui.Node send=plan.sendButton(page,density);
                if(send!=null){
                    tapNode(send,.5f,false);
                    long leaveEnd=now()+8000;
                    while(now()<leaveEnd){
                        Ui after=waitPage(2000);
                        if(after!=null&&(after.generating()||after.chatReady()||after.welfare()))return;
                        sleep(450);
                    }
                    throw new IllegalStateException("P图发送后未确认进入生成页面");
                }
            }
            sleep(400);
        }
        throw new IllegalStateException("未确认P图指令或发送按钮");
    }

    Ui openMall()throws Exception{
        Ui cur=waitPage(4000);
        if(cur!=null&&cur.mallPage())return cur;
        Ui top=center(false);
        int height=metrics().heightPixels;
        String previous=null;
        int unchanged=0;
        int moves=0;
        boolean finalRead=false;
        int safeTop=Math.round(height*0.10f);
        while(true){
            if(top!=null && top.mallPage())return top;
            Ui.Node entry=top==null?null:top.mallEntry(height);
            String current=top==null?"":top.stableDescribe();
            unchanged=!current.isEmpty() && current.equals(previous)?unchanged+1:0;
            if(entry!=null&&(entry.rect.top>=safeTop||finalRead||moves>=5||unchanged>=2)){
                int pts=top.readPoints(height);
                if(pts>=0)State.setLastPoints(context,pts);
                log("积分兑换：进入兑换商城（回滑 "+moves+" 次）");
                tap(entry);
                break;
            }
            if(finalRead)throw new IllegalStateException("回滑 "+moves+" 次后仍未找到「兑换商城」入口");
            if(moves>=5 || unchanged>=2 || top==null || !top.welfare()){
                // One last WebView refresh without swiping on an unrelated page.
                finalRead=true;
                sleep(500);
            }else{
                previous=current;
                swipeDown();
                moves++;
            }
            top=waitPage(4000);
        }
        long end=now()+10000;
        while(now()<end){
            Ui u=waitPage(4000);
            if(u!=null&&u.mallPage())return u;
            sleep(500);
        }
        throw new IllegalStateException("未能打开兑换商城页面");
    }

    void scrollMallToTop()throws Exception{
        Ui u=waitPage(3500);
        if(u!=null&&u.contains("按热度推荐")&&u.contains("只看可兑换"))return;
        if(u!=null){
            Ui.Node backTop=u.either("回到顶部");
            if(backTop==null)backTop=u.findContains("回到顶部");
            if(backTop!=null){tap(backTop);sleep(500);return;}
        }
        String prev="";
        for(int i=0;i<6;i++){
            u=waitPage(3000);
            if(u!=null&&((u.contains("全部商品")&&!u.contains("回到顶部"))||(u.contains("按热度推荐")&&u.contains("只看可兑换"))))return;
            String d=u!=null?u.stableDescribe():"";
            if(i>0&&!d.isEmpty()&&d.equals(prev))return;
            prev=d;
            swipeDown();
        }
    }

    int readMallPoints()throws Exception{
        Ui u=waitPage(4000);
        if(u==null)return -1;
        int pts=u.readPoints(metrics().heightPixels);
        if(pts>=0)State.setLastPoints(context,pts);
        return pts;
    }

    void checkMallStatus()throws Exception{
        List<MallCatalog.Item> targets=MallCatalog.sortedForRedeem(State.redeemItems(context));
        if(targets.isEmpty()){
            State.setLastRedeemSummary(context,"未勾选商品");
            return;
        }
        boolean prevRedeem=inRedeemFlow;
        inRedeemFlow=true;
        try{
            log("积分兑换：正在核对商城余额与勾选商品状态…");
        Ui mall=openMall();
        DisplayMetrics dm=metrics();
        int balance=mall.readPoints(dm.heightPixels);
        if(balance>=0)State.setLastPoints(context,balance);

        Map<String,String> statuses=new LinkedHashMap<>();
        for(MallCatalog.Item item:targets){
            if(balance>=0&&balance<item.cost){
                statuses.put(item.name,"积分不足");
            }
        }
        // Only scan mall cards for items we still need live button status for.
        if(statuses.size()<targets.size()){
            scrollMallToTop();
            String prevDesc="";
            int reenters=0;
            for(int step=0;step<14&&statuses.size()<targets.size();step++){
                check();
                Ui page=waitPage(4000);
                if(page==null||!page.mallPage())break;
                boolean reopened=false;
                for(MallCatalog.Item item:targets){
                    if(statuses.containsKey(item.name))continue;
                    Ui.MallCardMatch m=page.findMallCard(item.name,dm.widthPixels,dm.heightPixels);
                    if(m.found&&m.actionNode!=null){
                        if(!Rules.isRedeemAction(m.actionText)){
                            statuses.put(item.name,m.actionText);
                        }else{
                            // Peek inside product drawer (read-only) to distinguish "立即兑换" vs "兑换已达上限".
                            tapGesture(m.actionNode);
                            String drawerState="未确认";
                            Ui lastDrawer=null;
                            long peekEnd=now()+4500;
                            while(now()<peekEnd){
                                Ui dr=waitPage(2000);
                                if(dr!=null){
                                    lastDrawer=dr;
                                    Ui.Node btn=dr.either("立即兑换");
                                    if(btn!=null){
                                        String chk=dr.safeRedeemReason(btn,item,balance);
                                        if("ok".equals(chk)){drawerState="可兑换";break;}
                                        log("商城状态校验：「"+item.name+"」确认页未通过（"+chk+"）["+dr.describe()+"]");
                                        drawerState="确认信息不符("+chk+")";break;
                                    }
                                    if(dr.contains("兑换已达上限")||dr.contains("已达上限")||dr.contains("今日已兑")){drawerState="今日已达上限";break;}
                                    if(dr.contains("补货中")||dr.contains("已兑完")||dr.contains("已抢光")){drawerState="库存不足";break;}
                                }
                                sleep(300);
                            }
                            closeRedeemDrawer(lastDrawer,dm);
                            sleep(400);
                            statuses.put(item.name,drawerState);
                            if(statuses.size()<targets.size()){
                                Ui after=waitPage(2500);
                                if(after==null||!after.mallPage()){
                                    openMall();
                                    prevDesc="";
                                    if(reenters<targets.size()+1){reenters++;step=-1;}
                                    reopened=true;
                                    break;
                                }
                                page=after;
                            }
                        }
                    }
                }
                if(reopened)continue;
                if(statuses.size()>=targets.size())break;
                String d=page.scrollFingerprint();
                if(step>0&&!d.isEmpty()&&d.equals(prevDesc))break;
                prevDesc=d;
                swipeUp();
            }
        }
        List<String> parts=new ArrayList<>();
        for(MallCatalog.Item item:targets){
            String st=statuses.containsKey(item.name)?statuses.get(item.name):"未上架";
            parts.add(item.name+"("+st+")");
        }
        String summary=(balance>=0?"余 "+balance+" 积分 · ":"")+String.join("、",parts);
        State.setLastRedeemSummary(context,summary);
        log("商城状态核对完成："+summary);
        }finally{inRedeemFlow=prevRedeem;}
    }

    /** Dismisses a confirmation drawer or redeem-success modal without leaving the mall when possible. */
    private void closeRedeemDrawer(Ui drawer,DisplayMetrics dm)throws Exception{
        if(drawer!=null){
            Ui.Node close=null;
            for(String lbl:new String[]{"关闭","close","×","✕","暂不使用","稍后使用","取消"}){
                Ui.Node c=drawer.either(lbl);
                if(c!=null&&Ui.safeCloseTarget(c,dm.widthPixels,dm.heightPixels)){close=c;break;}
            }
            if(close==null){
                int w=dm.widthPixels,h=dm.heightPixels;
                for(Ui.Node n:drawer.nodes){
                    if(!n.clickable||!n.onScreen(w,h))continue;
                    if(!n.text.isEmpty()||!n.desc.isEmpty())continue;
                    boolean upperRight=n.rect.left>w*.72f&&n.rect.top>h*.25f&&n.rect.top<h*.65f;
                    boolean bottomCenter=n.rect.top>h*.62f&&n.rect.centerX()>w*.35f&&n.rect.centerX()<w*.65f;
                    if((upperRight||bottomCenter)&&n.rect.width()<w*.18f&&n.rect.height()<h*.10f&&
                            Ui.safeCloseTarget(n,w,h)){
                        if(close==null||n.rect.top<close.rect.top)close=n;
                    }
                }
            }
            if(close!=null){
                try{
                    Ui cur=read();
                    Ui.Node fresh=cur==null?null:cur.current(close);
                    Ui.Node target=fresh!=null?fresh:close;
                    if(target.onScreen(dm.widthPixels,dm.heightPixels)){
                        boolean tapped=gesture(target.rect.exactCenterX(),target.rect.exactCenterY(),
                                target.rect.exactCenterX(),target.rect.exactCenterY(),80);
                        if(!tapped)tapNative(target,true);
                    }
                }catch(Exception e){
                    if(cancelled())throw e;
                }
                sleep(450);
                Ui after=waitPage(1200);
                if(after!=null&&!after.has("立即兑换")&&!after.contains("兑换成功")&&
                        (after.mallPage()||after.welfare()))return;
            }
        }
        pressBack();
        sleep(400);
    }

    /** Alternates fresh gestures with Accessibility ACTION_CLICK on a button's clickable host. */
    private void dispatchActionTap(Ui.Node btn,DisplayMetrics dm,int attempt)throws Exception{
        Ui.Node host=Ui.clickableButtonHost(btn,dm.widthPixels,dm.heightPixels);
        Ui.Node target=(attempt>=2&&host!=null)?host:btn;
        if(target==null||!target.onScreen(dm.widthPixels,dm.heightPixels))target=btn;
        if(target==null||!target.onScreen(dm.widthPixels,dm.heightPixels))return;
        float cx=target.rect.exactCenterX(),cy=target.rect.exactCenterY();
        long hold=attempt>=2?120:90;
        if(attempt%2==1){
            if(!tapNative(target,false))gesture(cx,cy,cx,cy,hold);
        }else{
            gesture(cx,cy,cx,cy,hold);
        }
    }

    void runAutoRedeem()throws Exception{
        final String account=Accounts.activeId(context);
        List<MallCatalog.Item> targets=MallCatalog.sortedForRedeem(Accounts.redeemItemsFor(context,account));
        if(targets.isEmpty()){
            log("积分兑换：已开启自动兑换，但尚未勾选商品，跳过");
            State.setLastRedeemSummary(context,"未勾选商品");
            return;
        }
        boolean prevRedeem=inRedeemFlow;
        inRedeemFlow=true;
        try{
            log("积分兑换：开始检查余额与目标清单（共 "+targets.size()+" 项，按低价优先）");
        Ui mall=openMall();
        DisplayMetrics dm=metrics();
        int balance=mall.readPoints(dm.heightPixels);
        if(balance>=0){
            State.setLastPoints(context,balance);
            log("积分兑换：当前可用积分 "+balance);
        }else{
            log("积分兑换：暂未读到顶部积分，尝试继续按清单核验");
        }

        int minCost=targets.get(0).cost;
        if(balance>=0&&balance<minCost){
            String msg="当前积分 "+balance+" 不足最低门槛（"+targets.get(0).name+" 需 "+minCost+"），无法兑换";
            log("积分兑换："+msg);
            State.setLastRedeemSummary(context,"积分不足，无法兑换（余额 "+balance+"）");
            return;
        }

        List<String> redeemed=new ArrayList<>();
        List<String> skipped=new ArrayList<>();
        boolean stoppedForBind=false;

        for(MallCatalog.Item item:targets){
            check();
            if(balance>=0&&balance<item.cost){
                log("积分兑换：剩余积分 "+balance+" 不足「"+item.name+"」（需 "+item.cost+"），结束本轮");
                break;
            }
            Ui u=openMall();
            int latestPts=u.readPoints(dm.heightPixels);
            if(latestPts>=0){balance=latestPts;State.setLastPoints(context,balance);}
            if(balance>=0&&balance<item.cost)break;

            // Search for target card in "全部商品" (sorted low-to-high cost).
            Ui.MallCardMatch match=null;
            for(int pass=0;pass<2;pass++){
                if(pass==1)scrollMallToTop();
                String prevDesc="";
                for(int step=0;step<14;step++){
                    check();
                    Ui page=waitPage(4000);
                    if(page==null||!page.mallPage())break;
                    Ui.MallCardMatch m=page.findMallCard(item.name,dm.widthPixels,dm.heightPixels);
                    if(m.found&&m.actionNode!=null){match=m;break;}
                    if(m.found&&m.actionNode==null){
                        // Card title is at very bottom edge; scroll slightly to reveal its button.
                        gesture(dm.widthPixels*.5f,dm.heightPixels*.72f,dm.widthPixels*.5f,dm.heightPixels*.45f,360);
                        sleep(500);
                        Ui page2=waitPage(3500);
                        if(page2!=null){
                            Ui.MallCardMatch m2=page2.findMallCard(item.name,dm.widthPixels,dm.heightPixels);
                            if(m2.found&&m2.actionNode!=null){match=m2;break;}
                        }
                    }
                    String d=page.scrollFingerprint();
                    if(step>0&&!d.isEmpty()&&d.equals(prevDesc))break;
                    prevDesc=d;
                    gesture(dm.widthPixels*.5f,dm.heightPixels*.74f,dm.widthPixels*.5f,dm.heightPixels*.38f,400);
                    sleep(550);
                }
                if(match!=null)break;
            }

            if(match==null){
                log("积分兑换：商城未找到「"+item.name+"」，跳过");
                skipped.add(item.name+"(未上架)");
                continue;
            }
            if(Rules.isRedeemUnavailable(match.actionText)||!Rules.isRedeemAction(match.actionText)){
                log("积分兑换：「"+item.name+"」当前状态为「"+match.actionText+"」，跳过");
                skipped.add(item.name+"("+match.actionText+")");
                continue;
            }

            log("积分兑换：打开「"+item.name+"」（"+item.cost+" 积分，坐标 "+match.actionNode.rect.centerX()+","+match.actionNode.rect.centerY()+"）");
            tapGesture(match.actionNode);

            // Wait for product confirmation drawer -> either "立即兑换" or limit/stock notice
            Ui.Node confirmBtn=null;
            String drawerBlock="";
            Ui lastDrawer=null;
            long drawerEnd=now()+6500;
            while(now()<drawerEnd){
                Ui dr=waitPage(2500);
                if(dr!=null){
                    lastDrawer=dr;
                    Ui.Node btn=dr.either("立即兑换");
                    if(btn!=null){confirmBtn=btn;break;}
                    if(dr.contains("兑换已达上限")||dr.contains("已达上限")||dr.contains("今日已兑")){
                        drawerBlock="今日已达上限";break;
                    }
                    if(dr.contains("补货中")||dr.contains("已兑完")||dr.contains("已抢光")){
                        drawerBlock="库存不足";break;
                    }
                    if(dr.contains("积分不足")){
                        drawerBlock="积分不足";break;
                    }
                }
                sleep(350);
            }
            if(!drawerBlock.isEmpty()){
                log("积分兑换：「"+item.name+"」"+drawerBlock+"，跳过");
                skipped.add(item.name+"("+drawerBlock+")");
                closeRedeemDrawer(lastDrawer,dm);
                continue;
            }
            if(confirmBtn==null){
                log("积分兑换：「"+item.name+"」未弹出立即兑换确认页，返回继续");
                skipped.add(item.name+"(未弹出确认页)");
                closeRedeemDrawer(lastDrawer,dm);
                continue;
            }
            Ui drawer=read();
            Ui.Node fresh=drawer==null?null:drawer.current(confirmBtn);
            if(!account.equals(Accounts.activeId(context))||!Accounts.isAutoRedeemFor(context,account)||
                    !Accounts.redeemItemsFor(context,account).contains(item.name))
                throw new IllegalStateException("兑换账号或清单已变化，已中止");
            String redeemCheck=drawer==null?"drawer_null":drawer.safeRedeemReason(fresh,item,balance);
            if(!"ok".equals(redeemCheck)){
                log("积分兑换：确认页校验未通过（"+redeemCheck+"），取消兑换「"+item.name+"」"+(drawer!=null?" ["+drawer.describe()+"]":""));
                skipped.add(item.name+"(确认信息不符)");
                if(drawer!=null)closeRedeemDrawer(drawer,dm);
                continue;
            }
            // Dispatch from the verified frame without another overlay/page wait.
            if(!fresh.onScreen(dm.widthPixels,dm.heightPixels))throw new IllegalStateException("兑换确认按钮越界");
            float cx=fresh.rect.exactCenterX(),cy=fresh.rect.exactCenterY();
            if(!gesture(cx,cy,cx,cy,70))throw new IllegalStateException("兑换确认手势未完成");
            sleep(800);

            // Wait for "去使用" popup, direct order page, or error message
            Ui.Node useNowBtn=null;
            Ui directOrderPage=null;
            Ui lastRes=null;
            String failReason="";
            long waitResEnd=now()+10000;
            while(now()<waitResEnd){
                Ui resPage=waitPage(3000);
                if(resPage!=null){
                    lastRes=resPage;
                    Ui.Node btn=resPage.findRedeemUseNowButton(dm.widthPixels,dm.heightPixels);
                    if(btn!=null){useNowBtn=btn;break;}
                    if(resPage.orderDetailPage()){directOrderPage=resPage;break;}
                    if(resPage.contains("积分不足")){failReason="积分不足";break;}
                    if(resPage.contains("已达上限")||resPage.contains("今日已兑")||resPage.contains("已达兑换上限")){failReason="今日已达限购上限";break;}
                    if(resPage.contains("补货中")||resPage.contains("已抢光")||resPage.contains("库存不足")){failReason="库存不足";break;}
                }
                sleep(450);
            }

            if(useNowBtn==null&&directOrderPage==null){
                boolean looksRedeemed=failReason.isEmpty()&&lastRes!=null&&
                        lastRes.containsAny("兑换成功","已发放","已存入","已放入","兑换完成");
                if(looksRedeemed){
                    redeemed.add(item.name);
                    if(balance>=0)balance=Math.max(0,balance-item.cost);
                    log("积分兑换：已成功兑换「"+item.name+"」（未见去使用按钮，关闭弹窗）["+lastRes.tailDescribe()+"]");
                    closeRedeemDrawer(lastRes,dm);
                    break;
                }
                log("积分兑换：「"+item.name+"」未兑换成功（"+(failReason.isEmpty()?"未见去使用弹窗":failReason)+"）"+
                        (lastRes!=null?" ["+lastRes.tailDescribe()+"]":""));
                if(!failReason.isEmpty())skipped.add(item.name+"("+failReason+")");
                closeRedeemDrawer(lastRes,dm);
                Ui after=read();
                if(after!=null&&(after.has("立即兑换")||after.contains("兑换成功")))break;
                continue;
            }

            redeemed.add(item.name);
            if(balance>=0)balance=Math.max(0,balance-item.cost);
            Ui orderPage=directOrderPage;
            if(orderPage==null){
                log("积分兑换：已成功兑换「"+item.name+"」，点击去使用");
                sleep(350);
                for(int attempt=0;attempt<4&&orderPage==null;attempt++){
                    Ui cur=read();
                    if(cur!=null&&(cur.orderDetailPage()||cur.orderNeedsBinding())){
                        orderPage=cur;break;
                    }
                    Ui.Node btn=cur==null?useNowBtn:cur.findRedeemUseNowButton(dm.widthPixels,dm.heightPixels);
                    if(btn==null){
                        long transEnd=now()+2500;
                        while(now()<transEnd){
                            Ui p=read();
                            if(p!=null&&(p.orderDetailPage()||p.orderNeedsBinding())){orderPage=p;break;}
                            if(p!=null){
                                btn=p.findRedeemUseNowButton(dm.widthPixels,dm.heightPixels);
                                if(btn!=null)break;
                            }
                            sleep(400);
                        }
                        if(orderPage!=null||btn==null)break;
                    }
                    dispatchActionTap(btn,dm,attempt);
                    long navEnd=now()+2200;
                    boolean vanished=false;
                    while(now()<navEnd){
                        Ui p=read();
                        if(p!=null&&(p.orderDetailPage()||p.orderNeedsBinding())){orderPage=p;break;}
                        if(p!=null&&p.findRedeemUseNowButton(dm.widthPixels,dm.heightPixels)==null){
                            vanished=true;break;
                        }
                        sleep(400);
                    }
                    if(orderPage!=null)break;
                    if(vanished){
                        long extraEnd=now()+3500;
                        while(now()<extraEnd){
                            Ui p=read();
                            if(p!=null&&(p.orderDetailPage()||p.orderNeedsBinding())){orderPage=p;break;}
                            sleep(400);
                        }
                        break;
                    }
                }
            }else{
                log("积分兑换：已成功兑换「"+item.name+"」，已直接进入订单详情");
            }
            if(orderPage!=null){
                // Wait briefly for the bottom CTA ("立即使用" / "请先绑定权益账号") when order header loads first.
                long ctaEnd=now()+2500;
                while(now()<ctaEnd){
                    if(orderPage.orderNeedsBinding()||
                            orderPage.findOrderUseButton(dm.widthPixels,dm.heightPixels)!=null||
                            orderPage.orderUsed())break;
                    sleep(350);
                    Ui freshOrd=read();
                    if(freshOrd!=null&&freshOrd.orderDetailPage())orderPage=freshOrd;
                }
                if(orderPage.orderNeedsBinding()){
                    log("积分兑换：「"+item.name+"」需先手动绑定对应账号（如QQ/手机号），已自动返回并稍后弹窗提醒");
                    State.setPendingBindNotice(context,item.name);
                    stoppedForBind=true;
                    pressBack();
                    break;
                }
                Ui.Node useBtn=orderPage.findOrderUseButton(dm.widthPixels,dm.heightPixels);
                if(useBtn!=null){
                    log("积分兑换：点击立即使用「"+item.name+"」");
                    boolean doneUse=false;
                    for(int attempt=0;attempt<3&&!doneUse;attempt++){
                        Ui cur=read();
                        if(cur!=null){
                            if(cur.orderUsed()){log("积分兑换：「"+item.name+"」已确认使用");doneUse=true;break;}
                            if(cur.orderNeedsBinding()){
                                log("积分兑换：「"+item.name+"」使用时提示需要绑定账号，已自动返回并稍后提醒");
                                State.setPendingBindNotice(context,item.name);
                                stoppedForBind=true;doneUse=true;break;
                            }
                        }
                        Ui.Node curBtn=cur==null?useBtn:cur.findOrderUseButton(dm.widthPixels,dm.heightPixels);
                        if(curBtn==null){
                            if(attempt==0)curBtn=useBtn;else break;
                        }
                        dispatchActionTap(curBtn,dm,attempt);
                        long useEnd=now()+(attempt==0?3000:2500);
                        while(now()<useEnd){
                            Ui afterUse=read();
                            if(afterUse!=null){
                                if(afterUse.orderUsed()){
                                    log("积分兑换：「"+item.name+"」已确认使用");
                                    doneUse=true;break;
                                }
                                if(afterUse.orderNeedsBinding()){
                                    log("积分兑换：「"+item.name+"」使用时提示需要绑定账号，已自动返回并稍后提醒");
                                    State.setPendingBindNotice(context,item.name);
                                    stoppedForBind=true;doneUse=true;break;
                                }
                                if(afterUse.contains("只能使用一次")||afterUse.contains("使用上限")||afterUse.contains("明天再试")){
                                    log("积分兑换：「"+item.name+"」已兑换并存入奖品记录（同类权益今日已达使用次数上限）");
                                    doneUse=true;break;
                                }
                            }
                            sleep(450);
                        }
                    }
                }
                pressBack();
                sleep(600);
                if(stoppedForBind)break;
            }else{
                Ui stuck=read();
                log("积分兑换：「"+item.name+"」点击去使用后未进入订单页，安全结束本轮"+(stuck!=null?" ["+stuck.tailDescribe()+"]":""));
                closeRedeemDrawer(stuck,dm);
                break;
            }
            // Refresh real balance back in mall when cleanly returned
            Ui afterBack=read();
            if(afterBack!=null&&afterBack.mallPage()){
                int refreshed=readMallPoints();
                if(refreshed>=0)balance=refreshed;
            }
        }

        if(stoppedForBind){
            String msg="已兑换 "+redeemed.size()+" 项，但需先手动绑定账号后方可使用";
            State.setLastRedeemSummary(context,msg);
        }else if(!redeemed.isEmpty()){
            String msg="成功兑换 "+String.join("、",redeemed)+(balance>=0?"（余 "+balance+" 积分）":"");
            State.setLastRedeemSummary(context,msg);
            log("积分兑换完成："+msg);
        }else{
            String msg="今日无可兑项"+(skipped.isEmpty()?"（余额 "+balance+"）":"（"+String.join("，",skipped)+(balance>=0?"；余 "+balance+" 积分":"")+"）");
            State.setLastRedeemSummary(context,msg);
            log("积分兑换结束："+msg);
        }
        }finally{inRedeemFlow=prevRedeem;}
    }

    // ==================== Account Recognition & Switching ====================

    Ui openSidebar()throws Exception{
        String lastSig="";
        int sameCount=0;
        for(int i=0;i<10;i++){
            check();
            if(dismissOverlays())continue;
            Ui u=waitPage(4000);
            if(u==null){
                bringForward();sleep(1800);continue;
            }
            if(u.drawerOpen())return u;
            String sig=u.stableDescribe();
            if(sig.equals(lastSig)){
                sameCount++;
                if(sameCount>=4){
                    log("侧边栏自检：页面连续无响应，中止打开侧边栏（"+sig+"）");
                    return null;
                }
            }else{lastSig=sig;sameCount=0;}
            if(u.settingsPage()||u.accountSettingsPage()){
                leaveSettings();continue;
            }
            if(u.welfare()||u.mallPage()||u.orderDetailPage()){
                pressBack();continue;
            }
            Ui.Node drawer=u.either("抽屉页入口");
            if(drawer!=null){tap(drawer);sleep(700);continue;}
            pressBack();
        }
        return null;
    }

    /** Reliably exits Settings / Account Settings across OEMs using Back + top-left arrow fallback. */
    void leaveSettings()throws Exception{
        DisplayMetrics dm=metrics();
        for(int i=0;i<6;i++){
            check();
            Ui u=waitPage(2500);
            if(u==null||(!u.settingsPage()&&!u.accountSettingsPage()))return;
            if(i%2==0){
                pressBack();
            }else{
                Ui.Node backBtn=null;
                String[] labels=u.accountSettingsPage()
                    ?new String[]{"退出设置页面","返回","返回上一页","关闭","抽屉页入口"}
                    :new String[]{"退出设置页面","返回","返回上一页","关闭"};
                for(String lbl:labels){
                    backBtn=u.either(lbl);
                    if(backBtn!=null)break;
                }
                if(backBtn==null){
                    int maxTop=(int)(dm.heightPixels*0.18f);
                    int maxLeft=(int)(dm.widthPixels*0.24f);
                    for(Ui.Node n:u.nodes){
                        if(n.shown()&&n.clickable&&n.rect.top<maxTop&&n.rect.left<maxLeft&&n.rect.width()<dm.widthPixels*0.25f){
                            backBtn=n;break;
                        }
                    }
                }
                if(backBtn!=null)tapGesture(backBtn);
                else gesture(dm.widthPixels*0.10f,statusBarHeight()+dm.density*28f,dm.widthPixels*0.10f,statusBarHeight()+dm.density*28f,70);
                sleep(750);
            }
        }
    }

    private boolean canAccept(String provider,String nick){
        Map<String,String> nicks=new HashMap<>();
        for(Accounts.Profile profile:Accounts.list(context))nicks.put(profile.id,profile.nickname);
        return Accounts.canAcceptAccount(Accounts.slotIds(context),nicks,provider,nick);
    }

    String syncCurrentAccount(String hintProvider)throws Exception{
        Ui cur=waitPage(4000);
        if(cur==null)return "";
        // Fast path: if chat home greeting matches an already-known slot that already has an avatar, switch active immediately.
        String fastNick=cur.homeGreetingNickname();
        if(!fastNick.isEmpty()){
            String known=Accounts.findSlotByNickname(context,fastNick);
            if(!known.isEmpty()&&(hintProvider==null||hintProvider.isEmpty()||hintProvider.equals(known))){
                Accounts.Profile p=Accounts.get(context,known);
                if(p!=null&&p.avatarPath!=null&&!p.avatarPath.isEmpty()&&new java.io.File(p.avatarPath).exists()){
                    Accounts.setActiveId(context,known);
                    log("账号识别：["+p.providerLabel()+"] "+p.nickname);
                    return known;
                }
            }
        }

        // Open sidebar to capture avatar & nickname.
        Ui drawer=openSidebar();
        if(drawer==null)return "";
        DisplayMetrics dm=metrics();
        Ui.Node avatarNode=drawer.findSidebarAvatar(dm.heightPixels);
        String nick=drawer.findSidebarNickname(avatarNode);
        if(nick.isEmpty())nick=fastNick;

        // If already known by nickname, just refresh avatar if missing and return.
        String provider=hintProvider==null?"":hintProvider;
        if(provider.isEmpty()&&!nick.isEmpty()){
            provider=Accounts.findSlotByNickname(context,nick);
        }

        java.io.File tempAvatar=new java.io.File(service.getFilesDir(),"avatar_tmp.png");
        boolean gotAvatar=avatarNode!=null&&service.captureRegionToFile(avatarNode.rect,tempAvatar);

        if(provider.isEmpty())provider=detectProvider(drawer);
        check();
        if(!canAccept(provider,nick)){
            tempAvatar.delete();
            log("账号识别：无法确认登录方式或账号槽位冲突，未录入");
            return "";
        }
        java.io.File avatar=Accounts.avatarFile(context,provider);
        if(gotAvatar&&tempAvatar.exists()){
            try{
                java.nio.file.Files.move(tempAvatar.toPath(),avatar.toPath(),
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }catch(java.nio.file.AtomicMoveNotSupportedException fallbackMove){
                java.nio.file.Files.move(tempAvatar.toPath(),avatar.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
        Accounts.RegisterResult res=Accounts.registerOrUpdate(context,provider,nick,avatar.exists()?avatar.getAbsolutePath():"");
        if(!res.accepted)return "";
        log("账号识别："+(res.created?"已自动录入新槽位 ":"已识别 ")+"["+Accounts.providerLabel(provider)+"] "+nick);
        return res.slotId;
    }

    private String detectProvider(Ui drawer)throws Exception{
        Ui.Node settings=drawer==null?null:drawer.either("设置");
        if(settings==null)return "";
        tap(settings);
        try{
            Ui.Node account=findEither("账号设置",6000,0);
            if(account==null)return "";
            tap(account);
            long end=now()+6500;
            do{
                Ui page=waitPage(2500);
                if(page!=null&&page.accountSettingsPage()){
                    String provider=page.detectProviderInAccountSettings();
                    if(!provider.isEmpty())return provider;
                }
                sleep(400);
            }while(now()<end);
            return "";
        }finally{leaveSettings();}
    }

    private boolean verifyLogin(Ui page,String provider,String expected)throws Exception{
        String nick=page.homeGreetingNickname();
        Ui drawer=null;
        if(nick.isEmpty()||expected.isEmpty()){
            drawer=page.drawerOpen()?page:openSidebar();
            if(drawer!=null)nick=drawer.findSidebarNickname(drawer.findSidebarAvatar(metrics().heightPixels));
        }
        if(!nick.isEmpty()&&!expected.isEmpty()){
            if(!Rules.normalized(expected).equals(Rules.normalized(nick)))return false;
            if(provider.equals(Accounts.findSlotByNickname(context,nick)))return true;
        }
        return provider.equals(detectProvider(drawer!=null?drawer:openSidebar()));
    }

    boolean authorizeExternal(Ui page,String expectedNick,String authPackage)throws Exception{
        Ui.Node allow=page.authButton(expectedNick);
        if(allow==null)return false;
        return service.onMain(()->{
            if(service.cancelled)return false;
            AccessibilityNodeInfo root=service.getRootInActiveWindow();
            if(root==null)return false;
            try{
                if(!root.refresh()||!authPackage.equals(Ui.value(root.getPackageName())))return false;
                Ui live=new Ui();live.copy(root,null,0);
                Ui.Node verified=live.authButton(expectedNick);
                return verified!=null&&live.current(allow)==verified&&!service.cancelled&&
                        Boolean.TRUE.equals(Ui.nativeClick(root,verified,true));
            }finally{root.recycle();}
        });
    }

    boolean switchToAccount(String targetProvider)throws Exception{
        Ui drawer=openSidebar();
        if(drawer==null)return false;
        Ui.Node settingsBtn=drawer.either("设置");
        if(settingsBtn==null){log("切号失败：侧边栏未找到设置按钮");return false;}
        tap(settingsBtn);

        // Wait for Settings page & scroll to bottom "退出登录"
        long sEnd=now()+8000;
        while(now()<sEnd){
            Ui u=waitPage(2500);
            if(u!=null&&u.settingsPage())break;
            sleep(350);
        }
        Ui.Node logoutBtn=null;
        for(int s=0;s<6;s++){
            Ui u=waitPage(3000);
            if(u!=null){
                logoutBtn=u.either("退出登录");
                if(logoutBtn!=null)break;
            }
            swipeUp();
        }
        if(logoutBtn==null){log("切号失败：设置页未找到退出登录");return false;}
        tap(logoutBtn);

        // Confirm logout dialog (red "退出登录" button in center dialog, higher than bottom row)
        long cEnd=now()+6000;
        DisplayMetrics dm=metrics();
        while(now()<cEnd){
            Ui u=waitPage(2500);
            if(u!=null){
                if(u.loginPage())break;
                List<Ui.Node> btns=u.findAll("退出登录",false);
                Ui.Node dialogConfirm=null;
                for(Ui.Node b:btns){
                    if(b.rect.centerY()<dm.heightPixels*0.78f){dialogConfirm=b;break;}
                }
                if(dialogConfirm!=null){tap(dialogConfirm);break;}
            }
            sleep(350);
        }

        // Wait for Login page (tap guest "登录" if logout landed on visitor home)
        Ui login=null;
        long lEnd=now()+12000;
        while(now()<lEnd){
            Ui u=waitPage(3000);
            if(u!=null){
                if(u.loginPage()){login=u;break;}
                if(u.visitorHome()){
                    Ui.Node loginNow=u.either("登录");
                    if(loginNow!=null)tap(loginNow);
                }
            }
            sleep(450);
        }
        if(login==null){log("切号失败：未能进入元宝登录页");return false;}

        String loginLabel=Accounts.QQ.equals(targetProvider)?"QQ登录":"微信登录";
        Ui.Node loginBtn=login.either(loginLabel);
        if(loginBtn==null){log("切号失败：登录页未找到「"+loginLabel+"」");return false;}
        log("切号：点击「"+loginLabel+"」");
        tap(loginBtn);

        // Handle "服务协议及隐私保护 -> 同意" popup if shown
        long aEnd=now()+4500;
        while(now()<aEnd){
            Ui u=waitPage(2000);
            if(u!=null&&u.contains("服务协议")&&u.either("同意")!=null){
                log("切号：同意元宝服务协议");
                tap(u.either("同意"));
                break;
            }
            String pkg=Ui.activePackage(service);
            if("com.tencent.mobileqq".equals(pkg)||"com.tencent.mm".equals(pkg))break;
            sleep(350);
        }

        // Wait up to 90s for login completion; safely handle QQ/WeChat third-party auth screens.
        Accounts.Profile expected=Accounts.get(context,targetProvider);
        String expectedNick=expected!=null?expected.nickname:"";
        boolean overlayShown=false,attemptedAuth=false;
        String authPackage=Accounts.QQ.equals(targetProvider)?"com.tencent.mobileqq":"com.tencent.mm";
        long authEnd=now()+90000;
        awaitingExternalAuth=true;
        try{
            while(now()<authEnd){
                check();
                String pkg=Ui.activePackage(service);
                if(TARGET.equals(pkg)){
                    if(overlayShown){OverlayNotice.clearAlert();overlayShown=false;}
                    Ui u=read();
                    if(u!=null&&(u.chatReady()||u.welfare()||u.drawerOpen())){
                        if(!verifyLogin(u,targetProvider,expectedNick)){
                            log("切号核验失败：无法确认目标账号「"+Accounts.providerLabel(targetProvider)+"」");
                            return false;
                        }
                        log("切号成功：已进入 "+Accounts.providerLabel(targetProvider)+" 账号");
                        sleep(1000);
                        return true;
                    }
                }else if("com.tencent.mobileqq".equals(pkg)||"com.tencent.mm".equals(pkg)){
                    Ui ext=Ui.readAnyActive(service);
                    if(ext!=null){
                        if(!attemptedAuth&&!overlayShown&&authPackage.equals(pkg)){
                            attemptedAuth=true;
                            if(authorizeExternal(ext,expectedNick,authPackage)){sleep(1800);continue;}
                        }
                        if(!overlayShown){
                            overlayShown=true;
                            String label=Accounts.providerLabel(targetProvider);
                            log("切号：等待人工确认 "+label+" 授权登录（已弹出浮窗提醒）");
                            OverlayNotice.show(service,"请确认 "+label+" 授权账号",
                                "请核对当前账号无误后手动点「同意 / 允许」，登录后助手将自动继续。",
                                ()->service.stopTasks());
                        }
                    }
                }
                sleep(650);
            }
        }finally{
            awaitingExternalAuth=false;nullSince=-1;
            if(overlayShown)OverlayNotice.clearAlert();
        }
        log("切号超时：未能在规定时间内完成登录");
        return false;
    }
}
