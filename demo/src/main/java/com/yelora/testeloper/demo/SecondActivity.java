package com.yelora.testeloper.demo;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;
import com.yelora.testeloper.sdk.Testeloper;

/** Moving between screens stays one session; the SDK counts the screens. */
public class SecondActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView text = new TextView(this);
        text.setText("Second screen");
        text.setTextSize(20);
        text.setTextColor(0xFF1A237E);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        text.setPadding(pad, pad, pad, pad);
        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.addView(text);
        setContentView(root);
        // Used instead of the class name, when the build records pages.
        Testeloper.screen("second_screen");
    }
}
