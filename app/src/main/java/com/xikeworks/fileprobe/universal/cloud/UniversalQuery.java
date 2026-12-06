package com.xikeworks.fileprobe.universal.cloud;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * 多平台并发查询调度。
 * 规则：每个平台独立线程、独立超时、独立失败；任何一个平台出错只影响它自己那一行，
 * 不会让整次查询失败。没有 Key 或已关闭的平台也会返回一条带明确原因的结果，不静默消失。
 */
public class UniversalQuery {

    public static final int PARALLELISM = 4;
    public static final int TOTAL_TIMEOUT_SECONDS = 75;

    public interface Callback {
        void onDone(List<ProviderResult> results);
        void onProgress(String providerName, int finished, int total);
    }

    public static List<ProviderResult> queryAllBlocking(final Context context, final String hash) {
        final List<CloudProvider> providers = ProviderRegistry.all(context);
        List<ProviderResult> results = new ArrayList<>();
        List<Future<ProviderResult>> futures = new ArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(PARALLELISM, Math.max(1, providers.size())));

        for (final CloudProvider p : providers) {
            futures.add(pool.submit(new Callable<ProviderResult>() {
                @Override
                public ProviderResult call() {
                    if (!ProviderStore.isEnabled(context, p.id())) {
                        ProviderResult r = new ProviderResult();
                        r.providerId = p.id();
                        r.providerName = p.displayName();
                        r.status = ProviderResult.STATUS_DISABLED;
                        r.message = p.displayName() + " 已在设置里关闭，本次未查询";
                        return r;
                    }
                    if (!ProviderStore.hasKey(context, p.id())) {
                        if (p.needsCustomConfig() && !((CustomProvider) p).isConfigured()) {
                            ProviderResult r = new ProviderResult();
                            r.providerId = p.id();
                            r.providerName = p.displayName();
                            r.status = ProviderResult.STATUS_NO_KEY;
                            r.message = "自定义接口还没配置 URL 模板，本次未查询";
                            return r;
                        }
                        ProviderResult r = new ProviderResult();
                        r.providerId = p.id();
                        r.providerName = p.displayName();
                        r.status = ProviderResult.STATUS_NO_KEY;
                        r.message = "未配置 " + p.displayName() + " 的 " + p.keyLabel()
                                + "，已跳过（设置 - 平台 Key 配置）";
                        return r;
                    }
                    try {
                        return p.queryByHash(hash, ProviderStore.getKey(context, p.id()));
                    } catch (Exception e) {
                        ProviderResult r = new ProviderResult();
                        r.providerId = p.id();
                        r.providerName = p.displayName();
                        r.status = ProviderResult.STATUS_PARSE_ERROR;
                        r.message = p.displayName() + " 查询异常：" + e.getClass().getSimpleName()
                                + (e.getMessage() == null ? "" : " - " + e.getMessage());
                        return r;
                    }
                }
            }));
        }

        pool.shutdown();
        final long deadline = System.currentTimeMillis() + TOTAL_TIMEOUT_SECONDS * 1000L;

        for (int i = 0; i < futures.size(); i++) {
            CloudProvider p = providers.get(i);
            ProviderResult r;
            try {
                long left = Math.max(0, deadline - System.currentTimeMillis());
                r = futures.get(i).get(Math.min(left, 1000), TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                futures.get(i).cancel(true);
                r = new ProviderResult();
                r.providerId = p.id();
                r.providerName = p.displayName();
                r.status = ProviderResult.STATUS_NETWORK_ERROR;
                r.message = p.displayName() + " 查询超时（整轮超过 " + TOTAL_TIMEOUT_SECONDS + " 秒），本次没有拿到结果";
            }
            if (r == null) {
                r = new ProviderResult();
                r.providerId = p.id();
                r.providerName = p.displayName();
                r.status = ProviderResult.STATUS_NETWORK_ERROR;
                r.message = p.displayName() + " 没有返回结果";
            }
            results.add(r);
        }
        pool.shutdownNow();
        return results;
    }

    /** 后台线程查询，回到主线程回调。 */
    public static void queryAll(final Context context, final String hash, final Callback callback) {
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                final List<ProviderResult> results = queryAllBlocking(context, hash);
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
