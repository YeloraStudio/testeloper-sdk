package com.yelora.testeloper.sdk;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Application;
import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.net.ConnectivityManager;
import android.net.Network;
import android.os.Build;
import android.os.SystemClock;

/**
 * What the phone says while a paired app runs: memory running out, and the connection lost and back. The connection is
 * watched only when the app itself holds ACCESS_NETWORK_STATE; the SDK never asks for it. Unpaired installs register
 * nothing.
 */
final class Signals implements ComponentCallbacks2 {
    /** Android repeats itself while memory is short: one step a minute says enough. */
    private static final long LOW_MEMORY_EVERY_MS = 60_000L;

    /** Worker thread only. */
    private static Signals registered;

    /** Main thread only; -1 before the first. */
    private long lowMemoryAt = -1;
    private ConnectivityManager connectivity;
    private Connection connection;

    private Signals() {
    }

    /** Worker thread, on a paired install. Safe to call twice. */
    static void start(Application app) {
        if (registered != null) return;
        try {
            Signals signals = new Signals();
            app.registerComponentCallbacks(signals);
            registered = signals;
            signals.watchConnection(app);
        } catch (Throwable ignored) {
        }
    }

    /** Worker thread, once the install is no longer paired. */
    static void stop(Application app) {
        Signals signals = registered;
        registered = null;
        if (signals == null) return;
        try {
            app.unregisterComponentCallbacks(signals);
        } catch (Throwable ignored) {
        }
        try {
            if (signals.connection != null) signals.connectivity.unregisterNetworkCallback(signals.connection);
        } catch (Throwable ignored) {
        }
    }

    /** The permission is checked here, and never declared: an app without it gets no connection steps. */
    @SuppressLint("MissingPermission")
    private void watchConnection(Application app) {
        if (Build.VERSION.SDK_INT < 24) return;
        if (app.checkSelfPermission(Manifest.permission.ACCESS_NETWORK_STATE) != PackageManager.PERMISSION_GRANTED) return;
        connectivity = (ConnectivityManager) app.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (connectivity == null) return;
        Connection callback = new Connection();
        connectivity.registerDefaultNetworkCallback(callback);
        connection = callback;
    }

    // ---- Memory ----

    @Override
    @SuppressWarnings("deprecation")
    public void onLowMemory() {
        lowMemory();
    }

    /** Newer Android versions no longer send this level to apps in front; onLowMemory remains. */
    @Override
    @SuppressWarnings("deprecation")
    public void onTrimMemory(int level) {
        if (level == TRIM_MEMORY_RUNNING_CRITICAL) lowMemory();
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
    }

    private void lowMemory() {
        try {
            long now = SystemClock.elapsedRealtime();
            if (lowMemoryAt >= 0 && now - lowMemoryAt < LOW_MEMORY_EVERY_MS) return;
            lowMemoryAt = now;
            Core.step(Trail.LOW_MEMORY, null);
        } catch (Throwable ignored) {
        }
    }

    // ---- Connection ----

    /** Called on Android's own connectivity thread. */
    private static final class Connection extends ConnectivityManager.NetworkCallback {
        private final Outage outage = new Outage();
        private Network current;

        @Override
        public void onAvailable(Network network) {
            try {
                current = network;
                if (outage.ended()) Core.step(Trail.NETWORK_BACK, null);
            } catch (Throwable ignored) {
            }
        }

        @Override
        public void onLost(Network network) {
            try {
                // The one before a switch, say from mobile data to Wi-Fi.
                if (current != null && !current.equals(network)) return;
                final int number = outage.began();
                final long at = System.currentTimeMillis();
                Core.MAIN.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (outage.lasted(number)) Core.earlierStep(at, Trail.NETWORK_LOST);
                    }
                }, Outage.SHORT_MS);
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Tells a real loss of the connection from a switch between networks. Pure logic, unit tested. The connection coming
     * back counts only after a loss that counted.
     */
    static final class Outage {
        /** A loss shorter than this is not recorded. */
        static final long SHORT_MS = 2_000L;

        private boolean lost;
        private boolean recorded;
        private int number;

        /** Returns the number to ask {@link #lasted} with, SHORT_MS later. */
        synchronized int began() {
            if (!lost) {
                lost = true;
                recorded = false;
                number++;
            }
            return number;
        }

        /** Whether that loss is still going on and was not recorded yet. */
        synchronized boolean lasted(int number) {
            if (!lost || recorded || number != this.number) return false;
            recorded = true;
            return true;
        }

        /** Whether a recorded loss ended with this. */
        synchronized boolean ended() {
            boolean wasRecorded = lost && recorded;
            lost = false;
            return wasRecorded;
        }
    }
}
