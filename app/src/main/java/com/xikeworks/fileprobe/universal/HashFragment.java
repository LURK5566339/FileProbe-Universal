package com.xikeworks.fileprobe.universal;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

public class HashFragment extends Fragment {

    private EditText etPackage, etMd5, etSha1, etSha256;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_hash, container, false);

        etPackage = v.findViewById(R.id.et_package);
        etMd5 = v.findViewById(R.id.et_md5);
        etSha1 = v.findViewById(R.id.et_sha1);
        etSha256 = v.findViewById(R.id.et_sha256);

        v.findViewById(R.id.btn_query_one).setOnClickListener(view -> doQuery(false));
        v.findViewById(R.id.btn_query_all).setOnClickListener(view -> doQuery(true));

        return v;
    }

    private void doQuery(boolean combined) {
        String pkg = etPackage.getText().toString().trim();
        String md5 = etMd5.getText().toString().trim().toLowerCase();
        String sha1 = etSha1.getText().toString().trim().toLowerCase();
        String sha256 = etSha256.getText().toString().trim().toLowerCase();

        String targetHash = null;
        
        if (!md5.isEmpty()) targetHash = md5;
        else if (!sha1.isEmpty()) targetHash = sha1;
        else if (!sha256.isEmpty()) targetHash = sha256;

        if (targetHash == null) {
            if (!pkg.isEmpty()) {
                Toast.makeText(getContext(), "平台不支持按包名直查，请提供哈希值", Toast.LENGTH_LONG).show();
            } else {
                Toast.makeText(getContext(), "请至少填写一项", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (!isValidHash(targetHash)) {
            Toast.makeText(getContext(), "哈希格式不正确", Toast.LENGTH_SHORT).show();
            return;
        }

        if (!SettingsActivity.isCloudQueryEnabled(getContext())) {
            Toast.makeText(getContext(), "已关闭云端查询，请到设置里开启后再查", Toast.LENGTH_LONG).show();
            return;
        }

        final int ready = com.xikeworks.fileprobe.universal.cloud.ProviderStore.readyCount(getContext());
        if (ready == 0) {
            new ConfirmDialog(getContext())
                    .setTitleText("还没有可用的查询平台")
                    .setMessage("通用版不内置任何 Key。请到「设置 - 平台 Key 配置」填一家平台的 Key，再在「设置 - 查询平台」里选中它。")
                    .setPositive("去配置", () -> startActivity(new Intent(getContext(), ProvidersActivity.class)))
                    .setNegative("取消", null)
                    .show();
            return;
        }

        final LoadingDialog loading = new LoadingDialog(getContext());
        loading.setTitleText("查询中");
        com.xikeworks.fileprobe.universal.cloud.CloudProvider current =
                com.xikeworks.fileprobe.universal.cloud.ProviderStore.effectiveProvider(getContext());
        loading.setMessage("正在查询 " + (current == null ? "平台" : current.displayName()) + "...");
        loading.show();

        final String finalHash = targetHash;
        final String label = pkg.isEmpty() ? "哈希查询" : pkg;

        new Thread(() -> {
            String pack = null;
            String failure = null;
            try {
                java.util.List<com.xikeworks.fileprobe.universal.cloud.ProviderResult> results =
                        com.xikeworks.fileprobe.universal.cloud.UniversalQuery.querySelectedBlocking(getContext(), finalHash);
                pack = com.xikeworks.fileprobe.universal.cloud.ProviderResult.pack(finalHash, label, results);
                final String msg = ScanFlow.summary(results);
                LocalCache.saveByHash(getContext(), finalHash, pack, "0", msg);
            } catch (Throwable e) {
                failure = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            final String resultPack = pack;
            final String error = failure;
            Ui.post(() -> {
                loading.dismiss();
                if (!isAdded() || getContext() == null) return;
                if (resultPack != null) {
                    startActivity(ScanFlow.resultIntent(getContext(), resultPack, label, finalHash, ""));
                } else {
                    new ConfirmDialog(getContext())
                            .setTitleText("查询没有完成")
                            .setMessage("查询过程中出错：" + error + "\n\n已配置的平台会各自返回结果，单个平台失败不会影响其它平台；这次是整体流程中断，请重试一次。")
                            .setPositive("知道了", null)
                            .hideNegative()
                            .show();
                }
            });
        }).start();
    }

    private boolean isValidHash(String hash) {
        if (hash == null) return false;
        if (hash.length() == 32 && hash.matches("[a-f0-9]{32}")) return true;
        if (hash.length() == 40 && hash.matches("[a-f0-9]{40}")) return true;
        if (hash.length() == 64 && hash.matches("[a-f0-9]{64}")) return true;
        return false;
    }
}