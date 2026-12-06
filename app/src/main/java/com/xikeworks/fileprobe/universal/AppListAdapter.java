package com.xikeworks.fileprobe.universal;

import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class AppListAdapter extends RecyclerView.Adapter<AppListAdapter.VH> {

    public interface OnItemClick {
        void onClick(AppInfoItem item);
    }

    public static final int FILTER_ALL = 0;
    public static final int FILTER_USER = 1;
    public static final int FILTER_SYSTEM = 2;

    private final List<AppInfoItem> allData = new ArrayList<>();
    private final List<AppInfoItem> data = new ArrayList<>();
    private final OnItemClick click;
    private final PackageManager pm;
    
    private int filterMode = FILTER_ALL;
    private String keyword = "";

    public AppListAdapter(PackageManager pm, OnItemClick click) {
        this.pm = pm;
        this.click = click;
    }

    public void setData(List<AppInfoItem> list) {
        allData.clear();
        if (list != null) {
            allData.addAll(list);
        }
        applyFilter();
    }

    public void setFilter(int mode) {
        this.filterMode = mode;
        applyFilter();
    }

    public int getFilter() {
        return filterMode;
    }

    public void setKeyword(String k) {
        this.keyword = k == null ? "" : k.toLowerCase().trim();
        applyFilter();
    }

    private void applyFilter() {
        data.clear();
        for (AppInfoItem item : allData) {
            if (filterMode == FILTER_SYSTEM && !item.isSystem) continue;
            if (filterMode == FILTER_USER && item.isSystem) continue;

            if (!keyword.isEmpty()) {
                boolean matchName = item.label != null && item.label.toLowerCase().contains(keyword);
                boolean matchPkg = item.packageName != null && item.packageName.toLowerCase().contains(keyword);
                if (!matchName && !matchPkg) continue;
            }

            data.add(item);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_app, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        AppInfoItem item = data.get(position);
        holder.tvLabel.setText(item.label);
        holder.tvPackage.setText(item.packageName);
        holder.tvPath.setText(item.apkPath);

        try {
            Drawable icon = pm.getApplicationIcon(item.packageName);
            holder.ivIcon.setImageDrawable(icon);
        } catch (Exception e) {
            holder.ivIcon.setImageResource(R.mipmap.ic_launcher);
        }

        holder.itemView.setOnClickListener(v -> {
            if (click != null) click.onClick(item);
        });
    }

    @Override
    public int getItemCount() {
        return data.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        ImageView ivIcon;
        TextView tvLabel, tvPackage, tvPath;

        VH(@NonNull View itemView) {
            super(itemView);
            ivIcon = itemView.findViewById(R.id.iv_icon);
            tvLabel = itemView.findViewById(R.id.tv_label);
            tvPackage = itemView.findViewById(R.id.tv_package);
            tvPath = itemView.findViewById(R.id.tv_path);
        }
    }
}