package com.xikeworks.fileprobe.universal;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

/**
 * 首次进入的隐私说明页：一页看完，勾选后进入。
 * 同意状态存在 agreement_pref/has_agreed，主界面只认这个值。
 */
public class WelcomeActivity extends AppCompatActivity {

    private boolean agreed = false;
    private ImageView ivAgree;
    private TextView tvAgree, btnEnter, tvHint;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_welcome);

        getWindow().setStatusBarColor(ContextCompat.getColor(this, R.color.ui_bg));
        boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if (!night) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }

        ivAgree = findViewById(R.id.iv_agree);
        tvAgree = findViewById(R.id.tv_agree);
        btnEnter = findViewById(R.id.btn_enter);
        tvHint = findViewById(R.id.tv_hint);

        findViewById(R.id.row_agree).setOnClickListener(v -> toggleAgree());
        tvAgree.setOnClickListener(v -> toggleAgree());
        btnEnter.setOnClickListener(v -> {
            if (!agreed) {
                showHint();
                return;
            }
            saveAgreed();
        });
        findViewById(R.id.btn_exit).setOnClickListener(v -> finishAffinity());

        pressFeedback(findViewById(R.id.btn_enter));
        pressFeedback(findViewById(R.id.btn_exit));
        pressFeedback(findViewById(R.id.row_agree));

        renderEnterState(false);
        playEntrance();
    }

    /** 错峰入场：文字先落，卡片跟着上浮，按钮最后到位。 */
    private void playEntrance() {
        int[] ids = {R.id.tv_brand, R.id.tv_title, R.id.tv_sub, R.id.card_terms,
                R.id.row_agree, R.id.btn_enter, R.id.btn_exit};
        int delay = 40;
        for (int id : ids) {
            View v = findViewById(id);
            if (v == null) continue;
            v.setAlpha(0f);
            v.setTranslationY(22f);
            v.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay(delay)
                    .setDuration(340)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
            delay += 70;
        }
    }

    private void toggleAgree() {
        agreed = !agreed;
        renderEnterState(true);
    }

    private void renderEnterState(boolean animate) {
        ivAgree.setBackgroundResource(agreed ? R.drawable.ui_check_on : R.drawable.ui_check_off);
        ivAgree.setImageAlpha(agreed ? 255 : 0);
        tvAgree.setTextColor(ContextCompat.getColor(this,
                agreed ? R.color.text_primary : R.color.text_secondary));
        if (agreed && tvHint != null) tvHint.setVisibility(View.GONE);
        if (animate) {
            ivAgree.setScaleX(0.8f);
            ivAgree.setScaleY(0.8f);
            ivAgree.animate().scaleX(1f).scaleY(1f).setDuration(200)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(2.2f)).start();
        }
    }

    private void showHint() {
        if (tvHint != null) {
            tvHint.setAlpha(0f);
            tvHint.setVisibility(View.VISIBLE);
            tvHint.animate().alpha(1f).setDuration(180).start();
        }
        View row = findViewById(R.id.row_agree);
        if (row != null) {
            row.animate().translationX(10f).setDuration(60).withEndAction(() ->
                    row.animate().translationX(-8f).setDuration(60).withEndAction(() ->
                            row.animate().translationX(6f).setDuration(60).withEndAction(() ->
                                    row.animate().translationX(0f).setDuration(80).start()).start()).start()).start();
        }
    }

    private void saveAgreed() {
        getSharedPreferences("agreement_pref", MODE_PRIVATE)
                .edit().putBoolean("has_agreed", true).commit();
        startActivity(new Intent(this, MainActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private void pressFeedback(View v) {
        v.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                view.animate().scaleX(0.98f).scaleY(0.98f).setDuration(90).start();
            } else if (event.getActionMasked() == MotionEvent.ACTION_UP
                    || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                view.animate().scaleX(1f).scaleY(1f).setDuration(160)
                        .setInterpolator(new DecelerateInterpolator(1.4f)).start();
            }
            return false;
        });
    }

    @Override
    public void onBackPressed() {
        finishAffinity();
    }
}
