package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

public class UpdateDialog extends Dialog {

    public UpdateDialog(Context context, UpdateManager.UpdateInfo info) {
        super(context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_update);
        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        TextView tvTitle = findViewById(R.id.tv_update_title);
        TextView tvVersion = findViewById(R.id.tv_update_version);
        TextView tvChangelog = findViewById(R.id.tv_update_changelog);
        TextView btnNow = findViewById(R.id.btn_update_now);
        TextView btnLater = findViewById(R.id.btn_update_later);

        tvTitle.setText(info.forceUpdate ? "版本已停止维护" : "发现新版本");
        tvVersion.setText("最新版本：" + info.latestVersion);
        tvChangelog.setText(info.changelog == null || info.changelog.isEmpty()
                ? "请更新后再使用。"
                : info.changelog);

        if (info.forceUpdate) {
            btnLater.setVisibility(View.GONE);
            setCancelable(false);
            setCanceledOnTouchOutside(false);
        } else {
            btnLater.setOnClickListener(v -> dismiss());
        }

        btnNow.setOnClickListener(v -> {
            ApkDownloader.downloadAndInstall(getContext(), info.downloadUrl);
        });
    }

    @Override
    public void show() {
        super.show();
        DialogUi.applyStandard(this);
    }
}