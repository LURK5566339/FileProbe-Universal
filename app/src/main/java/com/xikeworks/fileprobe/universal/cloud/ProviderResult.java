package com.xikeworks.fileprobe.universal.cloud;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * 归一化后的单平台查询结果。不同平台的原始 JSON 差异只在这个类里被抹平，
 * 结果页、历史记录、导出都只认这个结构。
 */
public class ProviderResult {

    // 有结果
    public static final int STATUS_OK = 0;
    // 平台正在分析，稍后再查
    public static final int STATUS_ANALYZING = 1;
    // 未配置 Key：不发请求，直接给可读提示
    public static final int STATUS_NO_KEY = 2;
    // 平台没有这个样本的记录
    public static final int STATUS_NO_RECORD = 3;
    // Key 无效 / 无权限
    public static final int STATUS_AUTH_FAIL = 4;
    // 超出配额或频率限制
    public static final int STATUS_RATE_LIMIT = 5;
    // HTTP 状态码异常
    public static final int STATUS_HTTP_ERROR = 6;
    // 返回体解析失败
    public static final int STATUS_PARSE_ERROR = 7;
    // 网络层失败（超时、DNS、TLS 等）
    public static final int STATUS_NETWORK_ERROR = 8;
    // 平台被用户关闭
    public static final int STATUS_DISABLED = 9;
    // 该平台不支持这种提交方式
    public static final int STATUS_UNSUPPORTED = 10;
    // 配置不完整（自定义接口缺 URL 等）
    public static final int STATUS_BAD_CONFIG = 11;

    public String providerId = "";
    public String providerName = "";
    public int status = STATUS_OK;
    public int detected;
    public int suspicious;
    public int total;
    public int timeout;
    public String message = "";
    public String raw = "";
    public int httpCode;
    public long costMs;
    public final List<EngineRow> engines = new ArrayList<>();

    public boolean hasReport() {
        return status == STATUS_OK || status == STATUS_ANALYZING;
    }

    /** 该平台是否算“干净”：有报告且没有任何检出/可疑。 */
    public boolean isClean() {
        return status == STATUS_OK && detected <= 0 && suspicious <= 0;
    }

    public static String statusLabel(int status) {
        switch (status) {
            case STATUS_OK: return "已查询";
            case STATUS_ANALYZING: return "分析中";
            case STATUS_NO_KEY: return "未配置 Key";
            case STATUS_NO_RECORD: return "未收录";
            case STATUS_AUTH_FAIL: return "Key 无效";
            case STATUS_RATE_LIMIT: return "配额受限";
            case STATUS_HTTP_ERROR: return "HTTP 异常";
            case STATUS_PARSE_ERROR: return "解析失败";
            case STATUS_NETWORK_ERROR: return "网络失败";
            case STATUS_DISABLED: return "已关闭";
            case STATUS_UNSUPPORTED: return "不支持";
            case STATUS_BAD_CONFIG: return "配置不完整";
            default: return "未知状态";
        }
    }

    /** 结果页/导出用的一行摘要，例如 "3/72 检出"。 */
    public String summaryText() {
        if (status == STATUS_OK) {
            return detected + "/" + total + " 检出";
        }
        return statusLabel(status);
    }

    public JSONObject toJson() {
        JSONObject o = new JSONObject();
        try {
            o.put("id", providerId);
            o.put("name", providerName);
            o.put("status", status);
            o.put("detected", detected);
            o.put("suspicious", suspicious);
            o.put("total", total);
            o.put("timeout", timeout);
            o.put("message", message == null ? "" : message);
            o.put("raw", raw == null ? "" : raw);
            o.put("http", httpCode);
            o.put("cost", costMs);
            JSONArray arr = new JSONArray();
            for (EngineRow e : engines) arr.put(e.toJson());
            o.put("engines", arr);
        } catch (Exception ignored) {
        }
        return o;
    }

    public static ProviderResult fromJson(JSONObject o) {
        ProviderResult r = new ProviderResult();
        r.providerId = o.optString("id", "");
        r.providerName = o.optString("name", "");
        r.status = o.optInt("status", STATUS_OK);
        r.detected = o.optInt("detected", 0);
        r.suspicious = o.optInt("suspicious", 0);
        r.total = o.optInt("total", 0);
        r.timeout = o.optInt("timeout", 0);
        r.message = o.optString("message", "");
        r.raw = o.optString("raw", "");
        r.httpCode = o.optInt("http", 0);
        r.costMs = o.optLong("cost", 0);
        JSONArray arr = o.optJSONArray("engines");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject e = arr.optJSONObject(i);
                if (e != null) r.engines.add(EngineRow.fromJson(e));
            }
        }
        return r;
    }

    /** 整个多平台结果集的 JSON，历史记录与结果页都按这个格式存取。 */
    public static String pack(String hash, String fileName, List<ProviderResult> results) {
        JSONObject root = new JSONObject();
        try {
            root.put("format", "universal-v1");
            root.put("hash", hash == null ? "" : hash);
            root.put("fileName", fileName == null ? "" : fileName);
            root.put("time", System.currentTimeMillis());
            JSONArray arr = new JSONArray();
            for (ProviderResult r : results) arr.put(r.toJson());
            root.put("platforms", arr);
        } catch (Exception ignored) {
        }
        return root.toString();
    }

    public static List<ProviderResult> unpack(String json) {
        List<ProviderResult> out = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return out;
        try {
            JSONObject root = new JSONObject(json);
            JSONArray arr = root.optJSONArray("platforms");
            if (arr == null) return out;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) out.add(fromJson(o));
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public static boolean isUniversalPack(String json) {
        if (json == null) return false;
        String t = json.trim();
        return t.startsWith("{") && t.contains("\"universal-v1\"");
    }
}
