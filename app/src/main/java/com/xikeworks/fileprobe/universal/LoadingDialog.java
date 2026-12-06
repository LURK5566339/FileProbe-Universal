package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;

public class LoadingDialog extends Dialog {

    private TextView tvMessage;
    private TextView tvTitle;

    public LoadingDialog(Context context) {
        super(context);
        init();
    }

    private void init() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_loading);
        setCancelable(false);
        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        tvTitle = findViewById(R.id.tv_title);
        tvMessage = findViewById(R.id.tv_message);
    }

    public LoadingDialog setTitleText(String title) {
        if (tvTitle != null) tvTitle.setText(title);
        return this;
    }

    public LoadingDialog setMessage(String msg) {
        if (tvMessage != null) tvMessage.setText(msg);
        return this;
    }

    @Override
    public void show() {
        super.show();
        DialogUi.applyStandard(this);
    }
}