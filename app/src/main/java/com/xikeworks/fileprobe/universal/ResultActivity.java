package com.xikeworks.fileprobe.universal;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.xikeworks.fileprobe.universal.cloud.CloudProvider;
import com.xikeworks.fileprobe.universal.cloud.EngineRow;
import com.xikeworks.fileprobe.universal.cloud.ProviderRegistry;
import com.xikeworks.fileprobe.universal.cloud.ProviderResult;
import com.xikeworks.fileprobe.universal.cloud.ProviderStore;
import com.xikeworks.fileprobe.universal.cloud.VirusTotalUploader;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * 检测结果页。
 * 单平台模式：顶部一行写明这次用的是哪家平台、它支持哪些方式，下面直接是这一家的引擎明细，
 * 同名引擎先合并再展示。1.1.0 及更早的历史记录里存的是一整轮多平台结果，仍然按平台分段显示。
 */
public class ResultActivity extends AppCompatActivity {

    private static final String[] FALSE_POSITIVE_PRONE = {"Ikarus", "VBA32", "Nano-Antivirus"};
    private static final int CLEAN_PREVIEW = 6;

    private List<ProviderResult> results = new ArrayList<>();
    private String packJson;
    private String fileName = "未知文件";
    private String hash = "";
    private String localPath = "";
    private String riskLabel = "未知";
    private String statsText = "";
    private int animCount = 0;

    private int C_OK, C_WARN, C_BAD, C_ACCENT, C_MUTED, C_TEXT2;
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        C_OK = getColor(R.color.success);
        C_WARN = getColor(R.color.warning);
        C_BAD = getColor(R.color.danger);
        C_ACCENT = getColor(R.color.accent);
        C_MUTED = getColor(R.color.text_hint);
        C_TEXT2 = getColor(R.color.text_secondary);
        setContentView(R.layout.activity_result);

        packJson = getIntent().getStringExtra("rawJson");
        hash = getIntent().getStringExtra("hash") == null ? "" : getIntent().getStringExtra("hash");
        localPath = getIntent().getStringExtra("localPath") == null ? "" : getIntent().getStringExtra("localPath");
        String name = getIntent().getStringExtra("fileName");
        if (name != null && !name.isEmpty()) fileName = name;

        results = ProviderResult.unpack(packJson);

        bindDeepAnalysis();
        render();
        bindUploadButton();
        bindShare();
    }

    // ---------------------------------------------------------------- 渲染

    private void render() {
        TextView tvTitle = findViewById(R.id.tv_title);
        TextView tvRisk = findViewById(R.id.tv_risk);
        TextView tvTotal = findViewById(R.id.tv_total);
        TextView tvDetected = findViewById(R.id.tv_detected);
        TextView tvTimeout = findViewById(R.id.tv_timeout);
        TextView tvUndetected = findViewById(R.id.tv_undetected);
        TextView tvFileName = findViewById(R.id.tv_file_name);
        listContainer = findViewById(R.id.list_container);
        View barDetected = findViewById(R.id.bar_detected);
        View barTimeout = findViewById(R.id.bar_timeout);
        View barUndetected = findViewById(R.id.bar_undetected);

        ProviderResult single = results.size() == 1 ? results.get(0) : null;
        tvTitle.setText(single == null ? "历史检测报告" : "检测报告");
        if (fileName != null && !fileName.isEmpty()) {
            tvFileName.setText(fileName + (hash.isEmpty() ? "" : "\n" + hash));
            tvFileName.setVisibility(View.VISIBLE);
        } else {
            tvFileName.setVisibility(View.GONE);
        }

        listContainer.removeAllViews();
        animCount = 0;

        if (single != null) {
            renderSingle(single, tvRisk, tvTotal, tvDetected, tvTimeout, tvUndetected,
                    barDetected, barTimeout, barUndetected);
            return;
        }

        // 1.1.0 及更早的历史记录里存的是一整轮多平台结果，仍然按平台分段显示，不做合并。
        int reported = 0, totalDetected = 0, noRecord = 0, clean = 0, failed = 0, risky = 0;
        for (ProviderResult r : results) {
            if (r.hasReport()) {
                reported++;
                totalDetected += r.detected;
                if (r.detected > 0 || r.suspicious > 0) risky++;
                else clean++;
            } else if (r.status == ProviderResult.STATUS_NO_RECORD) {
                noRecord++;
            } else {
                failed++;
            }
        }

        tvTotal.setText(String.valueOf(reported));
        tvDetected.setText(String.valueOf(totalDetected));
        tvTimeout.setText(String.valueOf(noRecord));
        tvUndetected.setText(String.valueOf(clean));

        if (reported == 0) {
            riskLabel = "未完成";
            tvRisk.setText(riskLabel);
            tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_MUTED));
        } else if (totalDetected == 0) {
            riskLabel = "安全";
            tvRisk.setText(riskLabel);
            tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_OK));
        } else if (totalDetected <= 2) {
            riskLabel = "可疑";
            tvRisk.setText(riskLabel);
            tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_WARN));
        } else {
            riskLabel = "危险";
            tvRisk.setText(riskLabel);
            tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_BAD));
        }

        int denom = Math.max(1, risky + failed + noRecord + clean);
        ((LinearLayout.LayoutParams) barDetected.getLayoutParams()).weight = (float) risky / denom;
        ((LinearLayout.LayoutParams) barTimeout.getLayoutParams()).weight = (float) (failed + noRecord) / denom;
        ((LinearLayout.LayoutParams) barUndetected.getLayoutParams()).weight = (float) clean / denom;
        barDetected.requestLayout();
        barTimeout.requestLayout();
        barUndetected.requestLayout();

        StringBuilder sb = new StringBuilder();
        sb.append("查询平台: ").append(reported).append(" 个");
        sb.append("\n检出引擎总数: ").append(totalDetected);
        sb.append("\n干净平台: ").append(clean);
        sb.append("\n未收录平台: ").append(noRecord);
        if (failed > 0) sb.append("\n异常平台: ").append(failed);
        for (ProviderResult r : results) {
            sb.append("\n").append(r.providerName).append("：").append(r.summaryText());
        }
        statsText = sb.toString();

        if (results.isEmpty()) {
            addHeader(listContainer, "说明", C_MUTED);
            addRow("没有可显示的平台结果", "历史记录可能是旧版本格式，重新扫描一次即可", C_MUTED);
            return;
        }

        for (ProviderResult r : results) {
            addPlatformHeader(r);
            if (!r.hasReport()) {
                int color = (r.status == ProviderResult.STATUS_AUTH_FAIL
                        || r.status == ProviderResult.STATUS_HTTP_ERROR
                        || r.status == ProviderResult.STATUS_PARSE_ERROR
                        || r.status == ProviderResult.STATUS_NETWORK_ERROR) ? C_WARN
                        : (r.status == ProviderResult.STATUS_RATE_LIMIT ? C_BAD : C_MUTED);
                addRow(ProviderResult.statusLabel(r.status), r.message, color);
                continue;
            }
            renderEngines(dedupeEngines(r.engines), r);
        }
    }

    /** 单平台展示：顶部一块平台摘要，下面直接是这一家的引擎明细，不再按平台分行。 */
    private void renderSingle(ProviderResult r, TextView tvRisk, TextView tvTotal, TextView tvDetected,
                              TextView tvTimeout, TextView tvUndetected, View barDetected,
                              View barTimeout, View barUndetected) {
        List<EngineRow> rows = dedupeEngines(r.engines);
        int det = 0, sus = 0, clean = 0, unknown = 0;
        for (EngineRow e : rows) {
            if (e.kind == EngineRow.KIND_DETECTED) det++;
            else if (e.kind == EngineRow.KIND_SUSPICIOUS) sus++;
            else if (e.kind == EngineRow.KIND_CLEAN) clean++;
            else unknown++;
        }
        int detected = r.detected > 0 ? r.detected : det;
        int total = r.total > 0 ? Math.max(r.total, rows.size()) : rows.size();
        int timeout = Math.max(r.timeout, unknown);
        int undetected = Math.max(0, total - detected - timeout);

        tvTotal.setText(String.valueOf(total));
        tvDetected.setText(String.valueOf(detected));
        tvTimeout.setText(String.valueOf(timeout));
        tvUndetected.setText(String.valueOf(undetected));

        if (!r.hasReport()) {
            riskLabel = ProviderResult.statusLabel(r.status);
            tvRisk.setText(riskLabel);
            tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_MUTED));
            ((LinearLayout.LayoutParams) barDetected.getLayoutParams()).weight = 0f;
            ((LinearLayout.LayoutParams) barTimeout.getLayoutParams()).weight = 1f;
            ((LinearLayout.LayoutParams) barUndetected.getLayoutParams()).weight = 0f;
        } else {
            if (detected <= 0) {
                riskLabel = "安全";
                tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_OK));
            } else if (detected <= 2) {
                riskLabel = "可疑";
                tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_WARN));
            } else {
                riskLabel = "危险";
                tvRisk.setBackgroundTintList(ColorStateList.valueOf(C_BAD));
            }
            tvRisk.setText(riskLabel);
            int denom = Math.max(1, detected + sus + undetected + timeout);
            ((LinearLayout.LayoutParams) barDetected.getLayoutParams()).weight = (float) (detected + sus) / denom;
            ((LinearLayout.LayoutParams) barTimeout.getLayoutParams()).weight = (float) timeout / denom;
            ((LinearLayout.LayoutParams) barUndetected.getLayoutParams()).weight = (float) undetected / denom;
        }
        barDetected.requestLayout();
        barTimeout.requestLayout();
        barUndetected.requestLayout();

        StringBuilder sb = new StringBuilder();
        sb.append("查询平台: ").append(r.providerName);
        sb.append("\n结果: ").append(r.summaryText());
        if (r.costMs > 0) sb.append("\n耗时: ").append(r.costMs).append(" ms");
        if (clean > 0) sb.append("\n未检出引擎: ").append(clean);
        if (rows.size() < r.engines.size()) {
            sb.append("\n同名引擎已合并: ").append(r.engines.size() - rows.size()).append(" 条");
        }
        statsText = sb.toString();

        addHeader(listContainer, "查询平台", C_MUTED);
        int summaryColor;
        if (!r.hasReport()) {
            summaryColor = (r.status == ProviderResult.STATUS_AUTH_FAIL
                    || r.status == ProviderResult.STATUS_HTTP_ERROR
                    || r.status == ProviderResult.STATUS_PARSE_ERROR
                    || r.status == ProviderResult.STATUS_NETWORK_ERROR) ? C_WARN
                    : (r.status == ProviderResult.STATUS_RATE_LIMIT ? C_BAD : C_MUTED);
        } else {
            summaryColor = detected > 0 ? C_BAD : C_OK;
        }
        CloudProvider current = ProviderRegistry.byId(this, r.providerId);
        String caps = current == null ? "" : com.xikeworks.fileprobe.universal.cloud.ProviderCapabilities.text(current);
        String summaryLine = r.hasReport()
                ? r.summaryText() + (r.costMs > 0 ? " · " + r.costMs + " ms" : "")
                : ProviderResult.statusLabel(r.status);
        if (!caps.isEmpty()) summaryLine = summaryLine + " · " + caps;
        addRow(r.providerName, summaryLine, summaryColor);

        if (!r.hasReport()) {
            addRow("没有拿到报告", r.message, C_MUTED);
            return;
        }
        if (r.message != null && !r.message.isEmpty()) addRow("平台说明", r.message, C_MUTED);
        renderEngines(rows, r);
    }

    /** 同名引擎合并：同一款引擎在一个聚合平台里出现多次时只留一条，保留最重的结论与原始名字。 */
    private static List<EngineRow> dedupeEngines(List<EngineRow> src) {
        List<EngineRow> out = new ArrayList<>();
        if (src == null) return out;
        java.util.Map<String, EngineRow> kept = new java.util.LinkedHashMap<>();
        java.util.Map<String, List<String>> names = new java.util.LinkedHashMap<>();
        for (EngineRow e : src) {
            String key = engineKey(e.engine);
            if (key.isEmpty()) {
                out.add(e);
                continue;
            }
            EngineRow first = kept.get(key);
            if (first == null) {
                EngineRow copy = new EngineRow(e.engine, e.verdict, e.kind);
                kept.put(key, copy);
                List<String> nm = new ArrayList<>();
                if (e.engine != null && !e.engine.isEmpty()) nm.add(e.engine);
                names.put(key, nm);
                out.add(copy);
                continue;
            }
            List<String> nm = names.get(key);
            if (e.engine != null && !e.engine.isEmpty() && !nm.contains(e.engine)) nm.add(e.engine);
            if (engineRank(e.kind) > engineRank(first.kind)) {
                first.kind = e.kind;
                first.verdict = e.verdict;
                if (e.engine != null && !e.engine.isEmpty()) first.engine = e.engine;
            } else if (engineRank(e.kind) == engineRank(first.kind)
                    && e.verdict != null && !e.verdict.isEmpty()
                    && !e.verdict.equals(first.verdict)) {
                first.verdict = (first.verdict == null || first.verdict.isEmpty())
                        ? e.verdict : first.verdict + " / " + e.verdict;
            }
        }
        for (java.util.Map.Entry<String, List<String>> en : names.entrySet()) {
            List<String> nm = en.getValue();
            if (nm.size() < 2) continue;
            EngineRow row = kept.get(en.getKey());
            if (row == null) continue;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < nm.size(); i++) {
                if (i > 0) sb.append("、");
                sb.append(nm.get(i));
            }
            String head = row.verdict == null || row.verdict.isEmpty() ? "" : row.verdict + "\n";
            row.verdict = head + "（同名引擎合并：" + sb + "）";
        }
        return out;
    }

    /** 引擎名归一化：小写、去掉空格标点，再剥掉 Labs/Antivirus 这类常见后缀。 */
    private static String engineKey(String name) {
        if (name == null) return "";
        String k = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]", "");
        String[] suffixes = {"antivirus", "security", "software", "labs", "lab", "gmbh", "inc", "av"};
        for (String suffix : suffixes) {
            if (k.length() > suffix.length() + 2 && k.endsWith(suffix)) {
                k = k.substring(0, k.length() - suffix.length());
            }
        }
        return k;
    }

    private static int engineRank(int kind) {
        if (kind == EngineRow.KIND_DETECTED) return 3;
        if (kind == EngineRow.KIND_SUSPICIOUS) return 2;
        if (kind == EngineRow.KIND_UNKNOWN) return 1;
        return 0;
    }

    /** 一个平台的引擎明细：检出 / 可疑 / 超时未知 全展示，未检出的先给前几条，可展开。 */
    private void renderEngines(List<EngineRow> engineRows, final ProviderResult r) {
        List<EngineRow> detected = new ArrayList<>();
        List<EngineRow> suspicious = new ArrayList<>();
        List<EngineRow> unknown = new ArrayList<>();
        final List<EngineRow> cleanRows = new ArrayList<>();
        for (EngineRow e : engineRows) {
            if (e.kind == EngineRow.KIND_DETECTED) detected.add(e);
            else if (e.kind == EngineRow.KIND_SUSPICIOUS) suspicious.add(e);
            else if (e.kind == EngineRow.KIND_CLEAN) cleanRows.add(e);
            else unknown.add(e);
        }

        if (detected.isEmpty() && suspicious.isEmpty() && unknown.isEmpty() && cleanRows.isEmpty()) {
            addRow("没有逐引擎明细", r.message, C_MUTED);
            return;
        }

        if (!detected.isEmpty()) {
            addHeader(listContainer, "检出 " + detected.size(), C_BAD);
            for (EngineRow e : detected) {
                String verdict = translateThreat(e.verdict);
                if (isFalsePositiveProne(e.engine)) {
                    verdict = verdict + "\n（该引擎误报率较高，结果仅供参考）";
                }
                addRow(e.engine, verdict, C_BAD);
            }
        }
        if (!suspicious.isEmpty()) {
            addHeader(listContainer, "可疑 " + suspicious.size(), C_WARN);
            for (EngineRow e : suspicious) addRow(e.engine, translateThreat(e.verdict), C_WARN);
        }
        if (!unknown.isEmpty()) {
            addHeader(listContainer, "超时 / 未识别 " + unknown.size(), C_WARN);
            for (EngineRow e : unknown) addRow(e.engine, e.verdict, C_WARN);
        }
        if (!cleanRows.isEmpty()) {
            addHeader(listContainer, "未检出 " + cleanRows.size(), C_OK);
            int show = Math.min(CLEAN_PREVIEW, cleanRows.size());
            for (int i = 0; i < show; i++) addRow(cleanRows.get(i).engine, "未检出", C_OK);
            final int rest = cleanRows.size() - show;
            if (rest > 0) {
                final View more = addRow("展开其余 " + rest + " 个未检出引擎", "点击展开", C_ACCENT);
                more.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int index = listContainer.indexOfChild(more);
                        listContainer.removeView(more);
                        for (int i = CLEAN_PREVIEW; i < cleanRows.size(); i++) {
                            View card = buildCard(cleanRows.get(i).engine, "未检出", C_OK);
                            listContainer.addView(card, index + (i - CLEAN_PREVIEW));
                        }
                    }
                });
            }
        }
    }

    private void addPlatformHeader(final ProviderResult r) {
        View v = LayoutInflater.from(this).inflate(R.layout.item_platform_header, listContainer, false);
        TextView name = v.findViewById(R.id.tv_platform_name);
        TextView summary = v.findViewById(R.id.tv_platform_summary);
        TextView message = v.findViewById(R.id.tv_platform_message);

        name.setText(r.providerName);
        summary.setText(r.summaryText());
        if (r.hasReport()) {
            summary.setTextColor(r.detected > 0 ? C_BAD : C_OK);
        } else if (r.status == ProviderResult.STATUS_NO_KEY || r.status == ProviderResult.STATUS_DISABLED) {
            summary.setTextColor(C_MUTED);
        } else if (r.status == ProviderResult.STATUS_NO_RECORD) {
            summary.setTextColor(C_TEXT2);
        } else {
            summary.setTextColor(C_WARN);
        }
        if (r.message != null && !r.message.isEmpty() && r.hasReport()) {
            message.setText(r.message);
            message.setVisibility(View.VISIBLE);
        } else {
            message.setVisibility(View.GONE);
        }
        if (r.raw != null && !r.raw.isEmpty()) {
            v.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v2) {
                    new CopyDialog(ResultActivity.this, r.providerName + " 原始返回：\n" + r.raw).show();
                    return true;
                }
            });
        }
        v.setAlpha(0f);
        v.animate().alpha(1f).setDuration(260).setStartDelay(animCount * 20L).start();
        listContainer.addView(v);
    }

    // ---------------------------------------------------------------- 上传 VirusTotal

    private void bindUploadButton() {
        TextView btn = findViewById(R.id.btn_upload_vt);
        final CloudProvider vt = ProviderRegistry.byId(this, "virustotal");
        boolean canUpload = vt != null && vt.supportsUpload()
                && !localPath.isEmpty() && new File(localPath).exists()
                && ProviderStore.isSelected(this, "virustotal");
        if (!canUpload) {
            btn.setVisibility(View.GONE);
            return;
        }
        btn.setVisibility(View.VISIBLE);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new ConfirmDialog(ResultActivity.this)
                        .setTitleText("上传到 VirusTotal")
                        .setMessage("VirusTotal 没有这个文件的记录时，可以把整个文件上传给它分析。\n\n"
                                + "上传会消耗 VirusTotal 的配额（免费版每天 500 次请求、单文件 32MB 以内），"
                                + "并且会把文件内容交给第三方平台。是否继续？")
                        .setPositive("上传分析", new ConfirmDialog.OnClickListener() {
                            @Override
                            public void onClick() {
                                doVtUpload();
                            }
                        })
                        .setNegative("取消", null)
                        .show();
            }
        });
    }

    private void doVtUpload() {
        final String key = ProviderStore.getKey(this, "virustotal");
        final LoadingDialog loading = new LoadingDialog(this);
        loading.setTitleText("上传 VirusTotal");
        loading.setMessage("正在上传文件...");
        loading.show();

        new Thread(new Runnable() {
            @Override
            public void run() {
                final VirusTotalUploader.UploadResult up = VirusTotalUploader.upload(new File(localPath), key);
                if (!up.ok) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            loading.dismiss();
                            new ConfirmDialog(ResultActivity.this)
                                    .setTitleText("上传未完成")
                                    .setMessage(up.message)
                                    .setPositive("知道了", null)
                                    .hideNegative()
                                    .show();
                        }
                    });
                    return;
                }

                // 轮询分析任务：每 12 秒一次，最多 10 次（约 2 分钟）
                ProviderResult finalResult = null;
                String lastMessage = "VirusTotal 还在分析中，稍后重新查询即可看到结果";
                for (int i = 0; i < 10; i++) {
                    try {
                        Thread.sleep(12000L);
                    } catch (InterruptedException ignored) {
                        break;
                    }
                    ProviderResult pr = VirusTotalUploader.pollAnalysis(up.analysisId, key);
                    if (pr.status == ProviderResult.STATUS_OK) {
                        finalResult = pr;
                        break;
                    }
                    if (pr.status != ProviderResult.STATUS_ANALYZING) {
                        lastMessage = pr.message;
                        break;
                    }
                    final int step = i + 1;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            loading.setMessage("VirusTotal 正在分析，第 " + step + "/10 次轮询...");
                        }
                    });
                }

                final ProviderResult result = finalResult;
                final String message = lastMessage;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        loading.dismiss();
                        if (result != null) {
                            replaceVtResult(result);
                            Toast.makeText(ResultActivity.this, "VirusTotal 分析完成", Toast.LENGTH_SHORT).show();
                        } else {
                            new ConfirmDialog(ResultActivity.this)
                                    .setTitleText("已提交分析")
                                    .setMessage(message + "\n\n分析任务 ID：" + up.analysisId
                                            + "\n稍后在哈希页重新查询这个文件的 SHA256 即可看到结果。")
                                    .setPositive("知道了", null)
                                    .hideNegative()
                                    .show();
                        }
                    }
                });
            }
        }).start();
    }

    private void replaceVtResult(ProviderResult vtResult) {
        boolean replaced = false;
        for (int i = 0; i < results.size(); i++) {
            if ("virustotal".equals(results.get(i).providerId)) {
                results.set(i, vtResult);
                replaced = true;
                break;
            }
        }
        if (!replaced) results.add(vtResult);
        packJson = ProviderResult.pack(hash, fileName, results);

        HistoryDbHelper db = new HistoryDbHelper(this);
        int detected = 0;
        for (ProviderResult r : results) detected += r.detected;
        String risk = detected == 0 ? "安全" : (detected <= 2 ? "可疑" : "危险");
        db.updateStatus(hash, packJson, "0", "VirusTotal 上传分析完成", risk);

        render();
    }

    // ---------------------------------------------------------------- 深度分析 / 分享

    private void bindDeepAnalysis() {
        LinearLayout layoutDeep = findViewById(R.id.layout_deep_analysis);
        String deepPkg = getIntent().getStringExtra("deep_pkg");
        if (deepPkg == null || deepPkg.isEmpty()) {
            layoutDeep.setVisibility(View.GONE);
            return;
        }
        layoutDeep.setVisibility(View.VISIBLE);
        ((TextView) findViewById(R.id.tv_deep_pkg)).setText(deepPkg);
        ((TextView) findViewById(R.id.tv_deep_danger_perm))
                .setText(String.valueOf(getIntent().getIntExtra("deep_danger_perm", 0)));
        ((TextView) findViewById(R.id.tv_deep_all_perm))
                .setText(String.valueOf(getIntent().getIntExtra("deep_all_perm", 0)));
        ((TextView) findViewById(R.id.tv_deep_comp))
                .setText(String.valueOf(getIntent().getIntExtra("deep_comp_count", 0)));

        StringBuilder verStr = new StringBuilder();
        if (getIntent().getBooleanExtra("deep_is_v1", false)) verStr.append("V1  ");
        if (getIntent().getBooleanExtra("deep_is_v2", false)) verStr.append("V2  ");
        if (getIntent().getBooleanExtra("deep_is_v3", false)) verStr.append("V3");
        if (verStr.length() == 0) verStr.append("无签名");
        ((TextView) findViewById(R.id.tv_deep_sign_ver)).setText(verStr.toString().trim());
        ((TextView) findViewById(R.id.tv_deep_sign_md5))
                .setText("MD5: " + getIntent().getStringExtra("deep_sig_md5"));
        ((TextView) findViewById(R.id.tv_deep_sign_sha256))
                .setText("SHA256: " + getIntent().getStringExtra("deep_sig_sha256"));
    }

    private void bindShare() {
        View btnShareTop = findViewById(R.id.btn_share_top);
        btnShareTop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showShareMenu(v);
            }
        });
    }

    private void showShareMenu(final View anchor) {
        final android.app.Dialog d = new android.app.Dialog(this);
        d.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.dialog_menu);
        ((TextView) d.findViewById(R.id.tv_menu_title)).setText("分享与导出");

        TextView image = d.findViewById(R.id.opt_menu_1);
        TextView text = d.findViewById(R.id.opt_menu_2);
        image.setText("生成分享图片");
        text.setText("导出文本并分享");

        image.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                int[] location = new int[2];
                anchor.getLocationOnScreen(location);
                new ShareImageDialog(ResultActivity.this, fileName, riskLabel, statsText,
                        location[0], location[1]).show();
            }
        });
        text.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                exportAsText();
            }
        });

        d.show();
        DialogUi.applyStandard(d);
        if (d.getWindow() != null) DialogUi.rippleAll(this, d.getWindow().getDecorView());
    }

    private void exportAsText() {
        StringBuilder sb = new StringBuilder();
        sb.append("FileProbe 通用版 检测报告\n");
        sb.append("文件：").append(fileName).append("\n");
        if (!hash.isEmpty()) sb.append("哈希：").append(hash).append("\n");
        sb.append("结论：").append(riskLabel).append("\n\n");
        for (ProviderResult r : results) {
            sb.append("[").append(r.providerName).append("] ").append(r.summaryText()).append("\n");
            if (r.hasReport()) {
                if (r.detected > 0) {
                    for (EngineRow e : dedupeEngines(r.engines)) {
                        if (e.kind == EngineRow.KIND_DETECTED) {
                            sb.append("  ").append(e.engine).append("：").append(e.verdict).append("\n");
                        }
                    }
                }
            } else {
                sb.append("  ").append(r.message).append("\n");
            }
        }
        sb.append("\n检测数据来自本机所配置的第三方平台 API，结果仅供参考。\n");
        final String body = sb.toString();
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, "FileProbe 检测报告 - " + fileName);
            if (body.length() > 20000) {
                // 引擎明细很多时整段文本会超过 Binder 限制，改写成文件再分享
                java.io.File dir = new java.io.File(getCacheDir(), "export");
                if (!dir.exists()) dir.mkdirs();
                String safeName = (fileName == null || fileName.trim().isEmpty() ? "report" : fileName)
                        .replaceAll("[\\\\/:*?\"<>|]", "_");
                java.io.File out = new java.io.File(dir, "FileProbe_" + safeName + ".txt");
                try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                    fos.write(body.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                }
                android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(this,
                        "com.xikeworks.fileprobe.universal.fileprovider", out);
                send.setType("text/plain");
                send.putExtra(Intent.EXTRA_STREAM, uri);
                send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                send.putExtra(Intent.EXTRA_TEXT, body);
            }
            startActivity(Intent.createChooser(send, "分享检测结果"));
        } catch (Exception e) {
            Ui.toast(this, "分享失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
        }
    }

    // ---------------------------------------------------------------- 行构造

    private void addHeader(LinearLayout container, String title, int color) {
        TextView tv = new TextView(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 14, 0, 10);
        tv.setLayoutParams(lp);
        tv.setText(title);
        tv.setTextSize(13);
        tv.setTextColor(color);
        tv.setTypeface(null, android.graphics.Typeface.BOLD);

        android.graphics.drawable.GradientDrawable drawable = new android.graphics.drawable.GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(4);
        drawable.setBounds(0, 0, 10, 10);
        tv.setCompoundDrawables(drawable, null, null, null);
        tv.setCompoundDrawablePadding(14);

        container.addView(tv);
    }

    /** 构造一行引擎卡片，不加入容器（展开时按位置插入用）。 */
    private View buildCard(String name, String result, int resultColor) {
        View card = LayoutInflater.from(this).inflate(R.layout.item_engine_geek, listContainer, false);
        TextView tvName = card.findViewById(R.id.tv_engine_name);
        TextView tvResult = card.findViewById(R.id.tv_engine_result);
        tvName.setText(name);
        tvResult.setText(result);
        tvResult.setTextColor(resultColor);
        tvName.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                new CopyDialog(ResultActivity.this, ((TextView) v).getText().toString()).show();
                return true;
            }
        });
        tvResult.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                new CopyDialog(ResultActivity.this, ((TextView) v).getText().toString()).show();
                return true;
            }
        });
        return card;
    }

    /** 追加一行引擎卡片，带轻微入场动画。 */
    private View addRow(String name, String result, int resultColor) {
        View card = buildCard(name, result, resultColor);
        card.setAlpha(0f);
        card.setTranslationY(50f);
        card.animate().alpha(1f).translationY(0f)
                .setDuration(320)
                .setStartDelay(Math.min(animCount, 24) * 16L)
                .start();
        animCount++;
        listContainer.addView(card);
        return card;
    }

    private boolean isFalsePositiveProne(String engineName) {
        for (String name : FALSE_POSITIVE_PRONE) {
            if (name.equalsIgnoreCase(engineName)) return true;
        }
        return false;
    }

    private String translateThreat(String malname) {
        if (malname == null || malname.isEmpty()) return "";
        if (!SettingsActivity.isTranslateEnabled(this)) return malname;
        String lower = malname.toLowerCase();
        if (lower.contains("trojan")) return malname + "（木马）";
        if (lower.contains("riskware")) return malname + "（风险软件）";
        if (lower.contains("spy")) return malname + "（间谍软件）";
        if (lower.contains("adware")) return malname + "（广告软件）";
        if (lower.contains("ransom")) return malname + "（勒索软件）";
        if (lower.contains("worm")) return malname + "（蠕虫）";
        if (lower.contains("hacktool")) return malname + "（黑客工具）";
        if (lower.contains("exploit")) return malname + "（漏洞利用）";
        if (lower.contains("pup")) return malname + "（潜在有害应用）";
        return malname;
    }
}
