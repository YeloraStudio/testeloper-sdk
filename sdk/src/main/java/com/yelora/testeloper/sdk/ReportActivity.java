package com.yelora.testeloper.sdk;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.ColorStateList;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import org.json.JSONObject;

/**
 * The bug report screen, a dialog over the app; the app's own activity only pauses. Opened by {@link Reporter}. Plain
 * framework views, so the SDK stays free of UI libraries, and texts from {@link ReportTexts}.
 */
public final class ReportActivity extends Activity {
    /** The report as begun when the tester asked for it, JSON. */
    static final String EXTRA_REPORT = "report";
    static final String EXTRA_PAIRED_AT = "pairedAt";
    static final String EXTRA_PICTURE = "picture";
    private static final String STATE_ASKING = "testeloper.asking";

    /** Fixed, so that Android keeps the text and the tick through a rotation. */
    private static final int ID_MESSAGE = 1;
    private static final int ID_ATTACH = 2;

    private ReportTexts texts;
    private String clientId;
    private byte[] picture;
    private EditText message;
    private CheckBox attach;
    private Button send;
    private AlertDialog question;
    private boolean sending;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            setFinishOnTouchOutside(false);
            clientId = new JSONObject(getIntent().getStringExtra(EXTRA_REPORT)).getString("clientId");
            picture = Reporter.shown(this, clientId, getIntent().getBooleanExtra(EXTRA_PICTURE, false));
            texts = ReportTexts.load(this, Core.language());
            setContentView(content());
            DisplayMetrics screen = getResources().getDisplayMetrics();
            getWindow().setLayout(Math.min(screen.widthPixels - dp(32), dp(480)), ViewGroup.LayoutParams.WRAP_CONTENT);
            if (Build.VERSION.SDK_INT >= 33) Back.register(this);
            if (savedInstanceState != null && savedInstanceState.getBoolean(STATE_ASKING)) ask();
        } catch (Throwable t) {
            Log.w(Core.TAG, "Report screen closed: " + t);
            finish();
        }
    }

    // ---- Views ----

    @SuppressLint("ResourceType")
    private View content() {
        String title = texts.get(ReportTexts.TITLE);
        // Read out when the screen opens.
        setTitle(title);
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(24), dp(20), dp(24), dp(8));

        TextView heading = new TextView(this);
        heading.setTextAppearance(this, android.R.style.TextAppearance_DeviceDefault_DialogWindowTitle);
        // Samsung's Android 8 draws that style in a light grey that looks disabled.
        TypedArray theme = obtainStyledAttributes(new int[] {android.R.attr.textColorPrimary});
        ColorStateList colour = theme.getColorStateList(0);
        theme.recycle();
        if (colour != null) heading.setTextColor(colour);
        heading.setText(title);
        if (Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        column.addView(heading);

        TextView label = new TextView(this);
        label.setText(texts.get(ReportTexts.QUESTION));
        label.setLabelFor(ID_MESSAGE);
        column.addView(label, below(16));
        message = message();
        column.addView(message, below(0));

        Bitmap preview = preview();
        if (preview != null) {
            // Above the preview: the screen starts with the keyboard open, which leaves no room for both.
            attach = new CheckBox(this);
            attach.setId(ID_ATTACH);
            attach.setText(texts.get(ReportTexts.ATTACH));
            attach.setMinHeight(dp(48));
            column.addView(attach, below(0));
            ImageView image = new ImageView(this);
            image.setImageBitmap(preview);
            image.setAdjustViewBounds(true);
            image.setMaxHeight(dp(180));
            image.setContentDescription(texts.get(ReportTexts.PICTURE));
            LinearLayout.LayoutParams place = below(0);
            place.width = ViewGroup.LayoutParams.WRAP_CONTENT;
            column.addView(image, place);
        }

        TextView notice = new TextView(this);
        notice.setText(texts.get(ReportTexts.NOTICE));
        column.addView(notice, below(8));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(column);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // Gives way when the keyboard or a large font leaves no room; the buttons stay in sight.
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(buttons());
        return root;
    }

    @SuppressLint("ResourceType")
    private EditText message() {
        EditText field = new EditText(this);
        field.setId(ID_MESSAGE);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setMinLines(3);
        field.setGravity(Gravity.TOP | Gravity.START);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(BugReportQueue.MAX_TEXT)});
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void afterTextChanged(Editable text) {
                updateSend();
            }

            @Override
            public void beforeTextChanged(CharSequence text, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence text, int start, int before, int count) {
            }
        });
        return field;
    }

    private View buttons() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.END);
        row.setPadding(dp(12), 0, dp(12), dp(8));
        Button cancel = button(ReportTexts.CANCEL);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                leave();
            }
        });
        send = button(ReportTexts.SEND);
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                send();
            }
        });
        row.addView(cancel);
        row.addView(send);
        updateSend();
        return row;
    }

    private Button button(String text) {
        Button button = new Button(this, null, android.R.attr.buttonBarButtonStyle);
        button.setText(texts.get(text));
        button.setMinHeight(dp(48));
        return button;
    }

    /** Null without a picture. */
    private Bitmap preview() {
        if (picture == null) return null;
        try {
            BitmapFactory.Options half = new BitmapFactory.Options();
            half.inSampleSize = 2;
            return BitmapFactory.decodeByteArray(picture, 0, picture.length, half);
        } catch (Throwable t) {
            return null;
        }
    }

    private LinearLayout.LayoutParams below(int marginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(marginDp);
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void updateSend() {
        if (send != null) send.setEnabled(!sending && BugReportQueue.longEnough(message.getText()));
    }

    // ---- Sending ----

    private void send() {
        try {
            if (sending || !BugReportQueue.longEnough(message.getText())) return;
            JSONObject report = new JSONObject(getIntent().getStringExtra(EXTRA_REPORT))
                .put("text", BugReportQueue.clean(message.getText()));
            sending = true;
            updateSend();
            Reporter.send(report, getIntent().getLongExtra(EXTRA_PAIRED_AT, 0), attach != null && attach.isChecked() ? picture : null, texts);
        } catch (Throwable t) {
            Log.w(Core.TAG, "Ignored: " + t.getClass().getName());
            notSaved();
        }
    }

    /** The text stays, so the tester can try again. */
    void notSaved() {
        sending = false;
        updateSend();
    }

    // ---- Leaving ----

    /** Closes at once when nothing is written, else asks. */
    private void leave() {
        try {
            if (sending) return;
            if (message == null || BugReportQueue.clean(message.getText()).isEmpty()) finish();
            else ask();
        } catch (Throwable t) {
            finish();
        }
    }

    private void ask() {
        if (question != null && question.isShowing()) return;
        question = new AlertDialog.Builder(this)
            .setMessage(texts.get(ReportTexts.DISCARD_QUESTION))
            .setPositiveButton(texts.get(ReportTexts.DISCARD), new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    finish();
                }
            })
            .setNegativeButton(texts.get(ReportTexts.KEEP), null)
            .create();
        question.setCanceledOnTouchOutside(false);
        question.show();
    }

    /** Below Android 13, and above it in apps that keep the old way of going back. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        leave();
    }

    /** Apart, so that older Android versions never load it. */
    @TargetApi(33)
    private static final class Back {
        static void register(final ReportActivity activity) {
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, new OnBackInvokedCallback() {
                @Override
                public void onBackInvoked() {
                    activity.leave();
                }
            });
        }
    }

    // ---- Lifecycle ----

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_ASKING, question != null && question.isShowing());
    }

    @Override
    protected void onPause() {
        super.onPause();
        closed();
    }

    @Override
    protected void onDestroy() {
        // It would leak with the activity; after a rotation it is shown again.
        if (question != null) question.dismiss();
        super.onDestroy();
        closed();
    }

    private void closed() {
        try {
            if (isFinishing() && clientId != null) Reporter.closed(clientId);
        } catch (Throwable ignored) {
        }
    }
}
