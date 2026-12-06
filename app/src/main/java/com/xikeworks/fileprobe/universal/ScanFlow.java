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

    public static String summary(List<ProviderResult> results) {
        int reported = 0, detected = 0, skipped = 0, failed = 0;
        StringBuilder sb = new StringBuilder();
        for (ProviderResult r : results) {
            if (r.hasReport()) {
                reported++;
                detected += r.detected;
                sb.append(r.providerName).append(" ").append(r.detected).append("/").append(r.total).append("；");
            } else if (r.status == ProviderResult.STATUS_NO_KEY || r.status == ProviderResult.STATUS_DISABLED) {
                skipped++;
            } else {
                failed++;
            }
        }
        StringBuilder out = new StringBuilder();
        out.append(reported).append(" 个平台返回结果，共 ").append(detected).append(" 个引擎检出");
        if (skipped > 0) out.append("；").append(skipped).append(" 个平台未配置或已关闭");
        if (failed > 0) out.append("；").append(failed).append(" 个平台查询异常");
        if (sb.length() > 0) out.append("\n").append(sb.toString());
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
