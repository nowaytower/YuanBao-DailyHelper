package local.yuanbao.helper;

/**
 * 元宝分身应用发现规则的离线校验：桌面名称「元宝 / 元宝2 / 元宝3 …」排序与过滤。
 */
public class TargetsTest {
    static int checks;
    static void ok(boolean b){checks++;if(!b)throw new AssertionError("Check "+checks);}

    public static void main(String[] args){
        // 官方主元宝恒为第一档
        ok(Targets.orderOf("元宝","com.tencent.hunyuan.app.chat")==1);
        ok(Targets.orderOf("随便叫什么","com.tencent.hunyuan.app.chat")==1);
        // 桌面名「元宝N」按数字升序
        ok(Targets.orderOf("元宝2","com.example.clone2")==2);
        ok(Targets.orderOf("元宝3","com.example.clone3")==3);
        ok(Targets.orderOf("元宝 12","com.example.c12")==12);
        ok(Targets.orderOf("元宝\u30004","com.example.c4")==4);
        ok(Targets.orderOf("  元宝2  ","com.example.c2")==2);
        // 同名无数字的克隆包仍算元宝系列
        ok(Targets.orderOf("元宝","com.example.samename")==1);
        // 排除非元宝系列与非法后缀
        ok(Targets.orderOf("元宝助手","local.yuanbao.helper")<0);
        ok(Targets.orderOf("微信","com.tencent.mm")<0);
        ok(Targets.orderOf("元宝0","com.example.c0")<0);
        ok(Targets.orderOf("元宝x","com.example.cx")<0);
        ok(Targets.orderOf("","com.example.other")<0);
        ok(Targets.orderOf(null,"com.example.other")<0);
        ok(Targets.orderOf("元宝2",null)<0);
        // 包名后缀兜底（桌面名被改名/英文时）
        ok(Targets.orderOf("YB","com.tencent.hunyuan.app.chat2")==2);
        ok(Targets.orderOf("YB","com.tencent.hunyuan.app.chat.clone")>=2);
        // 分身账号键隔离：不与 wx/qq 槽位冲突
        ok(Targets.isCloneAcct(Targets.acctKey("com.tencent.hunyuan.app.chat2")));
        ok(!Targets.isCloneAcct("wx")&&!Targets.isCloneAcct("qq")&&!Targets.isCloneAcct("")&&!Targets.isCloneAcct(null));
        System.out.println(checks+" clone target checks passed");
    }
}
