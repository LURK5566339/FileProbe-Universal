package com.xikeworks.fileprobe.universal;

import android.content.Context;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class LocalCache {

    public static class Entry {
        public String packageName;
        public String md5;
        public String rawJson;
        public String code;
        public String msg;
    }

    // 缓存目录：Android/data/com.xikeworks.fileprobe.universal/files/cache/
    private static File getCacheDir(Context context) {
        File dir = context.getExternalFilesDir(null);
        if (dir == null) dir = context.getCacheDir();
        File cache = new File(dir, "cache");
        if (!cache.exists()) cache.mkdirs();
        return cache;
    }

    // 包名 + MD5
    public static void save(Context context, String packageName, String md5,
                            String rawJson, String code, String msg) {
        saveFile(context, packageName + "_" + md5, rawJson, code, msg);
    }

    public static Entry load(Context context, String packageName, String md5) {
        return loadFile(context, packageName + "_" + md5);
    }

    // 纯哈希
    public static void saveByHash(Context context, String hash,
                                  String rawJson, String code, String msg) {
        saveFile(context, "hash_" + hash, rawJson, code, msg);
    }

    public static Entry loadByHash(Context context, String hash) {
        return loadFile(context, "hash_" + hash);
    }

    // 通用写入
    private static void saveFile(Context context, String key,
                                 String rawJson, String code, String msg) {
        try {
            File dir = getCacheDir(context);
            File f = new File(dir, key + ".json");
            JSONObject json = new JSONObject();
            json.put("rawJson", rawJson);
            json.put("code", code);
            json.put("msg", msg);
            FileOutputStream fos = new FileOutputStream(f);
            fos.write(json.toString().getBytes(StandardCharsets.UTF_8));
            fos.close();
        } catch (Exception e) {
        }
    }

    // 通用读取
    private static Entry loadFile(Context context, String key) {
        try {
            File dir = getCacheDir(context);
            File f = new File(dir, key + ".json");
            if (!f.exists()) return null;

            FileInputStream fis = new FileInputStream(f);
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(fis, StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);
            reader.close();

            JSONObject json = new JSONObject(sb.toString());
            Entry e = new Entry();
            e.md5 = key;
            e.rawJson = json.optString("rawJson", "");
            e.code = json.optString("code", "");
            e.msg = json.optString("msg", "");
            return e;
        } catch (Exception e) {
            return null;
        }
    }
}