package local.yuanbao.helper;

import android.content.*;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;

/** Lightweight GitHub Releases updater with background check and domestic mirror fallback. */
public final class Updater {
    public static final String REPO = "nowaytower/YuanBao-DailyHelper";
    public static final String API_URL = "https://api.github.com/repos/" + REPO + "/releases/latest";
    public static final String RELEASES_PAGE = "https://github.com/" + REPO + "/releases";
    public static final class ReleaseInfo {
        public final String tag;
        public final String notes;
        public final String htmlUrl;
        public final String apkUrl;
        public final boolean hasUpdate;
        public final long size,assetId;
        public final String sha;

        public ReleaseInfo(String tag, String notes, String htmlUrl, String apkUrl, boolean hasUpdate, long size,long assetId,String sha) {
            this.size=size;this.assetId=assetId;this.sha=sha;
            this.tag = tag;
            this.notes = notes;
            this.htmlUrl = htmlUrl;
            this.apkUrl = apkUrl;
            this.hasUpdate = hasUpdate;
        }
    }

    public interface CheckCallback {
        void onResult(ReleaseInfo info, String error);
    }

    public static String currentVersion(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionName == null ? "0.0.0" : pi.versionName;
        } catch (Exception e) {
            return "0.0.0";
        }
    }

    /** Semantic version comparison: returns true if remoteTag (e.g. "v0.9.1") is strictly newer than localVer ("0.9.0"). */
    public static boolean isNewer(String remoteTag, String localVer) {
        int[] r = parseSemver(remoteTag);
        int[] l = parseSemver(localVer);
        for (int i = 0; i < 3; i++) {
            if (r[i] != l[i]) return r[i] > l[i];
        }
        return false;
    }

    private static int[] parseSemver(String raw) {
        int[] out = {0, 0, 0};
        if (raw == null) return out;
        String clean = raw.trim();
        if (clean.startsWith("v") || clean.startsWith("V")) clean = clean.substring(1);
        int dash = clean.indexOf('-');
        if (dash > 0) clean = clean.substring(0, dash);
        String[] parts = clean.split("\\.");
        for (int i = 0; i < Math.min(3, parts.length); i++) {
            try { out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", "")); } catch (Exception ignored) {}
        }
        return out;
    }

    public static void checkAsync(Context c, boolean silent, CheckCallback cb) {
        if (silent) {
            String today = State.day();
            if (today.equals(State.prefs(c).getString("update_checked_day", ""))) return;
            State.prefs(c).edit().putString("update_checked_day", today).apply();
        }
        final String localVer = currentVersion(c);
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(API_URL).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "YuanBao-DailyHelper/" + localVer);
                int code = conn.getResponseCode();
                if (code == 404) {
                    main.post(() -> cb.onResult(new ReleaseInfo(localVer, "", RELEASES_PAGE, "", false,0,0,""), null));
                    return;
                }
                if (code != 200) {
                    final String err = "GitHub 响应状态码：" + code;
                    main.post(() -> cb.onResult(null, err));
                    return;
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONObject obj = new JSONObject(sb.toString());
                String tag = obj.optString("tag_name", "").trim();
                String body = obj.optString("body", "").trim();
                String html = obj.optString("html_url", RELEASES_PAGE);
                String apkUrl = "";
                long size=0,assetId=0;
                String sha="";
                JSONArray assets = obj.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a == null) continue;
                        String name = a.optString("name", "");
                        String lower=name.toLowerCase(java.util.Locale.ROOT);
                        if (lower.endsWith(".apk") && !lower.contains("debug") && "uploaded".equals(a.optString("state",""))) {
                            size=a.optLong("size",0);
                            assetId=a.optLong("id",0);
                            sha=a.optString("digest","").replaceFirst("^sha256:","");
                            apkUrl = a.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                boolean newer = !tag.isEmpty() && isNewer(tag, localVer);
                ReleaseInfo info = new ReleaseInfo(tag, body, html, apkUrl, newer,size,assetId,sha);
                main.post(() -> cb.onResult(info, null));
            } catch (Exception e) {
                final String err = "暂无法连接 GitHub（可稍后重试或开代理）";
                main.post(() -> cb.onResult(null, err));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "yuanbao-update-check").start();
    }

    public static void launchInstaller(Context c) {
        try {
            Uri uri = ApkFileProvider.uriForUpdateApk();
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "application/vnd.android.package-archive");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(i);
        } catch (Exception e) {
            android.widget.Toast.makeText(c, "无法拉起安装器，请点浏览器下载", android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
