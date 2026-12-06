package com.xikeworks.fileprobe.universal.cloud;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 各平台 Key 与开关的本地存储（SharedPreferences，随应用包名独立）。
 * 这里不写任何默认 Key：全新安装时每个平台都是空的。
 */
public class ProviderStore {

    private static final String PREF = "provider_config";

    private static final String PREFIX_KEY = "key_";
    private static final String PREFIX_ENABLED = "enabled_";

    public static final String CUSTOM_URL = "custom_url";
    public static final String CUSTOM_METHOD = "custom_method";
    public static final String CUSTOM_HEADERS = "custom_headers";
    public static final String CUSTOM_BODY = "custom_body";

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static String getKey(Context c, String providerId) {
        String k = sp(c).getString(PREFIX_KEY + providerId, "");
        return k == null ? "" : k.trim();
    }

    public static void setKey(Context c, String providerId, String key) {
        sp(c).edit().putString(PREFIX_KEY + providerId, key == null ? "" : key.trim()).apply();
    }

    public static boolean hasKey(Context c, String providerId) {
        String k = getKey(c, providerId);
        if (k.isEmpty()) return false;
        if ("custom".equals(providerId)) {
            return !getCustom(c, CUSTOM_URL, "").isEmpty();
        }
        return true;
    }

    /** 默认全部启用；用户在设置页可以单独关掉某个平台。 */
    public static boolean isEnabled(Context c, String providerId) {
        return sp(c).getBoolean(PREFIX_ENABLED + providerId, true);
    }

    public static void setEnabled(Context c, String providerId, boolean enabled) {
        sp(c).edit().putBoolean(PREFIX_ENABLED + providerId, enabled).apply();
    }

    public static String getCustom(Context c, String field, String def) {
        String v = sp(c).getString(field, def);
        return v == null ? def : v;
    }

    public static void setCustom(Context c, String field, String value) {
        sp(c).edit().putString(field, value == null ? "" : value).apply();
    }

    /** 已经填了 Key（自定义接口则是填了 URL）且处于启用状态的平台数量。 */
    public static int readyCount(Context c) {
        int n = 0;
        for (CloudProvider p : ProviderRegistry.all(c)) {
            if (isEnabled(c, p.id()) && hasKey(c, p.id())) n++;
        }
        return n;
    }

    public static void clearKeys(Context c) {
        SharedPreferences.Editor e = sp(c).edit();
        for (CloudProvider p : ProviderRegistry.all(c)) e.remove(PREFIX_KEY + p.id());
        e.apply();
    }
}
