package com.xikeworks.fileprobe.universal.cloud;

import org.json.JSONObject;

import java.util.Iterator;

import okhttp3.Request;
import okhttp3.Response;

/**
 * OPSWAT MetaDefender Cloud v4：GET https://api.metadefender.com/v4/hash/{hash}
 * 鉴权头 apikey，支持 MD5/SHA1/SHA256。
 * 返回 scan_results.scan_details 里每个引擎的 threat_found 与 scan_result_i。
 */
public class MetaDefenderProvider implements CloudProvider {

    public static final String BASE = "https://api.metadefender.com/v4/hash/";

    @Override
    public String id() {
        return "metadefender";
    }

    @Override
    public String displayName() {
        return "MetaDefender Cloud";
    }

    @Override
    public String keyLabel() {
        return "apikey";
    }

    @Override
    public String keyHint() {
        return "metadefender.com 注册后在 Account 页面查看 API Key（免费额度有限）";
    }

    @Override
    public String authStyle() {
        return "请求头 apikey";
    }

    @Override
    public String endpoint() {
        return BASE + "{hash}";
    }

    @Override
    public String submitMode() {
        return "只传哈希（MD5/SHA1/SHA256）";
    }

    @Override
    public boolean supportsUpload() {
        return false;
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
            r.message = "未配置 MetaDefender Cloud 的 Key，已跳过该平台（设置 - 平台 Key 配置）";
            return r;
        }
        if (!VirusTotalUploader.isValidHash(hash)) {
            r.status = ProviderResult.STATUS_BAD_CONFIG;
            r.message = "哈希格式不正确，MetaDefender 只接受 32/40/64 位十六进制哈希";
            return r;
        }

        long start = System.currentTimeMillis();
        try {
            Request request = new Request.Builder()
                    .url(BASE + hash)
                    .addHeader("apikey", key.trim())
                    .addHeader("accept", "application/json")
                    .get()
                    .build();
            try (Response response = CloudHttp.client().newCall(request).execute()) {
                int code = response.code();
                String body = CloudHttp.body(response);
                r.raw = CloudHttp.snippet(body, 1200);
                r.costMs = System.currentTimeMillis() - start;

                if (code == 200) {
                    parse(r, body);
                } else if (code == 404) {
                    r.status = ProviderResult.STATUS_NO_RECORD;
                    r.message = "MetaDefender Cloud 没有这个哈希的记录，该文件没在这里扫描过（HTTP 404"
                            + (CloudHttp.errorDetail(body).isEmpty() ? "" : "，" + CloudHttp.errorDetail(body)) + "）";
                } else {
                    CloudHttp.classifyHttp(r, code, body);
                    if (code == 403) {
                        r.message = "MetaDefender 拒绝了这次请求（HTTP 403）：Key 缺失、无效或当日额度已用完"
                                + (CloudHttp.errorDetail(body).isEmpty() ? "" : "（" + CloudHttp.errorDetail(body) + "）");
                    }
                }
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(this, e, start);
        }
    }

    private void parse(ProviderResult r, String body) {
        try {
            JSONObject root = new JSONObject(body);
            JSONObject scan = root.optJSONObject("scan_results");
            if (scan == null) {
                r.status = ProviderResult.STATUS_PARSE_ERROR;
                r.message = "MetaDefender 返回体里没有 scan_results";
                return;
            }
            int total = ThreatBookProvider.num(scan, "total_avs");
            int detected = ThreatBookProvider.num(scan, "total_detected_avs");
            int allResult = ThreatBookProvider.num(scan, "scan_all_result_i");

            JSONObject details = scan.optJSONObject("scan_details");
            int countedTotal = 0;
            int countedDetected = 0;
            if (details != null) {
                Iterator<String> it = details.keys();
                while (it.hasNext()) {
                    String name = it.next();
                    JSONObject e = details.optJSONObject(name);
                    if (e == null) continue;
                    countedTotal++;
                    int resultCode = ThreatBookProvider.num(e, "scan_result_i");
                    String threat = e.optString("threat_found", "");
                    if (resultCode > 0 || (threat != null && !threat.trim().isEmpty())) {
                        countedDetected++;
                        r.engines.add(new EngineRow(name, threat == null || threat.trim().isEmpty() ? "Malicious" : threat,
                                EngineRow.KIND_DETECTED));
                    } else if (resultCode == -1) {
                        r.engines.add(new EngineRow(name, "超时/未知", EngineRow.KIND_UNKNOWN));
                    } else {
                        r.engines.add(new EngineRow(name, "未检出", EngineRow.KIND_CLEAN));
                    }
                }
            }

            if (total == 0) total = countedTotal;
            if (detected == 0) detected = countedDetected;
            if (detected == 0 && allResult > 0) detected = 1;

            r.detected = detected;
            r.total = total;
            r.status = ProviderResult.STATUS_OK;
            String verdict = scan.optString("scan_all_result_a", "");
            r.message = "MetaDefender 检出 " + detected + "/" + total
                    + (verdict.isEmpty() ? "" : "（" + verdict + "）");
        } catch (Exception e) {
            r.status = ProviderResult.STATUS_PARSE_ERROR;
            r.message = "MetaDefender 返回体解析失败：" + e.getClass().getSimpleName();
        }
    }

    @Override
    public ProviderResult testKey(String key) {
        ProviderResult r = new ProviderResult();
        r.providerId = id();
        r.providerName = displayName();
        if (key == null || key.trim().isEmpty()) {
            r.status = ProviderResult.STATUS_NO_KEY;
            r.message = "未配置 MetaDefender Cloud 的 Key";
            return r;
        }
        long start = System.currentTimeMillis();
        // 空文件 MD5 是各平台都收录的公开样本，用它做探针不会产生扫描任务
        String probe = "44d88612fea8a8f36de82e1278abb02f";
        try {
            Request request = new Request.Builder()
                    .url(BASE + probe)
                    .addHeader("apikey", key.trim())
                    .addHeader("accept", "application/json")
                    .get()
                    .build();
            try (Response response = CloudHttp.client().newCall(request).execute()) {
                int code = response.code();
                String body = CloudHttp.body(response);
                r.httpCode = code;
                r.costMs = System.currentTimeMillis() - start;
                r.raw = CloudHttp.snippet(body, 200);
                if (code == 200 || code == 404) {
                    r.status = ProviderResult.STATUS_OK;
                    r.message = "MetaDefender Key 有效（连通正常，" + r.costMs + "ms）";
                } else {
                    CloudHttp.classifyHttp(r, code, body);
                    if (code == 401 || code == 403) {
                        r.message = "MetaDefender 的 apikey 无效或无权限（HTTP " + code + "）";
                    }
                }
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(this, e, start);
        }
    }
}
