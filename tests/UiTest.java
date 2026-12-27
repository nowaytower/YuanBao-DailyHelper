package local.yuanbao.helper;

import android.graphics.Rect;

public class UiTest {
    static int checks;
    static void ok(boolean b){checks++;if(!b)throw new AssertionError("Ui check "+checks);}
    static Ui.Node add(Ui u,String text,String desc,String cls,int y){
        Ui.Node n=new Ui.Node();n.text=text;n.desc=desc;n.cls=cls;n.enabled=n.visible=true;
        n.rect=new Rect(48,y,542,y+48);u.nodes.add(n);return n;
    }
    static void photoSendChecks(){
        // Honor BSN-AN00, Yuanbao 2.97: the clipped category above extends farther right.
        Ui page=new Ui();
        Ui.PhotoPlan plan=new Ui.PhotoPlan(0,1280,2788);
        Ui.Node editor=add(page,"变为胶片柔光","","android.widget.EditText",1363);
        editor.rect=new Rect(119,1363,1014,1531);
        Ui.Node arrow=add(page,"","","android.widget.Button",1363);
        arrow.rect=new Rect(1025,1363,1193,1531);
        Ui.Node tab=add(page,"","","android.view.View",1160);
        tab.clickable=true;
        tab.rect=new Rect(1218,1160,1280,1328);
        ok(plan.sendButton(page,3.5f)==arrow);
        page.nodes.remove(arrow);
        ok(plan.sendButton(page,3.5f)==null);
        tab.rect.bottom=1370;
        ok(plan.sendButton(page,3.5f)==null);
        page.nodes.add(arrow);
        tab.rect=new Rect(1218,1363,1280,1531);
        ok(plan.sendButton(page,3.5f)==arrow);
        arrow.cls="android.view.View";
        arrow.clickable=true;
        ok(plan.sendButton(page,3.5f)==arrow);
        tab.desc="发送消息";
        ok(plan.sendButton(page,3.5f)==tab);
        tab.desc="更多";
        editor.rect.top=1100;
        ok(plan.sendButton(page,3.5f)==arrow);
        arrow.desc="相册";
        ok(plan.sendButton(page,3.5f)==null);
    }
    static void photoPlanChecks(){
        photoSendChecks();
        Ui page=new Ui();
        Ui.Node title=add(page,"智能P图","","android.widget.TextView",80);
        Ui.Node character=add(page,"","小番茄","android.widget.ImageView",300);
        Ui.Node field=add(page,"","","android.widget.EditText",1200);
        Ui.Node send=add(page,"","","android.widget.Button",1200);
        send.rect=new Rect(552,1200,650,1280);
        Ui.PhotoPlan plan=new Ui.PhotoPlan(0,720,1600);
        Ui.Node second=add(page,"","柔光特效","android.view.View",800);
        Ui.Node first=add(page,"胶片柔光","","android.view.View",800);
        ok(plan.next(page)==first);
        ok(new Ui.PhotoPlan(1,720,1600).next(page)==second);
        page.nodes.remove(first);
        ok(plan.next(page)==second&&plan.effect.equals("柔光特效"));
        ok(!plan.ready(page));
        field.text="变为柔光特效";
        ok(plan.ready(page)&&plan.sendButton(page,2)==send);
        send.desc="更多";
        ok(plan.sendButton(page,2)==null);
        send.desc="发送";
        ok(plan.sendButton(page,2)==send);
        field.text="";
        second.desc="柔光特效";
        second.text="VIP";
        ok(plan.next(page)==null);
        second.text="";
        second.rect=new Rect(690,800,820,920);
        ok(plan.next(page)==null&&plan.swipeY==860);
        page.nodes.remove(second);
        Ui.Node tab=add(page,"","精选，已选中","android.view.View",1000);
        tab.rect=new Rect(10,1000,124,1060);
        Ui.Node rec=add(page,"推荐","","android.view.View",1000);
        rec.rect=new Rect(134,1000,240,1060);
        Ui.Node all=add(page,"","全部","android.view.View",1000);
        all.rect=new Rect(250,1000,360,1060);
        ok(plan.next(page)==rec);
        ok(plan.next(page)==all);
        ok(plan.next(page)==null&&plan.canWrite(page));
        title.text="AI修图";
        add(page,"换脸","","android.widget.Button",800);
        ok(plan.next(page)==null&&plan.canWrite(page));
        ok(!plan.ready(page));
        field.text="用户的草稿";
        ok(!plan.canWrite(page)&&!plan.ready(page));
        ok(!plan.diagnostic(page).contains(field.text));
        field.text=plan.prompt();
        ok(plan.ready(page));
        Ui.Node drawer=add(page,"","抽屉页入口","android.view.View",80);
        // Transparent overlay may leak underlying 抽屉页入口 while photo sheet is genuinely active; real chat chrome still blocks it.
        ok(plan.sheet(page));
        Ui.Node newChat=add(page,"","新建对话","android.view.View",80);
        ok(!plan.ready(page)&&!plan.canWrite(page));
        page.nodes.remove(newChat);
        // Overlay with no recognized categories or styles; keep the ordinary chat veto.
        page.nodes.remove(rec);page.nodes.remove(all);page.nodes.remove(tab);
        title.text="智能p图";
        ok(plan.hasTitle(page)&&plan.sheet(page)&&plan.canWrite(page));
        title.text="ai修图";
        ok(plan.hasTitle(page));
        field.text="\ufffc"+plan.prompt();
        ok(plan.promptMatches(page)&&plan.ready(page));
        Ui.Node upper=add(page,"","","android.widget.EditText",500);
        ok(plan.field(page)==field&&plan.ready(page));
        upper.text=plan.prompt();
        field.text="";
        ok(!plan.promptMatches(page)&&!plan.ready(page));
        field.text="\ufffc"+plan.prompt()+"其他内容";
        ok(!plan.ready(page)&&!plan.canWrite(page));
        page.nodes.remove(upper);
        field.text=plan.prompt();
        page.nodes.add(newChat);
        ok(!plan.sheet(page)&&!plan.ready(page));
        page.nodes.remove(newChat);
        page.nodes.add(rec);page.nodes.add(all);page.nodes.add(tab);
        page.nodes.remove(drawer);
        character.desc="这里曾经出现过小番茄";
        ok(!plan.ready(page)&&!plan.canWrite(page));
        character.desc="";
        ok(!plan.ready(page)&&!plan.canWrite(page));
        character.desc="小番茄";
        field.text="";
        title.text="全新修图界面";
        ok(plan.canWrite(page));
        field.text="\ufffc小番茄 ";
        ok(plan.canWrite(page));
        field.text="";
        title.enabled=false;
        title.text="智能P图";
        ok(plan.sheet(page));
        title.enabled=true;
        Ui.PhotoPlan later=new Ui.PhotoPlan(2,720,1600);
        ok(later.next(page)==rec);
        Ui.Node lateEffect=add(page,"清透阳光","","android.view.View",800);
        ok(later.next(page)==lateEffect);
        page.nodes.remove(lateEffect);
        title.text="本地相册";
        ok(!plan.canWrite(page)&&plan.next(page)==null);
        title.text="智能P图";
        add(page,"开通会员","","android.widget.Button",650);
        ok(!plan.canWrite(page)&&plan.next(page)==null);
        ok(!plan.canWrite(null)&&!plan.ready(null)&&plan.next(null)==null);

        // Yuanbao 2.98.0 Honor BSN-AN00: wide Hy Image3.5 preview pill pushes 精选 off-screen right.
        Ui v298=new Ui();
        add(v298,"","抽屉页入口","android.view.View",208).rect=new Rect(91,208,175,292);
        add(v298,"智能P图","","android.widget.TextView",209).rect=new Rect(525,209,755,292);
        add(v298,"","点击添加创作素材","android.view.View",729).rect=new Rect(1091,729,1161,799);
        Ui.Node bar=add(v298,"","","android.view.View",1270);
        bar.scrollable=true;bar.rect=new Rect(0,1270,1280,1410);
        add(v298,"Hy Image3.5 preview","","android.widget.TextView",1305).rect=new Rect(161,1305,647,1375);
        add(v298,"实用工具","","android.widget.TextView",1305).rect=new Rect(871,1305,1067,1375);
        Ui.Node ed298=add(v298,"\ufffc","","android.widget.EditText",1459);
        ed298.rect=new Rect(119,1459,1014,1627);
        Ui.Node tomato298=add(v298,"小番茄","","android.widget.TextView",1506);
        tomato298.rect=new Rect(203,1506,371,1580);
        Ui.Node send298=add(v298,"","","android.widget.Button",1459);
        send298.rect=new Rect(1025,1459,1193,1627);
        ok(v298.photoEditor()&&!v298.chatReady());
        v298.nodes.remove(tomato298);
        ok(v298.photoEditor()&&!v298.chatReady());
        v298.nodes.add(tomato298);
        Ui.PhotoPlan p298=new Ui.PhotoPlan(0,1280,2788);
        ok(p298.next(v298)==null&&p298.tabBarY(v298)==1340);
        Ui.Node feat298=add(v298,"精选","","android.widget.TextView",1305);
        feat298.rect=new Rect(27,1305,125,1375);
        ok(p298.next(v298)==feat298);
        Ui.Node fx0=add(v298,"胶片柔光","","android.widget.TextView",1148);fx0.rect=new Rect(359,1148,550,1198);
        Ui.Node fx1=add(v298,"柔光特效","","android.widget.TextView",1148);fx1.rect=new Rect(634,1148,825,1198);
        Ui.Node fx2=add(v298,"清透阳光","","android.widget.TextView",1148);fx2.rect=new Rect(909,1148,1100,1198);
        ok(new Ui.PhotoPlan(0,1280,2788).next(v298)==fx0);
        ok(new Ui.PhotoPlan(1,1280,2788).next(v298)==fx1);
        ok(new Ui.PhotoPlan(2,1280,2788).next(v298)==fx2);
        ok(p298.sendButton(v298,3.5f)==send298);
    }
    static Ui.Node row(Ui u,Ui.Node parent,String text,int y){
        Ui.Node n=add(u,text,"","android.view.View",y);
        if(parent!=null){parent.children.add(n);n.parent=parent;}
        return n;
    }

    static Ui layeredDrawer(String sibling){
        Ui page=new Ui();
        Ui.Node drawer=row(page,null,"",550);
        Ui.Node inner=row(page,drawer,"",600);
        row(page,inner,"5元话费券",700);
        row(page,inner,"立即兑换",1200);
        Ui.Node price=row(page,drawer,"",800);
        row(page,price,sibling,850);
        return page;
    }

    static Ui splitDrawer(String first,String rest){
        Ui page=layeredDrawer(first);
        Ui.Node part=page.either(first);
        row(page,part.parent,rest,850).rect=new Rect(550,850,700,898);
        return page;
    }

    static void regressionChecks(){
        Ui promo=new Ui();
        row(promo,null,"活动可获3000积分",400);
        Ui.Node close=row(promo,null,"关闭",500);
        ok(!promo.hasRewardPopupText()&&promo.findRewardCloseButton()==null);
        Ui notice=new Ui();
        row(notice,null,"开启通知权限，及时收到任务提醒",400);
        Ui.Node later=row(notice,null,"暂不开启",600);later.clickable=true;
        Ui.Node turnOn=row(notice,null,"去开启",600);turnOn.clickable=true;
        ok(notice.notificationPrompt());
        Ui.Node nd=notice.findNoticeDismissButton();
        ok(nd!=null&&"暂不开启".equals(Rules.normalized(nd.text)));
        Ui gain=new Ui();
        row(gain,null,"获得 20 积分",400);
        ok(gain.hasRewardPopupText());
        row(promo,null,"恭喜获得 1500积分",600);
        close.desc="立即参与";
        ok(promo.findRewardCloseButton()==null);
        Ui.Node ad=add(promo,"去看看","","android.widget.Button",1300);
        ad.rect=new Rect(520,1300,700,1380);ad.clickable=true;
        ok(promo.findTemplateSendButton(720,1600)==null);
        Ui shifted=new Ui();
        row(shifted,null,"关闭",1250).desc=close.desc;
        ok(shifted.current(close)==null);
        shifted.nodes.get(0).rect=close.rect;
        shifted.nodes.get(0).windowId=42;
        ok(shifted.current(close)==null);

        Ui cards=new Ui();
        Ui.Node parent=row(cards,null,"",50);
        row(cards,parent,"使用写作能力生成结果",200);
        Ui.Node hidden=row(cards,parent,"(3/3)",210);hidden.visible=false;
        Ui.Node counter=row(cards,parent,"(0/3)",250);
        row(cards,parent,"拍摄题目生成结果",450);
        row(cards,parent,"",495).desc="1/3";
        row(cards,parent,"使用P图能力生成结果",700);
        row(cards,parent,"(2/3)",760);
        ok(cards.progressForId("writing")[0]==0);
        ok(cards.progressForId("photo_question")[0]==1);
        ok(cards.progressForId("photo_edit")[0]==2);
        counter.visible=false;
        ok(cards.progressForId("writing")==null);
        ok(!Ui.texts(parent).contains("3/3"));
        Ui shared=new Ui();
        Ui.Node group=row(shared,null,"",40);
        row(shared,group,"去写作",180);
        row(shared,group,"去拍题 已领取",220);
        ok(shared.progressForId("writing")==null);
        ok(shared.progressForId("photo_question")[0]==1);
        Ui offset=new Ui();
        Ui.Node parentRow=row(offset,null,"",60);
        row(offset,parentRow,"使用写作能力生成结果",200);
        row(offset,parentRow,"拍摄题目生成结果",400);
        row(offset,parentRow,"1/1",396).rect=new Rect(550,396,680,452);
        ok(offset.progressForId("writing")==null);
        int[] photo=offset.progressForId("photo_question");
        ok(photo!=null&&photo[0]==1&&photo[1]==1);
        for(String value:new String[]{"1/1","已领取"}){
            Ui merged=new Ui();
            Ui.Node listRoot=row(merged,null,"",60);
            row(merged,listRoot,"使用写作能力生成结果",200);
            row(merged,listRoot,"拍摄题目生成结果 使用P图能力生成结果",320);
            row(merged,listRoot,value,370);
            ok(merged.progressForId("writing")==null);
            ok(merged.progressForId("photo_question")==null&&merged.progressForId("photo_edit")==null);
            merged.either("拍摄题目生成结果 使用P图能力生成结果").enabled=false;
            ok(merged.progressForId("writing")==null);
        }

        Ui wallet=new Ui();
        row(wallet,null,"每日问元宝得积分",100);
        row(wallet,null,"1500",180);
        ok(wallet.readPoints(1600)==-1);
        row(wallet,null,"我的积分 3000",75);
        ok(wallet.welfare()&&!wallet.mallPage()&&wallet.readPoints(1600)==3000);
        row(wallet,null,"全部商品",300);
        ok(!wallet.welfare()&&wallet.mallPage());
        Ui rewards=new Ui();
        Ui.Node block=row(rewards,null,"",60);
        row(rewards,block,"我的积分",80);
        row(rewards,block,"1500",150);
        row(rewards,block,"任务奖励",190);
        ok(rewards.readPoints(1600)==-1);
        row(rewards,block,"兑换商城",250);
        row(rewards,block,"奖品记录",250);
        ok(rewards.readPoints(1600)==-1);
        Ui.Node rewardLabel=rewards.either("任务奖励");
        rewardLabel.enabled=false;
        ok(rewards.readPoints(1600)==-1);
        rewardLabel.enabled=true;
        row(rewards,block,"20500",80).rect=new Rect(550,80,700,128);
        ok(rewards.readPoints(1600)==20500);
        Ui other=new Ui();
        row(other,null,"今日已完成",900);
        ok(!other.dailyCompleted());
        row(other,null,"每日问元宝",200);
        row(other,null,"趣问元宝",500);
        ok(!other.dailyCompleted());
        Ui daily=new Ui();
        row(daily,null,"每日问元宝",300);
        Ui.Node boundary=row(daily,null,"拍摄题目生成结果",400);
        Ui.Node badge=row(daily,null,"今日已完成",396);
        badge.rect=new Rect(550,396,680,452);
        ok(!daily.dailyCompleted());
        boundary.text="拍摄题目生成结果 使用P图能力生成结果";
        badge.rect=new Rect(550,460,680,508);
        ok(!daily.dailyCompleted());
        boundary.enabled=false;
        ok(!daily.dailyCompleted());

        Ui editor=new Ui();
        row(editor,null,"发送",90).clickable=true;
        add(editor,"草稿","","android.widget.EditText",1300);
        Ui.Node send=row(editor,null,"发送",1300);
        send.rect=new Rect(550,1300,650,1348);
        ok(editor.findChatSendButton(720,1600)==send);
        editor.nodes.remove(send);
        ok(editor.findChatSendButton(720,1600)==null);

        Ui list=new Ui();
        for(int i=0;i<12;i++)row(list,null,"标签"+i,50*i);
        Ui.Node timer=row(list,null,"剩余 08:05:01",850);
        String key=list.scrollFingerprint();
        timer.text="剩余 08:05:00";
        ok(key.equals(list.scrollFingerprint()));
        Ui.Node middle=list.nodes.get(5);
        middle.rect=new Rect(48,300,542,348);
        ok(!key.equals(list.scrollFingerprint()));
        middle.rect=new Rect(48,250,542,298);
        ok(key.equals(list.scrollFingerprint()));
        row(list,null,"去P图 (1/3)",1000);
        ok(!key.equals(list.scrollFingerprint()));

        Ui mall=new Ui();
        row(mall,null,"15元话费券",600);
        row(mall,null,"兑换",700);
        ok(!mall.findMallCard("5元话费券",720,1600).found);
        ok(mall.findMallCard("15元话费券",720,1600).actionNode!=null);
        ok(!Ui.productLabel("超值 15元话费券 20万积分","5元话费券"));
        Ui confirm=new Ui();
        Ui.Node title=row(confirm,null,"5元话费券",700);
        Ui.Node price=row(confirm,null,"10万积分",900);
        Ui.Node button=row(confirm,null,"立即兑换",1200);
        MallCatalog.Item item=MallCatalog.findByName("5元话费券");
        for(Ui split:new Ui[]{splitDrawer("所需积分：150,","500积分"),splitDrawer("所需积分：150","，500积分"),
                splitDrawer("所需积分：100,","00积分"),layeredDrawer("所需积分：150,")}){
            ok(!split.safeRedeem(split.either("立即兑换"),item,300000));
        }
        Ui exactPrice=splitDrawer("所需积分：100,","000积分");
        ok(exactPrice.safeRedeem(exactPrice.either("立即兑换"),item,300000));
        Ui detached=splitDrawer("所需积分：150",",");
        row(detached,detached.either(",").parent,"500积分",850);
        ok(!detached.safeRedeem(detached.either("立即兑换"),item,300000));
        for(String sibling:new String[]{"所需积分：200000","20万积分","15元话费券 10万积分","","10万积分"}){
            Ui sheet=layeredDrawer(sibling);
            ok(sheet.safeRedeem(sheet.either("立即兑换"),item,300000)==sibling.equals("10万积分"));
        }
        Ui disabled=layeredDrawer("10万积分");
        row(disabled,disabled.nodes.get(0),"所需积分：200000",940).enabled=false;
        ok(!disabled.safeRedeem(disabled.either("立即兑换"),item,300000));
        // Real WebView confirmation sheet overlaying background mall cards & sold-out items.
        Ui webOverlay=new Ui();
        Ui.Node webRoot=row(webOverlay,null,"",0);
        Ui.Node bgMall=row(webOverlay,webRoot,"",100);
        row(webOverlay,bgMall,"全部商品",120);
        row(webOverlay,bgMall,"我的积分 300000",160);
        row(webOverlay,bgMall,"15元话费券",300);
        row(webOverlay,bgMall,"兑换",360);
        row(webOverlay,bgMall,"已兑完",420);
        Ui.Node sheetBox=row(webOverlay,webRoot,"",760);
        Ui.Node sheetPriceBox=row(webOverlay,sheetBox,"",820);
        Ui.Node sheetPrice=row(webOverlay,sheetPriceBox,"所需积分：100,000",840);
        Ui.Node sheetActionBox=row(webOverlay,sheetBox,"",960);
        row(webOverlay,sheetActionBox,"5元话费券",980);
        Ui.Node sheetConfirm=row(webOverlay,sheetActionBox,"立即兑换",1180);
        ok(webOverlay.safeRedeem(sheetConfirm,item,300000));
        sheetPrice.text="所需积分：200,000";
        ok(!webOverlay.safeRedeem(sheetConfirm,item,300000));
        sheetPrice.text="所需积分：100,000";
        row(webOverlay,sheetBox,"已达上限",900);
        ok(!webOverlay.safeRedeem(sheetConfirm,item,300000));
        // Unseparated split digits & drawer with outer balance+overprice and inner discount must be rejected.
        for(Ui splitNoComma:new Ui[]{splitDrawer("所需积分：150","500积分"),splitDrawer("所需积分：1","5万积分")}){
            ok(!splitNoComma.safeRedeem(splitNoComma.either("立即兑换"),item,300000));
        }
        Ui discountTrap=layeredDrawer("所需积分：200000");
        row(discountTrap,discountTrap.nodes.get(0),"我的积分 300000",780);
        row(discountTrap,discountTrap.either("立即兑换").parent,"优惠1000积分",1020);
        ok(!discountTrap.safeRedeem(discountTrap.either("立即兑换"),item,300000));
        // Long (>60-char) middle card text changes must change scrollFingerprint().
        Ui longList=new Ui();
        row(longList,null,"兑换商城",80);
        Ui.Node longCard=row(longList,null,"这是一段超过六十个字符的普通活动说明文案用于验证滚屏指纹在固定顶部和底部栏时不会忽略长文本内容变化情况第一版内容继续补充长度到足够长",500);
        row(longList,null,"底栏",1500);
        String longFp=longList.scrollFingerprint();
        longCard.text="这是一段超过六十个字符的普通活动说明文案用于验证滚屏指纹在固定顶部和底部栏时不会忽略长文本内容变化情况第二版内容继续补充长度到足够长";
        ok(!longFp.equals(longList.scrollFingerprint()));
        // Multi-line task title (height 96) owns a badge overlapping its top half (y=396..444).
        Ui multiLine=new Ui();
        row(multiLine,null,"每日问元宝得积分",300);
        Ui.Node tallNext=row(multiLine,null,"拍摄题目生成结果 使用P图能力生成结果",400);
        tallNext.rect=new Rect(48,400,400,496);tallNext.enabled=false;
        Ui.Node tallDone=row(multiLine,null,"今日已完成",396);
        tallDone.rect=new Rect(420,396,640,444);
        ok(!multiLine.dailyCompleted());
        ok(confirm.safeRedeem(button,item,200000));
        ok(!confirm.safeRedeem(button,item,99999));
        price.text="200,000积分";
        ok(!confirm.safeRedeem(button,item,300000));
        price.text="所需积分：200000";
        ok(!confirm.safeRedeem(button,item,300000));
        price.text="10万积分";
        title.text="15元话费券";
        ok(!confirm.safeRedeem(button,item,300000));
        row(confirm,null,"5元话费券",600);
        ok(!confirm.safeRedeem(button,item,300000));

        title.text="15元话费券 10万积分";
        ok(!confirm.safeRedeem(button,item,300000));
        title.text="兑换";
        ok(!confirm.safeRedeem(button,item,300000));
        Ui wrapped=new Ui();
        Ui.Node wrapper=row(wrapped,null,"",600);
        row(wrapped,wrapper,"5元话费券",600);
        Ui.Node sibling=row(wrapped,null,"兑换",700);
        ok(wrapped.findMallCard(item.name,720,1600).actionNode==sibling);
        row(wrapped,null,"15元话费券 30万积分",660);
        ok(wrapped.findMallCard(item.name,720,1600).actionNode==null);

        Ui auth=new Ui();
        row(auth,null,"小明同学",200);
        Ui.Node allow=row(auth,null,"允许",1200);allow.clickable=true;
        ok(auth.authButton("小明同学")==null);
        row(auth,null,"腾讯元宝申请使用",500);
        ok(auth.authButton("小明")==null);
        ok(auth.authButton("小明同学")==allow);
        Ui.Node second=row(auth,null,"当前账号：乙",270);
        ok(auth.authButton("小明同学")==null);
        second.text="切换账号";
        ok(auth.authButton("小明同学")==null);
        second.text="其他账号";
        ok(auth.authButton("小明同学")==null);
        second.text="乙";
        ok(auth.authButton("小明同学")==null);
        second.text="当前账号：小明同学";
        ok(auth.authButton("小明同学")==allow);
        Ui request=new Ui();
        Ui.Node permission=row(request,null,"腾讯元宝申请使用乙的头像和昵称",200);
        Ui.Node identity=row(request,null,"甲",400);
        Ui.Node consent=row(request,null,"允许",1200);
        consent.clickable=true;
        ok(request.authButton("甲")==null);
        permission.text="腾讯元宝申请获得乙";
        ok(request.authButton("甲")==null);
        permission.text="腾讯元宝申请使用甲的朋友的头像";
        ok(request.authButton("甲")==null);
        permission.text="腾讯元宝申请使用甲的头像和昵称";
        ok(request.authButton("甲")==consent);
        permission.text="腾讯元宝申请使用";
        identity.text="头像";
        ok(request.authButton("头像")==null);
        ok(request.authButton("允许")==null);
        ok(request.authButton(permission.text)==null);
        Ui bindings=new Ui();
        Ui.Node mergedBindings=row(bindings,null,"微信 甲 QQ 乙",300);
        ok(bindings.detectProviderInAccountSettings().isEmpty());
        mergedBindings.text="微信 甲";
        ok(bindings.detectProviderInAccountSettings().equals("wx"));
        Ui adCard=new Ui();
        Ui.Node adParent=row(adCard,null,"立即参与",400);
        adParent.clickable=true;
        Ui.Node x=row(adCard,adParent,"关闭",410);
        ok(!Ui.safeCloseTarget(x,720,1600));
        adParent.text="";
        adParent.rect=new Rect(0,100,720,1500);
        ok(!Ui.safeCloseTarget(x,720,1600));

        // 1. Multi-row composer: "发送消息" in toolbar row right below EditText, header "发送" at y=90 still rejected.
        Ui multiRow=new Ui();
        row(multiRow,null,"发送",90).clickable=true;
        Ui.Node multiEd=add(multiRow,"","","android.widget.EditText",1200);
        multiEd.rect=new Rect(40,1200,560,1290);
        Ui.Node belowSend=add(multiRow,"发送消息","","android.widget.Button",1310);
        belowSend.clickable=true;
        belowSend.rect=new Rect(560,1310,660,1380);
        ok(multiRow.findChatSendButton(720,1600)==belowSend);

        // 2. Real Yuanbao welfare center header: "规则 / 积分 / 18500 / 奖品记录 / 兑换商城 / 距本轮结束还有".
        Ui realHeader=new Ui();
        row(realHeader,null,"规则",120).rect=new Rect(40,120,120,160);
        row(realHeader,null,"积分",120).rect=new Rect(140,120,195,160);
        row(realHeader,null,"18500",120).rect=new Rect(200,120,310,160);
        row(realHeader,null,"奖品记录",120).rect=new Rect(420,120,540,160);
        row(realHeader,null,"兑换商城",120).rect=new Rect(560,120,680,160);
        row(realHeader,null,"距本轮结束还有",240);
        ok(realHeader.readPoints(1600)==18500);

        // 3. "开启签到提醒" modal vs normal welfare page with only "签到提醒".
        Ui reminderModal=new Ui();
        row(reminderModal,null,"每日问元宝",200);
        row(reminderModal,null,"开启签到提醒",950);
        Ui.Node modalClose=row(reminderModal,null,"关闭",1250);
        ok(reminderModal.hasRewardPopupText()&&reminderModal.findRewardCloseButton()==modalClose);
        Ui normalWelfare=new Ui();
        row(normalWelfare,null,"每日问元宝",200);
        row(normalWelfare,null,"签到提醒",240);
        row(normalWelfare,null,"关闭",1250);
        ok(!normalWelfare.hasRewardPopupText()&&normalWelfare.findRewardCloseButton()==null);

        // 4. safeRedeem: balance prefixes ("可用积分：", "剩余积分 ") are skipped while real overpriced cost still fails.
        Ui balanceDrawer=layeredDrawer("10万积分");
        Ui.Node priceParent=balanceDrawer.either("10万积分").parent;
        row(balanceDrawer,priceParent,"可用积分：300000积分",760);
        row(balanceDrawer,priceParent,"剩余积分 200000积分",790);
        ok(balanceDrawer.safeRedeem(balanceDrawer.either("立即兑换"),item,300000));
        row(balanceDrawer,priceParent,"200000积分",880);
        ok(!balanceDrawer.safeRedeem(balanceDrawer.either("立即兑换"),item,300000));

        // 5. Yuanbao 2.97.0 Growth Center: chat pill, drawer entry, header balance without "积分" text, and "问元宝得积分" vs "趣问元宝得积分".
        Ui growthChat=new Ui();
        add(growthChat,"","抽屉页入口","android.view.View",92);
        add(growthChat,"","新建对话","android.view.View",92);
        add(growthChat,"","","android.widget.EditText",2150);
        Ui.Node growthPill=add(growthChat,"成长中心","","android.widget.TextView",2050);
        ok(growthChat.chatReady()&&growthChat.findWelfarePill(2400)==growthPill);

        Ui growthDrawer=new Ui();
        add(growthDrawer,"成果空间","","android.widget.TextView",400);
        Ui.Node sideGrowth=add(growthDrawer,"成长中心","","android.widget.TextView",520);
        sideGrowth.rect=new Rect(120,520,380,580);
        Ui.Node bgGrowthPill=add(growthDrawer,"成长中心","","android.widget.TextView",2050);
        bgGrowthPill.rect=new Rect(350,2050,550,2110);
        ok(growthDrawer.drawerOpen());
        ok(growthDrawer.findSidebarWelfareEntry(1080,2400)==sideGrowth);

        Ui growthPage=new Ui();
        row(growthPage,null,"规则",120).rect=new Rect(960,120,1040,180);
        row(growthPage,null,"25000",490).rect=new Rect(160,490,320,545);
        row(growthPage,null,"奖品记录",490).rect=new Rect(500,490,660,545);
        row(growthPage,null,"兑换商城",490).rect=new Rect(740,490,940,545);
        Ui.Node dailyHeading=row(growthPage,null,"问元宝得积分",670);
        row(growthPage,null,"倒计时3天 | 签到提醒",740);
        Ui.Node dailyGo=row(growthPage,null,"去提问",690);
        dailyGo.rect=new Rect(810,690,990,760);
        row(growthPage,null,"趣问元宝得积分",1130);
        row(growthPage,null,"点击查看趣味内容 (0/2)",1130);
        Ui.Node funGo=row(growthPage,null,"去提问",1490);
        funGo.rect=new Rect(200,1490,350,1545);
        row(growthPage,null,"探索更多任务",1860);
        row(growthPage,null,"当日凌晨0点更新任务",1860);
        row(growthPage,null,"邀2名新用户得奖励",2000);
        row(growthPage,null,"去邀请",2020);
        ok(growthPage.welfare()&&!growthPage.mallPage()&&growthPage.atWelfareTop());
        ok(growthPage.readPoints(2400)==25000);
        ok(growthPage.findDailyAskButton(1080,2400)==dailyGo);
        int[] growthDaily=growthPage.progressForId("daily");
        int[] growthFun=growthPage.progressForId("fun");
        ok(growthDaily!=null&&growthDaily[0]==0&&growthDaily[1]==1);
        ok(growthFun!=null&&growthFun[0]==0&&growthFun[1]==2);
        dailyGo.text="今日已完成";
        int[] growthDailyDone=growthPage.progressForId("daily");
        ok(growthDailyDone!=null&&growthDailyDone[0]==1&&growthDailyDone[1]==1);
    }

    static void newChatHomeChecks(){
        // 元宝 2.98+ 对话首页：Hi 问候 + 快速 + 成长中心 + 按住说话/拍照，且没有旧版「抽屉页入口」。
        Ui voice=new Ui();
        add(voice,"Hi，RadiantResilient","","android.widget.TextView",300);
        add(voice,"使用AI功能，得积分兑好礼","","android.widget.TextView",380);
        add(voice,"快速","","android.widget.TextView",900);
        add(voice,"成长中心","","android.widget.TextView",2050);
        Ui.Node talk=add(voice,"按住说话","","android.widget.Button",2150);
        add(voice,"拍照","","android.widget.Button",2150);
        ok(voice.chatHomeChrome());
        ok(voice.chatVoiceMode());
        ok(!voice.chatReady());
        ok(voice.chatVoiceSwitchButton()==talk);

        // 带明确键盘切换按钮时优先点击该按钮。
        Ui labeled=new Ui();
        add(labeled,"Hi，RadiantResilient","","android.widget.TextView",300);
        add(labeled,"快速","","android.widget.TextView",900);
        add(labeled,"成长中心","","android.widget.TextView",2050);
        add(labeled,"按住说话","","android.widget.Button",2150);
        Ui.Node kb=add(labeled,"","切换为键盘输入","android.widget.ImageView",2150);
        ok(labeled.chatVoiceMode());
        ok(labeled.chatVoiceSwitchButton()==kb);

        // 新版对话页有文字输入框但缺少「抽屉页入口」：仍识别为可输入聊天页。
        Ui typed=new Ui();
        add(typed,"Hi，RadiantResilient","","android.widget.TextView",300);
        add(typed,"快速","","android.widget.TextView",900);
        Ui.Node typedEditor=add(typed,"","发消息或按住说话...","android.widget.EditText",2150);
        ok(typed.chatReady());
        ok(!typed.chatVoiceMode());
        ok(typed.dailyChatComposer()==typedEditor);

        // 搜索框与底部输入框并存时，每日提问取最底部输入框。
        Ui dual=new Ui();
        add(dual,"Hi，RadiantResilient","","android.widget.TextView",300);
        add(dual,"快速","","android.widget.TextView",900);
        add(dual,"搜索","","android.widget.EditText",200);
        Ui.Node bottom=add(dual,"","发消息或按住说话...","android.widget.EditText",2150);
        ok(dual.composer()==null);
        ok(dual.chatReady());
        ok(dual.dailyChatComposer()==bottom);
        ok(dual.inputEditor()==bottom);

        // 2.98+ 新抽屉：元宝派 / 资料库 / 技能 / 分组（不再有创建分组/成果空间/批量操作）
        Ui newDrawer=new Ui();
        add(newDrawer,"成长中心","","android.widget.TextView",700);
        add(newDrawer,"元宝派","","android.widget.TextView",820);
        add(newDrawer,"技能","","android.widget.TextView",900);
        add(newDrawer,"分组","","android.widget.TextView",980);
        ok(newDrawer.drawerOpen());
        // 聊天首页带成长中心 + 语音按钮时不能被误判为抽屉
        ok(!voice.drawerOpen());
        ok(!labeled.drawerOpen());
    }
    public static void main(String[] args){
        photoPlanChecks();
        regressionChecks();
        newChatHomeChecks();
        // Chat homepage with direct Welfare Center pill and top-right "新建对话" button.
        Ui chat=new Ui();add(chat,"","抽屉页入口","android.view.View",92);
        add(chat,"","新建对话","android.view.View",92);
        add(chat,"","写下目标与时间，生成专属计划","android.widget.EditText",1416);
        Ui.Node pill=add(chat,"福利中心","","android.widget.TextView",1329);
        ok(chat.chatReady());ok(!chat.drawerOpen());ok(!chat.loading());
        ok(chat.findWelfarePill(1600)==pill);

        Ui learning=new Ui();
        Ui.Node draft=add(learning,"帮我解释”abandon“的含义","","android.widget.EditText",1200);
        Ui.Node send=add(learning,"","发送消息","android.widget.Button",1200);
        send.clickable=true;
        send.rect=new Rect(550,1200,610,1248);
        Ui.Node card=add(new Ui(),"去翻译","","android.widget.Button",300);
        Ui.LearningDrafts history=new Ui.LearningDrafts();
        Ui.LearningTurn slow=new Ui.LearningTurn(history,card);
        ok(slow.awaitingExit(true,0));
        ok(slow.awaitingExit(true,1800));
        ok(!slow.awaitingExit(false,2000));
        ok(!slow.awaitingExit(true,2400)); // A genuine return should not wait.
        ok(!new Ui.LearningTurn(history,card).awaitingExit(true,3500));
        Ui.LearningTurn unknown=new Ui.LearningTurn(history,card);
        ok(unknown.observe(learning)==null && unknown.observe(learning)==null);
        history.remember(chat);
        Ui.LearningTurn translation=new Ui.LearningTurn(history,card);
        ok(translation.observe(learning)==null);
        ok(translation.observe(learning)==send);
        ok(translation.observe(learning)==null);
        Ui.LearningTurn repeat=new Ui.LearningTurn(history,card);
        ok(repeat.observe(learning)==null && repeat.closed);

        card.text="去转述";
        draft.text="把这句话换个说法";
        Ui.LearningTurn future=new Ui.LearningTurn(history,card);
        send.enabled=false;
        ok(future.observe(learning)==null && future.observe(learning)==null);
        send.enabled=true;
        ok(future.observe(learning)==send);
        draft.text="我的私人草稿";
        history.remember(learning);
        Ui.LearningTurn prior=new Ui.LearningTurn(history,card);
        ok(prior.observe(learning)==null && prior.closed);
        draft.text="新的预填题目";
        Ui.LearningTurn changed=new Ui.LearningTurn(history,card);
        ok(changed.observe(learning)==null);
        draft.text="中途修改过的文字";
        ok(changed.observe(learning)==null && changed.closed);
        Ui.LearningTurn hint=new Ui.LearningTurn(history,card);
        draft.hint=true;
        ok(hint.observe(learning)==null && hint.observe(learning)==null);
        draft.hint=false;
        card.desc=draft.text;
        Ui.LearningTurn exact=new Ui.LearningTurn(new Ui.LearningDrafts(),card);
        ok(exact.observe(learning)==null && exact.observe(learning)==send);
        Ui.LearningTurn automatic=new Ui.LearningTurn(history,card);
        ok(automatic.observe(learning)==null);
        Ui.Node stop=add(learning,"","停止生成","android.view.View",800);
        ok(automatic.observe(learning)==null && automatic.closed);
        stop.visible=false;
        ok(automatic.observe(learning)==null);

        // Sidebar drawer open.
        Ui drawer=new Ui();add(drawer,"","搜索","android.view.View",80);
        add(drawer,"福利中心","","android.widget.TextView",367);
        ok(drawer.drawerOpen());ok(!drawer.chatReady());ok(drawer.findWelfarePill(1600)==null);

        // Loading skeleton.
        Ui loading=new Ui();add(loading,"skeleton","","android.view.View",100);
        ok(loading.loading());ok(!loading.chatReady());

        // Scrolled Welfare Center (top "兑换商城" scrolled off, still recognized).
        Ui scrolled=new Ui();
        add(scrolled,"每日任务","","android.widget.TextView",400);
        add(scrolled,"当日凌晨0点更新任务","","android.widget.TextView",450);
        add(scrolled,"使用写作能力生成结果，已完成 (1/3)","","android.widget.TextView",700);
        ok(scrolled.welfare());ok(!scrolled.atWelfareTop());
        ok(scrolled.hasTaskMarker("writing"));
        ok(!scrolled.hasTaskMarker("photo_edit"));
        int[] wp=scrolled.progressForId("writing");
        ok(wp!=null&&wp[0]==1&&wp[1]==3);

        // Daily "去提问" does not collide with Fun cards "去提问".
        Ui top=new Ui();
        add(top,"每日问元宝得积分","","android.widget.TextView",360);
        Ui.Node dailyBtn=add(top,"去提问","","android.widget.TextView",370);
        add(top,"趣问元宝得积分","","android.widget.TextView",800);
        add(top,"去提问","","android.widget.TextView",1050);
        add(top,"去提问","","android.widget.TextView",1050);
        ok(top.findDailyAskButton()==dailyBtn);
        ok(top.find("去提问",false)!=null); // Never throws on multiple matches.

        // Node refresh picks nearest match when moved.
        Ui old=new Ui();Ui.Node button=add(old,"福利中心","","android.widget.TextView",367);
        Ui moved=new Ui();Ui.Node fresh=add(moved,"福利中心","","android.widget.TextView",410);
        add(moved,"福利中心","","android.widget.TextView",900);
        ok(moved.current(button)==fresh);
        Ui missing=new Ui();add(missing,"兑换商城","","android.widget.TextView",367);
        ok(missing.current(button)==null);

        // Reward close button detection by UI node.
        Ui reward=new Ui();
        add(reward,"恭喜获得 1500积分","","android.widget.TextView",700);
        Ui.Node close=add(reward,"关闭","","android.widget.Button",1200);
        ok(reward.findRewardCloseButton()==close);

        // Same-template detail page send button (bottommost rightmost clickable Button).
        Ui tpl=new Ui();
        Ui.Node expand=new Ui.Node();expand.text="";expand.desc="";expand.cls="android.widget.Button";expand.enabled=expand.visible=expand.clickable=true;
        expand.rect=new Rect(574,1278,670,1374);tpl.nodes.add(expand);
        Ui.Node tplSend=new Ui.Node();tplSend.text="";tplSend.desc="";tplSend.cls="android.widget.Button";tplSend.enabled=tplSend.visible=tplSend.clickable=true;
        tplSend.rect=new Rect(574,1468,670,1552);tpl.nodes.add(tplSend);
        ok(tpl.findTemplateSendButton(720,1600)==tplSend);

        // Same-template welfare marker & progress.
        Ui tplWelfare=new Ui();
        add(tplWelfare,"做同款模版得积分","","android.widget.TextView",600);
        add(tplWelfare,"试试大家都在玩的模版，已完成 (1/3)","","android.widget.TextView",660);
        ok(tplWelfare.welfare());
        ok(tplWelfare.hasTaskMarker("same_template"));
        int[] tp=tplWelfare.progressForId("same_template");
        ok(tp!=null&&tp[0]==1&&tp[1]==3);

        // Stable page fingerprint ignores ticking countdown timers.
        Ui t1=new Ui();add(t1,"距结束还有 04:12:24","","android.widget.TextView",300);
        Ui t2=new Ui();add(t2,"距结束还有 04:12:23","","android.widget.TextView",300);
        ok(t1.stableDescribe().equals(t2.stableDescribe()));

        // ContentDescription-only WebView nodes (newer Android 14/15 Chromium WebView).
        Ui descOnly=new Ui();
        add(descOnly,"","每日问元宝得积分","android.view.View",300);
        add(descOnly,"","今日已完成","android.view.View",310);
        add(descOnly,"","试试大家都在玩的模版，已完成 (2/3)","android.view.View",620);
        ok(descOnly.dailyCompleted());
        int[] dp=descOnly.progressForId("same_template");
        ok(dp!=null&&dp[0]==2&&dp[1]==3);

        // High-DPI / large-font findDailyAskButton when vertical offset > 500px but above funY.
        Ui hiDpiDaily=new Ui();
        add(hiDpiDaily,"每日问元宝得积分","","android.widget.TextView",400);
        Ui.Node hiAsk=add(hiDpiDaily,"去提问","","android.widget.TextView",960);
        add(hiDpiDaily,"做同款模版得积分","","android.widget.TextView",1350);
        ok(hiDpiDaily.findDailyAskButton()==hiAsk);

        // Compact 720x1280 dark-mode Exchange Mall vs Welfare Center mutual exclusion & card match.
        Ui mall720=new Ui();
        add(mall720,"全部商品","","android.widget.TextView",160);
        add(mall720,"我的积分","","android.widget.TextView",200);
        Ui.Node qqTitle=new Ui.Node();qqTitle.text="QQ超级会员1天卡";qqTitle.desc="";qqTitle.cls="android.widget.TextView";qqTitle.enabled=qqTitle.visible=true;
        qqTitle.rect=new Rect(400,680,660,735);mall720.nodes.add(qqTitle);
        Ui.Node qqBtn=new Ui.Node();qqBtn.text="兑换";qqBtn.desc="";qqBtn.cls="android.widget.TextView";qqBtn.enabled=qqBtn.visible=qqBtn.clickable=true;
        qqBtn.rect=new Rect(428,752,628,816);mall720.nodes.add(qqBtn);
        ok(mall720.mallPage());
        ok(!mall720.welfare());
        Ui.MallCardMatch match720=mall720.findMallCard("QQ超级会员1天卡",720,1280);
        ok(match720!=null&&match720.actionNode==qqBtn);

        // Android 15 System WebView 1080x2400 template detail page (real MuMu capture).
        Ui tpl1080=new Ui();
        Ui.Node tplTitle=new Ui.Node();tplTitle.text="中式蓝旗袍写真";tplTitle.desc="";tplTitle.cls="android.widget.TextView";tplTitle.enabled=tplTitle.visible=true;
        tplTitle.rect=new Rect(88,160,420,220);tpl1080.nodes.add(tplTitle);
        Ui.Node tplSend1080=new Ui.Node();tplSend1080.text="";tplSend1080.desc="";tplSend1080.cls="android.widget.Button";tplSend1080.enabled=tplSend1080.visible=tplSend1080.clickable=true;
        tplSend1080.rect=new Rect(879,2218,1011,2350);tpl1080.nodes.add(tplSend1080);
        ok(tpl1080.findTemplateSendButton(1080,2400)==tplSend1080);
        ok("中式蓝旗袍写真".equals(tpl1080.templateTitle(2400)));

        // Mine page must not be misclassified as Sidebar drawer.
        Ui mine=new Ui();add(mine,"返回","","android.view.View",92);
        add(mine,"","用户头像","android.view.View",200);
        add(mine,"成果空间","","android.widget.TextView",500);
        add(mine,"福利中心","","android.widget.TextView",620);
        ok(mine.minePage());ok(!mine.drawerOpen());ok(!mine.chatReady());

        // Visitor home & half-screen/phone login must not be treated as logged-in chatReady.
        Ui guest=new Ui();add(guest,"","抽屉页入口","android.view.View",92);
        add(guest,"登录","","android.widget.TextView",92);
        add(guest,"Hi，用户12345","","android.widget.TextView",300);
        add(guest,"登录即可体验更多功能","","android.widget.TextView",360);
        add(guest,"","发消息或按住说话...","android.widget.EditText",1400);
        ok(guest.visitorHome());ok(!guest.chatReady());

        Ui halfLogin=new Ui();add(halfLogin,"登录后创建全新对话","","android.widget.TextView",900);
        add(halfLogin,"手机登录","","android.widget.Button",1100);
        ok(halfLogin.loginPage());ok(!halfLogin.chatReady());

        // Smart Photo Edit has EditText & 抽屉页入口 but must not match chatReady.
        Ui editor=new Ui();add(editor,"","抽屉页入口","android.view.View",92);
        add(editor,"智能P图","","android.widget.TextView",180);
        add(editor,"精选","","android.widget.TextView",900);
        add(editor,"","输入修图要求","android.widget.EditText",1400);
        ok(editor.photoEditor());ok(!editor.chatReady());

        // Scrolled welfare reward integer must not be misread as wallet points.
        Ui scrolledPts=new Ui();add(scrolledPts,"使用写作能力生成结果","","android.widget.TextView",400);
        add(scrolledPts,"1500","","android.widget.TextView",220);
        ok(scrolledPts.readPoints(1600)==-1);
        Ui topPts=new Ui();add(topPts,"兑换商城","","android.widget.TextView",160);
        add(topPts,"奖品记录","","android.widget.TextView",160);
        add(topPts,"20500","","android.widget.TextView",220);
        ok(topPts.readPoints(1600)==20500);
        Ui partial=new Ui();
        add(partial,"每日问元宝得积分","","android.widget.TextView",100);
        add(partial,"签到提醒","","android.widget.TextView",160);
        ok(partial.atWelfareTop() && partial.mallEntry(1600)==null);
        Ui.Node wallet=add(partial,"","兑换商城","android.view.View",1700);
        ok(partial.mallEntry(1600)==null);
        wallet.rect=new Rect(800,180,1050,240);
        ok(partial.mallEntry(1600)==wallet);
        wallet.visible=false;
        ok(partial.mallEntry(1600)==null);
        ok(topPts.mallEntry(1600)!=null);

        // Normal Welfare Center with "5000积分" and a "关闭" button must not false-trigger reward popup close.
        Ui welfareWithClose=new Ui();
        add(welfareWithClose,"每日问元宝得积分","","android.widget.TextView",360);
        add(welfareWithClose,"5000积分","","android.widget.TextView",180);
        add(welfareWithClose,"关闭","","android.widget.Button",90);
        ok(welfareWithClose.welfare());
        ok(welfareWithClose.findRewardCloseButton()==null);

        // Real reward popup overlaying Welfare Center must still be detected and closed.
        Ui welfarePopup=new Ui();
        add(welfarePopup,"每日问元宝得积分","","android.widget.TextView",360);
        add(welfarePopup,"恭喜获得 1500积分","","android.widget.TextView",700);
        Ui.Node popupClose=add(welfarePopup,"关闭","","android.widget.Button",1200);
        ok(welfarePopup.findRewardCloseButton()==popupClose);

        // Sidebar welfare entry prefers sidebar item over underlying chat bottom pill.
        Ui dualWelfare=new Ui();
        add(dualWelfare,"","搜索","android.view.View",80);
        add(dualWelfare,"创建分组","","android.widget.TextView",900);
        Ui.Node sideEntry=add(dualWelfare,"福利中心","","android.widget.TextView",367);
        sideEntry.rect=new Rect(40,367,420,427);
        sideEntry.clickable=true;
        Ui.Node bgPill=add(dualWelfare,"福利中心","","android.widget.TextView",1329);
        bgPill.rect=new Rect(300,1329,560,1389);
        ok(dualWelfare.drawerOpen());
        ok(dualWelfare.findSidebarWelfareEntry(720,1600)==sideEntry);

        // Daily ask button prefers safe-viewport narrower button over off-screen or full-width wrapper, and onScreen checks bounds.
        Ui askFilter=new Ui();
        add(askFilter,"每日问元宝得积分","","android.widget.TextView",360);
        Ui.Node offAsk=add(askFilter,"去提问","","android.widget.TextView",1580);
        offAsk.rect=new Rect(48,1580,260,1650);
        ok(!offAsk.onScreen(720,1600));
        Ui.Node wrapperAsk=add(askFilter,"去提问","","android.view.View",380);
        wrapperAsk.rect=new Rect(24,360,696,460);
        Ui.Node narrowAsk=add(askFilter,"去提问","","android.widget.Button",380);
        narrowAsk.rect=new Rect(500,380,660,440);
        narrowAsk.clickable=true;
        ok(narrowAsk.onScreen(720,1600));
        ok(askFilter.findDailyAskButton(720,1600)==narrowAsk);
        // The reported WebView variant exposes a clickable row and a plain text child.
        wrapperAsk.clickable=true;
        narrowAsk.clickable=false;
        narrowAsk.cls="android.widget.TextView";
        ok(askFilter.findDailyAskButton(720,1600)==narrowAsk);
        askFilter.nodes.remove(wrapperAsk);
        askFilter.nodes.add(wrapperAsk);
        ok(askFilter.findDailyAskButton(720,1600)==narrowAsk);
        askFilter.nodes.remove(wrapperAsk);
        narrowAsk.rect=new Rect(730,380,890,440);
        ok(askFilter.findDailyAskButton(720,1600)==null);
        ok(askFilter.findDailyAskButton()==narrowAsk);
        narrowAsk.rect=new Rect(500,65,660,125);
        ok(askFilter.findDailyAskButton(720,1600)==null);
        narrowAsk.rect=new Rect(500,380,660,440);
        ok(askFilter.findDailyAskButton(720,1600)==narrowAsk);
        ok(top.findDailyAskButton(720,1600)==dailyBtn);
        ok(hiDpiDaily.findDailyAskButton(1080,2400)==hiAsk);

        Ui transition=new Ui();
        add(transition,"活动小窗","","android.view.View",360);
        ok(!transition.welfare() && transition.dailyChatComposer()==null);
        ok(new Ui().dailyChatComposer()==null);
        ok(drawer.dailyChatComposer()==null);
        ok(chat.dailyChatComposer()==chat.composer() && chat.composer()!=null);
        Ui mixed=new Ui();
        add(mixed,"","抽屉页入口","android.view.View",95);
        add(mixed,"每日问元宝得积分","","android.widget.TextView",360);
        add(mixed,"","","android.widget.EditText",1350);
        ok(mixed.chatReady() && mixed.dailyChatComposer()==null);
        ok(askFilter.dailyChatComposer()==null);

        // Chat send button: supports desc="发送", unlabeled button right of EditText, and rejects bubble-only text.
        Ui bubbleOnly=new Ui();
        add(bubbleOnly,"请分享一个今天可以实践的生活小建议。","","android.widget.TextView",700);
        Ui.Node emptyEditor=add(bubbleOnly,"发消息或按住说话...","","android.widget.EditText",1400);
        emptyEditor.hint=true;
        emptyEditor.rect=new Rect(40,1400,560,1500);
        ok(bubbleOnly.contains("请分享一个今天可以实践的生活小建议。") && !bubbleOnly.hasEditorText("请分享一个今天可以实践的生活小建议。"));
        ok(!bubbleOnly.inputMatches("请分享一个今天可以实践的生活小建议。"));
        Ui.Node descSend=add(bubbleOnly,"","发送","android.widget.ImageView",1410);
        descSend.clickable=true;
        descSend.rect=new Rect(600,1410,680,1490);
        ok(bubbleOnly.findChatSendButton(720,1600)==descSend);

        add(bubbleOnly,"","","android.widget.EditText",1200);
        ok(bubbleOnly.composer()==null&&!bubbleOnly.hasEditorText("请分享一个今天可以实践的生活小建议。"));
        emptyEditor.text="请分享一个今天可以实践的生活小建议。";
        ok(!bubbleOnly.inputMatches(emptyEditor.text));
        emptyEditor.focused=true;
        ok(bubbleOnly.inputMatches(emptyEditor.text));
        Ui reply=new Ui();
        add(reply,"请分享一个今天可以实践的生活小建议。","","android.widget.TextView",500);
        Ui.Node bottom=add(reply,"","","android.widget.EditText",886);
        bottom.focused=true;
        ok(reply.inputEditor()==bottom&&!reply.inputMatches(emptyEditor.text));
        bottom.text=emptyEditor.text;
        ok(reply.inputMatches(emptyEditor.text));
        bottom.text+="其他文字";
        ok(!reply.inputMatches(emptyEditor.text));
        bottom.password=true;
        ok(reply.inputEditor()==null);

        Ui effects=new Ui();
        add(effects,"胶片柔光","","android.widget.TextView",900);
        ok(!effects.effectSelected("胶片柔光"));
        add(effects,"","变为胶片柔光","android.widget.TextView",1000);
        ok(effects.effectSelected("胶片柔光"));
        add(effects,"变为清透阳光","","android.widget.EditText",1200);
        ok(effects.effectSelected("清透阳光")&&!effects.effectSelected("柔光特效"));

        Ui iconSendUi=new Ui();
        Ui.Node filledEditor=add(iconSendUi,"请分享一个今天可以实践的生活小建议。","","android.widget.EditText",1400);
        filledEditor.rect=new Rect(40,1400,560,1500);
        ok(iconSendUi.hasEditorText("请分享一个今天可以实践的生活小建议。"));
        Ui.Node voiceBtn=add(iconSendUi,"","切换语音","android.widget.ImageView",1410);
        voiceBtn.clickable=true;
        voiceBtn.rect=new Rect(600,1410,680,1490);
        ok(iconSendUi.findChatSendButton(720,1600)==null);
        voiceBtn.desc="表情";
        ok(iconSendUi.findChatSendButton(720,1600)==null);
        voiceBtn.desc="";
        voiceBtn.text="工具";
        ok(iconSendUi.findChatSendButton(720,1600)==null);
        iconSendUi.nodes.remove(voiceBtn);
        Ui.Node iconSend=add(iconSendUi,"","","android.widget.Button",1410);
        iconSend.clickable=true;
        iconSend.rect=new Rect(600,1410,680,1490);
        ok(iconSendUi.findChatSendButton(720,1600)==iconSend);

        // 6. Real 2.97.0 drawer: bare "10000" price, nested confirm node, split footer, overprice reject.
        Ui drawer297=new Ui();
        Ui.Node r297=row(drawer297,null,"",0);
        row(drawer297,r297,"QQ超级会员1天卡",1160);
        row(drawer297,r297,"每天限兑换1次",1230);
        row(drawer297,r297,"10000",1300);
        row(drawer297,r297,"使用规则",1450);
        Ui.Node btn297=row(drawer297,r297,"立即兑换",2070);
        btn297.clickable=true;
        row(drawer297,btn297,"立即兑换",2075);
        MallCatalog.Item day1=MallCatalog.findByName("QQ超级会员1天卡");
        MallCatalog.Item day3=MallCatalog.findByName("QQ超级会员3天卡");
        ok("ok".equals(drawer297.safeRedeemReason(btn297,day1,43000)));
        drawer297.nodes.get(3).text="30000";
        ok(!drawer297.safeRedeem(btn297,day1,43000));
        drawer297.nodes.get(3).text="10,";
        row(drawer297,r297,"000",1300);
        drawer297.nodes.add(4,drawer297.nodes.remove(drawer297.nodes.size()-1));
        ok(drawer297.safeRedeem(btn297,day1,43000));
        row(drawer297,r297,"立即兑换",2090);
        ok("dup_confirm".equals(drawer297.safeRedeemReason(btn297,day1,43000)));

        Ui splitFooter297=new Ui();
        Ui.Node sRoot=row(splitFooter297,null,"",0);
        Ui.Node sMall=row(splitFooter297,sRoot,"",100);
        row(splitFooter297,sMall,"全部商品",120);
        row(splitFooter297,sMall,"兑换",360);
        Ui.Node sSheet=row(splitFooter297,sRoot,"",800);
        Ui.Node sBody=row(splitFooter297,sSheet,"",850);
        row(splitFooter297,sBody,"QQ超级会员3天卡",1160);
        row(splitFooter297,sBody,"30000",1300);
        Ui.Node sFoot=row(splitFooter297,sSheet,"",1950);
        Ui.Node sBtn=row(splitFooter297,sFoot,"立即兑换",2070);
        ok("ok".equals(splitFooter297.safeRedeemReason(sBtn,day3,43000)));

        // Redeemed card on mall list saying "去使用" must keep mallPage() == true; centered modal CTA beats off-center card.
        Ui mallWithUsedCard=new Ui();
        row(mallWithUsedCard,null,"全部商品",260).rect=new Rect(40,260,300,320);
        row(mallWithUsedCard,null,"QQ超级会员1天卡",900).rect=new Rect(60,900,450,960);
        Ui.Node cardUse=row(mallWithUsedCard,null,"去使用",1020);
        cardUse.clickable=true;cardUse.rect=new Rect(140,1010,360,1090);
        ok(mallWithUsedCard.mallPage()&&!mallWithUsedCard.hasRewardPopupText()&&mallWithUsedCard.findRewardCloseButton()==null);

        Ui modalOverMall=new Ui();
        Ui.Node mmRoot=row(modalOverMall,null,"",0);
        mmRoot.clickable=true;mmRoot.rect=new Rect(0,0,1080,2400);
        row(modalOverMall,mmRoot,"全部商品",260).rect=new Rect(40,260,300,320);
        Ui.Node bgUse=row(modalOverMall,mmRoot,"去使用",1020);
        bgUse.rect=new Rect(140,1010,360,1090);
        row(modalOverMall,mmRoot,"兑换成功",1120).rect=new Rect(360,1100,720,1160);
        Ui.Node wrap=row(modalOverMall,mmRoot,"",1400);
        wrap.clickable=true;wrap.rect=new Rect(240,1380,840,1520);
        Ui.Node useLbl=row(modalOverMall,wrap,"去使用",1410);
        useLbl.rect=new Rect(320,1410,760,1490);
        ok(!modalOverMall.hasRewardPopupText()&&modalOverMall.findRewardCloseButton()==null);
        ok(modalOverMall.findRedeemUseNowButton(1080,2400)==useLbl);
        ok(Ui.clickableButtonHost(useLbl,1080,2400)==wrap);
        modalOverMall.nodes.remove(bgUse);
        useLbl.text="去使用>";
        ok(modalOverMall.findRedeemUseNowButton(1080,2400)==useLbl);
        useLbl.text="使用规则";
        ok(modalOverMall.findRedeemUseNowButton(1080,2400)!=useLbl);

        // Prize records list ("奖品记录 + 待使用 + 已使用 + 已过期") must NOT match orderDetailPage(),
        // and static rule text containing "绑定账号" must NOT trigger orderNeedsBinding().
        Ui prizeList=new Ui();
        row(prizeList,null,"奖品记录",140);
        row(prizeList,null,"待使用",310);
        row(prizeList,null,"已使用",310);
        row(prizeList,null,"已过期",310);
        ok(!prizeList.orderDetailPage());

        Ui boundOrder=new Ui();
        row(boundOrder,null,"订单详情",650);
        row(boundOrder,null,"本商品为虚拟商品，使用积分兑换成功后，需前往「奖品记录」页绑定账号使用，所绑定的账号不支持换绑。",1600);
        row(boundOrder,null,"立即使用",2180).clickable=true;
        ok(boundOrder.orderDetailPage()&&!boundOrder.orderNeedsBinding());
        row(boundOrder,null,"请先绑定权益账号",2220).clickable=true;
        ok(boundOrder.orderNeedsBinding());

        // Pill-shaped "开心收下" parent (~11x text area) must pass safeCloseTarget while oversized banners remain rejected;
        // reward popup over Growth Center with a background "去使用" is dismissed outside redeem flow (inRedeemFlow=false).
        Ui claimPopup=new Ui();
        row(claimPopup,null,"每日问元宝",300);
        row(claimPopup,null,"去使用",420);
        row(claimPopup,null,"恭喜获得 +1500积分",760);
        Ui.Node claimPill=row(claimPopup,null,"",1100);
        claimPill.clickable=true;claimPill.rect=new Rect(200,1080,880,1200);
        Ui.Node claimText=row(claimPopup,claimPill,"开心收下",1115);
        claimText.rect=new Rect(450,1115,630,1165);
        row(claimPopup,null,"关闭",1320);
        ok(Ui.safeCloseTarget(claimText,1080,2400));
        ok(claimPopup.findRewardCloseButton(false)==claimText&&claimPopup.hasRewardPopupText(false));
        ok(claimPopup.findRewardCloseButton(true)==null&&!claimPopup.hasRewardPopupText(true));

        // 2.98.0 merged 趣味内容得积分 card (1280x2788) & 体验功能得积分 card checks.
        Ui merged298=new Ui();
        row(merged298,null,"问元宝得积分",300);
        row(merged298,null,"今日已完成",320);
        Ui.Node mergedCard=row(merged298,null,"",700);
        row(merged298,mergedCard,"趣味内容得积分",720).rect=new Rect(100,720,560,790);
        row(merged298,mergedCard,"已对话 (0/3)",720).rect=new Rect(860,720,1150,790);
        row(merged298,mergedCard,"萌萌大头...",1250).rect=new Rect(120,1250,360,1320);
        row(merged298,mergedCard,"做同款",1250).rect=new Rect(380,1250,590,1330);
        row(merged298,mergedCard,"供暖前家里要做哪些准备",860).rect=new Rect(660,860,1150,960);
        Ui.Node mAsk1=row(merged298,mergedCard,"去提问",1040);mAsk1.rect=new Rect(930,1040,1130,1120);mAsk1.clickable=true;
        Ui.Node mAsk2=row(merged298,mergedCard,"去提问",1260);mAsk2.rect=new Rect(930,1260,1130,1340);mAsk2.clickable=true;
        row(merged298,mergedCard,"换一换",1410).rect=new Rect(540,1410,740,1470);
        Ui.Node expCard=row(merged298,null,"",1640);
        row(merged298,expCard,"体验功能得积分",1660).rect=new Rect(100,1660,560,1730);
        row(merged298,expCard,"作业批改",1980).rect=new Rect(160,1980,380,2040);
        row(merged298,expCard,"拍作业照片，马上批改对错",1820).rect=new Rect(520,1820,1160,1890);
        Ui.Node guideBtn=row(merged298,expCard,"功能讲解",1960);guideBtn.rect=new Rect(660,1960,910,2040);guideBtn.clickable=true;
        Ui.Node expBtn=row(merged298,expCard,"去体验",1960);expBtn.rect=new Rect(940,1960,1150,2040);expBtn.clickable=true;
        row(merged298,null,"探索更多任务",2240).rect=new Rect(100,2240,560,2310);

        ok(merged298.welfare());
        ok(merged298.isMergedFunOnly());
        ok(merged298.hasTaskMarker("fun")&&!merged298.hasTaskMarker("same_template")&&merged298.hasTaskMarker("experience"));
        int[] mFunP=merged298.progressForId("fun");
        ok(mFunP!=null&&mFunP[0]==0&&mFunP[1]==3);
        ok(merged298.progressForId("same_template")==null);
        ok(merged298.findDailyAskButton(1280,2788)==null);
        ok(merged298.findExperienceButton(1280,2788)==expBtn);
        ok(Ui.promotional(expBtn));
        ok(merged298.experienceFeatureText(2788).contains("作业批改"));

        Ui expDone=new Ui();
        row(expDone,null,"体验功能得积分",400).rect=new Rect(100,400,560,470);
        row(expDone,null,"已完成",400).rect=new Rect(950,400,1150,470);
        int[] expP=expDone.progressForId("experience");
        ok(expP!=null&&expP[0]==1&&expP[1]==1);

        // mistake_record welfare card vs empty mistake book vs learning-record import page.
        Ui recWelfare=new Ui();
        Ui.Node recCard=row(recWelfare,null,"",2300);
        row(recWelfare,recCard,"使用错题本录题功能",2310).rect=new Rect(280,2310,721,2467);
        row(recWelfare,recCard,"增加新录题 (2/3)",2478).rect=new Rect(280,2478,910,2534);
        Ui.Node recBtn=row(recWelfare,recCard,"去录题",2369);recBtn.rect=new Rect(934,2369,1169,2478);recBtn.clickable=true;
        ok(recWelfare.welfare());
        ok(recWelfare.hasTaskMarker("mistake_record"));
        int[] recP=recWelfare.progressForId("mistake_record");
        ok(recP!=null&&recP[0]==2&&recP[1]==3);

        Ui recDone=new Ui();
        row(recDone,null,"使用错题本录题功能",400).rect=new Rect(280,400,721,470);
        row(recDone,null,"已完成",400).rect=new Rect(934,400,1169,470);
        int[] recDoneP=recDone.progressForId("mistake_record");
        ok(recDoneP!=null&&recDoneP[0]==1&&recDoneP[1]==1);

        Ui emptyBook=new Ui();
        row(emptyBook,null,"错题本",209).rect=new Rect(546,209,735,292);
        row(emptyBook,null,"暂无错题记录",1000).rect=new Rect(175,618,1106,1913);
        row(emptyBook,null,"去录题",2099).rect=new Rect(556,2099,724,2176);
        ok(!emptyBook.welfare());
        ok(!emptyBook.hasTaskMarker("mistake_record"));
        ok(emptyBook.mistakeBookPage());

        Ui impHidden=new Ui();
        row(impHidden,null,"拍题答疑",166).rect=new Rect(374,166,598,334);
        row(impHidden,null,"作业批改",166).rect=new Rect(682,166,906,334);
        ok(!impHidden.welfare());
        ok(impHidden.learningImportPage());
        ok(impHidden.findImportSelectable(334,2788)==null);
        ok(impHidden.findImportAction(2788)==null);

        Ui impNodes=new Ui();
        row(impNodes,null,"拍题答疑",166).rect=new Rect(374,166,598,334);
        row(impNodes,null,"作业批改",166).rect=new Rect(682,166,906,334);
        Ui.Node sel1=add(impNodes,"","Unchecked","android.view.View",531);sel1.rect=new Rect(56,531,125,600);
        Ui.Node sel2=add(impNodes,"","Unchecked","android.view.View",1205);sel2.rect=new Rect(56,1205,125,1274);
        Ui.Node impBtn1=row(impNodes,null,"导入",2600);impBtn1.rect=new Rect(860,2570,1220,2730);impBtn1.clickable=true;
        Ui.Node impBtn2=row(impNodes,null,"导入（1）",2600);impBtn2.rect=new Rect(716,2570,1220,2730);impBtn2.clickable=true;
        ok(impNodes.findImportSelectable(334,2788)==sel1);
        ok(impNodes.findImportAction(2788)==impBtn2);

        // Old 2.98.0 layout (MuMu 0) must still detect both same_template and fun separately.
        Ui old298=new Ui();
        row(old298,null,"问元宝得积分",300);
        row(old298,null,"做同款模板得积分 (0/3)",900);
        row(old298,null,"趣问元宝得积分",1300);
        row(old298,null,"点击查看趣味内容 (0/3)",1350);
        ok(!old298.isMergedFunOnly());
        ok(old298.hasTaskMarker("same_template")&&old298.hasTaskMarker("fun")&&!old298.hasTaskMarker("experience"));
        int[] oldTplP=old298.progressForId("same_template");
        int[] oldFunP=old298.progressForId("fun");
        ok(oldTplP!=null&&oldTplP[0]==0&&oldTplP[1]==3);
        ok(oldFunP!=null&&oldFunP[0]==0&&oldFunP[1]==3);

        // First-time homework grading popup ("错题自动加入错题本") must be dismissed via "暂不开启".
        Ui wrongBook=new Ui();
        row(wrongBook,null,"错题自动加入错题本",1100);
        row(wrongBook,null,"错题由AI判定，请注意核实",1220);
        Ui.Node skipBtn=row(wrongBook,null,"暂不开启",1480);skipBtn.clickable=true;
        Ui.Node autoBtn=row(wrongBook,null,"自动添加",1480);autoBtn.clickable=true;
        ok(wrongBook.findRewardCloseButton(false)==skipBtn);
        ok(wrongBook.findRewardCloseButton(true)==skipBtn);

        // Redesigned 2.98.0 single-column Exchange Mall (1280x2788 real node geometry from Honor TBS WebView).
        Ui newMall=new Ui();
        Ui.Node nmRoot=row(newMall,null,"",0);nmRoot.rect=new Rect(0,0,1284,2790);
        Ui.Node nmSticky=row(newMall,nmRoot,"",280);nmSticky.rect=new Rect(0,280,1284,350);
        row(newMall,nmSticky,"我的积分：",287).rect=new Rect(105,287,318,339);
        row(newMall,nmSticky,"250500",287).rect=new Rect(315,287,465,339);
        Ui.Node nmBackTop=add(newMall,"回到顶部","","android.widget.Button",290);
        nmBackTop.parent=nmSticky;nmSticky.children.add(nmBackTop);nmBackTop.rect=new Rect(980,290,1176,336);nmBackTop.clickable=true;
        row(newMall,nmRoot,"全部商品",360).rect=new Rect(56,360,325,490);
        row(newMall,nmRoot,"音乐权益",367).rect=new Rect(350,367,605,483);
        row(newMall,nmRoot,"按热度推荐",591).rect=new Rect(70,591,381,665);
        row(newMall,nmRoot,"只看可兑换",591).rect=new Rect(899,591,1214,665);

        Ui.Node nmList=row(newMall,nmRoot,"",717);nmList.rect=new Rect(0,717,1284,2790);
        Ui.Node r1=row(newMall,nmList,"",717);r1.rect=new Rect(70,717,1214,983);r1.clickable=true;
        Ui.Node r1Img=add(newMall,"QQ超级会员1天卡","","android.widget.Image",770);r1Img.parent=r1;r1.children.add(r1Img);r1Img.rect=new Rect(70,770,294,892);
        Ui.Node r1Txt=row(newMall,r1,"QQ超级会员1天卡",756);r1Txt.rect=new Rect(350,756,717,833);
        row(newMall,r1,"10000",773).rect=new Rect(777,773,875,815);
        row(newMall,r1,"每天限兑换1次",840).rect=new Rect(350,840,892,903);
        Ui.Node r1Btn=add(newMall,"去兑换","","android.widget.Button",777);r1Btn.parent=r1;r1.children.add(r1Btn);r1Btn.rect=new Rect(931,777,1214,885);r1Btn.clickable=true;

        Ui.Node r2=row(newMall,nmList,"",1281);r2.rect=new Rect(70,1281,1214,1585);r2.clickable=true;
        row(newMall,r2,"腾讯视频VIP季卡",1358).rect=new Rect(350,1358,696,1435);
        row(newMall,r2,"500000",1375).rect=new Rect(759,1375,875,1417);
        row(newMall,r2,"每7天限兑换1次",1442).rect=new Rect(350,1442,892,1508);
        Ui.Node r2Btn=add(newMall,"积分不足","","android.widget.Button",1379);r2Btn.parent=r2;r2.children.add(r2Btn);r2Btn.rect=new Rect(931,1379,1214,1487);r2Btn.clickable=true;

        Ui.Node r3=row(newMall,nmList,"",2184);r3.rect=new Rect(70,2184,1214,2488);r3.clickable=true;
        row(newMall,r3,"京东E卡10元",2261).rect=new Rect(350,2261,637,2338);
        row(newMall,r3,"150000",2278).rect=new Rect(700,2278,812,2320);
        row(newMall,r3,"每14天限兑换1次",2345).rect=new Rect(350,2345,892,2411);
        Ui.Node r3Btn=add(newMall,"库存不足","","android.widget.Button",2282);r3Btn.parent=r3;r3.children.add(r3Btn);r3Btn.rect=new Rect(931,2282,1214,2390);r3Btn.clickable=true;

        Ui.Node offGo=add(newMall,"去兑换","","android.widget.Button",777);offGo.parent=nmRoot;nmRoot.children.add(offGo);offGo.rect=new Rect(2212,777,2495,885);offGo.clickable=true;offGo.visible=false;

        row(newMall,nmRoot,"兑换商城",189).rect=new Rect(252,189,476,280);
        row(newMall,nmRoot,"250500",206).rect=new Rect(808,206,952,262);
        row(newMall,nmRoot,"奖品记录",196).rect=new Rect(976,196,1176,273);

        ok(newMall.mallPage()&&!newMall.welfare());
        ok(newMall.readPoints(2788)==250500);
        Ui.MallCardMatch nm1=newMall.findMallCard("QQ超级会员1天卡",1280,2788);
        ok(nm1.found&&"去兑换".equals(nm1.actionText)&&nm1.actionNode==r1Btn);
        Ui.MallCardMatch nm2=newMall.findMallCard("腾讯视频VIP季卡",1280,2788);
        ok(nm2.found&&"积分不足".equals(nm2.actionText)&&nm2.actionNode==r2Btn);
        Ui.MallCardMatch nm3=newMall.findMallCard("京东E卡10元",1280,2788);
        ok(nm3.found&&"库存不足".equals(nm3.actionText)&&nm3.actionNode==r3Btn);

        // Flat single-column geometric fallback (no row wrapper) matches right-aligned 去兑换 on same row.
        Ui flatNewMall=new Ui();
        Ui.Node fTitle=row(flatNewMall,null,"QQ超级会员1天卡",756);fTitle.rect=new Rect(350,756,717,833);
        Ui.Node fBtn=add(flatNewMall,"去兑换","","android.widget.Button",777);fBtn.rect=new Rect(931,777,1214,885);fBtn.clickable=true;
        Ui.Node fOther=row(flatNewMall,null,"豪华绿钻VIP1天卡",1057);fOther.rect=new Rect(350,1057,717,1134);
        Ui.Node fOtherBtn=add(flatNewMall,"去兑换","","android.widget.Button",1078);fOtherBtn.rect=new Rect(931,1078,1214,1186);fOtherBtn.clickable=true;
        Ui.MallCardMatch fMatch=flatNewMall.findMallCard("QQ超级会员1天卡",1280,2788);
        ok(fMatch.found&&fMatch.actionNode==fBtn);

        // Redesigned drawer overlaying mall with 去兑换 background chrome must pass safeRedeem and reject overprice.
        Ui nmDrawer=new Ui();
        Ui.Node ndRoot=row(nmDrawer,null,"",0);ndRoot.rect=new Rect(0,0,1284,2790);
        Ui.Node ndBg=row(nmDrawer,ndRoot,"",100);ndBg.rect=new Rect(0,100,1284,2790);
        row(nmDrawer,ndBg,"全部商品",360);
        row(nmDrawer,ndBg,"去兑换",777);
        row(nmDrawer,ndBg,"库存不足",2282);
        Ui.Node ndSheet=row(nmDrawer,ndRoot,"",800);ndSheet.rect=new Rect(0,800,1284,2790);
        row(nmDrawer,ndSheet,"QQ超级会员1天卡",1350);
        row(nmDrawer,ndSheet,"每天限兑换1次",1450);
        Ui.Node ndPrice=row(nmDrawer,ndSheet,"10000",1560);
        row(nmDrawer,ndSheet,"使用规则",1700);
        row(nmDrawer,ndSheet,"本商品为虚拟商品，兑换后需在7天（168小时）内使用",1780);
        Ui.Node ndConfirm=row(nmDrawer,ndSheet,"立即兑换",2400);ndConfirm.clickable=true;
        MallCatalog.Item qq1d=MallCatalog.findByName("QQ超级会员1天卡");
        ok("ok".equals(nmDrawer.safeRedeemReason(ndConfirm,qq1d,250500)));
        ndPrice.text="20000";
        ok(!"ok".equals(nmDrawer.safeRedeemReason(ndConfirm,qq1d,250500)));

        // Minimal signals for redesigned mall detection & colon wallet points.
        Ui newMallTabs=new Ui();
        row(newMallTabs,null,"我的积分：",287).rect=new Rect(105,287,318,339);
        row(newMallTabs,null,"250500",287).rect=new Rect(315,287,465,339);
        row(newMallTabs,null,"按热度推荐",591);
        row(newMallTabs,null,"只看可兑换",591);
        ok(newMallTabs.mallPage()&&newMallTabs.readPoints(2788)==250500);

        System.out.println(checks+" UI self-healing & skill-discovery checks passed");
    }
}
