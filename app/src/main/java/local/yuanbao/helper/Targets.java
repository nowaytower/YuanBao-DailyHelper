package local.yuanbao.helper;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import java.util.*;

/**
 * 元宝分身应用（桌面名「元宝」「元宝2」「元宝3」… 的克隆包）发现与运行顺序管理。
 *
 * 主元宝（com.tencent.hunyuan.app.chat）固定排第一且始终参与运行；
 * 其余分身按桌面名称后缀数字升序（元宝2 → 元宝3 → …），
 * 是否参与由用户在「我的 → 元宝分身应用」里勾选，勾选结果存 prefs 的 clone_targets（逗号分隔包名）。
 */
final class Targets {
    static final String PREF_ENABLED = "clone_targets";
    static final String CLONE_ACCT_PREFIX = "c:";

    static final class Target {
        final String pkg;
        final String label;
        final int order;

        Target(String pkg, String label, int order) {
            this.pkg = pkg;
            this.label = label;
            this.order = order;
        }

        boolean isMain() {
            return Engine.DEFAULT_TARGET.equals(pkg);
        }
    }

    private Targets() {}

    /** 去掉半角/全角空格，桌面名里常见「元宝 2」这种写法。 */
    static String compactLabel(String label) {
        if (label == null) return "";
        String s = label.trim();
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch != ' ' && ch != '\u3000' && ch != '\t') sb.append(ch);
        }
        return sb.toString();
    }

    /**
     * 判断桌面应用是否属于元宝系列，并给出运行顺序：
     * 官方包恒为 1；「元宝N」取 N；克隆包名带纯数字后缀时取该数字；
     * 其它（如「元宝助手」）返回 -1 表示不是元宝分身。
     */
    static int orderOf(String label, String pkg) {
        if (pkg == null || pkg.isEmpty()) return -1;
        if (Engine.DEFAULT_TARGET.equals(pkg)) return 1;
        String s = compactLabel(label);
        if (s.startsWith("元宝")) {
            String tail = s.substring(2);
            if (tail.isEmpty()) return 1; // 同名克隆（无数字后缀）排在官方之后
            try {
                int n = Integer.parseInt(tail);
                return n > 0 ? n : -1;
            } catch (NumberFormatException e) {
                return -1; // 「元宝助手」等非分身应用
            }
        }
        if (pkg.startsWith(Engine.DEFAULT_TARGET)) {
            String tail = pkg.substring(Engine.DEFAULT_TARGET.length());
            if (tail.isEmpty()) return 1;
            try {
                int n = Integer.parseInt(tail);
                return n > 0 ? n : 1;
            } catch (NumberFormatException e) {
                return 2;
            }
        }
        return -1;
    }

    /** 已安装的元宝系列应用（含官方主元宝），官方第一，其余按名称数字升序。 */
    static List<Target> discover(Context c) {
        Map<String, Target> found = new LinkedHashMap<>();
        try {
            PackageManager pm = c.getPackageManager();
            Intent intent = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(intent, 0);
            String self = c.getPackageName();
            if (ris != null) {
                for (ResolveInfo ri : ris) {
                    ActivityInfo ai = ri == null ? null : ri.activityInfo;
                    if (ai == null || ai.packageName == null || ai.packageName.isEmpty()) continue;
                    if (self.equals(ai.packageName)) continue;
                    CharSequence cs = ri.loadLabel(pm);
                    String label = cs == null ? "" : cs.toString().trim();
                    int order = orderOf(label, ai.packageName);
                    if (order < 0) continue;
                    Target t = new Target(ai.packageName, label.isEmpty() ? fallbackLabel(order) : label, order);
                    Target old = found.get(t.pkg);
                    if (old == null || t.order < old.order) found.put(t.pkg, t);
                }
            }
        } catch (Throwable ignored) {}
        if (!found.containsKey(Engine.DEFAULT_TARGET)) {
            found.put(Engine.DEFAULT_TARGET, new Target(Engine.DEFAULT_TARGET, "元宝", 1));
        }
        List<Target> out = new ArrayList<>(found.values());
        Collections.sort(out, new Comparator<Target>() {
            @Override public int compare(Target a, Target b) {
                if (a.isMain() != b.isMain()) return a.isMain() ? -1 : 1;
                if (a.order != b.order) return a.order - b.order;
                int byLabel = a.label.compareTo(b.label);
                return byLabel != 0 ? byLabel : a.pkg.compareTo(b.pkg);
            }
        });
        return out;
    }

    private static String fallbackLabel(int order) {
        return order > 1 ? "元宝" + order : "元宝";
    }

    /** 除官方主元宝外的已安装分身应用。 */
    static List<Target> clones(Context c) {
        List<Target> out = new ArrayList<>();
        for (Target t : discover(c)) if (!t.isMain()) out.add(t);
        return out;
    }

    /** 已勾选参与运行的分身（按 discover 顺序）。 */
    static List<Target> enabledClones(Context c) {
        Set<String> on = enabledPackages(c);
        List<Target> out = new ArrayList<>();
        if (on.isEmpty()) return out;
        for (Target t : clones(c)) if (on.contains(t.pkg)) out.add(t);
        return out;
    }

    /** 本次运行的完整顺序：主元宝 → 已勾选分身（元宝2、元宝3…）。 */
    static List<Target> runTargets(Context c) {
        List<Target> all = discover(c);
        Set<String> on = enabledPackages(c);
        List<Target> out = new ArrayList<>();
        for (Target t : all) {
            if (t.isMain() || on.contains(t.pkg)) out.add(t);
        }
        return out;
    }

    static Set<String> enabledPackages(Context c) {
        SharedPreferences sp = State.prefs(c);
        String raw = sp.getString(PREF_ENABLED, "");
        Set<String> out = new LinkedHashSet<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String part : raw.split(",")) {
            String p = part.trim();
            if (!p.isEmpty()) out.add(p);
        }
        return out;
    }

    static boolean isEnabled(Context c, String pkg) {
        return pkg != null && !pkg.isEmpty() && enabledPackages(c).contains(pkg);
    }

    static void setEnabled(Context c, String pkg, boolean on) {
        if (pkg == null || pkg.isEmpty() || Engine.DEFAULT_TARGET.equals(pkg)) return;
        Set<String> set = enabledPackages(c);
        boolean changed = on ? set.add(pkg) : set.remove(pkg);
        if (!changed) return;
        StringBuilder sb = new StringBuilder();
        for (String p : set) {
            if (sb.length() > 0) sb.append(',');
            sb.append(p);
        }
        State.prefs(c).edit().putString(PREF_ENABLED, sb.toString()).apply();
    }

    /** 分身专属的账号/状态键（与主元宝的 wx/qq 槽位互不干扰）。 */
    static String acctKey(String pkg) {
        return CLONE_ACCT_PREFIX + pkg;
    }

    static boolean isCloneAcct(String acct) {
        return acct != null && acct.startsWith(CLONE_ACCT_PREFIX);
    }
}
