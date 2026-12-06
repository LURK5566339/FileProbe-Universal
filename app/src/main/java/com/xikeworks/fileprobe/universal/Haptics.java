package com.xikeworks.fileprobe.universal;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.View;

import androidx.core.content.ContextCompat;

import java.lang.reflect.Method;

/**
 * 液态玻璃导航栏振动。
 *
 * 主通道：View.performHapticFeedback(CONTEXT_CLICK, FLAG_IGNORE_GLOBAL_SETTING)
 *         —— 这个 flag（API 33+）绕过系统「触感反馈」总开关，走 vivo 自带触感引擎，
 *         比自造波形更可靠。拿到 false 或取不到 API 时退回 Vibrator + VibrationEffect。
 * 备用通道：VibratorManager.getDefaultVibrator() → VIBRATOR_SERVICE → VIBRATOR_MANAGER_SERVICE，
 *         createOneShot 失败再退回 createWaveform。
 *
 * 触发点只有 LiquidNavView 的三个触摸回调：ACTION_DOWN / 拖动换格 / ACTION_UP。
 */
public final class Haptics {

    public static final int MODE_OFF = 0;
    public static final int MODE_TAP = 1;
    public static final int MODE_DOUBLE = 2;
    public static final int MODE_HOLD = 3;

    private static final Handler HANDLER = new Handler(Looper.getMainLooper());
    private static Runnable holdTask;
    private static boolean holding;

    public static final class Diag {
        public boolean ok;
        public String viewApi = "未调用";
        public String viewReturn = "-";
        public String legacyReturn = "-";
        public String vibrator = "-";
        public String channel = "-";
        public String ringer = "-";
        public String hapticSetting = "-";
        public String dnd = "-";
        public String message = "";
    }

    private Haptics() {}

    private static Context ctx() {
        return CrashLogger.app;
    }

    private static int mode() {
        Context c = ctx();
        return c == null ? MODE_OFF : SettingsActivity.getHapticMode(c);
    }

    // ---------------- 三个触发点 ----------------

    public static void press(View anchor) {
        int mode = mode();
        if (mode == MODE_OFF) return;
        if (mode == MODE_HOLD) {
            startHold(anchor);
            return;
        }
        if (mode == MODE_DOUBLE) {
            fire(anchor, 60, 200);
            HANDLER.postDelayed(() -> fire(anchor, 60, 200), 60L);
            return;
        }
        fire(anchor, 60, 200);
    }

    public static void tick(View anchor) {
        int mode = mode();
        if (mode == MODE_OFF || mode == MODE_HOLD) return;
        if (mode == MODE_DOUBLE) {
            fire(anchor, 35, 150);
            HANDLER.postDelayed(() -> fire(anchor, 35, 150), 50L);
            return;
        }
        fire(anchor, 35, 150);
    }

    public static void release(View anchor) {
        int mode = mode();
        stopHold();
        if (mode == MODE_OFF) return;
        if (mode == MODE_DOUBLE) {
            fire(anchor, 80, 230);
            HANDLER.postDelayed(() -> fire(anchor, 80, 230), 60L);
            return;
        }
        fire(anchor, 80, 230);
    }

    public static void cancel() {
        stopHold();
    }

    private static void startHold(final View anchor) {
        stopHold();
        holding = true;
        fire(anchor, 60, 200);
        holdTask = new Runnable() {
            @Override
            public void run() {
                if (!holding) return;
                fire(anchor, 45, 170);
                HANDLER.postDelayed(this, 160L);
            }
        };
        HANDLER.postDelayed(holdTask, 160L);
    }

    private static void stopHold() {
        holding = false;
        if (holdTask != null) {
            HANDLER.removeCallbacks(holdTask);
            holdTask = null;
        }
    }

    /** 主通道优先，失败退 Vibrator。 */
    private static boolean fire(View anchor, long ms, int amplitude) {
        if (viewHaptic(anchor)) return true;
        return vibratorOnce(ms, amplitude);
    }

    // ---------------- 主通道：performHapticFeedback ----------------

    private static boolean viewHaptic(View v) {
        if (v == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // 两参数版：flag 绕过系统「触感反馈」总开关
                return v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK,
                        HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
            }
            return v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ---------------- 备用通道：Vibrator ----------------

    private static boolean vibratorOnce(long ms, int amplitude) {
        Context c = ctx();
        if (c == null) return false;
        if (ContextCompat.checkSelfPermission(c, Manifest.permission.VIBRATE)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        Vibrator v = resolveVibrator(c);
        if (v == null || !v.hasVibrator()) return false;
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (v.hasAmplitudeControl()) {
                    v.vibrate(VibrationEffect.createOneShot(ms, Math.max(1, Math.min(255, amplitude))));
                } else {
                    // 不支持振幅控制的机型（多为转子马达）：用不带 amplitude 的组合波形
                    // （createOneShot 只有带 amplitude 的重载，所以这里走 createWaveform）
                    v.vibrate(VibrationEffect.createWaveform(new long[]{0, ms}, -1));
                }
            } else {
                //noinspection deprecation
                v.vibrate(ms);
            }
            return true;
        } catch (Throwable e) {
            try {
                v.vibrate(VibrationEffect.createWaveform(new long[]{0, Math.max(30L, ms)},
                        new int[]{0, Math.max(1, amplitude)}, -1));
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }
    }

    private static Vibrator resolveVibrator(Context c) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                VibratorManager vm = (VibratorManager) c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
                if (vm != null) {
                    Vibrator v = vm.getDefaultVibrator();
                    if (v != null && v.hasVibrator()) return v;
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) return v;
        } catch (Throwable ignored) {
        }
        try {
            VibratorManager vm = (VibratorManager) c.getSystemService(Context.VIBRATOR_MANAGER_SERVICE);
            if (vm != null) return vm.getDefaultVibrator();
        } catch (Throwable ignored) {
        }
        return null;
    }

    // ---------------- 设置页「测试震动」 ----------------

    public static Diag test(Context context, View anchor, boolean longTest) {
        Diag d = new Diag();
        if (context == null) {
            d.message = "Context 为空";
            return d;
        }

        // 主通道：两参数版 performHapticFeedback(int, int)
        if (anchor != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                try {
                    boolean r = anchor.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK,
                            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING);
                    d.viewReturn = String.valueOf(r);
                    d.viewApi = "performHapticFeedback(int, int)  flag=FLAG_IGNORE_GLOBAL_SETTING("
                            + HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING + ")  constant=CONTEXT_CLICK("
                            + HapticFeedbackConstants.CONTEXT_CLICK + ")";
                } catch (Throwable e) {
                    d.viewReturn = "异常：" + e.getClass().getSimpleName();
                    d.viewApi = "performHapticFeedback(int, int)";
                }
                try {
                    d.legacyReturn = String.valueOf(anchor.performHapticFeedback(
                            HapticFeedbackConstants.LONG_PRESS, HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING));
                } catch (Throwable e) {
                    d.legacyReturn = "异常：" + e.getClass().getSimpleName();
                }
            } else {
                try {
                    d.viewReturn = String.valueOf(anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS));
                    d.viewApi = "performHapticFeedback(int)（系统 " + Build.VERSION.SDK_INT + " 无 flag 参数）";
                } catch (Throwable e) {
                    d.viewReturn = "异常：" + e.getClass().getSimpleName();
                }
            }
        } else {
            d.viewApi = "没有可用的 View";
        }

        // 备用通道
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.VIBRATE)
                != PackageManager.PERMISSION_GRANTED) {
            d.vibrator = "缺少 VIBRATE 权限";
        } else {
            Vibrator v = resolveVibrator(context);
            if (v == null) {
                d.vibrator = "取不到 Vibrator 服务";
            } else {
                boolean has = v.hasVibrator();
                boolean amp = v.hasAmplitudeControl();
                d.channel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                        ? "VibratorManager / getSystemService"
                        : "getSystemService(VIBRATOR_SERVICE)";
                long first = longTest ? 300L : 150L;
                boolean fired = has && (longTest
                        ? vibratorOnce(300, 255)
                        : vibratorOnce(150, 255));
                if (fired && longTest) {
                    HANDLER.postDelayed(() -> vibratorOnce(200, 255), 80L);
                }
                d.vibrator = (has ? "有振动器" : "报告无振动器")
                        + "，振幅控制：" + (amp ? "支持" : "不支持（走不带 amplitude 的 createWaveform）")
                        + "，" + (longTest ? "长震 300ms + 间隔 80ms + 200ms" : "短促 " + first + "ms")
                        + " 调用：" + (fired ? "成功" : "失败");
            }
        }

        // 系统侧状态
        AudioManager am = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        int ringer = am == null ? -1 : am.getRingerMode();
        d.ringer = ringer == AudioManager.RINGER_MODE_SILENT ? "静音"
                : ringer == AudioManager.RINGER_MODE_VIBRATE ? "振动"
                : ringer == AudioManager.RINGER_MODE_NORMAL ? "响铃" : "未知(" + ringer + ")";

        try {
            int hapticOn = Settings.System.getInt(context.getContentResolver(),
                    Settings.System.HAPTIC_FEEDBACK_ENABLED, -1);
            d.hapticSetting = hapticOn == 1 ? "开启" : hapticOn == 0 ? "关闭（系统触感反馈已关）" : "读不到";
        } catch (Throwable e) {
            d.hapticSetting = "读不到（" + e.getClass().getSimpleName() + "）";
        }

        try {
            android.app.NotificationManager nm =
                    (android.app.NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null) {
                int filter = nm.getCurrentInterruptionFilter();
                d.dnd = filter == android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                        ? "未开启免打扰" : "免打扰中（filter=" + filter + "）";
            }
        } catch (Throwable e) {
            d.dnd = "读不到";
        }

        boolean viewOk = "true".equals(d.viewReturn);
        boolean vibOk = d.vibrator.contains("成功");
        d.ok = viewOk || vibOk;
        d.message = d.ok
                ? "两条通道至少一条返回成功（返回 true 不等于一定有手感，看设备振动强度）"
                : "两条通道都失败：系统可能完全关闭了本应用的振动";
        return d;
    }

    public static String modeName(int mode) {
        if (mode == MODE_TAP) return "单点震动";
        if (mode == MODE_DOUBLE) return "短促双击";
        if (mode == MODE_HOLD) return "长按连续";
        return "关闭";
    }
}
