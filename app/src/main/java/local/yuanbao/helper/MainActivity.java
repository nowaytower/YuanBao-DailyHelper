package local.yuanbao.helper;

import android.Manifest;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
    private static final int INK=0xFF102E36, SUB=0xFF3A5E68;
    private static final int CARD_NONE=-1, CARD_YUANBAO=0, CARD_REDEEM=1, CARD_LOG=2, CARD_SCHEDULE=3, CARD_SYSTEM=4;
    private static final int TAB_HOME=0, TAB_MINE=1;

    private Typeface cnFont,cnBoldFont,numFont;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Dialog reportDialog,bindDialog;
    private int activeCard=CARD_NONE;
    private int activeTab=TAB_HOME;
    private int topInset=0,bottomInset=0;

    // Bottom navigation dock
    private LinearLayout bottomNavWrap;
    private TextView navHomeTv,navMineTv;
    private AeroUi.GlassDrawable navHomeBg,navMineBg;

    // Tab 0: Deck (home floating 5-card maglev stack)
    private ScrollView deckScroll;
    private LinearLayout deckBody;
    private TextView greetingTv,dateTv,activeAcctBadge;
    private AeroUi.LedStatusPill statusPill;
    private final View[] deckCards=new View[5];

    // Deck Card 0: Yuanbao Hero
    private AeroUi.AeroGaugeView deckGauge;
    private AeroUi.SkillDotsView deckDots;
    private AeroUi.GelButton deckRunBtn;
    private TextView deckHeroSub;

    // Deck Card 1: Points Redeem
    private TextView deckRedeemSub,deckPointsBadge;
    private AeroUi.MechanicalSwitch deckRedeemSwitch;

    // Deck Card 2: Run Logs
    private TextView deckLogPreview;

    // Deck Card 3: Daily Schedule
    private TextView deckClockTv,deckSchedSub;
    private AeroUi.MechanicalSwitch deckAutoSwitch;

    // Deck Card 4: System & Permissions
    private TextView deckSysSub,deckSysBadge;

    // Tab 1: Mine (local 0 -> 1 -> 2 account slots console)
    private ScrollView mineScroll;
    private LinearLayout mineBody,mineCardsHost;
    private String lastMineSignature="";

    // Scheme-A Expanded Overlay views
    private FrameLayout detailOverlay;
    private LinearLayout detailSheet,detailContentHost;
    private TextView detailTitleTv,detailBadgeTv;

    // Expanded Card 0 (Yuanbao) live references
    private AeroUi.AeroGaugeView detailGauge;
    private AeroUi.GelButton detailRunBtn,detailCheckBtn;
    private final AeroUi.CheckBadge[] badges=new AeroUi.CheckBadge[Rules.IDS.length];
    private final AeroUi.GlassDrawable[] cardBgs=new AeroUi.GlassDrawable[Rules.IDS.length];
    private final TextView[] taskStatus=new TextView[Rules.IDS.length];
    private final AeroUi.SkillProgressBar[] taskBars=new AeroUi.SkillProgressBar[Rules.IDS.length];
    private AeroUi.ChevronView templateChevron;

    // Expanded Card 1 (System) live references
    private TextView detailClockTv,detailClockHint,detailAccSub,detailBatSub,detailOverlaySub;
    private AeroUi.MechanicalSwitch detailAutoSwitch;

    // Expanded Card 2 (Redeem) live references
    private AeroUi.MechanicalSwitch detailRedeemSwitch;
    private TextView detailRedeemSummaryTv;
    private LinearLayout mallListCol;
    private String mallQuery="";

    // Expanded Card 3 (Logs) live references
    private TextView detailLogTv;
    private ScrollView detailLogScroll;

    private Dialog faqDialog;
    private final Runnable refresh=new Runnable(){@Override public void run(){update();handler.postDelayed(this,1000);}};

    private int dp(float v){return AeroUi.dpi(this,v);}

    private TextView tv(String text,float sp,int color,Typeface tf,boolean bold){
        TextView t=new TextView(this);
        t.setText(text);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP,sp);
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setTypeface(bold&&tf==cnFont?cnBoldFont:tf);
        return t;
    }

    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        cnFont=AeroUi.loadFont(this,"fonts/noto_sans_sc.ttf",500,Typeface.SANS_SERIF);
        cnBoldFont=AeroUi.loadFont(this,"fonts/noto_sans_sc.ttf",700,Typeface.DEFAULT_BOLD);
        numFont=cnBoldFont;

        FrameLayout root=new FrameLayout(this);
        root.setBackground(new AeroUi.BackdropDrawable());

        // Tab 0: Home Floating 4-Card Deck
        deckScroll=new ScrollView(this);
        deckScroll.setFillViewport(true);
        deckScroll.setVerticalScrollBarEnabled(false);
        deckScroll.setClipToPadding(false);

        deckBody=new LinearLayout(this);
        deckBody.setOrientation(LinearLayout.VERTICAL);
        deckBody.setPadding(dp(18),dp(18),dp(18),dp(96));
        deckScroll.addView(deckBody);
        root.addView(deckScroll,new FrameLayout.LayoutParams(-1,-1));

        int cardGap=getResources().getConfiguration().screenHeightDp<700?12:18;
        buildDeckHeader();
        addGap(deckBody,cardGap);
        deckCards[CARD_YUANBAO]=buildHeroDeckCard();
        deckBody.addView(deckCards[CARD_YUANBAO],new LinearLayout.LayoutParams(-1,-2));
        addGap(deckBody,cardGap);

        deckCards[CARD_REDEEM]=buildRedeemDeckCard();
        deckBody.addView(deckCards[CARD_REDEEM],new LinearLayout.LayoutParams(-1,-2));
        addGap(deckBody,cardGap);

        deckCards[CARD_LOG]=buildLogDeckCard();
        deckBody.addView(deckCards[CARD_LOG],new LinearLayout.LayoutParams(-1,-2));
        addGap(deckBody,cardGap);

        deckCards[CARD_SCHEDULE]=buildScheduleDeckCard();
        deckBody.addView(deckCards[CARD_SCHEDULE],new LinearLayout.LayoutParams(-1,-2));
        addGap(deckBody,cardGap);

        deckCards[CARD_SYSTEM]=buildSystemDeckCard();
        deckBody.addView(deckCards[CARD_SYSTEM],new LinearLayout.LayoutParams(-1,-2));

        deckScroll.getViewTreeObserver().addOnScrollChangedListener(this::applyDeckDepth);
        deckScroll.post(this::applyDeckDepth);

        // Tab 1: Mine (Accounts Console)
        buildMineTab();
        root.addView(mineScroll,new FrameLayout.LayoutParams(-1,-1));

        // Floating Bottom Navigation Dock (Home / Mine)
        buildBottomNav();
        FrameLayout.LayoutParams navLp=new FrameLayout.LayoutParams(-1,-2);
        navLp.gravity=Gravity.BOTTOM;
        root.addView(bottomNavWrap,navLp);

        // Layer 2: Scheme-A In-Place Spring Expansion Overlay
        buildDetailOverlay();
        root.addView(detailOverlay,new FrameLayout.LayoutParams(-1,-1));

        setContentView(root);

        root.setOnApplyWindowInsetsListener((v,insets)->{
            topInset=insets.getSystemWindowInsetTop();
            bottomInset=insets.getSystemWindowInsetBottom();
            deckBody.setPadding(dp(18),dp(12)+topInset,dp(18),dp(106)+bottomInset);
            mineBody.setPadding(dp(18),dp(12)+topInset,dp(18),dp(106)+bottomInset);
            bottomNavWrap.setPadding(dp(26),dp(6),dp(26),dp(12)+bottomInset);
            detailOverlay.setPadding(dp(12),dp(10)+topInset,dp(12),dp(10)+bottomInset);
            return insets;
        });

        if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},20);
        }
        State.channel(this);
        Schedule.set(this);
        switchTab(TAB_HOME);
        update();
        if(getIntent().getBooleanExtra("show_result",false))handler.post(this::showReport);
        handler.postDelayed(this::maybeShowAutoFaq,450);
        handler.postDelayed(()->checkForUpdates(true),1500);
    }

    // ==================== Floating Bottom Bar ====================

    private void buildBottomNav(){
        bottomNavWrap=new LinearLayout(this);
        bottomNavWrap.setOrientation(LinearLayout.HORIZONTAL);
        bottomNavWrap.setGravity(Gravity.CENTER);
        bottomNavWrap.setPadding(dp(26),dp(6),dp(26),dp(14));

        LinearLayout pill=new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(dp(6),dp(5),dp(6),dp(5));
        pill.setBackground(new AeroUi.GlassDrawable(dp(26),false).setDense(true));

        navHomeTv=tv("主页",14.5f,INK,cnFont,true);
        navHomeTv.setGravity(Gravity.CENTER);
        navHomeTv.setPadding(dp(22),dp(9),dp(22),dp(9));
        navHomeBg=new AeroUi.GlassDrawable(dp(20),true);
        navHomeTv.setBackground(navHomeBg);
        navHomeTv.setOnClickListener(v->switchTab(TAB_HOME));
        pill.addView(navHomeTv,new LinearLayout.LayoutParams(0,-2,1));

        pill.addView(hSpace(6));

        navMineTv=tv("我的",14.5f,SUB,cnFont,true);
        navMineTv.setGravity(Gravity.CENTER);
        navMineTv.setPadding(dp(22),dp(9),dp(22),dp(9));
        navMineBg=new AeroUi.GlassDrawable(dp(20),true);
        navMineTv.setOnClickListener(v->switchTab(TAB_MINE));
        pill.addView(navMineTv,new LinearLayout.LayoutParams(0,-2,1));

        bottomNavWrap.addView(pill,new LinearLayout.LayoutParams(0,-2,1));
        bottomNavWrap.addView(hSpace(10));

        // 3rd floating glass bubble: FAQ (?)
        TextView faqBubble=tv("?",19f,INK,numFont,true);
        faqBubble.setGravity(Gravity.CENTER);
        faqBubble.setBackground(new AeroUi.GlassDrawable(dp(24),false).setDense(true));
        faqBubble.setContentDescription("常见问题");
        faqBubble.setOnClickListener(v->showFaqDialog(false));
        bottomNavWrap.addView(faqBubble,new LinearLayout.LayoutParams(dp(48),dp(48)));
    }

    private void switchTab(int tab){
        activeTab=tab;
        deckScroll.setVisibility(tab==TAB_HOME?View.VISIBLE:View.GONE);
        mineScroll.setVisibility(tab==TAB_MINE?View.VISIBLE:View.GONE);

        navHomeTv.setBackground(tab==TAB_HOME?navHomeBg:null);
        navHomeTv.setTextColor(tab==TAB_HOME?INK:SUB);
        navMineTv.setBackground(tab==TAB_MINE?navMineBg:null);
        navMineTv.setTextColor(tab==TAB_MINE?INK:SUB);
        if(tab==TAB_MINE)refreshMineCards(true);
    }

    // ==================== Tab 0: Home Floating 4-Card Deck ====================

    private void buildDeckHeader(){
        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout greetCol=new LinearLayout(this);
        greetCol.setOrientation(LinearLayout.VERTICAL);
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        greetingTv=tv(MallCatalog.greetingForHour(hour),27f,INK,cnFont,true);
        greetCol.addView(greetingTv);

        LinearLayout subRow=new LinearLayout(this);
        subRow.setOrientation(LinearLayout.HORIZONTAL);
        subRow.setGravity(Gravity.CENTER_VERTICAL);
        subRow.setPadding(dp(2),dp(4),0,0);
        String todayStr=new SimpleDateFormat("M月d日",Locale.CHINA).format(new Date());
        dateTv=tv(todayStr,13.5f,SUB,numFont,false);
        subRow.addView(dateTv);
        subRow.addView(hSpace(8));

        activeAcctBadge=tv("",11f,0xFF0E6458,cnFont,true);
        activeAcctBadge.setPadding(dp(8),dp(2),dp(8),dp(2));
        activeAcctBadge.setBackground(new AeroUi.GlassDrawable(dp(9),true));
        activeAcctBadge.setVisibility(View.GONE);
        subRow.addView(activeAcctBadge);

        greetCol.addView(subRow);
        header.addView(greetCol,new LinearLayout.LayoutParams(0,-2,1));

        statusPill=new AeroUi.LedStatusPill(this,cnFont);
        statusPill.setOnClickListener(v->showHealthDialog());
        header.addView(statusPill,new LinearLayout.LayoutParams(dp(96),dp(36)));
        deckBody.addView(header,new LinearLayout.LayoutParams(-1,-2));
    }

    private View buildHeroDeckCard(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16),dp(16),dp(16),dp(16));
        card.setBackground(new AeroUi.GlassDrawable(dp(24),false));

        LinearLayout mainRow=new LinearLayout(this);
        mainRow.setOrientation(LinearLayout.HORIZONTAL);
        mainRow.setGravity(Gravity.CENTER_VERTICAL);

        deckGauge=new AeroUi.AeroGaugeView(this,cnFont,numFont);
        mainRow.addView(deckGauge,new LinearLayout.LayoutParams(dp(128),dp(128)));

        LinearLayout right=new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(14),0,0,0);

        right.addView(tv("元宝助手",20f,INK,cnFont,true));
        addGap(right,6);

        deckDots=new AeroUi.SkillDotsView(this);
        right.addView(deckDots,new LinearLayout.LayoutParams(-1,dp(16)));
        addGap(right,6);

        deckHeroSub=tv("今日任务待核验",12.5f,SUB,cnFont,false);
        right.addView(deckHeroSub);
        addGap(right,12);

        deckRunBtn=new AeroUi.GelButton(this,"运行",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(15.5f);
        deckRunBtn.setOnClickListener(v->{
            if(TaskService.current!=null&&TaskService.current.running)TaskService.current.stopTasks();
            else handleRunAction();
        });
        right.addView(deckRunBtn,new LinearLayout.LayoutParams(-1,dp(44)));

        mainRow.addView(right,new LinearLayout.LayoutParams(0,-2,1));
        card.addView(mainRow,new LinearLayout.LayoutParams(-1,-2));

        card.setOnClickListener(v->expandCard(CARD_YUANBAO,card));
        return card;
    }

    private View buildScheduleDeckCard(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18),dp(20),dp(16),dp(20));
        card.setBackground(new AeroUi.GlassDrawable(dp(22),false));

        LinearLayout left=new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(tv("定时任务",17.5f,INK,cnFont,true));
        addGap(left,5);
        deckSchedSub=tv("默认关闭 · 手动运行",12.5f,SUB,cnFont,false);
        left.addView(deckSchedSub);
        card.addView(left,new LinearLayout.LayoutParams(0,-2,1));

        deckClockTv=tv("09:00",19f,INK,numFont,true);
        deckClockTv.setGravity(Gravity.CENTER);
        deckClockTv.setPadding(dp(14),dp(5),dp(14),dp(5));
        deckClockTv.setBackground(new AeroUi.GlassDrawable(dp(11),true));
        deckClockTv.setOnClickListener(v->openTimePicker());
        card.addView(deckClockTv,new LinearLayout.LayoutParams(-2,-2));
        card.addView(hSpace(12));

        boolean autoOn=State.prefs(this).getBoolean("auto",false);
        deckAutoSwitch=new AeroUi.MechanicalSwitch(this,autoOn);
        deckAutoSwitch.setOnToggle(on->{
            State.prefs(this).edit().putBoolean("auto",on).remove("pending").apply();
            Schedule.set(this);update();
        });
        card.addView(deckAutoSwitch,new LinearLayout.LayoutParams(dp(60),dp(32)));

        card.setOnClickListener(v->expandCard(CARD_SCHEDULE,card));
        return card;
    }

    private View buildSystemDeckCard(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18),dp(20),dp(16),dp(20));
        card.setBackground(new AeroUi.GlassDrawable(dp(22),false));

        LinearLayout left=new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.addView(tv("系统权限",17.5f,INK,cnFont,true));
        addGap(left,5);
        deckSysSub=tv("无障碍 / 省电白名单 / 悬浮窗与更新",12.5f,SUB,cnFont,false);
        left.addView(deckSysSub);
        card.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        card.addView(hSpace(10));

        deckSysBadge=tv("v"+Updater.currentVersion(this),11.5f,SUB,numFont,true);
        deckSysBadge.setPadding(dp(10),dp(4),dp(10),dp(4));
        deckSysBadge.setBackground(new AeroUi.GlassDrawable(dp(10),true));
        card.addView(deckSysBadge);

        card.setOnClickListener(v->expandCard(CARD_SYSTEM,card));
        return card;
    }

    private View buildRedeemDeckCard(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(18),dp(20),dp(16),dp(20));
        card.setBackground(new AeroUi.GlassDrawable(dp(22),false));

        LinearLayout left=new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titleRow=new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(tv("积分兑换",17.5f,INK,cnFont,true));
        titleRow.addView(hSpace(8));
        deckPointsBadge=tv("",11f,0xFF0E6856,numFont,true);
        deckPointsBadge.setPadding(dp(8),dp(2.5f),dp(8),dp(2.5f));
        deckPointsBadge.setBackground(new AeroUi.GlassDrawable(dp(9),true));
        deckPointsBadge.setVisibility(View.GONE);
        titleRow.addView(deckPointsBadge);
        left.addView(titleRow);
        addGap(left,6);

        deckRedeemSub=tv("尚未选择兑换商品",12.5f,SUB,cnFont,false);
        left.addView(deckRedeemSub);
        card.addView(left,new LinearLayout.LayoutParams(0,-2,1));
        card.addView(hSpace(10));

        deckRedeemSwitch=new AeroUi.MechanicalSwitch(this,State.isAutoRedeemEnabled(this));
        deckRedeemSwitch.setOnToggle(on->{
            State.setAutoRedeemEnabled(this,on);
            update();
        });
        card.addView(deckRedeemSwitch,new LinearLayout.LayoutParams(dp(60),dp(32)));

        card.setOnClickListener(v->expandCard(CARD_REDEEM,card));
        return card;
    }

    private View buildLogDeckCard(){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18),dp(18),dp(18),dp(24));
        card.setMinimumHeight(dp(128));
        card.setBackground(new AeroUi.GlassDrawable(dp(22),false));

        LinearLayout top=new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(tv("运行记录",17.5f,INK,cnFont,true),new LinearLayout.LayoutParams(0,-2,1));
        TextView tag=tv("近 7 天",11f,SUB,cnFont,false);
        tag.setPadding(dp(9),dp(3),dp(9),dp(3));
        tag.setBackground(new AeroUi.GlassDrawable(dp(10),true));
        top.addView(tag);
        card.addView(top,new LinearLayout.LayoutParams(-1,-2));
        addGap(card,10);

        deckLogPreview=tv("暂无运行记录",12.5f,SUB,cnFont,false);
        deckLogPreview.setMaxLines(2);
        deckLogPreview.setLineSpacing(dp(3),1f);
        card.addView(deckLogPreview,new LinearLayout.LayoutParams(-1,-2));

        card.setOnClickListener(v->expandCard(CARD_LOG,card));
        return card;
    }

    private void applyDeckDepth(){
        if(activeCard!=CARD_NONE)return;
        int scrollY=deckScroll.getScrollY();
        int viewH=deckScroll.getHeight();
        if(viewH<=0)return;
        float center=scrollY+viewH*0.40f;
        for(View c:deckCards){
            if(c==null)continue;
            float cardCenter=c.getTop()+c.getHeight()*0.5f;
            float dist=cardCenter-center;
            float norm=Math.min(1f,Math.abs(dist)/(viewH*0.78f));
            float scale=1f-norm*0.048f;
            float alpha=1f-norm*0.14f;
            c.setScaleX(scale);
            c.setScaleY(scale);
            c.setAlpha(alpha);
            c.setTranslationY(-dist*0.018f);
            if(Build.VERSION.SDK_INT>=21)c.setElevation(dp(2)+(1f-norm)*dp(6));
        }
    }

    // ==================== Tab 1: Mine (Local 0 -> 1 -> 2 Accounts Console) ====================

    private void buildMineTab(){
        mineScroll=new ScrollView(this);
        mineScroll.setFillViewport(true);
        mineScroll.setVerticalScrollBarEnabled(false);
        mineScroll.setVisibility(View.GONE);

        mineBody=new LinearLayout(this);
        mineBody.setOrientation(LinearLayout.VERTICAL);
        mineBody.setPadding(dp(18),dp(18),dp(18),dp(96));

        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.addView(tv("我的",27f,INK,cnFont,true));
        TextView sub=tv("本机元宝账号档案 · 最多 2 个槽位",13f,SUB,cnFont,false);
        sub.setPadding(dp(2),dp(4),0,0);
        header.addView(sub);
        mineBody.addView(header,new LinearLayout.LayoutParams(-1,-2));
        addGap(mineBody,20);

        mineCardsHost=new LinearLayout(this);
        mineCardsHost.setOrientation(LinearLayout.VERTICAL);
        mineBody.addView(mineCardsHost,new LinearLayout.LayoutParams(-1,-2));

        mineScroll.addView(mineBody);
    }

    private void refreshMineCards(boolean force){
        List<Accounts.Profile> profiles=Accounts.list(this);
        String activeId=Accounts.activeId(this);
        boolean dualOn=Accounts.isDualSwitchEnabled(this);
        StringBuilder sig=new StringBuilder();
        sig.append(activeId).append('|').append(dualOn).append('|');
        for(Accounts.Profile p:profiles){
            sig.append(p.id).append(':').append(p.nickname).append(':').append(p.lastPoints)
               .append(':').append(p.todayDone).append('/').append(p.todayTotal)
               .append(':').append(Accounts.redeemItemsFor(this,p.id).size()).append(';');
        }
        for(Targets.Target t:Targets.clones(this)){
            sig.append(t.pkg).append('=').append(Targets.isEnabled(this,t.pkg));
            int[] cs=State.cloneSummary(this,Targets.acctKey(t.pkg));
            if(cs!=null)sig.append(':').append(cs[0]).append('/').append(cs[1]);
            sig.append(':').append(State.clonePoints(this,Targets.acctKey(t.pkg))).append(';');
        }
        String s=sig.toString();
        if(!force&&s.equals(lastMineSignature))return;
        lastMineSignature=s;

        mineCardsHost.removeAllViews();

        if(profiles.isEmpty()){
            // 0 accounts state
            LinearLayout emptyCard=new LinearLayout(this);
            emptyCard.setOrientation(LinearLayout.VERTICAL);
            emptyCard.setPadding(dp(20),dp(24),dp(20),dp(24));
            emptyCard.setBackground(new AeroUi.GlassDrawable(dp(22),false));

            emptyCard.addView(tv("尚未记录元宝账号",18f,INK,cnFont,true));
            addGap(emptyCard,10);
            TextView hint=tv("平时单号运行每日任务无需录入账号；如需启用「双号自动切换」或按号分开配置兑换清单，请先确保元宝已登录，再点下方按钮自动识别头像、昵称与微信/QQ方式（每台设备最多支持 2 个账号）。",13.5f,SUB,cnFont,false);
            hint.setLineSpacing(dp(4),1f);
            emptyCard.addView(hint);
            addGap(emptyCard,16);

            AeroUi.GelButton recBtn=new AeroUi.GelButton(this,"识别并录入当前账号",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14.5f);
            recBtn.setOnClickListener(v->{
                if(TaskService.current==null){
                    Toast.makeText(this,"请先开启无障碍服务",Toast.LENGTH_LONG).show();
                    return;
                }
                TaskService.current.startRecordCurrentAccount();
            });
            emptyCard.addView(recBtn,new LinearLayout.LayoutParams(-1,dp(44)));
            mineCardsHost.addView(emptyCard,new LinearLayout.LayoutParams(-1,-2));
            appendCloneAppsSection();
            return;
        }

        // 1 account or 2 accounts state
        if(profiles.size()==2){
            int totalPts=Math.max(0,profiles.get(0).lastPoints)+Math.max(0,profiles.get(1).lastPoints);
            LinearLayout sumBar=new LinearLayout(this);
            sumBar.setOrientation(LinearLayout.HORIZONTAL);
            sumBar.setGravity(Gravity.CENTER_VERTICAL);
            sumBar.setPadding(dp(16),dp(12),dp(16),dp(12));
            sumBar.setBackground(new AeroUi.GlassDrawable(dp(16),false));
            sumBar.addView(tv("本机双号合计积分",13.5f,SUB,cnFont,true),new LinearLayout.LayoutParams(0,-2,1));
            sumBar.addView(tv(totalPts+" 积分",16.5f,0xFF0A6A54,numFont,true));
            mineCardsHost.addView(sumBar,new LinearLayout.LayoutParams(-1,-2));
            addGap(mineCardsHost,16);
        }

        // First account card
        Accounts.Profile first=profiles.get(0);
        mineCardsHost.addView(buildAccountCard(first,first.id.equals(activeId),profiles.size()>=Accounts.MAX_SLOTS),new LinearLayout.LayoutParams(-1,-2));

        // Embedded Glass Bridge with Dual-Switch Toggle right between Card 1 and Card 2 (locked if only 1 slot)
        mineCardsHost.addView(buildDualSwitchBridge(profiles.size()>=Accounts.MAX_SLOTS,dualOn),new LinearLayout.LayoutParams(-1,-2));

        if(profiles.size()==1){
            // Prompt to add 2nd account
            String nextProvider=Accounts.otherId(first.id);
            String nextLabel=Accounts.providerLabel(nextProvider);
            LinearLayout addCard=new LinearLayout(this);
            addCard.setOrientation(LinearLayout.VERTICAL);
            addCard.setPadding(dp(18),dp(18),dp(18),dp(18));
            AeroUi.GlassDrawable dimBg=new AeroUi.GlassDrawable(dp(22),false);
            dimBg.setDimmed(true);
            addCard.setBackground(dimBg);

            addCard.addView(tv("添加第 2 个账号（"+nextLabel+"）",16.5f,INK,cnFont,true));
            addGap(addCard,6);
            TextView tip=tv("每台设备最多支持 2 个账号获取积分。点下方按钮可自动切去登录 "+nextLabel+" 并录入头像与积分。",12.5f,SUB,cnFont,false);
            tip.setLineSpacing(dp(3),1f);
            addCard.addView(tip);
            addGap(addCard,12);

            AeroUi.GelButton addBtn=new AeroUi.GelButton(this,"切换并录入 "+nextLabel+" 账号",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14f);
            addBtn.setOnClickListener(v->{
                if(TaskService.current==null){
                    Toast.makeText(this,"请先开启无障碍服务",Toast.LENGTH_LONG).show();
                    return;
                }
                TaskService.current.startSwitchAndRecord(nextProvider);
            });
            addCard.addView(addBtn,new LinearLayout.LayoutParams(-1,dp(42)));
            mineCardsHost.addView(addCard,new LinearLayout.LayoutParams(-1,-2));
        }else{
            // Second account card
            Accounts.Profile second=profiles.get(1);
            mineCardsHost.addView(buildAccountCard(second,second.id.equals(activeId),true),new LinearLayout.LayoutParams(-1,-2));
        }
        appendCloneAppsSection();
    }

    private void appendCloneAppsSection(){
        List<Targets.Target> clones=Targets.clones(this);
        if(clones.isEmpty())return;
        addGap(mineCardsHost,16);
        mineCardsHost.addView(buildCloneAppsCard(clones),new LinearLayout.LayoutParams(-1,-2));
    }

    /** 「元宝分身应用」卡片：列出桌面上的元宝2/元宝3… 分身，逐个开关是否参与顺序运行。 */
    private View buildCloneAppsCard(List<Targets.Target> clones){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18),dp(18),dp(18),dp(14));
        card.setBackground(new AeroUi.GlassDrawable(dp(22),false));
        card.addView(tv("元宝分身应用",16.5f,INK,cnFont,true));
        addGap(card,6);
        TextView tip=tv("已识别桌面上的「元宝2」「元宝3」… 分身应用；开启后按 元宝 → 元宝2 → 元宝3 顺序依次跑完各自任务，积分各自累计。",12.5f,SUB,cnFont,false);
        tip.setLineSpacing(dp(3),1f);
        card.addView(tip);
        addGap(card,8);
        for(final Targets.Target t:clones){
            LinearLayout row=new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0,dp(8),0,dp(4));
            LinearLayout col=new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.addView(tv(t.label,15f,INK,cnFont,true));
            addGap(col,2);
            String prog="";
            int[] sum=State.cloneSummary(this,Targets.acctKey(t.pkg));
            int pts=State.clonePoints(this,Targets.acctKey(t.pkg));
            if(sum!=null)prog="今日 "+sum[0]+"/"+sum[1]+" 项";
            if(pts>=0)prog+=(prog.isEmpty()?"":" · ")+pts+" 积分";
            if(prog.isEmpty())prog=t.pkg;
            col.addView(tv(prog,11.5f,SUB,cnFont,false));
            row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
            row.addView(hSpace(10));
            AeroUi.MechanicalSwitch sw=new AeroUi.MechanicalSwitch(this,Targets.isEnabled(this,t.pkg));
            sw.setOnToggle(on->{
                Targets.setEnabled(this,t.pkg,on);
                TaskService.refreshTargetPackagesIfReady();
                refreshMineCards(true);
                update();
            });
            row.addView(sw,new LinearLayout.LayoutParams(dp(58),dp(31)));
            card.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
        return card;
    }

    private View buildDualSwitchBridge(boolean unlocked,boolean dualOn){
        LinearLayout wrap=new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setGravity(Gravity.CENTER_HORIZONTAL);
        wrap.setPadding(0,dp(2),0,dp(2));

        // Top subtle connector stem
        View topStem=new View(this);
        topStem.setBackgroundColor(0x55FFFFFF);
        wrap.addView(topStem,new LinearLayout.LayoutParams(dp(2),dp(10)));

        // Embedded glass bridge capsule holding the left-right mechanical toggle
        LinearLayout bridge=new LinearLayout(this);
        bridge.setOrientation(LinearLayout.HORIZONTAL);
        bridge.setGravity(Gravity.CENTER_VERTICAL);
        bridge.setPadding(dp(16),dp(10),dp(14),dp(10));
        AeroUi.GlassDrawable bg=new AeroUi.GlassDrawable(dp(20),false).setDense(true);
        if(!unlocked)bg.setDimmed(true);
        bridge.setBackground(bg);

        LinearLayout textCol=new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(tv("双号自动切换",14.5f,unlocked?INK:SUB,cnFont,true));
        addGap(textCol,2);
        textCol.addView(tv(unlocked?(dualOn?"跑完当前号后自动切另一号":"已解锁 · 开启后自动连跑两号"):"录入第 2 个账号后解锁",11.5f,SUB,cnFont,false));
        bridge.addView(textCol,new LinearLayout.LayoutParams(0,-2,1));
        bridge.addView(hSpace(10));

        AeroUi.MechanicalSwitch sw=new AeroUi.MechanicalSwitch(this,unlocked&&dualOn);
        sw.setLocked(!unlocked);
        sw.setOnToggle(on->{
            Accounts.setDualSwitchEnabled(this,on);
            if(on&&!OverlayNotice.hasPermission(this)){
                Toast.makeText(this,"建议在「系统与定时」开启悬浮窗权限，以便首次授权时弹窗提醒",Toast.LENGTH_LONG).show();
            }
            refreshMineCards(true);
            update();
        });
        bridge.addView(sw,new LinearLayout.LayoutParams(dp(58),dp(31)));
        wrap.addView(bridge,new LinearLayout.LayoutParams(dp(296),-2));

        // Bottom subtle connector stem
        View botStem=new View(this);
        botStem.setBackgroundColor(0x55FFFFFF);
        wrap.addView(botStem,new LinearLayout.LayoutParams(dp(2),dp(10)));
        return wrap;
    }

    private View buildAccountCard(Accounts.Profile p,boolean isCurrent,boolean slotsFull){
        boolean isQq=Accounts.QQ.equals(p.id);
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16),dp(16),dp(16),dp(14));
        card.setBackground(new AeroUi.GlassDrawable(dp(22),false));

        LinearLayout top=new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        AeroUi.AvatarView avatar=new AeroUi.AvatarView(this,cnBoldFont);
        avatar.bind(p.avatarPath,p.nickname,isQq);
        top.addView(avatar,new LinearLayout.LayoutParams(dp(52),dp(52)));
        top.addView(hSpace(12));

        LinearLayout info=new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);

        LinearLayout nameRow=new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        nameRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView nickTv=tv(p.nickname.isEmpty()?p.providerLabel()+"账号":p.nickname,17f,INK,cnFont,true);
        nameRow.addView(nickTv);
        nameRow.addView(hSpace(8));
        AeroUi.ProviderPillView pill=new AeroUi.ProviderPillView(this,isQq,cnBoldFont);
        nameRow.addView(pill,new LinearLayout.LayoutParams(dp(58),dp(22)));
        info.addView(nameRow);
        addGap(info,6);

        String ptsStr=p.lastPoints>=0?(p.lastPoints+" 积分"):"积分待同步";
        String taskStr=p.todayTotal>0?("今日任务 "+p.todayDone+"/"+p.todayTotal):"今日待检查";
        info.addView(tv(ptsStr+"  ·  "+taskStr,12.5f,SUB,numFont,false));

        top.addView(info,new LinearLayout.LayoutParams(0,-2,1));

        if(isCurrent){
            TextView curTag=tv("当前",11f,0xFF0A6A54,cnFont,true);
            curTag.setPadding(dp(8),dp(3),dp(8),dp(3));
            curTag.setBackground(new AeroUi.GlassDrawable(dp(9),true));
            top.addView(curTag);
        }
        card.addView(top,new LinearLayout.LayoutParams(-1,-2));
        addGap(card,12);

        // Action row: per-account Redeem Config + Delete
        int pickedCount=Accounts.redeemItemsFor(this,p.id).size();
        LinearLayout actions=new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);

        AeroUi.GelButton redeemBtn=new AeroUi.GelButton(this,pickedCount>0?"兑换清单 ("+pickedCount+")":"配置兑换清单",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(12.5f);
        redeemBtn.setOnClickListener(v->showAccountRedeemDialog(p));
        actions.addView(redeemBtn,new LinearLayout.LayoutParams(0,dp(36),1.6f));
        actions.addView(hSpace(10));

        AeroUi.GelButton delBtn=new AeroUi.GelButton(this,"移除",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(12.5f);
        delBtn.setOnClickListener(v->confirmDeleteAccount(p,slotsFull));
        actions.addView(delBtn,new LinearLayout.LayoutParams(0,dp(36),0.8f));

        card.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        return card;
    }

    private void confirmDeleteAccount(Accounts.Profile p,boolean slotsFull){
        LinearLayout box=new LinearLayout(this);
        box.setPadding(dp(14),dp(14),dp(14),dp(14));
        box.setBackground(new AeroUi.GlassDrawable(dp(14),true));
        String warn=slotsFull
            ?("当前本机 2 个账号槽已满，移除「"+p.nickname+"」后若换登新账号，元宝同一设备大概率不会给新账号发积分哦。\n\n（要是能拿到积分当我没说，拿不到记得删掉换回原来的号！）")
            :("确定要从本机档案中移除「"+p.nickname+"」吗？后续再次登录元宝时仍可重新录入。");
        TextView msg=tv(warn,13.5f,INK,cnFont,false);
        msg.setLineSpacing(dp(4),1f);
        box.addView(msg,new LinearLayout.LayoutParams(-1,-2));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton cancelBtn=new AeroUi.GelButton(this,"取消",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
        AeroUi.GelButton delBtn=new AeroUi.GelButton(this,"确认移除",AeroUi.GelButton.STYLE_STOP,cnFont).setTextSp(14f);
        footer.addView(cancelBtn,new LinearLayout.LayoutParams(0,dp(42),1));
        footer.addView(hSpace(10));
        footer.addView(delBtn,new LinearLayout.LayoutParams(0,dp(42),1.1f));

        Dialog d=buildAeroDialog("移除账号",p.providerLabel(),box,footer);
        cancelBtn.setOnClickListener(v->d.dismiss());
        delBtn.setOnClickListener(v->{
            if(TaskService.current!=null&&TaskService.current.running){
                Toast.makeText(this,"运行期间不能移除账号，请先停止任务",Toast.LENGTH_SHORT).show();
                return;
            }
            Accounts.deleteSlot(this,p.id);
            d.dismiss();
            refreshMineCards(true);
            update();
        });
        d.show();
    }

    private void showAccountRedeemDialog(Accounts.Profile p){
        LinearLayout wrap=new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);

        LinearLayout swRow=new LinearLayout(this);
        swRow.setOrientation(LinearLayout.HORIZONTAL);
        swRow.setGravity(Gravity.CENTER_VERTICAL);
        swRow.setPadding(dp(12),dp(8),dp(12),dp(8));
        swRow.setBackground(new AeroUi.GlassDrawable(dp(13),false));
        swRow.addView(tv("该号任务后自动兑换",14f,INK,cnFont,true),new LinearLayout.LayoutParams(0,-2,1));
        AeroUi.MechanicalSwitch sw=new AeroUi.MechanicalSwitch(this,Accounts.isAutoRedeemFor(this,p.id));
        sw.setOnToggle(on->{Accounts.setAutoRedeemFor(this,p.id,on);update();});
        swRow.addView(sw,new LinearLayout.LayoutParams(dp(56),dp(30)));
        wrap.addView(swRow,new LinearLayout.LayoutParams(-1,-2));
        addGap(wrap,8);

        LinearLayout searchWrap=new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(dp(10),dp(2),dp(8),dp(2));
        searchWrap.setBackground(new AeroUi.GlassDrawable(dp(12),true));
        EditText input=new EditText(this);
        input.setHint("搜索商品（如 QQ、喜马拉雅、话费）");
        input.setHintTextColor(0x883A5E68);
        input.setTextColor(INK);
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP,13f);
        input.setTypeface(cnFont);
        input.setSingleLine(true);
        input.setBackground(null);
        input.setPadding(dp(2),dp(7),dp(4),dp(7));
        searchWrap.addView(input,new LinearLayout.LayoutParams(0,-2,1));
        wrap.addView(searchWrap,new LinearLayout.LayoutParams(-1,-2));
        addGap(wrap,8);

        LinearLayout listCol=new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        ScrollView sc=new ScrollView(this);
        sc.addView(listCol,new FrameLayout.LayoutParams(-1,-2));
        int maxH=Math.round(getResources().getDisplayMetrics().heightPixels*0.42f);
        wrap.addView(sc,new LinearLayout.LayoutParams(-1,maxH));

        String[] qHolder={""};
        Runnable rebuild=()->populateMallList(listCol,p.id,qHolder[0]);
        rebuild.run();

        input.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            @Override public void onTextChanged(CharSequence s,int a,int b,int c){}
            @Override public void afterTextChanged(Editable s){
                qHolder[0]=s==null?"":s.toString().trim();
                rebuild.run();
            }
        });

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton clearBtn=new AeroUi.GelButton(this,"清空",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13.5f);
        AeroUi.GelButton okBtn=new AeroUi.GelButton(this,"确定",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14.5f);
        footer.addView(clearBtn,new LinearLayout.LayoutParams(0,dp(42),1));
        footer.addView(hSpace(10));
        footer.addView(okBtn,new LinearLayout.LayoutParams(0,dp(42),1.4f));

        Dialog d=buildAeroDialog(p.nickname+" · 兑换清单",p.providerLabel(),wrap,footer);
        clearBtn.setOnClickListener(v->{Accounts.setRedeemItemsFor(this,p.id,Collections.emptySet());rebuild.run();refreshMineCards(true);update();});
        okBtn.setOnClickListener(v->{d.dismiss();refreshMineCards(true);update();});
        d.show();
    }

    // ==================== Scheme-A Expanded Overlay ====================

    private void buildDetailOverlay(){
        detailOverlay=new FrameLayout(this);
        detailOverlay.setVisibility(View.GONE);
        detailOverlay.setClickable(true);
        detailOverlay.setPadding(dp(12),dp(12),dp(12),dp(12));

        detailSheet=new LinearLayout(this);
        detailSheet.setOrientation(LinearLayout.VERTICAL);
        detailSheet.setBackground(new AeroUi.GlassDrawable(dp(26),false).setDense(true));
        detailSheet.setPadding(dp(16),dp(8),dp(16),dp(14));

        LinearLayout sheetHeader=new LinearLayout(this);
        sheetHeader.setOrientation(LinearLayout.VERTICAL);
        sheetHeader.setPadding(0,dp(2),0,dp(8));

        AeroUi.AeroGrabberView grabber=new AeroUi.AeroGrabberView(this);
        sheetHeader.addView(grabber,new LinearLayout.LayoutParams(-1,dp(14)));

        LinearLayout titleRow=new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.setPadding(dp(4),dp(4),dp(2),dp(2));

        detailTitleTv=tv("",21f,INK,cnFont,true);
        titleRow.addView(detailTitleTv,new LinearLayout.LayoutParams(0,-2,1));

        detailBadgeTv=tv("",11.5f,SUB,cnFont,false);
        detailBadgeTv.setPadding(dp(10),dp(3.5f),dp(10),dp(3.5f));
        detailBadgeTv.setBackground(new AeroUi.GlassDrawable(dp(10),true));
        detailBadgeTv.setVisibility(View.GONE);
        titleRow.addView(detailBadgeTv);
        titleRow.addView(hSpace(8));

        TextView closeX=tv("✕",15f,SUB,cnFont,true);
        closeX.setGravity(Gravity.CENTER);
        closeX.setBackground(new AeroUi.GlassDrawable(dp(15),true));
        closeX.setOnClickListener(v->collapseCard());
        titleRow.addView(closeX,new LinearLayout.LayoutParams(dp(30),dp(30)));

        sheetHeader.addView(titleRow,new LinearLayout.LayoutParams(-1,-2));
        attachPullDownToDismiss(sheetHeader);
        detailSheet.addView(sheetHeader,new LinearLayout.LayoutParams(-1,-2));

        detailContentHost=new LinearLayout(this);
        detailContentHost.setOrientation(LinearLayout.VERTICAL);
        detailSheet.addView(detailContentHost,new LinearLayout.LayoutParams(-1,0,1));

        detailOverlay.addView(detailSheet,new FrameLayout.LayoutParams(-1,-1));
    }

    private void attachPullDownToDismiss(View dragHandle){
        final float[] startY={0f};
        final float[] lastDy={0f};
        dragHandle.setOnTouchListener((v,e)->{
            switch(e.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    startY[0]=e.getRawY();
                    lastDy[0]=0f;
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy=Math.max(0f,e.getRawY()-startY[0]);
                    lastDy[0]=dy;
                    detailSheet.setTranslationY(dy*0.85f);
                    float s=Math.max(0.92f,1f-dy/2400f);
                    detailSheet.setScaleX(s);
                    detailSheet.setScaleY(s);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if(lastDy[0]>dp(78)){
                        collapseCard();
                    }else{
                        detailSheet.animate().translationY(0f).scaleX(1f).scaleY(1f)
                            .setDuration(200).setInterpolator(new DecelerateInterpolator()).start();
                    }
                    return true;
            }
            return false;
        });
    }

    private void expandCard(int cardId,View sourceCard){
        if(activeCard==cardId)return;
        activeCard=cardId;
        detailContentHost.removeAllViews();
        resetDetailRefs();

        if(cardId==CARD_YUANBAO){
            detailTitleTv.setText("元宝助手");
            detailBadgeTv.setVisibility(View.GONE);
            detailContentHost.addView(buildYuanbaoWorkspace(),new LinearLayout.LayoutParams(-1,-1));
        }else if(cardId==CARD_SCHEDULE){
            detailTitleTv.setText("定时任务");
            detailBadgeTv.setVisibility(View.GONE);
            detailContentHost.addView(buildScheduleWorkspace(),new LinearLayout.LayoutParams(-1,-1));
        }else if(cardId==CARD_SYSTEM){
            detailTitleTv.setText("系统权限");
            detailBadgeTv.setText("v"+Updater.currentVersion(this));
            detailBadgeTv.setVisibility(View.VISIBLE);
            detailContentHost.addView(buildSystemWorkspace(),new LinearLayout.LayoutParams(-1,-1));
        }else if(cardId==CARD_REDEEM){
            detailTitleTv.setText("积分兑换");
            detailBadgeTv.setText("低价优先");
            detailBadgeTv.setVisibility(View.VISIBLE);
            mallQuery="";
            detailContentHost.addView(buildRedeemWorkspace(),new LinearLayout.LayoutParams(-1,-1));
        }else if(cardId==CARD_LOG){
            detailTitleTv.setText("运行记录");
            detailBadgeTv.setText("近 7 天");
            detailBadgeTv.setVisibility(View.VISIBLE);
            detailContentHost.addView(buildLogWorkspace(),new LinearLayout.LayoutParams(-1,-1));
        }

        update();

        float startTransY=dp(44);
        if(sourceCard!=null){
            int[] loc=new int[2];
            sourceCard.getLocationOnScreen(loc);
            startTransY=Math.max(-dp(40),Math.min(dp(180),(loc[1]-topInset)*0.32f));
        }

        bottomNavWrap.animate().alpha(0f).setDuration(150).withEndAction(()->{
            if(activeCard!=CARD_NONE)bottomNavWrap.setVisibility(View.GONE);
        }).start();

        detailOverlay.setVisibility(View.VISIBLE);
        detailSheet.animate().cancel();
        detailSheet.setTranslationY(startTransY);
        detailSheet.setScaleX(0.93f);
        detailSheet.setScaleY(0.93f);
        detailSheet.setAlpha(0.25f);
        detailSheet.animate()
            .translationY(0f).scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(290)
            .setInterpolator(new OvershootInterpolator(0.55f))
            .setListener(null)
            .start();

        deckScroll.animate().cancel();
        deckScroll.animate().scaleX(0.94f).scaleY(0.94f).alpha(0.26f)
            .setDuration(240).setInterpolator(new DecelerateInterpolator()).start();
    }

    private void collapseCard(){
        if(activeCard==CARD_NONE)return;
        activeCard=CARD_NONE;
        hideKeyboard();

        bottomNavWrap.setVisibility(View.VISIBLE);
        bottomNavWrap.animate().alpha(1f).setDuration(200).start();

        detailSheet.animate().cancel();
        detailSheet.animate()
            .translationY(dp(90)).scaleX(0.93f).scaleY(0.93f).alpha(0f)
            .setDuration(210)
            .setInterpolator(new DecelerateInterpolator())
            .setListener(new AnimatorListenerAdapter(){
                @Override public void onAnimationEnd(Animator animation){
                    if(activeCard==CARD_NONE){
                        detailOverlay.setVisibility(View.GONE);
                        detailContentHost.removeAllViews();
                        resetDetailRefs();
                    }
                }
            }).start();

        deckScroll.animate().cancel();
        deckScroll.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(230).setInterpolator(new DecelerateInterpolator()).start();
        update();
    }

    private void resetDetailRefs(){
        detailGauge=null;detailRunBtn=null;detailCheckBtn=null;templateChevron=null;
        Arrays.fill(badges,null);Arrays.fill(cardBgs,null);Arrays.fill(taskStatus,null);Arrays.fill(taskBars,null);
        detailClockTv=null;detailClockHint=null;detailAutoSwitch=null;detailAccSub=null;detailBatSub=null;detailOverlaySub=null;
        detailRedeemSwitch=null;detailRedeemSummaryTv=null;mallListCol=null;
        detailLogTv=null;detailLogScroll=null;
    }

    private void hideKeyboard(){
        try{
            View f=getCurrentFocus();
            if(f!=null){
                android.view.inputmethod.InputMethodManager imm=(android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE);
                if(imm!=null)imm.hideSoftInputFromWindow(f.getWindowToken(),0);
            }
        }catch(Exception ignored){}
    }

    @Override public void onBackPressed(){
        if(activeCard!=CARD_NONE){collapseCard();return;}
        if(activeTab!=TAB_HOME){switchTab(TAB_HOME);return;}
        super.onBackPressed();
    }

    // ==================== Workspace 0: Yuanbao Assistant ====================

    private View buildYuanbaoWorkspace(){
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(2),dp(4),dp(2),dp(12));

        LinearLayout console=new LinearLayout(this);
        console.setOrientation(LinearLayout.HORIZONTAL);
        console.setGravity(Gravity.CENTER_VERTICAL);
        console.setPadding(dp(10),dp(12),dp(14),dp(12));
        console.setBackground(new AeroUi.GlassDrawable(dp(18),false));

        detailGauge=new AeroUi.AeroGaugeView(this,cnFont,numFont);
        console.addView(detailGauge,new LinearLayout.LayoutParams(dp(130),dp(130)));

        LinearLayout btnCol=new LinearLayout(this);
        btnCol.setOrientation(LinearLayout.VERTICAL);
        btnCol.setPadding(dp(12),0,0,0);

        detailRunBtn=new AeroUi.GelButton(this,"运行",AeroUi.GelButton.STYLE_EMERALD,cnFont);
        detailRunBtn.setOnClickListener(v->{
            if(TaskService.current!=null&&TaskService.current.running)TaskService.current.stopTasks();
            else handleRunAction();
        });
        btnCol.addView(detailRunBtn,new LinearLayout.LayoutParams(-1,dp(46)));
        addGap(btnCol,10);

        detailCheckBtn=new AeroUi.GelButton(this,"查进度",AeroUi.GelButton.STYLE_SILVER,cnFont);
        detailCheckBtn.setOnClickListener(v->handleCheckProgress());
        btnCol.addView(detailCheckBtn,new LinearLayout.LayoutParams(-1,dp(42)));

        console.addView(btnCol,new LinearLayout.LayoutParams(0,-2,1));
        body.addView(console,new LinearLayout.LayoutParams(-1,-2));
        addGap(body,14);

        TextView secLabel=tv("今日技能",13.5f,SUB,cnFont,true);
        secLabel.setPadding(dp(4),0,0,dp(8));
        body.addView(secLabel);

        for(int r=0;r<Rules.IDS.length;r+=2){
            LinearLayout row=new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.addView(buildSkillTile(r),new LinearLayout.LayoutParams(0,dp(94),1));
            row.addView(hSpace(10));
            if(r+1<Rules.IDS.length){
                row.addView(buildSkillTile(r+1),new LinearLayout.LayoutParams(0,dp(94),1));
            }else{
                row.addView(new Space(this),new LinearLayout.LayoutParams(0,dp(94),1));
            }
            body.addView(row,new LinearLayout.LayoutParams(-1,-2));
            if(r+2<Rules.IDS.length)addGap(body,8);
        }

        scroll.addView(body,new FrameLayout.LayoutParams(-1,-2));
        return scroll;
    }

    private View buildSkillTile(int idx){
        String id=Rules.IDS[idx];
        boolean isTemplate="same_template".equals(id);
        LinearLayout tile=new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(12),dp(10),dp(12),dp(4));
        cardBgs[idx]=new AeroUi.GlassDrawable(dp(16),false);
        tile.setBackground(cardBgs[idx]);

        LinearLayout upper=new LinearLayout(this);
        upper.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top=new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView name=tv(Rules.NAMES[idx],14.5f,INK,cnFont,true);
        top.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        badges[idx]=new AeroUi.CheckBadge(this);
        top.addView(badges[idx],new LinearLayout.LayoutParams(dp(22),dp(22)));
        upper.addView(top,new LinearLayout.LayoutParams(-1,-2));

        upper.addView(new Space(this),new LinearLayout.LayoutParams(1,0,1));

        TextView prog=tv("待检查",12f,SUB,numFont,false);
        prog.setPadding(0,0,0,dp(5));
        taskStatus[idx]=prog;
        upper.addView(prog);

        taskBars[idx]=new AeroUi.SkillProgressBar(this);
        upper.addView(taskBars[idx],new LinearLayout.LayoutParams(-1,dp(6.5f)));
        upper.setOnClickListener(v->toggleSkill(id));
        tile.addView(upper,new LinearLayout.LayoutParams(-1,0,1));

        AeroUi.ChevronView chevron=new AeroUi.ChevronView(this,isTemplate,cnFont);
        if(isTemplate){
            templateChevron=chevron;
            chevron.setOnClickListener(v->showIgnoredTemplatesDialog());
        }
        tile.addView(chevron,new LinearLayout.LayoutParams(-1,dp(18)));

        tile.setOnClickListener(v->toggleSkill(id));
        return tile;
    }

    // ==================== Workspace: Schedule ====================

    private View buildScheduleWorkspace(){
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(2),dp(6),dp(2),dp(12));

        LinearLayout sched=new LinearLayout(this);
        sched.setOrientation(LinearLayout.HORIZONTAL);
        sched.setGravity(Gravity.CENTER_VERTICAL);
        sched.setPadding(dp(16),dp(16),dp(16),dp(16));
        sched.setBackground(new AeroUi.GlassDrawable(dp(18),false));

        LinearLayout sLeft=new LinearLayout(this);
        sLeft.setOrientation(LinearLayout.VERTICAL);
        sLeft.addView(tv("每日自动定时",16f,INK,cnFont,true));
        addGap(sLeft,4);
        detailClockHint=tv("默认关闭 · 点击右侧开启",12f,SUB,cnFont,false);
        sLeft.addView(detailClockHint);
        sched.addView(sLeft,new LinearLayout.LayoutParams(0,-2,1));

        detailClockTv=tv("09:00",22f,INK,numFont,true);
        detailClockTv.setGravity(Gravity.CENTER);
        detailClockTv.setPadding(dp(16),dp(5),dp(16),dp(5));
        detailClockTv.setBackground(new AeroUi.GlassDrawable(dp(11),true));
        detailClockTv.setOnClickListener(v->openTimePicker());
        sched.addView(detailClockTv);
        sched.addView(hSpace(12));

        detailAutoSwitch=new AeroUi.MechanicalSwitch(this,State.prefs(this).getBoolean("auto",false));
        detailAutoSwitch.setOnToggle(on->{
            State.prefs(this).edit().putBoolean("auto",on).remove("pending").apply();
            Schedule.set(this);update();
        });
        sched.addView(detailAutoSwitch,new LinearLayout.LayoutParams(dp(62),dp(34)));
        body.addView(sched,new LinearLayout.LayoutParams(-1,-2));
        addGap(body,14);

        LinearLayout tipBox=new LinearLayout(this);
        tipBox.setOrientation(LinearLayout.VERTICAL);
        tipBox.setPadding(dp(15),dp(12),dp(15),dp(12));
        tipBox.setBackground(new AeroUi.GlassDrawable(dp(16),true));
        TextView tip=tv("如需稳定每日定时执行，请在最下方「系统权限」开启后台省电白名单；手机锁屏时会自动暂缓，解锁后补跑。",12.5f,SUB,cnFont,false);
        tip.setLineSpacing(dp(3),1f);
        tipBox.addView(tip);
        body.addView(tipBox,new LinearLayout.LayoutParams(-1,-2));
        addGap(body,14);

        AeroUi.GelButton testBtn=new AeroUi.GelButton(this,"30 秒定时自检测试",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
        testBtn.setOnClickListener(v->triggerTestAlarm());
        body.addView(testBtn,new LinearLayout.LayoutParams(-1,dp(44)));

        scroll.addView(body,new FrameLayout.LayoutParams(-1,-2));
        return scroll;
    }

    // ==================== Workspace: System Permissions & Updates ====================

    private View buildSystemWorkspace(){
        ScrollView scroll=new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(2),dp(6),dp(2),dp(12));

        // 3-item Environment Health Card: Accessibility + Battery + Overlay
        LinearLayout envCard=new LinearLayout(this);
        envCard.setOrientation(LinearLayout.VERTICAL);
        envCard.setPadding(dp(16),dp(14),dp(16),dp(14));
        envCard.setBackground(new AeroUi.GlassDrawable(dp(18),false));

        detailAccSub=tv("",12f,SUB,cnFont,false);
        envCard.addView(buildSettingRow("无障碍服务",detailAccSub,()->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        addDivider(envCard);

        detailBatSub=tv("",12f,SUB,cnFont,false);
        envCard.addView(buildSettingRow("后台省电白名单",detailBatSub,()->{
            try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
            catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}
        }));
        addDivider(envCard);

        detailOverlaySub=tv("",12f,SUB,cnFont,false);
        envCard.addView(buildSettingRow("悬浮窗提醒权限",detailOverlaySub,this::openOverlaySettings));

        body.addView(envCard,new LinearLayout.LayoutParams(-1,-2));
        addGap(body,14);

        AeroUi.GelButton updateBtn=new AeroUi.GelButton(this,"检查更新（v"+Updater.currentVersion(this)+"）",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
        updateBtn.setOnClickListener(v->checkForUpdates(false));
        body.addView(updateBtn,new LinearLayout.LayoutParams(-1,dp(44)));

        scroll.addView(body,new FrameLayout.LayoutParams(-1,-2));
        return scroll;
    }

    private View buildSettingRow(String title,TextView subTv,Runnable action){
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout textCol=new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.addView(tv(title,15.5f,INK,cnFont,true));
        addGap(textCol,3);
        textCol.addView(subTv);
        row.addView(textCol,new LinearLayout.LayoutParams(0,-2,1));
        AeroUi.GelButton btn=new AeroUi.GelButton(this,"设置",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13f);
        btn.setOnClickListener(v->action.run());
        row.addView(btn,new LinearLayout.LayoutParams(dp(74),dp(36)));
        return row;
    }

    private void addDivider(LinearLayout parent){
        addGap(parent,12);
        View line=new View(this);
        line.setBackgroundColor(0x28365C66);
        parent.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
        addGap(parent,12);
    }

    private void openOverlaySettings(){
        try{
            Intent i=new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:"+getPackageName()));
            startActivity(i);
        }catch(Exception e){
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    // ==================== Workspace 2: Points Auto-Redeem ====================

    private View buildRedeemWorkspace(){
        final String acctId=Accounts.activeId(this);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(2),dp(4),dp(2),0);

        LinearLayout topBar=new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(14),dp(10),dp(14),dp(10));
        topBar.setBackground(new AeroUi.GlassDrawable(dp(16),false));

        LinearLayout infoCol=new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        infoCol.addView(tv("任务后自动兑换",15f,INK,cnFont,true));
        addGap(infoCol,3);
        detailRedeemSummaryTv=tv("",12f,SUB,cnFont,false);
        infoCol.addView(detailRedeemSummaryTv);
        topBar.addView(infoCol,new LinearLayout.LayoutParams(0,-2,1));

        detailRedeemSwitch=new AeroUi.MechanicalSwitch(this,Accounts.isAutoRedeemFor(this,acctId));
        detailRedeemSwitch.setOnToggle(on->{
            Accounts.setAutoRedeemFor(this,acctId,on);
            update();
        });
        topBar.addView(detailRedeemSwitch,new LinearLayout.LayoutParams(dp(60),dp(32)));
        root.addView(topBar,new LinearLayout.LayoutParams(-1,-2));
        addGap(root,10);

        LinearLayout searchWrap=new LinearLayout(this);
        searchWrap.setOrientation(LinearLayout.HORIZONTAL);
        searchWrap.setGravity(Gravity.CENTER_VERTICAL);
        searchWrap.setPadding(dp(12),dp(2),dp(8),dp(2));
        searchWrap.setBackground(new AeroUi.GlassDrawable(dp(14),true));

        EditText searchInput=new EditText(this);
        searchInput.setHint("搜索商品（如 QQ、喜马拉雅、话费）");
        searchInput.setHintTextColor(0x883A5E68);
        searchInput.setTextColor(INK);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP,13f);
        searchInput.setTypeface(cnFont);
        searchInput.setSingleLine(true);
        searchInput.setBackground(null);
        searchInput.setPadding(dp(2),dp(8),dp(4),dp(8));
        searchWrap.addView(searchInput,new LinearLayout.LayoutParams(0,-2,1));

        TextView clearSearch=tv("✕",13f,SUB,cnFont,true);
        clearSearch.setGravity(Gravity.CENTER);
        clearSearch.setVisibility(View.GONE);
        clearSearch.setOnClickListener(v->searchInput.setText(""));
        searchWrap.addView(clearSearch,new LinearLayout.LayoutParams(dp(28),dp(28)));

        searchInput.addTextChangedListener(new TextWatcher(){
            @Override public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            @Override public void onTextChanged(CharSequence s,int st,int b,int c){}
            @Override public void afterTextChanged(Editable s){
                mallQuery=s==null?"":s.toString().trim();
                clearSearch.setVisibility(mallQuery.isEmpty()?View.GONE:View.VISIBLE);
                populateMallList(mallListCol,acctId,mallQuery);
            }
        });
        root.addView(searchWrap,new LinearLayout.LayoutParams(-1,-2));
        addGap(root,10);

        ScrollView listScroll=new ScrollView(this);
        listScroll.setVerticalScrollBarEnabled(false);
        mallListCol=new LinearLayout(this);
        mallListCol.setOrientation(LinearLayout.VERTICAL);
        mallListCol.setPadding(0,dp(2),0,dp(8));
        listScroll.addView(mallListCol,new FrameLayout.LayoutParams(-1,-2));
        root.addView(listScroll,new LinearLayout.LayoutParams(-1,0,1));
        populateMallList(mallListCol,acctId,mallQuery);

        addGap(root,10);

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton clearSelBtn=new AeroUi.GelButton(this,"清空已选",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13.5f);
        AeroUi.GelButton confirmBtn=new AeroUi.GelButton(this,"确定",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(15f);
        clearSelBtn.setOnClickListener(v->{
            Accounts.setRedeemItemsFor(this,acctId,Collections.emptySet());
            populateMallList(mallListCol,acctId,mallQuery);
            update();
        });
        confirmBtn.setOnClickListener(v->collapseCard());
        footer.addView(clearSelBtn,new LinearLayout.LayoutParams(0,dp(42),1));
        footer.addView(hSpace(10));
        footer.addView(confirmBtn,new LinearLayout.LayoutParams(0,dp(42),1.5f));
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));

        return root;
    }

    private void populateMallList(LinearLayout container,String acctId,String query){
        if(container==null)return;
        container.removeAllViews();
        List<MallCatalog.Item> matched=MallCatalog.search(query);
        if(matched.isEmpty()){
            TextView empty=tv("未找到匹配的商品",13.5f,SUB,cnFont,false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0,dp(28),0,dp(28));
            container.addView(empty,new LinearLayout.LayoutParams(-1,-2));
            return;
        }
        Set<String> selected=Accounts.redeemItemsFor(this,acctId);
        Map<String,List<MallCatalog.Item>> grouped=new LinkedHashMap<>();
        for(String cat:MallCatalog.CATEGORIES)grouped.put(cat,new ArrayList<>());
        for(MallCatalog.Item item:matched){
            List<MallCatalog.Item> bucket=grouped.get(item.category);
            if(bucket==null){bucket=new ArrayList<>();grouped.put(item.category,bucket);}
            bucket.add(item);
        }
        boolean firstGroup=true;
        for(Map.Entry<String,List<MallCatalog.Item>> entry:grouped.entrySet()){
            if(entry.getValue().isEmpty())continue;
            if(!firstGroup)addGap(container,10);
            firstGroup=false;

            TextView catTv=tv(entry.getKey(),12.5f,0xFF1F545E,cnFont,true);
            catTv.setPadding(dp(4),dp(2),0,dp(6));
            container.addView(catTv);

            for(int i=0;i<entry.getValue().size();i++){
                MallCatalog.Item item=entry.getValue().get(i);
                boolean isSel=selected.contains(item.name);

                LinearLayout row=new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12),dp(10),dp(12),dp(10));
                AeroUi.GlassDrawable rowBg=new AeroUi.GlassDrawable(dp(13),false);
                rowBg.setDimmed(!isSel);
                row.setBackground(rowBg);

                AeroUi.CheckBadge cb=new AeroUi.CheckBadge(this);
                cb.setChecked(isSel);
                row.addView(cb,new LinearLayout.LayoutParams(dp(21),dp(21)));
                row.addView(hSpace(10));

                TextView nameTv=tv(item.name,14f,INK,cnFont,isSel);
                row.addView(nameTv,new LinearLayout.LayoutParams(0,-2,1));
                row.addView(hSpace(8));

                TextView costTv=tv(MallCatalog.formatCost(item.cost),11.5f,isSel?0xFF0A6A54:SUB,numFont,true);
                costTv.setPadding(dp(8),dp(3),dp(8),dp(3));
                costTv.setBackground(new AeroUi.GlassDrawable(dp(9),true));
                row.addView(costTv);

                row.setOnClickListener(v->{
                    Accounts.toggleRedeemItemFor(this,acctId,item.name);
                    boolean nowSel=Accounts.redeemItemsFor(this,acctId).contains(item.name);
                    cb.setChecked(nowSel);
                    rowBg.setDimmed(!nowSel);
                    nameTv.setTypeface(nowSel?cnBoldFont:cnFont);
                    costTv.setTextColor(nowSel?0xFF0A6A54:SUB);
                    update();
                });

                container.addView(row,new LinearLayout.LayoutParams(-1,-2));
                if(i+1<entry.getValue().size())addGap(container,6);
            }
        }
    }

    // ==================== Workspace 3: Run Logs ====================

    private View buildLogWorkspace(){
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(2),dp(4),dp(2),0);

        detailLogTv=tv(State.readLogs(this),12f,INK,cnFont,false);
        detailLogTv.setLineSpacing(dp(3),1f);
        detailLogTv.setTextIsSelectable(true);
        detailLogTv.setPadding(dp(14),dp(12),dp(14),dp(12));

        detailLogScroll=new ScrollView(this);
        detailLogScroll.setBackground(new AeroUi.GlassDrawable(dp(16),true));
        detailLogScroll.addView(detailLogTv,new FrameLayout.LayoutParams(-1,-2));
        root.addView(detailLogScroll,new LinearLayout.LayoutParams(-1,0,1));
        detailLogScroll.post(()->detailLogScroll.fullScroll(View.FOCUS_DOWN));

        addGap(root,12);
        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton clearBtn=new AeroUi.GelButton(this,"清空",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13.5f);
        AeroUi.GelButton copyBtn=new AeroUi.GelButton(this,"复制",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13.5f);
        AeroUi.GelButton closeBtn=new AeroUi.GelButton(this,"收起",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14f);

        final boolean[] armed={false};
        final Runnable resetClear=()->{
            armed[0]=false;
            clearBtn.setLabelAndStyle("清空",AeroUi.GelButton.STYLE_SILVER);
        };
        clearBtn.setOnClickListener(v->{
            if(!armed[0]){
                armed[0]=true;
                clearBtn.setLabelAndStyle("再点确认",AeroUi.GelButton.STYLE_DIM_CONFIRM);
                handler.removeCallbacks(resetClear);
                handler.postDelayed(resetClear,4000);
            }else{
                handler.removeCallbacks(resetClear);
                State.clearLogs(this);
                detailLogTv.setText(State.readLogs(this));
                resetClear.run();
                update();
                Toast.makeText(this,"日志已清空",Toast.LENGTH_SHORT).show();
            }
        });
        copyBtn.setOnClickListener(v->showCopyLogDialog());
        closeBtn.setOnClickListener(v->collapseCard());

        footer.addView(clearBtn,new LinearLayout.LayoutParams(0,dp(42),1));
        footer.addView(hSpace(8));
        footer.addView(copyBtn,new LinearLayout.LayoutParams(0,dp(42),1));
        footer.addView(hSpace(8));
        footer.addView(closeBtn,new LinearLayout.LayoutParams(0,dp(42),1.1f));
        root.addView(footer,new LinearLayout.LayoutParams(-1,-2));
        return root;
    }

    private void showCopyLogDialog(){
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(14),dp(14),dp(14));
        box.setBackground(new AeroUi.GlassDrawable(dp(14),true));

        TextView tip=tv("选择要复制到剪贴板的运行日志范围：",13.5f,SUB,cnFont,false);
        box.addView(tip);
        addGap(box,12);

        Dialog[] holder=new Dialog[1];
        AeroUi.GelButton lastBtn=new AeroUi.GelButton(this,"复制最近一次运行记录",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14f);
        lastBtn.setOnClickListener(v->{
            copyToClipboard("最近一次运行记录",State.readLastRunLog(this));
            if(holder[0]!=null)holder[0].dismiss();
        });
        box.addView(lastBtn,new LinearLayout.LayoutParams(-1,dp(42)));
        addGap(box,10);

        AeroUi.GelButton allBtn=new AeroUi.GelButton(this,"复制全部运行记录（近 7 天）",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
        allBtn.setOnClickListener(v->{
            copyToClipboard("全部运行记录",State.readLogs(this));
            if(holder[0]!=null)holder[0].dismiss();
        });
        box.addView(allBtn,new LinearLayout.LayoutParams(-1,dp(42)));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton cancelBtn=new AeroUi.GelButton(this,"取消",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
        cancelBtn.setOnClickListener(v->{if(holder[0]!=null)holder[0].dismiss();});
        footer.addView(cancelBtn,new LinearLayout.LayoutParams(-1,dp(40)));

        holder[0]=buildAeroDialog("复制运行记录",null,box,footer);
        holder[0].show();
    }

    private void copyToClipboard(String label,String content){
        try{
            ClipboardManager cm=(ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if(cm!=null){
                cm.setPrimaryClip(ClipData.newPlainText(label,content));
                Toast.makeText(this,"已复制"+label,Toast.LENGTH_SHORT).show();
            }
        }catch(Exception e){
            Toast.makeText(this,"复制失败："+e.getMessage(),Toast.LENGTH_SHORT).show();
        }
    }

    // ==================== Dialogs & Helpers ====================

    private void showIgnoredTemplatesDialog(){
        LinearLayout listCol=new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        listCol.setPadding(dp(12),dp(10),dp(12),dp(10));

        ScrollView scroll=new ScrollView(this);
        scroll.setBackground(new AeroUi.GlassDrawable(dp(14),true));
        scroll.addView(listCol,new FrameLayout.LayoutParams(-1,-2));
        int maxH=Math.round(getResources().getDisplayMetrics().heightPixels*0.36f);
        LinearLayout contentWrap=new LinearLayout(this);
        contentWrap.addView(scroll,new LinearLayout.LayoutParams(-1,maxH));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton clearBtn=new AeroUi.GelButton(this,"清空",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13.5f);
        AeroUi.GelButton closeBtn=new AeroUi.GelButton(this,"关闭",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14f);
        footer.addView(clearBtn,new LinearLayout.LayoutParams(0,dp(42),1));
        footer.addView(hSpace(10));
        footer.addView(closeBtn,new LinearLayout.LayoutParams(0,dp(42),1.2f));

        Dialog d=buildAeroDialog("同款模版 · 忽略名单","永久保存",contentWrap,footer);

        Runnable[] rebuild=new Runnable[1];
        rebuild[0]=()->{
            listCol.removeAllViews();
            List<String> items=State.ignoredTemplates(this);
            if(items.isEmpty()){
                TextView empty=tv("暂无忽略模版\n\n运行中遇到视频/动效或异常模版时，会自动拦截并永久加入这里。",13f,SUB,cnFont,false);
                empty.setLineSpacing(dp(4),1f);
                empty.setPadding(dp(6),dp(16),dp(6),dp(16));
                listCol.addView(empty);
            }else{
                for(int i=0;i<items.size();i++){
                    String item=items.get(i);
                    LinearLayout row=new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(10),dp(8),dp(8),dp(8));
                    row.setBackground(new AeroUi.GlassDrawable(dp(11),false));
                    TextView label=tv(item,13.5f,INK,cnFont,true);
                    row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                    AeroUi.GelButton rm=new AeroUi.GelButton(this,"移出",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(12f);
                    rm.setOnClickListener(v->{
                        State.removeIgnoredTemplate(this,item);
                        rebuild[0].run();
                        update();
                    });
                    row.addView(rm,new LinearLayout.LayoutParams(dp(58),dp(30)));
                    listCol.addView(row,new LinearLayout.LayoutParams(-1,-2));
                    if(i+1<items.size())addGap(listCol,7);
                }
            }
        };
        rebuild[0].run();

        final boolean[] armed={false};
        final Runnable resetClear=()->{
            armed[0]=false;
            clearBtn.setLabelAndStyle("清空",AeroUi.GelButton.STYLE_SILVER);
        };
        clearBtn.setOnClickListener(v->{
            if(State.ignoredTemplates(this).isEmpty())return;
            if(!armed[0]){
                armed[0]=true;
                clearBtn.setLabelAndStyle("再点确认",AeroUi.GelButton.STYLE_DIM_CONFIRM);
                handler.removeCallbacks(resetClear);
                handler.postDelayed(resetClear,4000);
            }else{
                handler.removeCallbacks(resetClear);
                State.clearIgnoredTemplates(this);
                rebuild[0].run();
                update();
                resetClear.run();
                Toast.makeText(this,"忽略名单已清空",Toast.LENGTH_SHORT).show();
            }
        });
        closeBtn.setOnClickListener(v->d.dismiss());
        d.setOnDismissListener(dialog->handler.removeCallbacks(resetClear));
        d.show();
    }

    private void addGap(LinearLayout parent,float dpVal){
        parent.addView(new Space(this),new LinearLayout.LayoutParams(1,dp(dpVal)));
    }
    private View hSpace(float dpVal){
        View s=new Space(this);s.setLayoutParams(new LinearLayout.LayoutParams(dp(dpVal),1));return s;
    }

    private void toggleSkill(String id){
        if(TaskService.current!=null&&TaskService.current.running)return;
        boolean cur=State.prefs(this).getBoolean("selected_"+id,Rules.defaultSelected(id));
        State.prefs(this).edit().putBoolean("selected_"+id,!cur).apply();
        update();
    }

    private void openTimePicker(){
        new TimePickerDialog(this,(picker,h,m)->{
            State.prefs(this).edit().putInt("hour",h).putInt("minute",m).apply();
            Schedule.set(this);update();
        },State.prefs(this).getInt("hour",9),State.prefs(this).getInt("minute",0),true).show();
    }

    private void triggerTestAlarm(){
        PendingIntent pi=PendingIntent.getBroadcast(this,4,new Intent(this,TaskReceiver.class).setAction(TaskReceiver.TEST),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        Schedule.setAlarm(this,System.currentTimeMillis()+30000,pi);
        State.log(this,"已设置30秒定时检查");
        Toast.makeText(this,"30秒后自动打开元宝核对进度",Toast.LENGTH_LONG).show();
    }

    private Dialog buildAeroDialog(String titleText,String badgeText,View contentView,LinearLayout footer){
        Dialog d=new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18),dp(16),dp(18),dp(16));
        card.setBackground(new AeroUi.GlassDrawable(dp(22),false).setDense(true));

        LinearLayout header=new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=tv(titleText,18.5f,INK,cnFont,true);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        if(badgeText!=null&&!badgeText.isEmpty()){
            TextView badge=tv(badgeText,11f,SUB,cnFont,false);
            badge.setPadding(dp(10),dp(3),dp(10),dp(3));
            badge.setBackground(new AeroUi.GlassDrawable(dp(10),true));
            header.addView(badge);
        }
        card.addView(header,new LinearLayout.LayoutParams(-1,-2));
        addGap(card,12);

        card.addView(contentView,new LinearLayout.LayoutParams(-1,-2));
        addGap(card,14);
        card.addView(footer,new LinearLayout.LayoutParams(-1,-2));

        FrameLayout wrap=new FrameLayout(this);
        wrap.setPadding(dp(22),dp(20),dp(22),dp(20));
        wrap.addView(card,new FrameLayout.LayoutParams(-1,-2));
        d.setContentView(wrap);
        Window w=d.getWindow();
        if(w!=null){
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            w.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.32f);
        }
        return d;
    }

    private void handleRunAction(){
        if(TaskService.current!=null&&TaskService.current.running)return;
        if(!Accounts.isDualSwitchEnabled(this)&&State.isTodayAllCompleted(this)&&State.isCloneAllCompleted(this)){
            boolean mightRedeem=false;
            if(State.isAutoRedeemEnabled(this)){
                List<MallCatalog.Item> picked=MallCatalog.sortedForRedeem(State.redeemItems(this));
                int pts=State.lastPoints(this);
                String todayRedeem=State.lastRedeemSummary(this);
                boolean doneForToday=todayRedeem.contains("无可兑项")||todayRedeem.contains("积分不足")||(todayRedeem.contains("已达上限")&&!todayRedeem.contains("可兑换"));
                if(!doneForToday&&!picked.isEmpty()&&(pts<0||pts>=picked.get(0).cost)){
                    mightRedeem=true;
                }
            }
            if(!mightRedeem){
                LinearLayout box=new LinearLayout(this);
                box.setPadding(dp(16),dp(18),dp(16),dp(18));
                box.setBackground(new AeroUi.GlassDrawable(dp(14),true));
                TextView msg=tv("已经完成了，不要再点我了！",16f,INK,cnFont,true);
                msg.setGravity(Gravity.CENTER);
                box.addView(msg,new LinearLayout.LayoutParams(-1,-2));

                LinearLayout footer=new LinearLayout(this);
                footer.setOrientation(LinearLayout.HORIZONTAL);
                AeroUi.GelButton forceBtn=new AeroUi.GelButton(this,"硬要重跑",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
                AeroUi.GelButton okBtn=new AeroUi.GelButton(this,"好吧",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14.5f);
                footer.addView(forceBtn,new LinearLayout.LayoutParams(0,dp(42),1));
                footer.addView(hSpace(10));
                footer.addView(okBtn,new LinearLayout.LayoutParams(0,dp(42),1.2f));

                Dialog d=buildAeroDialog("今日已完成","已核验",box,footer);
                okBtn.setOnClickListener(v->d.dismiss());
                forceBtn.setOnClickListener(v->{d.dismiss();start(false);});
                d.show();
                return;
            }
        }
        start(false);
    }

    private void handleCheckProgress(){
        if(TaskService.current!=null&&TaskService.current.running)return;
        if(State.isTodayAllCompleted(this)&&State.isCloneAllCompleted(this)){
            LinearLayout box=new LinearLayout(this);
            box.setPadding(dp(16),dp(18),dp(16),dp(18));
            box.setBackground(new AeroUi.GlassDrawable(dp(14),true));
            TextView msg=tv("已经完成了，不要再点我了！",16f,INK,cnFont,true);
            msg.setGravity(Gravity.CENTER);
            box.addView(msg,new LinearLayout.LayoutParams(-1,-2));

            LinearLayout footer=new LinearLayout(this);
            footer.setOrientation(LinearLayout.HORIZONTAL);
            AeroUi.GelButton forceBtn=new AeroUi.GelButton(this,"硬要重查",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
            AeroUi.GelButton okBtn=new AeroUi.GelButton(this,"好吧",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14.5f);
            footer.addView(forceBtn,new LinearLayout.LayoutParams(0,dp(42),1));
            footer.addView(hSpace(10));
            footer.addView(okBtn,new LinearLayout.LayoutParams(0,dp(42),1.2f));

            Dialog d=buildAeroDialog("今日已完成","已核验",box,footer);
            okBtn.setOnClickListener(v->d.dismiss());
            forceBtn.setOnClickListener(v->{d.dismiss();start(true);});
            d.show();
            return;
        }
        start(true);
    }

    void start(boolean checkOnly){
        if(TaskService.current==null){
            Toast.makeText(this,"请先点右上角开启无障碍服务",Toast.LENGTH_LONG).show();
            return;
        }
        TaskService.current.startTasks(checkOnly,false);
        update();
    }

    private boolean isBatteryWhitelisted(){
        try{
            PowerManager pm=getSystemService(PowerManager.class);
            return pm!=null&&pm.isIgnoringBatteryOptimizations(getPackageName());
        }catch(Exception e){return false;}
    }

    private void showHealthDialog(){
        boolean accOk=TaskService.current!=null;
        boolean batOk=isBatteryWhitelisted();
        boolean ovOk=OverlayNotice.hasPermission(this);
        boolean ovRequired=Accounts.isDualSwitchEnabled(this);
        boolean allOk=accOk&&batOk&&(!ovRequired||ovOk);

        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(14),dp(14),dp(14));
        box.setBackground(new AeroUi.GlassDrawable(dp(14),true));

        box.addView(healthRow("无障碍服务",accOk?"已连接 · 正常":"未开启 · 无法自动点击",accOk));
        addGap(box,10);
        box.addView(healthRow("后台省电白名单",batOk?"已放行 · 正常":"受省电限制 · 定时易被杀",batOk));
        addGap(box,10);
        box.addView(healthRow("悬浮窗提醒权限",ovOk?"已允许 · 授权时浮窗提醒":(ovRequired?"未开启 · 双号切换建议开启":"未开启（单号模式可选）"),ovOk||!ovRequired));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        Dialog[] holder=new Dialog[1];

        if(allOk&&ovOk){
            AeroUi.GelButton okBtn=new AeroUi.GelButton(this,"状态完美",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14.5f);
            okBtn.setOnClickListener(v->{if(holder[0]!=null)holder[0].dismiss();});
            footer.addView(okBtn,new LinearLayout.LayoutParams(-1,dp(42)));
        }else{
            if(!accOk){
                AeroUi.GelButton fixAcc=new AeroUi.GelButton(this,"无障碍",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(13f);
                fixAcc.setOnClickListener(v->{if(holder[0]!=null)holder[0].dismiss();startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));});
                footer.addView(fixAcc,new LinearLayout.LayoutParams(0,dp(42),1));
                footer.addView(hSpace(6));
            }
            if(!batOk){
                AeroUi.GelButton fixBat=new AeroUi.GelButton(this,"省电",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(13f);
                fixBat.setOnClickListener(v->{
                    if(holder[0]!=null)holder[0].dismiss();
                    try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
                    catch(Exception e){startActivity(new Intent(Settings.ACTION_SETTINGS));}
                });
                footer.addView(fixBat,new LinearLayout.LayoutParams(0,dp(42),1));
                footer.addView(hSpace(6));
            }
            if(!ovOk){
                AeroUi.GelButton fixOv=new AeroUi.GelButton(this,"悬浮窗",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(13f);
                fixOv.setOnClickListener(v->{if(holder[0]!=null)holder[0].dismiss();openOverlaySettings();});
                footer.addView(fixOv,new LinearLayout.LayoutParams(0,dp(42),1));
                footer.addView(hSpace(6));
            }
            AeroUi.GelButton closeBtn=new AeroUi.GelButton(this,"关闭",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13f);
            closeBtn.setOnClickListener(v->{if(holder[0]!=null)holder[0].dismiss();});
            footer.addView(closeBtn,new LinearLayout.LayoutParams(0,dp(42),0.8f));
        }

        holder[0]=buildAeroDialog("运行环境自检",allOk?"状态正常":"待处理",box,footer);
        holder[0].show();
    }

    private int currentVersionCode(){
        try{
            android.content.pm.PackageInfo pi=getPackageManager().getPackageInfo(getPackageName(),0);
            return Build.VERSION.SDK_INT>=28?(int)pi.getLongVersionCode():pi.versionCode;
        }catch(Exception ignored){return 0;}
    }

    private void maybeShowAutoFaq(){
        if(isFinishing()||isDestroyed())return;
        if(TaskService.current!=null&&TaskService.current.running)return;
        if(getIntent()!=null&&getIntent().getBooleanExtra("launch_target",false))return;
        if(State.prefs(this).getBoolean("report_pending",false))return;
        if((reportDialog!=null&&reportDialog.isShowing())
                ||(bindDialog!=null&&bindDialog.isShowing())
                ||(updateDialog!=null&&updateDialog.isShowing())
                ||(faqDialog!=null&&faqDialog.isShowing()))return;
        int curVer=currentVersionCode();
        int seenVer=State.prefs(this).getInt("faq_seen_ver",0);
        boolean neverAuto=State.prefs(this).getBoolean("faq_never_auto",false);
        if(!Rules.shouldAutoShowFaq(curVer,seenVer,neverAuto))return;
        showFaqDialog(true);
    }

    private void showFaqDialog(boolean autoPrompt){
        if(faqDialog!=null&&faqDialog.isShowing())faqDialog.dismiss();
        ScrollView sv=new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list=new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);

        String[][] items={
            {"Q：元宝应该保持什么版本？测试版能用吗？",
             "A：建议将腾讯元宝保持在与手机应用商店正式版同步的版本。本助手主要基于元宝正式版开发与维护，测试版和灰测新界面变动频繁、不够稳定，可能会出现识别或点击异常。"},
            {"Q：「体验功能」任务失败或卡住怎么办？",
             "A：目前「体验功能」每日轮换的功能类型很多、界面按钮不固定，作者只有一个灰测账号，无法一次性测完所有体验功能，因此目前仍存在不少适配问题。新版已默认关闭该项；如果手动开启后遇到异常，建议先关闭「体验功能」选项，等待后续更新适配。"},
            {"Q：为什么每天重新打开后，无障碍服务会自动关闭？",
             "A：部分机型在后台长时间休眠或跨天后会被系统回收无障碍服务，这是一个已知问题，将在后续版本重点排查修复。目前遇到自动关闭时，请先点主页最下方「系统权限」重新开启后再运行。"},
            {"Q：跳转设置后，找不到「无障碍」在哪 / 开关是灰色的？",
             "A：不同品牌手机对「无障碍」的叫法不一样（例如有的叫「辅助功能」「便捷辅助」「快捷与辅助」），本应用通常在里面的「已下载的应用 / 已安装的服务」里。如果遇到提示「受限制的设置」导致开关发灰，请到桌面长按本应用图标 → 应用信息 → 右上角三个点（或页面最底部）→ 开启「允许受限制的设置」后再回来开启。具体路径建议搜索一下自己手机型号的无障碍开启方法。"},
            {"Q：定时任务没触发，或者运行时被后台杀掉？",
             "A：请先在主页「定时任务」打开开关，再到最下方「系统权限」里把后台省电白名单设为「无限制」。小米/红米澎湃 OS 建议额外在应用信息 → 其他权限中打开「后台弹出界面」。"},
            {"Q：遇到卡住或某机型识别异常，怎么反馈？",
             "A：点击主页「运行记录 → 复制 → 复制最近一次运行记录」，把日志发给开发者或在 GitHub 提 Issue，就能快速定位并适配。"}
        };
        for(int i=0;i<items.length;i++){
            if(i>0)addGap(list,10);
            LinearLayout qa=new LinearLayout(this);
            qa.setOrientation(LinearLayout.VERTICAL);
            qa.setPadding(dp(14),dp(12),dp(14),dp(12));
            qa.setBackground(new AeroUi.GlassDrawable(dp(14),true));
            TextView qTv=tv(items[i][0],13.8f,INK,cnFont,true);
            qTv.setLineSpacing(dp(2.5f),1f);
            qa.addView(qTv);
            addGap(qa,6);
            TextView aTv=tv(items[i][1],12.5f,SUB,cnFont,false);
            aTv.setLineSpacing(dp(3),1f);
            qa.addView(aTv);
            list.addView(qa,new LinearLayout.LayoutParams(-1,-2));
        }
        sv.addView(list,new FrameLayout.LayoutParams(-1,-2));

        LinearLayout wrap=new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int maxH=Math.round(getResources().getDisplayMetrics().heightPixels*(autoPrompt?0.50f:0.54f));
        wrap.addView(sv,new LinearLayout.LayoutParams(-1,maxH));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.VERTICAL);
        if(autoPrompt){
            State.prefs(this).edit().putInt("faq_seen_ver",currentVersionCode()).apply();
            LinearLayout checkRow=new LinearLayout(this);
            checkRow.setOrientation(LinearLayout.HORIZONTAL);
            checkRow.setGravity(Gravity.CENTER_VERTICAL);
            checkRow.setPadding(dp(2),dp(0),dp(2),dp(10));
            AeroUi.CheckBadge cb=new AeroUi.CheckBadge(this);
            cb.setChecked(false);
            checkRow.addView(cb,new LinearLayout.LayoutParams(dp(20),dp(20)));
            checkRow.addView(hSpace(8));
            TextView tip=tv("以后不再自动提醒",13f,SUB,cnFont,false);
            checkRow.addView(tip,new LinearLayout.LayoutParams(-2,-2));
            boolean[] never={false};
            checkRow.setOnClickListener(v->{
                never[0]=!never[0];
                cb.setChecked(never[0]);
                State.prefs(this).edit().putBoolean("faq_never_auto",never[0]).apply();
            });
            footer.addView(checkRow,new LinearLayout.LayoutParams(-1,-2));
        }
        AeroUi.GelButton closeBtn=new AeroUi.GelButton(this,"我知道了",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14.5f);
        footer.addView(closeBtn,new LinearLayout.LayoutParams(-1,dp(42)));

        faqDialog=buildAeroDialog("常见问题（持续更新）","Q&A",wrap,footer);
        closeBtn.setOnClickListener(v->faqDialog.dismiss());
        faqDialog.show();
    }

    private View healthRow(String name,String desc,boolean ok){
        LinearLayout row=new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        LinearLayout top=new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView dot=tv("●",13f,ok?0xFF10985C:0xFFD92B24,cnFont,true);
        TextView title=tv(name,15f,INK,cnFont,true);
        title.setPadding(dp(8),0,0,0);
        top.addView(dot);
        top.addView(title);
        row.addView(top);
        TextView sub=tv(desc,12.5f,ok?SUB:0xFFB02520,cnFont,false);
        sub.setPadding(dp(20),dp(2),0,0);
        row.addView(sub);
        return row;
    }

    // ==================== Live State Sync ====================

    void update(){
        if(statusPill==null)return;
        int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if(greetingTv!=null)greetingTv.setText(MallCatalog.greetingForHour(hour));
        if(dateTv!=null)dateTv.setText(new SimpleDateFormat("M月d日",Locale.CHINA).format(new Date()));

        String acct=Accounts.activeId(this);
        Accounts.Profile activeProf=Accounts.get(this,acct);
        if(activeAcctBadge!=null){
            if(activeProf!=null){
                activeAcctBadge.setText(activeProf.providerLabel()+" · "+activeProf.nickname);
                activeAcctBadge.setVisibility(View.VISIBLE);
            }else activeAcctBadge.setVisibility(View.GONE);
        }

        boolean connected=TaskService.current!=null;
        boolean busy=connected&&TaskService.current.running;
        boolean batOk=isBatteryWhitelisted();
        boolean ovOk=OverlayNotice.hasPermission(this);
        boolean healthy=connected&&batOk&&(!Accounts.isDualSwitchEnabled(this)||ovOk);
        statusPill.setStatus(healthy,busy);

        int doneCount=0,activeTotal=0;
        int[] dotStates=new int[Rules.IDS.length];
        for(int i=0;i<Rules.IDS.length;i++){
            String id=Rules.IDS[i];
            boolean sel=State.prefs(this).getBoolean("selected_"+id,Rules.defaultSelected(id));
            if(badges[i]!=null)badges[i].setChecked(sel);
            if(cardBgs[i]!=null)cardBgs[i].setDimmed(!sel);

            String raw=State.taskDetail(State.taskValue(this,acct,id));

            if(!sel){
                dotStates[i]=0;
                if(taskStatus[i]!=null)taskStatus[i].setText("已停用");
                if(taskBars[i]!=null)taskBars[i].setProgress(0f,false);
                continue;
            }
            if(raw.startsWith("今日无此任务")){
                dotStates[i]=0;
                if(taskStatus[i]!=null)taskStatus[i].setText("未上架");
                if(taskBars[i]!=null)taskBars[i].setProgress(0f,false);
                continue;
            }
            activeTotal++;
            if(State.isTaskCompletedValue(raw)){
                doneCount++;
                dotStates[i]=2;
                if(taskStatus[i]!=null)taskStatus[i].setText("已完成");
                if(taskBars[i]!=null)taskBars[i].setProgress(1f,true);
            }else{
                int[] p=Rules.progressOrNull(raw);
                if(p!=null){
                    dotStates[i]=1;
                    if(taskStatus[i]!=null)taskStatus[i].setText(p[0]+"/"+p[1]);
                    if(taskBars[i]!=null)taskBars[i].setProgress((float)p[0]/p[1],true);
                }else{
                    dotStates[i]=1;
                    if(taskStatus[i]!=null)taskStatus[i].setText(raw.length()>8?raw.substring(0,8)+"…":raw);
                    if(taskBars[i]!=null)taskBars[i].setProgress(0f,true);
                }
            }
        }

        int totalDisplay=Math.max(1,activeTotal);
        if(deckGauge!=null)deckGauge.setProgress(doneCount,totalDisplay,busy?"运行中…":"今日进度");
        if(deckDots!=null)deckDots.setStates(dotStates);
        if(deckRunBtn!=null)deckRunBtn.setLabelAndStyle(busy?"停止":"运行",busy?AeroUi.GelButton.STYLE_STOP:AeroUi.GelButton.STYLE_EMERALD);
        if(deckHeroSub!=null){
            if(busy)deckHeroSub.setText("正在执行今日任务…");
            else if(activeTotal>0&&doneCount==activeTotal)deckHeroSub.setText("今日 "+doneCount+"/"+activeTotal+" 项已全部完成");
            else deckHeroSub.setText("已完成 "+doneCount+" / "+totalDisplay+" 项任务");
        }

        if(detailGauge!=null)detailGauge.setProgress(doneCount,totalDisplay,busy?"运行中…":"今日进度");
        if(detailRunBtn!=null)detailRunBtn.setLabelAndStyle(busy?"停止":"运行",busy?AeroUi.GelButton.STYLE_STOP:AeroUi.GelButton.STYLE_EMERALD);
        if(detailCheckBtn!=null){
            detailCheckBtn.setEnabled(!busy);
            detailCheckBtn.setLabelAndStyle(busy&&TaskService.current.checking?"检查中…":"查进度",AeroUi.GelButton.STYLE_SILVER);
        }
        if(templateChevron!=null)templateChevron.setCount(State.ignoredTemplates(this).size());

        int h=State.prefs(this).getInt("hour",9),m=State.prefs(this).getInt("minute",0);
        String timeStr=String.format(Locale.US,"%02d:%02d",h,m);
        boolean autoOn=State.prefs(this).getBoolean("auto",false);
        if(deckClockTv!=null)deckClockTv.setText(timeStr);
        if(deckAutoSwitch!=null)deckAutoSwitch.setChecked(autoOn);
        if(deckSchedSub!=null)deckSchedSub.setText(autoOn?"每日自动执行":"默认关闭 · 手动运行");
        if(deckSysSub!=null){
            if(healthy)deckSysSub.setText("权限就绪 · 点击检查更新或调整设置");
            else if(!connected)deckSysSub.setText("无障碍未开启 · 点击前往配置");
            else if(!batOk)deckSysSub.setText("省电白名单未放行 · 点击前往配置");
            else deckSysSub.setText("悬浮窗未允许 · 点击前往配置");
        }
        if(detailClockTv!=null)detailClockTv.setText(timeStr);
        if(detailAutoSwitch!=null)detailAutoSwitch.setChecked(autoOn);
        if(detailClockHint!=null)detailClockHint.setText(autoOn?"点击时间修改":"定时开关已关闭");
        if(detailAccSub!=null)detailAccSub.setText(connected?"已连接 · 正常运行":"未开启 · 无法自动操作");
        if(detailBatSub!=null)detailBatSub.setText(batOk?"已放行 · 定时可靠":"受省电限制 · 易被后台杀掉");
        if(detailOverlaySub!=null)detailOverlaySub.setText(ovOk?"已允许 · 首次授权时浮窗提醒":"未开启 · 双号切换授权时建议开启");

        boolean redeemOn=State.isAutoRedeemEnabled(this);
        List<MallCatalog.Item> picked=MallCatalog.sortedForRedeem(State.redeemItems(this));
        int lastPts=State.lastPoints(this);
        if(deckRedeemSwitch!=null)deckRedeemSwitch.setChecked(redeemOn);
        if(detailRedeemSwitch!=null)detailRedeemSwitch.setChecked(redeemOn);
        if(deckPointsBadge!=null){
            if(lastPts>=0){
                deckPointsBadge.setText(lastPts+" 积分");
                deckPointsBadge.setVisibility(View.VISIBLE);
            }else deckPointsBadge.setVisibility(View.GONE);
        }
        String redeemDesc;
        if(picked.isEmpty()){
            redeemDesc=redeemOn?"已开启 · 尚未选择兑换商品":"点开按应用勾选想要兑换的奖品";
        }else{
            String minStr=MallCatalog.formatCost(picked.get(0).cost);
            redeemDesc=(redeemOn?"任务后自动兑换 · ":"已暂关 · ")+"已选 "+picked.size()+" 项（最低 "+minStr+"）";
        }
        if(deckRedeemSub!=null)deckRedeemSub.setText(redeemDesc);
        if(detailRedeemSummaryTv!=null){
            String ptsPrefix=lastPts>=0?"最近余额 "+lastPts+" 积分 · ":"";
            detailRedeemSummaryTv.setText(ptsPrefix+(picked.isEmpty()?"未选择商品":"已选 "+picked.size()+" 项，按低价优先"));
        }

        String fullLog=State.readLogs(this);
        if(deckLogPreview!=null){
            String[] lines=fullLog.split("\n");
            String latest="";
            for(int i=lines.length-1;i>=0;i--){
                String ln=lines[i].trim();
                if(!ln.isEmpty()&&!ln.startsWith("──")){latest=ln;break;}
            }
            deckLogPreview.setText(latest.isEmpty()?"暂无运行记录":latest);
        }
        if(detailLogTv!=null&&!fullLog.equals(detailLogTv.getText().toString())){
            detailLogTv.setText(fullLog);
        }

        if(activeTab==TAB_MINE)refreshMineCards(false);
    }

    void launchTarget(){
        if(!getIntent().getBooleanExtra("launch_target",false))return;
        getIntent().removeExtra("launch_target");
        if(TaskService.current==null||!TaskService.current.running||TaskService.current.cancelled)return;
        if(!State.unlocked(this))return;
        try{
            Intent launch=getPackageManager().getLaunchIntentForPackage(Engine.TARGET);
            if(launch==null)throw new IllegalStateException("没有安装元宝 App");
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            State.log(this,"启动元宝：从助手前台打开");startActivity(launch);
        }catch(Exception e){State.log(this,"元宝启动失败："+e.getMessage());}
    }

    @Override protected void onResume(){
        super.onResume();
        updateForeground=true;
        openDownloadIntent(getIntent());
        handler.post(refresh);
        handler.post(this::showReport);
        handler.post(this::showBindNoticeIfNeeded);
        handler.postDelayed(this::launchTarget,350);
    }
    @Override protected void onPause(){updateForeground=false;handler.removeCallbacks(refresh);super.onPause();}
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        setIntent(intent);
        openDownloadIntent(intent);
        if(intent.getBooleanExtra("show_result",false))handler.post(this::showReport);
        handler.post(this::showBindNoticeIfNeeded);
        handler.postDelayed(this::launchTarget,350);
    }

    void showBindNoticeIfNeeded(){
        String item=State.pendingBindNotice(this);
        if(item==null||item.isEmpty())return;
        if(TaskService.current!=null&&TaskService.current.running)return;
        State.clearPendingBindNotice(this);
        if(bindDialog!=null&&bindDialog.isShowing())bindDialog.dismiss();

        LinearLayout box=new LinearLayout(this);
        box.setPadding(dp(14),dp(14),dp(14),dp(14));
        box.setBackground(new AeroUi.GlassDrawable(dp(14),true));
        TextView msg=tv("兑换「"+item+"」时检测到需要先绑定对应账号（如 QQ / 手机号），助手无法代替完成首次绑定。\n\n请先打开元宝 → 成长中心（旧版为福利中心） → 奖品记录，手动完成一次绑定后再使用自动兑换。",13.5f,INK,cnFont,false);
        msg.setLineSpacing(dp(4),1f);
        box.addView(msg,new LinearLayout.LayoutParams(-1,-2));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton openBtn=new AeroUi.GelButton(this,"打开元宝",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14f);
        AeroUi.GelButton okBtn=new AeroUi.GelButton(this,"知道了",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(14f);
        footer.addView(okBtn,new LinearLayout.LayoutParams(0,dp(42),1));
        footer.addView(hSpace(10));
        footer.addView(openBtn,new LinearLayout.LayoutParams(0,dp(42),1.2f));

        bindDialog=buildAeroDialog("需要手动绑定账号","提醒",box,footer);
        okBtn.setOnClickListener(v->bindDialog.dismiss());
        openBtn.setOnClickListener(v->{
            bindDialog.dismiss();
            try{
                Intent launch=getPackageManager().getLaunchIntentForPackage(Engine.TARGET);
                if(launch!=null)startActivity(launch);
            }catch(Exception ignored){}
        });
        bindDialog.show();
    }

    void showReport(){
        if(!State.prefs(this).getBoolean("report_pending",false))return;
        if(TaskService.current!=null&&TaskService.current.running)return;
        update();String title=State.prefs(this).getString("report_title","运行结果");
        String bodyText=State.prefs(this).getString("report_body",State.report(this));
        getIntent().removeExtra("show_result");
        if(reportDialog!=null&&reportDialog.isShowing())reportDialog.dismiss();

        TextView msg=tv(bodyText,14f,INK,cnFont,false);
        msg.setLineSpacing(dp(4),1f);
        msg.setPadding(dp(14),dp(14),dp(14),dp(14));
        ScrollView scroll=new ScrollView(this);
        scroll.setBackground(new AeroUi.GlassDrawable(dp(14),true));
        scroll.addView(msg,new FrameLayout.LayoutParams(-1,-2));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        AeroUi.GelButton okBtn=new AeroUi.GelButton(this,"知道了",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(15f);
        footer.addView(okBtn,new LinearLayout.LayoutParams(-1,dp(44)));

        reportDialog=buildAeroDialog(title,null,scroll,footer);
        okBtn.setOnClickListener(v->reportDialog.dismiss());
        reportDialog.show();
        State.prefs(this).edit().putBoolean("report_pending",false).apply();
        State.log(this,"结果报告已显示："+title);
    }

    private boolean updateForeground;
    private Dialog updateDialog;
    private void openDownloadIntent(Intent intent){
        if(!UpdateService.OPEN.equals(intent.getAction()))return;
        intent.setAction(null);
        handler.post(()->checkForUpdates(false));
    }

    private int updateRequest;
    private boolean manualCheck;

    private void checkForUpdates(boolean silent){
        checkForUpdates(silent,false);
    }

    private void checkForUpdates(boolean silent,boolean refreshRemote){
        if(isFinishing() || isDestroyed() || (updateDialog!=null && updateDialog.isShowing()))return;
        if(manualCheck)return;
        UpdateService.Job running=UpdateService.running();
        if(running!=null){
            if(!silent)showUpdateDialog(running.release,running.previous,running);
            return;
        }
        int request=++updateRequest;
        manualCheck=!silent;
        if(silent || refreshRemote){
            queryRelease(request,silent);
        }else{
            resolveRelease(request,false,null,null,false);
        }
    }

    private void queryRelease(int request,boolean silent){
        if(!silent)Toast.makeText(this,"正在检查 GitHub 新版本…",Toast.LENGTH_SHORT).show();
        Updater.checkAsync(this,silent,(remote,error)->{
            if(request!=updateRequest || isFinishing() || isDestroyed())return;
            if(silent && (error!=null || remote==null || !remote.hasUpdate))return;
            resolveRelease(request,silent,remote,error,true);
        });
    }

    private void resolveRelease(int request,boolean silent,Updater.ReleaseInfo remote,String error,boolean queried){
        UpdateCache cache=new UpdateCache(ApkFileProvider.updateApkFile(this));
        String installed=Updater.currentVersion(this);
        new Thread(()->{
            Updater.ReleaseInfo restored=null;
            try{
                synchronized(UpdateCache.class){
                    if(UpdateService.running()==null){
                        restored=cache.restore(installed);
                        if(restored==null && remote!=null && remote.hasUpdate && cache.matches(remote)){
                            cache.prepare(remote);
                            cache.promote();
                            restored=remote;
                        }
                    }
                }
            }catch(java.io.IOException e){android.util.Log.w("YuanbaoUpdate","无法读取缓存安装包记录");}
            final Updater.ReleaseInfo local=restored;
            handler.post(()->{
                if(request!=updateRequest || isFinishing() || isDestroyed())return;
                if(!queried && local==null && UpdateService.running()==null){
                    queryRelease(request,false);
                    return;
                }
                manualCheck=false;
                UpdateService.Job running=UpdateService.running();
                if(running!=null){
                    if(!silent)showUpdateDialog(running.release,running.previous,running);
                }else if(UpdateCache.newerAvailable(remote,local)){
                    if(local!=null && (remote.apkUrl.isEmpty() || remote.size<=0 || !remote.sha.matches("[a-fA-F0-9]{64}"))){
                        if(!silent){
                            Toast.makeText(this,remote.tag+" 安装包暂未就绪，已保留本地版本",Toast.LENGTH_LONG).show();
                            showUpdateDialog(local,local,null);
                        }
                    }else showUpdateDialog(remote,local,null);
                }else if(!silent){
                    if(local!=null){
                        if(queried)Toast.makeText(this,error!=null?error+"，仍可安装本地版本":"没有比本地安装包更新的版本",Toast.LENGTH_LONG).show();
                        showUpdateDialog(local,local,null);
                    }else Toast.makeText(this,error!=null?error:"当前已是最新版本（v"+installed+"）",Toast.LENGTH_LONG).show();
                }
            });
        },"update-cache-check").start();
    }

    private void showUpdateDialog(Updater.ReleaseInfo info,Updater.ReleaseInfo local,UpdateService.Job running){
        if(updateDialog!=null && updateDialog.isShowing())return;
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14),dp(14),dp(14),dp(14));
        box.setBackground(new AeroUi.GlassDrawable(dp(14),true));

        String body=info.notes.isEmpty()?"包含最新稳定性优化与功能改进。":info.notes;
        TextView msg=tv(body,13.5f,INK,cnFont,false);
        msg.setLineSpacing(dp(4),1f);
        ScrollView sc=new ScrollView(this);
        sc.addView(msg,new FrameLayout.LayoutParams(-1,-2));
        int maxH=Math.round(getResources().getDisplayMetrics().heightPixels*0.30f);
        box.addView(sc,new LinearLayout.LayoutParams(-1,Math.min(maxH,dp(180))));

        TextView progTv=tv("",12f,0xFF0E6856,numFont,true);
        progTv.setPadding(0,dp(8),0,0);
        progTv.setVisibility(View.GONE);
        box.addView(progTv);

        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        bar.setVisibility(View.GONE);
        box.addView(bar,new LinearLayout.LayoutParams(-1,dp(12)));

        LinearLayout footer=new LinearLayout(this);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        Dialog[] holder=new Dialog[1];

        AeroUi.GelButton webBtn=new AeroUi.GelButton(this,"浏览器",AeroUi.GelButton.STYLE_SILVER,cnFont).setTextSp(13.5f);
        AeroUi.GelButton dlBtn=new AeroUi.GelButton(this,"立即更新",AeroUi.GelButton.STYLE_EMERALD,cnFont).setTextSp(14f);
        class DownloadView implements Runnable {
            UpdateService.Job job=running;
            boolean autoInstall,showingCancel,cancelTouch;
            Updater.ReleaseInfo ready=local;
            boolean verifying;
            boolean readyToInstall(){return ready!=null && ready.tag.equals(info.tag);}
            void showReady(){
                progTv.setVisibility(View.VISIBLE);
                progTv.setText("本地 "+ready.tag+" 安装包已就绪 · SHA-256 校验通过");
                webBtn.setLabelAndStyle("重新检查",AeroUi.GelButton.STYLE_SILVER);
                dlBtn.setLabelAndStyle("立即安装",AeroUi.GelButton.STYLE_EMERALD);
            }
            void install(){
                if(verifying || ready==null)return;
                verifying=true;
                autoInstall=false;
                Updater.ReleaseInfo expected=ready;
                UpdateCache cache=new UpdateCache(ApkFileProvider.updateApkFile(MainActivity.this));
                new Thread(()->{
                    boolean verified=false;
                    try{verified=cache.matches(expected);}catch(java.io.IOException ignored){}
                    final boolean valid=verified;
                    handler.post(()->{
                        verifying=false;
                        if(isFinishing() || isDestroyed() || !holder[0].isShowing() || !updateForeground)return;
                        if(UpdateService.running()!=null)return;
                        holder[0].dismiss();
                        if(valid){
                            getSystemService(android.app.NotificationManager.class).cancel(UpdateService.NOTICE);
                            Updater.launchInstaller(MainActivity.this);
                        }else{
                            Toast.makeText(MainActivity.this,"本地安装包已失效，正在重新检查",Toast.LENGTH_SHORT).show();
                            checkForUpdates(false,true);
                        }
                    });
                },"update-install-check").start();
            }
            public void run(){
                handler.removeCallbacks(this);
                if(isFinishing() || isDestroyed() || !holder[0].isShowing() || job==null)return;
                progTv.setVisibility(View.VISIBLE);
                if(job.finished){
                    showingCancel=false;
                    bar.setVisibility(View.GONE);
                    webBtn.setLabelAndStyle("浏览器",AeroUi.GelButton.STYLE_SILVER);
                    if(job.error==null){
                        ready=job.release;
                        showReady();
                        if(autoInstall && updateForeground && hasWindowFocusForUpdate())install();
                    }else{
                        progTv.setText(job.error+(ready==null?"":"\n已保留本地 "+ready.tag+" 安装包"));
                        if(ready!=null)webBtn.setLabelAndStyle("安装旧版",AeroUi.GelButton.STYLE_SILVER);
                        dlBtn.setLabelAndStyle("重试下载",AeroUi.GelButton.STYLE_EMERALD);
                    }
                    return;
                }
                showingCancel=true;
                if(job.transfer.cancelled){
                    progTv.setText("正在取消下载…");
                    handler.postDelayed(this,100);
                    return;
                }
                if(bar.getVisibility()!=View.VISIBLE){
                    sc.getLayoutParams().height=Math.min(maxH,dp(98));
                    sc.requestLayout();
                }
                bar.setVisibility(View.VISIBLE);
                bar.setIndeterminate(job.percent<0);
                if(job.percent>=0)bar.setProgress(job.percent);
                boolean notices=getSystemService(android.app.NotificationManager.class).areNotificationsEnabled();
                progTv.setText(job.detail+(job.progress.isEmpty()?"":"\n"+job.progress)+"\n"+
                    (notices?"收起后继续下载，可从通知或检查更新查看":"通知权限未开启，收起后可从检查更新查看"));
                webBtn.setLabelAndStyle("取消下载",AeroUi.GelButton.STYLE_SILVER);
                dlBtn.setLabelAndStyle("收起",AeroUi.GelButton.STYLE_EMERALD);
                handler.postDelayed(this,350);
            }
            boolean hasWindowFocusForUpdate(){
                return holder[0].getWindow()!=null && holder[0].getWindow().getDecorView().hasWindowFocus();
            }
        }
        DownloadView view=new DownloadView();
        // Remember the visible action even if the job finishes before the finger lifts.
        webBtn.setOnTouchListener((v,e)->{
            if(e.getActionMasked()==MotionEvent.ACTION_DOWN){
                view.cancelTouch=view.showingCancel;
                if(view.cancelTouch)view.autoInstall=false;
            }else if(e.getActionMasked()==MotionEvent.ACTION_CANCEL)view.cancelTouch=false;
            return false;
        });
        webBtn.setOnClickListener(v->{
            if(view.showingCancel || view.cancelTouch){
                view.cancelTouch=false;
                view.autoInstall=false;
                if(view.job!=null && !view.job.finished)view.job.transfer.cancel();
                view.run();
                return;
            }
            if(view.verifying)return;
            if(view.readyToInstall()){
                holder[0].dismiss();
                checkForUpdates(false,true);
                return;
            }
            if(view.ready!=null){view.install();return;}
            try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(info.htmlUrl)));}catch(Exception ignored){}
        });
        dlBtn.setOnClickListener(v->{
            if(view.showingCancel){holder[0].dismiss();return;}
            if(view.verifying)return;
            if(view.readyToInstall()){view.install();return;}
            if(info.apkUrl==null || info.apkUrl.isEmpty()){
                progTv.setVisibility(View.VISIBLE);
                progTv.setText("发布页还没有正式安装包，请稍后重新检查更新。");
                return;
            }
            view.job=UpdateService.start(this,info,view.ready);
            view.autoInstall=true;
            view.run();
        });

        footer.addView(webBtn,new LinearLayout.LayoutParams(0,dp(42),0.95f));
        footer.addView(hSpace(10));
        footer.addView(dlBtn,new LinearLayout.LayoutParams(0,dp(42),1.45f));

        if(local!=null && running==null){
            if(view.readyToInstall())view.showReady();
            else{
                progTv.setVisibility(View.VISIBLE);
                progTv.setText("本地已有 "+local.tag+"，新版校验通过后才会替换");
                webBtn.setLabelAndStyle("安装旧版",AeroUi.GelButton.STYLE_SILVER);
                dlBtn.setLabelAndStyle("下载最新版",AeroUi.GelButton.STYLE_EMERALD);
            }
        }
        holder[0]=buildAeroDialog((view.readyToInstall()?"已下载 ":"发现新版本 ")+info.tag,"v"+Updater.currentVersion(this)+" → "+info.tag,box,footer);
        updateDialog=holder[0];
        holder[0].setOnDismissListener(d->{
            handler.removeCallbacks(view);
            if(updateDialog==holder[0])updateDialog=null;
            if(view.job!=null && view.job.finished && view.job.error!=null && UpdateService.current==view.job)
                UpdateService.current=null;
        });
        holder[0].show();
        view.run();
    }
}
