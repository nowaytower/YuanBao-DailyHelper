package local.yuanbao.helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.util.DisplayMetrics;
import java.lang.reflect.Proxy;
import java.util.*;
import java.util.function.Consumer;

/** Deterministic replays of the production Engine, including account storage and reporting. */
public class EngineFlowTest {
    static int checks;
    static void ok(boolean value){if(!value)throw new AssertionError("flow check "+(checks+1));checks++;}
    interface Action {void run()throws Exception;}
    static void fails(Action action,String reason)throws Exception{
        try{action.run();throw new AssertionError("Expected "+reason);}
        catch(IllegalStateException e){if(!e.getMessage().contains(reason))throw e;checks++;}
    }

    static final class Store extends Context {
        final Map<String,Object> data=new HashMap<>();
        final Map<String,Object> changes=new HashMap<>();
        final SharedPreferences prefs=(SharedPreferences)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{SharedPreferences.class,SharedPreferences.Editor.class},(self,method,args)->{
            String op=method.getName();
            if(op.equals("getAll"))return new HashMap<>(data);
            if(op.startsWith("get"))return data.getOrDefault(args[0],args[1]);
            if(op.equals("edit"))return self;
            if(op.startsWith("put"))changes.put((String)args[0],args[1]);
            else if(op.equals("remove"))changes.put((String)args[0],null);
            else if(op.equals("apply")){
                changes.forEach((k,v)->{if(v==null)data.remove(k);else data.put(k,v);});
                changes.clear();
            }else throw new AssertionError(op);
            return self;
        });
        @Override public SharedPreferences getSharedPreferences(String name,int mode){return prefs;}
    }

    static class Replay extends Engine {
        final Store store;
        final DisplayMetrics dm=new DisplayMetrics();
        long time;
        Ui page;
        int taps,backs,pulls,ups,altUps,downs;
        boolean reward,stopped;
        final List<String> logs=new ArrayList<>();
        Consumer<String> onAction=label->{};
        Replay(){this(new Store());}
        Replay(Store store){
            super(store,null,0);this.store=store;
            dm.widthPixels=720;dm.heightPixels=1600;dm.density=2;
        }
        @Override long now(){return time;}
        @Override void pause(long ms){time+=ms;}
        @Override void log(String message){logs.add(message);}
        @Override boolean cancelled(){return stopped;}
        @Override boolean unlocked(){return true;}
        @Override String lastActivity(){return "";}
        @Override boolean rewardVisible(){return reward;}
        @Override void clearRewardCache(){}
        @Override Ui snapshot(){return page;}
        @Override DisplayMetrics metrics(){return dm;}
        @Override void back(){if(++backs>50)throw new AssertionError("BACK loop");onAction.accept("BACK");}
        @Override void bringForward(){pulls++;onAction.accept("FOREGROUND");}
        @Override boolean tapNative(Ui.Node n,boolean closing){return false;}
        @Override void swipeUpAlternate()throws Exception{altUps++;swipeUp();}
        @Override boolean tryTap(float x,float y)throws Exception{return gesture(x,y,x,y,65);}
        @Override boolean gesture(float x,float y,float x2,float y2,long ms)throws Exception{
            check();
            if(y!=y2){
                if(y>y2)ups++;else downs++;
                onAction.accept(y>y2?"UP":"DOWN");
            }else{
                taps++;
                String label="unmatched";
                if(page!=null)for(Ui.Node n:page.nodes){
                    Rect r=n.rect;
                    if(x>=r.left&&x<r.right&&y>=r.top&&y<r.bottom)label=n.text.isEmpty()?n.desc:n.text;
                }
                onAction.accept(label);
            }
            return true;
        }
        @Override void input(String value){
            Ui.Node field=page.inputEditor();
            if(field==null)throw new AssertionError("No editor");
            field.text=value;
        }
    }

    static Ui.Node label(Ui page,String text,int top){return UiTest.row(page,null,text,top);}
    static Ui page(String text){Ui page=new Ui();label(page,text,300);return page;}
    static Ui editor(String title){
        Ui u=page(title);
        UiTest.add(u,"","","android.widget.EditText",1300);
        Ui.Node send=UiTest.add(u,"发送","","android.widget.Button",1300);
        send.clickable=true;send.rect=new Rect(550,1300,650,1348);
        return u;
    }

    // The entry snapshot exposes inline fractions. On re-entry WebView flattens
    // the bottom three cards into one parent with separate title and count nodes.
    static class DailyRun extends Replay {
        boolean daily,writing,photo,edit,inline=true,offscreen;
        DailyRun(boolean offscreen){
            this.offscreen=offscreen;
            onAction=this::transition;
            welfarePage();
        }
        void welfarePage(){
            page=page("每日问元宝得积分");
            Ui.Node ask=label(page,daily?"今日已完成":"去提问",360);
            if(offscreen)ask.rect=new Rect(730,360,890,408);
            label(page,"试试大家都在玩的模版 (3/3)",480);
            label(page,"点击查看趣味内容 (1/1)",560);
            Ui.Node group=label(page,"",640);
            card(group,"使用写作能力生成结果","去写作",writing,700);
            card(group,"拍摄题目生成结果","去拍题",photo,910);
            card(group,"使用P图能力生成结果","去P图",edit,1120);
        }
        void card(Ui.Node group,String title,String action,boolean done,int y){
            String count=done?"(1/1)":"(0/1)";
            UiTest.row(page,group,title+(inline?count:""),y);
            if(!inline)UiTest.row(page,group,count,y+50);
            Ui.Node button=UiTest.row(page,group,action,y+100);
            if(action.equals("去拍题")){button.text="";button.desc=action;}
        }
        void transition(String action){
            inline=false;
            switch(action){
                case "UP":case "DOWN":break;
                case "BACK":welfarePage();break;
                case "去提问":page=editor("抽屉页入口");break;
                case "去写作":page=editor("选择写作类型");break;
                case "去拍题":page=page("案例演示");break;
                case "案例演示":
                    page=page("用示例体验 拍单题");
                    UiTest.add(page,"","拍摄","android.view.View",1300);break;
                case "拍摄":page=page("确认");break;
                case "确认":photo=true;welfarePage();break;
                case "去P图":page=page("IP角色");break;
                case "IP角色":page=page("小番茄");break;
                case "小番茄":
                    page=editor("智能P图");label(page,"小番茄",500);label(page,"胶片柔光",800);break;
                case "胶片柔光":page.inputEditor().text="变为胶片柔光";break;
                case "发送":
                    if(page.writingMode())writing=true;
                    else if(page.photoEditor())edit=true;
                    else if(page.chatReady())daily=true;
                    else throw new AssertionError("Unexpected send");
                    welfarePage();break;
                case "":break; // focus composer
                default:throw new AssertionError("Unexpected gesture "+action);
            }
        }
    }

    static void fullRun()throws Exception{
        DailyRun flat=new DailyRun(false);
        flat.inline=false;
        flat.welfarePage();
        Engine.Summary initial=flat.run(true);
        String before=State.report(flat.store);
        ok(initial.completed==2&&initial.skipped==1&&before.contains("2 / 6"));
        for(String name:new String[]{"每日提问","写作主题","拍题案例","P图模板"})
            ok(before.contains(name+"：0/1 · 还差1次"));
        ok(flat.run(false).completed==6&&State.isTodayAllCompleted(flat.store));

        DailyRun clipped=new DailyRun(true);
        Engine.Summary partial=clipped.run(false);
        ok(partial.completed==5&&partial.failed==1&&partial.skipped==1);
        ok(clipped.writing&&clipped.photo&&clipped.edit&&!clipped.daily);
        String report=State.report(clipped.store);
        ok(!report.contains("未能定位任务进度")&&report.contains("越界"));
        DailyRun normal=new DailyRun(false);
        Engine.Summary all=normal.run(false);
        ok(all.failed==0&&all.completed==6&&normal.daily&&normal.writing&&normal.photo&&normal.edit);
        ok(State.isTodayAllCompleted(normal.store));
    }

    static void recovery()throws Exception{
        Replay r=new Replay();
        Ui.Node gone=label(new Ui(),"关闭",300);
        r.page=page("去看看");
        fails(()->r.tap(gone),"目标已消失");
        fails(()->r.tapGesture(gone),"目标已消失");
        r.page=null;
        fails(()->r.tapGesture(gone),"离开前台");
        ok(r.taps==0);
        r.waitPage(4000);
        ok(r.pulls==1);
        Replay outside=new Replay();
        outside.waitPage(4000);
        ok(outside.pulls==0);
        outside.onAction=a->outside.page=page("每日问元宝");
        ok(outside.waitPage(4000)!=null&&outside.pulls==1);

        for(int branch=0;branch<3;branch++){
            Replay stuck=new Replay();
            stuck.page=page("恭喜获得 1500积分");
            label(stuck.page,"返回",50);
            if(branch==1)label(stuck.page,"关闭",1200);
            if(branch==2)stuck.reward=true;
            stuck.waitPage(20000);
            ok(stuck.backs+stuck.taps==3);
            ok(!stuck.dismissOverlays()&&stuck.time<10000);
            fails(()->stuck.tap(stuck.page.either("返回")),"弹窗仍未关闭");
            ok(stuck.backs+stuck.taps==3);
            stuck.reward=false;stuck.page=page("每日问元宝");
            ok(stuck.recoverToHome());
        }
        Replay lost=new Replay();
        lost.page=page("活动详情");
        ok(!lost.recoverToHome()&&lost.backs==7);
        lost.onAction=a->{if(lost.backs==12)lost.page=page("每日问元宝 今日任务");};
        ok(lost.run(true).failed==0&&lost.page.welfare());

        Replay moved=new Replay();
        moved.page=page("使用写作能力生成结果");
        label(moved.page,"去写作",1490);
        moved.onAction=a->moved.page=page("每日问元宝");
        fails(()->moved.tapWelfareAction("去写作",6),"入口消失");
        ok(moved.taps==0);
    }

    static void guardedActions()throws Exception{
        Replay stuck=new Replay();
        stuck.page=page("恭喜获得 1500积分");
        fails(()->stuck.center(false),"弹窗仍未关闭");
        ok(stuck.backs==3&&stuck.taps==0);
        stuck.pressBack();
        ok(stuck.backs==3);
        stuck.reward=true;
        ok(stuck.waitPage(2000)==null&&stuck.backs==3&&stuck.taps==0);
        label(stuck.page,"关闭",1200);
        ok(stuck.waitPage(2000)==null&&stuck.backs==3&&stuck.taps==0);
        stuck.reward=false;
        stuck.page=page("每日问元宝");
        ok(stuck.waitPage(2000)==stuck.page);

        Replay ad=new Replay();
        ad.page=page("恭喜获得 1500积分");
        Ui.Node card=label(ad.page,"立即参与",500);
        card.rect=new Rect(0,400,720,1400);card.clickable=true;
        UiTest.row(ad.page,card,"关闭",550).rect=new Rect(600,550,650,600);
        fails(()->ad.center(false),"弹窗仍未关闭");
        ok(ad.taps==0&&ad.backs==3);
        Replay detail=new Replay();
        detail.page=page("活动详情");
        Ui.Node banner=label(detail.page,"立即参与",500);
        banner.rect=new Rect(0,400,720,1400);banner.clickable=true;
        UiTest.row(detail.page,banner,"关闭",550).rect=new Rect(600,550,650,600);
        detail.pressBack();
        ok(detail.backs==1&&detail.taps==0);

        class BitmapReplay extends Replay {
            long sampledAt=-1250;
            boolean cached;
            int samples;
            @Override boolean rewardVisible(){
                if(time-sampledAt<1250)return cached;
                sampledAt=time;samples++;
                return cached=true;
            }
            @Override void clearRewardCache(){cached=false;}
        }
        BitmapReplay bitmap=new BitmapReplay();
        bitmap.page=page("每日问元宝");
        label(bitmap.page,"去提问",500);
        fails(()->bitmap.center(false),"弹窗仍未关闭");
        ok(bitmap.taps==1&&bitmap.backs==2&&bitmap.samples==4);
        fails(()->bitmap.tap(bitmap.page.either("去提问")),"弹窗仍未关闭");
        ok(bitmap.taps==1&&bitmap.backs==2);
        BitmapReplay shortWait=new BitmapReplay();
        shortWait.page=page("每日问元宝");
        ok(shortWait.waitPage(1000)==null&&shortWait.samples==4&&shortWait.taps==1);
        BitmapReplay changed=new BitmapReplay(){
            @Override boolean rewardVisible(){
                page=page("每日问元宝得积分");
                return super.rewardVisible();
            }
        };
        changed.page=page("每日问元宝");
        ok(changed.waitPage(4000)==null&&changed.samples==4&&changed.taps==0);

        Replay auth=new Replay();
        auth.page=page("腾讯元宝申请使用");
        label(auth.page,"当前账号：乙",500);
        label(auth.page,"甲",650);
        label(auth.page,"允许",1100).clickable=true;
        ok(!auth.authorizeExternal(auth.page,"甲","com.tencent.mm")&&auth.taps==0);
    }

    static Ui scrollPage(int i){
        Ui u=new Ui();
        for(int j=0;j<12;j++)label(u,"固定"+j,j*30);
        label(u,"每日问元宝",400);
        label(u,"第"+i+"屏",650);
        if(i==5)label(u,"使用P图能力生成结果 (2/3)",900);
        return u;
    }
    static Ui fixedHeader(int step){
        Ui u=new Ui();
        label(u,"兑换商城",80);label(u,"奖品记录",120);label(u,"规则",160);
        label(u,"每日问元宝",250);label(u,"今日已完成",300);
        label(u,"试试大家都在玩的模版 (3/3)",400);
        label(u,"点击查看趣味内容 (1/1)",500);
        label(u,"使用写作能力生成结果 (1/1)",600);
        label(u,"拍摄题目生成结果 (1/1)",700);
        label(u,"普通卡片"+step,850);
        if(step>=4)label(u,"使用P图能力生成结果 (0/1)",1000);
        label(u,"底部导航",1500);
        return u;
    }
    static void scanning()throws Exception{
        Replay moving=new Replay();
        moving.page=fixedHeader(0);
        moving.onAction=a->moving.page=fixedHeader(Math.min(moving.ups,4));
        Engine.TaskInfo last=moving.scanWelfare().get("photo_edit");
        ok(moving.ups==6&&last.present&&last.done==0&&last.total==1);
        moving.ups=0;moving.page=fixedHeader(0);
        Engine.Summary partial=moving.run(false);
        ok(partial.scanComplete&&partial.completed==5&&partial.failed==1&&partial.skipped==1);
        ok(!TaskService.shouldMarkAutoDone(true,false,partial));
        Replay r=new Replay();
        r.page=scrollPage(0);
        r.onAction=a->r.page=scrollPage(r.ups);
        Engine.TaskInfo info=r.scanWelfare().get("photo_edit");
        ok(info.present&&info.done==2&&info.total==3&&r.ups==10);
        r.page=scrollPage(0);r.ups=0;
        ok(r.locateProgress("photo_edit")[0]==2&&r.ups==5);
        r.page=scrollPage(0);r.ups=0;
        r.onAction=a->{if(r.ups>=2)r.page=scrollPage(5);};
        ok(r.scanWelfare().get("photo_edit").present);
        Replay empty=new Replay();
        empty.page=page("当日凌晨0点更新任务");
        fails(()->empty.run(false),"未识别到任何任务");
        ok(empty.backs==1&&!empty.store.data.containsKey("auto_done"));
        Replay one=new Replay();
        one.page=page("点击查看趣味内容");
        label(one.page,"趣味卡片",450).clickable=true;
        Engine.TaskInfo single=new Engine.TaskInfo();single.present=true;
        ok(!one.runCounted("fun",single)&&one.taps==1);
        Replay camera=new Replay();
        camera.page=page("拍摄题目生成结果");
        UiTest.add(camera.page,"","去拍题","android.view.View",500);
        camera.onAction=a->{
            if(a.equals("去拍题"))camera.page=page("案例演示");
            else if(a.equals("案例演示"))camera.page=null;
        };
        fails(camera::photo,"拍题案例页未打开");
        ok(camera.taps==2);
        Replay wrongPage=new Replay();
        wrongPage.page=page("使用写作能力生成结果");
        label(wrongPage.page,"去写作",450);
        wrongPage.onAction=a->wrongPage.page=editor("活动详情");
        fails(()->wrongPage.writing(0),"未进入写作页");
        ok(wrongPage.page.inputEditor().text.isEmpty());
        DailyRun unsent=new DailyRun(false);
        unsent.onAction=a->{if(!a.equals("发送"))unsent.transition(a);};
        fails(unsent::runDaily,"未确认草稿已提交");
        ok(!unsent.daily);
    }

    static void completionPolicy()throws Exception{
        for(boolean persistent:new boolean[]{true,false}){
            Replay r=new Replay();
            State.saveTaskValue(r.store,"","writing","写作主题：0/1");
            r.page=page("点击查看趣味内容 (1/1)");
            label(r.page,"每日问元宝 今日已完成",190);
            label(r.page,"今日已完成",245);
            Ui first=r.page;
            r.onAction=a->{
                if(a.equals("UP")&&(persistent||r.ups==1))r.page=null;
                if(a.equals("FOREGROUND")){
                    r.page=first;
                    if(!persistent)label(first,"使用写作能力生成结果 (1/1)",550);
                }
            };
            Engine.Summary result=r.run(false);
            ok(r.pulls==1&&r.ups>=2);
            if(persistent){
                ok(!result.scanComplete&&result.failed>0&&result.skipped==0);
                ok(TaskService.reportReason(false,result).contains("扫描不完整"));
                ok(State.taskValue(r.store,"","writing").equals("写作主题：0/1"));
                ok(!TaskService.shouldMarkAutoDone(true,false,result));
            }else{
                ok(result.scanComplete&&result.failed==0&&result.completed==3);
                ok(TaskService.shouldMarkAutoDone(true,false,result));
                ok(!TaskService.shouldMarkAutoDone(false,false,result));
                ok(!TaskService.shouldMarkAutoDone(true,true,result));
            }
        }
        Engine.Summary empty=new Engine.Summary();
        empty.scanComplete=true;empty.skipped=Rules.IDS.length;
        ok(!TaskService.shouldMarkAutoDone(true,false,empty));
        ok(!TaskService.shouldMarkAutoDone(true,false,null));
        Replay moving=new Replay();
        moving.page=scrollPage(0);
        moving.onAction=a->moving.page=scrollPage(moving.ups);
        Engine.Summary limited=moving.run(false);
        ok(limited.scanComplete&&!TaskService.shouldMarkAutoDone(true,false,limited));
        ok(State.taskValue(moving.store,"","writing").contains("今日无此任务"));

        DailyRun dual=new DailyRun(false){
            @Override boolean switchToAccount(String provider){return false;}
        };
        Accounts.registerOrUpdate(dual.store,"wx","甲","");
        Accounts.registerOrUpdate(dual.store,"qq","乙","");
        Accounts.setDualSwitchEnabled(dual.store,true);
        label(dual.page,"Hi，甲",100);
        Engine.Summary result=dual.run(false);
        ok(result.completed==6&&result.failed==1);
        ok(!TaskService.shouldMarkAutoDone(true,false,result));
        String body=TaskService.reportReason(false,result)+"\n"+State.report(dual.store);
        ok(body.contains("第二账号（QQ）切换失败，未执行该账号任务")&&body.contains("6 / 6"));
        ok(!body.contains("有 1 项")&&!body.contains("全部核验完成"));
    }

    static void isolation()throws Exception{
        Replay timeout=new Replay(){
            @Override boolean runDaily()throws Exception{sleep(181000);return false;}
        };
        timeout.page=page("每日问元宝");
        label(timeout.page,"去提问",350);
        label(timeout.page,"点击查看趣味内容 (1/1)",600);
        Engine.Summary summary=timeout.run(false);
        ok(summary.failed==1&&summary.completed==1);
        ok(State.taskValue(timeout.store,"","daily").contains("超时"));
        ok(State.isTaskCompletedValue(State.taskValue(timeout.store,"","fun")));

        Replay dual=new Replay(){
            @Override boolean switchToAccount(String provider){return false;}
        };
        Accounts.registerOrUpdate(dual.store,"wx","甲","");
        Accounts.registerOrUpdate(dual.store,"qq","乙","");
        Accounts.setDualSwitchEnabled(dual.store,true);
        dual.page=page("Hi，甲");
        label(dual.page,"点击查看趣味内容 (1/1)",600);
        Engine.Summary switched=dual.run(false);
        ok(switched.completed==1&&switched.failed==1);
        ok(State.isTaskCompletedValue(State.taskValue(dual.store,"wx","fun")));
        ok(State.taskValue(dual.store,"qq","fun").equals("待检查"));

        Replay pinned=new Replay(){
            @Override boolean runDaily(){
                Accounts.setActiveId(store,"qq");
                return true;
            }
        };
        Accounts.registerOrUpdate(pinned.store,"wx","甲","");
        Accounts.registerOrUpdate(pinned.store,"qq","乙","");
        pinned.page=page("Hi，甲");
        label(pinned.page,"每日问元宝",350);
        label(pinned.page,"去提问",400);
        label(pinned.page,"点击查看趣味内容 (1/1)",500);
        ok(pinned.run(false).completed==2);
        ok(Accounts.get(pinned.store,"wx").todayDone==2&&Accounts.get(pinned.store,"qq").todayDone==0);
        ok(State.taskValue(pinned.store,"qq","daily").equals("待检查"));
        ok(State.isTaskCompletedValue(State.taskValue(pinned.store,"wx","daily")));

        Replay staleAccount=new Replay();
        Accounts.registerOrUpdate(staleAccount.store,"wx","旧账号","");
        ok(staleAccount.syncCurrentAccount("").isEmpty());
        staleAccount.stopped=true;
        fails(()->staleAccount.tap(label(new Ui(),"去提问",400)),"已停止运行");
        ok(staleAccount.taps==0);
    }

    static void unknownAccounts()throws Exception{
        Replay conflict=new Replay();
        Accounts.registerOrUpdate(conflict.store,"wx","甲","");
        State.saveTaskValue(conflict.store,"wx","daily","每日提问：已完成");
        State.setAutoRedeemEnabled(conflict.store,true);
        State.setRedeemItems(conflict.store,Collections.singleton("5元话费券"));
        Accounts.registerOrUpdate(conflict.store,"qq","乙","");
        conflict.page=page("福利中心");
        label(conflict.page,"创建分组",400);
        Ui.Node greeting=label(conflict.page,"Hi，甲",100);
        UiTest.add(conflict.page,"","头像","android.view.View",1200).rect=new Rect(50,1200,120,1270);
        label(conflict.page,"丙",1210).rect=new Rect(150,1210,390,1258);
        fails(()->conflict.run(false),"首页与侧边栏昵称不符");
        greeting.visible=false;
        fails(()->conflict.run(false),"无法唯一确认侧边栏账号");
        ok(conflict.taps==0&&conflict.backs==0&&Accounts.activeId(conflict.store).equals("qq"));
        ok(State.taskValue(conflict.store,"wx","daily").equals("每日提问：已完成"));
        for(String scenario:new String[]{"第三账号","同名","双绑定"}){
            Replay r=new Replay();
            boolean same=scenario.equals("同名"),both=scenario.equals("双绑定");
            Accounts.registerOrUpdate(r.store,"wx","甲","");
            State.saveTaskValue(r.store,"wx","daily","每日提问：已完成");
            State.setAutoRedeemEnabled(r.store,true);
            State.setRedeemItems(r.store,Collections.singleton("5元话费券"));
            Accounts.registerOrUpdate(r.store,"qq",same?"甲":"乙","");
            String prior=Accounts.activeId(r.store);
            r.page=page("福利中心");
            label(r.page,"创建分组",400);
            label(r.page,"设置",500);
            if(!both)label(r.page,same?"Hi，甲":"Hi，丙",100);
            r.onAction=a->{
                switch(a){
                    case "设置":r.page=page("账号设置");break;
                    case "账号设置":
                        r.page=page("账号设置");
                        label(r.page,"绑定账号",400);
                        label(r.page,"微信 丙",500);
                        if(both)label(r.page,"QQ 乙",650);
                        break;
                    case "BACK":r.page=page("点击查看趣味内容 (1/1)");break;
                    default:throw new AssertionError("Unauthorized action "+a);
                }
            };
            fails(()->r.run(false),same?"昵称相同":"无法确认当前账号");
            ok(r.taps==(same?0:2)&&Accounts.activeId(r.store).equals(prior));
            ok(State.taskValue(r.store,"wx","daily").equals("每日提问：已完成"));
            ok(State.taskValue(r.store,"wx","fun").equals("待检查"));
            ok(State.lastRedeemSummary(r.store).isEmpty());
        }
    }

    static void redemption()throws Exception{
        for(String sibling:new String[]{"所需积分：200000","20万积分","15元话费券 10万积分","所需积分：150,"}){
            Replay r=new Replay();
            State.setAutoRedeemEnabled(r.store,true);
            State.setRedeemItems(r.store,Collections.singleton("5元话费券"));
            r.page=page("全部商品");
            label(r.page,"我的积分 300000",120);
            label(r.page,"5元话费券",600);
            label(r.page,"兑换",700);
            r.onAction=a->{
                if(a.equals("兑换"))r.page=sibling.endsWith(",")?UiTest.splitDrawer(sibling,"500积分"):UiTest.layeredDrawer(sibling);
                else if(!a.equals("BACK"))throw new AssertionError("Unsafe confirmation "+a);
            };
            r.runAutoRedeem();
            ok(r.taps==1&&State.lastRedeemSummary(r.store).contains("确认信息不符"));
        }
        for(String drawer:new String[]{"15元话费券","5元话费券","正确商品"}){
            Replay r=new Replay();
            State.setAutoRedeemEnabled(r.store,true);
            State.setRedeemItems(r.store,Collections.singleton("5元话费券"));
            r.page=page("全部商品");
            label(r.page,"我的积分 300000",120);
            label(r.page,"5元话费券",600);
            label(r.page,"兑换",700);
            boolean safe=drawer.equals("正确商品");
            r.onAction=a->{
                if(a.equals("兑换")){
                    r.page=page(safe?"5元话费券":drawer);
                    label(r.page,safe?"10万积分":"20万积分",800);
                    label(r.page,"立即兑换",1200);
                }else if(a.equals("立即兑换")){
                    if(!safe)throw new AssertionError("wrong product or price");
                    r.page=page("去使用");
                }else if(a.equals("去使用"))r.page=page("订单详情");
            };
            r.runAutoRedeem();
            ok(r.taps==(safe?3:1));
            ok(State.lastRedeemSummary(r.store).contains(safe?"成功兑换":"确认信息不符"));
        }
    }

    static void reports(){
        Store store=new Store();
        State.saveTaskValue(store,"","daily","每日提问：未完成（0/1（去提问未进入可输入的聊天页））");
        State.saveTaskValue(store,"","same_template","同款模版：已完成");
        State.saveTaskValue(store,"","fun","趣味问答：已完成");
        State.saveTaskValue(store,"","experience","体验功能：今日无此任务（已跳过）");
        State.saveTaskValue(store,"","writing","写作主题：未完成（页面显示已完成 1/1）");
        State.saveTaskValue(store,"","photo_question","拍题案例：0/1");
        State.saveTaskValue(store,"","photo_edit","P图模板：尚未完成");
        State.saveTaskValue(store,"","mistake_record","错题录题：今日无此任务（已跳过）");
        State.setLastPoints(store,3000);
        ok(Accounts.registerOrUpdate(store,"wx","天之骄子","").accepted);
        Accounts.Profile p=Accounts.get(store,"wx");
        ok(p.todayDone==2&&p.todayTotal==6&&p.lastPoints==3000);
        String report=State.report(store);
        ok(report.contains("2 / 6")&&report.contains("0/1 · 未完成（去提问未进入可输入的聊天页）"));
        ok(report.contains("0/1 · 还差1次")&&report.contains("写作主题：未完成"));
        ok(!State.isTaskCompletedValue("尚未完成（已完成 1/1）"));
        ok(!State.isTodayAllCompleted(store));
        Accounts.deleteSlot(store,"wx");
        ok(State.lastPoints(store)==-1&&State.taskValue(store,"","fun").equals("待检查"));
        Accounts.registerOrUpdate(store,"qq","其他用户","");
        ok(Accounts.get(store,"qq").todayTotal==0&&State.lastPoints(store)==-1);
    }

    static void pr2ReviewFixes()throws Exception{
        // 1. Single-slot nickname mismatch should still run daily tasks cleanly while skipping auto-redeem.
        Replay single=new Replay(){
            @Override void runAutoRedeem(){throw new AssertionError("Should skip auto-redeem on single-slot mismatch");}
        };
        Accounts.registerOrUpdate(single.store,"wx","旧昵称","");
        Accounts.setAutoRedeemFor(single.store,"wx",true);
        single.page=page("Hi，改名后的昵称");
        label(single.page,"每日问元宝",300);
        label(single.page,"今日已完成",340);
        label(single.page,"试试大家都在玩的模版 (3/3)",420);
        label(single.page,"点击查看趣味内容 (1/1)",500);
        label(single.page,"使用写作能力生成结果 (1/1)",580);
        label(single.page,"拍摄题目生成结果 (1/1)",660);
        label(single.page,"使用P图能力生成结果 (1/1)",740);
        Engine.Summary singleRes=single.run(false);
        ok(singleRes.scanComplete&&singleRes.completed==6&&singleRes.failed==0);

        // 2. Five-task scan hitting bottom at step 4 and repeating at step 5 (unchanged == 1) should succeed with skipped=1.
        Replay fiveTasks=new Replay();
        fiveTasks.onAction=a->{
            int step=Math.min(fiveTasks.ups,4);
            Ui u=new Ui();
            label(u,"兑换商城",80);label(u,"奖品记录",120);label(u,"规则",160);
            label(u,"每日问元宝",250);label(u,"今日已完成",300);
            label(u,"试试大家都在玩的模版 (3/3)",400);
            label(u,"点击查看趣味内容 (1/1)",500);
            label(u,"使用写作能力生成结果 (1/1)",600);
            label(u,"卡片"+step,750);
            if(step>=4)label(u,"拍摄题目生成结果 (1/1)",900);
            fiveTasks.page=u;
        };
        fiveTasks.onAction.accept("INIT");
        Engine.Summary fiveRes=fiveTasks.run(true);
        ok(fiveRes.scanComplete&&fiveRes.completed==5&&fiveRes.skipped==2&&fiveRes.failed==0&&fiveTasks.ups==6);

        // 3. writing(): succeeds even if tapping topic hides "选择写作类型" offscreen while EditText remains active.
        Replay writeShift=new Replay();
        writeShift.page=page("使用写作能力生成结果");
        label(writeShift.page,"去写作",450);
        writeShift.onAction=a->{
            if(a.equals("去写作")){
                Ui w=page("选择写作类型");
                label(w,"请输入你要写的主题",1100);
                writeShift.page=w;
            }else if(a.equals("请输入你要写的主题")){
                Ui focused=editor("写作编辑页");
                focused.inputEditor().focused=true;
                writeShift.page=focused;
            }
        };
        writeShift.writing(0);
        ok(writeShift.taps==3);

        // 4. pressBack(): taps safe unlabeled top-left close icon when GLOBAL_ACTION_BACK leaves page unchanged.
        Replay iconBack=new Replay();
        iconBack.page=page("活动推广页");
        Ui.Node corner=UiTest.add(iconBack.page,"","","android.widget.ImageView",80);
        corner.clickable=true;
        corner.rect=new Rect(20,80,100,160);
        iconBack.pressBack();
        ok(iconBack.backs==1&&iconBack.taps==1);
    }

    static void growthCenter297()throws Exception{
        class GrowthRun extends Replay {
            boolean daily,fun,writing,photo,edit;
            int step=0;
            GrowthRun(){
                dm.widthPixels=1080;dm.heightPixels=2400;dm.density=3;
                renderChatHome();
                onAction=this::handle;
            }
            void renderChatHome(){
                step=0;
                page=new Ui();
                UiTest.add(page,"","抽屉页入口","android.view.View",120);
                UiTest.add(page,"","新建对话","android.view.View",120);
                UiTest.add(page,"","","android.widget.EditText",2150);
                label(page,"成长中心",2050);
            }
            void renderGrowth(boolean scrolled){
                step=scrolled?1:0;
                page=new Ui();
                label(page,"规则",120);
                label(page,"25000",490).rect=new Rect(160,490,320,545);
                label(page,"奖品记录",490).rect=new Rect(500,490,660,545);
                label(page,"兑换商城",490).rect=new Rect(740,490,940,545);
                if(!scrolled){
                    label(page,"问元宝得积分",670);
                    label(page,"倒计时3天 | 签到提醒",740);
                    label(page,daily?"今日已完成":"去提问",690).rect=new Rect(810,690,990,760);
                    label(page,"趣问元宝得积分",1130);
                    label(page,"点击查看趣味内容 ("+(fun?"1/1":"0/1")+")",1130);
                    label(page,"去提问",1490).rect=new Rect(200,1490,350,1545);
                    label(page,"探索更多任务",1860);
                    label(page,"当日凌晨0点更新任务",1860);
                }else{
                    label(page,"探索更多任务",320);
                    label(page,"当日凌晨0点更新任务",320);
                    label(page,"邀2名新用户得奖励",520);
                    label(page,"去邀请",540);
                    label(page,"使用写作能力生成结果，已完成 ("+(writing?"1/1":"0/1")+")",820);
                    label(page,"去写作",840);
                    label(page,"拍摄题目生成结果，已完成 ("+(photo?"1/1":"0/1")+")",1080);
                    UiTest.add(page,"","去拍题","android.view.View",1100);
                    label(page,"使用P图能力生成结果，已完成 ("+(edit?"1/1":"0/1")+")",1340);
                    label(page,"去P图",1360);
                }
            }
            void handle(String action){
                switch(action){
                    case "UP":renderGrowth(true);break;
                    case "DOWN":renderGrowth(false);break;
                    case "BACK":renderGrowth(false);break;
                    case "成长中心":renderGrowth(false);break;
                    case "去提问":
                        if(page.welfare()&&step==0){
                            // Distinguish daily ask (no learning turn needed) vs fun card: fun triggers after daily is done.
                            if(!daily){page=editor("抽屉页入口");}
                            else{page=editor("抽屉页入口");page.inputEditor().text="预填趣味问题";}
                        }else{page=editor("抽屉页入口");}
                        break;
                    case "去写作":page=editor("选择写作类型");break;
                    case "去拍题":page=page("案例演示");break;
                    case "案例演示":
                        page=page("用示例体验 拍单题");
                        UiTest.add(page,"","拍摄","android.view.View",1800);break;
                    case "拍摄":page=page("确认");break;
                    case "确认":photo=true;renderGrowth(false);break;
                    case "去P图":page=page("IP角色");break;
                    case "IP角色":page=page("小番茄");break;
                    case "小番茄":
                        page=editor("智能P图");label(page,"小番茄",500);label(page,"胶片柔光",1200);break;
                    case "胶片柔光":page.inputEditor().text="变为胶片柔光";break;
                    case "发送":
                        if(page.writingMode())writing=true;
                        else if(page.photoEditor())edit=true;
                        else if(page.chatReady()){
                            if(!daily)daily=true;else fun=true;
                        }else throw new AssertionError("Unexpected send");
                        renderGrowth(false);break;
                    case "":break;
                    default:throw new AssertionError("Unexpected gesture "+action);
                }
            }
        }
        GrowthRun run=new GrowthRun();
        Engine.Summary res=run.run(false);
        ok(res.scanComplete&&res.completed==5&&res.skipped==2&&res.failed==0);
        ok(run.daily&&run.fun&&run.writing&&run.photo&&run.edit);
        ok(State.lastPoints(run.store)==25000);
        ok(State.taskValue(run.store,"","same_template").contains("今日无此任务"));
        ok(State.isTodayAllCompleted(run.store));

        // 1) Real 2.97.0 drawer: bare "10000" price + "每天限兑换1次" persisting 1 frame after tap.
        int[] waitFrames={0};
        boolean[] waitingResult={false};
        Replay mallRun=new Replay(){
            @Override Ui snapshot(){
                if(waitingResult[0]&&waitFrames[0]++>=1){waitingResult[0]=false;page=page("去使用");}
                return super.snapshot();
            }
        };
        mallRun.dm.widthPixels=1080;mallRun.dm.heightPixels=2400;mallRun.dm.density=3;
        State.setAutoRedeemEnabled(mallRun.store,true);
        State.setRedeemItems(mallRun.store,Collections.singleton("QQ超级会员1天卡"));
        mallRun.page=new Ui();
        Ui.Node mRoot=label(mallRun.page,"",0);
        UiTest.row(mallRun.page,mRoot,"全部商品",260);
        UiTest.row(mallRun.page,mRoot,"兑换商城",180);
        UiTest.row(mallRun.page,mRoot,"43000",200).rect=new Rect(820,180,980,240);
        UiTest.row(mallRun.page,mRoot,"QQ超级会员1天卡",1400).rect=new Rect(100,1400,450,1460);
        UiTest.row(mallRun.page,mRoot,"兑换",1550).rect=new Rect(150,1550,350,1640);
        mallRun.onAction=a->{
            if(a.equals("兑换")){
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                Ui.Node bg=UiTest.row(dr,r,"",100);
                UiTest.row(dr,bg,"全部商品",120);
                UiTest.row(dr,bg,"兑换",360);
                Ui.Node sh=UiTest.row(dr,r,"",780);
                UiTest.row(dr,sh,"QQ超级会员1天卡",1160);
                UiTest.row(dr,sh,"每天限兑换1次",1230);
                UiTest.row(dr,sh,"10000",1300);
                UiTest.row(dr,sh,"使用规则",1450);
                UiTest.row(dr,sh,"立即兑换",2070).clickable=true;
                mallRun.page=dr;
            }else if(a.equals("立即兑换")){
                waitingResult[0]=true;
            }else if(a.equals("去使用")){
                mallRun.page=page("订单详情");
            }
        };
        mallRun.runAutoRedeem();
        ok(mallRun.taps==3&&State.lastRedeemSummary(mallRun.store).contains("成功兑换"));

        // 2) checkMallStatus with 2 items: BACK exits mall after item 1 -> re-opens mall and finds item 2; also test unlabeled X.
        Set<String> both=new LinkedHashSet<>(Arrays.asList("QQ超级会员1天卡","QQ超级会员3天卡"));
        java.util.function.Supplier<Ui> mallTop=()->{
            Ui u=new Ui();
            Ui.Node r=label(u,"",0);
            UiTest.row(u,r,"全部商品",260);
            UiTest.row(u,r,"兑换商城",180);
            UiTest.row(u,r,"37000",200).rect=new Rect(820,180,980,240);
            UiTest.row(u,r,"QQ超级会员1天卡",1400).rect=new Rect(100,1400,450,1460);
            UiTest.row(u,r,"兑换",1550).rect=new Rect(150,1550,350,1640);
            return u;
        };
        java.util.function.Supplier<Ui> mallSecond=()->{
            Ui u=new Ui();
            Ui.Node r=label(u,"",0);
            UiTest.row(u,r,"全部商品",260);
            UiTest.row(u,r,"兑换商城",180);
            UiTest.row(u,r,"37000",200).rect=new Rect(820,180,980,240);
            UiTest.row(u,r,"QQ超级会员3天卡",1400).rect=new Rect(100,1400,450,1460);
            UiTest.row(u,r,"兑换",1550).rect=new Rect(150,1550,350,1640);
            return u;
        };
        java.util.function.Supplier<Ui> growthHome=()->{
            Ui u=page("成长中心");
            label(u,"每日问元宝",250);label(u,"今日已完成",300);label(u,"规则",160);
            UiTest.row(u,null,"兑换商城",180).rect=new Rect(420,160,640,220);
            return u;
        };
        Replay checkRun=new Replay();
        checkRun.dm.widthPixels=1080;checkRun.dm.heightPixels=2400;checkRun.dm.density=3;
        State.setRedeemItems(checkRun.store,both);
        checkRun.page=mallTop.get();
        checkRun.onAction=a->{
            if(a.equals("兑换")&&checkRun.page!=null){
                String card=checkRun.page.contains("QQ超级会员3天卡")?"QQ超级会员3天卡":"QQ超级会员1天卡";
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,card,1160);
                UiTest.row(dr,r,card.contains("3天")?"30000":"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                checkRun.page=dr;
            }else if(a.equals("BACK")){
                checkRun.page=growthHome.get();
            }else if(a.equals("兑换商城")||a.equals("DOWN")){
                checkRun.page=mallTop.get();
            }else if(a.equals("UP")){
                checkRun.page=mallSecond.get();
            }
        };
        checkRun.checkMallStatus();
        String cs=State.lastRedeemSummary(checkRun.store);
        ok(cs.contains("QQ超级会员1天卡(可兑换)")&&cs.contains("QQ超级会员3天卡(可兑换)"));

        Replay xRun=new Replay();
        xRun.dm.widthPixels=1080;xRun.dm.heightPixels=2400;xRun.dm.density=3;
        State.setRedeemItems(xRun.store,both);
        xRun.page=mallTop.get();
        xRun.onAction=a->{
            if(a.equals("兑换")&&xRun.page!=null){
                String card=xRun.page.contains("QQ超级会员3天卡")?"QQ超级会员3天卡":"QQ超级会员1天卡";
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,card,1160);
                UiTest.row(dr,r,card.contains("3天")?"30000":"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                Ui.Node x=UiTest.row(dr,r,"",1020);
                x.clickable=true;x.rect=new Rect(940,1020,1020,1100);
                xRun.page=dr;
            }else if(a.isEmpty()||a.equals("unmatched")||a.equals("UP")){
                xRun.page=mallSecond.get();
            }
        };
        xRun.checkMallStatus();
        String xs=State.lastRedeemSummary(xRun.store);
        ok(xRun.backs==0&&xs.contains("QQ超级会员1天卡(可兑换)")&&xs.contains("QQ超级会员3天卡(可兑换)"));

        // 3) "去使用" popup with rewardVisible=true must NOT be dismissed by dismissOverlays().
        Replay guardRun=new Replay();
        guardRun.dm.widthPixels=1080;guardRun.dm.heightPixels=2400;guardRun.dm.density=3;
        State.setAutoRedeemEnabled(guardRun.store,true);
        State.setRedeemItems(guardRun.store,Collections.singleton("QQ超级会员1天卡"));
        guardRun.page=mallTop.get();
        guardRun.onAction=a->{
            if(a.equals("兑换")){
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,"QQ超级会员1天卡",1160);
                UiTest.row(dr,r,"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                guardRun.page=dr;
            }else if(a.equals("立即兑换")){
                Ui pop=new Ui();
                UiTest.row(pop,null,"全部商品",260).rect=new Rect(40,260,300,320);
                UiTest.row(pop,null,"兑换成功",1120).rect=new Rect(360,1100,720,1160);
                Ui.Node ub=UiTest.row(pop,null,"去使用",1420);
                ub.clickable=true;ub.rect=new Rect(300,1400,780,1500);
                guardRun.reward=true;
                guardRun.page=pop;
            }else if(a.equals("去使用")){
                guardRun.reward=false;
                Ui ord=page("订单详情");
                UiTest.row(ord,null,"立即使用",1600).rect=new Rect(300,1580,780,1680);
                guardRun.page=ord;
            }else if(a.equals("立即使用")){
                guardRun.page=page("已使用");
            }
        };
        guardRun.runAutoRedeem();
        ok(guardRun.backs==1&&State.lastRedeemSummary(guardRun.store).contains("成功兑换 QQ超级会员1天卡"));

        // 4) tapNative fallback when gesture on "去使用" is ignored -> completes order & advances to item 2.
        int[] useNowGestures={0},nativeClicks={0};
        Replay fallbackRun=new Replay(){
            @Override boolean tapNative(Ui.Node n,boolean closing){
                if(n!=null&&("去使用".equals(n.text)||"去使用".equals(n.desc))){
                    nativeClicks[0]++;
                    Ui ord=page("订单详情");
                    UiTest.row(ord,null,"立即使用",1600).rect=new Rect(300,1580,780,1680);
                    page=ord;
                    return true;
                }
                return false;
            }
        };
        fallbackRun.dm.widthPixels=1080;fallbackRun.dm.heightPixels=2400;fallbackRun.dm.density=3;
        State.setAutoRedeemEnabled(fallbackRun.store,true);
        State.setRedeemItems(fallbackRun.store,both);
        fallbackRun.page=mallTop.get();
        fallbackRun.onAction=a->{
            if(a.equals("兑换")&&fallbackRun.page!=null){
                String card=fallbackRun.page.contains("QQ超级会员3天卡")?"QQ超级会员3天卡":"QQ超级会员1天卡";
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,card,1160);
                UiTest.row(dr,r,card.contains("3天")?"30000":"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                fallbackRun.page=dr;
            }else if(a.equals("立即兑换")){
                Ui pop=new Ui();
                UiTest.row(pop,null,"全部商品",260).rect=new Rect(40,260,300,320);
                UiTest.row(pop,null,"兑换成功",1120).rect=new Rect(360,1100,720,1160);
                Ui.Node ub=UiTest.row(pop,null,"去使用",1420);
                ub.clickable=true;ub.rect=new Rect(300,1400,780,1500);
                fallbackRun.page=pop;
            }else if(a.equals("去使用")){
                useNowGestures[0]++;
            }else if(a.equals("立即使用")){
                fallbackRun.page=page("已使用");
            }else if(a.equals("BACK")||a.equals("UP")){
                fallbackRun.page=mallSecond.get();
            }else if(a.equals("DOWN")){
                fallbackRun.page=mallTop.get();
            }
        };
        fallbackRun.runAutoRedeem();
        String fs=State.lastRedeemSummary(fallbackRun.store);
        ok(useNowGestures[0]>=1&&nativeClicks[0]==2&&fs.contains("QQ超级会员1天卡")&&fs.contains("QQ超级会员3天卡"));

        // 5) Unresponsive "去使用" + stuck modal over mall: stops with ups==0 and 0 taps on 3-day card.
        boolean[] touchedSecondCard={false};
        Replay stuckRun=new Replay();
        stuckRun.dm.widthPixels=1080;stuckRun.dm.heightPixels=2400;stuckRun.dm.density=3;
        State.setAutoRedeemEnabled(stuckRun.store,true);
        State.setRedeemItems(stuckRun.store,both);
        stuckRun.page=mallTop.get();
        stuckRun.onAction=a->{
            if(a.equals("兑换")){
                if(stuckRun.page!=null&&stuckRun.page.contains("QQ超级会员3天卡"))touchedSecondCard[0]=true;
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,"QQ超级会员1天卡",1160);
                UiTest.row(dr,r,"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                stuckRun.page=dr;
            }else if(a.equals("立即兑换")){
                Ui pop=new Ui();
                UiTest.row(pop,null,"全部商品",260).rect=new Rect(40,260,300,320);
                UiTest.row(pop,null,"QQ超级会员3天卡",1400).rect=new Rect(100,1400,450,1460);
                UiTest.row(pop,null,"兑换",1550).rect=new Rect(150,1550,350,1640);
                UiTest.row(pop,null,"兑换成功",1120).rect=new Rect(360,1100,720,1160);
                Ui.Node ub=UiTest.row(pop,null,"去使用",1420);
                ub.clickable=true;ub.rect=new Rect(300,1400,780,1500);
                stuckRun.page=pop;
            }
        };
        stuckRun.runAutoRedeem();
        ok(stuckRun.ups==0&&!touchedSecondCard[0]&&State.lastRedeemSummary(stuckRun.store).contains("QQ超级会员1天卡"));

        // 6) Exact 13:17:56 MuMu case: "去使用" popup over "全部商品" WITHOUT "兑换成功" wording and with "立即兑换" still in DOM.
        Replay noSuccessLabelRun=new Replay();
        noSuccessLabelRun.dm.widthPixels=1080;noSuccessLabelRun.dm.heightPixels=2400;noSuccessLabelRun.dm.density=3;
        State.setAutoRedeemEnabled(noSuccessLabelRun.store,true);
        State.setRedeemItems(noSuccessLabelRun.store,Collections.singleton("QQ超级会员1天卡"));
        noSuccessLabelRun.page=mallTop.get();
        noSuccessLabelRun.onAction=a->{
            if(a.equals("兑换")){
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,"QQ超级会员1天卡",1160);
                UiTest.row(dr,r,"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                noSuccessLabelRun.page=dr;
            }else if(a.equals("立即兑换")){
                Ui pop=new Ui();
                UiTest.row(pop,null,"全部商品",260).rect=new Rect(40,260,300,320);
                UiTest.row(pop,null,"立即兑换",2070).clickable=true;
                Ui.Node ub=UiTest.row(pop,null,"去使用",1420);
                ub.clickable=true;ub.rect=new Rect(300,1400,780,1500);
                noSuccessLabelRun.page=pop;
            }else if(a.equals("去使用")){
                Ui ord=page("订单详情");
                UiTest.row(ord,null,"立即使用",1600).rect=new Rect(300,1580,780,1680);
                noSuccessLabelRun.page=ord;
            }else if(a.equals("立即使用")){
                noSuccessLabelRun.page=page("已使用");
            }
        };
        noSuccessLabelRun.runAutoRedeem();
        ok(noSuccessLabelRun.taps==4&&State.lastRedeemSummary(noSuccessLabelRun.store).contains("成功兑换 QQ超级会员1天卡"));

        // 7) Order detail renders header before bottom CTA, and static "使用规则" contains "绑定账号":
        // must wait for "立即使用" and NOT false-abort on the static rule text.
        int[] orderFrames={0};
        Replay delayedCtaRun=new Replay(){
            @Override Ui snapshot(){
                if(page!=null&&page.contains("订单详情")&&!page.has("立即使用")&&!page.has("已使用")&&orderFrames[0]++>=1){
                    UiTest.row(page,null,"本商品为虚拟商品，使用积分兑换成功后，需前往「奖品记录」页绑定账号使用。",1600);
                    UiTest.row(page,null,"立即使用",2180).rect=new Rect(300,2140,780,2240);
                }
                return super.snapshot();
            }
        };
        delayedCtaRun.dm.widthPixels=1080;delayedCtaRun.dm.heightPixels=2400;delayedCtaRun.dm.density=3;
        State.setAutoRedeemEnabled(delayedCtaRun.store,true);
        State.setRedeemItems(delayedCtaRun.store,Collections.singleton("QQ超级会员1天卡"));
        delayedCtaRun.page=mallTop.get();
        delayedCtaRun.onAction=a->{
            if(a.equals("兑换")){
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,"QQ超级会员1天卡",1160);
                UiTest.row(dr,r,"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                delayedCtaRun.page=dr;
            }else if(a.equals("立即兑换")){
                Ui pop=new Ui();
                UiTest.row(pop,null,"兑换成功",1120).rect=new Rect(360,1100,720,1160);
                UiTest.row(pop,null,"去使用",1420).rect=new Rect(300,1400,780,1500);
                delayedCtaRun.page=pop;
            }else if(a.equals("去使用")){
                orderFrames[0]=0;
                delayedCtaRun.page=page("订单详情");
            }else if(a.equals("立即使用")){
                delayedCtaRun.page=page("已使用");
            }
        };
        delayedCtaRun.runAutoRedeem();
        ok(delayedCtaRun.taps==4&&State.lastRedeemSummary(delayedCtaRun.store).contains("成功兑换 QQ超级会员1天卡"));

        // 8) Unbound order detail renders delayed "请先绑定权益账号" -> detects binding needed & saves pending notice.
        int[] bindFrames={0};
        Replay bindRun=new Replay(){
            @Override Ui snapshot(){
                if(page!=null&&page.contains("订单详情")&&!page.has("请先绑定权益账号")&&bindFrames[0]++>=1){
                    UiTest.row(page,null,"请先绑定权益账号",2200).rect=new Rect(300,2160,780,2260);
                }
                return super.snapshot();
            }
        };
        bindRun.dm.widthPixels=1080;bindRun.dm.heightPixels=2400;bindRun.dm.density=3;
        State.setAutoRedeemEnabled(bindRun.store,true);
        State.setRedeemItems(bindRun.store,Collections.singleton("QQ超级会员1天卡"));
        bindRun.page=mallTop.get();
        bindRun.onAction=a->{
            if(a.equals("兑换")){
                Ui dr=new Ui();
                Ui.Node r=label(dr,"",0);
                UiTest.row(dr,r,"QQ超级会员1天卡",1160);
                UiTest.row(dr,r,"10000",1300);
                UiTest.row(dr,r,"立即兑换",2070).clickable=true;
                bindRun.page=dr;
            }else if(a.equals("立即兑换")){
                Ui pop=new Ui();
                UiTest.row(pop,null,"兑换成功",1120).rect=new Rect(360,1100,720,1160);
                UiTest.row(pop,null,"去使用",1420).rect=new Rect(300,1400,780,1500);
                bindRun.page=pop;
            }else if(a.equals("去使用")){
                bindFrames[0]=0;
                bindRun.page=page("订单详情");
            }
        };
        bindRun.runAutoRedeem();
        ok(State.lastRedeemSummary(bindRun.store).contains("手动绑定账号"));

        // 9) Daily task reward popup ("开心收下" pill over Growth Center + background "去使用" reminder) must tap "开心收下" directly.
        Replay rewardClaim=new Replay();
        rewardClaim.dm.widthPixels=1080;rewardClaim.dm.heightPixels=2400;rewardClaim.dm.density=3;
        Ui rp=new Ui();
        label(rp,"每日问元宝",300);
        label(rp,"去使用",420);
        label(rp,"恭喜获得 +1500积分",760);
        Ui.Node pill=label(rp,"",1100);
        pill.clickable=true;pill.rect=new Rect(200,1080,880,1200);
        Ui.Node claimTxt=UiTest.row(rp,pill,"开心收下",1115);
        claimTxt.rect=new Rect(450,1115,630,1165);
        label(rp,"关闭",1320);
        rewardClaim.page=rp;
        rewardClaim.onAction=a->{
            if(a.equals("开心收下"))rewardClaim.page=page("每日问元宝得积分");
        };
        ok(rewardClaim.dismissOverlays()&&rewardClaim.taps==1&&rewardClaim.backs==0);

        // 10) Dynamic RewardPattern.Hit coordinates tap measured claim button on streak 1 and close X on streak 2.
        List<Float> hitY=new ArrayList<>();
        RewardPattern.Pixels syntheticDark=(x,y)->{
            if(x>=280&&x<=800&&y>=1480&&y<=1600)return Math.abs(x-540)<=70?0xFF101010:0xFF00FD83;
            if(Math.abs(x-540)<=2&&Math.abs(y-1820)<=10)return 0xFFFFFFFF;
            if(x>=170&&x<=910&&y>=700&&y<=1680)return 0xFF1A1A1A;
            return 0xFF090A0A;
        };
        RewardPattern.Hit measured=RewardPattern.detect(1080,2400,syntheticDark);
        Replay hitRun=new Replay(){
            @Override boolean rewardVisible(){return page!=null&&!page.welfare();}
            @Override RewardPattern.Hit rewardHit(){return measured;}
            @Override boolean gesture(float x,float y,float x2,float y2,long ms)throws Exception{
                hitY.add(y);
                return super.gesture(x,y,x2,y2,ms);
            }
        };
        hitRun.dm.widthPixels=1080;hitRun.dm.heightPixels=2400;hitRun.dm.density=3;
        hitRun.page=page("活动小窗");
        ok(hitRun.dismissOverlays()&&hitRun.dismissOverlays());
        ok(hitY.size()==2&&Math.abs(hitY.get(0)-measured.claimY)<2&&Math.abs(hitY.get(1)-measured.closeY)<2);

        // 11) sameTemplate() must never confuse Growth Center for template detail and must re-enter Growth Center if chatReady.
        boolean[] openedChatSend={false};
        int[] reenters={0};
        Replay tplGuard=new Replay();
        tplGuard.dm.widthPixels=1080;tplGuard.dm.heightPixels=2400;tplGuard.dm.density=3;
        tplGuard.page=editor("抽屉页入口");
        label(tplGuard.page,"成长中心",2200).rect=new Rect(320,2180,580,2260);
        tplGuard.onAction=a->{
            if(a.equals("成长中心")){
                reenters[0]++;
                Ui g=growthHome.get();
                UiTest.row(g,null,"做同款",1500).rect=new Rect(200,1480,420,1560);
                Ui.Node decoy=UiTest.add(g,"","","android.widget.Button",2100);
                decoy.clickable=true;decoy.rect=new Rect(820,2050,960,2150);
                tplGuard.page=g;
            }else if(a.equals("做同款")){
                tplGuard.page=page("模版细节");
                Ui.Node s=UiTest.add(tplGuard.page,"","","android.widget.Button",2100);
                s.clickable=true;s.rect=new Rect(820,2050,960,2150);
            }else if(a.isEmpty()||a.equals("unmatched")){
                openedChatSend[0]=true;
            }
        };
        tplGuard.sameTemplate();
        ok(reenters[0]==1&&openedChatSend[0]);
    }

    static Ui voiceWelfarePage(boolean done){
        Ui page=new Ui();
        label(page,"规则",120);
        label(page,"25000",490).rect=new Rect(160,490,320,545);
        label(page,"奖品记录",490).rect=new Rect(500,490,660,545);
        label(page,"兑换商城",490).rect=new Rect(740,490,940,545);
        label(page,"问元宝得积分",670);
        label(page,"倒计时3天 | 签到提醒",740);
        label(page,done?"今日已完成":"去提问",690).rect=new Rect(810,690,990,760);
        label(page,"探索更多任务",1860);
        label(page,"当日凌晨0点更新任务",1860);
        return page;
    }
    // 复刻 2026-12-22 日志：去提问后落到「Hi，昵称 / 快速 / 成长中心 / AI创作 / 拍题答疑 / 按住说话 / 拍照」语音输入态首页。
    static Ui voiceChatHome(){
        Ui page=new Ui();
        UiTest.add(page,"","抽屉页入口","android.view.View",120);
        label(page,"Hi，RadiantResilient",260);
        label(page,"使用AI功能，得积分兑好礼",330);
        label(page,"快速",900);
        label(page,"成长中心",2050);
        UiTest.add(page,"AI创作","","android.widget.TextView",2060);
        UiTest.add(page,"拍题答疑","","android.widget.TextView",2070);
        Ui.Node talk=UiTest.add(page,"按住说话","","android.widget.Button",2150);
        talk.rect=new Rect(300,2150,600,2210);
        Ui.Node shot=UiTest.add(page,"拍照","","android.widget.Button",2150);
        shot.rect=new Rect(760,2150,980,2210);
        return page;
    }
    static void dailyVoiceHome()throws Exception{
        class VoiceRun extends Replay {
            boolean daily;
            VoiceRun(){
                dm.widthPixels=1080;dm.heightPixels=2400;dm.density=3;
                onAction=this::handle;
                page=voiceWelfarePage(false);
            }
            void handle(String action){
                switch(action){
                    case "去提问":page=voiceChatHome();break;
                    case "按住说话":page=editor("抽屉页入口");break;
                    case "发送":daily=true;page=voiceWelfarePage(true);break;
                    default:break;
                }
            }
        }
        VoiceRun run=new VoiceRun();
        ok(run.runDaily());
        ok(run.daily);
        ok(run.logs.stream().anyMatch(l->l.contains("语音输入态")));
        ok(run.runDaily());

        // 语音首页点击「按住说话」后页面无变化：有界失败，绝不无限往返福利中心。
        Replay stuck=new Replay();
        stuck.dm.widthPixels=1080;stuck.dm.heightPixels=2400;stuck.dm.density=3;
        stuck.onAction=a->{if(a.equals("去提问"))stuck.page=voiceChatHome();};
        stuck.page=voiceWelfarePage(false);
        ok(!stuck.openDailyChat(stuck.page));
        ok(stuck.logs.stream().anyMatch(l->l.contains("语音输入态")));
    }
    static void drawerOverPhotoResult()throws Exception{
        // 复刻 20:58 日志：P 图结果页 → 打开侧边栏 → 抽屉页仍残留「智能P图」节点 → 必须点成长中心，而不是先按返回键关抽屉。
        Ui photo=new Ui();
        UiTest.add(photo,"","抽屉页入口","android.view.View",120);
        label(photo,"展开",200);
        label(photo,"生成的图片",300);
        label(photo,"智能P图",380);
        label(photo,"保存图片",460);
        label(photo,"粉色系新娘写真已生成，3:4竖幅，按2k规格输出。",540);
        label(photo,"继续逛模板",620);
        UiTest.add(photo,"","","android.widget.EditText",1400);

        Ui drawer=new Ui();
        label(drawer,"元宝",100);
        label(drawer,"搜索",180);
        label(drawer,"新建对话",260);
        label(drawer,"AI创作",340);
        label(drawer,"酷咖搭子Moment",420);
        label(drawer,"操作",500);
        label(drawer,"资料库",580);
        label(drawer,"成长中心",700).rect=new Rect(120,700,420,760);
        label(drawer,"元宝派",780);
        label(drawer,"技能",840);
        label(drawer,"分组",900);
        label(drawer,"创建分组",960);
        // 抽屉打开时底层 P 图结果页的节点仍留在无障碍树里
        label(drawer,"智能P图",380);
        label(drawer,"保存图片",460);

        Ui growth=voiceWelfarePage(true);
        Replay r=new Replay();
        r.dm.widthPixels=720;r.dm.heightPixels=1600;r.dm.density=2;
        r.page=photo;
        r.onAction=a->{
            if(a.equals("抽屉页入口"))r.page=drawer;
            else if(a.equals("成长中心"))r.page=growth;
        };
        Ui result=r.center(false);
        ok(result!=null&&result.welfare());
        ok(r.backs==0);
        ok(r.logs.stream().anyMatch(l->l.contains("点击侧边栏入口")));
    }
    static void mergedAndExperience298()throws Exception{
        class New298Run extends Replay {
            boolean daily,exp,writing,photo,edit,vanishExpOnDone;
            int funDone=0;
            int scroll=0;
            New298Run(boolean vanishExpOnDone){
                this.vanishExpOnDone=vanishExpOnDone;
                dm.widthPixels=1280;dm.heightPixels=2788;dm.density=3.5f;
                onAction=this::handle;
                render(0);
            }
            void render(int pos){
                scroll=pos;
                page=new Ui();
                if(pos==0){
                    label(page,"规则",120);
                    label(page,"25500",500).rect=new Rect(160,500,340,560);
                    label(page,"奖品记录",500).rect=new Rect(580,500,790,560);
                    label(page,"兑换商城",500).rect=new Rect(890,500,1130,560);
                    label(page,"问元宝得积分",720);
                    label(page,"倒计时4天 | 签到提醒",800);
                    label(page,daily?"今日已完成":"去提问",740).rect=new Rect(940,740,1160,820);
                    Ui.Node merged=label(page,"",1200);
                    UiTest.row(page,merged,"趣味内容得积分",1220).rect=new Rect(100,1220,560,1290);
                    UiTest.row(page,merged,"已对话 ("+funDone+"/3)",1220).rect=new Rect(860,1220,1150,1290);
                    UiTest.row(page,merged,"做同款",1750).rect=new Rect(380,1750,590,1830);
                    Ui.Node a1=UiTest.row(page,merged,"去提问",1500);a1.rect=new Rect(930,1500,1130,1580);a1.clickable=true;
                    Ui.Node a2=UiTest.row(page,merged,"去提问",1750);a2.rect=new Rect(930,1750,1130,1830);a2.clickable=true;
                    UiTest.row(page,merged,"换一换",1900).rect=new Rect(540,1900,740,1960);
                    if(!(exp&&vanishExpOnDone)){
                        Ui.Node ec=label(page,"",2050);
                        UiTest.row(page,ec,"体验功能得积分",2080).rect=new Rect(100,2080,560,2150);
                        if(exp)UiTest.row(page,ec,"已完成",2080).rect=new Rect(950,2080,1150,2150);
                        UiTest.row(page,ec,"作业批改",2320).rect=new Rect(160,2320,380,2390);
                        Ui.Node gb=UiTest.row(page,ec,"功能讲解",2320);gb.rect=new Rect(660,2320,910,2400);gb.clickable=true;
                        Ui.Node eb=UiTest.row(page,ec,"去体验",2320);eb.rect=new Rect(940,2320,1150,2400);eb.clickable=true;
                    }
                }else{
                    label(page,"探索更多任务",300);
                    label(page,"当日凌晨0点更新任务",300);
                    label(page,"使用写作能力生成结果，已完成 ("+(writing?"1/1":"0/1")+")",700);
                    label(page,"去写作",720);
                    label(page,"拍摄题目生成结果，已完成 ("+(photo?"1/1":"0/1")+")",1000);
                    UiTest.add(page,"","去拍题","android.view.View",1020);
                    label(page,"使用P图能力生成结果，已完成 ("+(edit?"1/1":"0/1")+")",1300);
                    label(page,"去P图",1320);
                }
            }
            void handle(String action){
                switch(action){
                    case "UP":render(1);break;
                    case "DOWN":render(0);break;
                    case "BACK":render(0);break;
                    case "抽屉页入口":page=page("成长中心");label(page,"创建分组",800);break;
                    case "成长中心":render(0);break;
                    case "做同款":throw new AssertionError("Should skip 做同款 inside merged card");
                    case "功能讲解":throw new AssertionError("Should skip 功能讲解");
                    case "换一换":throw new AssertionError("Should not tap 换一换");
                    case "去提问":
                        if(page.welfare()&&scroll==0){
                            page=editor("抽屉页入口");
                            if(daily)funDone=Math.min(3,funDone+1);
                        }else page=editor("抽屉页入口");
                        break;
                    case "去体验":
                        page=page("案例演示");
                        label(page,"作业批改",2100);
                        break;
                    case "去拍题":
                        page=page("案例演示");
                        break;
                    case "案例演示":
                        if(page.contains("作业批改")){
                            page=page("用示例体验「作业批改」");
                            UiTest.add(page,"","拍摄","android.view.View",2350);
                        }else{
                            page=page("用示例体验「拍单题」");
                            UiTest.add(page,"","拍摄","android.view.View",2350);
                        }
                        break;
                    case "拍摄":
                        if(page.contains("作业批改")){
                            exp=true;
                            page=editor("抽屉页入口");
                        }else{
                            page=page("确认");
                        }
                        break;
                    case "确认":photo=true;render(0);break;
                    case "去写作":page=editor("选择写作类型");break;
                    case "去P图":page=page("IP角色");break;
                    case "IP角色":page=page("小番茄");break;
                    case "小番茄":
                        page=editor("智能P图");label(page,"小番茄",500);label(page,"胶片柔光",1000);break;
                    case "胶片柔光":page.inputEditor().text="变为胶片柔光";break;
                    case "发送":
                        if(page.writingMode())writing=true;
                        else if(page.photoEditor())edit=true;
                        else if(page.chatReady())daily=true;
                        else throw new AssertionError("Unexpected send");
                        render(0);break;
                    case "":break;
                    default:throw new AssertionError("Unexpected gesture "+action);
                }
            }
        }
        New298Run defaultOffRun=new New298Run(false);
        Engine.Summary defaultOffRes=defaultOffRun.run(false);
        ok(defaultOffRes.scanComplete&&defaultOffRes.completed==5&&defaultOffRes.skipped==2&&defaultOffRes.failed==0&&!defaultOffRun.exp);

        New298Run badgeRun=new New298Run(false);
        State.prefs(badgeRun.store).edit().putBoolean("selected_experience",true).apply();
        Engine.Summary badgeRes=badgeRun.run(false);
        ok(badgeRes.scanComplete&&badgeRes.completed==6&&badgeRes.skipped==2&&badgeRes.failed==0);
        ok(badgeRun.daily&&badgeRun.funDone==3&&badgeRun.exp&&badgeRun.writing&&badgeRun.photo&&badgeRun.edit);
        ok(State.taskValue(badgeRun.store,"","same_template").contains("今日无此任务"));
        ok(State.isTodayAllCompleted(badgeRun.store));

        New298Run vanishRun=new New298Run(true);
        State.prefs(vanishRun.store).edit().putBoolean("selected_experience",true).apply();
        Engine.Summary vanishRes=vanishRun.run(false);
        ok(vanishRes.scanComplete&&vanishRes.completed==6&&vanishRes.skipped==2&&vanishRes.failed==0);
        ok(vanishRun.exp&&State.isTodayAllCompleted(vanishRun.store));

        // Exact real Honor TBS WebView merged card: left 做同款 card has NO "做同款" text, right cards have NO "去提问" text.
        List<String> tapped=new ArrayList<>();
        Replay tbsFun=new Replay();
        tbsFun.dm.widthPixels=1280;tbsFun.dm.heightPixels=2788;tbsFun.dm.density=3.5f;
        tbsFun.page=new Ui();
        UiTest.row(tbsFun.page,null,"趣味内容得积分",472).rect=new Rect(126,472,567,563);
        UiTest.row(tbsFun.page,null,"已对话 (1/3)",490).rect=new Rect(924,490,1155,542);
        Ui.Node leftTpl=UiTest.add(tbsFun.page,"萌萌大头照","","android.widget.Button",602);
        leftTpl.rect=new Rect(98,602,633,1393);leftTpl.clickable=true;
        Ui.Node rightQ1=UiTest.add(tbsFun.page,"为何坐车看手机容易晕车","","android.widget.Button",602);
        rightQ1.rect=new Rect(651,602,1183,990);rightQ1.clickable=true;
        Ui.Node rightQ2=UiTest.add(tbsFun.page,"秋天温差大怎么穿衣","","android.widget.Button",1004);
        rightQ2.rect=new Rect(651,1004,1183,1393);rightQ2.clickable=true;
        Ui.Node refresh=UiTest.add(tbsFun.page,"换一换","","android.widget.Button",1431);
        refresh.rect=new Rect(546,1431,735,1494);refresh.clickable=true;
        tbsFun.onAction=tapped::add;
        tbsFun.fun(tbsFun.page);
        ok(tapped.size()==1&&tapped.get(0).equals("为何坐车看手机容易晕车"));

        // openMall() must swipe down once more when 兑换商城 is clipped behind the status bar (y=105 < 10%).
        List<String> mallActions=new ArrayList<>();
        Replay mallClip=new Replay();
        mallClip.dm.widthPixels=1280;mallClip.dm.heightPixels=2788;mallClip.dm.density=3.5f;
        mallClip.page=new Ui();
        UiTest.row(mallClip.page,null,"问元宝得积分",300).rect=new Rect(100,300,500,360);
        UiTest.row(mallClip.page,null,"兑换商城",105).rect=new Rect(896,105,1141,220);
        mallClip.onAction=a->{
            mallActions.add(a);
            if(a.equals("DOWN")){
                Ui lowered=new Ui();
                UiTest.row(lowered,null,"问元宝得积分",850).rect=new Rect(100,850,500,910);
                UiTest.row(lowered,null,"兑换商城",654).rect=new Rect(896,654,1141,770);
                mallClip.page=lowered;
            }else if(a.equals("兑换商城")){
                mallClip.page=page("全部商品");
            }
        };
        ok(mallClip.openMall().mallPage());
        ok(mallClip.downs==1&&mallActions.contains("兑换商城"));
    }

    static void redesignedMall298()throws Exception{
        Ui mallTop=new Ui();
        Ui.Node root=UiTest.row(mallTop,null,"",0);root.rect=new Rect(0,0,1284,2790);
        UiTest.row(mallTop,root,"我的积分：",287).rect=new Rect(105,287,318,339);
        UiTest.row(mallTop,root,"250500",287).rect=new Rect(315,287,465,339);
        Ui.Node hiddenBackTop=UiTest.add(mallTop,"回到顶部","","android.widget.Button",290);
        hiddenBackTop.parent=root;root.children.add(hiddenBackTop);hiddenBackTop.rect=new Rect(980,290,1176,336);hiddenBackTop.clickable=true;
        UiTest.row(mallTop,root,"全部商品",360).rect=new Rect(56,360,325,490);
        UiTest.row(mallTop,root,"按热度推荐",591).rect=new Rect(70,591,381,665);
        UiTest.row(mallTop,root,"只看可兑换",591).rect=new Rect(899,591,1214,665);

        Ui.Node r1=UiTest.row(mallTop,root,"",717);r1.rect=new Rect(70,717,1214,983);
        UiTest.row(mallTop,r1,"QQ超级会员1天卡",756).rect=new Rect(350,756,717,833);
        UiTest.row(mallTop,r1,"10000",773).rect=new Rect(777,773,875,815);
        Ui.Node r1Btn=UiTest.add(mallTop,"去兑换","","android.widget.Button",777);r1Btn.parent=r1;r1.children.add(r1Btn);r1Btn.rect=new Rect(931,777,1214,885);r1Btn.clickable=true;

        Ui.Node r2=UiTest.row(mallTop,root,"",1281);r2.rect=new Rect(70,1281,1214,1585);
        UiTest.row(mallTop,r2,"京东E卡10元",1358).rect=new Rect(350,1358,637,1435);
        UiTest.row(mallTop,r2,"150000",1375).rect=new Rect(700,1375,812,1417);
        Ui.Node r2Btn=UiTest.add(mallTop,"库存不足","","android.widget.Button",1379);r2Btn.parent=r2;r2.children.add(r2Btn);r2Btn.rect=new Rect(931,1379,1214,1487);r2Btn.clickable=true;

        Ui drawer=new Ui();
        Ui.Node dRoot=UiTest.row(drawer,null,"",0);dRoot.rect=new Rect(0,0,1284,2790);
        Ui.Node dBg=UiTest.row(drawer,dRoot,"",100);dBg.rect=new Rect(0,100,1284,2790);
        UiTest.row(drawer,dBg,"全部商品",360);
        UiTest.row(drawer,dBg,"去兑换",777);
        Ui.Node dSheet=UiTest.row(drawer,dRoot,"",800);dSheet.rect=new Rect(0,800,1284,2790);
        UiTest.row(drawer,dSheet,"QQ超级会员1天卡",1350);
        UiTest.row(drawer,dSheet,"每天限兑换1次",1450);
        UiTest.row(drawer,dSheet,"10000",1560);
        Ui.Node dConfirm=UiTest.row(drawer,dSheet,"立即兑换",2400);dConfirm.clickable=true;
        Ui.Node dClose=UiTest.row(drawer,dSheet,"×",980);dClose.rect=new Rect(1120,980,1200,1060);dClose.clickable=true;

        // 1) scrollMallToTop() must not tap 回到顶部 when 按热度推荐 + 只看可兑换 are already visible.
        List<String> topActions=new ArrayList<>();
        Replay topTest=new Replay();
        topTest.dm.widthPixels=1280;topTest.dm.heightPixels=2788;topTest.dm.density=3.5f;
        topTest.page=mallTop;
        topTest.onAction=topActions::add;
        topTest.scrollMallToTop();
        ok(!topActions.contains("回到顶部"));

        // 2) checkMallStatus() peeks 去兑换 drawer, validates safeRedeem, closes via ×, records 库存不足 & 积分不足.
        List<String> chkActions=new ArrayList<>();
        Replay chk=new Replay();
        chk.dm.widthPixels=1280;chk.dm.heightPixels=2788;chk.dm.density=3.5f;
        State.setRedeemItems(chk.store,new LinkedHashSet<>(Arrays.asList("QQ超级会员1天卡","京东E卡10元","腾讯视频VIP季卡")));
        chk.page=mallTop;
        chk.onAction=a->{
            chkActions.add(a);
            if(a.equals("去兑换"))chk.page=drawer;
            else if(a.equals("×"))chk.page=mallTop;
        };
        chk.checkMallStatus();
        String chkSum=State.lastRedeemSummary(chk.store);
        ok(chkSum.contains("QQ超级会员1天卡(可兑换)")&&chkSum.contains("京东E卡10元(库存不足)")&&chkSum.contains("腾讯视频VIP季卡(积分不足)"));
        ok(!chkActions.contains("立即兑换")&&chkActions.contains("×"));

        // 3) runAutoRedeem() accepts 去兑换, confirms 立即兑换, handles 去使用 -> 立即使用.
        Ui success=new Ui();
        UiTest.row(success,null,"兑换成功",1100);
        UiTest.row(success,null,"去使用",1350).clickable=true;
        Ui order=new Ui();
        UiTest.row(order,null,"订单详情",200);
        UiTest.row(order,null,"商品金额",400);
        UiTest.row(order,null,"待使用",600);
        UiTest.row(order,null,"立即使用",2200).clickable=true;
        Ui used=new Ui();
        UiTest.row(used,null,"订单详情",200);
        UiTest.row(used,null,"商品金额",400);
        UiTest.row(used,null,"已使用",600);
        Replay red=new Replay();
        red.dm.widthPixels=1280;red.dm.heightPixels=2788;red.dm.density=3.5f;
        State.setAutoRedeemEnabled(red.store,true);
        State.setRedeemItems(red.store,new LinkedHashSet<>(Collections.singletonList("QQ超级会员1天卡")));
        red.page=mallTop;
        List<String> redActions=new ArrayList<>();
        red.onAction=a->{
            redActions.add(a);
            if(a.equals("去兑换"))red.page=drawer;
            else if(a.equals("立即兑换"))red.page=success;
            else if(a.equals("去使用"))red.page=order;
            else if(a.equals("立即使用"))red.page=used;
            else if(a.equals("BACK"))red.page=mallTop;
        };
        red.runAutoRedeem();
        ok(State.lastRedeemSummary(red.store).contains("成功兑换 QQ超级会员1天卡"));
        ok(redActions.contains("去兑换")&&redActions.contains("立即兑换"));
    }

    static void bottomTaskScanResilience()throws Exception{
        // 1) Normal swipeUp() stalls once on a carousel; unchanged>=1 switches to swipeUpAlternate() and reveals bottom 3 tasks.
        Ui topFrame=new Ui();
        label(topFrame,"兑换商城",80);label(topFrame,"奖品记录",120);label(topFrame,"规则",160);
        label(topFrame,"问元宝得积分",250);label(topFrame,"今日已完成",300);
        label(topFrame,"做同款模板得积分 (3/3)",600);
        label(topFrame,"趣问元宝得积分 (3/3)",900);
        Ui bottomFrame=new Ui();
        label(bottomFrame,"探索更多任务",300);
        label(bottomFrame,"使用写作能力生成结果 (0/3)",500);
        label(bottomFrame,"拍摄题目生成结果 (0/3)",700);
        label(bottomFrame,"使用P图能力生成结果 (0/3)",900);
        Replay stalled=new Replay();
        stalled.page=topFrame;
        stalled.onAction=a->{if(stalled.altUps>=1)stalled.page=bottomFrame;};
        Map<String,Engine.TaskInfo> m1=stalled.scanWelfare();
        ok(stalled.altUps>=1&&m1.get("writing").present&&m1.get("photo_question").present&&m1.get("photo_edit").present);

        // 2) Deep bottom settle fallback fires when main loop stops early without seeing any of the 3 bottom core tasks.
        Replay earlyStop=new Replay(){
            int altCalls;
            @Override void swipeUpAlternate()throws Exception{
                altCalls++;altUps++;
                if(altCalls>=2)page=bottomFrame;
                else onAction.accept("UP");
            }
        };
        earlyStop.page=topFrame;
        Map<String,Engine.TaskInfo> m2=earlyStop.scanWelfare();
        ok(earlyStop.altUps>=2&&m2.get("writing").present&&m2.get("photo_question").present&&m2.get("photo_edit").present);

        // 3) One-time mid-run rescan: initial scan misses bottom 3, daily runs, then writing triggers one rescan that finds all 3.
        Ui initialOnlyDaily=new Ui();
        label(initialOnlyDaily,"问元宝得积分",250);
        label(initialOnlyDaily,"去提问",300).clickable=true;
        Ui afterDailyWithBottom=new Ui();
        label(afterDailyWithBottom,"问元宝得积分",250);
        label(afterDailyWithBottom,"今日已完成",300);
        label(afterDailyWithBottom,"使用写作能力生成结果 (1/1)",550);
        label(afterDailyWithBottom,"拍摄题目生成结果 (1/1)",750);
        label(afterDailyWithBottom,"使用P图能力生成结果 (1/1)",950);
        boolean[] dailyRan={false};
        Replay midRun=new Replay(){
            @Override boolean runDaily(){dailyRan[0]=true;page=afterDailyWithBottom;return true;}
        };
        midRun.page=initialOnlyDaily;
        Engine.Summary s3=midRun.run(false);
        ok(dailyRan[0]&&s3.scanComplete&&s3.completed==4&&s3.failed==0);
        ok(midRun.logs.stream().anyMatch(l->l.contains("复核未识别到的核心任务")));
    }

    static void sameTemplateNoSubtitle298()throws Exception{
        // Dec 26 real Honor TBS WebView: heading is "做同款模板得积分" with NO "试试大家都在玩的模版" subtitle,
        // cards live in a sibling container, and Button nodes expose only template names (no "做同款" text).
        Ui clipped=new Ui();
        Ui.Node cHead=UiTest.row(clipped,null,"",2260);cHead.rect=new Rect(70,2260,1214,2370);
        UiTest.row(clipped,cHead,"做同款模板得积分",2268).rect=new Rect(112,2268,619,2359);
        UiTest.row(clipped,cHead,"已完成 (0/3)",2285).rect=new Rect(930,2285,1169,2338);
        Ui.Node cRow=UiTest.row(clipped,null,"",2411);cRow.rect=new Rect(70,2411,1284,2790);
        Ui.Node cCard1=UiTest.add(clipped,"P蓝天白云","","android.widget.Button",2411);
        cCard1.parent=cRow;cRow.children.add(cCard1);cCard1.rect=new Rect(112,2411,665,2790);cCard1.clickable=true;
        Ui.Node cCard2=UiTest.add(clipped,"荷花美人","","android.widget.Button",2411);
        cCard2.parent=cRow;cRow.children.add(cCard2);cCard2.rect=new Rect(686,2411,1242,2790);cCard2.clickable=true;

        Ui revealed=new Ui();
        Ui.Node rHead=UiTest.row(revealed,null,"",1020);rHead.rect=new Rect(70,1020,1214,1130);
        UiTest.row(revealed,rHead,"做同款模板得积分",1028).rect=new Rect(112,1028,619,1119);
        UiTest.row(revealed,rHead,"已完成 (0/3)",1045).rect=new Rect(930,1045,1169,1098);
        Ui.Node rRow=UiTest.row(revealed,null,"",1160);rRow.rect=new Rect(70,1160,1284,1950);
        Ui.Node rCard1=UiTest.add(revealed,"P蓝天白云","","android.widget.Button",1160);
        rCard1.parent=rRow;rRow.children.add(rCard1);rCard1.rect=new Rect(112,1160,665,1930);rCard1.clickable=true;
        Ui.Node rCard2=UiTest.add(revealed,"荷花美人","","android.widget.Button",1160);
        rCard2.parent=rRow;rRow.children.add(rCard2);rCard2.rect=new Rect(686,1160,1242,1930);rCard2.clickable=true;
        UiTest.row(revealed,null,"探索更多任务",2100).rect=new Rect(112,2100,490,2190);

        List<String> actions=new ArrayList<>();
        Replay tpl=new Replay();
        tpl.dm.widthPixels=1280;tpl.dm.heightPixels=2788;tpl.dm.density=3.5f;
        tpl.page=clipped;
        tpl.onAction=a->{
            actions.add(a);
            if(a.equals("UP")){
                tpl.page=revealed;
            }else if(a.equals("P蓝天白云")){
                Ui detail=new Ui();
                UiTest.row(detail,null,"P蓝天白云",200).rect=new Rect(100,200,500,280);
                Ui.Node send=UiTest.add(detail,"生成","","android.widget.Button",2300);
                send.rect=new Rect(950,2300,1180,2420);send.clickable=true;
                tpl.page=detail;
            }
        };
        tpl.sameTemplate();
        ok(actions.contains("UP")&&actions.contains("P蓝天白云")&&actions.contains("生成"));
        ok(tpl.logs.stream().anyMatch(l->l.contains("标题靠近底部")));
    }

    static void mistakeRecordFlow()throws Exception{
        // 1) Element-first import path: completes (2/3) -> (3/3) without invoking visual detection.
        int[] visualCalls={0};
        class ElementRecRun extends Replay {
            int done=2;
            boolean selected=false;
            boolean useVisual;
            int[] fakeRadio=new int[]{90,565};
            int[] fakeConfirm=new int[]{970,2650};
            ElementRecRun(boolean useVisual){
                this.useVisual=useVisual;
                dm.widthPixels=1280;dm.heightPixels=2788;dm.density=3.5f;
                for(String id:Rules.IDS)State.prefs(store).edit().putBoolean("selected_"+id,"mistake_record".equals(id)).apply();
                welfare();
                onAction=this::handle;
            }
            void welfare(){
                page=new Ui();
                label(page,"规则",120);label(page,"奖品记录",490);label(page,"兑换商城",490);
                label(page,"使用错题本录题功能",2100);
                label(page,"增加新录题 ("+done+"/3)",2200);
                if(done<3){
                    Ui.Node btn=label(page,"去录题",2120);btn.rect=new Rect(934,2120,1169,2230);btn.clickable=true;
                }else{
                    label(page,"已完成",2120);
                }
            }
            void mistakeBook(){
                page=new Ui();
                label(page,"错题本",210);
                Ui.Node rec=label(page,"录题",2576);rec.rect=new Rect(239,2576,351,2650);rec.clickable=true;
            }
            void sheet(){
                page=new Ui();
                label(page,"录入方式",1855);
                Ui.Node fh=label(page,"从学习记录导入",2411);fh.rect=new Rect(336,2411,728,2485);fh.clickable=true;
            }
            void importScreen(){
                page=new Ui();
                label(page,"拍题答疑",166).rect=new Rect(374,166,598,334);
                label(page,"作业批改",166).rect=new Rect(682,166,906,334);
                if(!useVisual){
                    if(!selected){
                        Ui.Node u=UiTest.add(page,"","Unchecked","android.view.View",531);u.rect=new Rect(56,531,125,600);
                        label(page,"导入",2600).rect=new Rect(860,2570,1220,2730);
                    }else{
                        Ui.Node c=label(page,"导入（1）",2600);c.rect=new Rect(716,2570,1220,2730);c.clickable=true;
                    }
                }
            }
            @Override int[] detectImportRadio(int topAnchorY){
                visualCalls[0]++;
                return fakeRadio;
            }
            @Override int[] detectImportConfirm(){
                visualCalls[0]++;
                return selected?fakeConfirm:null;
            }
            @Override boolean gesture(float x,float y,float x2,float y2,long ms)throws Exception{
                if(useVisual&&y==y2&&page!=null&&page.learningImportPage()){
                    check();taps++;
                    if(fakeRadio!=null&&Math.abs(x-fakeRadio[0])<=5&&Math.abs(y-fakeRadio[1])<=5){
                        selected=true;return true;
                    }
                    if(selected&&fakeConfirm!=null&&Math.abs(x-fakeConfirm[0])<=5&&Math.abs(y-fakeConfirm[1])<=5){
                        done=3;selected=false;return true;
                    }
                }
                return super.gesture(x,y,x2,y2,ms);
            }
            void handle(String action){
                if("UP".equals(action)||"DOWN".equals(action))return;
                if("BACK".equals(action)){welfare();return;}
                if("去录题".equals(action))mistakeBook();
                else if("录题".equals(action))sheet();
                else if("从学习记录导入".equals(action))importScreen();
                else if("Unchecked".equals(action)){selected=true;importScreen();}
                else if("导入（1）".equals(action)){done=3;selected=false;importScreen();}
            }
        }

        ElementRecRun elemRun=new ElementRecRun(false);
        Engine.Summary elemRes=elemRun.run(false);
        ok(elemRes.scanComplete&&elemRes.completed==1&&elemRes.failed==0&&elemRun.done==3&&visualCalls[0]==0);

        // 2) Hidden Compose body -> falls back to ImportPattern visual element detection cleanly.
        ElementRecRun visRun=new ElementRecRun(true);
        Engine.Summary visRes=visRun.run(false);
        ok(visRes.scanComplete&&visRes.completed==1&&visRes.failed==0&&visRun.done==3&&visualCalls[0]>=2);

        // 3) Empty learning-record list -> fails safely without blind confirm tap.
        ElementRecRun emptyList=new ElementRecRun(true);
        emptyList.fakeRadio=null;
        fails(emptyList::mistakeRecord,"未检测到可导入的学习记录");

        // 4) Absent on account -> auto-skipped.
        Replay absent=new Replay();
        for(String id:Rules.IDS)State.prefs(absent.store).edit().putBoolean("selected_"+id,"mistake_record".equals(id)).apply();
        absent.page=new Ui();
        label(absent.page,"规则",120);label(absent.page,"奖品记录",490);label(absent.page,"兑换商城",490);
        label(absent.page,"每日问元宝",250);label(absent.page,"今日已完成",300);
        Engine.Summary absentRes=absent.run(false);
        ok(absentRes.scanComplete&&absentRes.completed==0&&absentRes.skipped==1&&absentRes.failed==0);
        ok(State.taskValue(absent.store,"","mistake_record").contains("今日无此任务"));

        // 5) Slide-up animation regression (Dec 27 bug): offscreen -> mid-slide -> settled sheet on 0/1 layout.
        int[] sheetFrame={0};
        boolean[] animatingSheet={false};
        ElementRecRun animRun=new ElementRecRun(false){
            @Override void welfare(){
                page=new Ui();
                label(page,"规则",120);label(page,"奖品记录",490);label(page,"兑换商城",490);
                label(page,"使用错题本录题功能",2100);
                label(page,"增加新录题 ("+(done>=3?1:0)+"/1)",2200);
                if(done<3){
                    Ui.Node btn=label(page,"去录题",2120);btn.rect=new Rect(934,2120,1169,2230);btn.clickable=true;
                }else{
                    label(page,"已完成",2120);
                }
            }
            @Override void sheet(){
                animatingSheet[0]=true;
                sheetFrame[0]=0;
                updateAnimatedSheet();
            }
            void updateAnimatedSheet(){
                int top=sheetFrame[0]==0?2790:(sheetFrame[0]==1?2610:2411);
                page=new Ui();
                label(page,"录入方式",top-556);
                Ui.Node fh=label(page,"从学习记录导入",top);
                fh.rect=new Rect(336,top,728,top+74);
                fh.clickable=true;
            }
            @Override Ui snapshot(){
                if(animatingSheet[0]){
                    updateAnimatedSheet();
                    if(sheetFrame[0]<3)sheetFrame[0]++;
                }
                return super.snapshot();
            }
            @Override void handle(String action){
                if("从学习记录导入".equals(action))animatingSheet[0]=false;
                super.handle(action);
            }
        };
        animRun.done=0;
        animRun.welfare();
        Engine.Summary animRes=animRun.run(false);
        ok(animRes.scanComplete&&animRes.completed==1&&animRes.failed==0&&animRun.done==3);
    }

    public static void main(String[] args)throws Exception{
        fullRun();
        recovery();
        guardedActions();
        scanning();
        completionPolicy();
        isolation();
        unknownAccounts();
        redemption();
        reports();
        pr2ReviewFixes();
        growthCenter297();
        dailyVoiceHome();
        drawerOverPhotoResult();
        mergedAndExperience298();
        redesignedMall298();
        bottomTaskScanResilience();
        sameTemplateNoSubtitle298();
        mistakeRecordFlow();
        System.out.println(checks+" engine flow & account checks passed");
    }
}
