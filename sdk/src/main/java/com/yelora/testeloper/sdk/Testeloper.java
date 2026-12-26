package com.yelora.testeloper.sdk;

import android.app.Application;

/**
 * The Testeloper SDK. It starts by itself when the app starts; most apps never call anything here.
 *
 * <p>On an install that is not paired with a tester it records nothing about use. It only tells the platform, once per
 * app version, that this build opens; or, if the app crashes before its first screen, what the crash was (such a build
 * can never be paired). On a paired install it records sessions, crashes and how many times the screen was touched, never
 * where or on what. A crash or a reported error also carries the last steps before it, such as activities opened. Pages and buttons are recorded only when the app's manifest sets
 * {@code com.yelora.testeloper.DETAILED_STATS} to {@code true}; see {@link #screen(String)} and {@link #tap(String)}.
 * On-screen text and typed text are never read. Everything runs on its own background thread, and it never throws into the app.
 *
 * <p>Testers can report a bug from inside the app, on a screen that opens with {@link #reportBug()} or, when the manifest sets
 * {@code com.yelora.testeloper.SHAKE_TO_REPORT} to {@code true}, by shaking the phone. Such a report carries what the tester
 * writes there, how the app stood with the last steps and, only when the tester ticks the box, the picture of the app's
 * screen taken when the report was opened. No picture is taken at any other moment, and no screen recording ever.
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
     * Says which page the user is on now, for apps that change pages inside one activity (Flutter, React Native, Unity,
     * Compose, fragments). Activities are pages by themselves, named after their class; the name given here replaces that
     * of the activity in front and is used again when the user returns to it. The same name twice in a row is one visit.
     *
     * <p>Does nothing unless the manifest sets {@code com.yelora.testeloper.DETAILED_STATS} to {@code true} and this
     * install is paired. Any thread; never throws. To check the calls without pairing, run
     * {@code adb shell setprop log.tag.Testeloper DEBUG} and watch logcat.
     *
     * @param name a fixed name you choose, 1 to 40 characters: letters, digits, space, underscore, dot, hyphen, slash.
     *             Any other name is ignored. Never pass anything about the user.
     */
    public static void screen(String name) {
        Core.screen(name);
    }

    /**
     * Says the user pressed a button. Presses are counted per page and name. Same conditions as {@link #screen(String)}.
     *
     * @param name a fixed name you choose, under the same rule as in {@link #screen(String)}
     */
    public static void tap(String name) {
        Core.tap(name);
    }

    /**
     * Reports an error your app handled, with the last steps before it: it is shown to the developer as an error, not counted as a crash. Same as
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
     * the developer's report, and only they hold the caller, for at most 300 ms, until they are saved: the runtime may end
     * the process right after. Does nothing unless this install is paired.
     *
     * @param type       e.g. the exception class
     * @param message    short description
     * @param stackTrace may be null
     * @param fatal      true for a crash, false for a handled error
     */
    public static void reportError(String type, String message, String stackTrace, boolean fatal) {
        Core.reportError(type, message, stackTrace, fatal);
    }

    /**
     * Opens the screen on which the tester reports a bug to you, for example from a menu entry of your app. It works
     * whether or not {@code com.yelora.testeloper.SHAKE_TO_REPORT} is set. Does nothing unless this install is paired and
     * an activity of the app is in front. Any thread; never throws.
     */
    public static void reportBug() {
        Reporter.request();
    }
}
