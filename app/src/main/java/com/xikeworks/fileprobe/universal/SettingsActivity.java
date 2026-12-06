package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.Window;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;

import java.io.File;
import java.util.Locale;

public class SettingsActivity extends AppCompatActivity {

    private static final String PREF = "settings";

    private static final String KEY_TRANSLATE = "translate_result";
    private static final String KEY_KEYBOARD_FOLLOW = "keyboard_follow";
    private static final String KEY_THEME = "theme_mode";       // 0 跟随系统 / 1 浅色 / 2 深色
    private static final String KEY_HAPTIC_MODE = "haptic_mode";   // 0 关闭 / 1 单点 / 2 双击 / 3 长按连续
    private static final String KEY_CLOUD = "cloud_query";
    private static final String KEY_DEEP = "deep_scan";

    private TextView tvThemeValue;
    private TextView tvCacheSize;
    private TextView tvHapticValue;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        SharedPreferences sp = getSharedPreferences(PREF, MODE_PRIVATE);

        // 主题模式
        tvThemeValue = findViewById(R.id.tv_theme_value);
        tvThemeValue.setText(themeLabel(getThemeMode(this)));
        findViewById(R.id.row_theme).setOnClickListener(v -> showThemeDialog());

        // 震动反馈：模式选择，默认关闭
        tvHapticValue = findViewById(R.id.tv_haptic_value);
        tvHapticValue.setText(hapticLabel(getHapticMode(this)));
        findViewById(R.id.row_haptic).setOnClickListener(v -> showHapticDialog());
        findViewById(R.id.btn_haptic_test).setOnClickListener(v -> testHaptics(v, false));
        findViewById(R.id.btn_haptic_test_long).setOnClickListener(v -> testHaptics(v, true));

        // 扫描选项
        Switch swCloud = findViewById(R.id.sw_cloud);
        swCloud.setChecked(sp.getBoolean(KEY_CLOUD, true));
        swCloud.setOnCheckedChangeListener((b, checked) ->
                sp.edit().putBoolean(KEY_CLOUD, checked).apply());

        Switch swDeep = findViewById(R.id.sw_deep);
        swDeep.setChecked(sp.getBoolean(KEY_DEEP, true));
        swDeep.setOnCheckedChangeListener((b, checked) ->
                sp.edit().putBoolean(KEY_DEEP, checked).apply());

        // 原来的两项设置
        Switch swTranslate = findViewById(R.id.sw_translate);
        swTranslate.setChecked(sp.getBoolean(KEY_TRANSLATE, false));
        swTranslate.setOnCheckedChangeListener((b, checked) ->
                sp.edit().putBoolean(KEY_TRANSLATE, checked).apply());

        Switch swKeyboard = findViewById(R.id.sw_keyboard_follow);
        swKeyboard.setChecked(sp.getBoolean(KEY_KEYBOARD_FOLLOW, true));
        swKeyboard.setOnCheckedChangeListener((b, checked) ->
                sp.edit().putBoolean(KEY_KEYBOARD_FOLLOW, checked).apply());

        // 查询平台（单平台模式）：一次只查一家
        findViewById(R.id.row_platform).setOnClickListener(v -> showPlatformDialog());

        // 平台 Key 配置入口
        findViewById(R.id.row_providers).setOnClickListener(v ->
                startActivity(new android.content.Intent(this, ProvidersActivity.class)));

        // 清理入口 + 版本号
        tvCacheSize = findViewById(R.id.tv_cache_size);
        findViewById(R.id.row_cleanup).setOnClickListener(v -> showCleanupDialog());
        findViewById(R.id.row_history).setOnClickListener(v ->
                startActivity(new android.content.Intent(this, HistoryActivity.class)));
        findViewById(R.id.row_whitelist).setOnClickListener(v -> showWhitelistDialog());

        TextView tvVersion = findViewById(R.id.tv_version);
        tvVersion.setText("版本 " + Config.VERSION_NAME + "（" + versionCodeText() + "）");

        refreshCacheSize();
        playEntrance();
    }

    /** 入场：分组与卡片错峰上浮，控制在一屏之内，不做逐条飘。 */
    private void playEntrance() {
        LinearLayout root = findViewById(R.id.settings_root);
        if (root == null) return;
        int index = 0;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (!"rv".equals(child.getTag())) continue;
            child.setAlpha(0f);
            child.setTranslationY(18f);
            child.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(60L + index * 55L)
                    .setDuration(280L)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
            index++;
        }
        int[] pressables = {R.id.row_platform, R.id.row_providers, R.id.row_theme, R.id.row_haptic,
                R.id.row_history, R.id.row_whitelist, R.id.row_cleanup,
                R.id.btn_haptic_test, R.id.btn_haptic_test_long};
        for (int id : pressables) {
            View v = findViewById(id);
            if (v != null) attachPress(v);
        }
    }

    /** 按压回弹：只缩 1.5%，松手立刻回位，不抢点击事件。 */
    private void attachPress(View v) {
        v.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.985f).scaleY(0.985f)
                            .setDuration(90).setInterpolator(new DecelerateInterpolator()).start();
                    break;
                case android.view.MotionEvent.ACTION_UP:
                case android.view.MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(160).setInterpolator(new DecelerateInterpolator(1.4f)).start();
                    break;
            }
            return false;
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshProviderSummary();
    }

    private void refreshProviderSummary() {
        TextView tv = findViewById(R.id.tv_providers_value);
        if (tv == null) return;
        int ready = com.xikeworks.fileprobe.universal.cloud.ProviderStore.readyCount(this);
        int total = com.xikeworks.fileprobe.universal.cloud.ProviderRegistry.all(this).size();
        if (ready == 0) {
            tv.setText("尚未配置任何平台（" + total + " 个平台可选）");
        } else {
            tv.setText("已配置 " + ready + " / " + total + " 个平台");
        }

        TextView tvPlatform = findViewById(R.id.tv_platform_value);
        if (tvPlatform != null) {
            com.xikeworks.fileprobe.universal.cloud.CloudProvider sel =
                    com.xikeworks.fileprobe.universal.cloud.ProviderStore.effectiveProvider(this);
            tvPlatform.setText(sel == null ? "未选择" : sel.displayName());
        }
    }

    /** 平台单选：只决定查哪一家，每家支持的方式直接写在选项下面。 */
    private void showPlatformDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_platform);

        final String[] ids = {"virustotal", "threatbook", "metadefender", "custom"};
        final int[] rowIds = {R.id.opt_vt, R.id.opt_tb, R.id.opt_md, R.id.opt_custom};
        final int[] nameIds = {R.id.tv_opt_vt_name, R.id.tv_opt_tb_name, R.id.tv_opt_md_name, R.id.tv_opt_custom_name};
        final int[] capIds = {R.id.tv_opt_vt_caps, R.id.tv_opt_tb_caps, R.id.tv_opt_md_caps, R.id.tv_opt_custom_caps};

        for (int i = 0; i < ids.length; i++) {
            final String id = ids[i];
            com.xikeworks.fileprobe.universal.cloud.CloudProvider p =
                    com.xikeworks.fileprobe.universal.cloud.ProviderRegistry.byId(this, id);
            if (p == null) continue;
            boolean configured = com.xikeworks.fileprobe.universal.cloud.ProviderStore.hasKey(this, id);
            TextView name = dialog.findViewById(nameIds[i]);
            TextView caps = dialog.findViewById(capIds[i]);
            name.setText(p.displayName() + (configured ? "" : "（未配置 Key）"));
            caps.setText(com.xikeworks.fileprobe.universal.cloud.ProviderCapabilities.text(p));
            highlight(dialog.findViewById(rowIds[i]),
                    com.xikeworks.fileprobe.universal.cloud.ProviderStore.isSelected(this, id));
            dialog.findViewById(rowIds[i]).setOnClickListener(v -> {
                com.xikeworks.fileprobe.universal.cloud.ProviderStore.setSelectedId(this, id);
                dialog.dismiss();
                refreshProviderSummary();
            });
        }

        dialog.show();
        DialogUi.applyStandard(dialog);
        DialogUi.rippleAll(this, dialog.getWindow() == null ? null : dialog.getWindow().getDecorView());
    }

    private String versionCodeText() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return "versionCode " + info.versionCode;
        } catch (Exception e) {
            return "versionCode --";
        }
    }

    // ---------------- 主题 ----------------

    private static String themeLabel(int mode) {
        if (mode == 1) return "浅色";
        if (mode == 2) return "深色";
        return "跟随系统";
    }

    private void showThemeDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_choice);

        int mode = getThemeMode(this);
        highlight(dialog.findViewById(R.id.opt_follow), mode == 0);
        highlight(dialog.findViewById(R.id.opt_light), mode == 1);
        highlight(dialog.findViewById(R.id.opt_dark), mode == 2);

        dialog.findViewById(R.id.opt_follow).setOnClickListener(v -> {
            dialog.dismiss();
            setThemeMode(this, 0);
        });
        dialog.findViewById(R.id.opt_light).setOnClickListener(v -> {
            dialog.dismiss();
            setThemeMode(this, 1);
        });
        dialog.findViewById(R.id.opt_dark).setOnClickListener(v -> {
            dialog.dismiss();
            setThemeMode(this, 2);
        });

        dialog.show();
        DialogUi.applyStandard(dialog);
        DialogUi.rippleAll(this, dialog.getWindow() == null ? null : dialog.getWindow().getDecorView());
    }

    private static void highlight(android.view.View v, boolean active) {
        if (v == null) return;
        v.setBackgroundResource(active ? R.drawable.card_bg : R.drawable.input_bg);
        if (v instanceof TextView) {
            ((TextView) v).setTextColor(active
                    ? androidx.core.content.ContextCompat.getColor(v.getContext(), R.color.accent)
                    : androidx.core.content.ContextCompat.getColor(v.getContext(), R.color.text_primary));
            ((TextView) v).setTypeface(null, active ? android.graphics.Typeface.BOLD
                    : android.graphics.Typeface.NORMAL);
        }
    }

    /** 主题改变后本页重建，返回主界面时 MainActivity 会自行对齐。 */
    private void setThemeMode(Context context, int mode) {
        getSharedPreferences(PREF, MODE_PRIVATE).edit().putInt(KEY_THEME, mode).apply();
        AppCompatDelegate.setDefaultNightMode(nightModeFor(mode));
        recreate();
    }

    // ---------------- 清理 ----------------

    private long[] measureStorage() {
        long cache = dirSize(getCacheDir()) + dirSize(getExternalCacheDir());
        long history = 0;
        int count = 0;
        try {
            HistoryDbHelper helper = new HistoryDbHelper(this);
            java.util.List<HistoryItem> rows = helper.getAll();
            count = rows == null ? 0 : rows.size();
            File db = getDatabasePath("fileprobe_history.db");
            if (db.exists()) history = db.length();
            helper.close();
        } catch (Exception ignored) {
        }
        return new long[]{cache, history, count};
    }

    private static long dirSize(File dir) {
        if (dir == null || !dir.exists()) return 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        long total = 0;
        for (File f : files) {
            total += f.isDirectory() ? dirSize(f) : f.length();
        }
        return total;
    }

    private void refreshCacheSize() {
        new Thread(() -> {
            long[] m = measureStorage();
            if (isFinishing()) return;
            runOnUiThread(() -> tvCacheSize.setText(
                    "缓存 " + formatSize(m[0]) + " · 历史 " + m[2] + " 条（" + formatSize(m[1]) + "）"));
        }).start();
    }

    private void showCleanupDialog() {
        final LoadingDialog loading = new LoadingDialog(this);
        loading.setTitleText("统计占用");
        loading.setMessage("正在计算缓存与历史大小");
        loading.show();
        new Thread(() -> {
            final long[] m = measureStorage();
            runOnUiThread(() -> {
                loading.dismiss();
                if (isFinishing()) return;
                String msg = "可清理 " + formatSize(m[0]) + " 缓存\n"
                        + "历史记录 " + m[2] + " 条（" + formatSize(m[1]) + "）\n\n"
                        + "清理后检测历史不可恢复，正在进行的扫描不受影响。";
                new ConfirmDialog(this)
                        .setTitleText("清理缓存与历史")
                        .setMessage(msg)
                        .setPositive("全部清除", this::doCleanup)
                        .setNegative("取消", null)
                        .show();
            });
        }).start();
    }

    private void doCleanup() {
        deleteChildren(getCacheDir());
        deleteChildren(getExternalCacheDir());
        try {
            HistoryDbHelper helper = new HistoryDbHelper(this);
            helper.clearAll();
            helper.close();
        } catch (Exception ignored) {
        }
        Toast.makeText(this, "已清理", Toast.LENGTH_SHORT).show();
        refreshCacheSize();
    }

    private static void deleteChildren(File dir) {
        if (dir == null) return;
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            deleteRecursive(f);
        }
    }

    private static void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }

    private static String formatSize(long bytes) {
        if (bytes <= 0) return "0 B";
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return String.format(Locale.CHINA, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.CHINA, "%.1f MB", mb);
        return String.format(Locale.CHINA, "%.2f GB", mb / 1024.0);
    }

    // ---------------- 白名单 ----------------

    private void showWhitelistDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_whitelist);

        final android.widget.EditText et =
                dialog.findViewById(R.id.et_whitelist);
        final android.widget.LinearLayout list =
                dialog.findViewById(R.id.ll_whitelist);
        final TextView empty = dialog.findViewById(R.id.tv_whitelist_empty);

        final Runnable render = new Runnable() {
            @Override
            public void run() {
                list.removeAllViews();
                java.util.Set<String> names = WhitelistManager.all(SettingsActivity.this);
                empty.setVisibility(names.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
                for (final String name : names) {
                    TextView row = new TextView(SettingsActivity.this);
                    row.setText(name + "    （点击移除）");
                    row.setTextSize(13);
                    row.setTextColor(androidx.core.content.ContextCompat.getColor(
                            SettingsActivity.this, R.color.text_primary));
                    row.setBackgroundResource(R.drawable.input_bg);
                    android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                            android.view.ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
                    lp.topMargin = dp(8);
                    row.setLayoutParams(lp);
                    row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                    row.setPadding(dp(14), 0, dp(14), 0);
                    row.setOnClickListener(v -> {
                        WhitelistManager.remove(SettingsActivity.this, name);
                        run();
                    });
                    list.addView(row);
                }
            }
        };
        render.run();

        dialog.findViewById(R.id.btn_whitelist_add).setOnClickListener(v -> {
            String name = et.getText().toString().trim();
            if (name.isEmpty()) {
                Toast.makeText(this, "请输入文件名", Toast.LENGTH_SHORT).show();
                return;
            }
            WhitelistManager.add(this, name);
            et.setText("");
            render.run();
            Toast.makeText(this, "已加入白名单", Toast.LENGTH_SHORT).show();
        });

        dialog.show();
        DialogUi.applyStandard(dialog);
        if (dialog.getWindow() != null) {
            DialogUi.rippleAll(this, dialog.getWindow().getDecorView());
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    // ---------------- 设置读取 ----------------

    private static SharedPreferences sp(Context context) {
        return context.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    public static int getThemeMode(Context context) {
        return sp(context).getInt(KEY_THEME, 0);
    }

    public static int nightModeFor(int mode) {
        if (mode == 1) return AppCompatDelegate.MODE_NIGHT_NO;
        if (mode == 2) return AppCompatDelegate.MODE_NIGHT_YES;
        return AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
    }

    /** 进程启动时调用一次，让保存的主题立刻生效。 */
    public static void applySavedTheme(Context context) {
        try {
            AppCompatDelegate.setDefaultNightMode(nightModeFor(getThemeMode(context)));
        } catch (Exception ignored) {
        }
    }

    public static int getHapticMode(Context context) {
        return sp(context).getInt(KEY_HAPTIC_MODE, Haptics.MODE_OFF);
    }

    public static boolean isHapticsEnabled(Context context) {
        return getHapticMode(context) != Haptics.MODE_OFF;
    }

    private static String hapticLabel(int mode) {
        if (mode == Haptics.MODE_TAP) return "单点震动";
        if (mode == Haptics.MODE_DOUBLE) return "短促双击";
        if (mode == Haptics.MODE_HOLD) return "长按连续";
        return "关闭";
    }

    /** 震动模式：选中立刻生效并持久化，关闭后导航栏按压完全不震。 */
    private void showHapticDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_haptic);

        final int mode = getHapticMode(this);
        highlight(dialog.findViewById(R.id.opt_haptic_off), mode == Haptics.MODE_OFF);
        highlight(dialog.findViewById(R.id.opt_haptic_tap), mode == Haptics.MODE_TAP);
        highlight(dialog.findViewById(R.id.opt_haptic_double), mode == Haptics.MODE_DOUBLE);
        highlight(dialog.findViewById(R.id.opt_haptic_hold), mode == Haptics.MODE_HOLD);

        dialog.findViewById(R.id.opt_haptic_off).setOnClickListener(v -> applyHapticMode(dialog, Haptics.MODE_OFF));
        dialog.findViewById(R.id.opt_haptic_tap).setOnClickListener(v -> applyHapticMode(dialog, Haptics.MODE_TAP));
        dialog.findViewById(R.id.opt_haptic_double).setOnClickListener(v -> applyHapticMode(dialog, Haptics.MODE_DOUBLE));
        dialog.findViewById(R.id.opt_haptic_hold).setOnClickListener(v -> applyHapticMode(dialog, Haptics.MODE_HOLD));

        dialog.show();
        DialogUi.applyStandard(dialog);
        if (dialog.getWindow() != null) DialogUi.rippleAll(this, dialog.getWindow().getDecorView());
    }

    /** 自检：立刻振一次，并把通道/API/振幅/系统限制显示出来。 */
    private void testHaptics(android.view.View anchor, boolean longTest) {
        Haptics.Diag d = Haptics.test(this, anchor, longTest);
        StringBuilder sb = new StringBuilder();
        sb.append("本次反馈：").append(longTest ? "长振" : "短振");
        sb.append("\n结果：").append(d.ok ? "至少一条通道返回成功" : "两条通道都失败");
        sb.append("\n\n主通道 performHapticFeedback");
        sb.append("\n接口：").append(d.viewApi);
        sb.append("\n返回值：").append(d.viewReturn);
        sb.append("\nLONG_PRESS 返回值：").append(d.legacyReturn);
        sb.append("\n\n备用通道 Vibrator");
        sb.append("\n").append(d.vibrator);
        if (d.channel != null && !d.channel.equals("-")) sb.append("\n通道：").append(d.channel);
        sb.append("\n\n系统状态");
        sb.append("\n铃声模式：").append(d.ringer);
        sb.append("\n系统触感反馈：").append(d.hapticSetting);
        sb.append("\n").append(d.dnd);
        if (d.message != null && !d.message.isEmpty()) sb.append("\n\n").append(d.message);
        new InfoDialog(this, "振动自检", sb.toString()).show();
    }

    private void applyHapticMode(Dialog dialog, int mode) {
        getSharedPreferences(PREF, MODE_PRIVATE).edit().putInt(KEY_HAPTIC_MODE, mode).apply();
        dialog.dismiss();
        tvHapticValue.setText(hapticLabel(mode));
        Toast.makeText(this, "震动反馈：" + hapticLabel(mode), Toast.LENGTH_SHORT).show();
    }

    public static boolean isCloudQueryEnabled(Context context) {
        return sp(context).getBoolean(KEY_CLOUD, true);
    }

    public static boolean isDeepScanEnabled(Context context) {
        return sp(context).getBoolean(KEY_DEEP, true);
    }

    public static boolean isTranslateEnabled(Context context) {
        return sp(context).getBoolean(KEY_TRANSLATE, false);
    }

    public static boolean isKeyboardFollowEnabled(Context context) {
        return sp(context).getBoolean(KEY_KEYBOARD_FOLLOW, true);
    }
}
