package com.xikeworks.fileprobe.universal;

import android.app.ProgressDialog;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class ApkDownloader {

    public static void downloadAndInstall(Context context, String url) {
        ProgressDialog pd = new ProgressDialog(context);
        pd.setMessage("正在下载更新...");
        pd.setCancelable(false);
        pd.show();

        new Thread(() -> {
            try {
                File dir = context.getExternalFilesDir(null);
                if (dir == null) dir = context.getCacheDir();
                File apk = new File(dir, "update.apk");

                URL u = new URL(url);
                HttpURLConnection conn = (HttpURLConnection) u.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                conn.connect();
                int status = conn.getResponseCode();
                if (status != 200) {
                    throw new java.io.IOException("服务器返回 HTTP " + status);
                }
                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(apk)) {
                    byte[] buf = new byte[8192];
                    int len;
                    while ((len = is.read(buf)) != -1) fos.write(buf, 0, len);
                    fos.flush();
                } finally {
                    conn.disconnect();
                }
                if (apk.length() <= 0) {
                    throw new java.io.IOException("下载到的文件是空的");
                }

                new Handler(Looper.getMainLooper()).post(() -> {
                    try { pd.dismiss(); } catch (Exception ignored) {}
                    installApk(context, apk);
                });

            } catch (Exception e) {
                new Handler(Looper.getMainLooper()).post(() -> {
                    try { pd.dismiss(); } catch (Exception ignored) {}
                    Ui.toast(context, "下载失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
                });
            }
        }).start();
    }

    private static void installApk(Context context, File apk) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Uri uri;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                uri = FileProvider.getUriForFile(
                        context,
                        "com.xikeworks.fileprobe.universal.fileprovider",
                        apk);
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } else {
                uri = Uri.fromFile(apk);
            }
            intent.setDataAndType(uri, "application/vnd.android.package-archive");
            context.startActivity(intent);
        } catch (Exception e) {
            Ui.toast(context, "安装失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage())
                    + "。如未开启「安装未知应用」，请在系统设置里允许本应用安装。");
        }
    }
}