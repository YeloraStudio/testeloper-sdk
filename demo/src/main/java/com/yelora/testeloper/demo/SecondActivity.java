package com.yelora.testeloper.demo;

import android.app.Activity;
import android.os.Bundle;
import android.widget.TextView;

/** Moving between screens stays one session; the SDK counts the screens. */
public class SecondActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        TextView text = new TextView(this);
        text.setText("İkinci ekran");
        text.setTextSize(20);
        setContentView(text);
    }
}
