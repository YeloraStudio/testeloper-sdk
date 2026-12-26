package com.yelora.testeloper.sdk;

import android.annotation.TargetApi;
import android.app.Activity;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.KeyboardShortcutGroup;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Counts how many times the tester touched an activity's window. It wraps the window's callback and hands every call on
 * unchanged. Only the kind of event and the time the gesture began are read, never where the touch was.
 */
final class TouchCounter implements Window.Callback {
    /** Main thread only. */
    private static final Set<Activity> INSTALLED = Collections.newSetFromMap(new WeakHashMap<Activity, Boolean>());

    private final Window.Callback original;

    private TouchCounter(Window.Callback original) {
        this.original = original;
    }

    /** Main thread, when the activity is resumed: AppCompat has installed its own callback by then. Once per activity. */
    static void install(Activity activity) {
        if (INSTALLED.contains(activity)) return;
        Window window = activity.getWindow();
        Window.Callback callback = window == null ? null : window.getCallback();
        if (callback == null) return;
        window.setCallback(new TouchCounter(callback));
        INSTALLED.add(activity);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        try {
            if (event.getActionMasked() == MotionEvent.ACTION_DOWN && Core.isPaired() && Core.TRACKER.touched(event.getDownTime())) Core.touched();
        } catch (Throwable ignored) {
        }
        return original.dispatchTouchEvent(event);
    }

    // ---- Handed on unchanged ----

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        return original.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchKeyShortcutEvent(KeyEvent event) {
        return original.dispatchKeyShortcutEvent(event);
    }

    @Override
    public boolean dispatchTrackballEvent(MotionEvent event) {
        return original.dispatchTrackballEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        return original.dispatchGenericMotionEvent(event);
    }

    @Override
    public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) {
        return original.dispatchPopulateAccessibilityEvent(event);
    }

    @Override
    public View onCreatePanelView(int featureId) {
        return original.onCreatePanelView(featureId);
    }

    @Override
    public boolean onCreatePanelMenu(int featureId, Menu menu) {
        return original.onCreatePanelMenu(featureId, menu);
    }

    @Override
    public boolean onPreparePanel(int featureId, View view, Menu menu) {
        return original.onPreparePanel(featureId, view, menu);
    }

    @Override
    public boolean onMenuOpened(int featureId, Menu menu) {
        return original.onMenuOpened(featureId, menu);
    }

    @Override
    public boolean onMenuItemSelected(int featureId, MenuItem item) {
        return original.onMenuItemSelected(featureId, item);
    }

    @Override
    public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) {
        original.onWindowAttributesChanged(attrs);
    }

    @Override
    public void onContentChanged() {
        original.onContentChanged();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        original.onWindowFocusChanged(hasFocus);
    }

    @Override
    public void onAttachedToWindow() {
        original.onAttachedToWindow();
    }

    @Override
    public void onDetachedFromWindow() {
        original.onDetachedFromWindow();
    }

    @Override
    public void onPanelClosed(int featureId, Menu menu) {
        original.onPanelClosed(featureId, menu);
    }

    @Override
    public boolean onSearchRequested() {
        return original.onSearchRequested();
    }

    @Override
    @TargetApi(23)
    public boolean onSearchRequested(SearchEvent event) {
        return original.onSearchRequested(event);
    }

    @Override
    public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
        return original.onWindowStartingActionMode(callback);
    }

    @Override
    @TargetApi(23)
    public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
        return original.onWindowStartingActionMode(callback, type);
    }

    @Override
    public void onActionModeStarted(ActionMode mode) {
        original.onActionModeStarted(mode);
    }

    @Override
    public void onActionModeFinished(ActionMode mode) {
        original.onActionModeFinished(mode);
    }

    @Override
    @TargetApi(24)
    public void onProvideKeyboardShortcuts(List<KeyboardShortcutGroup> data, Menu menu, int deviceId) {
        original.onProvideKeyboardShortcuts(data, menu, deviceId);
    }

    @Override
    @TargetApi(26)
    public void onPointerCaptureChanged(boolean hasCapture) {
        original.onPointerCaptureChanged(hasCapture);
    }
}
