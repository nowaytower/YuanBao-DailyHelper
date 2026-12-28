package local.yuanbao.helper;

import android.app.*;
import android.content.*;
import android.os.*;
import java.text.SimpleDateFormat;
import java.util.*;

final class State {
    static final String CHANNEL="daily_tasks";
    private static final int KEEP_DAYS=7;

    static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("state",0);}
    static String day(){return new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT).format(new Date());}

    private static Set<String> recentDayKeys(){
        Set<String> keep=new LinkedHashSet<>();
        Calendar cal=Calendar.getInstance();
        SimpleDateFormat fmt=new SimpleDateFormat("yyyy-MM-dd",Locale.ROOT);
        for(int i=0;i<KEEP_DAYS;i++){
            keep.add(fmt.format(cal.getTime()));
            cal.add(Calendar.DAY_OF_MONTH,-1);
        }
        return keep;
    }

    static synchronized void startRunSession(Context c,String label){
        SharedPreferences sp=prefs(c);
        String today=day();
        String key="log_day_"+today;
        String old=sp.getString(key,"");
        String ts=new SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date());
        String header="══ "+label+" ("+ts+") ══\n";
        String updated=(old.isEmpty()||old.endsWith("\n\n")?old:old+"\n")+header;
        if(updated.length()>12000)updated=updated.substring(updated.length()-12000);
        sp.edit().putString(key,updated).putString("last_run_log","── "+today+" ──\n"+header).apply();
    }

    static synchronized void log(Context c,String message){
        SharedPreferences sp=prefs(c);
        String today=day();
        String key="log_day_"+today;
        String old=sp.getString(key,"");
        String line=new SimpleDateFormat("HH:mm:ss",Locale.ROOT).format(new Date())+"  "+message+"\n";
        String updated=old+line;
        if(updated.length()>12000)updated=updated.substring(updated.length()-12000);
        String lastRun=sp.getString("last_run_log","")+line;
        if(lastRun.length()>8000)lastRun=lastRun.substring(lastRun.length()-8000);
        SharedPreferences.Editor ed=sp.edit().putString(key,updated).putString("last_run_log",lastRun).putString("status",message);
        // Prune daily logs older than 7 days and legacy monolithic log key.
        Set<String> keep=recentDayKeys();
        for(String k:sp.getAll().keySet()){
            if(k.startsWith("log_day_")&&!keep.contains(k.substring(8)))ed.remove(k);
        }
        ed.remove("log");
        ed.apply();
        OverlayNotice.appendLog(line);
        android.util.Log.i("YuanbaoHelper",message);
    }

    static synchronized String readLastRunLog(Context c){
        String last=prefs(c).getString("last_run_log","").trim();
        if(!last.isEmpty())return last;
        return readLogs(c);
    }

    static synchronized String readLogs(Context c){
        SharedPreferences sp=prefs(c);
        List<String> days=new ArrayList<>(recentDayKeys());
        Collections.reverse(days); // Oldest to newest within last 7 days
        StringBuilder sb=new StringBuilder();
        for(String d:days){
            String content=sp.getString("log_day_"+d,"");
            if(content.isEmpty())continue;
            if(sb.length()>0)sb.append("\n");
            sb.append("── ").append(d).append(" ──\n").append(content.trim()).append("\n");
        }
        if(sb.length()==0){
            String legacy=sp.getString("log","").trim();
            if(!legacy.isEmpty())return legacy;
            return "暂无最近 7 天的运行日志";
        }
        return sb.toString().trim();
    }

    static synchronized void clearLogs(Context c){
        SharedPreferences sp=prefs(c);
        SharedPreferences.Editor ed=sp.edit().remove("log").remove("last_run_log");
        for(String k:sp.getAll().keySet()){
            if(k.startsWith("log_day_"))ed.remove(k);
        }
        ed.apply();
    }

    static synchronized List<String> ignoredTemplates(Context c){
        Set<String> raw=prefs(c).getStringSet("ignored_templates",null);
        List<String> list=new ArrayList<>();
        if(raw!=null)list.addAll(raw);
        Collections.sort(list);
        return list;
    }

    static synchronized boolean isTemplateIgnored(Context c,String title){
        String norm=Rules.normalized(title);
        if(norm.isEmpty())return false;
        for(String item:ignoredTemplates(c)){
            String in=Rules.normalized(item);
            if(!in.isEmpty()&&(norm.equals(in)||norm.contains(in)||in.contains(norm)))return true;
        }
        return false;
    }

    static synchronized void addIgnoredTemplate(Context c,String title){
        String clean=title==null?"":title.trim();
        if(clean.isEmpty())return;
        Set<String> set=new LinkedHashSet<>(ignoredTemplates(c));
        if(set.add(clean)){
            prefs(c).edit().putStringSet("ignored_templates",set).apply();
            log(c,"同款模版：已加入永久忽略名单「"+clean+"」");
        }
    }

    static synchronized void removeIgnoredTemplate(Context c,String title){
        Set<String> set=new LinkedHashSet<>(ignoredTemplates(c));
        if(set.remove(title)){
            prefs(c).edit().putStringSet("ignored_templates",set).apply();
        }
    }

    static synchronized void clearIgnoredTemplates(Context c){
        prefs(c).edit().remove("ignored_templates").apply();
    }

    static synchronized boolean isAutoRedeemEnabled(Context c){
        return Accounts.isAutoRedeemFor(c,Accounts.activeId(c));
    }

    static synchronized void setAutoRedeemEnabled(Context c,boolean enabled){
        Accounts.setAutoRedeemFor(c,Accounts.activeId(c),enabled);
    }

    static synchronized Set<String> redeemItems(Context c){
        return Accounts.redeemItemsFor(c,Accounts.activeId(c));
    }

    static synchronized void setRedeemItems(Context c,Set<String> items){
        Accounts.setRedeemItemsFor(c,Accounts.activeId(c),items);
    }

    static synchronized void toggleRedeemItem(Context c,String name){
        Accounts.toggleRedeemItemFor(c,Accounts.activeId(c),name);
    }

    static synchronized int lastPoints(Context c){
        String acct=Accounts.activeId(c);
        Accounts.Profile p=Accounts.get(c,acct);
        return p!=null?p.lastPoints:prefs(c).getInt("last_points",-1);
    }

    static synchronized void setLastPoints(Context c,int pts){
        if(Engine.isCloneTarget()){
            // 分身正在运行：积分记到分身自己的键，避免覆盖主账号余额。
            String key=Engine.cloneAcctKey();
            prefs(c).edit().putInt("acct_"+key+"_points",pts).putString("acct_"+key+"_points_day",day()).apply();
            return;
        }
        Accounts.updatePoints(c,Accounts.activeId(c),pts);
    }

    /** 分身最近一次读到的积分（仅当天有效，-1=未知）。 */
    static synchronized int clonePoints(Context c,String acct){
        SharedPreferences sp=prefs(c);
        if(!day().equals(sp.getString("acct_"+acct+"_points_day","")))return -1;
        return sp.getInt("acct_"+acct+"_points",-1);
    }

    /** 分身本次运行的任务统计（done/total，仅当天有效，null=无记录）。 */
    static void saveCloneSummary(Context c,String acct,int done,int total){
        prefs(c).edit().putString("csum_"+acct+"_day",day())
            .putInt("csum_"+acct+"_done",done).putInt("csum_"+acct+"_total",total).apply();
    }

    static int[] cloneSummary(Context c,String acct){
        SharedPreferences sp=prefs(c);
        if(!day().equals(sp.getString("csum_"+acct+"_day","")))return null;
        return new int[]{sp.getInt("csum_"+acct+"_done",0),sp.getInt("csum_"+acct+"_total",0)};
    }

    static synchronized String lastRedeemSummary(Context c){
        String acct=Accounts.activeId(c);
        Accounts.Profile p=Accounts.get(c,acct);
        if(p!=null)return p.redeemSummary;
        if(!day().equals(prefs(c).getString("redeem_day","")))return "";
        return prefs(c).getString("redeem_summary","");
    }

    static synchronized void setLastRedeemSummary(Context c,String summary){
        Accounts.updateRedeemSummary(c,Accounts.activeId(c),summary);
    }

    static String taskValue(Context c,String acct,String id){
        SharedPreferences sp=prefs(c);
        String today=day();
        if(acct!=null&&!acct.isEmpty()){
            if(today.equals(sp.getString("task_day_"+acct+"_"+id,"")))return sp.getString("task_"+acct+"_"+id,"待检查");
            return "待检查";
        }
        return today.equals(sp.getString("task_day_"+id,""))?sp.getString("task_"+id,"待检查"):"待检查";
    }

    static void saveTaskValue(Context c,String acct,String id,String value){
        SharedPreferences.Editor ed=prefs(c).edit();
        // 分身（c:包名）不写主账号共用的无前缀键，避免污染主元宝/默认状态。
        if(!Targets.isCloneAcct(acct))ed.putString("task_day_"+id,day()).putString("task_"+id,value);
        if(acct!=null&&!acct.isEmpty()){
            ed.putString("task_day_"+acct+"_"+id,day()).putString("task_"+acct+"_"+id,value);
        }
        ed.apply();
    }

    static void clearTodayTasksFor(Context c,String acct){
        SharedPreferences.Editor ed=prefs(c).edit();
        for(String id:Rules.IDS){
            if(prefs(c).getBoolean("selected_"+id,Rules.defaultSelected(id))){
                if(!Targets.isCloneAcct(acct))ed.remove("task_day_"+id);
                if(acct!=null&&!acct.isEmpty())ed.remove("task_day_"+acct+"_"+id);
            }
        }
        ed.apply();
    }

    static synchronized String pendingBindNotice(Context c){
        return prefs(c).getString("pending_bind_notice","");
    }

    static synchronized void setPendingBindNotice(Context c,String itemName){
        prefs(c).edit().putString("pending_bind_notice",itemName==null?"":itemName).apply();
    }

    static synchronized void clearPendingBindNotice(Context c){
        prefs(c).edit().remove("pending_bind_notice").apply();
    }

    static String taskDetail(String raw){
        String value=raw==null?"":raw.trim();
        for(String name:Rules.NAMES)if(value.startsWith(name+"："))return value.substring(name.length()+1).trim();
        return value;
    }
    static boolean isTaskCompletedValue(String raw){
        String v=taskDetail(raw);
        if(v.startsWith("未完成")||v.startsWith("尚未完成")||v.contains("未完成（"))return false;
        if(v.equals("已完成")||v.equals("今日已完成"))return true;
        if(!v.matches("\\d+\\s*/\\s*\\d+"))return false;
        int[] p=Rules.progressOrNull(v);
        return p!=null&&p[0]>=p[1];
    }
    private static String incompleteDisplay(String value){
        if(value.startsWith("未完成（")&&value.endsWith("）")){
            String detail=value.substring(4,value.length()-1);
            int split=detail.indexOf('（');
            if(split>0&&Rules.progressOrNull(detail.substring(0,split))!=null)
                return detail.substring(0,split)+" · 未完成"+detail.substring(split);
            return value;
        }
        if(!value.matches("\\d+\\s*/\\s*\\d+"))return value;
        int[] p=Rules.progressOrNull(value);
        return p==null?value:value+" · 还差"+(p[1]-p[0])+"次";
    }

    static boolean isTodayAllCompleted(Context c){
        return isAccountAllCompleted(c,Accounts.activeId(c));
    }

    /** 指定账号（或分身键 c:<包名>）今日勾选任务是否全部完成。 */
    static boolean isAccountAllCompleted(Context c,String acct){
        SharedPreferences sp=prefs(c);
        int active=0,done=0;
        for(int i=0;i<Rules.IDS.length;i++){
            String id=Rules.IDS[i];
            if(!sp.getBoolean("selected_"+id,Rules.defaultSelected(id)))continue;
            String v=taskValue(c,acct,id);
            if("待检查".equals(v))return false;
            if(taskDetail(v).startsWith("今日无此任务"))continue;
            active++;
            if(isTaskCompletedValue(v))done++;
        }
        return active>0&&done==active;
    }

    /** 所有已勾选的元宝分身今天是否都已完成（无分身启用时返回 true）。 */
    static boolean isCloneAllCompleted(Context c){
        for(Targets.Target t:Targets.enabledClones(c)){
            if(!isAccountAllCompleted(c,Targets.acctKey(t.pkg)))return false;
        }
        return true;
    }

    static boolean unlocked(Context c){
        return c.getSystemService(PowerManager.class).isInteractive()&&!c.getSystemService(KeyguardManager.class).isKeyguardLocked();
    }
    static String report(Context c){
        StringBuilder b=new StringBuilder();int complete=0,active=0,skipped=0;
        String acct=Accounts.activeId(c);
        Accounts.Profile activeProf=Accounts.get(c,acct);
        if(activeProf!=null){
            b.append("当前账号：").append(activeProf.providerLabel()).append(" · ").append(activeProf.nickname).append("\n\n");
        }
        for(int i=0;i<Rules.IDS.length;i++){
            String id=Rules.IDS[i];if(!prefs(c).getBoolean("selected_"+id,Rules.defaultSelected(id)))continue;
            String v=taskValue(c,acct,id);
            if("待检查".equals(v))v="今日未检查";
            v=taskDetail(v);
            String display;
            if(v.startsWith("今日无此任务")){skipped++;display="今日无此任务（已跳过）";}
            else {
                active++;
                if(isTaskCompletedValue(v)){complete++;display="已完成";}
                else display=incompleteDisplay(v);
            }
            b.append(Rules.NAMES[i]).append("：").append(display).append('\n');
        }
        if(active==0&&skipped==0)return "本次未选择任务。";
        b.append("\n今日有效任务已完成 ").append(complete).append(" / ").append(active).append(" 项");
        if(skipped>0)b.append("（").append(skipped).append(" 项今日未上架）");
        String redeem=lastRedeemSummary(c);
        if(!redeem.isEmpty())b.append("\n积分兑换：").append(redeem);
        return b.toString();
    }
    static void publishReport(Context c,String title,String reason){
        saveReport(c,title,reason);
        presentReport(c);
    }
    static void saveReport(Context c,String title,String reason){
        String body=(reason.isEmpty()?"":reason+"\n\n")+report(c);
        prefs(c).edit().putString("report_title",title).putString("report_body",body).putBoolean("report_pending",true).apply();
        notify(c,title+"："+reason,false);
    }
    static void presentReport(Context c){
        if(!prefs(c).getBoolean("report_pending",false)||!unlocked(c))return;
        if(TaskService.current!=null&&TaskService.current.running)return;
        Context launcher=TaskService.current!=null?TaskService.current:c;
        try{
            launcher.startActivity(new Intent(launcher,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("show_result",true));
        }catch(Exception e){log(c,"报告已保存，请从通知打开助手查看。");}
    }
    static void channel(Context c){
        NotificationManager manager=c.getSystemService(NotificationManager.class);
        if(manager.getNotificationChannel(CHANNEL)!=null)return;
        // Honor hides low-importance notifications from the status bar.
        NotificationChannel tasks=new NotificationChannel(CHANNEL,"每日任务",NotificationManager.IMPORTANCE_DEFAULT);
        tasks.setSound(null,null);
        tasks.enableVibration(false);
        manager.createNotificationChannel(tasks);
    }
    static void notify(Context c,String message,boolean running){
        channel(c);
        PendingIntent open=PendingIntent.getActivity(c,1,new Intent(c,MainActivity.class),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_daily_logo)
            .setColor(0xFF6943C9)
            .setContentTitle("元宝助手")
            .setContentText(message).setStyle(new Notification.BigTextStyle().bigText(message)).setContentIntent(open).setOngoing(running).setOnlyAlertOnce(true);
        if(running){
            PendingIntent stop=PendingIntent.getBroadcast(c,2,new Intent(c,TaskReceiver.class).setAction(TaskReceiver.STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            b.addAction(new Notification.Action.Builder(null,"停止运行",stop).build());
        }
        try{c.getSystemService(NotificationManager.class).notify(10,b.build());}catch(SecurityException ignored){}
    }
}
