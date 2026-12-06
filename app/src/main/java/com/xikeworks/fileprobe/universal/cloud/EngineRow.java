package com.xikeworks.fileprobe.universal.cloud;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * 单个引擎的一行结果。kind 决定结果页里的分组与配色：
 * 1 未检出 / 2 检出 / 3 超时或未知 / 4 可疑。
 */
public class EngineRow {

    public static final int KIND_CLEAN = 1;
    public static final int KIND_DETECTED = 2;
    public static final int KIND_UNKNOWN = 3;
    public static final int KIND_SUSPICIOUS = 4;

    public String engine;
    public String verdict;
    public int kind;

    public EngineRow() {
    }

    public EngineRow(String engine, String verdict, int kind) {
        this.engine = engine;
        this.verdict = verdict;
        this.kind = kind;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("e", engine == null ? "" : engine);
        o.put("v", verdict == null ? "" : verdict);
        o.put("k", kind);
        return o;
    }

    public static EngineRow fromJson(JSONObject o) {
        EngineRow r = new EngineRow();
        r.engine = o.optString("e", "");
        r.verdict = o.optString("v", "");
        r.kind = o.optInt("k", KIND_UNKNOWN);
        return r;
    }
}
