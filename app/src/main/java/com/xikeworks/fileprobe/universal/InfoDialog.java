package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.Context;
import android.view.Window;
import android.widget.TextView;

/** 通用长文弹窗：使用说明、隐私政策、更新日志等，宽度与其它弹窗一致。 */
public class InfoDialog extends Dialog {

    public InfoDialog(Context context, String title, String body) {
        super(context);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_info);

        TextView tvTitle = findViewById(R.id.tv_info_title);
        TextView tvBody = findViewById(R.id.tv_info_body);
        tvTitle.setText(title);
        tvBody.setText(body);
        findViewById(R.id.btn_info_ok).setOnClickListener(v -> dismiss());
    }

    @Override
    public void show() {
        super.show();
        DialogUi.applyStandard(this);
    }
}
