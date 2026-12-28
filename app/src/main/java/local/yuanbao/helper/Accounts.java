package local.yuanbao.helper;

import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.util.*;

/** Manages up to 2 local Yuanbao account slots (WeChat / QQ) and per-account settings. */
public final class Accounts {
    public static final int MAX_SLOTS = 2;
    public static final String WX = "wx";
    public static final String QQ = "qq";

    public static final class Profile {
        public final String id;        // "wx" or "qq"
        public final String nickname;
        public final String avatarPath;
        public final int lastPoints;
        public final int todayDone;
        public final int todayTotal;
        public final String todayDay;
        public final String redeemSummary;

        public Profile(String id, String nickname, String avatarPath, int lastPoints,
                       int todayDone, int todayTotal, String todayDay, String redeemSummary) {
            this.id = id;
            this.nickname = nickname;
            this.avatarPath = avatarPath;
            this.lastPoints = lastPoints;
            this.todayDone = todayDone;
            this.todayTotal = todayTotal;
            this.todayDay = todayDay;
            this.redeemSummary = redeemSummary;
        }

        public String providerLabel() {
            return QQ.equals(id) ? "QQ" : "微信";
        }
    }

    public static final class RegisterResult {
        public final boolean accepted;
        public final boolean created;
        public final boolean rejectedFull;
        public final String slotId;

        RegisterResult(boolean accepted, boolean created, boolean rejectedFull, String slotId) {
            this.accepted = accepted;
            this.created = created;
            this.rejectedFull = rejectedFull;
            this.slotId = slotId;
        }
    }

    private static SharedPreferences sp(Context c) {
        return State.prefs(c);
    }

    public static String otherId(String id) {
        return QQ.equals(id) ? WX : QQ;
    }

    public static String providerLabel(String id) {
        if (QQ.equals(id)) return "QQ";
        if (WX.equals(id)) return "微信";
        if (Targets.isCloneAcct(id)) return "分身";
        return "默认";
    }

    public static synchronized List<String> slotIds(Context c) {
        String raw = sp(c).getString("acct_slots", "");
        List<String> out = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) return out;
        for (String part : raw.split(",")) {
            String k = part.trim();
            if ((WX.equals(k) || QQ.equals(k)) && !out.contains(k)) out.add(k);
        }
        return out;
    }

    private static void saveSlotIds(Context c, List<String> ids) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(ids.get(i));
        }
        sp(c).edit().putString("acct_slots", sb.toString()).apply();
    }

    public static synchronized List<Profile> list(Context c) {
        List<Profile> out = new ArrayList<>();
        for (String id : slotIds(c)) {
            Profile p = get(c, id);
            if (p != null) out.add(p);
        }
        return out;
    }

    public static synchronized Profile get(Context c, String id) {
        if (id == null || id.isEmpty()) return null;
        if (!slotIds(c).contains(id)) return null;
        SharedPreferences prefs = sp(c);
        String nick = prefs.getString("acct_" + id + "_nick", "");
        String avatar = prefs.getString("acct_" + id + "_avatar", "");
        int pts = prefs.getInt("acct_" + id + "_points", -1);
        String tDay = prefs.getString("acct_" + id + "_task_day", "");
        int done = State.day().equals(tDay) ? prefs.getInt("acct_" + id + "_done", 0) : 0;
        int total = State.day().equals(tDay) ? prefs.getInt("acct_" + id + "_total", 0) : 0;
        String rDay = prefs.getString("acct_" + id + "_redeem_day", "");
        String rSum = State.day().equals(rDay) ? prefs.getString("acct_" + id + "_redeem_summary", "") : "";
        return new Profile(id, nick, avatar, pts, done, total, tDay, rSum);
    }

    public static synchronized String activeId(Context c) {
        String cur = sp(c).getString("acct_active", "");
        if (!cur.isEmpty() && slotIds(c).contains(cur)) return cur;
        List<String> ids = slotIds(c);
        return ids.isEmpty() ? "" : ids.get(0);
    }

    public static synchronized void setActiveId(Context c, String id) {
        if (id == null) id = "";
        sp(c).edit().putString("acct_active", id).apply();
    }

    public static synchronized String findSlotByNickname(Context c, String nickname) {
        String norm = Rules.normalized(nickname);
        if (norm.isEmpty()) return "";
        List<Profile> profiles = list(c);
        String matched = "";
        for (Profile p : profiles) {
            String pn = Rules.normalized(p.nickname);
            if (!pn.isEmpty() && pn.equals(norm)) {
                if (!matched.isEmpty()) return "";
                matched = p.id;
            }
        }
        return matched;
    }

    /**
     * Registers or updates a local account slot. Enforces max 2 slots (WX + QQ).
     * If 2 slots are already full and a 3rd distinct nickname/provider appears, rejects it.
     */
    public static synchronized RegisterResult registerOrUpdate(Context c, String providerId, String nickname, String avatarPath) {
        if (!WX.equals(providerId) && !QQ.equals(providerId)) {
            return new RegisterResult(false, false, false, "");
        }
        List<String> ids = slotIds(c);
        String cleanNick = nickname == null ? "" : nickname.trim();
        SharedPreferences prefs = sp(c);

        if (ids.contains(providerId)) {
            String existingNick = prefs.getString("acct_" + providerId + "_nick", "");
            if (ids.size() >= MAX_SLOTS && !existingNick.isEmpty() && !cleanNick.isEmpty()
                && !Rules.normalized(existingNick).equals(Rules.normalized(cleanNick))) {
                // Slot for this provider already holds another account while 2 slots are full -> reject 3rd account.
                return new RegisterResult(false, false, true, providerId);
            }
            SharedPreferences.Editor ed = prefs.edit();
            if (!cleanNick.isEmpty()) ed.putString("acct_" + providerId + "_nick", cleanNick);
            if (avatarPath != null && !avatarPath.isEmpty()) ed.putString("acct_" + providerId + "_avatar", avatarPath);
            ed.apply();
            setActiveId(c, providerId);
            return new RegisterResult(true, false, false, providerId);
        }

        if (ids.size() >= MAX_SLOTS) {
            return new RegisterResult(false, false, true, "");
        }

        boolean isFirstEver = ids.isEmpty();
        ids.add(providerId);
        saveSlotIds(c, ids);
        SharedPreferences.Editor ed = prefs.edit();
        ed.putString("acct_" + providerId + "_nick", cleanNick.isEmpty() ? providerLabel(providerId) + "账号" : cleanNick);
        if (avatarPath != null && !avatarPath.isEmpty()) ed.putString("acct_" + providerId + "_avatar", avatarPath);

        // Migrate legacy single-account redeem config & points into the very first registered slot.
        if (isFirstEver) {
            Set<String> legacyItems = prefs.getStringSet("redeem_items", null);
            if (legacyItems != null && !legacyItems.isEmpty()) {
                ed.putStringSet("acct_" + providerId + "_redeem_items", new LinkedHashSet<>(legacyItems));
            }
            ed.putBoolean("acct_" + providerId + "_auto_redeem", prefs.getBoolean("auto_redeem", false));
            int legacyPts = prefs.getInt("last_points", -1);
            if (legacyPts >= 0) ed.putInt("acct_" + providerId + "_points", legacyPts);
            int done = 0, total = 0;
            String today = State.day();
            boolean hasToday = false;
            for (String taskId : Rules.IDS) {
                String d = prefs.getString("task_day_" + taskId, "");
                String v = prefs.getString("task_" + taskId, "");
                boolean current = today.equals(d) && !v.isEmpty();
                if (current) {
                    ed.putString("task_day_" + providerId + "_" + taskId, d);
                    ed.putString("task_" + providerId + "_" + taskId, v);
                    hasToday = true;
                }
                if (!prefs.getBoolean("selected_" + taskId, Rules.defaultSelected(taskId))) continue;
                if (current && State.taskDetail(v).startsWith("今日无此任务")) continue;
                total++;
                if (current && State.isTaskCompletedValue(v)) done++;
            }
            if (hasToday) {
                ed.putString("acct_" + providerId + "_task_day", today)
                    .putInt("acct_" + providerId + "_done", done)
                    .putInt("acct_" + providerId + "_total", total);
            }
        }
        ed.apply();
        setActiveId(c, providerId);
        return new RegisterResult(true, true, false, providerId);
    }

    public static synchronized void updateAvatar(Context c, String id, String path) {
        if (id == null || id.isEmpty() || path == null || path.isEmpty()) return;
        if (!slotIds(c).contains(id)) return;
        sp(c).edit().putString("acct_" + id + "_avatar", path).apply();
    }

    public static synchronized void updatePoints(Context c, String id, int pts) {
        if (pts < 0) return;
        SharedPreferences.Editor ed = sp(c).edit().putInt("last_points", pts);
        if (id != null && !id.isEmpty() && slotIds(c).contains(id)) {
            ed.putInt("acct_" + id + "_points", pts);
        }
        ed.apply();
    }

    public static synchronized void updateTaskSummary(Context c, String id, int done, int total) {
        if (id == null || id.isEmpty() || !slotIds(c).contains(id)) return;
        sp(c).edit()
            .putString("acct_" + id + "_task_day", State.day())
            .putInt("acct_" + id + "_done", done)
            .putInt("acct_" + id + "_total", total)
            .apply();
    }

    public static synchronized void updateRedeemSummary(Context c, String id, String summary) {
        String s = summary == null ? "" : summary;
        SharedPreferences.Editor ed = sp(c).edit()
            .putString("redeem_day", State.day())
            .putString("redeem_summary", s);
        if (id != null && !id.isEmpty() && slotIds(c).contains(id)) {
            ed.putString("acct_" + id + "_redeem_day", State.day())
              .putString("acct_" + id + "_redeem_summary", s);
        }
        ed.apply();
    }

    public static synchronized Set<String> redeemItemsFor(Context c, String id) {
        SharedPreferences prefs = sp(c);
        Set<String> raw = (id != null && !id.isEmpty() && slotIds(c).contains(id))
            ? prefs.getStringSet("acct_" + id + "_redeem_items", null)
            : prefs.getStringSet("redeem_items", null);
        Set<String> out = new LinkedHashSet<>();
        if (raw != null) out.addAll(raw);
        return out;
    }

    public static synchronized void setRedeemItemsFor(Context c, String id, Set<String> items) {
        Set<String> copy = new LinkedHashSet<>(items);
        SharedPreferences.Editor ed = sp(c).edit();
        if (id != null && !id.isEmpty() && slotIds(c).contains(id)) {
            ed.putStringSet("acct_" + id + "_redeem_items", copy);
        } else {
            ed.putStringSet("redeem_items", copy);
        }
        ed.apply();
    }

    public static synchronized void toggleRedeemItemFor(Context c, String id, String itemName) {
        Set<String> set = redeemItemsFor(c, id);
        if (!set.add(itemName)) set.remove(itemName);
        setRedeemItemsFor(c, id, set);
    }

    public static synchronized boolean isAutoRedeemFor(Context c, String id) {
        SharedPreferences prefs = sp(c);
        if (id != null && !id.isEmpty() && slotIds(c).contains(id)) {
            return prefs.getBoolean("acct_" + id + "_auto_redeem", false);
        }
        return prefs.getBoolean("auto_redeem", false);
    }

    public static synchronized void setAutoRedeemFor(Context c, String id, boolean enabled) {
        SharedPreferences.Editor ed = sp(c).edit();
        if (id != null && !id.isEmpty() && slotIds(c).contains(id)) {
            ed.putBoolean("acct_" + id + "_auto_redeem", enabled);
        } else {
            ed.putBoolean("auto_redeem", enabled);
        }
        ed.apply();
    }

    public static synchronized boolean isDualSwitchEnabled(Context c) {
        return slotIds(c).size() >= MAX_SLOTS && sp(c).getBoolean("dual_switch_enabled", false);
    }

    public static synchronized void setDualSwitchEnabled(Context c, boolean enabled) {
        sp(c).edit().putBoolean("dual_switch_enabled", enabled && slotIds(c).size() >= MAX_SLOTS).apply();
    }

    public static synchronized void deleteSlot(Context c, String id) {
        List<String> ids = slotIds(c);
        if (!ids.remove(id)) return;
        saveSlotIds(c, ids);
        SharedPreferences prefs = sp(c);
        String avatarPath = prefs.getString("acct_" + id + "_avatar", "");
        if (avatarPath != null && !avatarPath.isEmpty()) {
            try { new File(avatarPath).delete(); } catch (Exception ignored) {}
        }
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : new ArrayList<>(prefs.getAll().keySet())) {
            if (k.startsWith("acct_" + id + "_") || k.startsWith("task_" + id + "_") || k.startsWith("task_day_" + id + "_")) {
                ed.remove(k);
            }
        }
        if (ids.isEmpty()) {
            ed.remove("last_points").remove("auto_redeem").remove("redeem_items")
                .remove("redeem_day").remove("redeem_summary").remove("auto_done");
            for (String taskId : Rules.IDS) ed.remove("task_day_" + taskId).remove("task_" + taskId);
        }
        if (ids.size() < MAX_SLOTS) ed.putBoolean("dual_switch_enabled", false);
        if (id.equals(prefs.getString("acct_active", ""))) {
            ed.putString("acct_active", ids.isEmpty() ? "" : ids.get(0));
        }
        ed.apply();
    }

    public static File avatarFile(Context c, String id) {
        return new File(c.getFilesDir(), "avatar_" + id + ".png");
    }

    /** Pure logic helper for unit tests: enforces max 2 slots rule. */
    public static boolean canAcceptAccount(List<String> existingProviders, Map<String, String> existingNicks,
                                           String providerId, String nickname) {
        if (!WX.equals(providerId) && !QQ.equals(providerId)) return false;
        if (existingProviders.contains(providerId)) {
            String prev = existingNicks.get(providerId);
            if (existingProviders.size() >= MAX_SLOTS && prev != null && !prev.isEmpty()
                && nickname != null && !nickname.isEmpty()
                && !Rules.normalized(prev).equals(Rules.normalized(nickname))) {
                return false;
            }
            return true;
        }
        return existingProviders.size() < MAX_SLOTS;
    }
}
