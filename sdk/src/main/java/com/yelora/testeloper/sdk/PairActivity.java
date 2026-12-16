package com.yelora.testeloper.sdk;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Started by the Testeloper tester app with an explicit intent (this package, this class) and the pairing code as the
 * {@code code} extra. Pairs in the background, then opens the app itself. Invisible: no layout, no theme of the app.
 */
public final class PairActivity extends Activity {
    public static final String EXTRA_CODE = "code";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        handle(getIntent());
    }

    /** A second code while this activity is still on top (singleTop) arrives here instead of a new activity. */
    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handle(intent);
    }

    private void handle(Intent intent) {
        try {
            String code = intent == null ? null : intent.getStringExtra(EXTRA_CODE);
            if (code != null && !code.trim().isEmpty()) {
                // In case the app turned automatic start off and has not started the SDK yet.
                Core.start(getApplication());
                final Context app = getApplicationContext();
                Core.pair(code.trim(), new Core.PairCallback() {
                    @Override
                    public void done(boolean paired) {
                        Toast.makeText(app, paired ? "Testeloper ile eşleşti" : "Eşleşme olmadı. Testeloper uygulamasından tekrar dene.", Toast.LENGTH_SHORT).show();
                    }
                });
                // The app opens in its own task; this activity lives in a separate, empty one that goes away with it.
                Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
                if (launch != null) startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }
        } catch (Throwable ignored) {
        }
        if (android.os.Build.VERSION.SDK_INT >= 21) finishAndRemoveTask();
        else finish();
    }
}
