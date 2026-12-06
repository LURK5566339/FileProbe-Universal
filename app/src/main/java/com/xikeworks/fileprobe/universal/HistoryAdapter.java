package com.xikeworks.fileprobe.universal;

import android.graphics.Color;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.VH> {

    public interface OnItemClick {
        void onClick(HistoryItem item);
    }

    public interface OnItemLongClick {
        void onLongClick(HistoryItem item);
    }

    private final List<HistoryItem> data;
    private final OnItemClick click;
    private OnItemLongClick longClick;

    public HistoryAdapter(List<HistoryItem> data, OnItemClick click) {
        // 传 null 时给空列表，避免 RecyclerView 布局阶段 getItemCount() 空指针
        this.data = (data == null) ? new ArrayList<HistoryItem>() : data;
        this.click = click;
    }

    public void setOnItemLongClick(OnItemLongClick l) {
        this.longClick = l;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_history, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        HistoryItem item = data.get(position);
        holder.tvName.setText(item.fileName);

        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(item.timestamp);
        String timeStr = DateFormat.format("MM-dd HH:mm", cal).toString();
        holder.tvTime.setText(timeStr);

        android.content.Context ctx = holder.itemView.getContext();
        holder.tvRisk.setText(item.riskLabel);
        if ("安全".equals(item.riskLabel)) {
            holder.tvRisk.setTextColor(ctx.getColor(R.color.success));
            holder.tvRisk.setBackgroundColor(ctx.getColor(R.color.chip_ok_bg));
        } else if ("危险".equals(item.riskLabel)) {
            holder.tvRisk.setTextColor(ctx.getColor(R.color.danger));
            holder.tvRisk.setBackgroundColor(ctx.getColor(R.color.chip_danger_bg));
        } else if ("扫描中".equals(item.riskLabel)) {
            holder.tvRisk.setTextColor(ctx.getColor(R.color.accent));
            holder.tvRisk.setBackgroundColor(ctx.getColor(R.color.chip_info_bg));
        } else {
            holder.tvRisk.setTextColor(ctx.getColor(R.color.warning));
            holder.tvRisk.setBackgroundColor(ctx.getColor(R.color.chip_warn_bg));
        }

        holder.itemView.setOnClickListener(v -> {
            if (click != null) click.onClick(item);
        });
        holder.itemView.setOnLongClickListener(v -> {
            if (longClick != null) {
                longClick.onLongClick(item);
                return true;
            }
            return false;
        });
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvName, tvTime, tvRisk;

        VH(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tv_history_name);
            tvTime = itemView.findViewById(R.id.tv_history_time);
            tvRisk = itemView.findViewById(R.id.tv_history_risk);
        }
    }
}
