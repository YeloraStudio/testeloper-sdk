package com.yelora.testeloper.sdk;

import android.annotation.TargetApi;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Why the app's earlier processes ended (ANR, low memory, force stop...), as Android 11+ reports it. No permission needed. */
final class Exits {
    static final class Exit {
        final long at;
        final String reason;
        final String description;

        Exit(long at, String reason, String description) {
            this.at = at;
            this.reason = reason;
            this.description = description;
        }
    }

    private Exits() {
    }

    /** Exits after {@code since}, oldest first; empty below Android 11. */
    static List<Exit> since(Context context, long since) {
        if (Build.VERSION.SDK_INT < 30) return Collections.emptyList();
        return read(context, since);
    }

    @TargetApi(30)
    private static List<Exit> read(Context context, long since) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        List<Exit> exits = new ArrayList<>();
        if (am == null) return exits;
        for (ApplicationExitInfo info : am.getHistoricalProcessExitReasons(context.getPackageName(), 0, 16)) {
            if (info.getTimestamp() <= since) continue;
            String description = info.getDescription();
            exits.add(new Exit(info.getTimestamp(), reasonName(info.getReason()), description));
        }
        Collections.sort(exits, new Comparator<Exit>() {
            @Override
            public int compare(Exit a, Exit b) {
                return Long.compare(a.at, b.at);
            }
        });
        return exits;
    }

    /** Compared by value, so reasons added after API 30 still compile and read correctly on every Android. */
    static String reasonName(int reason) {
        switch (reason) {
            case 1: return "exit_self";
            case 2: return "signaled";
            case 3: return "low_memory";
            case 4: return "crash";
            case 5: return "crash_native";
            case 6: return "anr";
            case 7: return "initialization_failure";
            case 8: return "permission_change";
            case 9: return "excessive_resource_usage";
            case 10: return "user_requested";
            case 11: return "user_stopped";
            case 12: return "dependency_died";
            case 13: return "other";
            case 14: return "freezer";
            case 15: return "package_state_change";
            case 16: return "package_updated";
            default: return "unknown";
        }
    }
}
