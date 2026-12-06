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
    /** 当前选中的查询平台（单平台模式）：一次只查这一家。 */
    private static final String SELECTED = "selected_provider";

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

    /** 这家平台是否已经配置好、可以拿来查询。自定义接口看 URL 模板，Key 可为空。 */
    public static boolean hasKey(Context c, String providerId) {
        if ("custom".equals(providerId)) {
            return !getCustom(c, CUSTOM_URL, "").trim().isEmpty();
        }
        return !getKey(c, providerId).isEmpty();
    }

    /** 用户选中的平台 id，没选过时为空串。 */
    public static String getSelectedId(Context c) {
        String id = sp(c).getString(SELECTED, "");
        return id == null ? "" : id.trim();
    }

    public static void setSelectedId(Context c, String providerId) {
        sp(c).edit().putString(SELECTED, providerId == null ? "" : providerId.trim()).apply();
    }

    /**
     * 当前真正生效的平台：优先用户选中的那家；没选过、或者它的 Key 被清掉了，
     * 就按注册表顺序取第一个已经配置好的平台。都没有则返回 null。
     */
    public static CloudProvider effectiveProvider(Context c) {
        CloudProvider picked = ProviderRegistry.byId(c, getSelectedId(c));
        if (picked != null && hasKey(c, picked.id())) return picked;
        for (CloudProvider p : ProviderRegistry.all(c)) {
            if (hasKey(c, p.id())) return p;
        }
        return null;
    }

    /** 这家平台是不是当前生效的那一家。 */
    public static boolean isSelected(Context c, String providerId) {
        CloudProvider p = effectiveProvider(c);
        return p != null && p.id().equals(providerId);
    }

    public static String getCustom(Context c, String field, String def) {
        String v = sp(c).getString(field, def);
        return v == null ? def : v;
    }

    public static void setCustom(Context c, String field, String value) {
        sp(c).edit().putString(field, value == null ? "" : value).apply();
    }

    /** 已经填了 Key（自定义接口则是填了 URL）的平台数量：这些都可以被选来查。 */
    public static int readyCount(Context c) {
        int n = 0;
        for (CloudProvider p : ProviderRegistry.all(c)) {
            if (hasKey(c, p.id())) n++;
        }
        return n;
    }

    public static void clearKeys(Context c) {
        SharedPreferences.Editor e = sp(c).edit();
        for (CloudProvider p : ProviderRegistry.all(c)) e.remove(PREFIX_KEY + p.id());
        e.apply();
    }
}
