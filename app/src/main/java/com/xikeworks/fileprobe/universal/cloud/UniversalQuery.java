package com.xikeworks.fileprobe.universal.cloud;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 单平台查询调度。
 *
 * 一次查询只调用当前选中的那一家平台：聚合平台（微步、MetaDefender 等）自己内部就有
 * 几十款引擎，几家一起查只会把同一款引擎重复算几遍、白耗各家的额度，结果页也读不动。
 * 所以这里不再并发多家，返回值固定是一家的结果（没有可用平台时是一条带原因的提示）。
 */
public class UniversalQuery {

    public static final int TIMEOUT_SECONDS = 45;

    public interface Callback {
        void onDone(List<ProviderResult> results);
    }

    /** 没有可用平台时的提示结果，保证界面不会是空白。 */
    private static ProviderResult noPlatformResult(Context context) {
        ProviderResult r = new ProviderResult();
        r.providerId = "";
        r.providerName = "未选择平台";
        r.status = ProviderResult.STATUS_BAD_CONFIG;
        int ready = ProviderStore.readyCount(context);
        if (ready == 0) {
            r.message = "还没有可用的查询平台。请到「设置 - 平台 Key 配置」填一家平台的 Key，"
                    + "再在「设置 - 查询平台」里选中它。";
        } else {
            r.message = "已配置的平台里没有选中的那一家，请到「设置 - 查询平台」重新选一个。";
        }
        return r;
    }

    public static List<ProviderResult> querySelectedBlocking(final Context context, final String hash) {
        final CloudProvider p = ProviderStore.effectiveProvider(context);
        if (p == null) {
            return new ArrayList<>(Collections.singletonList(noPlatformResult(context)));
        }

        final String key = ProviderStore.getKey(context, p.id());
        ExecutorService pool = Executors.newSingleThreadExecutor();
        ProviderResult r = null;
        Future<ProviderResult> future = pool.submit(() -> p.queryByHash(hash, key));
        try {
            r = future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (java.util.concurrent.TimeoutException e) {
            future.cancel(true);
            r = new ProviderResult();
            r.providerId = p.id();
            r.providerName = p.displayName();
            r.status = ProviderResult.STATUS_NETWORK_ERROR;
            r.message = p.displayName() + " 查询超时（超过 " + TIMEOUT_SECONDS + " 秒没有返回）";
        } catch (Exception e) {
            future.cancel(true);
            r = new ProviderResult();
            r.providerId = p.id();
            r.providerName = p.displayName();
            r.status = ProviderResult.STATUS_PARSE_ERROR;
            r.message = p.displayName() + " 查询异常：" + e.getClass().getSimpleName()
                    + (e.getMessage() == null ? "" : " - " + e.getMessage());
        } finally {
            pool.shutdownNow();
        }

        if (r == null) {
            r = new ProviderResult();
            r.providerId = p.id();
            r.providerName = p.displayName();
            r.status = ProviderResult.STATUS_NETWORK_ERROR;
            r.message = p.displayName() + " 没有返回结果";
        }
        return new ArrayList<>(Collections.singletonList(r));
    }

    /** 后台线程查询，回到主线程回调。 */
    public static void querySelected(final Context context, final String hash, final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<ProviderResult> results = querySelectedBlocking(context, hash);
                if (callback != null) {
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            callback.onDone(results);
                        }
                    });
                }
            }
        }).start();
    }
}
