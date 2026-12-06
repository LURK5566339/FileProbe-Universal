package com.xikeworks.fileprobe.universal;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.WindowManager;

import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentTransaction;

public class MainActivity extends AppCompatActivity {

    private static final String PREF_AGREEMENT = "agreement_pref";
    private static final String KEY_AGREED = "has_agreed";
    private LiquidNavView liquidNav;
    private Fragment currentFragment;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 崩溃捕获已移到 CrashLogger（进程启动即生效），这里不再自建处理器。
        if (!hasAgreed()) {
            startActivity(new Intent(this, WelcomeActivity.class));
            finish();
            return;
        }

        setContentView(R.layout.activity_main);

        liquidNav = findViewById(R.id.liquid_nav);
        if (liquidNav != null) {
            liquidNav.setOnTabSelectedListener(index -> switchTab(index));
            // 液态玻璃导航栏的背景采样源：内容容器，不能是导航栏自己
            liquidNav.setBackdropSource(findViewById(R.id.content_container));
        }

        if (savedInstanceState == null) {
            switchTab(0);
        }

        alignTheme();
        checkUpdate();
        updateKeyboardMode();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updateKeyboardMode();
    }

    /** 设置里改过主题后，回到主界面按最新选择重建一次。 */
    private void alignTheme() {
        int want = SettingsActivity.getThemeMode(this);
        if (want == 0) return;
        boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if ((want == 2) != night) {
            recreate();
        }
    }

    private void updateKeyboardMode() {
        if (SettingsActivity.isKeyboardFollowEnabled(this)) {
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        } else {
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN);
        }
    }

    private boolean hasAgreed() {
        SharedPreferences sp = getSharedPreferences(PREF_AGREEMENT, MODE_PRIVATE);
        return sp.getBoolean(KEY_AGREED, false);
    }

    private void checkUpdate() {
        // 更新地址还没填时直接跳过：既不联网，也不会每次进来弹东西
        if (!UpdateManager.isConfigured()) return;
        try {
            UpdateManager.check(this, info -> {
                if (info == null || !info.hasUpdate || info.downloadUrl == null
                        || info.downloadUrl.trim().isEmpty()) return;
                new UpdateDialog(MainActivity.this, info).show();
            });
        } catch (Exception ignored) {
        }
    }

    private void switchTab(int index) {
        Fragment fragment;
        if (index == 0) fragment = new FileFragment();
        else if (index == 1) fragment = new HashFragment();
        else if (index == 2) fragment = new AppFragment();
        else fragment = new AboutFragment();

        FragmentTransaction ft = getSupportFragmentManager().beginTransaction();
        ft.setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out);
        ft.replace(R.id.content_container, fragment);
        ft.commitAllowingStateLoss();
        currentFragment = fragment;

        if (liquidNav != null) {
            liquidNav.invalidateBackdrop();
        }
    }
}
