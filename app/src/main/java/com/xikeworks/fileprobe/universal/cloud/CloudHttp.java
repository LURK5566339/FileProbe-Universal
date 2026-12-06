package com.xikeworks.fileprobe.universal.cloud;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Response;

/** 查询层共用的 HTTP 客户端与错误分类。 */
public class CloudHttp {

    private static OkHttpClient client;

    public static synchronized OkHttpClient client() {
        if (client == null) {
            client = new OkHttpClient.Builder()
                    .connectTimeout(10, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .writeTimeout(30, TimeUnit.SECONDS)
                    .callTimeout(45, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .build();
        }
        return client;
    }

    public static String snippet(String s, int max) {
        if (s == null) return "";
        String t = s.replace("\n", " ").replace("\r", " ").trim();
        return t.length() <= max ? t : t.substring(0, max) + "…";
    }

    /** 把网络层异常转成一条不含歧义的说明，不做“网络异常”这种一刀切。 */
    public static ProviderResult networkError(CloudProvider p, Exception e, long startMs) {
        ProviderResult r = new ProviderResult();
        r.providerId = p.id();
        r.providerName = p.displayName();
        r.status = ProviderResult.STATUS_NETWORK_ERROR;
        if (e instanceof SocketTimeoutException) {
            r.message = p.displayName() + " 请求超时（连接 10s / 读取 20s），请检查网络或平台可用性";
        } else {
            String m = e.getMessage();
            r.message = p.displayName() + " 请求失败：" + (m == null ? e.getClass().getSimpleName() : m);
        }
        r.raw = e.getClass().getSimpleName() + ": " + e.getMessage();
        r.costMs = System.currentTimeMillis() - startMs;
        return r;
    }

    /** 统一读响应体，异常时返回空串，避免 body 读取本身把错误类型盖掉。 */
    public static String body(Response response) {
        try {
            return response.body() == null ? "" : response.body().string();
        } catch (IOException e) {
            return "";
        }
    }

    /**
     * 按 HTTP 状态码给出确定的状态：401/403 归为 Key 问题，429 归为配额，
     * 404 交给调用方判断“未收录”。
     */
    /**
     * 从各家的错误体里取出官方错误码，便于按平台文档逐条解释：
     * VirusTotal 是 {"error":{"code":"NotFoundError","message":"..."}}，
     * MetaDefender 是 {"error":{"code":...,"messages":[...]}}，
     * 微步是 response_code + verbose_msg（由各 Provider 自己处理）。
     */
    public static String errorDetail(String body) {
        if (body == null || body.trim().isEmpty()) return "";
        try {
            org.json.JSONObject root = new org.json.JSONObject(body);
            org.json.JSONObject err = root.optJSONObject("error");
            if (err == null) return "";
            String code = err.optString("code", "");
            String message = err.optString("message", "");
            if (message.isEmpty()) {
                org.json.JSONArray arr = err.optJSONArray("messages");
                if (arr != null && arr.length() > 0) message = arr.optString(0, "");
            }
            StringBuilder sb = new StringBuilder();
            if (!code.isEmpty()) sb.append(code);
            if (!message.isEmpty()) {
                if (sb.length() > 0) sb.append("：");
                sb.append(message);
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    public static void classifyHttp(ProviderResult r, int code, String body) {
        r.httpCode = code;
        String detail = errorDetail(body);
        String snip = detail.isEmpty() ? snippet(body, 260) : detail;
        switch (code) {
            case 200:
            case 201:
                return;
            case 401:
            case 403:
                r.status = ProviderResult.STATUS_AUTH_FAIL;
                r.message = r.providerName + " 的 Key 无效或没有该接口权限（HTTP " + code + "）"
                        + (snip.isEmpty() ? "" : "：" + snip);
                break;
            case 429:
                r.status = ProviderResult.STATUS_RATE_LIMIT;
                r.message = r.providerName + " 触发频率或配额限制（HTTP 429），请稍后再试或检查套餐额度"
                        + (snip.isEmpty() ? "" : "：" + snip);
                break;
            case 404:
                r.status = ProviderResult.STATUS_NO_RECORD;
                r.message = r.providerName + " 没有收录这个哈希（HTTP 404"
                        + (snip.isEmpty() ? "" : "，" + snip) + "）";
                break;
            default:
                r.status = ProviderResult.STATUS_HTTP_ERROR;
                r.message = r.providerName + " 返回 HTTP " + code + (snip.isEmpty() ? "" : "：" + snip);
                break;
        }
    }
}
