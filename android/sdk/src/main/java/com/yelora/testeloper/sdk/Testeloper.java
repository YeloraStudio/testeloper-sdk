package com.yelora.testeloper.sdk;

import android.app.Application;

/**
 * The Testeloper SDK. It starts by itself when the app starts; most apps never call anything here.
 *
 * <p>On an install that is not paired with a tester (every normal user) it only keeps a few counters in memory: no
 * disk, no network, no sensors. Everything else runs on its own background thread, and it never throws into the app.
 */
public final class Testeloper {
    /** Sent with every report so the platform knows which SDK build produced the data. */
    public static final String VERSION = BuildConfig.SDK_VERSION;

    private Testeloper() {
    }

    /**
     * Starts the SDK yourself, when the manifest turns automatic start off
     * ({@code com.yelora.testeloper.AUTO_INIT = false}). Call it from {@code Application.onCreate()}. Safe to call twice.
     */
    public static void init(Application application) {
        Core.start(application);
    }

    /** True once the Testeloper tester app paired this install with a tester's test. */
    public static boolean isPaired() {
        return Core.isPaired();
    }

    /**
     * Reports an error your app handled, or one from Dart, JavaScript or C# that never reaches Java's crash handler
     * (Flutter, React Native and Unity wrappers call this). Does nothing unless this install is paired.
     *
     * @param type       e.g. the exception class
     * @param message    short description
     * @param stackTrace may be null
     */
    public static void reportError(String type, String message, String stackTrace) {
        Core.reportError(type, message, stackTrace);
    }
}
