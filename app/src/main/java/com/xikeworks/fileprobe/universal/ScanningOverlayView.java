package com.xikeworks.fileprobe.universal;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;

public class ScanningOverlayView extends FrameLayout {

    private View progressFill;
    private TextView tvStatusMessage;
    private TextView btnCancelUpload;
    private Handler handler = new Handler(Looper.getMainLooper());
    private boolean isUploadDone = false;
    private int textIndex = 0;
    private OnCancelListener cancelListener;

    public interface OnCancelListener {
        void onCancel();
    }

    private final String[] waitTexts = {
            "引擎正在深度分析，请耐心等待...",
            "多引擎交叉校验中，这可能需要一点时间...",
            "样本分析进度正在稳步推进...",
            "马上就好，正在生成最终检测报告..."
    };

    public ScanningOverlayView(Context context) {
        super(context);
        init(context);
    }

    public ScanningOverlayView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        init(context);
    }

    public void setOnCancelListener(OnCancelListener listener) {
        this.cancelListener = listener;
    }

    private void init(Context context) {
        View view = LayoutInflater.from(context).inflate(R.layout.fragment_scanning, this, true);
        progressFill = view.findViewById(R.id.progress_fill);
        tvStatusMessage = view.findViewById(R.id.tv_status_message);
        btnCancelUpload = view.findViewById(R.id.btn_cancel_upload);

        btnCancelUpload.setOnClickListener(v -> {
            if (cancelListener != null) {
                cancelListener.onCancel();
            }
        });
        
        view.setAlpha(0f);
        view.animate().alpha(1f).setDuration(300).start();
    }

    public void setUploadProgress(int percent, long remainingMillis) {
        if (isUploadDone) return;
        
        // 上传阶段才显示取消按钮
        btnCancelUpload.setVisibility(View.VISIBLE);

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) progressFill.getLayoutParams();
        lp.width = (int) (getWidth() * (percent / 100f));
        progressFill.setLayoutParams(lp);

        if (percent >= 100) {
            markUploadComplete();
        } else {
            String timeStr = formatTime(remainingMillis);
            tvStatusMessage.setText("正在上传 " + percent + "% | 预计剩余 " + timeStr);
        }
    }

    private void markUploadComplete() {
        if (isUploadDone) return;
        isUploadDone = true;
        
        // 上传完成进入分析阶段，隐藏取消按钮
        btnCancelUpload.setVisibility(View.GONE);

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) progressFill.getLayoutParams();
        lp.width = getWidth();
        progressFill.setLayoutParams(lp);

        handler.postDelayed(() -> {
            changeText(waitTexts[0]);
            startTextRotation();
        }, 800);
    }

    private void startTextRotation() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                textIndex = (textIndex + 1) % waitTexts.length;
                changeText(waitTexts[textIndex]);
                handler.postDelayed(this, 4000);
            }
        }, 4000);
    }

    private void changeText(String text) {
        tvStatusMessage.animate().alpha(0f).setDuration(200).withEndAction(() -> {
            tvStatusMessage.setText(text);
            tvStatusMessage.animate().alpha(1f).setDuration(200).start();
        }).start();
    }

    private String formatTime(long millis) {
        if (millis < 0 || millis > 3600000) return "--:--";
        long seconds = millis / 1000;
        long m = seconds / 60;
        long s = seconds % 60;
        return String.format(java.util.Locale.getDefault(), "%02d:%02d", m, s);
    }

    public void destroy() {
        handler.removeCallbacksAndMessages(null);
    }
}