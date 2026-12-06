package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

public class AppFragment extends Fragment {

    private RecyclerView recyclerView;
    private AppListAdapter adapter;
    private TextView tvFilter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_app, container, false);

        tvFilter = v.findViewById(R.id.tv_filter);
        recyclerView = v.findViewById(R.id.rv_apps);
        recyclerView.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new AppListAdapter(getActivity().getPackageManager(), this::onItemClick);
        recyclerView.setAdapter(adapter);

        tvFilter.setOnClickListener(view -> showFilterDialog());

        EditText etSearch = v.findViewById(R.id.et_search);
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                adapter.setKeyword(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        loadInstalledApps();
        return v;
    }

    private void showFilterDialog() {
        Dialog dialog = new Dialog(getContext());
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_filter);
        
        DialogUi.applyStandard(dialog);

        View optAll = dialog.findViewById(R.id.opt_all);
        View optUser = dialog.findViewById(R.id.opt_user);
        View optSystem = dialog.findViewById(R.id.opt_system);
        TextView tvAll = dialog.findViewById(R.id.tv_all);
        TextView tvUser = dialog.findViewById(R.id.tv_user);
        TextView tvSystem = dialog.findViewById(R.id.tv_system);

        int activeColor = ContextCompat.getColor(getContext(), R.color.accent);
        int inactiveColor = ContextCompat.getColor(getContext(), R.color.text_secondary);
        int activeBg = R.drawable.card_bg; 
        int inactiveBg = R.drawable.input_bg;

        int current = adapter.getFilter();
        updateOptState(current == 0, optAll, tvAll, activeColor, inactiveColor, activeBg, inactiveBg);
        updateOptState(current == 1, optUser, tvUser, activeColor, inactiveColor, activeBg, inactiveBg);
        updateOptState(current == 2, optSystem, tvSystem, activeColor, inactiveColor, activeBg, inactiveBg);

        optAll.setOnClickListener(v -> {
            adapter.setFilter(AppListAdapter.FILTER_ALL);
            tvFilter.setText("全部");
            dialog.dismiss();
        });

        optUser.setOnClickListener(v -> {
            adapter.setFilter(AppListAdapter.FILTER_USER);
            tvFilter.setText("用户");
            dialog.dismiss();
        });

        optSystem.setOnClickListener(v -> {
            adapter.setFilter(AppListAdapter.FILTER_SYSTEM);
            tvFilter.setText("系统");
            dialog.dismiss();
        });

        dialog.show();
    }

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

    /** 只有界面还活着才往主线程投递，避免切走页面后 getActivity() 为 null 空指针。 */
    private void ui(Runnable action) {
        android.app.Activity activity = getActivity();
        if (activity == null || activity.isFinishing()) return;
        activity.runOnUiThread(() -> {
            if (isAdded() && getActivity() != null) action.run();
        });
    }

    private void updateOptState(boolean isSelected, View view, TextView tv, int activeColor, int inactiveColor, int activeBg, int inactiveBg) {
        if (isSelected) {
            view.setBackgroundResource(activeBg);
            tv.setTextColor(activeColor);
            tv.setTypeface(null, android.graphics.Typeface.BOLD);
        } else {
            view.setBackgroundResource(inactiveBg);
            tv.setTextColor(inactiveColor);
            tv.setTypeface(null, android.graphics.Typeface.NORMAL);
        }
    }

    private void loadInstalledApps() {
        final LoadingDialog loading = track(new LoadingDialog(getContext()));
        loading.setTitleText("加载应用");
        loading.setMessage("正在读取已安装应用...");
        loading.show();

        final PackageManager pm = getContext().getPackageManager();
        new Thread(() -> {
            List<AppInfoItem> result = new ArrayList<>();
            try {
                List<ApplicationInfo> apps = pm.getInstalledApplications(0);
                for (ApplicationInfo ai : apps) {
                    AppInfoItem item = new AppInfoItem();
                    item.label = pm.getApplicationLabel(ai).toString();
                    item.packageName = ai.packageName;
                    item.apkPath = ai.sourceDir;
                    item.isSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
                    result.add(item);
                }
                result.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
            } catch (Throwable ignored) {
            }
            final List<AppInfoItem> data = result;
            ui(() -> {
                loading.dismiss();
                adapter.setData(data);
            });
        }).start();
    }

    private void onItemClick(AppInfoItem item) {
        if (WhitelistManager.contains(getContext(), item.packageName)
                || WhitelistManager.contains(getContext(), item.label)) {
            new ConfirmDialog(getContext())
                    .setTitleText("已在白名单")
                    .setMessage(item.label + "（" + item.packageName + "）在白名单里，已跳过扫描。")
                    .setPositive("知道了", null)
                    .hideNegative()
                    .show();
            return;
        }
        if (item.apkPath == null) {
            Toast.makeText(getContext(), "无法读取该应用路径", Toast.LENGTH_SHORT).show();
            return;
        }

        File apk = new File(item.apkPath);
        if (!apk.exists()) {
            Toast.makeText(getContext(), "APK 文件不可读", Toast.LENGTH_SHORT).show();
            return;
        }

        // 本地深度分析：放到后台线程，主线程不解析 APK（以前点一下会卡住好几秒）
        if (!SettingsActivity.isDeepScanEnabled(getContext())) {
            // 关掉深度分析：不再解析权限/组件/签名，直接进确认框
            showAnalysisDialog(item, apk, null);
            return;
        }

        final LoadingDialog loading = track(new LoadingDialog(getContext()));
        loading.setTitleText("深度分析");
        loading.setMessage("正在解析 APK 结构...");
        loading.show();

        final Context ctx = getContext();
        final AppInfoItem targetItem = item;
        final File targetApk = apk;
        new Thread(() -> {
            final ApkDeepAnalyzer.ScanResult deepResult = ApkDeepAnalyzer.analyze(ctx, targetApk.getAbsolutePath());
            ui(() -> {
                loading.dismiss();
                showAnalysisDialog(targetItem, targetApk, deepResult);
            });
        }).start();
    }

    private void showAnalysisDialog(AppInfoItem item, File apk, ApkDeepAnalyzer.ScanResult deepResult) {
        StringBuilder msgBuilder = new StringBuilder();
        msgBuilder.append("包名：").append(item.packageName);
        
        if (deepResult != null) {
            msgBuilder.append("\n危险权限：").append(deepResult.dangerousPermissions.size()).append(" 个");
            msgBuilder.append("\n权限总数：").append(deepResult.allPermissions.size()).append(" 个");
            msgBuilder.append("\n四大组件：").append(deepResult.totalComponents).append(" 个");
            
            String signStr = "";
            if (deepResult.isV1Signed) signStr += "V1 ";
            if (deepResult.isV2Signed) signStr += "V2 ";
            if (deepResult.isV3Signed) signStr += "V3 ";
            if (signStr.isEmpty()) signStr = "无";
            msgBuilder.append("\n签名版本：").append(signStr.trim());
        }
        
        msgBuilder.append("\n\n是否计算哈希并查询？");

        final ApkDeepAnalyzer.ScanResult finalDeepResult = deepResult;

        new ConfirmDialog(getContext())
                .setTitleText(item.label)
                .setMessage(msgBuilder.toString())
                .setPositive("查询", () -> doHashAndQuery(item, apk, finalDeepResult))
                .setNegative("取消", null)
                .show();
    }

    private void doHashAndQuery(final AppInfoItem item, final File apk, final ApkDeepAnalyzer.ScanResult deepResult) {
        if (!SettingsActivity.isCloudQueryEnabled(getContext())) {
            new ConfirmDialog(getContext())
                    .setTitleText("云端查询已关闭")
                    .setMessage("设置里的「上传云端查询」是关闭状态，本次只在本地计算哈希，不上传文件。\n\n需要平台检测时，请在设置里重新开启。")
                    .setPositive("知道了", null)
                    .hideNegative()
                    .show();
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

        final LoadingDialog loading = track(new LoadingDialog(getContext()));
        loading.setTitleText("计算哈希");
        loading.setMessage("正在计算 SHA256...");
        loading.show();

        new Thread(() -> {
            final String md5 = HashUtil.md5(apk);
            final String sha256 = HashUtil.sha256(apk);
            if (sha256 == null) {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    loading.dismiss();
                    Toast.makeText(getContext(), "哈希计算失败", Toast.LENGTH_SHORT).show();
                });
                return;
            }

            LocalCache.Entry cached = LocalCache.load(getContext(), item.packageName, md5);
            if (cached != null && com.xikeworks.fileprobe.universal.cloud.ProviderResult.isUniversalPack(cached.rawJson)) {
                if (getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    loading.dismiss();
                    Intent intent = ScanFlow.resultIntent(getContext(), cached.rawJson,
                            item.label + ".apk", sha256, apk.getAbsolutePath());
                    passDeepResult(intent, deepResult);
                    startActivity(intent);
                });
                return;
            }

            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                com.xikeworks.fileprobe.universal.cloud.CloudProvider cur =
                        com.xikeworks.fileprobe.universal.cloud.ProviderStore.effectiveProvider(getContext());
                loading.setMessage("正在查询 " + (cur == null ? "平台" : cur.displayName()) + "...");
            });

            java.util.List<com.xikeworks.fileprobe.universal.cloud.ProviderResult> results =
                    com.xikeworks.fileprobe.universal.cloud.UniversalQuery.querySelectedBlocking(getContext(), sha256);
            final String pack = com.xikeworks.fileprobe.universal.cloud.ProviderResult.pack(sha256, item.label + ".apk", results);
            final String msg = ScanFlow.summary(results);
            LocalCache.save(getContext(), item.packageName, md5, pack, "0", msg);

            if (getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                loading.dismiss();
                Intent intent = ScanFlow.resultIntent(getContext(), pack,
                        item.label + ".apk", sha256, apk.getAbsolutePath());
                passDeepResult(intent, deepResult);
                startActivity(intent);
            });
        }).start();
    }

    private void passDeepResult(Intent intent, ApkDeepAnalyzer.ScanResult deepResult) {
        if (deepResult != null) {
            intent.putExtra("deep_pkg", deepResult.packageName);
            intent.putExtra("deep_danger_perm", deepResult.dangerousPermissions.size());
            intent.putExtra("deep_all_perm", deepResult.allPermissions.size());
            intent.putExtra("deep_comp_count", deepResult.totalComponents);
            intent.putExtra("deep_is_v1", deepResult.isV1Signed);
            intent.putExtra("deep_is_v2", deepResult.isV2Signed);
            intent.putExtra("deep_is_v3", deepResult.isV3Signed);
            intent.putExtra("deep_sig_md5", deepResult.signatureMD5);
            intent.putExtra("deep_sig_sha256", deepResult.signatureSHA256);
        }
    }
}