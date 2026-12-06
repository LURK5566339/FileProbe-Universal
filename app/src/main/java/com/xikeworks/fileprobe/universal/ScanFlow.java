package com.xikeworks.fileprobe.universal;

import android.content.Context;
import android.content.Intent;

import com.xikeworks.fileprobe.universal.cloud.ProviderResult;

import java.util.List;

/** 扫描流程里几处共用的收尾逻辑：风险标签、摘要文案、结果页跳转参数。 */
public class ScanFlow {

    public static String riskLabel(List<ProviderResult> results) {
        int detected = 0;
        boolean anyReport = false;
        for (ProviderResult r : results) {
            if (r.hasReport()) {
                anyReport = true;
                detected += r.detected;
            }
        }
        if (!anyReport) return "未完成";
        if (detected == 0) return "安全";
        if (detected <= 2) return "可疑";
        return "危险";
    }

    /** 历史列表与缓存里显示的一行摘要。 */
    public static String summary(List<ProviderResult> results) {
        if (results == null || results.isEmpty()) return "没有拿到查询结果";
        ProviderResult r = results.get(0);
        StringBuilder out = new StringBuilder();
        out.append(r.providerName).append("：").append(r.summaryText());
        if (r.hasReport()) {
            out.append("（").append(r.detected).append(" 个引擎检出 / 共 ")
                    .append(r.total).append(" 个引擎）");
        } else if (r.message != null && !r.message.isEmpty()) {
            out.append("\n").append(r.message);
        }
        return out.toString();
    }

    public static Intent resultIntent(Context context, String pack, String fileName, String hash, String localPath) {
        Intent intent = new Intent(context, ResultActivity.class);
        intent.putExtra("rawJson", pack);
        intent.putExtra("fileName", fileName);
        intent.putExtra("hash", hash == null ? "" : hash);
        intent.putExtra("localPath", localPath == null ? "" : localPath);
        return intent;
    }
}
