package com.xikeworks.fileprobe.universal;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import androidx.core.content.ContextCompat;

public class LoadingIconView extends View {

    private int currentIcon = 0; 
    private Paint paint;
    private Path path;

    private float iconScale = 1.0f;
    private float iconRotation = 0f;

    private int colorAccent;

    public LoadingIconView(Context context) {
        super(context);
        init();
    }

    public LoadingIconView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        colorAccent = ContextCompat.getColor(getContext(), R.color.accent); // 动态读取品牌蓝

        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(4f * getResources().getDisplayMetrics().density);
        paint.setColor(colorAccent);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        path = new Path();

        startAnimation();
    }

    private void startAnimation() {
        ValueAnimator timer = ValueAnimator.ofFloat(0f, 2f);
        timer.setDuration(2000);
        timer.setRepeatCount(ValueAnimator.INFINITE);
        timer.addUpdateListener(animation -> {
            float value = (float) animation.getAnimatedValue();
            if (value > 1.9f && value < 1.95f) {
                switchIcon();
            }
        });
        timer.start();
    }

    private void switchIcon() {
        currentIcon = (currentIcon == 0) ? 1 : 0;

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

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        float cx = w / 2f;
        float cy = h / 2f;
        float size = Math.min(w, h) * 0.22f; 

        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(iconScale, iconScale);
        canvas.rotate(iconRotation);

        path.reset();
        if (currentIcon == 0) {
            path.moveTo(0, size);
            path.lineTo(0, -size);
            path.moveTo(-size * 0.6f, -size * 0.4f);
            path.lineTo(0, -size);
            path.lineTo(size * 0.6f, -size * 0.4f);
            path.moveTo(-size * 0.8f, size * 1.2f);
            path.lineTo(size * 0.8f, size * 1.2f);
        } else {
            path.addCircle(0, 0, size * 0.8f, Path.Direction.CW);
            path.moveTo(size * 0.6f, size * 0.6f);
            path.lineTo(size * 1.2f, size * 1.2f);
        }
        canvas.drawPath(path, paint);
        canvas.restore();
    }
}