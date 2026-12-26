package com.yelora.testeloper.demo;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.yelora.testeloper.sdk.Testeloper;
import java.net.UnknownHostException;

/** A screen to try the SDK: its state, a second screen, a bug report, a handled error and real crashes. */
public class MainActivity extends Activity {
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText("Testeloper Demo");
        title.setTextSize(24);
        title.setTextColor(0xFF1A237E);
        layout.addView(title);

        status = new TextView(this);
        status.setPadding(0, pad / 2, 0, pad);
        status.setTextColor(0xFF424242);
        layout.addView(status);

        layout.addView(button("Second screen", new Runnable() {
            @Override
            public void run() {
                Testeloper.tap("second_screen");
                startActivity(new Intent(MainActivity.this, SecondActivity.class));
            }
        }));
        layout.addView(button("Report a bug", new Runnable() {
            @Override
            public void run() {
                Testeloper.reportBug();
            }
        }));
        layout.addView(button("Report a handled error", new Runnable() {
            @Override
            public void run() {
                Testeloper.reportError("DemoError", "The user reported a demo error", null);
            }
        }));
        layout.addView(button("Crash", new Runnable() {
            @Override
            public void run() {
                throw new IllegalStateException("Demo crash");
            }
        }));
        // Android's own Log.getStackTraceString returns nothing for this one.
        layout.addView(button("Crash without a connection", new Runnable() {
            @Override
            public void run() {
                throw new IllegalStateException("Demo crash", new UnknownHostException("api.example.com"));
            }
        }));
        // Android 15+ draws apps edge to edge: the frame takes the system bar insets, the layout keeps its own padding.
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.setFitsSystemWindows(true);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        root.addView(scroll);
        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        status.setText("SDK " + Testeloper.VERSION + " · " + (Testeloper.isPaired() ? "paired with Testeloper" : "not paired"));
    }

    private Button button(String text, final Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        return b;
    }
}
