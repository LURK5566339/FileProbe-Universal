package com.xikeworks.fileprobe.universal;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONObject;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class UpdateManager {

    /**
     * 更新清单地址占位。留空时自动检查完全不发请求、不弹任何提示；
     * 要接通时把这里换成自己的清单地址即可（格式见 parse 部分).
     */
    public static final String UPDATE_URL = "";

    /** 地址是否已经配置好。 */
    public static boolean isConfigured() {
        return UPDATE_URL != null && UPDATE_URL.trim().length() > 0;
    }

    public static class UpdateInfo {
        public boolean hasUpdate;
        public boolean forceUpdate;
        public String latestVersion;
        public String downloadUrl;
        public String changelog;
    }

    public interface OnCheckListener {
        void onResult(UpdateInfo info);
    }

    public static void check(final Context context, final OnCheckListener listener) {
        if (!isConfigured()) {
            // 占位状态：静默返回，不联网、不打扰
            postResult(listener, null);
            return;
        }
        new Thread(() -> {
            UpdateInfo info = null;
            try {
                String myVersion = getSelfVersion(context);

                String urlStr = UPDATE_URL + (UPDATE_URL.contains("?") ? "&" : "?")
                        + "t=" + System.currentTimeMillis();
                
                OkHttpClient client = new OkHttpClient.Builder()
                        .connectTimeout(8, TimeUnit.SECONDS)
                        .readTimeout(8, TimeUnit.SECONDS)
                        .build();

                Request request = new Request.Builder()
                        .url(urlStr)
                        .build();

                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful() || response.body() == null) {
                        postResult(listener, null);
                        return;
                    }

                    String text = response.body().string();
                    JSONObject json = new JSONObject(text);
                    JSONObject version = json.optJSONObject("version");
                    if (version == null) {
                        postResult(listener, null);
                        return;
                    }

                    String remoteVersion = version.optString("latest", "");
                    String download = version.optString("download", "");
                    String maintained = version.optString("maintained", "Y");
                    String force = version.optString("force", "N");
                    String changelog = version.optString("changelog", "");

                    info = new UpdateInfo();
                    info.latestVersion = remoteVersion;
                    info.downloadUrl = download;
                    info.changelog = changelog;
                    info.hasUpdate = compareVersion(remoteVersion, myVersion) > 0;
                    info.forceUpdate = "Y".equalsIgnoreCase(force)
                            || "N".equalsIgnoreCase(maintained);

                    postResult(listener, info);
                }

            } catch (Exception e) {
                postResult(listener, null);
            }
        }).start();
    }

    private static String getSelfVersion(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            PackageInfo info = pm.getPackageInfo(context.getPackageName(), 0);
            return info.versionName == null ? "" : info.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    private static int compareVersion(String remote, String local) {
        if (remote == null) remote = "";
        if (local == null) local = "";

        String[] r = clean(remote).split("\\.");
        String[] l = clean(local).split("\\.");

        int len = Math.max(r.length, l.length);
        for (int i = 0; i < len; i++) {
            int rv = i < r.length ? parse(r[i]) : 0;
            int lv = i < l.length ? parse(l[i]) : 0;
            if (rv != lv) return rv - lv;
        }
        return 0;
    }

    private static String clean(String s) {
        if (s == null) return "0";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) {
            if (Character.isDigit(c) || c == '.') {
                sb.append(c);
            } else if (c == '-') {
                break;
            }
        }
        return sb.length() == 0 ? "0" : sb.toString();
    }

    private static int parse(String s) {
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return 0;
        }
    }

    private static void postResult(final OnCheckListener listener, final UpdateInfo info) {
        new Handler(Looper.getMainLooper()).post(() -> {
            if (listener != null) listener.onResult(info);
        });
    }
}