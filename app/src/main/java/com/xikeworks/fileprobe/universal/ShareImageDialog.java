package com.xikeworks.fileprobe.universal;

import android.app.Dialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class ShareImageDialog extends Dialog {

    private Context context;
    private String fileName, riskText, statsText;
    private View cardContainer;
    private float startX, startY;

    public ShareImageDialog(Context context, String fileName, String riskText, String statsText, float startX, float startY) {
        super(context);
        this.context = context;
        this.fileName = fileName;
        this.riskText = riskText;
        this.statsText = statsText;
        this.startX = startX;
        this.startY = startY;

        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setContentView(R.layout.dialog_share_preview);
        setCancelable(true);
        setCanceledOnTouchOutside(true);


        initViews();
    }

    private void initViews() {
        cardContainer = findViewById(R.id.card_container);
        TextView tvFile = findViewById(R.id.tv_preview_file);
        TextView tvRisk = findViewById(R.id.tv_preview_risk);
        TextView tvStats = findViewById(R.id.tv_preview_stats);
        TextView btnSave = findViewById(R.id.btn_save);
        TextView btnShare = findViewById(R.id.btn_share);
        TextView btnClose = findViewById(R.id.btn_close);

        tvFile.setText(fileName);
        tvRisk.setText(riskText);
        tvStats.setText(statsText);

        btnClose.setOnClickListener(v -> dismiss());

        btnSave.setOnClickListener(v -> {
            Bitmap bitmap = generateBitmap();
            if (bitmap != null) {
                saveToGallery(bitmap);
                btnSave.setText("已保存");
                btnSave.setTextColor(Color.parseColor("#0066FF")); // 品牌蓝
            }
        });

        btnShare.setOnClickListener(v -> {
            Bitmap bitmap = generateBitmap();
            if (bitmap != null) {
                shareImage(bitmap);
            }
        });
    }

    @Override
    public void show() {
        super.show();
        DialogUi.applyStandard(this);
        cardContainer.getViewTreeObserver().addOnGlobalLayoutListener(
            new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                @Override
                public void onGlobalLayout() {
                    cardContainer.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                    int[] location = new int[2];
                    cardContainer.getLocationOnScreen(location);
                    float finalX = location[0];
                    float finalY = location[1];

                    float deltaX = startX - finalX;
                    float deltaY = startY - finalY;

                    // 弹性入场：从点击位置弹到中间，位移做上限，避免长距离拖拽显得卡
                    float maxShift = 120f * cardContainer.getResources().getDisplayMetrics().density;
                    deltaX = Math.max(-maxShift, Math.min(maxShift, deltaX));
                    deltaY = Math.max(-maxShift, Math.min(maxShift, deltaY));

                    cardContainer.setScaleX(0.82f);
                    cardContainer.setScaleY(0.82f);
                    cardContainer.setAlpha(0f);
                    cardContainer.setTranslationX(deltaX);
                    cardContainer.setTranslationY(deltaY);

                    cardContainer.animate()
                            .translationX(0)
                            .translationY(0)
                            .scaleX(1f)
                            .scaleY(1f)
                            .alpha(1f)
                            .setDuration(460L)
                            .setInterpolator(new OvershootInterpolator(1.55f))
                            .start();
                }
            }
        );
    }

    private Bitmap generateBitmap() {
        try {
            if (cardContainer.getWidth() <= 0 || cardContainer.getHeight() <= 0) {
                Toast.makeText(context, "界面还没准备好，请稍后再试", Toast.LENGTH_SHORT).show();
                return null;
            }
            Bitmap bitmap = Bitmap.createBitmap(cardContainer.getWidth(), cardContainer.getHeight(), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            cardContainer.draw(canvas);
            return bitmap;
        } catch (Exception e) {
            Toast.makeText(context, "生成图片失败", Toast.LENGTH_SHORT).show();
            return null;
        }
    }

    private void saveToGallery(Bitmap bitmap) {
        try {
            String displayName = "FileProbe_Report_" + System.currentTimeMillis() + ".png";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, displayName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES);
                Uri uri = context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri != null) {
                    OutputStream os = context.getContentResolver().openOutputStream(uri);
                    if (os == null) {
                        Toast.makeText(context, "保存失败：无法写入相册", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    try {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, os);
                    } finally {
                        os.close();
                    }
                    Toast.makeText(context, "已保存至相册", Toast.LENGTH_SHORT).show();
                }
            } else {
                File picturesDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
                File file = new File(picturesDir, displayName);
                FileOutputStream fos = new FileOutputStream(file);
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos);
                fos.close();
                Toast.makeText(context, "已保存至相册", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(context, "保存失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void shareImage(Bitmap bitmap) {
        try {
            File cachePath = new File(context.getCacheDir(), "images");
            cachePath.mkdirs();
            File file = new File(cachePath, "share_report.png");
            FileOutputStream stream = new FileOutputStream(file);
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
            stream.close();

            Uri contentUri = FileProvider.getUriForFile(context, "com.xikeworks.fileprobe.universal.fileprovider", file);

            if (contentUri != null) {
                Intent shareIntent = new Intent();
                shareIntent.setAction(Intent.ACTION_SEND);
                shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                shareIntent.setDataAndType(contentUri, context.getContentResolver().getType(contentUri));
                shareIntent.putExtra(Intent.EXTRA_STREAM, contentUri);
                context.startActivity(Intent.createChooser(shareIntent, "分享检测报告"));
            }
        } catch (Exception e) {
            Toast.makeText(context, "分享失败: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}