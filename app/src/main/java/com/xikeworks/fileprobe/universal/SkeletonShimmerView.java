package com.xikeworks.fileprobe.universal;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import androidx.core.content.ContextCompat;

public class SkeletonShimmerView extends View {

    private Paint paint;
    private LinearGradient gradient;
    private Matrix matrix;
    private float translateX;
    private int viewWidth;

    public SkeletonShimmerView(Context context) {
        super(context);
        init();
    }

    public SkeletonShimmerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        matrix = new Matrix();
        // 移除 setLayerType 防止闪退
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        viewWidth = w;
        int shaderWidth = w / 2;
        int accentColor = ContextCompat.getColor(getContext(), R.color.accent);
        int highlightColor = Color.argb(30, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor));

        int colors[] = new int[]{
                Color.TRANSPARENT,
                highlightColor,
                Color.TRANSPARENT
        };
        
        gradient = new LinearGradient(0, 0, shaderWidth, h, colors, null, Shader.TileMode.CLAMP);
        paint.setShader(gradient);

        startShimmer();
    }

    private void startShimmer() {
        ValueAnimator animator = ValueAnimator.ofFloat(-viewWidth / 2f, viewWidth * 1.5f);
        animator.setDuration(2500); 
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(new LinearInterpolator());
        animator.addUpdateListener(animation -> {
            translateX = (float) animation.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (gradient != null) {
            matrix.setRotate(-25, viewWidth / 2f, getHeight() / 2f);
            matrix.postTranslate(translateX, 0);
            gradient.setLocalMatrix(matrix);
            canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        }
    }
}