package com.xikeworks.fileprobe.universal.cloud;

import org.json.JSONObject;

import java.util.Iterator;

import okhttp3.Request;
import okhttp3.Response;

/**
 * VirusTotal API v3。
 * 查询：GET https://www.virustotal.com/api/v3/files/{hash}，鉴权头 x-apikey。
 * 上传：POST https://www.virustotal.com/api/v3/files（multipart，字段名 file），见 VirusTotalUploader。
 */
public class VirusTotalProvider implements CloudProvider {

    public static final String BASE = "https://www.virustotal.com/api/v3";

    @Override
    public String id() {
        return "virustotal";
    }

    @Override
    public String displayName() {
        return "VirusTotal";
    }

    @Override
    public String keyLabel() {
        return "API Key";
    }

    @Override
    public String keyHint() {
        return "virustotal.com 注册后在 API Key 页面获取（免费版每分钟 4 次、每天 500 次）";
    }

    @Override
    public String authStyle() {
        return "请求头 x-apikey";
    }

    @Override
    public String endpoint() {
        return BASE + "/files/{hash}";
    }

    @Override
    public String submitMode() {
        return "只传哈希（MD5/SHA1/SHA256），可选上传文件";
    }

    @Override
    public boolean supportsUpload() {
        return true;
    }

    @Override
    public boolean needsCustomConfig() {
        return false;
    }

    @Override
    public ProviderResult queryByHash(String hash, String key) {
        ProviderResult r = new ProviderResult();
        r.providerId = id();
        r.providerName = displayName();

        if (key == null || key.trim().isEmpty()) {
            r.status = ProviderResult.STATUS_NO_KEY;
            r.message = "未配置 VirusTotal 的 Key，已跳过该平台（设置 - 平台 Key 配置）";
            return r;
        }
        if (!VirusTotalUploader.isValidHash(hash)) {
            r.status = ProviderResult.STATUS_BAD_CONFIG;
            r.message = "哈希格式不正确，VirusTotal 只接受 32/40/64 位十六进制哈希";
            return r;
        }

        long start = System.currentTimeMillis();
        String url = BASE + "/files/" + hash;
        try {
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("x-apikey", key.trim())
                    .addHeader("accept", "application/json")
                    .get()
                    .build();

            try (Response response = CloudHttp.client().newCall(request).execute()) {
                int code = response.code();
                String body = CloudHttp.body(response);
                r.raw = CloudHttp.snippet(body, 1200);
                r.costMs = System.currentTimeMillis() - start;

                if (code == 200) {
                    parseReport(r, body);
                } else if (code == 404) {
                    r.status = ProviderResult.STATUS_NO_RECORD;
                    r.message = "VirusTotal 没有这个哈希的记录，该文件还没被提交过分析（HTTP 404，"
                            + (CloudHttp.errorDetail(body).isEmpty() ? "NotFoundError" : CloudHttp.errorDetail(body)) + "）";
                } else {
                    CloudHttp.classifyHttp(r, code, body);
                    if (body.contains("WrongCredentialsError")) {
                        r.message = "VirusTotal 的 API Key 无效（WrongCredentialsError），请到设置里重新填写";
                    } else if (body.contains("QuotaExceededError")) {
                        r.status = ProviderResult.STATUS_RATE_LIMIT;
                        r.message = "VirusTotal 配额已用尽（QuotaExceededError）：免费 Key 每分钟 4 次、每天 500 次，请稍后再试";
                    } else if (body.contains("ForbiddenError")) {
                        r.status = ProviderResult.STATUS_AUTH_FAIL;
                        r.message = "这个 VirusTotal Key 没有访问该接口的权限（ForbiddenError），请检查套餐";
                    }
                }
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(this, e, start);
        }
    }

    private void parseReport(ProviderResult r, String body) {
        try {
            JSONObject root = new JSONObject(body);
            JSONObject data = root.optJSONObject("data");
            if (data == null) {
                r.status = ProviderResult.STATUS_PARSE_ERROR;
                r.message = "VirusTotal 返回体里没有 data 字段";
                return;
            }
            JSONObject attrs = data.optJSONObject("attributes");
            if (attrs == null) {
                r.status = ProviderResult.STATUS_PARSE_ERROR;
                r.message = "VirusTotal 返回体里没有 data.attributes";
                return;
            }

            int malicious = 0, suspicious = 0, harmless = 0, undetected = 0, timeout = 0, other = 0;

            JSONObject stats = attrs.optJSONObject("last_analysis_stats");
            if (stats != null) {
                malicious = stats.optInt("malicious", 0);
                suspicious = stats.optInt("suspicious", 0);
                harmless = stats.optInt("harmless", 0);
                undetected = stats.optInt("undetected", 0);
                timeout = stats.optInt("timeout", 0) + stats.optInt("confirmed-timeout", 0);
                other = stats.optInt("failure", 0) + stats.optInt("type-unsupported", 0);
            }

            JSONObject results = attrs.optJSONObject("last_analysis_results");
            if (results != null) {
                Iterator<String> it = results.keys();
                int clean = 0;
                while (it.hasNext()) {
                    String key = it.next();
                    JSONObject e = results.optJSONObject(key);
                    if (e == null) continue;
                    String engine = e.optString("engine_name", key);
                    String category = e.optString("category", "");
                    String result = e.optString("result", "");
                    if ("malicious".equalsIgnoreCase(category)) {
                        r.engines.add(new EngineRow(engine, result.isEmpty() ? "Malicious" : result, EngineRow.KIND_DETECTED));
                    } else if ("suspicious".equalsIgnoreCase(category)) {
                        r.engines.add(new EngineRow(engine, result.isEmpty() ? "Suspicious" : result, EngineRow.KIND_SUSPICIOUS));
                    } else if ("timeout".equalsIgnoreCase(category) || "confirmed-timeout".equalsIgnoreCase(category)
                            || "failure".equalsIgnoreCase(category) || "type-unsupported".equalsIgnoreCase(category)) {
                        r.engines.add(new EngineRow(engine, category, EngineRow.KIND_UNKNOWN));
                    } else {
                        r.engines.add(new EngineRow(engine, "未检出", EngineRow.KIND_CLEAN));
                        clean++;
                    }
                }
                if (results.length() > 0) {
                    if (harmless + undetected == 0) {
                        harmless = clean;
                    }
                }
            }

            r.detected = malicious;
            r.suspicious = suspicious;
            r.timeout = timeout;
            r.total = malicious + suspicious + harmless + undetected + timeout + other;
            if (r.total == 0 && results != null) r.total = results.length();

            r.status = ProviderResult.STATUS_OK;
            r.message = "VirusTotal 检出 " + malicious + "/" + r.total
                    + (suspicious > 0 ? "，可疑 " + suspicious : "")
                    + (timeout > 0 ? "，超时 " + timeout : "");
        } catch (Exception e) {
            r.status = ProviderResult.STATUS_PARSE_ERROR;
            r.message = "VirusTotal 返回体解析失败：" + e.getClass().getSimpleName();
        }
    }

    @Override
    public ProviderResult testKey(String key) {
        ProviderResult r = new ProviderResult();
        r.providerId = id();
        r.providerName = displayName();
        if (key == null || key.trim().isEmpty()) {
            r.status = ProviderResult.STATUS_NO_KEY;
            r.message = "未配置 VirusTotal 的 Key";
            return r;
        }
        long start = System.currentTimeMillis();
        // 用一个不可能存在的哈希探测：Key 有效时返回 404 NotFoundError，Key 无效时返回 401
        String probe = BASE + "/files/0000000000000000000000000000000000000000000000000000000000000000";
        try {
            Request request = new Request.Builder()
                    .url(probe)
                    .addHeader("x-apikey", key.trim())
                    .addHeader("accept", "application/json")
                    .get()
                    .build();
            try (Response response = CloudHttp.client().newCall(request).execute()) {
                int code = response.code();
                String body = CloudHttp.body(response);
                r.httpCode = code;
                r.costMs = System.currentTimeMillis() - start;
                r.raw = CloudHttp.snippet(body, 200);
                if (code == 404 || code == 200) {
                    r.status = ProviderResult.STATUS_OK;
                    r.message = "VirusTotal Key 有效（连通正常，" + r.costMs + "ms）";
                } else {
                    CloudHttp.classifyHttp(r, code, body);
                    if (code == 401 || code == 403) {
                        r.message = "VirusTotal 的 API Key 无效或无权限（HTTP " + code + "）";
                    }
                }
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(this, e, start);
        }
    }
}
