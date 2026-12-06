package com.xikeworks.fileprobe.universal.cloud;

import java.util.ArrayList;
import java.util.List;

/**
 * 平台能力：界面按这里返回的结果决定显示哪些入口，不支持的功能直接不出现，
 * 而不是让用户点了才收到「该平台不支持」。
 */
public class ProviderCapabilities {

    public static final String HASH = "哈希查询";
    public static final String UPLOAD = "文件上传";
    public static final String URL_SCAN = "网页扫描";

    public static List<String> labels(CloudProvider p) {
        List<String> out = new ArrayList<>();
        if (p == null) return out;
        if (p.supportsHashQuery()) out.add(HASH);
        if (p.supportsUpload()) out.add(UPLOAD);
        if (p.supportsUrlScan()) out.add(URL_SCAN);
        return out;
    }

    /** 一行展示用，例如「哈希查询 · 文件上传」。 */
    public static String text(CloudProvider p) {
        List<String> list = labels(p);
        if (list.isEmpty()) return "无可用方式";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(" · ");
            sb.append(list.get(i));
        }
        return sb.toString();
    }

    public static boolean supports(CloudProvider p, String capability) {
        if (p == null) return false;
        if (HASH.equals(capability)) return p.supportsHashQuery();
        if (UPLOAD.equals(capability)) return p.supportsUpload();
        if (URL_SCAN.equals(capability)) return p.supportsUrlScan();
        return false;
    }
}
