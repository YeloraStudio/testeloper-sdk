package com.yelora.testeloper.sdk;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;

/** What the host app configured, read once on the SDK's thread. Every setting is optional except the SDK key. */
final class Config {
    static final String DEFAULT_API_URL = "https://testeloper-api.kemalkondakci.com";
    private static final String PREFIX = "com.yelora.testeloper.";

    final String apiUrl;
    /** The project's key (tlk_...): tells the platform the SDK is in the test build. Null when missing. */
    final String sdkKey;

    private Config(String apiUrl, String sdkKey) {
        this.apiUrl = apiUrl;
        this.sdkKey = sdkKey;
    }

    static Config read(Context context) {
        Bundle meta = metaData(context);
        String api = text(meta, PREFIX + "API_URL");
        String key = text(meta, PREFIX + "SDK_KEY");
        if (key == null) key = resource(context, "testeloper_sdk_key");
        return new Config(api != null && api.startsWith("http") ? trimSlash(api) : DEFAULT_API_URL, key);
    }

    /** Automatic start is on unless the manifest says {@code false}. */
    static boolean autoInit(Context context) {
        Bundle meta = metaData(context);
        return meta == null || meta.getBoolean(PREFIX + "AUTO_INIT", true);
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

    /** {@code <string name="testeloper_sdk_key">} for build systems where resources are easier to add than manifest entries. */
    private static String resource(Context context, String name) {
        try {
            int id = context.getResources().getIdentifier(name, "string", context.getPackageName());
            if (id == 0) return null;
            String s = context.getString(id).trim();
            return s.isEmpty() ? null : s;
        } catch (Throwable t) {
            return null;
        }
    }

    private static String trimSlash(String url) {
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        return url;
    }
}
