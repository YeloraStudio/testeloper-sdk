package com.yelora.testeloper.sdk;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

/** What the host app configured; the API address is read on the SDK's thread, the switches at app start. Every setting is optional: the app's package name identifies it. */
final class Config {
    static final String DEFAULT_API_URL = "https://testeloper-api.kemalkondakci.me";
    private static final String PREFIX = "com.yelora.testeloper.";
    static final String DETAILED_STATS = PREFIX + "DETAILED_STATS";
    private static final String SHAKE_TO_REPORT = PREFIX + "SHAKE_TO_REPORT";

    final String apiUrl;

    private Config(String apiUrl) {
        this.apiUrl = apiUrl;
    }

    static Config read(Context context) {
        String api = text(metaData(context), PREFIX + "API_URL");
        return new Config(api != null && api.startsWith("http") ? trimSlash(api) : DEFAULT_API_URL);
    }

    /** Automatic start is on unless the manifest says {@code false}. */
    static boolean autoInit(Context context) {
        Bundle meta = metaData(context);
        return meta == null || meta.getBoolean(PREFIX + "AUTO_INIT", true);
    }

    /** Pages and named buttons are recorded only when the manifest says {@code true}. */
    static boolean detailedStats(Context context) {
        Bundle meta = metaData(context);
        return meta != null && meta.getBoolean(DETAILED_STATS, false);
    }

    /** Shaking the phone opens the bug report screen only when the manifest says {@code true}. */
    static boolean shakeToReport(Context context) {
        Bundle meta = metaData(context);
        return meta != null && meta.getBoolean(SHAKE_TO_REPORT, false);
    }

    private static Bundle metaData(Context context) {
        try {
            ApplicationInfo info = context.getPackageManager().getApplicationInfo(context.getPackageName(), PackageManager.GET_META_DATA);
            return info.metaData;
        } catch (Throwable t) {
            return null;
        }
    }

    /** A placeholder the build did not fill in reads as missing. Values may be typed (a number-looking key), hence get(). */
    @SuppressWarnings("deprecation")
    private static String text(Bundle meta, String name) {
        Object value = meta == null ? null : meta.get(name);
        if (value == null) return null;
        String s = value.toString().trim();
        return s.isEmpty() || s.startsWith("${") ? null : s;
    }

    private static String trimSlash(String url) {
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        return url;
    }
}
