package com.xikeworks.fileprobe.universal.cloud;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** 所有可用平台的注册表：新增平台只要在这里加一行。 */
public class ProviderRegistry {

    private static CustomProvider custom;

    public static List<CloudProvider> all(Context context) {
        List<CloudProvider> list = new ArrayList<>();
        list.add(new VirusTotalProvider());
        list.add(new ThreatBookProvider());
        list.add(new MetaDefenderProvider());
        list.add(custom(context));
        return list;
    }

    public static synchronized CustomProvider custom(Context context) {
        if (custom == null) {
            custom = new CustomProvider(context.getApplicationContext());
        }
        return custom;
    }

    public static CloudProvider byId(Context context, String id) {
        for (CloudProvider p : all(context)) {
            if (p.id().equals(id)) return p;
        }
        return null;
    }
}
