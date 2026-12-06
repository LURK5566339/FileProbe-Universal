package com.xikeworks.fileprobe.universal;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewOutlineProvider;

import java.lang.ref.WeakReference;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 液态玻璃底部导航栏 v4。
 *
 * 这一版按官方文档重做渲染与裁剪：
 *  - 阴影与裁剪：ViewOutlineProvider 给出与胶囊完全一致的圆角 outline，setClipToOutline(true) 让绘制被裁到同一条轮廓，
 *    阴影交给 elevation / translationZ 由系统按 outline 投影，不再自己画放大矩形（上一版左下右下凸出来的就是那个）；
 *  - 渲染：背景模糊改成 RenderNode + RenderEffect.createBlurEffect，GPU 侧完成，主线程不再做 CPU 高斯、不再分配位图；
 *    抓背景只在空闲时进行（触摸期间一律跳过），页面滚动时不会一卡一卡；
 *  - 绘制期零分配：所有 Paint / Shader / RectF / Matrix / FontMetrics 都是字段，高光用同一个 RadialGradient 改 localMatrix。
 */
public class LiquidNavView extends View {

    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    private static final int TAB_COUNT = 4;
    private static final long MIN_CAPTURE_INTERVAL_MS = 500L;
    private static final long PERIODIC_CAPTURE_MS = 1200L;

    private static final int[] TAB_ICON_RES = {
            R.drawable.ic_nav_file, R.drawable.ic_nav_hash, R.drawable.ic_nav_app, R.drawable.ic_nav_about
    };
    private static final String[] TAB_TEXT = {"文件", "哈希", "应用", "关于"};

    private static final float K_PILL = 430f;
    private static final float C_PILL = 26f;
    private static final float K_PRESS = 950f;
    private static final float C_PRESS = 46f;

    private final Drawable[] iconsNormal = new Drawable[TAB_COUNT];
    private final Drawable[] iconsAccent = new Drawable[TAB_COUNT];
    private final Drawable[] iconsHover = new Drawable[TAB_COUNT];

    private int selectedIndex = 0;
    private int heldIndex = -1;

    private float itemW = 0f;
    private float sideInset = 0f;
    private float topInset = 0f;
    private float pillW0 = 0f;
    private float pillH = 0f;

    private float pillCX = 0f;
    private float pillVel = 0f;
    private float targetCX = 0f;
    private float press = 0f;
    private float pressTarget = 0f;
    private float pressVel = 0f;

    private float specX = -1f, specY = -1f, specAlpha = 0f;
    private boolean touching = false;
    /** 松手吸附 / 取消回位 / 程序切页共用的弹性补间 */
    private boolean snapping = false;
    private float snapFromX = 0f;
    private float snapToX = 0f;
    private long snapStartNanos = 0L;
    private float snapDurMs = 170f;
    private static final float SNAP_BASE_MS = 150f;
    private static final float SNAP_PER_CELL_MS = 90f;
    private static final float SNAP_MAX_MS = 460f;
    private static final float SNAP_OVERSHOOT = 1.15f;

    private final Paint glassPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specularPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint noisePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hairlinePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensTintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensGlossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Path capsulePath = new Path();
    private final Path ringPath = new Path();
    private final Path innerPath = new Path();
    private final Path lensPath = new Path();
    private final RectF rect = new RectF();
    private final RectF lensRect = new RectF();
    private final Rect tmpRect = new Rect();
    private final Matrix lensMatrix = new Matrix();
    private final Matrix specMatrix = new Matrix();
    private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();

    private RadialGradient specShader;
    private BitmapShader noiseShader;
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pulsePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private RadialGradient haloShader;
    private final Matrix haloMatrix = new Matrix();
    private int pulseIndex = -1;
    private float pulse = 1f;
    /** 按下瞬间的透镜闪光：即使振动没生效，也能看出 ACTION_DOWN 进来了 */
    private float flash = 0f;
    private final Paint flashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private WeakReference<View> backdropRef;
    private RenderNode sourceNode;
    private RenderEffect blurEffect;
    private Bitmap softBitmap;
    private volatile boolean captureRunning = false;
    private long lastCaptureAt = 0L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ExecutorService blurExecutor;
    private final int[] navLoc = new int[2];
    private final int[] srcLoc = new int[2];

    private boolean night = false;
    private float density = 1f;
    private int colorAccent;
    private int colorHint;
    private int colorHover;

    private OnTabSelectedListener listener;
    private long downTimeMs = 0L;
    private float downX = 0f;
    private float downY = 0f;
    private boolean longPressFired = false;
    private boolean movedDuringTouch = false;

    private boolean frameScheduled = false;
    private long lastFrameNanos = 0L;

    private final Choreographer.FrameCallback frameCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            frameScheduled = false;
            stepSprings(frameTimeNanos);
        }
    };

    private final Runnable periodicCapture = new Runnable() {
        @Override
        public void run() {
            if (!touching) captureBackdrop();
            handler.postDelayed(this, PERIODIC_CAPTURE_MS);
        }
    };

    private final Runnable pendingCapture = new Runnable() {
        @Override
        public void run() {
            if (!touching) captureBackdrop();
        }
    };

    public LiquidNavView(Context context) {
        super(context);
        init();
    }

    public LiquidNavView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public LiquidNavView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private float dp(float v) {
        return v * density;
    }

    private void init() {
        density = getResources().getDisplayMetrics().density;
        colorAccent = getResources().getColor(R.color.accent);
        blurExecutor = Executors.newSingleThreadExecutor();

        textPaint.setTextSize(dp(13f));
        textPaint.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        textPaint.setTextAlign(Paint.Align.LEFT);

        hairlinePaint.setStyle(Paint.Style.STROKE);
        hairlinePaint.setStrokeWidth(Math.max(1f, dp(1f)));
        lensBorderPaint.setStyle(Paint.Style.STROKE);
        lensBorderPaint.setStrokeWidth(Math.max(1f, dp(1f)));

        // 半径 1 的白色高光，绘制时只改 localMatrix，不重建 Shader
        specShader = new RadialGradient(0f, 0f, 1f,
                new int[]{Color.argb(255, 255, 255, 255), Color.argb(0, 255, 255, 255)},
                new float[]{0f, 1f}, Shader.TileMode.CLAMP);
        specularPaint.setShader(specShader);

        haloShader = new RadialGradient(0f, 0f, 1f,
                new int[]{Color.argb(120, Color.red(colorAccent), Color.green(colorAccent), Color.blue(colorAccent)),
                        Color.argb(0, Color.red(colorAccent), Color.green(colorAccent), Color.blue(colorAccent))},
                null, Shader.TileMode.CLAMP);
        haloPaint.setShader(haloShader);
        pulsePaint.setStyle(Paint.Style.STROKE);

        buildNoise();

        // 官方文档做法：outline 与圆角必须一致，配合 clipToOutline 让裁剪与阴影共用同一条轮廓
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
            }
        });
        setClipToOutline(true);
        setElevation(dp(6f));
        setWillNotDraw(false);

        updateTheme();
    }

    private void buildNoise() {
        int size = 96;
        Bitmap noise = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Random rnd = new Random(11);
        int[] pixels = new int[size * size];
        for (int i = 0; i < pixels.length; i++) {
            int a = 5 + rnd.nextInt(10);
            int v = 200 + rnd.nextInt(56);
            pixels[i] = Color.argb(a, v, v, v);
        }
        noise.setPixels(pixels, 0, size, 0, 0, size, size);
        noiseShader = new BitmapShader(noise, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        noisePaint.setShader(noiseShader);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateTheme();
    }

    private void updateTheme() {
        night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        colorHint = night ? Color.parseColor("#9AA0AA") : Color.parseColor("#8B9098");
        colorHover = blend(colorHint, colorAccent, 0.5f);
        rebuildShaders();
        loadIcons();
        invalidate();
    }

    private void rebuildShaders() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        tintPaint.setShader(new LinearGradient(0, 0, 0, h,
                night ? Color.argb(70, 26, 28, 34) : Color.argb(74, 255, 255, 255),
                night ? Color.argb(120, 12, 13, 17) : Color.argb(46, 236, 240, 248),
                Shader.TileMode.CLAMP));

        glossPaint.setShader(new LinearGradient(0, 0, 0, h * 0.52f,
                night ? Color.argb(52, 255, 255, 255) : Color.argb(96, 255, 255, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));

        int bright = night ? Color.argb(150, 255, 255, 255) : Color.argb(190, 255, 255, 255);
        int dim = night ? Color.argb(36, 255, 255, 255) : Color.argb(52, 255, 255, 255);
        hairlinePaint.setShader(new LinearGradient(0, 0, w, h,
                new int[]{bright, dim, Color.TRANSPARENT, Color.TRANSPARENT, dim, bright},
                new float[]{0f, 0.2f, 0.44f, 0.56f, 0.8f, 1f}, Shader.TileMode.CLAMP));

        lensTintPaint.setShader(new LinearGradient(0, 0, 0, h,
                night ? Color.argb(56, 255, 255, 255) : Color.argb(120, 255, 255, 255),
                night ? Color.argb(24, 255, 255, 255) : Color.argb(52, 255, 255, 255),
                Shader.TileMode.CLAMP));

        lensGlossPaint.setShader(new LinearGradient(0, 0, 0, h * 0.55f,
                night ? Color.argb(70, 255, 255, 255) : Color.argb(150, 255, 255, 255),
                Color.TRANSPARENT, Shader.TileMode.CLAMP));

        lensBorderPaint.setShader(null);
        lensBorderPaint.setColor(night ? Color.argb(110, 255, 255, 255) : Color.argb(210, 255, 255, 255));
    }

    public void setBackdropSource(View view) {
        backdropRef = view == null ? null : new WeakReference<>(view);
        invalidateBackdrop();
    }

    public void invalidateBackdrop() {
        lastCaptureAt = 0L;
        handler.removeCallbacks(pendingCapture);
        handler.postDelayed(pendingCapture, 80L);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.postDelayed(periodicCapture, 200L);
    }

    @Override
    protected void onDetachedFromWindow() {
        handler.removeCallbacks(periodicCapture);
        handler.removeCallbacks(pendingCapture);
        super.onDetachedFromWindow();
    }

    // ---------------- 背景：RenderNode + RenderEffect ----------------

    private void captureBackdrop() {
        View src = backdropRef == null ? null : backdropRef.get();
        int w = getWidth();
        int h = getHeight();
        if (src == null || w <= 0 || h <= 0 || src.getWidth() <= 0 || src.getHeight() <= 0) return;

        long now = System.currentTimeMillis();
        if (now - lastCaptureAt < MIN_CAPTURE_INTERVAL_MS) return;
        lastCaptureAt = now;

        getLocationInWindow(navLoc);
        src.getLocationInWindow(srcLoc);
        int dx = navLoc[0] - srcLoc[0];
        int dy = navLoc[1] - srcLoc[1];

        if (Build.VERSION.SDK_INT >= 31 && isHardwareAccelerated()) {
            try {
                if (sourceNode == null) sourceNode = new RenderNode("fp-nav-backdrop");
                sourceNode.setPosition(0, 0, w, h);
                android.graphics.RecordingCanvas rc = sourceNode.beginRecording();
                rc.translate(-dx, -dy);
                src.draw(rc);
                sourceNode.endRecording();
                float r = dp(14f);
                if (blurEffect == null) blurEffect = RenderEffect.createBlurEffect(r, r, Shader.TileMode.CLAMP);
                sourceNode.setRenderEffect(blurEffect);
                invalidate();
            } catch (Throwable ignored) {
                // 任何异常都退回软件模糊
                sourceNode = null;
            }
            if (sourceNode != null) return;
        }

        // Android 11 及以下：CPU 模糊兜底，只在后台线程做
        if (captureRunning) return;
        captureRunning = true;
        try {
            final Bitmap shot = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(shot);
            c.translate(-dx, -dy);
            src.draw(c);
            final int radius = Math.max(8, Math.round(dp(10f)));
            blurExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    final Bitmap blurred = boxBlur(shot, radius);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            Bitmap old = softBitmap;
                            softBitmap = blurred;
                            captureRunning = false;
                            if (old != null && !old.isRecycled()) old.recycle();
                            invalidate();
                        }
                    });
                }
            });
        } catch (Throwable t) {
            captureRunning = false;
        }
    }

    private static Bitmap boxBlur(Bitmap src, int radius) {
        int w = src.getWidth();
        int h = src.getHeight();
        int[] in = new int[w * h];
        src.getPixels(in, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int pass = 0; pass < 3; pass++) {
            blurH(in, tmp, w, h, radius);
            blurV(tmp, in, w, h, radius);
        }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(in, 0, w, 0, 0, w, h);
        if (!src.isRecycled()) src.recycle();
        return out;
    }

    private static void blurH(int[] in, int[] out, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w;
            int a = 0, rr = 0, gg = 0, bb = 0;
            for (int x = -r; x <= r; x++) {
                int px = in[row + clamp(x, w)];
                a += (px >>> 24);
                rr += (px >> 16) & 0xFF;
                gg += (px >> 8) & 0xFF;
                bb += px & 0xFF;
            }
            for (int x = 0; x < w; x++) {
                out[row + x] = ((a / div) << 24) | ((rr / div) << 16) | ((gg / div) << 8) | (bb / div);
                int add = in[row + clamp(x + r + 1, w)];
                int sub = in[row + clamp(x - r, w)];
                a += (add >>> 24) - (sub >>> 24);
                rr += ((add >> 16) & 0xFF) - ((sub >> 16) & 0xFF);
                gg += ((add >> 8) & 0xFF) - ((sub >> 8) & 0xFF);
                bb += (add & 0xFF) - (sub & 0xFF);
            }
        }
    }

    private static void blurV(int[] in, int[] out, int w, int h, int r) {
        int div = r * 2 + 1;
        for (int x = 0; x < w; x++) {
            int a = 0, rr = 0, gg = 0, bb = 0;
            for (int y = -r; y <= r; y++) {
                int px = in[clamp(y, h) * w + x];
                a += (px >>> 24);
                rr += (px >> 16) & 0xFF;
                gg += (px >> 8) & 0xFF;
                bb += px & 0xFF;
            }
            for (int y = 0; y < h; y++) {
                out[y * w + x] = ((a / div) << 24) | ((rr / div) << 16) | ((gg / div) << 8) | (bb / div);
                int add = in[clamp(y + r + 1, h) * w + x];
                int sub = in[clamp(y - r, h) * w + x];
                a += (add >>> 24) - (sub >>> 24);
                rr += ((add >> 16) & 0xFF) - ((sub >> 16) & 0xFF);
                gg += ((add >> 8) & 0xFF) - ((sub >> 8) & 0xFF);
                bb += (add & 0xFF) - (sub & 0xFF);
            }
        }
    }

    private static int clamp(int v, int max) {
        if (v < 0) return 0;
        if (v >= max) return max - 1;
        return v;
    }

    // ---------------- 几何 ----------------

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        sideInset = dp(7f);
        topInset = dp(6f);
        pillH = h - topInset * 2f;
        itemW = (w - sideInset * 2f) / (float) TAB_COUNT;
        pillW0 = itemW - dp(4f);

        rect.set(0, 0, w, h);
        float rad = h / 2f;
        capsulePath.reset();
        capsulePath.addRoundRect(rect, rad, rad, Path.Direction.CW);

        float inset = dp(5f);
        innerPath.reset();
        innerPath.addRoundRect(new RectF(inset, inset, w - inset, h - inset), rad - inset, rad - inset, Path.Direction.CW);

        pillCX = cellCenter(selectedIndex);
        targetCX = pillCX;
        pillVel = 0f;

        if (sourceNode != null) {
            sourceNode.setPosition(0, 0, w, h);
        }

        rebuildShaders();
        loadIcons();
        invalidateBackdrop();
    }

    /** 从当前透镜位置弹性滑到目标格中心；距离越远时长越长，带过冲回弹。 */
    private void startSnap(float toX) {
        snapFromX = pillCX;
        snapToX = toX;
        float cells = itemW > 0f ? Math.abs(toX - pillCX) / itemW : 0f;
        snapDurMs = Math.min(SNAP_MAX_MS, SNAP_BASE_MS + SNAP_PER_CELL_MS * cells);
        snapStartNanos = System.nanoTime();
        snapping = true;
        pillVel = 0f;
        startFrames();
    }

    private float clampCX(float x) {
        float min = cellCenter(0);
        float max = cellCenter(TAB_COUNT - 1);
        return x < min ? min : (x > max ? max : x);
    }

    private float cellCenter(int index) {
        return sideInset + itemW * (index + 0.5f);
    }

    private void loadIcons() {
        for (int i = 0; i < TAB_COUNT; i++) {
            try {
                Drawable base = getResources().getDrawable(TAB_ICON_RES[i], getContext().getTheme());
                Drawable n = base.getConstantState() != null ? base.getConstantState().newDrawable() : base;
                Drawable a = base.getConstantState() != null ? base.getConstantState().newDrawable() : base;
                Drawable hv = base.getConstantState() != null ? base.getConstantState().newDrawable() : base;
                n.mutate().setTint(colorHint);
                a.mutate().setTint(colorAccent);
                hv.mutate().setTint(colorHover);
                iconsNormal[i] = n;
                iconsAccent[i] = a;
                iconsHover[i] = hv;
            } catch (Throwable t) {
                iconsNormal[i] = null;
                iconsAccent[i] = null;
                iconsHover[i] = null;
            }
        }
    }

    // ---------------- 弹簧 ----------------

    private void startFrames() {
        if (frameScheduled) return;
        frameScheduled = true;
        Choreographer.getInstance().postFrameCallback(frameCallback);
    }

    private void stepSprings(long frameNanos) {
        float dt = lastFrameNanos == 0L ? 0.016f : (frameNanos - lastFrameNanos) / 1e9f;
        lastFrameNanos = frameNanos;
        if (dt <= 0f) dt = 0.016f;
        if (dt > 0.05f) dt = 0.05f;

        if (snapping) {
            float st = (frameNanos - snapStartNanos) / (snapDurMs * 1000000f);
            if (st >= 1f) {
                pillCX = snapToX;
                snapping = false;
            } else {
                float u = st - 1f;
                float e = 1f + (SNAP_OVERSHOOT + 1f) * u * u * u + SNAP_OVERSHOOT * u * u;
                pillCX = snapFromX + (snapToX - snapFromX) * e;
            }
            pillVel = 0f;
        } else if (touching) {
            // 拖动期严格跟手：透镜中心等于手指映射值，不做弹簧滞后，也不按格吸附
            pillCX = targetCX;
            pillVel = 0f;
        } else {
            pillVel += (K_PILL * (targetCX - pillCX) - C_PILL * pillVel) * dt;
            pillCX += pillVel * dt;
        }

        pressVel += (K_PRESS * (pressTarget - press) - C_PRESS * pressVel) * dt;
        press += pressVel * dt;
        if (press < 0f) { press = 0f; pressVel = 0f; }
        if (press > 1.2f) press = 1.2f;

        if (pulse < 1f) pulse = Math.min(1f, pulse + dt / 0.34f);
        if (flash > 0f) flash = Math.max(0f, flash - dt / 0.22f);

        // 悬浮：整块玻璃按抬起量抬高，阴影由系统按 outline 投，不会在左下右下鼓包
        float wantedZ = press * dp(7f);
        if (Math.abs(getTranslationZ() - wantedZ) > 0.3f) setTranslationZ(wantedZ);

        boolean moving = snapping || Math.abs(targetCX - pillCX) > 0.4f || Math.abs(pillVel) > 6f
                || Math.abs(pressTarget - press) > 0.01f || Math.abs(pressVel) > 0.05f
                || pulse < 1f;
        if (!moving && !touching) {
            pillCX = targetCX;
            pillVel = 0f;
            press = pressTarget;
            pressVel = 0f;
            lastFrameNanos = 0L;
        } else {
            startFrames();
        }
        invalidate();
    }

    private float stretch() {
        return Math.min(0.32f, Math.abs(pillVel) * 0.00035f);
    }

    // ---------------- 绘制 ----------------

    private void drawBackdrop(Canvas canvas, int w, int h) {
        if (sourceNode != null && canvas.isHardwareAccelerated()) {
            canvas.drawRenderNode(sourceNode);
            return;
        }
        if (softBitmap != null && !softBitmap.isRecycled()) {
            rect.set(0, 0, w, h);
            glassPaint.setAlpha(255);
            canvas.drawBitmap(softBitmap, null, rect, glassPaint);
        }
    }

    private void drawBackdropScaled(Canvas canvas, float cx, float cy, float scale) {
        canvas.save();
        canvas.translate(cx, cy);
        canvas.scale(scale, scale);
        canvas.translate(-cx, -cy);
        if (sourceNode != null && canvas.isHardwareAccelerated()) {
            canvas.drawRenderNode(sourceNode);
        } else if (softBitmap != null && !softBitmap.isRecycled()) {
            rect.set(0, 0, getWidth(), getHeight());
            glassPaint.setAlpha(255);
            canvas.drawBitmap(softBitmap, null, rect, glassPaint);
        }
        canvas.restore();
    }

    private void drawGlassPanel(Canvas canvas, int w, int h) {
        float rad = h / 2f;

        canvas.save();
        canvas.clipPath(capsulePath);

        drawBackdrop(canvas, w, h);

        // 边缘折射：只在胶囊内侧 5dp 的环里把背景放大一点，做出玻璃厚边的透镜感
        ringPath.reset();
        ringPath.setFillType(Path.FillType.EVEN_ODD);
        ringPath.addPath(capsulePath);
        ringPath.addPath(innerPath);
        canvas.save();
        canvas.clipPath(ringPath);
        drawBackdropScaled(canvas, w / 2f, h / 2f, 1.06f);
        canvas.restore();

        rect.set(0, 0, w, h);
        canvas.drawRect(rect, tintPaint);
        canvas.drawRect(rect, glossPaint);
        canvas.drawRect(rect, noisePaint);
        canvas.restore();

        float inset = hairlinePaint.getStrokeWidth() / 2f;
        rect.set(inset, inset, w - inset, h - inset);
        canvas.drawRoundRect(rect, rad - inset, rad - inset, hairlinePaint);
    }

    private void drawLens(Canvas canvas, int w, int h) {
        float st = stretch();
        float lensW = pillW0 * (1f + st);
        float lensH = pillH + press * dp(1.5f);
        float cx = pillCX;
        float cy = h / 2f - press * dp(2.5f);

        float l = cx - lensW / 2f;
        float t = cy - lensH / 2f;
        lensRect.set(l, t, l + lensW, t + lensH);
        float rad = lensH / 2f;

        lensPath.reset();
        lensPath.addRoundRect(lensRect, rad, rad, Path.Direction.CW);

        canvas.save();
        canvas.clipPath(lensPath);

        float k = 1.10f + 0.05f * press;
        drawBackdropScaled(canvas, cx, cy, k);

        canvas.drawRect(lensRect, lensTintPaint);
        canvas.drawRect(lensRect, lensGlossPaint);

        if (flash > 0.01f) {
            flashPaint.setColor(colorAccent);
            flashPaint.setAlpha((int) (95 * flash));
            canvas.drawRect(lensRect, flashPaint);
        }

        float hx = specX >= 0 ? specX : cx;
        float hy = specY >= 0 ? specY : cy;
        float radius = Math.max(lensW, lensH) * (0.62f + 0.25f * press);
        specMatrix.reset();
        specMatrix.setScale(radius, radius);
        specMatrix.postTranslate(hx, hy);
        specShader.setLocalMatrix(specMatrix);
        specularPaint.setAlpha((int) Math.max(0, Math.min(255, (40 + 90 * press) * (0.35f + 0.65f * specAlpha))));
        canvas.drawRect(lensRect, specularPaint);

        canvas.drawRect(lensRect, noisePaint);
        canvas.restore();

        float bi = lensBorderPaint.getStrokeWidth() / 2f;
        lensRect.set(l + bi, t + bi, l + lensW - bi, t + lensH - bi);
        canvas.drawRoundRect(lensRect, rad - bi, rad - bi, lensBorderPaint);
    }

    private void drawTabs(Canvas canvas, int w, int h) {
        float cy = h / 2f;
        float baseIcon = dp(20f);

        for (int i = 0; i < TAB_COUNT; i++) {
            float centerX = cellCenter(i);
            boolean selected = (i == selectedIndex);
            // 悬停强度按透镜中心与该格中心的距离连续插值，滑动时不会一格一跳
            float hoverW = 0f;
            if (press > 0.05f) {
                hoverW = 1f - Math.abs(pillCX - centerX) / (itemW * 0.9f);
                if (hoverW < 0f) hoverW = 0f;
                if (hoverW > 1f) hoverW = 1f;
            }
            boolean hovered = hoverW > 0.05f;
            Drawable icon = selected ? iconsAccent[i] : (hovered ? iconsHover[i] : iconsNormal[i]);

            float iconSize = baseIcon * (1f + 0.22f * press * hoverW);
            float liftY = -press * dp(3f) * hoverW;

            // 按下就有一圈品牌色光晕，不再只是"选中才高亮"
            if (hovered) {
                float hr = dp(26f) * (0.85f + 0.2f * press);
                haloMatrix.reset();
                haloMatrix.setScale(hr, hr);
                haloMatrix.postTranslate(centerX, cy + liftY);
                haloShader.setLocalMatrix(haloMatrix);
                haloPaint.setAlpha((int) Math.min(255, 150 * press * hoverW));
                canvas.drawCircle(centerX, cy + liftY, hr, haloPaint);
            }

            // 切换成功时从该格扩散一圈波纹
            if (pulse < 1f && i == pulseIndex) {
                pulsePaint.setStrokeWidth(dp(2f));
                pulsePaint.setColor(colorAccent);
                pulsePaint.setAlpha((int) (120 * (1f - pulse)));
                canvas.drawCircle(centerX, cy, dp(12f) + dp(22f) * pulse, pulsePaint);
            }

            if (selected) {
                String label = TAB_TEXT[i];
                float textW = textPaint.measureText(label);
                float gap = dp(6f);
                float group = iconSize + gap + textW;
                float startX = centerX - group / 2f;

                if (icon != null) {
                    int left = Math.round(startX);
                    int top = Math.round(cy - iconSize / 2f + liftY);
                    icon.setBounds(left, top, left + Math.round(iconSize), top + Math.round(iconSize));
                    icon.draw(canvas);
                }
                textPaint.setColor(colorAccent);
                textPaint.getFontMetrics(fontMetrics);
                float baseline = cy - (fontMetrics.ascent + fontMetrics.descent) / 2f + liftY;
                canvas.drawText(label, startX + iconSize + gap, baseline, textPaint);
            } else if (icon != null) {
                int left = Math.round(centerX - iconSize / 2f);
                int top = Math.round(cy - iconSize / 2f + liftY);
                icon.setBounds(left, top, left + Math.round(iconSize), top + Math.round(iconSize));
                icon.draw(canvas);
            }
        }
    }

    private static int blend(int a, int b, float t) {
        return Color.rgb(
                (int) (Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                (int) (Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                (int) (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        drawGlassPanel(canvas, w, h);

        canvas.save();
        canvas.clipPath(capsulePath);
        drawLens(canvas, w, h);
        drawTabs(canvas, w, h);
        canvas.restore();

    }

    // ---------------- 触摸 ----------------

    private int hitIndex(float x) {
        if (itemW <= 0) return -1;
        int idx = (int) ((x - sideInset) / itemW);
        if (idx < 0) idx = 0;
        if (idx >= TAB_COUNT) idx = TAB_COUNT - 1;
        return idx;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                touching = true;
                heldIndex = hitIndex(event.getX());
                specX = event.getX();
                specY = event.getY();
                specAlpha = 1f;
                pressTarget = 1f;
                // 按下不瞬移：从当前位置弹向手指，拖动会立刻接管
                targetCX = clampCX(event.getX());
                startSnap(targetCX);
                lastFrameNanos = 0L;
                downTimeMs = System.currentTimeMillis();
                downX = event.getX();
                downY = event.getY();
                longPressFired = false;
                movedDuringTouch = false;
                flash = 1f;
                Haptics.press(this);
                startFrames();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                specX = event.getX();
                specY = event.getY();
                if (Math.abs(event.getX() - downX) > dp(6f) || Math.abs(event.getY() - downY) > dp(6f)) {
                    movedDuringTouch = true;
                }
                int idx = hitIndex(event.getX());
                if (idx != heldIndex) {
                    heldIndex = idx;
                    // 拖动经过新格子只振动，不吸附
                    Haptics.tick(this);
                }
                snapping = false;
                targetCX = clampCX(event.getX());
                pillCX = targetCX;
                pillVel = 0f;
                startFrames();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                int target = hitIndex(event.getX());
                Haptics.release(this);
                specAlpha = 0f;
                pressTarget = 0f;
                targetCX = cellCenter(target);
                startSnap(targetCX);
                boolean changed = target != selectedIndex;
                selectedIndex = target;
                heldIndex = -1;
                touching = false;
                if (changed) {
                    pulseIndex = target;
                    pulse = 0f;
                    // 切换成功：吸附振动（松手时分模式给反馈）
                }
                startFrames();
                handler.removeCallbacks(pendingCapture);
                handler.postDelayed(pendingCapture, 260L);
                if (changed && listener != null) listener.onTabSelected(target);
                return true;
            }
            case MotionEvent.ACTION_CANCEL: {
                Haptics.cancel();
                specAlpha = 0f;
                pressTarget = 0f;
                targetCX = cellCenter(selectedIndex);
                startSnap(targetCX);
                heldIndex = -1;
                touching = false;
                startFrames();
                return true;
            }
            default:
                return super.onTouchEvent(event);
        }
    }

    // ---------------- 对外 API ----------------

    public int getSelectedTab() {
        return selectedIndex;
    }

    public void setSelectedTab(int index) {
        if (index < 0 || index >= TAB_COUNT || index == selectedIndex) return;
        selectedIndex = index;
        targetCX = cellCenter(index);
        startSnap(targetCX);
        invalidateBackdrop();
        if (listener != null) listener.onTabSelected(index);
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        this.listener = listener;
    }
}