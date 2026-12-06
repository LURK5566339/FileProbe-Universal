package com.xikeworks.fileprobe.universal.cloud;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;

import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * 自定义接口：用户自己填 URL、方法、请求头、参数模板，用来接任意一个能按哈希查询的平台。
 *
 * 模板占位符：{hash} 替换成哈希，{key} 替换成设置的 Key。
 * 解析尽量宽松：先找常见的检出数/总数键名，再找引擎列表；都不认识就把原始 JSON 原样展示，
 * 不会把「看不懂的返回」说成「没有检出」。
 */
public class CustomProvider implements CloudProvider {

    private final Context context;

    public CustomProvider(Context context) {
        this.context = context.getApplicationContext();
    }

    @Override
    public String id() {
        return "custom";
    }

    @Override
    public String displayName() {
        return "自定义接口";
    }

    @Override
    public String keyLabel() {
        return "Key（可留空）";
    }

    @Override
    public String keyHint() {
        return "在设置里填写 URL 模板（含 {hash}）、方法、请求头与参数模板";
    }

    @Override
    public String authStyle() {
        return "由你自定义，Key 放在 {key} 的位置";
    }

    @Override
    public String endpoint() {
        String url = ProviderStore.getCustom(context, ProviderStore.CUSTOM_URL, "");
        return url.isEmpty() ? "未配置" : url;
    }

    @Override
    public String submitMode() {
        return "自定义（只传哈希，可带参数模板）";
    }

    @Override
    public boolean supportsUpload() {
        return false;
    }

    @Override
    public boolean needsCustomConfig() {
        return true;
    }

    public boolean isConfigured() {
        return !ProviderStore.getCustom(context, ProviderStore.CUSTOM_URL, "").trim().isEmpty();
    }

    @Override
    public ProviderResult queryByHash(String hash, String key) {
        ProviderResult r = new ProviderResult();
        r.providerId = id();
        r.providerName = displayName();

        String urlTemplate = ProviderStore.getCustom(context, ProviderStore.CUSTOM_URL, "").trim();
        if (urlTemplate.isEmpty()) {
            r.status = ProviderResult.STATUS_BAD_CONFIG;
            r.message = "自定义接口还没填 URL 模板，已跳过（设置 - 平台 Key 配置 - 自定义接口）";
            return r;
        }
        String method = ProviderStore.getCustom(context, ProviderStore.CUSTOM_METHOD, "GET").trim().toUpperCase();
        String headers = ProviderStore.getCustom(context, ProviderStore.CUSTOM_HEADERS, "");
        String bodyTemplate = ProviderStore.getCustom(context, ProviderStore.CUSTOM_BODY, "");

        String url = urlTemplate.replace("{hash}", hash).replace("{key}", key == null ? "" : key);
        long start = System.currentTimeMillis();
        try {
            Request.Builder rb = new Request.Builder().url(url).addHeader("accept", "application/json");
            String[] lines = headers.split("\n");
            for (String line : lines) {
                int idx = line.indexOf(':');
                if (idx <= 0) continue;
                String name = line.substring(0, idx).trim();
                String value = line.substring(idx + 1).trim()
                        .replace("{hash}", hash).replace("{key}", key == null ? "" : key);
                if (!name.isEmpty()) rb.addHeader(name, value);
            }

            if ("POST".equals(method) || "PUT".equals(method)) {
                String payload = bodyTemplate.replace("{hash}", hash).replace("{key}", key == null ? "" : key);
                String contentType = "application/json";
                for (String line : lines) {
                    int idx = line.indexOf(':');
                    if (idx > 0 && line.substring(0, idx).trim().equalsIgnoreCase("content-type")) {
                        contentType = line.substring(idx + 1).trim();
                    }
                }
                RequestBody body = RequestBody.create(payload, MediaType.parse(contentType));
                if ("PUT".equals(method)) rb.put(body);
                else rb.post(body);
            } else if ("HEAD".equals(method)) {
                rb.head();
            } else {
                rb.get();
            }

            try (Response response = CloudHttp.client().newCall(rb.build()).execute()) {
                int code = response.code();
                String text = CloudHttp.body(response);
                r.raw = CloudHttp.snippet(text, 1500);
                r.costMs = System.currentTimeMillis() - start;
                if (code < 200 || code >= 300) {
                    CloudHttp.classifyHttp(r, code, text);
                    return r;
                }
                parseLoose(r, text);
                return r;
            }
        } catch (Exception e) {
            return CloudHttp.networkError(this, e, start);
        }
    }

    private void parseLoose(ProviderResult r, String text) {
        r.status = ProviderResult.STATUS_OK;
        try {
            JSONObject root = new JSONObject(text);
            int detected = findNumber(root, new String[]{"positives", "malicious", "detected", "detections", "threats"});
            int total = findNumber(root, new String[]{"total", "engines", "total_avs", "avs", "engine_total"});
            if (detected > 0 || total > 0) {
                r.detected = detected;
                r.total = total;
                r.message = "自定义接口检出 " + detected + "/" + total;
            } else {
                r.message = "自定义接口已返回，但没有识别出检出数/总数（可查看原始返回）";
            }
            JSONArray engines = findEngineArray(root);
            if (engines != null) {
                for (int i = 0; i < engines.length(); i++) {
                    JSONObject e = engines.optJSONObject(i);
                    if (e == null) continue;
                    String name = e.optString("engine", e.optString("name", "Engine" + (i + 1)));
                    boolean hit = e.optBoolean("detect", false) || e.optBoolean("detected", false)
                            || e.optInt("scan_result_i", 0) > 0;
                    String verdict = e.optString("result", e.optString("threat_found", ""));
                    r.engines.add(new EngineRow(name,
                            hit ? (verdict.isEmpty() ? "检出" : verdict) : "未检出",
                            hit ? EngineRow.KIND_DETECTED : EngineRow.KIND_CLEAN));
                }
            }
        } catch (Exception e) {
            // 不是 JSON：保留原文，明确说明没有做结构化解析
            r.message = "自定义接口返回的不是 JSON，已原样保留";
        }
    }

    private int findNumber(JSONObject root, String[] keys) {
        for (String k : keys) {
            int v = deepNumber(root, k, 0);
            if (v > 0) return v;
        }
        return 0;
    }

    private int deepNumber(JSONObject o, String key, int depth) {
        if (o == null || depth > 3) return 0;
        Object direct = o.opt(key);
        if (direct instanceof Number) return ((Number) direct).intValue();
        if (direct instanceof String) {
            try {
                return Integer.parseInt(((String) direct).trim());
            } catch (Exception ignored) {
            }
        }
        Iterator<String> it = o.keys();
        while (it.hasNext()) {
            JSONObject child = o.optJSONObject(it.next());
            if (child != null) {
                int v = deepNumber(child, key, depth + 1);
                if (v > 0) return v;
            }
        }
        return 0;
    }

    private JSONArray findEngineArray(JSONObject root) {
        if (root.optJSONArray("engines") != null) return root.optJSONArray("engines");
        if (root.optJSONArray("results") != null) return root.optJSONArray("results");
        JSONObject data = root.optJSONObject("data");
        if (data != null) {
            if (data.optJSONArray("engines") != null) return data.optJSONArray("engines");
            if (data.optJSONArray("results") != null) return data.optJSONArray("results");
            if (data.optJSONArray("multiengines") != null) return data.optJSONArray("multiengines");
        }
        return null;
    }

    @Override
    public ProviderResult testKey(String key) {
        ProviderResult r = new ProviderResult();
        r.providerId = id();
        r.providerName = displayName();
        if (!isConfigured()) {
            r.status = ProviderResult.STATUS_BAD_CONFIG;
            r.message = "自定义接口还没填 URL 模板";
            return r;
        }
        // 用一个固定哈希做连通性测试，只看能不能正常拿到 HTTP 响应
        return queryByHash("d41d8cd98f00b204e9800998ecf8427e", key);
    }
}
