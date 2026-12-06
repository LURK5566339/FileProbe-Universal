package com.xikeworks.fileprobe.universal;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

public class SplashActivity extends AppCompatActivity {

    private WebView webView;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 必须先有内容视图，DecorView 才会创建；
        // 之前在 setContentView 之前调 Window.getInsetsController()，
        // 在 Android 16 上 DecorView 还是 null，直接空指针闪退。
        webView = new WebView(this);
        setContentView(webView);

        applyLightStatusBar();

        webView.getSettings().setJavaScriptEnabled(true);
        webView.setBackgroundColor(ContextCompat.getColor(this, R.color.bg));
        webView.setVerticalScrollBarEnabled(false);
        webView.setHorizontalScrollBarEnabled(false);
        webView.setOverScrollMode(WebView.OVER_SCROLL_NEVER);

        webView.addJavascriptInterface(new AndroidInterface(), "AndroidInterface");
        if (isNightMode()) {
            webView.setWebViewClient(new android.webkit.WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    view.evaluateJavascript(
                            "(function(){var s=document.createElement('style');" +
                            "s.innerHTML='html,body{background-color:#000 !important;}" +
                            ".brand-name{color:#FFFFFF !important;}" +
                            ".brand-sub,.footer,.footer *{color:#8E8E8E !important;}" +
                            ".box-outline{background-color:#111111 !important;}" +
                            ".box-black{background-color:#FFFFFF !important;}'" +
                            ";document.head.appendChild(s);})();", null);
                }
            });
        }
        webView.loadUrl("file:///android_asset/splash.html");
    }

    private boolean isNightMode() {
        return (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    private void applyLightStatusBar() {
        if (isNightMode()) return;
        try {
            Window window = getWindow();
            window.setStatusBarColor(ContextCompat.getColor(this, R.color.bg));

            View decor = window.getDecorView();
            if (decor == null) return;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowInsetsController controller = decor.getWindowInsetsController();
                if (controller != null) {
                    controller.setSystemBarsAppearance(
                            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS,
                            WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    );
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                //noinspection deprecation
                decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            }
        } catch (Throwable ignored) {
            // 状态栏主题只是外观，取不到也不能把开屏页带崩
        }
    }

    private class AndroidInterface {
        @JavascriptInterface
        public void onAnimationEnd() {
            runOnUiThread(() -> {
                boolean hasAgreed = getSharedPreferences("agreement_pref", MODE_PRIVATE)
                        .getBoolean("has_agreed", false);

                Intent intent;
                if (hasAgreed) {
                    intent = new Intent(SplashActivity.this, MainActivity.class);
                } else {
                    intent = new Intent(SplashActivity.this, WelcomeActivity.class);
                }

                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            });
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }
}
