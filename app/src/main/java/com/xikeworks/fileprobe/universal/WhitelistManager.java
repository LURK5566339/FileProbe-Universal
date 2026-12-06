package com.xikeworks.fileprobe.universal;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Set;

/** 文件白名单：按文件名保存，命中后扫描直接跳过。 */
public final class WhitelistManager {

    private static final String PREF = "settings";
    private static final String KEY = "file_whitelist";

    private WhitelistManager() {}

    private static SharedPreferences sp(Context c) {
        return c.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static Set<String> all(Context c) {
        return new HashSet<>(sp(c).getStringSet(KEY, new HashSet<String>()));
    }

    public static boolean contains(Context c, String name) {
        if (name == null || name.trim().isEmpty()) return false;
        String target = name.trim();
        for (String s : all(c)) {
            if (s.equalsIgnoreCase(target)) return true;
        }
        return false;
    }

    public static void add(Context c, String name) {
        if (name == null || name.trim().isEmpty()) return;
        Set<String> set = all(c);
        set.add(name.trim());
        sp(c).edit().putStringSet(KEY, set).apply();
    }

    public static void remove(Context c, String name) {
        Set<String> set = all(c);
        set.remove(name);
        sp(c).edit().putStringSet(KEY, set).apply();
    }

    public static void clear(Context c) {
        sp(c).edit().remove(KEY).apply();
    }
}
