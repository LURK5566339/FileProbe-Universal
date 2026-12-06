package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;

/**
 * 弹窗统一外观：同一个宽度、同一套背景与位置、同一种弹性入场。
 * 所有 Dialog 在 show() 里调一次 applyStandard(this)，就不会再出现 280dp / 300dp / 320dp / 85% 混用。
 */
public final class DialogUi {

    private DialogUi() {}

    /** 统一宽度：340dp 与屏宽 88% 取小。 */
    public static int standardWidth(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return Math.min(Math.round(340f * dm.density), Math.round(dm.widthPixels * 0.88f));
    }

    /** 统一窗口：透明背景、居中、统一宽度与遮罩、并给可点控件加按压水波纹。 */
    public static void applyStandard(Dialog dialog) {
        Window window = dialog.getWindow();
        if (window == null) return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        WindowManager.LayoutParams lp = window.getAttributes();
        lp.width = standardWidth(dialog.getContext());
        lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
        lp.gravity = Gravity.CENTER;
        lp.dimAmount = 0.56f;
        window.setAttributes(lp);
        window.setGravity(Gravity.CENTER);
        if (window.getDecorView() != null) {
            rippleAll(dialog.getContext(), window.getDecorView());
        }
    }

    /** 弹性入场：0.86 倍弹到 1，带一点回弹。 */
    public static void elasticIn(View view) {
        if (view == null) return;
        view.animate().cancel();
        view.setScaleX(0.86f);
        view.setScaleY(0.86f);
        view.setAlpha(0f);
        view.animate()
                .scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(460L)
                .setInterpolator(new OvershootInterpolator(1.55f))
                .start();
    }

    /** 给所有可点控件加系统水波纹前景，按键反馈更明显。 */
    public static void rippleAll(Context context, View view) {
        if (view == null) return;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                rippleAll(context, group.getChildAt(i));
            }
            return;
        }
        if (view.isClickable() && view.getForeground() == null) {
            TypedValue tv = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, tv, true)) {
                try {
                    view.setForeground(context.getDrawable(tv.resourceId));
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
