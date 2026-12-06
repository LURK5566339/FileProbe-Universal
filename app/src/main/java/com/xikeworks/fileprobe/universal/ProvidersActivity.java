package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.xikeworks.fileprobe.universal.cloud.CloudProvider;
import com.xikeworks.fileprobe.universal.cloud.CustomProvider;
import com.xikeworks.fileprobe.universal.cloud.ProviderRegistry;
import com.xikeworks.fileprobe.universal.cloud.ProviderResult;
import com.xikeworks.fileprobe.universal.cloud.ProviderStore;

/**
 * 平台 Key 配置页：每个平台单独填 Key、单独测连通性，右侧开关选的是「当前查询平台」，
 * 一次只查一家。自定义接口在这里配置 URL 模板、方法、请求头与参数模板。
 */
public class ProvidersActivity extends AppCompatActivity {

    private TextView tvVt, tvTb, tvMd, tvCustom;
    private Switch swVt, swTb, swMd, swCustom;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_providers);

        tvVt = findViewById(R.id.tv_vt_status);
        tvTb = findViewById(R.id.tv_tb_status);
        tvMd = findViewById(R.id.tv_md_status);
        tvCustom = findViewById(R.id.tv_custom_status);
        swVt = findViewById(R.id.sw_vt);
        swTb = findViewById(R.id.sw_tb);
        swMd = findViewById(R.id.sw_md);
        swCustom = findViewById(R.id.sw_custom);

        findViewById(R.id.btn_providers_back).setOnClickListener(v -> finish());

        findViewById(R.id.row_vt).setOnClickListener(v -> openKeyDialog("virustotal"));
        findViewById(R.id.row_tb).setOnClickListener(v -> openKeyDialog("threatbook"));
        findViewById(R.id.row_md).setOnClickListener(v -> openKeyDialog("metadefender"));
        findViewById(R.id.row_custom).setOnClickListener(v -> openCustomDialog());

        swVt.setOnCheckedChangeListener((b, checked) -> pickPlatform("virustotal", checked));
        swTb.setOnCheckedChangeListener((b, checked) -> pickPlatform("threatbook", checked));
        swMd.setOnCheckedChangeListener((b, checked) -> pickPlatform("metadefender", checked));
        swCustom.setOnCheckedChangeListener((b, checked) -> pickPlatform("custom", checked));
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    /** 开关就是单选：打开了就把当前查询平台切到它，关掉自己不算数。 */
    private void pickPlatform(String id, boolean checked) {
        if (checked) {
            ProviderStore.setSelectedId(this, id);
        }
        refresh();
    }

    private void refresh() {
        CloudProvider vt = ProviderRegistry.byId(this, "virustotal");
        CloudProvider tb = ProviderRegistry.byId(this, "threatbook");
        CloudProvider md = ProviderRegistry.byId(this, "metadefender");
        CustomProvider custom = ProviderRegistry.custom(this);

        setStatus(tvVt, this, "virustotal", vt, false);
        setStatus(tvTb, this, "threatbook", tb, false);
        setStatus(tvMd, this, "metadefender", md, false);

        if (custom.isConfigured()) {
            String url = ProviderStore.getCustom(this, ProviderStore.CUSTOM_URL, "");
            tvCustom.setText((ProviderStore.isSelected(this, "custom") ? "当前平台 · " : "") + url);
        } else {
            tvCustom.setText("未配置 URL 模板 · 点此填写");
        }

        setCheckedSilently(swVt, ProviderStore.isSelected(this, "virustotal"));
        setCheckedSilently(swTb, ProviderStore.isSelected(this, "threatbook"));
        setCheckedSilently(swMd, ProviderStore.isSelected(this, "metadefender"));
        setCheckedSilently(swCustom, ProviderStore.isSelected(this, "custom"));
    }

    private void setStatus(TextView tv, android.content.Context c, String id, CloudProvider p, boolean customRow) {
        if (p == null) {
            tv.setText("平台未注册");
            return;
        }
        boolean hasKey = ProviderStore.hasKey(c, id);
        boolean current = ProviderStore.isSelected(c, id);
        String caps = com.xikeworks.fileprobe.universal.cloud.ProviderCapabilities.text(p);
        if (hasKey) {
            String key = ProviderStore.getKey(c, id);
            String masked = key.length() <= 8 ? "已填写"
                    : key.substring(0, 4) + "…" + key.substring(key.length() - 4);
            tv.setText((current ? "当前平台 · " : "") + masked + " · " + caps);
        } else {
            tv.setText((current ? "当前平台 · " : "") + "未配置 · " + caps + " · 点此填写 " + p.keyLabel());
        }
    }

    private void setCheckedSilently(Switch sw, boolean checked) {
        if (sw.isChecked() == checked) return;
        sw.setOnCheckedChangeListener(null);
        sw.setChecked(checked);
        String id = sw == swVt ? "virustotal" : sw == swTb ? "threatbook" : sw == swMd ? "metadefender" : "custom";
        sw.setOnCheckedChangeListener((b, c) -> pickPlatform(id, c));
    }

    // ------------------------------------------------------------ Key 弹窗

    private void openKeyDialog(final String providerId) {
        final CloudProvider p = ProviderRegistry.byId(this, providerId);
        if (p == null) return;

        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.dialog_provider_key);

        ((TextView) d.findViewById(R.id.tv_key_title)).setText(p.displayName() + " · " + p.keyLabel());
        ((TextView) d.findViewById(R.id.tv_key_desc)).setText(
                "鉴权方式：" + p.authStyle()
                        + "\n请求地址：" + p.endpoint()
                        + "\n提交方式：" + p.submitMode()
                        + "\n申请方式：" + p.keyHint());

        final EditText et = d.findViewById(R.id.et_key);
        et.setText(ProviderStore.getKey(this, providerId));

        d.findViewById(R.id.btn_key_save).setOnClickListener(v -> {
            ProviderStore.setKey(this, providerId, et.getText().toString().trim());
            if (ProviderStore.getSelectedId(this).isEmpty()) {
                ProviderStore.setSelectedId(this, providerId);
            }
            refresh();
            d.dismiss();
            Toast.makeText(this, p.displayName() + " 的 Key 已保存在本机", Toast.LENGTH_SHORT).show();
        });

        d.findViewById(R.id.btn_key_clear).setOnClickListener(v -> {
            ProviderStore.setKey(this, providerId, "");
            et.setText("");
            refresh();
            Toast.makeText(this, "已清除 " + p.displayName() + " 的 Key", Toast.LENGTH_SHORT).show();
        });

        d.findViewById(R.id.btn_key_test).setOnClickListener(v -> {
            final String key = et.getText().toString().trim();
            if (key.isEmpty()) {
                Toast.makeText(this, "先填写 Key 再验证", Toast.LENGTH_SHORT).show();
                return;
            }
            final LoadingDialog loading = new LoadingDialog(this);
            loading.setTitleText("验证 " + p.displayName());
            loading.setMessage("正在发送一次探测请求...");
            loading.show();
            new Thread(() -> {
                final ProviderResult r = p.testKey(key);
                runOnUiThread(() -> {
                    loading.dismiss();
                    new ConfirmDialog(ProvidersActivity.this)
                            .setTitleText(r.status == ProviderResult.STATUS_OK ? "连通正常" : "验证未通过")
                            .setMessage(r.message)
                            .setPositive("知道了", null)
                            .hideNegative()
                            .show();
                });
            }).start();
        });

        d.show();
        DialogUi.applyStandard(d);
    }

    // ------------------------------------------------------------ 自定义接口弹窗

    private void openCustomDialog() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.dialog_custom_provider);

        final EditText etKey = d.findViewById(R.id.et_custom_key);
        final EditText etUrl = d.findViewById(R.id.et_custom_url);
        final EditText etMethod = d.findViewById(R.id.et_custom_method);
        final EditText etHeaders = d.findViewById(R.id.et_custom_headers);
        final EditText etBody = d.findViewById(R.id.et_custom_body);

        etKey.setText(ProviderStore.getKey(this, "custom"));
        etUrl.setText(ProviderStore.getCustom(this, ProviderStore.CUSTOM_URL, ""));
        etMethod.setText(ProviderStore.getCustom(this, ProviderStore.CUSTOM_METHOD, "GET"));
        etHeaders.setText(ProviderStore.getCustom(this, ProviderStore.CUSTOM_HEADERS, ""));
        etBody.setText(ProviderStore.getCustom(this, ProviderStore.CUSTOM_BODY, ""));

        d.findViewById(R.id.btn_custom_save).setOnClickListener(v -> {
            ProviderStore.setKey(this, "custom", etKey.getText().toString().trim());
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_URL, etUrl.getText().toString().trim());
            String method = etMethod.getText().toString().trim().toUpperCase();
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_METHOD, method.isEmpty() ? "GET" : method);
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_HEADERS, etHeaders.getText().toString());
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_BODY, etBody.getText().toString());
            refresh();
            d.dismiss();
            Toast.makeText(this, "自定义接口已保存", Toast.LENGTH_SHORT).show();
        });

        d.findViewById(R.id.btn_custom_test).setOnClickListener(v -> {
            // 先把当前填的内容落盘，测试用的就是这份配置
            ProviderStore.setKey(this, "custom", etKey.getText().toString().trim());
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_URL, etUrl.getText().toString().trim());
            String method = etMethod.getText().toString().trim().toUpperCase();
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_METHOD, method.isEmpty() ? "GET" : method);
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_HEADERS, etHeaders.getText().toString());
            ProviderStore.setCustom(this, ProviderStore.CUSTOM_BODY, etBody.getText().toString());

            final CustomProvider custom = ProviderRegistry.custom(this);
            if (!custom.isConfigured()) {
                Toast.makeText(this, "先填写 URL 模板", Toast.LENGTH_SHORT).show();
                return;
            }
            final LoadingDialog loading = new LoadingDialog(this);
            loading.setTitleText("验证自定义接口");
            loading.setMessage("正在请求...");
            loading.show();
            new Thread(() -> {
                final ProviderResult r = custom.testKey(ProviderStore.getKey(this, "custom"));
                runOnUiThread(() -> {
                    loading.dismiss();
                    new ConfirmDialog(ProvidersActivity.this)
                            .setTitleText(r.status == ProviderResult.STATUS_OK ? "接口可用" : "验证未通过")
                            .setMessage(r.message + (r.raw == null || r.raw.isEmpty() ? "" : "\n\n返回片段：\n" + r.raw))
                            .setPositive("知道了", null)
                            .hideNegative()
                            .show();
                });
            }).start();
        });

        d.show();
        DialogUi.applyStandard(d);
    }
}
