import local.yuanbao.helper.Accounts;
import local.yuanbao.helper.ImportPattern;
import local.yuanbao.helper.MallCatalog;
import local.yuanbao.helper.RewardPattern;
import local.yuanbao.helper.Rules;
import local.yuanbao.helper.Updater;
import java.util.*;

public class RulesTest {
    static int checks;
    static void ok(boolean b){checks++;if(!b)throw new AssertionError("Check "+checks);}
    static Calendar date(int y,int month,int day,int h,int min,String zone){Calendar c=Calendar.getInstance(TimeZone.getTimeZone(zone));c.clear();c.set(y,month-1,day,h,min);return c;}
    public static void main(String[] args){
        Calendar now=date(2026,12,2,8,59,"Asia/Shanghai");Calendar next=(Calendar)now.clone();next.setTimeInMillis(Rules.next(now,9,0));
        ok(next.get(Calendar.DAY_OF_MONTH)==2&&next.get(Calendar.HOUR_OF_DAY)==9);
        now=date(2026,12,2,9,0,"Asia/Shanghai");next.setTimeInMillis(Rules.next(now,9,0));ok(next.get(Calendar.DAY_OF_MONTH)==3);
        now=date(2026,12,31,23,59,"Asia/Shanghai");next.setTimeInMillis(Rules.next(now,9,0));ok(next.get(Calendar.YEAR)==2027&&next.get(Calendar.DAY_OF_MONTH)==1);
        now=date(2026,3,7,10,0,"America/New_York");next.setTimeZone(now.getTimeZone());next.setTimeInMillis(Rules.next(now,9,0));ok(next.get(Calendar.DAY_OF_MONTH)==8&&next.get(Calendar.HOUR_OF_DAY)==9);
        ok(Rules.progress("点击查看趣味内容 ( 2 / 3 )")[0]==2);ok(Rules.progress("已完成 (3/3)")[1]==3);
        try{Rules.progress("4/3");throw new AssertionError();}catch(IllegalStateException expected){checks++;}
        try{Rules.progress("0/0");throw new AssertionError();}catch(IllegalStateException expected){checks++;}
        try{Rules.next(now,24,0);throw new AssertionError();}catch(IllegalArgumentException expected){checks++;}
        ok(Rules.normalized("点击 查看\u00a0趣味\u200b内容").equals("点击查看趣味内容"));
        ok(!Rules.sampleReady("案例演示 拍摄 请平行于纸面拍摄"));
        ok(Rules.sampleReady("案例演示图 用示例体验「拍单题」 拍摄"));
        ok(Rules.sampleReady("案例演示图 用示例体验「作业批改」 拍摄"));
        ok(!Rules.sampleReady("用示例体验「拍整页」 拍摄"));
        ok(Rules.windowScore(4,true,false)<Rules.windowScore(1100000,false,false));
        ok(Rules.windowScore(300000,true,false)>Rules.windowScore(1100000,false,false));
        ok(Rules.windowScore(1100000,false,true)>Rules.windowScore(4,true,true));
        ok(Rules.taskProgress("使用拍题能力 拍摄题目生成结果，已完成 (2/3)")[0]==2);
        try{Rules.taskProgress("点击查看趣味内容 3/3 使用拍题能力");throw new AssertionError();}catch(IllegalStateException expected){checks++;}
        ok(Rules.cardsBelowHeading(1552,1600));
        ok(!Rules.cardsBelowHeading(896,1600));
        ok(Rules.cardsBelowHeading(1800,1920));
        ok(Rules.welfareEntry("福利中心"));
        ok(Rules.welfareEntry("返回福利中心"));
        ok(Rules.welfareEntry(" 返回\u00a0福利中心 "));
        ok(!Rules.welfareEntry("请打开福利中心后重试"));
        ok(Rules.isVideoTemplate("使用本轮输入图生成“我的风格小票”模版视频，调用code-to-video技能对应模板生成"));
        ok(!Rules.isVideoTemplate("粉紫蜡笔旅途 把上传照片转化成一种可爱混乱的儿童蜡笔涂鸦插画风格"));
        // v0.6.0 points, binding, mall catalog & greeting checks
        ok(Rules.parsePoints("我的积分: 51500")==51500);
        ok(Rules.parsePoints("我的积分：21,500")==21500);
        ok(Rules.parsePoints("10000")==10000);
        ok(Rules.parsePoints("兑换商城")==-1);
        ok(!Rules.needsBinding("奖励已绑定QQ账号：测试号 立即使用"));
        ok(Rules.needsBinding("请先绑定QQ账号后再使用"));
        ok(Rules.needsBinding("去绑定手机号"));
        ok(Rules.isRedeemUnavailable("紧急补货中"));
        ok(Rules.isRedeemUnavailable("已达上限"));
        ok(Rules.isRedeemUnavailable("库存不足"));
        ok(Rules.isRedeemUnavailable("积分不足"));
        ok(!Rules.isRedeemUnavailable("兑换"));
        ok(!Rules.isRedeemUnavailable("去兑换"));
        ok(Rules.isRedeemAction("兑换"));
        ok(Rules.isRedeemAction("去兑换"));
        ok(!Rules.isRedeemAction("立即兑换"));
        List<MallCatalog.Item> sorted=MallCatalog.sortedForRedeem(Arrays.asList("QQ超级会员3天卡","QQ超级会员1天卡","腾讯视频VIP月卡"));
        ok(sorted.size()==3&&sorted.get(0).cost==10000&&sorted.get(1).cost==30000&&sorted.get(2).cost==250000);
        ok(MallCatalog.search("喜马拉雅").size()==5);
        ok(MallCatalog.search("话费").size()==4);
        ok(MallCatalog.ITEMS.length==38);
        ok(MallCatalog.greetingForHour(2).equals("凌晨好")&&MallCatalog.greetingForHour(9).equals("早上好")&&MallCatalog.greetingForHour(12).equals("中午好")&&MallCatalog.greetingForHour(15).equals("下午好")&&MallCatalog.greetingForHour(21).equals("晚上好"));
        // v0.7.0 dual-account max-2-slots enforcement checks
        Map<String,String> nicks=new HashMap<>();
        ok(Accounts.canAcceptAccount(Collections.emptyList(),nicks,Accounts.WX,"A"));
        nicks.put(Accounts.WX,"A");
        ok(Accounts.canAcceptAccount(Collections.singletonList(Accounts.WX),nicks,Accounts.QQ,"B"));
        nicks.put(Accounts.QQ,"B");
        ok(Accounts.canAcceptAccount(Arrays.asList(Accounts.WX,Accounts.QQ),nicks,Accounts.WX,"A"));
        ok(!Accounts.canAcceptAccount(Arrays.asList(Accounts.WX,Accounts.QQ),nicks,Accounts.QQ,"C"));
        ok(Accounts.otherId(Accounts.WX).equals(Accounts.QQ)&&Accounts.otherId(Accounts.QQ).equals(Accounts.WX));
        ok(Rules.isSingleSectionClaimed("趣问元宝得积分 已领取 点击查看趣味内容"));
        ok(Rules.isSingleSectionClaimed("做同款模版得积分 已领取 试试大家都在玩的模版"));
        ok(!Rules.isSingleSectionClaimed("趣问元宝得积分 点击查看趣味内容"));
        ok(!Rules.isSingleSectionClaimed("每日问元宝 趣问元宝得积分 已领取 使用写作能力 使用P图能力"));
        ok(Updater.isNewer("v0.9.1","0.9.0"));
        ok(Updater.isNewer("v1.0.0","0.9.9"));
        ok(Updater.isNewer("v1.0.60","1.0.51"));
        ok(!Updater.isNewer("v0.9.0","0.9.0"));
        ok(!Updater.isNewer("v0.8.9","0.9.0"));
        ok(Rules.countTaskSections("试试大家都在玩的模版 做同款 去拍题 拍摄题目生成结果")==2);
        ok(Rules.countTaskSections("去写作 使用写作能力 去拍题 拍摄题目生成结果 去P图 趣问元宝 做同款 签到提醒")==6);
        ok(Rules.countTaskSections("去P图 使用P图能力生成结果")==1);
        ok(!Rules.isSingleSectionClaimed("去写作 拍摄题目生成结果 已领取"));
        try{Rules.taskProgress("使用写作能力生成结果 拍摄题目生成结果 (2/3)");throw new AssertionError();}
        catch(IllegalStateException expected){checks++;}
        ok(Rules.progressOrNull("999999999999999999/3")==null);
        ok(Rules.progressOrNull("2/999999999999999999")==null);
        // Growth Center (2.97.0) naming & daily-title boundary checks
        ok(Rules.welfareEntry("成长中心"));
        ok(Rules.welfareEntry("返回成长中心"));
        ok(Rules.welfareEntry(" 返回\u00a0成长中心 "));
        ok(!Rules.welfareEntry("请打开成长中心后重试"));
        ok(Rules.matchesDailyTitle("问元宝得积分"));
        ok(!Rules.matchesDailyTitle("趣问元宝得积分"));
        ok(Rules.countTaskSections("问元宝得积分")==1);
        ok(Rules.countTaskSections("趣问元宝得积分 点击查看趣味内容 (0/2)")==1);
        ok(Rules.countTaskSections("问元宝得积分 趣问元宝得积分")==2);
        ok(Rules.isSingleSectionClaimed("趣问元宝得积分 已领取"));
        // 2.98.0 merged card & experience task checks
        ok(Rules.countTaskSections("趣味内容得积分 已对话 (0/3) 萌萌大头... 做同款 供暖前... 去提问 换一换")==1);
        ok(Rules.matchesTask("趣味内容得积分 已对话 (0/3) 萌萌大头... 做同款","fun"));
        ok(!Rules.matchesTask("趣味内容得积分 已对话 (0/3) 萌萌大头... 做同款","same_template"));
        ok(Rules.matchesTask("做同款模板得积分 (0/3)","same_template"));
        ok(Rules.matchesTask("体验功能得积分 作业批改 去体验","experience"));
        ok(Rules.countTaskSections("体验功能得积分 作业批改 去体验")==1);
        ok(Rules.isSingleSectionClaimed("体验功能得积分 已完成"));
        ok(Rules.isSingleSectionClaimed("体验功能得积分 已体验"));
        ok(!Rules.isSingleSectionClaimed("使用写作能力生成结果，已完成 (0/3)"));
        ok(Rules.defaultSelected("daily")&&Rules.defaultSelected("same_template")&&!Rules.defaultSelected("experience"));
        ok(Rules.shouldAutoShowFaq(60,0,false));
        ok(!Rules.shouldAutoShowFaq(60,60,false));
        ok(Rules.shouldAutoShowFaq(61,60,false));
        ok(!Rules.shouldAutoShowFaq(61,60,true));

        // mistake_record task checks
        ok(Rules.matchesTask("使用错题本录题功能 增加新录题 (1/3)","mistake_record"));
        ok(Rules.countTaskSections("使用错题本录题功能 增加新录题 (1/3)")==1);
        ok(!Rules.matchesTask("错题本 暂无错题记录 去录题","mistake_record"));
        ok(Rules.countTaskSections("错题本 暂无错题记录 去录题")==0);
        ok(Rules.defaultSelected("mistake_record"));

        // Resolution- & theme-independent ImportPattern checks (light + dark, empty list, disabled vs enabled pill).
        for(int[] cfg:new int[][]{{720,1600,0},{1080,2400,1},{1280,2788,0}}){
            final int sw=cfg[0],sh=cfg[1];
            final boolean dark=cfg[2]==1;
            final int bg=dark?0xFF141414:0xFFF7F7F7;
            final int cardBg=dark?0xFF232323:0xFFFEFEFE;
            final int ringCol=dark?0xFF707070:0xFFC6C6C6;
            final int inkCol=dark?0xFFEDEDED:0xFF222222;
            final int tabBottom=(int)(sh*0.12);
            final int rcx=(int)(sw*0.070),rcy=(int)(sh*0.205),rad=Math.max(12,(int)(sw*0.026));
            final int cardL=(int)(sw*0.16),cardR=(int)(sw*0.95),cardT=(int)(sh*0.18),cardB=(int)(sh*0.38);
            final int pL=(int)(sw*0.56),pR=(int)(sw*0.955),pT=(int)(sh*0.915),pB=(int)(sh*0.975);
            ImportPattern.Pixels emptyPage=(x,y)->bg;
            ok(ImportPattern.detectFirstRadio(sw,sh,tabBottom,emptyPage)==null);
            ok(ImportPattern.detectEnabledImportButton(sw,sh,emptyPage)==null);

            ImportPattern.Pixels disabledPage=(x,y)->{
                if(x>=pL&&x<=pR&&y>=pT&&y<=pB)return 0xFF9E9E9E;
                if(x>=cardL&&x<=cardR&&y>=cardT&&y<=cardB){
                    if(y>=rcy+Math.max(4,sh/200)&&y<=rcy+(int)(sh*0.11)&&x>=cardL+(int)(sw*0.06)&&x<=cardR-(int)(sw*0.06)&&(((y-rcy)/Math.max(8,sh/120))%2==0))return inkCol;
                    return cardBg;
                }
                int dx=x-rcx,dy=y-rcy;
                double dist=Math.sqrt(dx*dx+dy*dy);
                if(dist>=rad-2.5&&dist<=rad+1.5)return ringCol;
                return bg;
            };
            int[] radioHit=ImportPattern.detectFirstRadio(sw,sh,tabBottom,disabledPage);
            ok(radioHit!=null&&Math.abs(radioHit[0]-rcx)<=6&&Math.abs(radioHit[1]-rcy)<=6);
            ok(ImportPattern.detectEnabledImportButton(sw,sh,disabledPage)==null);

            final int pillFill=dark?0xFFF0F0F0:0xFF0D0D0D;
            final int pillText=dark?0xFF141414:0xFFFFFFFF;
            ImportPattern.Pixels enabledPage=(x,y)->{
                if(x>=pL&&x<=pR&&y>=pT&&y<=pB){
                    if(x>=(pL+pR)/2-(int)(sw*0.05)&&x<=(pL+pR)/2+(int)(sw*0.05)
                            &&y>=(pT+pB)/2-(int)(sh*0.008)&&y<=(pT+pB)/2+(int)(sh*0.008)&&((x+y)%5==0))return pillText;
                    return pillFill;
                }
                return bg;
            };
            int[] btnHit=ImportPattern.detectEnabledImportButton(sw,sh,enabledPage);
            ok(btnHit!=null&&Math.abs(btnHit[0]-(pL+pR)/2)<=8&&Math.abs(btnHit[1]-(pT+pB)/2)<=8);
        }

        // Resolution- & theme-independent RewardPattern checks (16:9, 19.5:9, 20:9; dark + light; negative canvases).
        for(int[] cfg:new int[][]{{720,1280,1},{1080,2340,0},{1080,2400,1}}){
            final int sw=cfg[0],sh=cfg[1];
            final boolean dark=cfg[2]==1;
            final int btnL=(int)(sw*0.26),btnR=(int)(sw*0.74);
            final int btnT=(int)(sh*0.60),btnB=(int)(sh*0.65);
            final int cardL=(int)(sw*0.16),cardR=(int)(sw*0.84),cardT=(int)(sh*0.30),cardB=(int)(sh*0.70);
            final int closeY=(int)(sh*0.76);
            RewardPattern.Pixels synthetic=(x,y)->{
                if(x>=btnL&&x<=btnR&&y>=btnT&&y<=btnB){
                    if(Math.abs(x-sw/2)<=sw/16)return 0xFF101010;
                    return dark?0xFF00FD83:0xFF10B058;
                }
                if(Math.abs(x-sw/2)<=2&&Math.abs(y-closeY)<=8)return 0xFFFFFFFF;
                if(x>=cardL&&x<=cardR&&y>=cardT&&y<=cardB)return dark?0xFF1A1A1A:0xFFFFFFFF;
                return dark?0xFF090A0A:0xFF606060;
            };
            RewardPattern.Hit hit=RewardPattern.detect(sw,sh,synthetic);
            ok(hit!=null&&Math.abs(hit.claimY-(btnT+btnB)/2)<=4&&Math.abs(hit.closeY-closeY)<=4);
            ok(RewardPattern.detect(sw,sh,(x,y)->dark?0xFF121212:0xFFFFFFFF)==null);
        }

        // Dark popup with bright dimmed photo thumbnail (lum~50) beside btnMidY must still match.
        {
            final int sw=1080,sh=2400;
            final int btnL=(int)(sw*0.26),btnR=(int)(sw*0.74),btnT=(int)(sh*0.62),btnB=(int)(sh*0.67);
            final int cardL=(int)(sw*0.16),cardR=(int)(sw*0.84),cardT=(int)(sh*0.30),cardB=(int)(sh*0.71);
            final int closeY=(int)(sh*0.76);
            RewardPattern.Pixels brightThumbBackdrop=(x,y)->{
                if(x>=btnL&&x<=btnR&&y>=btnT&&y<=btnB){
                    if(Math.abs(x-sw/2)<=sw/16)return 0xFF101010;
                    return 0xFF00FD83;
                }
                if(Math.abs(x-sw/2)<=2&&Math.abs(y-closeY)<=8)return 0xFFFFFFFF;
                if(x>=cardL&&x<=cardR&&y>=cardT&&y<=cardB)return 0xFF1A1A1A;
                if(y>=btnT-60&&y<=btnB+60)return 0xFF462E23; // rgb(70,46,35), luma=50 > dark card 26
                return 0xFF090A0A;
            };
            RewardPattern.Hit hit=RewardPattern.detect(sw,sh,brightThumbBackdrop);
            ok(hit!=null&&Math.abs(hit.claimY-(btnT+btnB)/2)<=4&&Math.abs(hit.closeY-closeY)<=4);
        }

        System.out.println(checks+" schedule/progress checks passed");
    }
}
