package com.xikeworks.fileprobe.universal;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class FileFragment extends Fragment {

    private static final int REQUEST_PICK_FILE = 4001;

    private RecyclerView rvHistory;
    private TextView tvEmptyHint;
    private HistoryAdapter adapter;
    private HistoryDbHelper dbHelper;
    private LoadingDialog activeLoading;

    private LoadingDialog track(LoadingDialog d) {
        activeLoading = d;
        return d;
    }

    @Override
    public void onDestroyView() {
        if (activeLoading != null) {
            try { activeLoading.dismiss(); } catch (Exception ignored) {}
            activeLoading = null;
        }
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        if (dbHelper != null) {
            try { dbHelper.close(); } catch (Exception ignored) {}
        }
        super.onDestroy();
    }

    private DashboardView dashboardView;
    private TextView tvLatency, tvCache;
    
    // 专门用来记录当前的上传任务，方便随时掐断

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_file, container, false);

        dbHelper = new HistoryDbHelper(getContext());
        rvHistory = v.findViewById(R.id.rv_history);
        tvEmptyHint = v.findViewById(R.id.tv_empty_hint);

        dashboardView = v.findViewById(R.id.dashboard_view);
        tvLatency = v.findViewById(R.id.tv_latency);
        tvCache = v.findViewById(R.id.tv_cache);

        rvHistory.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new HistoryAdapter(null, this::onHistoryClick);
        rvHistory.setAdapter(adapter);

        v.findViewById(R.id.btn_add_file).setOnClickListener(view -> pickFile());
        v.findViewById(R.id.btn_settings).setOnClickListener(view ->
                startActivity(new Intent(getContext(), SettingsActivity.class)));

        v.findViewById(R.id.btn_clear_history).setOnClickListener(view -> {
            dbHelper.clearAll();
            loadHistory();
        });

        v.findViewById(R.id.btn_refresh).setOnClickListener(view -> checkNetworkStatus());

        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        loadHistory();
        checkNetworkStatus();
        updateCacheCount();
        applyPlatformUi();
    }

    private void loadHistory() {
        List<HistoryItem> list = dbHelper.getAll();
        if (list.isEmpty()) {
            rvHistory.setVisibility(View.GONE);
            tvEmptyHint.setVisibility(View.VISIBLE);
        } else {
            rvHistory.setVisibility(View.VISIBLE);
            tvEmptyHint.setVisibility(View.GONE);
            adapter = new HistoryAdapter(list, this::onHistoryClick);
            rvHistory.setAdapter(adapter);
        }
    }

    /** 按当前平台的能力决定这张卡能做什么：不支持文件上传的平台，这里就只做本地哈希查询。 */
    private void applyPlatformUi() {
        View v = getView();
        if (v == null) return;
        TextView title = v.findViewById(R.id.tv_add_file_title);
        TextView sub = v.findViewById(R.id.tv_add_file_sub);
        com.xikeworks.fileprobe.universal.cloud.CloudProvider p =
                com.xikeworks.fileprobe.universal.cloud.ProviderStore.effectiveProvider(getContext());
        boolean canUpload = p != null && p.supportsUpload();
        if (title != null) title.setText(canUpload ? "上传文件检测" : "文件哈希检测");
        if (sub != null) {
            if (p == null) {
                sub.setText("还没有可用平台，先去设置里选一家并填好 Key");
            } else if (canUpload) {
                sub.setText("点击选择任意文件，先在本机算哈希，需要时可上传给 " + p.displayName());
            } else {
                sub.setText("点击选择文件，本机算哈希后查询 " + p.displayName() + "（该平台不支持文件上传）");
            }
        }
    }

    private void updateCacheCount() {
        List<HistoryItem> list = dbHelper.getAll();
        tvCache.setText(String.valueOf(list == null ? 0 : list.size()));
    }

    /** 顶部状态：先看有没有可用的平台，再看网络。没配 Key 不等于网络离线。 */
    private void checkNetworkStatus() {
        if (dashboardView == null) return;

        final int ready = com.xikeworks.fileprobe.universal.cloud.ProviderStore.readyCount(getContext());
        if (!SettingsActivity.isCloudQueryEnabled(getContext())) {
            dashboardView.setState(DashboardView.STATE_UNCONFIGURED, "云端已关闭");
            tvLatency.setText("未开启");
            tvLatency.setTextColor(0xFF9AA1AC);
            return;
        }
        if (ready == 0) {
            dashboardView.setState(DashboardView.STATE_UNCONFIGURED, "未配置平台");
            tvLatency.setText("待配置");
            tvLatency.setTextColor(0xFFD97706);
            return;
        }

        dashboardView.setState(DashboardView.STATE_CHECKING, "连接中");
        tvLatency.setText("--");
        tvLatency.setTextColor(0xFF9AA1AC);

        final String url = probeUrl();
        new Thread(() -> {
            long startTime = System.currentTimeMillis();
            boolean reachable = false;
            String reason = "无法连接";
            try {
                OkHttpClient client = new OkHttpClient.Builder()
                        .connectTimeout(6, TimeUnit.SECONDS)
                        .readTimeout(6, TimeUnit.SECONDS)
                        .build();
                Request request = new Request.Builder().url(url).get().build();
                try (Response response = client.newCall(request).execute()) {
                    // 只要服务器回了 HTTP 状态，就说明网络与平台主机都是通的
                    reachable = response.code() > 0;
                    if (!reachable) reason = "无响应";
                }
            } catch (java.net.SocketTimeoutException e) {
                reason = "超时";
            } catch (java.net.UnknownHostException e) {
                reason = "域名解析失败";
            } catch (javax.net.ssl.SSLException e) {
                reason = "安全连接失败";
            } catch (Exception e) {
                reason = e.getClass().getSimpleName();
            }

            final long latency = System.currentTimeMillis() - startTime;
            final boolean ok = reachable;
            final String failReason = reason;
            Ui.post(() -> {
                if (dashboardView == null) return;
                if (ok) {
                    dashboardView.setState(DashboardView.STATE_CONNECTED, "已连接");
                    tvLatency.setText(latency + "ms");
                    tvLatency.setTextColor(0xFF22C55E);
                } else {
                    dashboardView.setState(DashboardView.STATE_OFFLINE, failReason);
                    tvLatency.setText(failReason);
                    tvLatency.setTextColor(0xFFEF4444);
                }
            });
        }).start();
    }

    private void onHistoryClick(HistoryItem item) {
        if ("scanning".equals(item.status)) {
            Toast.makeText(getContext(), "该文件后台正在扫描中，请稍后查看", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent intent = new Intent(getContext(), ResultActivity.class);
        intent.putExtra("rawJson", item.rawJson);
        intent.putExtra("code", item.code);
        intent.putExtra("msg", item.msg);
        intent.putExtra("fileName", item.fileName);
        startActivity(intent);
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_PICK_FILE);
    }

    @Override
    public void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_FILE && data != null) {
            Uri uri = data.getData();
            if (uri != null) uploadPickedFile(uri);
        }
    }

    private String getFileName(Uri uri) {
        String name = null;
        try {
            Cursor cursor = getContext().getContentResolver().query(uri, null, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) name = cursor.getString(idx);
                cursor.close();
            }
        } catch (Exception ignored) {}
        return name == null ? "unknown" : name;
    }

    /** 探测用地址：取已配置平台的主机根路径，只验证连通性。 */
    private String probeUrl() {
        com.xikeworks.fileprobe.universal.cloud.CloudProvider current =
                com.xikeworks.fileprobe.universal.cloud.ProviderStore.effectiveProvider(getContext());
        String endpoint = current == null ? null : current.endpoint();
        if (endpoint == null) return "https://www.virustotal.com/";
        try {
            java.net.URL u = new java.net.URL(endpoint);
            return u.getProtocol() + "://" + u.getHost() + "/";
        } catch (Exception e) {
            return "https://www.virustotal.com/";
        }
    }

    /** 选完文件：本地算哈希 -> 并发查所有已配置平台 -> 保存历史 -> 打开结果页。 */
    private void uploadPickedFile(Uri uri) {
        final String fileName = getFileName(uri);

        if (WhitelistManager.contains(getContext(), fileName)) {
            new ConfirmDialog(getContext())
                    .setTitleText("已在白名单")
                    .setMessage(fileName + " 在文件白名单里，已跳过本次扫描。\n\n可在「设置 - 文件白名单」里移除。")
                    .setPositive("知道了", null)
                    .hideNegative()
                    .show();
            return;
        }

        if (!SettingsActivity.isCloudQueryEnabled(getContext())) {
            new Thread(() -> {
                File tmp = null;
                try {
                    tmp = new File(getContext().getCacheDir(), "fp_local_" + System.currentTimeMillis() + ".bin");
                    copyToFile(uri, tmp);
                    final String md5 = HashUtil.md5(tmp);
                    final String sha256 = HashUtil.sha256(tmp);
                    if (getActivity() == null) return;
                    Ui.post(() -> new ConfirmDialog(getContext())
                            .setTitleText("云端查询已关闭")
                            .setMessage("文件：" + fileName
                                    + "\nMD5：" + (md5 == null ? "计算失败" : md5)
                                    + "\nSHA256：" + (sha256 == null ? "计算失败" : sha256)
                                    + "\n\n本次没有向任何平台发请求。需要平台检测请到设置里开启「上传云端查询」。")
                            .setPositive("知道了", null)
                            .hideNegative()
                            .show());
                } catch (Exception e) {
                    if (getActivity() == null) return;
                    Ui.toast(getContext(), "读取失败：" + e.getMessage());
                } finally {
                    if (tmp != null) tmp.delete();
                }
            }).start();
            return;
        }

        final int ready = com.xikeworks.fileprobe.universal.cloud.ProviderStore.readyCount(getContext());
        if (ready == 0) {
            new ConfirmDialog(getContext())
                    .setTitleText("还没有可用的查询平台")
                    .setMessage("通用版不内置任何 Key，查询前需要你自己配置。\n\n请到「设置 - 平台 Key 配置」填一家平台的 Key（VirusTotal、微步 ThreatBook、MetaDefender 或自定义接口），再在「设置 - 查询平台」里选中它。")
                    .setPositive("去配置", () -> startActivity(new Intent(getContext(), ProvidersActivity.class)))
                    .setNegative("取消", null)
                    .show();
            return;
        }

        final LoadingDialog loading = track(new LoadingDialog(getContext()));
        loading.setTitleText("查询中");
        loading.setMessage("正在计算哈希...");
        loading.show();

        new Thread(() -> {
            File tmp = null;
            try {
                cleanupOldTemp();
                tmp = new File(getContext().getCacheDir(), "fp_scan_" + System.currentTimeMillis() + ".bin");
                copyToFile(uri, tmp);

                final String md5 = HashUtil.md5(tmp);
                final String sha256 = HashUtil.sha256(tmp);
                if (sha256 == null) {
                    if (getActivity() == null) return;
                    Ui.post(() -> {
                        loading.dismiss();
                        Ui.toast(getContext(), "哈希计算失败，文件可能无法读取");
                    });
                    return;
                }

                final com.xikeworks.fileprobe.universal.cloud.CloudProvider current =
                        com.xikeworks.fileprobe.universal.cloud.ProviderStore.effectiveProvider(getContext());
                Ui.post(() -> loading.setMessage("正在查询 "
                        + (current == null ? "平台" : current.displayName()) + "..."));

                java.util.List<com.xikeworks.fileprobe.universal.cloud.ProviderResult> results =
                        com.xikeworks.fileprobe.universal.cloud.UniversalQuery.querySelectedBlocking(getContext(), sha256);
                final String pack = com.xikeworks.fileprobe.universal.cloud.ProviderResult.pack(sha256, fileName, results);
                final String risk = ScanFlow.riskLabel(results);
                final String msg = ScanFlow.summary(results);

                dbHelper.insert(fileName, risk, System.currentTimeMillis(), pack, "0", msg, sha256, md5, "completed");
                LocalCache.saveByHash(getContext(), sha256, pack, "0", msg);

                final String localPath = tmp.getAbsolutePath();
                Ui.post(() -> {
                    loading.dismiss();
                    if (getContext() == null) return;
                    startActivity(ScanFlow.resultIntent(getContext(), pack, fileName, sha256, localPath));
                    loadHistory();
                });
            } catch (Exception e) {
                if (tmp != null) tmp.delete();
                final String error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                Ui.post(() -> {
                    loading.dismiss();
                    if (getContext() == null) return;
                    new ConfirmDialog(getContext())
                            .setTitleText("查询未完成")
                            .setMessage("读取或查询失败：" + error)
                            .setPositive("知道了", null)
                            .hideNegative()
                            .show();
                });
            }
        }).start();
    }

    private void copyToFile(Uri uri, File dest) throws Exception {
        InputStream is = getContext().getContentResolver().openInputStream(uri);
        if (is == null) throw new Exception("无法打开所选文件");
        FileOutputStream fos = new FileOutputStream(dest);
        byte[] buf = new byte[8192];
        int len;
        while ((len = is.read(buf)) != -1) fos.write(buf, 0, len);
        fos.close();
        is.close();
    }

    /** 扫描用的临时副本只留最近一天，避免缓存目录越积越大。 */
    private void cleanupOldTemp() {
        try {
            File[] files = getContext().getCacheDir().listFiles();
            if (files == null) return;
            long cutoff = System.currentTimeMillis() - 24L * 3600L * 1000L;
            for (File f : files) {
                if (f.getName().startsWith("fp_scan_") && f.lastModified() < cutoff) f.delete();
            }
        } catch (Exception ignored) {
        }
    }
}
