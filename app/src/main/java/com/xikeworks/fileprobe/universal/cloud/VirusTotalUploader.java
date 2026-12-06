package com.xikeworks.fileprobe.universal.cloud;

import org.json.JSONObject;

import java.io.File;
import java.util.Iterator;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * VirusTotal 的文件上传与「分析任务」轮询。
 * 上传会消耗平台配额，所以只由用户在结果页显式点「上传」时调用，任何自动流程都不会上传。
 */
public class VirusTotalUploader {

    public static boolean isValidHash(String h) {
        if (h == null) return false;
        String t = h.trim().toLowerCase();
        return (t.length() == 32 || t.length() == 40 || t.length() == 64) && t.matches("[a-f0-9]+");
    }

    public static class UploadResult {
        public boolean ok;
        public String analysisId = "";
        public int httpCode;
        public String message = "";
        public String raw = "";
    }

    /** 上传本地文件到 VirusTotal 分析，返回分析任务 ID。 */
    public static UploadResult upload(File file, String key) {
        UploadResult u = new UploadResult();
        if (key == null || key.trim().isEmpty()) {
            u.message = "未配置 VirusTotal 的 Key，无法上传";
            return u;
        }
        if (file == null || !file.exists()) {
            u.message = "本地文件不存在，无法上传";
            return u;
        }
        try {
            String uploadUrl = VirusTotalProvider.BASE + "/files";
            if (file.length() > 32L * 1024 * 1024) {
                Request urlReq = new Request.Builder()
                        .url(VirusTotalProvider.BASE + "/files/upload_url")
                        .addHeader("x-apikey", key.trim())
                        .addHeader("accept", "application/json")
                        .get()
                        .build();
                try (Response urlResp = CloudHttp.client().newCall(urlReq).execute()) {
                    String urlBody = CloudHttp.body(urlResp);
                    if (urlResp.code() != 200) {
                        u.httpCode = urlResp.code();
                        u.message = urlResp.code() == 401 || urlResp.code() == 403
                                ? "VirusTotal 的 Key 无效或没有大文件上传权限（HTTP " + urlResp.code() + "）"
                                : "获取大文件上传地址失败：HTTP " + urlResp.code();
                        return u;
                    }
                    JSONObject urlRoot = new JSONObject(urlBody);
                    String big = urlRoot.optString("data", "");
                    if (big.isEmpty()) {
                        u.message = "VirusTotal 没有返回大文件上传地址";
                        return u;
                    }
                    uploadUrl = big;
                }
            }
            RequestBody fileBody = RequestBody.create(file, MediaType.parse("application/octet-stream"));
            MultipartBody body = new MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("file", file.getName(), fileBody)
                    .build();

            Request request = new Request.Builder()
                    .url(uploadUrl)
                    .addHeader("x-apikey", key.trim())
                    .addHeader("accept", "application/json")
                    .post(body)
                    .build();

            try (Response response = CloudHttp.client().newCall(request).execute()) {
                u.httpCode = response.code();
                String text = CloudHttp.body(response);
                u.raw = CloudHttp.snippet(text, 600);
                if (response.code() == 200) {
                    JSONObject root = new JSONObject(text);
                    JSONObject data = root.optJSONObject("data");
                    if (data != null) u.analysisId = data.optString("id", "");
                    u.ok = !u.analysisId.isEmpty();
                    u.message = u.ok ? "已提交 VirusTotal 分析，任务 ID：" + u.analysisId
                            : "VirusTotal 已接收但没返回任务 ID";
                } else if (response.code() == 401 || response.code() == 403) {
                    u.message = "VirusTotal 的 Key 无效或无上传权限（HTTP " + response.code() + "）";
                } else if (response.code() == 429) {
                    u.message = "VirusTotal 配额已用完（HTTP 429），请稍后再试";
                } else if (response.code() == 413) {
                    u.message = "文件超过 VirusTotal 允许的大小（免费接口 32MB）";
                } else {
                    u.message = "上传失败：HTTP " + response.code() + (u.raw.isEmpty() ? "" : " - " + u.raw);
                }
                return u;
            }
        } catch (Exception e) {
            u.message = "上传请求失败：" + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            return u;
        }
    }

    /** 查询分析任务进度；status 为 completed 时返回带引擎明细的报告。 */
    public static ProviderResult pollAnalysis(String analysisId, String key) {
        ProviderResult r = new ProviderResult();
        VirusTotalProvider p = new VirusTotalProvider();
        r.providerId = p.id();
        r.providerName = p.displayName();
        try {
            Request request = new Request.Builder()
                    .url(VirusTotalProvider.BASE + "/analyses/" + analysisId)
                    .addHeader("x-apikey", key.trim())
                    .addHeader("accept", "application/json")
                    .get()
                    .build();
            try (Response response = CloudHttp.client().newCall(request).execute()) {
                int code = response.code();
                String body = CloudHttp.body(response);
                r.httpCode = code;
                r.raw = CloudHttp.snippet(body, 1200);
                if (code != 200) {
                    CloudHttp.classifyHttp(r, code, body);
                    return r;
                }
                JSONObject root = new JSONObject(body);
                JSONObject attrs = root.optJSONObject("data") == null
                        ? null : root.optJSONObject("data").optJSONObject("attributes");
                if (attrs == null) {
                    r.status = ProviderResult.STATUS_PARSE_ERROR;
                    r.message = "VirusTotal 分析结果里缺少 attributes";
                    return r;
                }
                String state = attrs.optString("status", "");
                if (!"completed".equalsIgnoreCase(state)) {
                    r.status = ProviderResult.STATUS_ANALYZING;
                    r.message = "VirusTotal 正在分析（状态：" + state + "），稍后重新查询即可看到结果";
                    return r;
                }
                fillFromAttributes(r, attrs);
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(p, e, System.currentTimeMillis());
        }
    }

    private static void fillFromAttributes(ProviderResult r, JSONObject attrs) {
        int malicious = 0, suspicious = 0, harmless = 0, undetected = 0, timeout = 0, other = 0;
        JSONObject stats = attrs.optJSONObject("stats");
        if (stats == null) stats = attrs.optJSONObject("last_analysis_stats");
        if (stats != null) {
            malicious = stats.optInt("malicious", 0);
            suspicious = stats.optInt("suspicious", 0);
            harmless = stats.optInt("harmless", 0);
            undetected = stats.optInt("undetected", 0);
            timeout = stats.optInt("timeout", 0) + stats.optInt("confirmed-timeout", 0);
            other = stats.optInt("failure", 0) + stats.optInt("type-unsupported", 0);
        }
        JSONObject results = attrs.optJSONObject("results");
        if (results == null) results = attrs.optJSONObject("last_analysis_results");
        if (results != null) {
            Iterator<String> it = results.keys();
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
                }
            }
        }
        r.detected = malicious;
        r.suspicious = suspicious;
        r.timeout = timeout;
        r.total = malicious + suspicious + harmless + undetected + timeout + other;
        if (r.total == 0 && results != null) r.total = results.length();
        r.status = ProviderResult.STATUS_OK;
        r.message = "VirusTotal 检出 " + malicious + "/" + r.total;
    }
}
