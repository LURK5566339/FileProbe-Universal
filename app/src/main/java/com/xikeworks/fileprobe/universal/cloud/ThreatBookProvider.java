package com.xikeworks.fileprobe.universal.cloud;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Iterator;

import okhttp3.Request;
import okhttp3.Response;

/**
 * 微步在线 ThreatBook 云 API「文件反病毒引擎检测报告」
 * GET https://api.threatbook.cn/v3/file/report/multiengines
 * 鉴权走查询参数 apikey，样本用 resource 传 MD5/SHA1/SHA256。
 * 返回 data.multiengines：positives、total、total2、threat_level、scans{引擎: safe 或检出标签}。
 * 旧版返回的 summary/multiengines 结构也保留兜底，字段缺失时按 scans 自己数。
 */
public class ThreatBookProvider implements CloudProvider {

    public static final String BASE = "https://api.threatbook.cn/v3/file/report/multiengines";

    @Override
    public String id() {
        return "threatbook";
    }

    @Override
    public String displayName() {
        return "微步在线 ThreatBook";
    }

    @Override
    public String keyLabel() {
        return "apikey";
    }

    @Override
    public String keyHint() {
        return "x.threatbook.com 注册后在「个人中心 - API 管理」获取";
    }

    @Override
    public String authStyle() {
        return "查询参数 apikey";
    }

    @Override
    public String endpoint() {
        return BASE + "?apikey={key}&resource={hash}";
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
            r.message = "未配置 ThreatBook 的 Key，已跳过该平台（设置 - 平台 Key 配置）";
            return r;
        }
        if (!VirusTotalUploader.isValidHash(hash)) {
            r.status = ProviderResult.STATUS_BAD_CONFIG;
            r.message = "哈希格式不正确，ThreatBook 只接受 32/40/64 位十六进制哈希";
            return r;
        }

        long start = System.currentTimeMillis();
        try {
            String url = BASE + "?apikey=" + enc(key.trim()) + "&resource=" + enc(hash);
            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("accept", "application/json")
                    .get()
                    .build();

            try (Response response = CloudHttp.client().newCall(request).execute()) {
                int code = response.code();
                String body = CloudHttp.body(response);
                r.raw = CloudHttp.snippet(body, 1200);
                r.costMs = System.currentTimeMillis() - start;

                if (code != 200) {
                    CloudHttp.classifyHttp(r, code, body);
                    return r;
                }
                parse(r, body);
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(this, e, start);
        }
    }

    private void parse(ProviderResult r, String body) {
        try {
            JSONObject root = new JSONObject(body);
            int rcode = root.optInt("response_code", 0);
            String verbose = root.optString("verbose_msg", "");
            if (rcode != 0) {
                String low = verbose.toLowerCase();
                if (low.contains("apikey") || low.contains("api key") || rcode == -3 || rcode == 401) {
                    r.status = ProviderResult.STATUS_AUTH_FAIL;
                    r.message = "ThreatBook 的 apikey 无效或无权限（response_code " + rcode
                            + (verbose.isEmpty() ? "" : "：" + verbose) + "）";
                } else if (low.contains("余额") || low.contains("quota") || low.contains("频率")
                        || low.contains("限制") || low.contains("频繁")) {
                    r.status = ProviderResult.STATUS_RATE_LIMIT;
                    r.message = "ThreatBook 配额或频率受限（response_code " + rcode
                            + (verbose.isEmpty() ? "" : "：" + verbose) + "）";
                } else if (low.contains("not") || low.contains("不存在") || rcode == -1) {
                    r.status = ProviderResult.STATUS_NO_RECORD;
                    r.message = "ThreatBook 查不到这个哈希（response_code " + rcode
                            + (verbose.isEmpty() ? "" : "：" + verbose) + "）";
                } else {
                    r.status = ProviderResult.STATUS_HTTP_ERROR;
                    r.message = "ThreatBook 返回码异常：" + rcode
                            + (verbose.isEmpty() ? "" : "（" + verbose + "）");
                }
                return;
            }

            JSONObject data = root.optJSONObject("data");
            if (data == null) {
                r.status = ProviderResult.STATUS_PARSE_ERROR;
                r.message = "ThreatBook 返回体里没有 data 字段";
                return;
            }

            JSONObject multi = data.optJSONObject("multiengines");
            int positives = 0;
            int total = 0;
            int countedTotal = 0;
            int countedDetected = 0;

            if (multi != null) {
                positives = num(multi, "positives");
                total = num(multi, "total");
                if (total == 0) total = num(multi, "total2");

                JSONObject scans = multi.optJSONObject("scans");
                if (scans != null) {
                    Iterator<String> it = scans.keys();
                    while (it.hasNext()) {
                        String engine = it.next();
                        String result = scans.optString(engine, "");
                        countedTotal++;
                        boolean clean = result.isEmpty()
                                || "safe".equalsIgnoreCase(result)
                                || "clean".equalsIgnoreCase(result)
                                || "unknown".equalsIgnoreCase(result);
                        if (clean) {
                            r.engines.add(new EngineRow(engine, "未检出", EngineRow.KIND_CLEAN));
                        } else {
                            countedDetected++;
                            r.engines.add(new EngineRow(engine, result, EngineRow.KIND_DETECTED));
                        }
                    }
                }

                if (total == 0) total = countedTotal;
                if (positives == 0) positives = countedDetected;

                String level = multi.optString("threat_level", "");
                String family = multi.optString("malware_family", "");
                String type = multi.optString("malware_type", "");
                boolean white = multi.optBoolean("is_white", false);
                StringBuilder sb = new StringBuilder();
                sb.append("ThreatBook 检出 ").append(positives).append("/").append(total);
                if (!level.isEmpty()) sb.append("，判定 ").append(level);
                if (!type.isEmpty()) sb.append("，类型 ").append(type);
                if (!family.isEmpty()) sb.append("，家族 ").append(family);
                if (white) sb.append("，命中白名单");
                r.message = sb.toString();
            } else {
                // 兼容文件信誉报告（data.summary）结构
                JSONObject summary = data.optJSONObject("summary");
                if (summary != null) {
                    positives = num(summary, "positives");
                    total = num(summary, "total");
                }
                if (positives == 0) positives = num(data, "positives");
                if (total == 0) total = num(data, "total");
                r.message = "ThreatBook 检出 " + positives + "/" + total;
            }

            r.detected = positives;
            r.total = total;
            r.status = ProviderResult.STATUS_OK;
            if (r.engines.isEmpty() && total > 0) {
                r.message += "（未返回逐引擎明细）";
            }
        } catch (Exception e) {
            r.status = ProviderResult.STATUS_PARSE_ERROR;
            r.message = "ThreatBook 返回体解析失败：" + e.getClass().getSimpleName();
        }
    }

    /** 字段可能是数字、字符串数字或缺失，统一按宽松方式取值。 */
    static int num(JSONObject o, String key) {
        if (o == null) return 0;
        Object v = o.opt(key);
        if (v == null || v == JSONObject.NULL) return 0;
        if (v instanceof Number) return ((Number) v).intValue();
        String s = String.valueOf(v).trim();
        try {
            return Integer.parseInt(s);
        } catch (Exception ignored) {
            return 0;
        }
    }

    static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return s;
        }
    }

    @Override
    public ProviderResult testKey(String key) {
        ProviderResult r = new ProviderResult();
        r.providerId = id();
        r.providerName = displayName();
        if (key == null || key.trim().isEmpty()) {
            r.status = ProviderResult.STATUS_NO_KEY;
            r.message = "未配置 ThreatBook 的 Key";
            return r;
        }
        long start = System.currentTimeMillis();
        // 用一个固定哈希做探针，只看 response_code 是否表示鉴权通过
        String probe = "d41d8cd98f00b204e9800998ecf8427e";
        try {
            Request request = new Request.Builder()
                    .url(BASE + "?apikey=" + enc(key.trim()) + "&resource=" + probe)
                    .addHeader("accept", "application/json")
                    .get()
                    .build();
            try (Response response = CloudHttp.client().newCall(request).execute()) {
                int code = response.code();
                String body = CloudHttp.body(response);
                r.httpCode = code;
                r.costMs = System.currentTimeMillis() - start;
                r.raw = CloudHttp.snippet(body, 200);
                if (code != 200) {
                    CloudHttp.classifyHttp(r, code, body);
                    return r;
                }
                JSONObject root = new JSONObject(body);
                int rcode = root.optInt("response_code", 0);
                String verbose = root.optString("verbose_msg", "");
                if (rcode == 0) {
                    r.status = ProviderResult.STATUS_OK;
                    r.message = "ThreatBook Key 有效（连通正常，" + r.costMs + "ms）";
                } else {
                    parse(r, body);
                    r.message = "ThreatBook 已连通，但接口返回码 " + rcode
                            + (verbose.isEmpty() ? "" : "：" + verbose);
                }
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(this, e, start);
        }
    }
}
