package com.xikeworks.fileprobe.universal;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.OvershootInterpolator;

public class DashboardView extends View {

    public static final int STATE_CHECKING = 0;
    public static final int STATE_CONNECTED = 1;
    public static final int STATE_OFFLINE = 2;
    public static final int STATE_UNCONFIGURED = 3;

    private int currentState = STATE_CHECKING;

    private Paint bgPaint;
    private Paint iconPaint;
    private Paint textPaint;
    private Path iconPath;

    private int colorSuccess;
    private int colorSuccessBg;
    private int colorWarning;
    private int colorWarningBg;
    private int colorDanger;
    private int colorDangerBg;

    private void initThemeColors() {
        colorSuccess = getContext().getColor(R.color.success);
        colorSuccessBg = getContext().getColor(R.color.chip_ok_bg);
        colorWarning = getContext().getColor(R.color.warning);
        colorWarningBg = getContext().getColor(R.color.chip_warn_bg);
        colorDanger = getContext().getColor(R.color.danger);
        colorDangerBg = getContext().getColor(R.color.chip_danger_bg);
        // 主题切换后重新取色
        addOnAttachStateChangeListener(new OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { initThemeColors(); invalidate(); }
            @Override public void onViewDetachedFromWindow(View v) { }
        });
    }

    private RectF boxRect;
    private float iconScale = 1.0f;
    private float iconRotation = 0f;
    private String statusText = "检测中...";

    public DashboardView(Context context) {
        super(context);
        initThemeColors();
        init();
    }

    public DashboardView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initThemeColors();
        init();
    }

    private void init() {
        bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        
        iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeWidth(6f);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);

        textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setTextSize(14f * getResources().getDisplayMetrics().scaledDensity);
        textPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);

        iconPath = new Path();
        boxRect = new RectF();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int h = getHeight();
		
        float boxSize = 34f * getResources().getDisplayMetrics().density;
        float boxLeft = getPaddingLeft();
        float boxTop = (h - boxSize) / 2f;
        boxRect.set(boxLeft, boxTop, boxLeft + boxSize, boxTop + boxSize);
        
        if (currentState == STATE_CONNECTED) {
            bgPaint.setColor(colorSuccessBg);
            textPaint.setColor(colorSuccess);
        } else if (currentState == STATE_CHECKING || currentState == STATE_UNCONFIGURED) {
            bgPaint.setColor(colorWarningBg);
            textPaint.setColor(colorWarning);
        } else {
            bgPaint.setColor(colorDangerBg);
            textPaint.setColor(colorDanger);
        }
        
        canvas.drawRoundRect(boxRect, 10f * getResources().getDisplayMetrics().density, 10f * getResources().getDisplayMetrics().density, bgPaint);

        
        canvas.save();
        canvas.translate(boxRect.centerX(), boxRect.centerY());
        canvas.scale(iconScale, iconScale);
        canvas.rotate(iconRotation);

        if (currentState == STATE_CONNECTED) {
            iconPaint.setColor(colorSuccess);
            iconPath.reset();
            float size = boxSize * 0.25f;
            iconPath.moveTo(-size, 0);
            iconPath.lineTo(-size * 0.2f, size * 0.8f);
            iconPath.lineTo(size * 1.2f, -size * 0.6f);
            canvas.drawPath(iconPath, iconPaint);
        } else if (currentState == STATE_UNCONFIGURED) {
            iconPaint.setColor(colorWarning);
            float dash = boxSize * 0.18f;
            canvas.drawLine(-dash, 0, dash, 0, iconPaint);
        } else if (currentState == STATE_CHECKING) {
            iconPaint.setColor(colorWarning);
            canvas.drawArc(-boxSize * 0.25f, -boxSize * 0.25f, boxSize * 0.25f, boxSize * 0.25f, 0, 270, false, iconPaint);
        } else {
            iconPaint.setColor(colorDanger);
            float size = boxSize * 0.2f;
            canvas.drawLine(-size, -size, size, size, iconPaint);
            canvas.drawLine(size, -size, -size, size, iconPaint);
        }
        canvas.restore();

        
        float textX = boxRect.right + 10f * getResources().getDisplayMetrics().density;
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textCenterY = h / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(statusText, textX, textCenterY, textPaint);
    }

    public void setState(int state) {
        if (state == STATE_CONNECTED) setState(state, "已连接");
        else if (state == STATE_CHECKING) setState(state, "检测中");
        else if (state == STATE_UNCONFIGURED) setState(state, "未配置平台");
        else setState(state, "未连接");
    }

    /** 同一个状态可以带不同说明，例如「未配置平台」「云端已关闭」。 */
    public void setState(int state, String label) {
        boolean changed = this.currentState != state;
        this.currentState = state;
        if (label != null && !label.isEmpty()) statusText = label;
        if (!changed) { invalidate(); return; }

        
        ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(300);
        anim.setInterpolator(new OvershootInterpolator(2.0f));
        anim.addUpdateListener(animation -> {
            float fraction = animation.getAnimatedFraction();
            iconScale = 0.5f + 0.5f * fraction;
            iconRotation = -90f + 90f * fraction;
            invalidate();
        });
        anim.start();
    }
}