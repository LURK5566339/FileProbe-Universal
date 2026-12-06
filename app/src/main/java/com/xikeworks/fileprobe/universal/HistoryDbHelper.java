package com.xikeworks.fileprobe.universal;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class HistoryDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "fileprobe_history.db";
    // 比历史版本高一级：旧库走增量升级不丢记录；装过更高版本的库走 onDowngrade 重建，不会抛 Can't downgrade
    private static final int DB_VERSION = 4;
    private static final String TABLE_NAME = "history";

    public HistoryDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public synchronized void onCreate(SQLiteDatabase db) {
        db.execSQL(buildCreateSql());
    }

    private String buildCreateSql() {
        return "CREATE TABLE IF NOT EXISTS " + TABLE_NAME + " ("
                + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                + "fileName TEXT, "
                + "riskLabel TEXT, "
                + "timestamp INTEGER, "
                + "rawJson TEXT, "
                + "code TEXT, "
                + "msg TEXT, "
                + "taskId TEXT, "
                + "md5 TEXT, "
                + "status TEXT)";
    }

    @Override
    public synchronized void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 先按老表结构保底，再逐列补齐，尽量不动用户历史记录
        db.execSQL(buildCreateSql());
        addColumnIfMissing(db, "taskId", "TEXT");
        addColumnIfMissing(db, "md5", "TEXT");
        addColumnIfMissing(db, "status", "TEXT");
        addColumnIfMissing(db, "riskLabel", "TEXT");
        addColumnIfMissing(db, "rawJson", "TEXT");
        addColumnIfMissing(db, "code", "TEXT");
        addColumnIfMissing(db, "msg", "TEXT");
        addColumnIfMissing(db, "timestamp", "INTEGER");
        addColumnIfMissing(db, "fileName", "TEXT");
    }

    @Override
    public synchronized void onDowngrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // 装过更新版本的 APK 后再装回旧版本时，系统会直接抛 SQLiteException 闪退，这里改成重建
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_NAME);
        onCreate(db);
    }

    private void addColumnIfMissing(SQLiteDatabase db, String column, String type) {
        Cursor cursor = null;
        boolean exists = false;
        try {
            cursor = db.rawQuery("PRAGMA table_info(" + TABLE_NAME + ")", null);
            int nameIndex = cursor.getColumnIndex("name");
            while (cursor.moveToNext()) {
                if (nameIndex >= 0 && column.equalsIgnoreCase(cursor.getString(nameIndex))) {
                    exists = true;
                    break;
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
        }
        if (exists) return;
        try {
            db.execSQL("ALTER TABLE " + TABLE_NAME + " ADD COLUMN " + column + " " + type);
        } catch (Exception ignored) {
        }
    }

    public synchronized void insert(String fileName, String riskLabel, long timestamp, String rawJson, String code, String msg) {
        insert(fileName, riskLabel, timestamp, rawJson, code, msg, null, null, "completed");
    }

    public synchronized void insert(String fileName, String riskLabel, long timestamp, String rawJson, String code, String msg, String taskId, String md5, String status) {
        SQLiteDatabase db = null;
        try {
            db = getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put("fileName", fileName);
            values.put("riskLabel", riskLabel);
            values.put("timestamp", timestamp);
            values.put("rawJson", rawJson);
            values.put("code", code);
            values.put("msg", msg);
            values.put("taskId", taskId);
            values.put("md5", md5);
            values.put("status", status);
            db.insert(TABLE_NAME, null, values);
        } catch (Exception ignored) {
        } finally {
            if (db != null) {
                try { db.close(); } catch (Exception ignored) {}
            }
        }
    }

    public synchronized void updateStatus(String taskId, String rawJson, String code, String msg, String riskLabel) {
        SQLiteDatabase db = null;
        try {
            db = getWritableDatabase();
            ContentValues values = new ContentValues();
            values.put("rawJson", rawJson);
            values.put("code", code);
            values.put("msg", msg);
            values.put("riskLabel", riskLabel);
            values.put("status", "completed");
            db.update(TABLE_NAME, values, "taskId = ?", new String[]{taskId});
        } catch (Exception ignored) {
        } finally {
            if (db != null) {
                try { db.close(); } catch (Exception ignored) {}
            }
        }
    }

    public synchronized List<HistoryItem> getAll() {
        List<HistoryItem> list = new ArrayList<>();
        SQLiteDatabase db = null;
        Cursor cursor = null;
        try {
            db = getReadableDatabase();
            cursor = db.query(TABLE_NAME, null, null, null, null, null, "timestamp DESC");
            if (cursor != null && cursor.moveToFirst()) {
                do {
                    HistoryItem item = new HistoryItem();
                    item.id = cursor.getLong(cursor.getColumnIndexOrThrow("id"));
                    item.fileName = cursor.getString(cursor.getColumnIndexOrThrow("fileName"));
                    item.riskLabel = cursor.getString(cursor.getColumnIndexOrThrow("riskLabel"));
                    item.timestamp = cursor.getLong(cursor.getColumnIndexOrThrow("timestamp"));
                    item.rawJson = cursor.getString(cursor.getColumnIndexOrThrow("rawJson"));
                    item.code = cursor.getString(cursor.getColumnIndexOrThrow("code"));
                    item.msg = cursor.getString(cursor.getColumnIndexOrThrow("msg"));
                    item.taskId = cursor.getString(cursor.getColumnIndexOrThrow("taskId"));
                    item.md5 = cursor.getString(cursor.getColumnIndexOrThrow("md5"));
                    item.status = cursor.getString(cursor.getColumnIndexOrThrow("status"));
                    list.add(item);
                } while (cursor.moveToNext());
            }
        } catch (Exception ignored) {
            // 数据库异常不再把整个首页拖崩，返回已读到的部分
        } finally {
            if (cursor != null) {
                try { cursor.close(); } catch (Exception ignored) {}
            }
            if (db != null) {
                try { db.close(); } catch (Exception ignored) {}
            }
        }
        return list;
    }

    public synchronized void deleteById(long id) {
        SQLiteDatabase db = null;
        try {
            db = getWritableDatabase();
            db.delete(TABLE_NAME, "id = ?", new String[]{String.valueOf(id)});
        } catch (Exception ignored) {
        } finally {
            if (db != null) {
                try { db.close(); } catch (Exception ignored) {}
            }
        }
    }

    public synchronized void clearAll() {
        SQLiteDatabase db = null;
        try {
            db = getWritableDatabase();
            db.delete(TABLE_NAME, null, null);
        } catch (Exception ignored) {
        } finally {
            if (db != null) {
                try { db.close(); } catch (Exception ignored) {}
            }
        }
    }
}
