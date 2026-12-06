package com.xikeworks.fileprobe.universal;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

public class AboutFragment extends Fragment {

    private static final String GUIDE =
            "1. 先配置 Key：到「设置 - 平台 Key 配置」，填写 VirusTotal、ThreatBook、MetaDefender "
            + "的 Key，或配置一个自定义接口。通用版不内置任何 Key，填了哪个就查哪个。\n\n"
            + "2. 选查询平台：到「设置 - 查询平台」选中一家。一次查询只查这一家，"
            + "聚合平台内部已经有几十款引擎，多家一起查只会把同一款引擎重复算几遍、白耗额度。\n\n"
            + "3. 文件检测：在「文件」页选择任意文件，本地算好 MD5/SHA256 后按选中平台查询；"
            + "只有该平台支持文件上传时，结果页才会出现上传入口。\n\n"
            + "4. 哈希查询：已知 MD5 / SHA1 / SHA256 时，在「哈希」页直接查询，不上传文件。\n\n"
            + "5. 应用检测：在「应用」页点选已安装应用，先做本地深度分析（权限、组件、签名），再按需查询云端结果；"
            + "VirusTotal 没收录时可在结果页主动上传文件分析（会消耗配额）。\n\n"
            + "6. 结果页：点卡片可复制文本，长按引擎名、结果或平台标题可单独复制原始返回。\n\n"
            + "7. 设置：可切换主题、震动、关闭云端查询或深度分析、清理缓存与历史、管理平台 Key。\n\n"
            + "提示：检测结果仅供参考，不能替代专业安全软件。";

    private static final String PRIVACY =
            "我们收集什么\n"
            + "· 不收集通讯录、短信、位置、设备标识符等个人信息。\n"
            + "· 只在你主动查询时向对应平台发送文件哈希；上传整个文件只发生在你主动点「上传到 VirusTotal」时。\n\n"
            + "数据如何使用\n"
            + "· 上传的文件仅用于本次检测，检测完成后不在本地缓存长期保留。\n"
            + "· 检测结果在本地数据库保存，供你在历史记录里回看，可随时在设置里清空。\n\n"
            + "你的控制权\n"
            + "· 设置里可随时关闭「上传云端查询」，关闭后只在本地计算哈希。\n"
            + "· 平台 Key 只保存在本机，可随时在「平台 Key 配置」里清除。\n"
            + "· 「清理缓存与历史」会删除全部本地缓存与检测历史，删除后不可恢复。\n\n"
            + "权限说明\n"
            + "· 读取文件/存储：用于选择并计算待检测文件的哈希。\n"
            + "· 网络：用于上传文件与查询检测结果。\n\n"
            + "以上说明随版本更新，最新内容以当前版本应用内展示为准。";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_about, container, false);

        v.findViewById(R.id.btn_website).setOnClickListener(view -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://fileprobe.pages.dev/")));
            } catch (Exception e) {
                Toast.makeText(getContext(), "无法打开链接", Toast.LENGTH_SHORT).show();
            }
        });

        v.findViewById(R.id.btn_douyin).setOnClickListener(view ->
                Toast.makeText(getContext(), "抖音号：XZK.777669", Toast.LENGTH_LONG).show());

        // 版本号跟随构建，不再写死在布局里
        TextView tvVersion = v.findViewById(R.id.tv_version);
        tvVersion.setText("版本 " + Config.VERSION_NAME);

        v.findViewById(R.id.btn_check_update).setOnClickListener(view ->
                UpdateManager.check(getContext(), info -> {
                    if (!UpdateManager.isConfigured()) {
                        Toast.makeText(getContext(), "更新通道还没接通，当前就是最新的 " + Config.VERSION_NAME, Toast.LENGTH_SHORT).show();
                    } else if (info == null) {
                        Toast.makeText(getContext(), "没能取到更新清单，稍后再试", Toast.LENGTH_SHORT).show();
                    } else if (!info.hasUpdate) {
                        Toast.makeText(getContext(), "已是最新版本", Toast.LENGTH_SHORT).show();
                    } else {
                        new UpdateDialog(getContext(), info).show();
                    }
                }));

        v.findViewById(R.id.btn_guide).setOnClickListener(view ->
                new InfoDialog(getContext(), "使用说明", GUIDE).show());

        v.findViewById(R.id.btn_privacy).setOnClickListener(view ->
                new InfoDialog(getContext(), "隐私政策", PRIVACY).show());

        return v;
    }
}