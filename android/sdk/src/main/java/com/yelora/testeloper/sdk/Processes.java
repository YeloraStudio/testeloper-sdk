package com.yelora.testeloper.sdk;

import android.app.Application;
import android.os.Build;
import java.io.FileInputStream;

/** Apps with extra processes (services, web views, push) start the SDK only in the main one. */
final class Processes {
    private Processes() {
    }

    static boolean isMain(Application application) {
        String name = current();
        return name == null || name.equals(application.getPackageName());
    }

    private static String current() {
        if (Build.VERSION.SDK_INT >= 28) return Application.getProcessName();
        try {
            FileInputStream in = new FileInputStream("/proc/self/cmdline");
            try {
                byte[] buffer = new byte[256];
                int n = in.read(buffer);
                int end = 0;
                while (end < n && buffer[end] != 0) end++;
                return n > 0 ? new String(buffer, 0, end, "UTF-8").trim() : null;
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return null;
        }
    }
}
