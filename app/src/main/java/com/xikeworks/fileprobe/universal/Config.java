package com.xikeworks.fileprobe.universal;

/**
 * 通用版的全局常量。
 *
 * 这里刻意不放任何 API Key：通用版的 Key 全部由用户在「设置 - 平台 Key 配置」里自己填，
 * 按平台分别保存在本机 SharedPreferences（provider_config）里，不写进源码、不上传。
 * 缺 Key 时查询层会明确提示「未配置 XXX 的 Key」，不会把失败伪装成网络异常。
 */
public class Config {

    public static final String VERSION_NAME = "1.1.0";
    public static final int VERSION_CODE = 4;

    /** 通用版标识，用于界面与分享文案。 */
    public static final String EDITION = "通用版";
}
