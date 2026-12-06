package com.xikeworks.fileprobe.universal.cloud;

/**
 * 可插拔的云端查询平台。每个平台自己描述 Key 字段名、鉴权方式、请求地址与提交方式，
 * 上层（查询调度、设置页、结果页）只依赖这个接口，不知道任何平台细节。
 */
public interface CloudProvider {

    /** 稳定标识，用于保存 Key 与开关，不要随便改。 */
    String id();

    /** 展示名，例如 "VirusTotal"。 */
    String displayName();

    /** Key 在设置页里的字段名，例如 "API Key"、"apikey"。 */
    String keyLabel();

    /** 去哪里申请 Key，一句话说明。 */
    String keyHint();

    /** 鉴权方式，例如 "请求头 x-apikey"、"查询参数 apikey"。 */
    String authStyle();

    /** 请求地址（展示用）。 */
    String endpoint();

    /** 提交方式说明，例如 "只传哈希（MD5/SHA1/SHA256）"、"支持文件上传"。 */
    String submitMode();

    /** 是否支持直接上传文件到平台分析。目前只有 VirusTotal 实现。 */
    boolean supportsUpload();

    /** 是否支持按哈希查询。四家都实现，留成方法是为了界面能按能力生成。 */
    default boolean supportsHashQuery() {
        return true;
    }

    /** 是否支持提交网址做网页扫描。目前没有任何一家实现，界面据此不显示这个入口。 */
    default boolean supportsUrlScan() {
        return false;
    }

    /** 自定义接口需要额外配置（URL / 方法 / 头 / 参数模板）。 */
    boolean needsCustomConfig();

    /** 同步查询，不能在主线程调用。key 为空时由实现方返回 STATUS_NO_KEY，不发请求。 */
    ProviderResult queryByHash(String hash, String key);

    /** 同步测试 Key 连通性，不能在主线程调用。 */
    ProviderResult testKey(String key);
}
