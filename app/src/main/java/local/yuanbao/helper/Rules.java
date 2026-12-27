package local.yuanbao.helper;

import java.util.Calendar;
import java.util.regex.*;

public final class Rules {
    private static final Pattern SPACE=Pattern.compile("[\\s\\u00a0\\u200b\\u3000]+");
    public static String normalized(String s){return s==null?"":SPACE.matcher(s).replaceAll("");}
    public static boolean sampleReady(String labels){
        String s=normalized(labels);
        return s.contains("用示例体验")&&(s.contains("拍单题")||s.contains("作业批改"));
    }
    public static long windowScore(long area,boolean active,boolean focused){return area+(area>=10000?(active?2000000000L:focused?1000000000L:0):0);}
    public static boolean cardsBelowHeading(int headingBottom,int screenHeight){return screenHeight>0&&headingBottom>screenHeight*.65;}
    public static boolean isWelfareLabel(String label){
        String s=normalized(label);
        return s.equals("福利中心")||s.equals("成长中心");
    }
    public static boolean isBackWelfareLabel(String label){
        String s=normalized(label);
        return s.equals("返回福利中心")||s.equals("返回成长中心");
    }
    public static boolean welfareEntry(String label){
        return isWelfareLabel(label)||isBackWelfareLabel(label);
    }
    public static boolean isVideoTemplate(String text){
        String s=normalized(text).toLowerCase(java.util.Locale.ROOT);
        return s.contains("视频")||s.contains("code-to-video")||s.contains("video")||s.contains("运镜")||s.contains("分镜")||s.contains("动效");
    }
    public static int parsePoints(String text){
        if(text==null)return -1;
        String clean=text.replace(",","").replace("，","");
        Matcher m=Pattern.compile("我的积分[:：\\s]*(\\d+)").matcher(clean);
        if(m.find()){
            try{return Integer.parseInt(m.group(1));}catch(NumberFormatException ignored){}
        }
        String norm=normalized(clean);
        if(norm.matches("\\d{1,8}")){
            try{return Integer.parseInt(norm);}catch(NumberFormatException ignored){}
        }
        return -1;
    }
    public static boolean needsBinding(String text){
        String s=normalized(text);
        if(s.isEmpty()||s.contains("奖励已绑定"))return false;
        return s.contains("去绑定")||s.contains("绑定qq")||s.contains("绑定QQ")
            ||s.contains("绑定账号")||s.contains("绑定手机")||s.contains("请先绑定")||s.contains("未绑定");
    }
    public static boolean isRedeemAction(String text){
        String s=normalized(text);
        return "兑换".equals(s)||"去兑换".equals(s);
    }
    public static boolean isRedeemUnavailable(String text){
        String s=normalized(text);
        return s.contains("补货中")||s.contains("已兑完")||s.contains("已达上限")||s.contains("已抢光")||s.contains("明日再来")||s.contains("已兑换")||s.contains("库存不足")||s.contains("积分不足");
    }

    public static final String[] IDS={"daily","same_template","fun","experience","writing","photo_question","photo_edit","mistake_record"};
    public static final String[] NAMES={"每日提问","同款模版","趣味问答","体验功能","写作主题","拍题案例","P图模板","错题录题"};

    public static boolean defaultSelected(String id){
        return !"experience".equals(id);
    }

    public static boolean shouldAutoShowFaq(int currentVersion,int seenVersion,boolean neverAuto){
        return !neverAuto&&currentVersion>0&&currentVersion>seenVersion;
    }

    public static boolean isMergedFunTitle(String norm){
        return norm!=null&&norm.contains("趣味内容得积分");
    }

    public static boolean hasStandaloneSameTemplateTitle(String norm){
        return norm!=null&&(norm.contains("试试大家都在玩的模版")||norm.contains("试试大家都在玩的模板")
                ||norm.contains("做同款模版得积分")||norm.contains("做同款模板得积分")||norm.contains("试试大家都在"));
    }

    public static String[] markersFor(String id){
        if("daily".equals(id))return new String[]{"每日问元宝得积分","每日问元宝","签到提醒","距本轮结束还有"};
        if("same_template".equals(id))return new String[]{"试试大家都在玩的模版","试试大家都在玩的模板","做同款模版得积分","做同款模板得积分","做同款"};
        if("fun".equals(id))return new String[]{"点击查看趣味内容","趣问元宝得积分","趣问元宝","趣味内容得积分"};
        if("experience".equals(id))return new String[]{"体验功能得积分"};
        if("writing".equals(id))return new String[]{"使用写作能力生成结果","使用写作能力","去写作"};
        if("photo_question".equals(id))return new String[]{"拍摄题目生成结果","使用拍题能力","去拍题"};
        if("photo_edit".equals(id))return new String[]{"使用P图能力生成结果","使用P图能力","去P图"};
        if("mistake_record".equals(id))return new String[]{"使用错题本录题功能","增加新录题"};
        return new String[0];
    }

    public static String nameOf(String id){
        for(int i=0;i<IDS.length;i++)if(IDS[i].equals(id))return NAMES[i];
        return id;
    }

    public static long next(Calendar now,int hour,int minute) {
        if(hour<0||hour>23||minute<0||minute>59) throw new IllegalArgumentException("时间无效");
        Calendar c=(Calendar)now.clone(); c.set(Calendar.HOUR_OF_DAY,hour);c.set(Calendar.MINUTE,minute);
        c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);
        if(c.getTimeInMillis()<=now.getTimeInMillis()) c.add(Calendar.DAY_OF_MONTH,1);
        return c.getTimeInMillis();
    }

    public static int[] progress(String text) {
        Matcher m=Pattern.compile("(\\d+)\\s*/\\s*(\\d+)").matcher(text==null?"":text);
        if(!m.find()) throw new IllegalStateException("无法读取任务进度");
        int done,total;
        try{done=Integer.parseInt(m.group(1));total=Integer.parseInt(m.group(2));}
        catch(NumberFormatException overflow){throw new IllegalStateException("任务进度异常",overflow);}
        if(total<1||total>10||done>total) throw new IllegalStateException("任务进度异常");
        return new int[]{done,total};
    }

    public static int[] progressOrNull(String text){
        try{return progress(text);}catch(IllegalStateException e){return null;}
    }

    public static boolean matchesDailyTitle(String norm){
        if(norm==null||norm.isEmpty())return false;
        if(norm.contains("每日问元宝"))return true;
        // "趣问元宝得积分" contains "问元宝得积分", so reject a preceding "趣".
        for(int at=norm.indexOf("问元宝得积分");at>=0;at=norm.indexOf("问元宝得积分",at+1)){
            if(at==0||norm.charAt(at-1)!='趣')return true;
        }
        return false;
    }

    public static boolean matchesTask(String normalized,String id){
        if(normalized==null||normalized.isEmpty())return false;
        if("same_template".equals(id)&&isMergedFunTitle(normalized)&&!hasStandaloneSameTemplateTitle(normalized))return false;
        if("daily".equals(id)&&matchesDailyTitle(normalized))return true;
        for(String marker:markersFor(id)){
            if(normalized.contains(marker))return true;
        }
        return false;
    }

    public static int countTaskSections(String text){
        String norm=normalized(text);
        int count=0;
        for(String id:IDS)if(matchesTask(norm,id))count++;
        return count;
    }

    public static int[] taskProgress(String text){
        if(countTaskSections(text)>1)throw new IllegalStateException("匹配到了多个任务，不能借用其他任务的进度");
        return progress(text);
    }

    public static boolean isSingleSectionClaimed(String text){
        String norm=normalized(text);
        if(countTaskSections(norm)>1)return false;
        if(norm.contains("已领取")||norm.contains("今日已完成")||norm.contains("已体验"))return true;
        if(norm.contains("已完成")){
            int[] p=progressOrNull(norm);
            return p==null||p[0]>=p[1];
        }
        return false;
    }
}
