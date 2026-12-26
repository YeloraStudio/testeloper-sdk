package com.yelora.testeloper.sdk;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

/**
 * A crash before the app's first screen. Such an app can never be paired (pairing happens after it opens), so this is
 * the one crash an unpaired install reports: once per app version, without anything about the user. Pure logic, unit
 * tested; Core does the disk and network work.
 */
final class StartCrash {
    /** The app counts as opened once a screen of it has stayed up this long. */
    static final long OPENED_AFTER_MS = 2_000L;
    /** How long a dying process may wait for the report to leave. Below Android's 5 seconds for a stuck screen. */
    static final long SEND_WAIT_MS = 4_000L;
    /** A report the platform refused is not repeated sooner than this. */
    static final long REFUSED_RETRY_MS = 6 * 60 * 60 * 1000L;

    private StartCrash() {
    }

    /** Not yet delivered for this version, and not just refused. */
    static boolean due(long version, long sentVersion, long refusedAt, long now) {
        if (version == sentVersion) return false;
        return refusedAt <= 0 || now < refusedAt || now - refusedAt >= REFUSED_RETRY_MS;
    }

    /** What is kept on disk until it is delivered. */
    static JSONObject record(long version, Throwable error, String stack) throws JSONException {
        return new JSONObject()
            .put("version", version)
            .put("exceptionType", Text.limit(error.getClass().getName(), 200, "unknown"))
            .put("message", Text.limit(error.getMessage(), 1000, ""))
            .put("stackTrace", Text.limitMiddle(stack, EventQueue.MAX_STACK, ""));
    }

    /** The request, or null when the record is of another version (the app was updated since; its build cannot be proven). */
    static JSONObject body(JSONObject record, long version, String packageName, String installId, List<String> chain) throws JSONException {
        if (record.optLong("version", -1) != version) return null;
        return new JSONObject()
            .put("packageName", packageName)
            .put("sdkVersion", Testeloper.VERSION)
            .put("appVersionCode", Math.max(1, version))
            .put("installId", installId)
            .put("exceptionType", record.getString("exceptionType"))
            .put("message", record.optString("message", ""))
            .put("stackTrace", record.optString("stackTrace", ""))
            .put("attestation", new JSONArray(chain));
    }
}
