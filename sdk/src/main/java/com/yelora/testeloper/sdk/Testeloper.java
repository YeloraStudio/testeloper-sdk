package com.yelora.testeloper.sdk;

import android.app.Application;

/**
 * The Testeloper SDK. It starts by itself when the app starts; most apps never call anything here.
 *
 * <p>On an install that is not paired with a tester it records nothing about use. It only tells the platform, once per
 * app version, that this build opens; or, if the app crashes before its first screen, what the crash was (such a build
 * can never be paired). Everything runs on its own background thread, and it never throws into the app.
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
     * Reports an error your app handled: it is shown to the developer as an error, not counted as a crash. Same as
     * {@link #reportError(String, String, String, boolean) reportError(type, message, stackTrace, false)}. Does nothing
     * unless this install is paired.
     *
     * @param type       e.g. the exception class
     * @param message    short description
     * @param stackTrace may be null
     */
    public static void reportError(String type, String message, String stackTrace) {
        reportError(type, message, stackTrace, false);
    }

    /**
     * Reports an error, saying whether the app died of it. Uncaught Java exceptions are recorded by the SDK itself; call
     * this with {@code fatal = true} from the uncaught error handler of a runtime Java never sees (Flutter's
     * {@code FlutterError.onError} and {@code PlatformDispatcher.onError}, React Native's global JS handler, Unity's
     * unhandled exception log), and with {@code false} for errors the app caught. Only fatal errors count as crashes in
     * the developer's report. Does nothing unless this install is paired.
     *
     * @param type       e.g. the exception class
     * @param message    short description
     * @param stackTrace may be null
     * @param fatal      true for a crash, false for a handled error
     */
    public static void reportError(String type, String message, String stackTrace, boolean fatal) {
        Core.reportError(type, message, stackTrace, fatal);
    }
}
