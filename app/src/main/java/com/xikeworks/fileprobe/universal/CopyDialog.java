package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

public class CopyDialog extends Dialog {

    public CopyDialog(Context context, String contentToCopy) {
        super(context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_copy);

        if (getWindow() != null) {
            getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        TextView tvContent = findViewById(R.id.tv_copy_content);
        TextView btnCancel = findViewById(R.id.btn_cancel);
        TextView btnCopy = findViewById(R.id.btn_copy);

        tvContent.setText(contentToCopy);

        btnCancel.setOnClickListener(v -> dismiss());

        btnCopy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText("data", contentToCopy);
            if (cm != null) {
                cm.setPrimaryClip(clip);
                Toast.makeText(getContext(), "已复制到剪贴板", Toast.LENGTH_SHORT).show();
            }
            dismiss();
        });
    }

    @Override
    public void show() {
        super.show();
        DialogUi.applyStandard(this);
    }
}