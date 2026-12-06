package com.xikeworks.fileprobe.universal;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/**
 * 所有界面反馈的统一出口：不管调用方在哪个线程，提示与刷新都回到主线程执行。
 * 后台线程只负责取数据，界面动作一律从这里走。
 */
public final class Ui {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Ui() {
    }

    public static void post(Runnable action) {
        if (action == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
        } else {
            MAIN.post(action);
        }
    }

    public static void toast(final Context context, final String message) {
        if (context == null || message == null) return;
        final Context app = context.getApplicationContext();
        post(() -> Toast.makeText(app, message, Toast.LENGTH_LONG).show());
    }

    public static void shortToast(final Context context, final String message) {
        if (context == null || message == null) return;
        final Context app = context.getApplicationContext();
        post(() -> Toast.makeText(app, message, Toast.LENGTH_SHORT).show());
    }
}
