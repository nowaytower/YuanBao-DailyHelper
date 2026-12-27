package local.yuanbao.helper;

import android.graphics.Rect;
import android.view.accessibility.*;
import java.util.*;

final class Ui {
    static class Node {
        int windowId;
        String text,desc,cls,id;boolean enabled,clickable,visible,hint,password,focused,scrollable;Rect rect=new Rect();Node parent;
        List<Node> children=new ArrayList<>();
        boolean visibleBox(){return visible&&rect.width()>0&&rect.height()>0&&rect.left>=0&&rect.top>=0;}
        boolean shown(){return enabled&&visibleBox();}
        boolean onScreen(int screenWidth,int screenHeight){
            return shown()&&rect.centerX()>2&&rect.centerX()<screenWidth-2&&rect.centerY()>2&&rect.centerY()<screenHeight-2;
        }
        String brief(){
            String lbl=!text.isEmpty()?text:desc;
            if(lbl.length()>16)lbl=lbl.substring(0,16)+"…";
            return (lbl.isEmpty()?cls:lbl)+"["+rect.centerX()+","+rect.centerY()+"]";
        }
    }
    List<Node> nodes=new ArrayList<>();
    static String value(CharSequence c){return c==null?"":c.toString();}
    static Ui read(TaskService service)throws Exception{
        return service.onMain(()->{
            if(android.os.Build.VERSION.SDK_INT>=33){try{service.clearCache();}catch(Throwable ignored){}}
            // 合并元宝的所有窗口（主界面 + 独立的弹窗/浮层窗口）。
            // 奖励弹窗常是单独的 window，只读 targetRoot 会只见主界面不见弹窗，
            // 表现为“恭喜获得 / 开心收下”完全不自动关闭、页面被挡住不动。
            List<AccessibilityNodeInfo> roots=new ArrayList<>();
            for(AccessibilityWindowInfo w:service.getWindows()){
                AccessibilityNodeInfo r=w.getRoot();
                if(r==null)continue;
                Rect b=new Rect();w.getBoundsInScreen(b);long a=(long)b.width()*b.height();
                if(w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION&&!Engine.TARGET.equals(value(r.getPackageName()))&&w.isActive()&&a>100000){
                    r.recycle();
                    for(AccessibilityNodeInfo q:roots)q.recycle();
                    roots.clear();
                    return null;
                }
                if(Engine.TARGET.equals(value(r.getPackageName())))roots.add(r);
                else r.recycle();
            }
            if(roots.isEmpty()){
                AccessibilityNodeInfo fallback=service.getRootInActiveWindow();
                if(fallback!=null&&Engine.TARGET.equals(value(fallback.getPackageName())))roots.add(fallback);
                else if(fallback!=null)fallback.recycle();
            }
            if(roots.isEmpty())return null;
            try{
                Ui ui=new Ui();
                boolean any=false;
                for(AccessibilityNodeInfo r:roots){
                    try{
                        if(!r.refresh())continue;
                        ui.copy(r,null,0);
                        any=true;
                    }catch(Throwable ignored){}
                }
                return any?ui:null;
            }finally{
                for(AccessibilityNodeInfo r:roots)r.recycle();
            }
        });
    }
    static Ui readAnyActive(TaskService service)throws Exception{
        return service.onMain(()->{
            if(android.os.Build.VERSION.SDK_INT>=33){try{service.clearCache();}catch(Throwable ignored){}}
            AccessibilityNodeInfo root=service.getRootInActiveWindow();
            if(root==null)return null;
            try{
                if(!root.refresh())return null;
                Ui ui=new Ui();ui.copy(root,null,0);return ui;
            }finally{root.recycle();}
        });
    }
    static String activePackage(TaskService service)throws Exception{
        return service.onMain(()->{
            AccessibilityNodeInfo root=service.getRootInActiveWindow();
            if(root==null)return "";
            try{return value(root.getPackageName());}finally{root.recycle();}
        });
    }
    static AccessibilityNodeInfo targetRoot(TaskService service){
        AccessibilityNodeInfo best=null;long score=-1;
        for(AccessibilityWindowInfo w:service.getWindows()){
            AccessibilityNodeInfo r=w.getRoot();if(r==null)continue;
            Rect b=new Rect();w.getBoundsInScreen(b);long a=(long)b.width()*b.height();
            if(w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION&&!Engine.TARGET.equals(value(r.getPackageName()))&&w.isActive()&&a>100000){
                r.recycle();if(best!=null)best.recycle();return null;
            }
            long candidate=Rules.windowScore(a,w.isActive(),w.isFocused());
            if(Engine.TARGET.equals(value(r.getPackageName()))&&candidate>score){if(best!=null)best.recycle();best=r;score=candidate;}
            else r.recycle();
        }
        if(best==null){best=service.getRootInActiveWindow();if(best!=null&&!Engine.TARGET.equals(value(best.getPackageName()))){best.recycle();best=null;}}
        return best;
    }
    void copy(AccessibilityNodeInfo info,Node parent,int depth){
        if(depth>65||nodes.size()>5000)return;
        Node n=new Node();n.windowId=info.getWindowId();n.text=value(info.getText());n.desc=value(info.getContentDescription());
        n.cls=value(info.getClassName());n.id=info.getViewIdResourceName();n.parent=parent;
        n.focused=info.isFocused();n.hint=info.isShowingHintText();n.password=info.isPassword();
        n.enabled=info.isEnabled();n.clickable=info.isClickable();n.visible=info.isVisibleToUser();n.scrollable=info.isScrollable();info.getBoundsInScreen(n.rect);
        nodes.add(n);if(parent!=null)parent.children.add(n);
        for(int i=0;i<info.getChildCount();i++){AccessibilityNodeInfo child=info.getChild(i);if(child!=null){try{copy(child,n,depth+1);}finally{child.recycle();}}}
    }
    boolean has(String text){
        String key=Rules.normalized(text);
        for(Node n:nodes)if(n.shown()&&(Rules.normalized(n.text).equals(key)||Rules.normalized(n.desc).equals(key)))return true;
        return false;
    }
    String describe(){
        LinkedHashSet<String> labels=new LinkedHashSet<>();int length=0;
        for(Node n:nodes)if(n.shown()){
            String s=Rules.normalized(n.text.isEmpty()?n.desc:n.text);
            if(s.isEmpty()||s.length()>45||!labels.add(s))continue;
            length+=s.length();if(labels.size()>=12||length>=180)break;
        }
        return labels.isEmpty()?"无可读控件（节点数="+nodes.size()+"）":String.join(" / ",labels);
    }
    String tailDescribe(){
        LinkedHashSet<String> labels=new LinkedHashSet<>();int length=0;
        for(int i=nodes.size()-1;i>=0;i--){
            Node n=nodes.get(i);
            if(!n.shown())continue;
            String s=Rules.normalized(n.text.isEmpty()?n.desc:n.text);
            if(s.isEmpty()||s.length()>45||!labels.add(s))continue;
            length+=s.length();if(labels.size()>=12||length>=180)break;
        }
        return labels.isEmpty()?"无可读控件（节点数="+nodes.size()+"）":String.join(" / ",labels);
    }
    /** Stable page fingerprint for scroll-bottom detection, ignoring live countdown timers. */
    String stableDescribe(){
        return describe().replaceAll("\\d{1,2}:\\d{2}:\\d{2}","<T>");
    }
    // WebView often retains a fixed header while task rows move below it.
    private static final java.util.regex.Pattern COUNTDOWN=java.util.regex.Pattern.compile("\\d{1,2}:\\d{2}:\\d{2}");
    String scrollFingerprint(){
        StringBuilder rows=new StringBuilder();
        int top=Integer.MAX_VALUE,bottom=0;
        for(Node n:nodes){
            if(!n.visibleBox())continue;
            top=Math.min(top,n.rect.top);bottom=Math.max(bottom,n.rect.bottom);
            for(String label:new String[]{n.text,n.desc}){
                String t=COUNTDOWN.matcher(Rules.normalized(label)).replaceAll("<T>");
                if(t.isEmpty())continue;
                String key=t.length()<=60?t:(t.substring(0,48)+"#"+Integer.toHexString(t.hashCode()));
                rows.append('|').append(t.length()).append(':').append(key).append('@').append(n.rect.top/24);
            }
        }
        return top/12+"-"+bottom/12+rows;
    }
    boolean contains(String text){
        String key=Rules.normalized(text);
        for(Node n:nodes)if(n.shown()&&(Rules.normalized(n.text).contains(key)||Rules.normalized(n.desc).contains(key)))return true;
        return false;
    }
    boolean containsAny(String... keys){
        for(String k:keys)if(contains(k))return true;
        return false;
    }
    List<Node> findAll(String text,boolean desc){
        String key=Rules.normalized(text);
        LinkedHashMap<String,Node> matches=new LinkedHashMap<>();
        for(Node n:nodes)if(n.shown()&&Rules.normalized(desc?n.desc:n.text).equals(key)){
            matches.put(n.rect.toShortString(),n);
        }
        List<Node> list=new ArrayList<>(matches.values());
        Collections.sort(list,(a,b)->{
            int clk=Boolean.compare(b.clickable,a.clickable);
            if(clk!=0)return clk;
            int top=Integer.compare(a.rect.top,b.rect.top);
            return top!=0?top:Integer.compare(a.rect.left,b.rect.left);
        });
        return list;
    }
    Node find(String text,boolean desc){
        List<Node> list=findAll(text,desc);
        return list.isEmpty()?null:list.get(0);
    }
    Node either(String text){
        Node n=find(text,false);
        return n!=null?n:find(text,true);
    }
    Node findContains(String keyword){
        String key=Rules.normalized(keyword);
        Node best=null;
        for(Node n:nodes){
            if(!n.shown())continue;
            if(Rules.normalized(n.text).contains(key)||Rules.normalized(n.desc).contains(key)){
                if(best==null||(n.clickable&&!best.clickable)||n.rect.top<best.rect.top)best=n;
            }
        }
        return best;
    }
    static boolean promotional(Node n){
        String label=Rules.normalized(texts(n));
        for(String word:new String[]{"去看看","查看详情","立即参与","去参与","立即参加","立即领取","立即开通",
                "开通会员","去了解","去体验","立即下载","广告","立即购买","立即更新","去使用"})
            if(label.contains(word))return true;
        return false;
    }
    Node findTemplateSendButton(int screenWidth,int screenHeight){
        Node best=null;
        int minLeft=(int)(screenWidth*0.65f);
        int minTop=(int)(screenHeight*0.75f);
        for(Node n:nodes){
            if(!n.shown()||!n.clickable)continue;
            if(!"android.widget.Button".equals(n.cls)||promotional(n)||!n.onScreen(screenWidth,screenHeight))continue;
            if(n.rect.left>=minLeft&&n.rect.top>=minTop){
                if(best==null||n.rect.bottom>best.rect.bottom||(n.rect.bottom==best.rect.bottom&&n.rect.right>best.rect.right)){
                    best=n;
                }
            }
        }
        return best;
    }
    String templateTitle(int screenHeight){
        int maxTop=(int)(screenHeight*0.18f);
        Node best=null;
        for(Node n:nodes){
            if(!n.shown()||n.rect.top>maxTop)continue;
            String t=n.text.trim();
            if(t.isEmpty()||t.equals("返回")||t.equals("分享")||t.equals("图1")||t.length()>30)continue;
            if(best==null||n.rect.top<best.rect.top)best=n;
        }
        return best!=null?best.text.trim():"";
    }
    String templatePromptText(int screenHeight){
        int minTop=(int)(screenHeight*0.55f);
        StringBuilder sb=new StringBuilder();
        for(Node n:nodes){
            if(!n.shown()||n.rect.top<minTop)continue;
            String t=n.text.trim();
            if(!t.isEmpty()&&!t.equals("图1")&&!t.equals("图2")){
                if(sb.length()>0)sb.append(' ');
                sb.append(t);
            }
            String d=n.desc.trim();
            if(!d.isEmpty()&&!d.equals(t)&&!d.equals("图1")&&!d.equals("图2")){
                if(sb.length()>0)sb.append(' ');
                sb.append(d);
            }
        }
        return sb.toString();
    }
    Node findWelfarePill(int screenHeight){
        if(drawerOpen())return null;
        int minTop=(int)(screenHeight*0.5f);
        Node best=null;
        for(Node n:nodes){
            if(!n.shown()||n.rect.top<minTop)continue;
            if(Rules.isWelfareLabel(n.text)||Rules.isWelfareLabel(n.desc)){
                if(best==null||n.rect.width()>best.rect.width())best=n;
            }
        }
        return best;
    }
    Node findSidebarWelfareEntry(int screenWidth,int screenHeight){
        LinkedHashMap<String,Node> uniq=new LinkedHashMap<>();
        for(String label:new String[]{"成长中心","福利中心"}){
            for(Node n:findAll(label,false))uniq.putIfAbsent(n.rect.toShortString(),n);
            for(Node n:findAll(label,true))uniq.putIfAbsent(n.rect.toShortString(),n);
        }
        Node best=null;
        for(Node n:uniq.values()){
            if(!n.onScreen(screenWidth,screenHeight))continue;
            if(n.rect.centerX()<screenWidth*0.80f&&n.rect.top<screenHeight*0.78f){
                if(best==null||(n.clickable&&!best.clickable)||(n.clickable==best.clickable&&n.rect.top<best.rect.top))best=n;
            }
        }
        if(best!=null)return best;
        for(Node n:uniq.values()){
            if(!n.onScreen(screenWidth,screenHeight))continue;
            if(best==null||(n.clickable&&!best.clickable)||(n.clickable==best.clickable&&n.rect.top<best.rect.top))best=n;
        }
        if(best!=null)return best;
        Node fallback=either("成长中心");
        return fallback!=null?fallback:either("福利中心");
    }
    boolean hasMergedFunSection(){
        for(Node n:nodes){
            if(!n.shown())continue;
            if(Rules.isMergedFunTitle(Rules.normalized(n.text))||Rules.isMergedFunTitle(Rules.normalized(n.desc)))return true;
        }
        return false;
    }
    boolean hasStandaloneSameTemplateSection(){
        for(Node n:nodes){
            if(!n.shown())continue;
            if(Rules.hasStandaloneSameTemplateTitle(Rules.normalized(n.text))||Rules.hasStandaloneSameTemplateTitle(Rules.normalized(n.desc)))return true;
        }
        return false;
    }
    boolean isMergedFunOnly(){
        return hasMergedFunSection()&&!hasStandaloneSameTemplateSection();
    }
    private static boolean experienceAdLabel(String norm){
        for(String w:new String[]{"开通会员","立即开通","立即购买","立即下载","广告","立即更新","功能讲解"})
            if(norm.contains(w))return true;
        return false;
    }
    private int[] experienceBounds(int screenHeight){
        int expY=-1;
        for(Node n:nodes){
            if(!n.shown())continue;
            String t=Rules.normalized(n.text+" "+n.desc);
            if(t.contains("体验功能得积分")&&(expY<0||n.rect.top<expY))expY=n.rect.top;
        }
        if(expY<0)return null;
        int endY=screenHeight>0?expY+Math.round(screenHeight*0.45f):expY+900;
        for(Node n:nodes){
            if(!n.shown()||n.rect.top<=expY+20)continue;
            String t=Rules.normalized(n.text+" "+n.desc);
            if(t.contains("探索更多任务")||t.contains("当日凌晨0点更新任务")||t.contains("邀2名新用户")
                    ||t.contains("使用写作能力")||t.contains("使用拍题能力")||t.contains("使用P图能力")){
                endY=Math.min(endY,n.rect.top);
            }
        }
        return new int[]{expY,endY};
    }
    Node findExperienceButton(int screenWidth,int screenHeight){
        int[] range=experienceBounds(screenHeight);
        if(range==null)return null;
        int expY=range[0],endY=range[1];
        LinkedHashMap<String,Node> uniq=new LinkedHashMap<>();
        for(Node n:findAll("去体验",false))uniq.put(n.rect.toShortString(),n);
        for(Node n:findAll("去体验",true))uniq.putIfAbsent(n.rect.toShortString(),n);
        boolean checkBounds=screenWidth>0&&screenHeight>0;
        Node best=null;
        for(Node n:uniq.values()){
            if(experienceAdLabel(Rules.normalized(texts(n))))continue;
            if(n.rect.top<expY-20||n.rect.top>=endY)continue;
            if(checkBounds&&!n.onScreen(screenWidth,screenHeight))continue;
            if(best==null||preferDailyAsk(n,best,expY))best=n;
        }
        return best;
    }
    String experienceFeatureText(int screenHeight){
        int[] range=experienceBounds(screenHeight);
        if(range==null)return "";
        int expY=range[0],endY=range[1];
        LinkedHashSet<String> parts=new LinkedHashSet<>();
        for(Node n:nodes){
            if(!n.shown()||n.rect.top<expY-10||n.rect.top>=endY)continue;
            String raw=Rules.normalized(n.text.isEmpty()?n.desc:n.text);
            if(raw.isEmpty()||raw.length()>30||raw.contains("体验功能得积分")
                    ||raw.equals("功能讲解")||raw.equals("去体验")||raw.matches("[\\d+]+"))continue;
            parts.add(raw);
            if(parts.size()>=4)break;
        }
        return String.join(" ",parts);
    }
    Node findDailyAskButton(){return findDailyAskButton(0,0);}
    Node findDailyAskButton(int screenWidth,int screenHeight){
        int dailyY=-1,funY=Integer.MAX_VALUE;
        for(Node n:nodes){
            if(!n.shown())continue;
            String t=Rules.normalized(n.text+" "+n.desc);
            if(Rules.matchesTask(t,"daily")&&(dailyY<0||n.rect.top<dailyY))dailyY=n.rect.top;
            if((t.contains("趣问元宝")||t.contains("点击查看趣味内容")||t.contains("趣味内容得积分")
                    ||t.contains("体验功能得积分")||t.contains("做同款模版")||t.contains("做同款模板")
                    ||t.contains("试试大家都在玩的模版")||t.contains("试试大家都在玩的模板")
                    ||t.contains("试试大家都在"))&&n.rect.top<funY)funY=n.rect.top;
        }
        if(dailyY<0)return null;
        LinkedHashMap<String,Node> uniq=new LinkedHashMap<>();
        for(Node n:findAll("去提问",false))uniq.put(n.rect.toShortString(),n);
        for(Node n:findAll("去提问",true))uniq.putIfAbsent(n.rect.toShortString(),n);
        int maxDist=funY<Integer.MAX_VALUE?Math.max(500,funY-dailyY):900;
        boolean checkBounds=screenWidth>0&&screenHeight>0;
        Node best=null;
        for(Node n:uniq.values()){
            if(promotional(n)||n.rect.top>=funY || Math.abs(n.rect.centerY()-dailyY)>=maxDist)continue;
            // Only the unbounded overload may return a scroll hint or progress marker.
            if(checkBounds && (!n.onScreen(screenWidth,screenHeight)
                    || n.rect.top<screenHeight*.08f || n.rect.bottom>screenHeight*.94f))continue;
            if(best==null || preferDailyAsk(n,best,dailyY))best=n;
        }
        return best;
    }
    private static boolean preferDailyAsk(Node n,Node best,int dailyY){
        Rect a=n.rect,b=best.rect;
        // WebViews often expose a clickable row and a non-clickable label inside it.
        if(a.left>=b.left && a.right<=b.right && a.centerY()>=b.top && a.centerY()<b.bottom
                && a.width()<b.width())return true;
        if(b.left>=a.left && b.right<=a.right && b.centerY()>=a.top && b.centerY()<a.bottom
                && b.width()<a.width())return false;
        int delta=Math.abs(a.centerY()-dailyY)-Math.abs(b.centerY()-dailyY);
        if(Math.abs(delta)>40)return delta<0;
        if(a.width()!=b.width())return a.width()<b.width();
        return n.clickable && !best.clickable;
    }
    Node dailyChatComposer(){
        if(welfare()||mallPage()||!chatReady())return null;
        Node editor=composer();
        return editor!=null?editor:bottomEditor();
    }
    boolean dailyCompleted(){
        int dailyY=Integer.MAX_VALUE;
        for(Node n:nodes){
            if(n.visibleBox()&&"daily".equals(sectionId(Rules.normalized(n.text+" "+n.desc))))
                dailyY=Math.min(dailyY,n.rect.top);
        }
        if(dailyY==Integer.MAX_VALUE)return false;
        Node next=null;
        for(Node n:nodes){
            if(!n.visibleBox()||n.rect.top<dailyY||(next!=null&&n.rect.top>=next.rect.top))continue;
            if(otherSection(n,"daily"))next=n;
        }
        for(Node n:nodes){
            if(!n.visibleBox()||n.rect.top<dailyY-80)continue;
            if(next!=null&&(n.rect.top>=next.rect.top||sameRow(n,next)))continue;
            if(Rules.normalized(n.text).equals("今日已完成")||Rules.normalized(n.desc).equals("今日已完成"))return true;
        }
        return false;
    }
    boolean minePage(){
        return has("返回")&&(either("用户头像")!=null||contains("个人主页"));
    }
    boolean hasDrawerId(){
        for(Node n:nodes)if(n.shown()&&n.id!=null&&(n.id.endsWith(":id/cv_drawer_container")||n.id.endsWith(":id/cv_drawer")))return true;
        return false;
    }
    boolean drawerOpen(){
        if(minePage())return false;
        if(hasDrawerId())return true;
        if(!(either("成长中心")!=null||either("福利中心")!=null))return false;
        // 2.96/2.97 抽屉特征：创建分组 / 成果空间 / 批量操作，或"搜索"且无抽屉按钮、无聊天首页特征
        if(either("创建分组")!=null||either("成果空间")!=null||either("批量操作")!=null)return true;
        if(either("搜索")!=null&&either("抽屉页入口")==null
                &&!contains("按住说话")&&!has("拍照")&&!has("快速"))return true;
        // 2.98+ 新抽屉：元宝派 / 资料库 / 技能+分组（聊天首页与成长中心页均不含这些入口）
        return contains("元宝派")||contains("资料库")||(either("技能")!=null&&either("分组")!=null);
    }
    boolean visitorHome(){
        if(contains("登录即可体验更多功能"))return true;
        for(Node n:nodes)if(n.shown()&&n.id!=null&&(n.id.endsWith(":id/visitor_login_button")||n.id.endsWith(":id/tv_visitor_login_tips")))return true;
        String nick=homeGreetingNickname();
        return nick.startsWith("用户")&&has("登录");
    }
    boolean photoEditor(){
        return has("智能P图")&&(has("精选")||contains("小番茄")||contains("胶片柔光")||contains("柔光特效")||contains("清透阳光")||has("实用工具")||has("点击添加创作素材"));
    }
    boolean writingMode(){
        return contains("选择写作类型")||(has("AI写作")&&!welfare());
    }
    boolean chatReady(){
        if(drawerOpen()||minePage()||visitorHome()||loginPage()||photoEditor()||camera())return false;
        if(either("抽屉页入口")==null&&!chatHomeChrome())return false;
        for(Node n:nodes)if(n.shown()&&n.cls.equals("android.widget.EditText"))return true;
        return false;
    }
    /**
     * 元宝 2.98+ 对话首页/新对话页：顶部「Hi，昵称」或带「新建对话 / 抽屉页入口」，
     * 底部出现「按住说话 / 拍照 / 快速 / 成长中心」等新入口；部分版本不再提供「抽屉页入口」。
     */
    boolean chatHomeChrome(){
        if(welfare()||mallPage()||orderDetailPage()||drawerOpen()||minePage()||visitorHome()||loginPage()||photoEditor()||camera())return false;
        boolean anchor=either("抽屉页入口")!=null||!homeGreetingNickname().isEmpty()
                ||has("新建对话")||has("AI创作")||has("拍题答疑");
        boolean input=has("按住说话")||contains("按住说话")||has("拍照")||contains("拍照");
        return anchor&&input;
    }
    /** 新版对话首页的语音输入态：底部只有「按住说话」，没有可写的文字输入框。 */
    boolean chatVoiceMode(){
        return chatHomeChrome()&&composer()==null&&(has("按住说话")||contains("按住说话"));
    }
    /** 语音输入态下用于切回键盘输入的节点：优先明确标注键盘/文字输入的控件，其次「按住说话」本身。 */
    Node chatVoiceSwitchButton(){
        Node voice=either("按住说话");
        if(voice==null)voice=findContains("按住说话");
        Node best=null;
        for(Node n:nodes){
            if(!n.shown())continue;
            String t=Rules.normalized(n.text+" "+n.desc);
            if(t.isEmpty()||t.contains("语音")||t.contains("按住说话"))continue;
            boolean keyboard=t.contains("键盘")||t.contains("打字")||t.contains("文字输入")
                    ||(t.contains("切换")&&t.contains("输入"));
            if(!keyboard)continue;
            if(best==null||(n.clickable&&!best.clickable))best=n;
        }
        return best!=null?best:voice;
    }
    boolean loading(){return contains("skeleton")&&!welfare()&&!chatReady()&&!drawerOpen();}
    Node current(Node previous){
        if(previous==null)return null;
        Node best=null;long bestDist=Long.MAX_VALUE;
        for(Node n:nodes){
            if(!n.shown()||n.windowId!=previous.windowId||!n.cls.equals(previous.cls))continue;
            if(!n.text.equals(previous.text)||!n.desc.equals(previous.desc))continue;
            if(previous.id!=null&&!previous.id.equals(n.id))continue;
            if(n.rect.equals(previous.rect))return n;
            long dx=n.rect.centerX()-previous.rect.centerX();
            long dy=n.rect.centerY()-previous.rect.centerY();
            long dist=dx*dx+dy*dy;
            if(dist<bestDist){best=n;bestDist=dist;}
        }
        long limit=Math.max(96,Math.min(240,previous.rect.height()*2));
        return bestDist<=limit*limit?best:null;
    }
    boolean sampleReady(){
        StringBuilder labels=new StringBuilder();
        for(Node n:nodes)if(n.shown())labels.append(n.text).append(' ').append(n.desc).append(' ');
        return Rules.sampleReady(labels.toString());
    }
    boolean welfare(){
        if(drawerOpen()||mallPage()||orderDetailPage())return false;
        return welfareTasks()||(has("兑换商城")&&has("奖品记录")&&contains("规则"));
    }
    private boolean hasDailyTitle(){
        for(Node n:nodes)if(n.shown()&&(Rules.matchesDailyTitle(Rules.normalized(n.text))||Rules.matchesDailyTitle(Rules.normalized(n.desc))))return true;
        return false;
    }
    boolean mistakeBookPage(){
        return !welfare()&&has("错题本")&&(either("录题")!=null||either("去录题")!=null||either("举一反三")!=null||either("管理错题")!=null);
    }
    boolean learningImportPage(){
        return !welfare()&&has("拍题答疑")&&has("作业批改");
    }
    Node findImportSelectable(int tabBottom,int screenHeight){
        int maxBottom=Math.round(screenHeight*0.86f);
        List<Node> unchecked=new ArrayList<>();
        for(Node n:nodes){
            if(!n.shown()||n.rect.top<=tabBottom||n.rect.bottom>=maxBottom)continue;
            if("unchecked".equalsIgnoreCase(n.desc.trim())||"unchecked".equalsIgnoreCase(n.text.trim())){
                unchecked.add(n);
            }
        }
        if(!unchecked.isEmpty()){
            Collections.sort(unchecked,(a,b)->Integer.compare(a.rect.top,b.rect.top));
            return unchecked.get(0);
        }
        List<Node> fallback=new ArrayList<>();
        for(Node n:nodes){
            if(!n.shown()||!n.clickable||n.rect.top<=tabBottom+24||n.rect.bottom>=maxBottom)continue;
            if(n.rect.height()<40||n.rect.width()<40)continue;
            String lbl=Rules.normalized(n.text+n.desc);
            if(lbl.equals("拍题答疑")||lbl.equals("作业批改")||lbl.equals("学科")||lbl.equals("录入时间")
                    ||lbl.equals("仅显示未添加")||lbl.equals("返回")||lbl.equals("活动小窗")||lbl.startsWith("导入"))continue;
            fallback.add(n);
        }
        if(fallback.isEmpty())return null;
        Collections.sort(fallback,(a,b)->Integer.compare(a.rect.top,b.rect.top));
        return fallback.get(0);
    }
    Node findImportAction(int screenHeight){
        int minTop=Math.round(screenHeight*0.80f);
        Node plain=null,counted=null;
        for(Node n:nodes){
            if(!n.shown()||n.rect.top<=minTop)continue;
            String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
            String lbl=!t.isEmpty()?t:d;
            if(lbl.startsWith("导入(")||lbl.startsWith("导入（")){
                if(counted==null||(n.clickable&&!counted.clickable))counted=n;
            }else if(lbl.equals("导入")){
                if(plain==null||(n.clickable&&!plain.clickable))plain=n;
            }
        }
        return counted!=null?counted:plain;
    }
    private boolean welfareTasks(){
        return hasDailyTitle()||containsAny("当日凌晨0点更新任务","探索更多任务","做同款模版得积分","做同款模板得积分",
                "试试大家都在玩的模版","试试大家都在玩的模板","趣问元宝","点击查看趣味内容","趣味内容得积分",
                "体验功能得积分","使用写作能力生成结果","拍摄题目生成结果","使用P图能力生成结果",
                "使用错题本录题功能","增加新录题");
    }
    // The daily sign-in card can be visible while the wallet is still above the viewport.
    Node mallEntry(int height){
        Node best=null;
        for(Node n:nodes){
            if(!n.shown() || n.rect.centerY()>=height)continue;
            String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
            if(t.equals("兑换商城") || d.equals("兑换商城"))return n;
            if((t.contains("兑换商城") || d.contains("兑换商城")) &&
                (best==null || (n.clickable && !best.clickable)))best=n;
        }
        return best;
    }
    boolean atWelfareTop(){
        return hasDailyTitle()||contains("签到提醒");
    }
    boolean camera(){return contains("案例演示")||contains("请平行于纸面拍摄")||contains("点击照亮")||sampleReady();}
    private boolean rewardMessage(){
        return containsAny("恭喜获得","恭喜完成","签到成功","领取成功","开心收下")||has("任务完成")||has("开启签到提醒")||gainPointsPopupText();
    }
    private static final java.util.regex.Pattern GAIN_POINTS=java.util.regex.Pattern.compile("(?:获得|领取|奖励|到账)[^0-9]{0,6}\\d+(?:\\.\\d+)?[^0-9]{0,3}(?:积分|分)");
    /** 「获得 xx 积分」类到账提示（Toast/弹窗文案可能不带“恭喜”）。 */
    boolean gainPointsPopupText(){
        if(camera()||mallPage())return false;
        for(Node n:nodes){
            if(!n.shown())continue;
            String t=Rules.normalized(n.text)+" "+Rules.normalized(n.desc);
            if(GAIN_POINTS.matcher(t).find())return true;
        }
        return containsAny("积分已到账","积分已发放","奖励已到账","积分到账","积分已入账");
    }
    /** 开启通知权限/消息通知类提示：只能点“暂不开启/以后再说”或按返回，绝不能点“去开启”。 */
    boolean notificationPrompt(){
        if(camera()||mallPage()||has("立即兑换"))return false;
        boolean topic=containsAny("开启通知","打开通知","通知权限","允许通知","接收通知","消息通知","推送通知","系统通知","通知栏","开启推送","通知开关");
        if(!topic)return false;
        return either("去开启")!=null||either("去设置")!=null||either("去打开")!=null||either("立即开启")!=null
                ||either("允许")!=null||either("开启")!=null||either("暂不开启")!=null||either("以后再说")!=null
                ||either("我知道了")!=null||either("取消")!=null||either("关闭")!=null;
    }
    Node findNoticeDismissButton(){
        String[] labels={"暂不开启","暂不打开","暂不需要","不需要","以后再说","下次再说","取消","关闭","我知道了","知道啦","知道了","跳过","close","×","✕"};
        for(String label:labels){
            for(boolean desc:new boolean[]{false,true}){
                for(Node n:findAll(label,desc))if(!promotional(n))return n;
            }
        }
        return null;
    }
    boolean hasRewardPopupText(){return hasRewardPopupText(true);}
    boolean hasRewardPopupText(boolean inRedeemFlow){
        if(camera()||mallPage()||has("立即兑换"))return false;
        if(inRedeemFlow&&(has("去使用")||contains("兑换成功")||orderDetailPage()))return false;
        if(has("开启签到提醒")||containsAny("开心收下","恭喜获得","恭喜完成","签到成功","领取成功"))return true;
        if(gainPointsPopupText())return true;
        return !welfare()&&has("任务完成");
    }
    static boolean safeCloseTarget(Node n,int width,int height){
        if(!n.onScreen(width,height)||promotional(n))return false;
        long limit=(long)width*height/4,area=(long)n.rect.width()*n.rect.height();
        if(area>limit)return false;
        if(n.clickable)return true;
        int depth=0;
        int maxBtnH=Math.max(220,Math.round(height*0.14f));
        for(Node p=n.parent;p!=null;p=p.parent){
            depth++;
            if(!p.clickable)continue;
            long pArea=(long)p.rect.width()*p.rect.height();
            return depth<=2&&p.shown()&&!promotional(p)&&
                    pArea<=Math.min(limit,24L*area)&&
                    p.rect.height()<=maxBtnH&&p.rect.width()<=Math.round(width*0.88f);
        }
        // Flat WebView snapshots can expose just the label and no clickable parent.
        return true;
    }
    Node findRewardCloseButton(){return findRewardCloseButton(true);}
    Node findRewardCloseButton(boolean inRedeemFlow){
        if(camera()||has("立即兑换"))return null;
        if(inRedeemFlow&&(has("去使用")||contains("兑换成功")||orderDetailPage()))return null;
        boolean guide=(contains("新版本")&&contains("立即更新"))||
                containsAny("新功能","青少年模式","未成年人模式","无水印保存功能","产物挪到这里","错题自动加入错题本");
        if(!guide&&!rewardMessage())return null;
        String[] labels=guide
            ?new String[]{"暂不开启","暂不更新","以后再说","下次再说","我知道了","知道了","跳过","关闭","取消","close"}
            :new String[]{"开心收下","收下","我知道了","知道啦","知道了","好的","确定","完成","我知道了","关闭","close","×","✕"};
        for(String label:labels){
            for(boolean desc:new boolean[]{false,true}){
                for(Node n:findAll(label,desc))if(!promotional(n))return n;
            }
        }
        return null;
    }
    boolean hasAnyTaskMarker(){
        for(String id:Rules.IDS)if(hasTaskMarker(id))return true;
        return false;
    }
    boolean hasTaskMarker(String id){
        if("same_template".equals(id)&&isMergedFunOnly())return false;
        for(Node n:nodes){
            if(!n.shown())continue;
            if(Rules.matchesTask(Rules.normalized(n.text),id)||Rules.matchesTask(Rules.normalized(n.desc),id))return true;
        }
        return false;
    }
    Node section(String anchor){
        List<Node> matches=new ArrayList<>();
        String key=Rules.normalized(anchor);
        for(Node n:nodes)if(n.shown()&&(Rules.normalized(n.text).contains(key)||Rules.normalized(n.desc).contains(key)))matches.add(n);
        List<Node> roots=new ArrayList<>();
        for(Node n:matches){Node p=n.parent;while(p!=null&&!matches.contains(p))p=p.parent;if(p==null)roots.add(n);}
        if(roots.isEmpty()||roots.get(0).parent==null)return null;
        return roots.get(0).parent;
    }
    static String texts(Node n){
        StringBuilder b=new StringBuilder();
        if(!n.text.isEmpty())b.append(n.text);
        if(!n.desc.isEmpty()&&!n.desc.equals(n.text)){if(b.length()>0)b.append(' ');b.append(n.desc);}
        for(Node c:n.children){
            if(!c.visible)continue;
            String ct=texts(c);
            if(!ct.isEmpty()){if(b.length()>0)b.append(' ');b.append(ct);}
        }
        return b.toString();
    }
    int[] progressForId(String id){
        if("same_template".equals(id)&&isMergedFunOnly())return null;
        if("daily".equals(id)){
            if(dailyCompleted())return new int[]{1,1};
            if(findDailyAskButton()!=null)return new int[]{0,1};
            return null;
        }
        for(String marker:Rules.markersFor(id)){
            List<int[]> values=counterValues(Rules.normalized(marker));
            if(!values.isEmpty())return values.get(0);
        }
        // Single-shot tasks (e.g. same_template / fun without "(0/3)") show a gray "已领取" badge once done.
        for(String marker:Rules.markersFor(id)){
            if(hasClaimedBadgeNear(Rules.normalized(marker)))return new int[]{1,1};
        }
        return null;
    }
    private boolean hasClaimedBadgeNear(String key){
        for(Node n:nodes){
            if(!n.shown())continue;
            if(!Rules.normalized(n.text).contains(key)&&!Rules.normalized(n.desc).contains(key))continue;
            Node p=n;
            for(int level=0;p!=null&&level<5;level++,p=p.parent){
                String block=texts(p);
                if(Rules.isSingleSectionClaimed(block))return true;
            }
            if(nearby(n,true)!=null)return true;
        }
        return false;
    }
    int[] progress(String anchor){
        String key=Rules.normalized(anchor);
        List<int[]> values=counterValues(key);
        if(values.isEmpty()){
            String alias=anchor.contains("拍摄题目")?"使用拍题能力":anchor.contains("写作")?"使用写作能力":anchor.contains("P图")?"使用P图能力":anchor;
            values=counterValues(Rules.normalized(alias));
        }
        if(values.isEmpty())return null;
        return values.get(0);
    }
    // Only use a single task as an anchor. Merged WebView summaries are not rows.
    private static String sectionId(String normalized){
        String id=null;
        for(String candidate:Rules.IDS){
            if(!Rules.matchesTask(normalized,candidate))continue;
            if(id!=null)return null;
            id=candidate;
        }
        return id;
    }

    private boolean otherSection(Node n,String id){
        String label=Rules.normalized(n.text+" "+n.desc);
        if("fun".equals(id)&&isMergedFunOnly()&&label.contains("做同款")&&!Rules.hasStandaloneSameTemplateTitle(label)){
            return false;
        }
        return Rules.countTaskSections(label)>0&&!id.equals(sectionId(label));
    }
    private static boolean sameRow(Node a,Node b){
        int h=Math.min(a.rect.height(),b.rect.height());
        if(h<=0)return false;
        int overlap=Math.min(a.rect.bottom,b.rect.bottom)-Math.max(a.rect.top,b.rect.top);
        return overlap>0&&overlap*2>=h;
    }
    private int[] nearby(Node anchor,boolean badge){
        String id=sectionId(Rules.normalized(anchor.text+" "+anchor.desc));
        if(id==null)return null;
        int start=anchor.rect.top;
        int end=start+Math.max(180,Math.min(560,anchor.rect.height()*5));
        List<Node> boundaries=new ArrayList<>();
        for(Node n:nodes){
            if(!n.visibleBox()||n==anchor||n.rect.top>end+n.rect.height()/2)continue;
            if(!otherSection(n,id))continue;
            if(sameRow(n,anchor))return null;
            if(n.rect.top<start)continue;
            boundaries.add(n);
            end=Math.min(end,n.rect.top);
        }
        int[] found=null;
        for(Node n:nodes){
            if(!n.shown()||n==anchor||n.rect.top>=end||(n.rect.top<start&&!sameRow(n,anchor)))continue;
            boolean nextRow=false;
            for(Node boundary:boundaries)if(sameRow(n,boundary)){nextRow=true;break;}
            if(nextRow)continue;
            String t=Rules.normalized(n.text+" "+n.desc);
            if(Rules.countTaskSections(t)>0)continue;
            if(badge){
                if(Rules.isSingleSectionClaimed(t))return new int[]{1,1};
            }else{
                int[] p=Rules.progressOrNull(n.text+" "+n.desc);
                if(p==null)continue;
                if(found!=null&&(found[0]!=p[0]||found[1]!=p[1]))return null;
                found=p;
            }
        }
        return found;
    }

    List<int[]> counterValues(String key){
        List<int[]> values=new ArrayList<>();
        for(Node n:nodes)if(n.shown()&&(Rules.normalized(n.text).contains(key)||Rules.normalized(n.desc).contains(key))){
            Node p=n;
            for(int level=0;p!=null&&level<6;level++,p=p.parent){
                try{values.add(Rules.taskProgress(texts(p)));break;}catch(IllegalStateException ignored){}
            }
            if(!values.isEmpty())return values;
            int[] nearby=nearby(n,false);
            if(nearby!=null){values.add(nearby);return values;}
        }
        return values;
    }
    static boolean inside(Node n,Node parent){if(parent==null)return false;for(Node p=n;p!=null;p=p.parent)if(p==parent)return true;return false;}
    static class MallCardMatch {
        boolean found;
        String actionText="";
        Node actionNode;
    }
    boolean mallPage(){
        if(drawerOpen()||orderDetailPage())return false;
        if(containsAny("全部商品","音频权益","社交权益","音乐权益","游戏权益","视频权益","话费权益",
                "按热度推荐","只看可兑换","每天限兑换","每3天限兑换","每7天限兑换","每14天限兑换","每30天限兑换"))return true;
        if(welfareTasks())return false;
        return contains("我的积分")||contains("回到顶部")||(has("兑换商城")&&contains("限兑换"));
    }
    boolean orderDetailPage(){
        if((has("奖品记录")||has("积分明细"))&&has("已过期")&&
                !contains("订单详情")&&!contains("商品金额"))return false;
        return contains("订单详情")||contains("商品金额")||has("立即使用")||has("待使用")||has("已使用");
    }
    boolean orderNeedsBinding(){
        for(Node n:nodes){
            if(!n.shown())continue;
            for(String raw:new String[]{n.text,n.desc}){
                String s=Rules.normalized(raw);
                if(s.isEmpty()||s.length()>36||s.contains("使用规则")||
                        s.contains("本商品为虚拟商品")||s.contains("使用积分兑换成功后"))continue;
                if(Rules.needsBinding(s))return true;
            }
        }
        return false;
    }
    boolean orderUsed(){
        return has("已使用")&&!has("待使用")&&!has("立即使用");
    }
    /** Returns the nearest clickable button-sized ancestor so WebView overlays receive reliable taps. */
    static Node clickableButtonHost(Node n,int screenWidth,int screenHeight){
        if(n==null)return null;
        if(n.clickable&&n.onScreen(screenWidth,screenHeight))return n;
        long limit=(long)screenWidth*screenHeight/4;
        int maxH=Math.round(screenHeight*0.18f);
        Node p=n.parent;
        for(int depth=0;p!=null&&depth<3;depth++,p=p.parent){
            if(!p.clickable||!p.onScreen(screenWidth,screenHeight))continue;
            long area=(long)p.rect.width()*p.rect.height();
            if(area<=limit&&p.rect.height()<=maxH)return p;
        }
        return n;
    }
    Node findRedeemUseNowButton(int screenWidth,int screenHeight){
        return findActionButton(screenWidth,screenHeight,true);
    }
    Node findOrderUseButton(int screenWidth,int screenHeight){
        return findActionButton(screenWidth,screenHeight,false);
    }
    private Node findActionButton(int screenWidth,int screenHeight,boolean redeemModal){
        Node best=null;
        int bestScore=-1;
        long bestArea=-1;
        long limit=(long)screenWidth*screenHeight/4;
        boolean successModal=redeemModal&&containsAny("兑换成功","已发放","已存入","已放入","兑换完成","恭喜");
        for(Node n:nodes){
            if(!n.onScreen(screenWidth,screenHeight))continue;
            long area=(long)n.rect.width()*n.rect.height();
            if(area<=0||area>limit)continue;
            String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
            String lbl=!t.isEmpty()?t:d;
            if(lbl.isEmpty()||lbl.contains("使用规则")||lbl.equals("已使用")||(!redeemModal&&lbl.equals("待使用")))continue;
            int tier=0;
            if(redeemModal){
                if(t.equals("去使用")||d.equals("去使用"))tier=300;
                else if(lbl.length()<=8&&lbl.contains("去使用"))tier=200;
                else if(successModal&&lbl.length()<=8&&(lbl.contains("立即使用")||lbl.contains("前往使用")||lbl.contains("去查看")||lbl.contains("查看奖品")))tier=100;
            }else{
                if(t.equals("立即使用")||d.equals("立即使用"))tier=300;
                else if(lbl.length()<=8&&(lbl.contains("立即使用")||lbl.contains("确认使用")||lbl.contains("去使用")))tier=200;
            }
            if(tier==0)continue;
            Node host=clickableButtonHost(n,screenWidth,screenHeight);
            boolean centered=Math.abs(n.rect.centerX()-screenWidth/2)<=screenWidth*0.18f;
            boolean wideModal=n.rect.width()>=screenWidth*0.25f||(host!=null&&host.rect.width()>=screenWidth*0.25f);
            int score=tier+(centered?40:0)+(wideModal?25:0)+(n.clickable?30:0)+(host!=null&&host.clickable?20:0)
                    +(n.rect.top>screenHeight*0.25f?15:0)
                    +(n.rect.height()>=48&&n.rect.width()>=100?10:0);
            if(score>bestScore||(score==bestScore&&area>bestArea)){
                best=n;
                bestScore=score;
                bestArea=area;
            }
        }
        return best;
    }
    private static boolean rewardContext(String text){
        return text.contains("奖励")||text.contains("得积分")||text.contains("领取")||
                text.contains("恭喜")||text.contains("可获得")||Rules.countTaskSections(text)>0;
    }
    int readPoints(int screenHeight){
        int maxTop=(int)(screenHeight*0.30f);
        // 1. Prefer explicit "我的积分: NNNNN" text in sticky top bar.
        for(Node n:nodes){
            if(!n.shown()||n.rect.top>maxTop)continue;
            String t=n.text+" "+n.desc;
            if(t.contains("我的积分")){
                int v=Rules.parsePoints(t);
                if(v>=0)return v;
            }
        }
        // 2. Fallback: standalone points integer near top bar only when header context is visible.
        boolean header=(has("兑换商城")&&has("奖品记录"))||(mallPage()&&(contains("全部商品")||contains("我的积分")));
        int best=-1,bestScore=Integer.MAX_VALUE;
        for(Node n:nodes){
            if(!n.shown()||n.rect.top>maxTop)continue;
            String raw=Rules.normalized(n.text.isEmpty()?n.desc:n.text).replace(",","").replace("，","");
            if(!raw.matches("\\d{1,8}")||rewardContext(n.desc))continue;
            int walletGap=Integer.MAX_VALUE,rewardGap=Integer.MAX_VALUE;
            boolean walletUnder=false;
            for(Node label:nodes){
                if(label==n||!label.visibleBox())continue;
                int gap=Math.abs(label.rect.centerY()-n.rect.centerY());
                if(gap>Math.max(64,n.rect.height()*2))continue;
                String t=Rules.normalized(label.text),d=Rules.normalized(label.desc);
                if(t.equals("我的积分")||d.equals("我的积分")||t.equals("我的积分：")||d.equals("我的积分：")
                        ||t.equals("我的积分:")||d.equals("我的积分:")||t.equals("积分")||d.equals("积分")){
                    walletGap=Math.min(walletGap,gap);
                    boolean belowWallet=n.rect.top>=label.rect.top
                            &&n.rect.top-label.rect.bottom<=Math.max(48,n.rect.height())
                            &&Math.abs(label.rect.centerX()-n.rect.centerX())<=Math.max(label.rect.width(),n.rect.width())+48;
                    if(belowWallet)walletUnder=true;
                }else if(header&&gap<n.rect.height()/2
                        &&(t.equals("奖品记录")||d.equals("奖品记录")||t.equals("奖品记录>")||d.equals("奖品记录>")
                        ||t.equals("兑换商城")||d.equals("兑换商城"))){
                    walletGap=Math.min(walletGap,gap);
                }
                if(rewardContext(t+d))rewardGap=Math.min(rewardGap,gap);
            }
            boolean walletRow=walletGap<n.rect.height()/2||walletUnder;
            if(rewardGap!=Integer.MAX_VALUE&&(!walletRow||rewardGap<=walletGap))continue;
            if(!walletRow&&(!header||raw.length()<3||n.rect.top<Math.round(screenHeight*.04f)))continue;
            int score=walletRow?walletGap:screenHeight+n.rect.top;
            if(score<bestScore){best=Rules.parsePoints(raw);bestScore=score;}
        }
        return best;
    }
    static boolean productLabel(String value,String name){
        String text=Rules.normalized(value),key=Rules.normalized(name);
        if(key.isEmpty())return false;
        if(text.equals(key))return true;
        int at=text.indexOf(key);
        if(at<0||MallCatalog.findByName(text)!=null)return false;
        int end=at+key.length();
        return (at==0||!Character.isDigit(text.charAt(at-1)))&&
                (end==text.length()||!Character.isDigit(text.charAt(end)));
    }

    private static boolean otherProduct(String text,String key){
        text=Rules.normalized(text);
        for(MallCatalog.Item item:MallCatalog.ITEMS){
            if(item.name.equals(key))continue;
            // A price may immediately follow a different product name in a merged WebView label.
            for(int at=text.indexOf(item.name);at>=0;at=text.indexOf(item.name,at+1)){
                if(at==0||!Character.isDigit(text.charAt(at-1)))return true;
            }
        }
        return false;
    }

    private int countRedeemActionNodes(Node container){
        int count=0;
        for(Node n:nodes){
            if(!n.visibleBox()||!inside(n,container))continue;
            String lbl=Rules.normalized(n.text.isEmpty()?n.desc:n.text);
            if(!Rules.isRedeemAction(lbl)&&!Rules.isRedeemUnavailable(lbl))continue;
            if(n.parent!=null&&lbl.equals(Rules.normalized(n.parent.text.isEmpty()?n.parent.desc:n.parent.text)))continue;
            count++;
        }
        return count;
    }

    MallCardMatch findMallCard(String itemName,int screenWidth,int screenHeight){
        MallCardMatch res=new MallCardMatch();
        String key=Rules.normalized(itemName);
        Node title=null;
        boolean exactTitle=false;
        long area=Long.MAX_VALUE;
        for(Node n:nodes){
            if(!n.onScreen(screenWidth,screenHeight))continue;
            String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
            boolean exact=t.equals(key)||d.equals(key);
            if(!productLabel(t,key)&&!productLabel(d,key))continue;
            if(otherProduct(t,key)||otherProduct(d,key))continue;
            long size=(long)n.rect.width()*n.rect.height();
            boolean img="android.widget.Image".equals(n.cls);
            boolean titleImg=title!=null&&"android.widget.Image".equals(title.cls);
            if(title==null||(exact&&!exactTitle)||(exact==exactTitle&&((!img&&titleImg)||(img==titleImg&&size<area)))){
                title=n;exactTitle=exact;area=size;
            }
        }
        if(title==null)return res;
        res.found=true;
        Node card=title;
        while(card.parent!=null&&card.parent.rect.height()<=screenHeight*.38f&&
                card.parent.rect.width()<=screenWidth*.96f&&!otherProduct(texts(card.parent),key)&&
                countRedeemActionNodes(card.parent)<=1)card=card.parent;
        int best=Integer.MAX_VALUE;
        for(Node n:nodes){
            if(n==title||!n.onScreen(screenWidth,screenHeight)||promotional(n)||
                    n.rect.top<screenHeight*.18f||n.rect.bottom>screenHeight*.90f)continue;
            String label=Rules.normalized(n.text.isEmpty()?n.desc:n.text);
            if(!Rules.isRedeemAction(label)&&!Rules.isRedeemUnavailable(label))continue;
            int dy=n.rect.centerY()-title.rect.centerY(),dx=Math.abs(n.rect.centerX()-title.rect.centerX());
            boolean same=inside(n,card);
            if(!same){
                boolean rightSameRow=n.rect.left>=title.rect.right-24
                        &&Math.abs(dy)<=Math.max(80,Math.round(screenHeight*.05f))
                        &&n.rect.left>screenWidth*.55f;
                if(!rightSameRow&&(dy<0||dy>screenHeight*.20f||dx>screenWidth*.22f))continue;
                boolean crossed=false;
                for(Node between:nodes){
                    if(!between.shown()||between==title)continue;
                    if(!otherProduct(between.text+" "+between.desc,key))continue;
                    if(rightSameRow){
                        if(Math.abs(between.rect.centerX()-n.rect.centerX())<screenWidth*.22f
                                &&between.rect.top>=n.rect.top-screenHeight*.18f&&between.rect.top<=n.rect.bottom){
                            crossed=true;break;
                        }
                    }else if(between.rect.top>=title.rect.top&&between.rect.top<=n.rect.top
                            &&Math.abs(between.rect.centerX()-n.rect.centerX())<screenWidth*.22f){
                        crossed=true;break;
                    }
                }
                if(crossed)continue;
            }
            int score=Math.abs(dy)+dx+(same?0:screenHeight);
            if(score<best||(score==best&&n.clickable)){
                best=score;res.actionText=label;res.actionNode=n;
            }
        }
        return res;
    }

    private boolean hasMallChrome(Node container){
        for(Node n:nodes){
            if(!n.visible||!inside(n,container))continue;
            String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
            if(Rules.isRedeemAction(t)||Rules.isRedeemAction(d)||t.contains("全部商品")||d.contains("全部商品"))return true;
        }
        return false;
    }

    private static boolean isIgnoredPricePrefix(String before){
        return before.endsWith("优惠")||before.endsWith("立减")||before.endsWith("减免")||
                before.endsWith("返还")||before.endsWith("立省")||before.endsWith("省")||
                before.endsWith("我的积分")||before.endsWith("当前积分")||before.endsWith("可用积分")||
                before.endsWith("积分余额")||before.endsWith("剩余积分")||before.endsWith("现有积分")||
                before.endsWith("余额")||before.endsWith("剩余")||
                before.endsWith("限兑换")||before.endsWith("限兑")||before.endsWith("每天限")||
                before.endsWith("每3天限")||before.endsWith("每7天限")||
                before.endsWith("每14天限")||before.endsWith("每30天限")||before.endsWith("已兑")||
                before.endsWith("剩")||before.endsWith("满")||before.endsWith("立减")||before.endsWith("减");
    }

    // WebView may split the price and title into sibling containers inside an HTML
    // confirmation drawer overlaying the mall list. Isolate the drawer subtree when
    // present; otherwise inspect the entire frame and reject mixed mall/drawer trees.
    boolean safeRedeem(Node confirm,MallCatalog.Item item,int balance){
        return "ok".equals(safeRedeemReason(confirm,item,balance));
    }

    String safeRedeemReason(Node confirm,MallCatalog.Item item,int balance){
        if(confirm==null)return "confirm_null";
        if(!confirm.shown()||!nodes.contains(confirm)||promotional(confirm))return "confirm_hidden";
        if(balance<item.cost)return "low_balance:"+balance+"<"+item.cost;
        Node scope=confirm;
        while(scope.parent!=null&&!hasMallChrome(scope.parent))scope=scope.parent;
        boolean scopedDrawer=scope!=confirm;
        List<Node> scopes=new ArrayList<>();
        scopes.add(scope);
        if(scopedDrawer){
            boolean hasTitle=false;
            for(Node n:nodes){
                if(!n.visible||!inside(n,scope))continue;
                if(productLabel(Rules.normalized(n.text),item.name)||productLabel(Rules.normalized(n.desc),item.name)){
                    hasTitle=true;break;
                }
            }
            if(!hasTitle&&scope.parent!=null){
                for(Node sib:scope.parent.children){
                    if(sib!=scope&&sib.visible&&!hasMallChrome(sib))scopes.add(sib);
                }
            }
        }
        boolean found=false,priced=false;
        StringBuilder labels=new StringBuilder();
        Node previous=null;
        String last="";
        for(Node n:nodes){
            // A disabled price or title is still visible evidence.
            if(!n.visible)continue;
            String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
            boolean action="立即兑换".equals(t)||"立即兑换".equals(d);
            if(action&&n!=confirm&&!inside(n,confirm)&&!inside(confirm,n))return "dup_confirm";
            if(scopedDrawer){
                boolean inScope=false;
                for(Node sc:scopes)if(inside(n,sc)){inScope=true;break;}
                if(!inScope)continue;
            }else if(confirm.parent==null?n.parent!=null:!inside(n,scope))return "outside_scope";
            if(n.windowId!=confirm.windowId||Rules.isRedeemAction(t)||Rules.isRedeemAction(d)||
                    t.contains("全部商品")||d.contains("全部商品")||
                    (!scopedDrawer&&(t.contains("我的积分")||d.contains("我的积分")))||
                    t.contains("积分不足")||d.contains("积分不足")||
                    t.contains("已达上限")||d.contains("已达上限")||
                    t.contains("已兑完")||d.contains("已兑完"))return "mixed_chrome";
            if(otherProduct(n.text,item.name)||otherProduct(n.desc,item.name))return "other_product";
            if(productLabel(t,item.name)||productLabel(d,item.name))found=true;
            // Keep a thousands separator attached across adjacent price fragments and reject ambiguous split digits.
            for(String part:new String[]{t,d.equals(t)?"":d}){
                if(part.isEmpty())continue;
                String s=part.replace('，',',');
                if(s.equals(","))return "split_comma";
                boolean tail=last.matches(".*\\d,$"),head=s.matches(",\\d.*");
                if(tail||head){
                    if(previous==null||previous==n||previous.parent!=n.parent||
                            (!sameRow(previous,n)&&previous.parent==null)||
                            !last.matches(".*\\d,?")||tail==head||
                            !s.matches(",?\\d{3}(?:\\D.*)?"))return "split_digits";
                }else{
                    if(previous!=null&&previous!=n&&previous.parent==n.parent&&
                            last.matches(".*\\d$")&&s.matches("\\d.*"))return "split_digits";
                    labels.append(' ');
                }
                labels.append(s);
                last=s;previous=n;
            }
        }
        if(!found)return "no_title";
        if(last.matches(".*\\d,$"))return "trailing_comma";
        String block=labels.toString().replace(",","");
        java.util.regex.Matcher prices=java.util.regex.Pattern.compile(
                "(\\d+(?:\\.\\d+)?)\\s*(万?)\\s*积分|(?:所需积分|消耗积分|兑换积分|积分价格|积分价|价格)\\s*[:：]?\\s*(\\d+(?:\\.\\d+)?)\\s*(万?)").matcher(block);
        while(prices.find()){
            if(prices.group(1)!=null){
                String before=block.substring(Math.max(0,prices.start()-10),prices.start()).replaceAll("[:：\\s]+$","");
                if(isIgnoredPricePrefix(before))continue;
            }
            int group=prices.group(1)==null?3:1;
            double cost;
            try{cost=Double.parseDouble(prices.group(group))*(prices.group(group+1).isEmpty()?1:10000);}
            catch(NumberFormatException overflow){return "price_overflow";}
            if(cost<=0||cost>item.cost||cost>balance)return "price_mismatch:"+Math.round(cost)+"/"+item.cost+"/"+balance;
            priced=true;
        }
        // Real 2.97.0 drawer renders "[star icon] 10000" or "1万" as a standalone token without the word "积分".
        if(!priced){
            java.util.regex.Matcher bare=java.util.regex.Pattern.compile(
                    "(?<![\\d.])(?:(\\d{3,6})(?![\\d.万])|(\\d+(?:\\.\\d+)?)万)").matcher(block);
            while(bare.find()){
                String before=block.substring(Math.max(0,bare.start()-12),bare.start()).replaceAll("[:：\\s]+$","");
                if(isIgnoredPricePrefix(before))continue;
                String after=block.substring(bare.end(),Math.min(block.length(),bare.end()+4));
                if(after.matches("^(?:天|小时|次|元|折|月|年|日|周|份|个|张|人|秒|分|%|万).*"))continue;
                String num=bare.group(1)!=null?bare.group(1):bare.group(2);
                double cost;
                try{cost=Double.parseDouble(num)*(bare.group(1)!=null?1:10000);}
                catch(NumberFormatException overflow){return "price_overflow";}
                if(cost<100||cost>item.cost||cost>balance)return "price_mismatch:"+Math.round(cost)+"/"+item.cost+"/"+balance;
                priced=true;
            }
        }
        return priced?"ok":"no_price";
    }
    Node authButton(String expectedNick){
        String nick=Rules.normalized(expectedNick);
        if(nick.isEmpty()||nick.contains("申请使用")||nick.contains("申请获得")||
                nick.matches("允许|同意|拒绝|取消|头像|昵称|头像和昵称|授权登录|授权登陆|返回|当前账号|微信登录|QQ登录|元宝|腾讯元宝")||
                !contains("元宝")||containsAny("切换账号","切换帐号","其他账号","其他帐号","选择账号","选择帐号")||
                !containsAny("申请使用","申请获得","授权登录","授权登陆","授权以下","申请访问"))return null;
        Node found=null;
        boolean identified=false;
        for(Node n:nodes){
            if(!n.visible)continue;
            // An unrecognised label may be another account in a picker. Defer to the user.
            for(String value:new String[]{n.text,n.desc}){
                String t=Rules.normalized(value);
                if(t.isEmpty())continue;
                if(t.contains("申请使用")||t.contains("申请获得")){
                    String request=t.replaceFirst("^.*?申请(?:使用|获得)","");
                    if(!request.isEmpty()&&!request.matches("头像|昵称|头像和昵称")&&
                            !request.replaceFirst("的(?:头像|昵称|头像和昵称)$","").equals(nick))return null;
                }
                if(t.equals(nick)||t.equals("当前账号："+nick)||t.equals("当前账号:"+nick)){
                    if(!n.visibleBox()||n.clickable||"android.widget.Button".equals(n.cls))return null;
                    identified=true;
                    continue;
                }
                if(t.contains("当前账号")||t.contains("当前帐号"))return null;
                if(!t.matches("(腾讯)?元宝(申请使用|申请获得|申请访问|授权登录|授权登陆|授权以下).*|"+
                        "(腾讯)?元宝|申请使用|申请获得|申请访问|授权以下|授权登录|授权登陆|同意|允许|取消|拒绝|返回|头像|微信登录|QQ登录"))return null;
            }
            if(!n.shown()||!n.clickable||promotional(n))continue;
            for(String label:new String[]{"同意","允许","授权登录"}){
                if(!label.equals(Rules.normalized(n.text))&&!label.equals(Rules.normalized(n.desc)))continue;
                if(found!=null&&found!=n)return null;
                found=n;
            }
        }
        return identified?found:null;
    }

    boolean loginPage(){
        boolean hasAuthBtn=either("微信登录")!=null||either("QQ登录")!=null||either("手机登录")!=null||either("扫码登录")!=null;
        return hasAuthBtn&&(contains("服务协议")||contains("隐私政策")||contains("登录后创建全新对话")||either("扫码登录")!=null||either("手机登录")!=null);
    }
    boolean settingsPage(){
        return has("设置")&&(contains("账号设置")||contains("退出登录")||contains("关于元宝"));
    }
    boolean accountSettingsPage(){
        return has("账号设置")&&(contains("绑定账号")||has("微信")||has("QQ"));
    }
    Node findSidebarAvatar(int screenHeight){
        int minTop=(int)(screenHeight*0.65f);
        for(Node n:nodes){
            if(!n.shown()||n.rect.top<minTop)continue;
            if(Rules.normalized(n.desc).equals("头像")&&n.rect.width()>=30&&n.rect.height()>=30)return n;
        }
        return null;
    }
    String findSidebarNickname(Node avatar){
        if(avatar==null)return "";
        Node best=null;
        int bestDist=Integer.MAX_VALUE;
        for(Node n:nodes){
            if(!n.shown()||n==avatar)continue;
            String t=n.text.trim();
            if(t.isEmpty()||t.length()>28||t.equals("设置")||t.equals("元宝"))continue;
            if(n.rect.left<avatar.rect.right-20)continue;
            int dy=Math.abs(n.rect.centerY()-avatar.rect.centerY());
            if(dy<avatar.rect.height()&&dy<bestDist){best=n;bestDist=dy;}
        }
        return best!=null?best.text.trim():"";
    }
    String homeGreetingNickname(){
        for(Node n:nodes){
            if(!n.shown())continue;
            String t=n.text.trim();
            if(t.startsWith("Hi，")||t.startsWith("Hi,")){
                String nick=t.substring(3).trim();
                if(!nick.isEmpty()&&nick.length()<=28)return nick;
            }
        }
        return "";
    }
    String detectProviderInAccountSettings(){
        for(Node n:nodes){
            if(!n.shown())continue;
            String t=n.text+" "+n.desc;
            if(t.contains("微信")&&t.contains("QQ"))return "";
        }
        boolean wx=providerBound("微信"),qq=providerBound("QQ");
        if(wx==qq)return "";
        return wx?Accounts.WX:Accounts.QQ;
    }
    private boolean providerBound(String provider){
        Node label=either(provider);
        if(label!=null){
            String right=rightRowValue(label);
            if(!right.isEmpty())return !right.contains("去绑定")&&!right.contains("未绑定");
            if(rowContainerBound(label,provider))return true;
        }
        // Fallback: scan any merged row node like "微信 见光" or "QQ 锖"
        for(Node n:nodes){
            if(!n.shown())continue;
            String t=Rules.normalized(n.text.equals(n.desc)?n.text:n.text+" "+n.desc);
            if(t.isEmpty()||t.contains("去绑定")||t.contains("未绑定")||t.contains("QQ音乐")||t.contains("QQ浏览器")||t.contains("授权"))continue;
            if(t.startsWith(provider)&&t.length()>provider.length()&&t.length()<30)return true;
        }
        return false;
    }
    private boolean rowContainerBound(Node label,String key){
        Node p=label.parent;
        for(int i=0;p!=null&&i<2;i++,p=p.parent){
            String row=Rules.normalized(texts(p));
            if(row.contains("手机号")||row.contains("AppleID"))break;
            if(row.contains(key)&&!row.contains("去绑定")&&!row.contains("未绑定")&&row.length()>key.length()){
                return true;
            }
        }
        return false;
    }
    private String rightRowValue(Node label){
        for(Node n:nodes){
            if(!n.shown()||n==label)continue;
            String t=n.text.trim().isEmpty()?n.desc.trim():n.text.trim();
            if(t.isEmpty())continue;
            if(n.rect.left>label.rect.right+12&&Math.abs(n.rect.centerY()-label.rect.centerY())<Math.max(48,label.rect.height()*2)){
                return t;
            }
        }
        return "";
    }
    Node composer(){
        Node editor=null;
        for(Node n:nodes){
            if(!n.shown() || !"android.widget.EditText".equals(n.cls))continue;
            if(editor!=null || n.password)return null;
            editor=n;
        }
        return editor;
    }
    /** 页面存在多个输入框（如首页搜索框）时，取最底部的文字输入框作为发送框兜底。 */
    private Node bottomEditor(){
        Node best=null;
        for(Node n:nodes){
            if(!n.shown()||!"android.widget.EditText".equals(n.cls)||n.password)continue;
            if(best==null||n.rect.bottom>best.rect.bottom)best=n;
        }
        return best;
    }
    // Never treat selectable answer text as a message field, even if it advertises SET_TEXT.
    Node inputEditor(){
        Node focused=null;
        for(Node n:nodes){
            if(!n.shown()||!n.focused||!"android.widget.EditText".equals(n.cls))continue;
            if(n.password||focused!=null)return null;
            focused=n;
        }
        if(focused!=null)return focused;
        Node editor=composer();
        return editor!=null?editor:(chatReady()?bottomEditor():null);
    }
    boolean inputMatches(String value){
        Node n=inputEditor();
        String key=Rules.normalized(value);
        if(n==null||key.isEmpty())return false;
        if(Rules.normalized(n.text).equals(key))return true;
        if(!n.text.isEmpty()&&!n.hint)return false;
        if(Rules.normalized(n.desc).equals(key))return true;
        for(Node c:n.children)if(c.shown()&&Rules.normalized(c.text).equals(key))return true;
        return false;
    }
    boolean hasEditorText(String value){
        String key=Rules.normalized(value);
        if(key.isEmpty())return false;
        for(Node n:nodes){
            if(!n.shown()||!"android.widget.EditText".equals(n.cls)||n.password)continue;
            if(Rules.normalized(n.text).contains(key))return true;
            if(Rules.normalized(texts(n)).contains(key))return true;
        }
        return false;
    }
    boolean effectSelected(String effect){
        return either("变为"+effect)!=null||hasEditorText(effect);
    }
    // Scoped to the IP character editor. Never select an arbitrary style or gallery item.
    static final class PhotoPlan {
        static final String[] EFFECTS={"胶片柔光","柔光特效","清透阳光"};
        static final String[] TABS={"精选","精选推荐","推荐","热门","特效","全部"};
        static final String[] PROMPTS={
            "请给这张图片增加柔和的自然光，保持主体和构图不变。",
            "请轻微提升这张图片的亮度和清晰度，保持主体和构图不变。",
            "请将这张图片的色调调得稍暖，保持主体和构图不变。"};
        final int start,w,h;
        final Set<String> visited=new HashSet<>();
        boolean scrolled;
        int tabSwipes;
        String effect;
        int swipeY;
        PhotoPlan(int done,int width,int height){
            start=done%EFFECTS.length;w=width;h=height;
        }
        String prompt(){return PROMPTS[start];}
        boolean hasCharacter(Ui page){
            for(Node n:page.nodes){
                if(!n.onScreen(w,h)||n.password)continue;
                if(Rules.normalized(n.text).equals("小番茄")||Rules.normalized(n.desc).equals("小番茄"))return true;
            }
            return false;
        }
        Node field(Ui page){
            if(page==null)return null;
            Node ed=page.inputEditor();
            if(ed!=null)return ed;
            Node best=null;
            for(Node n:page.nodes){
                if(!n.shown()||!"android.widget.EditText".equals(n.cls)||n.password)continue;
                if(n.rect.bottom<h/3)continue;
                if(best==null||n.rect.bottom>best.rect.bottom)best=n;
            }
            return best;
        }
        boolean hasChatChrome(Ui page){
            return page.has("发消息或按住说话...")||page.has("切换成语音输入")||page.has("切换语音")
                    ||page.has("新建对话")||page.has("拍题答疑");
        }
        boolean hasTabOrEffect(Ui page){
            for(String key:EFFECTS)if(page.has(key))return true;
            for(String key:TABS)if(page.has(key))return true;
            return false;
        }
        String sheetBlockReason(Ui page){
            if(page==null)return "page_null";
            for(String b:new String[]{"本地相册","确认支付","开通会员","立即购买","确认购买"}){
                if(page.has(b))return "has:"+b;
            }
            if(page.generating())return "generating";
            boolean overlayPhotoSheet=hasTitle(page)&&hasCharacter(page)&&!hasChatChrome(page)
                    &&(hasTabOrEffect(page)||(field(page)!=null&&!page.has("IP角色")));
            if(page.has("抽屉页入口")&&!overlayPhotoSheet)return "has:抽屉页入口";
            if(hasTitle(page))return "ok:title";
            if(page.has("IP角色"))return "has:IP角色";
            if(field(page)==null)return "editor_null";
            if(!hasCharacter(page))return "no_char";
            if(hasTabOrEffect(page))return "ok:tab_or_effect";
            return "no_tab_or_effect";
        }
        boolean hasTitle(Ui page){
            for(Node n:page.nodes){
                if(!n.visible||n.rect.width()<=0||n.rect.height()<=0)continue;
                String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
                for(String raw:new String[]{"智能P图","AI修图","智能修图"}){
                    String k=Rules.normalized(raw);
                    if(t.equalsIgnoreCase(k)||d.equalsIgnoreCase(k))return true;
                }
            }
            return false;
        }
        boolean sheet(Ui page){
            return sheetBlockReason(page).startsWith("ok:");
        }
        static String label(Node n){
            return Rules.normalized(n.text.isEmpty()?n.desc:n.text);
        }
        static boolean paid(Node n){
            for(int level=0;n!=null&&level<3;level++,n=n.parent){
                if(level>0&&n.children.size()>5)break;
                if(texts(n).matches("(?is).*(VIP|会员|收费|付费|购买|积分|解锁|订阅|¥|￥).*"))return true;
            }
            return false;
        }
        // Re-evaluate the live sheet after every tap. A tab is not evidence of a selected style.
        Node next(Ui page){
            swipeY=0;effect=null;
            if(!sheet(page))return null;
            Node editor=field(page);
            int bottom=editor==null?h:editor.rect.top;
            for(int i=0;i<EFFECTS.length;i++){
                String key=EFFECTS[(start+i)%EFFECTS.length];
                for(Node n:page.nodes){
                    if(!n.visible||!n.enabled||n.rect.top<0||n.rect.bottom>bottom||n.rect.width()<=0||n.rect.height()<=0)continue;
                    if(!Rules.normalized(n.text).equals(key)&&!Rules.normalized(n.desc).equals(key))continue;
                    if(paid(n))continue;
                    if(n.onScreen(w,h)){effect=key;return n;}
                    if(n.rect.left>w*.55f&&n.rect.left<w&&n.rect.centerY()<h)swipeY=n.rect.centerY();
                }
            }
            if(swipeY>0&&!scrolled)return null;
            for(String key:TABS){
                if(visited.contains(key))continue;
                for(Node n:page.nodes){
                    if(!n.onScreen(w,h)||n.rect.bottom>bottom||n.rect.width()>w*.65f)continue;
                    String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
                    if(t.startsWith(key)&&t.endsWith("已选中")||d.startsWith(key)&&d.endsWith("已选中")){
                        visited.add(key);break;
                    }
                    if(!t.equals(key)&&!d.equals(key))continue;
                    if(paid(n))continue;
                    visited.add(key);
                    return n;
                }
            }
            return null;
        }
        int tabBarY(Ui page){
            if(!sheet(page))return 0;
            Node editor=field(page);
            if(editor==null)return 0;
            int minTop=Math.max(0,editor.rect.top-Math.round(h*0.16f));
            int maxBot=editor.rect.top+Math.round(h*0.02f);
            for(Node n:page.nodes){
                if(!n.visible||!n.scrollable)continue;
                if(n.rect.top<minTop||n.rect.bottom>maxBot)continue;
                if(n.rect.width()<w*0.6f||n.rect.height()<36||n.rect.height()>Math.round(h*0.14f))continue;
                return n.rect.centerY();
            }
            for(Node n:page.nodes){
                if(!n.visible||n.rect.top<minTop||n.rect.bottom>maxBot||n.rect.width()<=0||n.rect.height()<=0)continue;
                String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
                for(String key:new String[]{"实用工具","模型","发型改造","美妆美颜","一键换装"}){
                    if(t.equals(key)||d.equals(key))return n.rect.centerY();
                }
            }
            return 0;
        }
        String photoText(String value){
            return Rules.normalized(value).replace("\ufffc","");
        }
        boolean promptMatches(Ui page){
            Node editor=field(page);
            if(editor==null)return false;
            String text=photoText(editor.text);
            if(text.equals(prompt()))return true;
            if(!text.isEmpty()&&!text.equals("小番茄")&&!editor.hint)return false;
            if(photoText(editor.desc).equals(prompt()))return true;
            for(Node child:editor.children){
                if(child.shown()&&!child.hint&&photoText(child.text).equals(prompt()))return true;
            }
            return false;
        }
        boolean canWrite(Ui page){
            if(!sheet(page)||!hasCharacter(page))return false;
            Node editor=field(page);
            if(editor==null||!editor.onScreen(w,h))return false;
            String text=photoText(editor.text);
            if(!text.isEmpty()&&!editor.hint&&!text.equals("小番茄")&&!text.equals(prompt()))return false;
            if(editor.hint&&!text.isEmpty()&&!text.startsWith("请输入")&&!text.startsWith("描述")&&!text.equals("小番茄")&&!text.equals(prompt()))return false;
            for(Node child:editor.children){
                String part=photoText(child.text);
                if(child.shown()&&!child.hint&&!part.isEmpty()&&!part.equals("小番茄")&&!part.equals(prompt()))return false;
            }
            return !page.contains("变为");
        }
        boolean ready(Ui page){
            if(!sheet(page)||field(page)==null)return false;
            return effect!=null?page.effectSelected(effect):
                canWrite(page)&&promptMatches(page);
        }
        Node sendButton(Ui page,float density){
            Node editor=field(page);
            if(editor==null)return null;
            Rect r=editor.rect;
            int tol=Math.round(16*density);
            Node best=null;
            int bestRank=0,bestGap=Integer.MAX_VALUE;
            for(Node n:page.nodes){
                if(!n.onScreen(w,h)||n==editor||n.rect.width()>=w*.35f||n.rect.left<r.right-tol)continue;
                // A clipped category above the editor can be farther right than the arrow.
                // Keep horizontal padding tolerance, but require real vertical alignment.
                int overlap=Math.min(r.bottom,n.rect.bottom)-Math.max(r.top,n.rect.top);
                if(overlap*2<Math.min(r.height(),n.rect.height()))continue;
                String name=Rules.normalized(texts(n));
                boolean labeled=name.equals("发送")||name.equals("发送消息")||name.equals("生成")||name.equals("发送指令");
                boolean button="android.widget.Button".equals(n.cls);
                if(!labeled&&(!name.isEmpty()||(!button&&!n.clickable)))continue;
                int rank=labeled?3:button?2:1;
                int gap=Math.abs(n.rect.left-r.right);
                if(rank>bestRank||(rank==bestRank&&gap<bestGap)){
                    best=n;bestRank=rank;bestGap=gap;
                }
            }
            return best;
        }
        String diagnostic(Ui page){
            if(page==null)return "无窗口";
            int edCount=0;
            for(Node n:page.nodes)if(n.visible&&"android.widget.EditText".equals(n.cls))edCount++;
            StringBuilder s=new StringBuilder("修图页="+sheet(page)+"("+sheetBlockReason(page)+"), 角色="+hasCharacter(page)+", ed="+edCount+", 已查="+visited);
            int count=0;
            for(int i=page.nodes.size()-1;i>=0&&count<16;i--){
                Node n=page.nodes.get(i);
                if(!n.visible||n.rect.bottom<h/3||n.password)continue;
                String t=label(n);
                boolean known=Arrays.asList(TABS).contains(t)||Arrays.asList(EFFECTS).contains(t);
                if(!known&&!n.clickable&&!"android.widget.EditText".equals(n.cls))continue;
                s.append(" / ").append(n.cls.substring(n.cls.lastIndexOf('.')+1))
                    .append(n.text.isEmpty()?":desc=":":text=").append(known?t:(t.isEmpty()?"空":"其他"))
                    .append(n.rect.toShortString());
                count++;
            }
            return s.toString();
        }
    }

    Node findChatSendButton(int screenWidth,int screenHeight){
        Node editor=inputEditor();
        Node labeled=null;
        int bestGap=Integer.MAX_VALUE;
        int belowLimit=Math.max(240,Math.round(screenHeight*0.18f));
        for(Node n:nodes){
            if(n==editor||!n.onScreen(screenWidth,screenHeight)||promotional(n))continue;
            String t=Rules.normalized(n.text),d=Rules.normalized(n.desc);
            boolean exact=t.equals("发送消息")||t.equals("发送")||d.equals("发送消息")||d.equals("发送");
            if(!exact&&(!n.clickable||!(t+d).contains("发送")||(t+d).contains("已发送")||(t+d).contains("重新发送")))continue;
            if(editor==null){
                if(exact&&n.clickable)return n;
                continue;
            }
            if(n.rect.bottom<=editor.rect.top||n.rect.top>editor.rect.bottom+belowLimit||
                    n.rect.centerX()<=editor.rect.centerX())continue;
            int vGap=Math.max(0,n.rect.top-editor.rect.bottom);
            int gap=Math.abs(n.rect.left-editor.rect.right)+vGap*2+(exact?0:screenWidth)+(n.clickable?0:100);
            if(gap<bestGap){labeled=n;bestGap=gap;}
        }
        if(labeled!=null||editor==null||screenWidth<=0)return labeled;
        int tol=Math.max(24,Math.round(screenWidth*0.03f));
        int maxW=Math.round(screenWidth*0.35f);
        int maxH=Math.max(200,Math.round(screenHeight*0.18f));
        Node best=null;
        for(Node n:nodes){
            if(!n.shown()||!n.clickable||n==editor)continue;
            if(n.rect.width()>=maxW||n.rect.height()>=maxH)continue;
            if(n.rect.left<editor.rect.right-tol||n.rect.top>=editor.rect.bottom+tol||n.rect.bottom<=editor.rect.top-tol)continue;
            String combined=Rules.normalized(n.text+" "+n.desc);
            if(!combined.isEmpty())continue;
            if(best==null||n.rect.right>best.rect.right)best=n;
        }
        return best;
    }

    // Per-account, in-memory only. Never put draft text in diagnostic messages.
    static class LearningDrafts {
        final Set<String> seen=new HashSet<>();
        boolean observed;
        void remember(Ui page){
            Node editor=page.composer();
            if(editor==null)return;
            observed=true;
            if(!editor.hint)seen.add(Rules.normalized(editor.text));
        }
    }

    // One opportunity to submit per card. Automatic generation permanently disarms it.
    static class LearningTurn {
        final LearningDrafts drafts;
        final String card;
        String candidate;
        boolean closed;
        LearningTurn(LearningDrafts drafts,Node pick){
            this.drafts=drafts;
            card=Rules.normalized(pick.text+" "+pick.desc);
        }
        private boolean leftWelfare;
        boolean awaitingExit(boolean welfare,long elapsedMs){
            if(!welfare)leftWelfare=true;
            return !closed && !leftWelfare && elapsedMs<3500;
        }
        Node observe(Ui page){
            if(closed)return null;
            if(page==null || page.generating() || page.loginPage() || page.drawerOpen() || page.welfare()){
                closed=true;
                return null;
            }
            Node editor=page.composer();
            if(editor==null || editor.hint || editor.text.trim().isEmpty()){
                if(candidate!=null)closed=true;
                return null;
            }
            String key=Rules.normalized(editor.text);
            if(drafts.seen.contains(key) || (candidate!=null && !candidate.equals(editor.text))){
                closed=true;
                return null;
            }
            if(!drafts.observed && (key.length()<6 || !card.contains(key)))return null;
            if(candidate==null){
                candidate=editor.text;
                return null;
            }
            Node send=null;
            for(Node n:page.nodes){
                if(!n.shown() || !n.clickable || !("发送消息".equals(n.desc) || "发送消息".equals(n.text) || "发送".equals(n.desc) || "发送".equals(n.text)))continue;
                if(n.rect.centerX()<=editor.rect.centerX() || n.rect.top>=editor.rect.bottom || n.rect.bottom<=editor.rect.top)continue;
                if(send!=null)return null;
                send=n;
            }
            if(send!=null){
                closed=true;
                drafts.seen.add(key);
            }
            return send;
        }
    }
    boolean generating(){
        for(Node n:nodes)if(n.shown()&&(n.desc.contains("中断模型回复")||n.desc.contains("停止生成")||n.desc.contains("停止回答")))return true;
        return false;
    }
    static Boolean nativeClick(AccessibilityNodeInfo info,Node target,boolean closing){
        Rect r=new Rect();info.getBoundsInScreen(r);
        if(info.getWindowId()==target.windowId&&r.equals(target.rect)&&value(info.getClassName()).equals(target.cls)&&value(info.getText()).equals(target.text)&&value(info.getContentDescription()).equals(target.desc)){
            AccessibilityNodeInfo p=AccessibilityNodeInfo.obtain(info);
            try{for(int level=0;p!=null&&level<(closing?3:6);level++){
                if(closing&&level>0){
                    Rect parent=new Rect();p.getBoundsInScreen(parent);
                    if((long)parent.width()*parent.height()>24L*r.width()*r.height()||
                            parent.height()>Math.max(240,r.height()*5)||
                            parent.width()>Math.max(960,r.width()*10))return false;
                    if(!value(p.getText()).isEmpty()&&!value(p.getText()).equals(target.text))return false;
                    if(!value(p.getContentDescription()).isEmpty()&&!value(p.getContentDescription()).equals(target.desc))return false;
                }
                if(p.isVisibleToUser()&&p.isEnabled()&&p.isClickable())return p.performAction(AccessibilityNodeInfo.ACTION_CLICK);
                AccessibilityNodeInfo next=p.getParent();p.recycle();p=next;
            }}finally{if(p!=null)p.recycle();}
            return false;
        }
        for(int i=0;i<info.getChildCount();i++){AccessibilityNodeInfo c=info.getChild(i);if(c!=null){Boolean result;try{result=nativeClick(c,target,closing);}finally{c.recycle();}if(result!=null)return result;}}
        return null;
    }
}
