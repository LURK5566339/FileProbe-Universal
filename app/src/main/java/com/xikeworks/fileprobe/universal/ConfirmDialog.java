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

public class ConfirmDialog extends Dialog {

    public interface OnClickListener {
        void onClick();
    }

    private TextView tvTitle, tvMessage, btnPositive, btnNegative;

    public ConfirmDialog(Context context) {
        super(context);
        init();
    }

    private void init() {
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_confirm);
        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }
        tvTitle = findViewById(R.id.tv_title);
        tvMessage = findViewById(R.id.tv_message);
        btnPositive = findViewById(R.id.btn_positive);
        btnNegative = findViewById(R.id.btn_negative);
    }

    public ConfirmDialog setTitleText(String title) {
        tvTitle.setText(title);
        return this;
    }

    public ConfirmDialog setMessage(String msg) {
        tvMessage.setText(msg);
        return this;
    }

    public ConfirmDialog setPositive(String text, OnClickListener listener) {
        btnPositive.setText(text);
        btnPositive.setOnClickListener(v -> {
            dismiss();
            if (listener != null) listener.onClick();
        });
        return this;
    }

    public ConfirmDialog setNegative(String text, OnClickListener listener) {
        btnNegative.setText(text);
        btnNegative.setOnClickListener(v -> {
            dismiss();
            if (listener != null) listener.onClick();
        });
        return this;
    }

    public ConfirmDialog hideNegative() {
        btnNegative.setVisibility(View.GONE);
        return this;
    }

    @Override
    public void show() {
        super.show();
        DialogUi.applyStandard(this);
    }
}