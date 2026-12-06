package com.xikeworks.fileprobe.universal;

import android.app.Application;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class CrashLogger extends Application {

    private static final String TAG = "FileProbeCrash";
    private static final String PREFIX = "FileProbe_crash_";

    /** 全局 Application Context：给没有 Context 参数的网络层判断设置开关。 */
    public static android.content.Context app;

    @Override
    public void onCreate() {
        super.onCreate();
        app = this;
        // 保存过的主题要在界面起来之前生效，否则会先闪一下系统主题
        SettingsActivity.applySavedTheme(this);

        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            try {
                save(thread, throwable);
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
    }

    private void save(Thread thread, Throwable throwable) {
        String text = buildText(thread, throwable);
        Log.e(TAG, text);

        // 1. 隐藏沙盒（覆盖写入）
        File dir = getExternalFilesDir(null);
        if (dir != null) {
            FileOutputStream fos = null;
            try {
                fos = new FileOutputStream(new File(dir, "crash.txt"), false);
                fos.write(text.getBytes("UTF-8"));
            } catch (Throwable ignored) {
            } finally {
                if (fos != null) {
                    try { fos.close(); } catch (Throwable ignored) {}
                }
            }
        }

        // 2. 公共“下载”目录（保留最新 3 个）
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            writeToDownloads(text);
        }
    }

    private void writeToDownloads(String text) {
        ContentResolver resolver = getContentResolver();
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;

        // 核心清理逻辑：查出所有前缀文件，按时间排序，如果超过 2 个，就把最旧的删了
        try {
            String selection = MediaStore.MediaColumns.DISPLAY_NAME + " LIKE ?";
            String[] selectionArgs = new String[]{PREFIX + "%"};
            String sortOrder = MediaStore.MediaColumns.DATE_ADDED + " ASC"; // 按时间升序，最旧的排在前面

            Cursor cursor = resolver.query(collection, null, selection, selectionArgs, sortOrder);
            if (cursor != null) {
                int count = cursor.getCount();
                int idIndex = cursor.getColumnIndex(MediaStore.MediaColumns._ID);
                
                // 如果已经有 3 个或以上的文件，就要开始删了
                // 因为我们马上还要写一个新的进去，所以最多只能留 2 个旧的
                int deleteCount = count - 2;
                
                if (deleteCount > 0 && idIndex >= 0) {
                    for (int i = 0; i < deleteCount; i++) {
                        if (cursor.moveToNext()) {
                            long id = cursor.getLong(idIndex);
                            Uri itemUri = Uri.withAppendedPath(collection, String.valueOf(id));
                            resolver.delete(itemUri, null, null);
                        }
                    }
                }
                cursor.close();
            }
        } catch (Throwable ignored) {}

        // 3. 写入本次的新日志
        String name = PREFIX + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".txt";
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "text/plain");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);

        OutputStream os = null;
        try {
            Uri uri = resolver.insert(collection, values);
            if (uri == null) return;
            os = resolver.openOutputStream(uri);
            if (os == null) return;
            os.write(text.getBytes("UTF-8"));
        } catch (Throwable ignored) {
        } finally {
            if (os != null) {
                try { os.close(); } catch (Throwable ignored) {}
            }
        }
    }

    private String buildText(Thread thread, Throwable throwable) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println("time: " + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
        pw.println("thread: " + (thread == null ? "?" : thread.getName()));
        pw.println("device: " + Build.MANUFACTURER + " " + Build.MODEL
                + "  /  Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")");
        pw.println("app: " + Config.VERSION_NAME);
        pw.println();
        throwable.printStackTrace(pw);
        pw.flush();
        return sw.toString();
    }
}