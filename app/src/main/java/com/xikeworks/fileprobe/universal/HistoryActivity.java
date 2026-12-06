package com.xikeworks.fileprobe.universal;

import android.os.Bundle;
import android.widget.Toast;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

/** 扫描历史：读本地库，可查看、删单条、清空。 */
public class HistoryActivity extends AppCompatActivity {

    private HistoryDbHelper db;
    private HistoryAdapter adapter;
    private final List<HistoryItem> items = new ArrayList<>();
    private TextView tvEmpty;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_history);

        db = new HistoryDbHelper(this);
        tvEmpty = findViewById(R.id.tv_history_empty);

        findViewById(R.id.btn_history_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_history_clear).setOnClickListener(v -> confirmClear());

        RecyclerView rv = findViewById(R.id.rv_history);
        rv.setLayoutManager(new LinearLayoutManager(this));
        adapter = new HistoryAdapter(items, this::openItem);
        adapter.setOnItemLongClick(this::confirmDelete);
        rv.setAdapter(adapter);

        reload();
    }

    private void reload() {
        items.clear();
        try {
            java.util.List<HistoryItem> rows = db.getAll();
            if (rows != null) items.addAll(rows);
        } catch (Throwable e) {
            Toast.makeText(this, "读取历史记录失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()),
                    Toast.LENGTH_LONG).show();
        }
        adapter.notifyDataSetChanged();
        tvEmpty.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openItem(HistoryItem item) {
        if (item.rawJson == null || item.rawJson.trim().isEmpty()) {
            new InfoDialog(this, item.fileName == null ? "记录" : item.fileName,
                    "结果：" + (item.riskLabel == null ? "未知" : item.riskLabel)
                            + "\n状态：" + (item.status == null ? "未知" : item.status)
                            + "\n说明：" + (item.msg == null ? "无" : item.msg)
                            + "\nMD5：" + (item.md5 == null ? "无" : item.md5)).show();
            return;
        }
        android.content.Intent i = new android.content.Intent(this, ResultActivity.class);
        i.putExtra("rawJson", item.rawJson);
        i.putExtra("code", item.code);
        i.putExtra("msg", item.msg);
        i.putExtra("fileName", item.fileName);
        startActivity(i);
    }

    private void confirmDelete(HistoryItem item) {
        new ConfirmDialog(this)
                .setTitleText("删除这条记录")
                .setMessage("确定删除「" + item.fileName + "」的扫描记录？")
                .setPositive("删除", () -> {
                    db.deleteById(item.id);
                    reload();
                })
                .setNegative("取消", null)
                .show();
    }

    private void confirmClear() {
        if (items.isEmpty()) {
            tvEmpty.setVisibility(View.VISIBLE);
            return;
        }
        new ConfirmDialog(this)
                .setTitleText("清空历史")
                .setMessage("共 " + items.size() + " 条记录，清空后不可恢复。")
                .setPositive("全部清空", () -> {
                    db.clearAll();
                    reload();
                })
                .setNegative("取消", null)
                .show();
    }

    @Override
    protected void onDestroy() {
        try { db.close(); } catch (Exception ignored) {}
        super.onDestroy();
    }
}
