package com.yelora.testeloper.sdk;

import android.annotation.TargetApi;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * One picture of an activity's window, as a small JPEG file. It works on a thread of its own: the SDK's worker may be
 * waiting for the network. Windows and surfaces the app marked as secure are never in the picture.
 */
final class ScreenCapture {
    static final int MAX_EDGE = 1280;
    static final int MAX_BYTES = 150 * 1024;
    private static final long TIMEOUT_MS = 1_500L;
    /** JPEG quality and size in percent, tried in this order until the picture is small enough. */
    private static final int[][] STEPS = {{70, 100}, {55, 100}, {40, 100}, {40, 75}, {40, 50}, {40, 25}};

    interface Callback {
        /** Main thread, once. */
        void done(boolean taken);
    }

    private final File target;
    private final Callback callback;
    /** Guarded by this: the answer was given, or is on its way. */
    private boolean answered;
    private HandlerThread thread;
    private final Runnable timeout = new Runnable() {
        @Override
        public void run() {
            if (claim()) finish(false);
        }
    };

    private ScreenCapture(File target, Callback callback) {
        this.target = target;
        this.callback = callback;
    }

    /** Main thread. Answers within TIMEOUT_MS, maybe before this returns. */
    static void take(Activity activity, File target, Callback callback) {
        ScreenCapture capture = new ScreenCapture(target, callback);
        Core.MAIN.postDelayed(capture.timeout, TIMEOUT_MS);
        try {
            capture.start(activity.getWindow());
        } catch (Throwable t) {
            capture.none();
        }
    }

    /** Main thread. */
    private void start(Window window) {
        View decor = window == null ? null : window.peekDecorView();
        if (decor == null || decor.getWidth() <= 0 || decor.getHeight() <= 0
            || (window.getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0) {
            none();
            return;
        }
        float scale = scale(decor.getWidth(), decor.getHeight());
        Bitmap bitmap = Bitmap.createBitmap(size(decor.getWidth(), scale), size(decor.getHeight(), scale), Bitmap.Config.ARGB_8888);
        thread = new HandlerThread("testeloper-capture");
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        if (Build.VERSION.SDK_INT >= 26) {
            Copy.start(this, window, decor, bitmap, scale, handler);
            return;
        }
        Canvas canvas = new Canvas(bitmap);
        canvas.scale(scale, scale);
        decor.draw(canvas);
        final Bitmap drawn = bitmap;
        handler.post(new Runnable() {
            @Override
            public void run() {
                save(drawn);
            }
        });
    }

    /** Capture thread. Recycles the picture. */
    private void save(Bitmap bitmap) {
        byte[] jpeg = null;
        try {
            // JPEG has no transparency.
            new Canvas(bitmap).drawColor(Color.BLACK, PorterDuff.Mode.DST_OVER);
            if (!oneColour(bitmap)) jpeg = jpeg(bitmap);
        } catch (Throwable ignored) {
            // Also when memory runs out: the report goes without a picture.
        }
        bitmap.recycle();
        if (jpeg == null) {
            none();
            return;
        }
        boolean written = false;
        synchronized (this) {
            // Written with the lock: after a timeout the file may already belong to the next picture.
            if (answered) return;
            answered = true;
            try {
                write(jpeg);
                written = true;
            } catch (Throwable t) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
        }
        answer(written);
    }

    private void write(byte[] jpeg) throws IOException {
        FileOutputStream out = new FileOutputStream(target);
        try {
            out.write(jpeg);
        } finally {
            out.close();
        }
    }

    // ---- Answering ----

    private synchronized boolean claim() {
        if (answered) return false;
        answered = true;
        return true;
    }

    /** Any thread. */
    private void none() {
        if (claim()) answer(false);
    }

    /** Any thread, by the one who claimed the answer. */
    private void answer(final boolean taken) {
        Core.MAIN.removeCallbacks(timeout);
        Core.MAIN.post(new Runnable() {
            @Override
            public void run() {
                finish(taken);
            }
        });
    }

    /** Main thread. */
    private void finish(boolean taken) {
        if (thread != null) thread.quitSafely();
        callback.done(taken);
    }

    // ---- Copying what the phone shows ----

    /**
     * A copy of the window alone is empty where a SurfaceView is (Flutter, games, video, maps), so each of those is copied
     * too. Apart, so that older Android versions never load it. Capture thread, except {@link #start}.
     */
    @TargetApi(26)
    private static final class Copy {
        private final ScreenCapture capture;
        private final Bitmap picture;
        private final Handler handler;
        private final List<SurfaceView> surfaces = new ArrayList<>();
        /** Where each of them is in the picture. */
        private final List<Rect> places = new ArrayList<>();
        /** Whether a view drawn later lies over all of it. */
        private final List<Boolean> covered = new ArrayList<>();

        private Copy(ScreenCapture capture, Bitmap picture, Handler handler) {
            this.capture = capture;
            this.picture = picture;
            this.handler = handler;
        }

        /** Main thread: only here the views can be read. */
        static void start(ScreenCapture capture, final Window window, View decor, Bitmap picture, float scale, Handler handler) {
            final Copy copy = new Copy(capture, picture, handler);
            copy.collect(decor, scale);
            handler.post(new Runnable() {
                @Override
                public void run() {
                    copy.window(window);
                }
            });
        }

        private void collect(View view, float scale) {
            if (view.getVisibility() != View.VISIBLE) return;
            if (view instanceof SurfaceView && view.isShown() && view.getWidth() > 0 && view.getHeight() > 0) {
                int[] at = new int[2];
                view.getLocationInWindow(at);
                int left = Math.round(at[0] * scale);
                int top = Math.round(at[1] * scale);
                surfaces.add((SurfaceView) view);
                places.add(new Rect(left, top, left + size(view.getWidth(), scale), top + size(view.getHeight(), scale)));
                covered.add(false);
            }
            if (!(view instanceof ViewGroup)) return;
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                int first = surfaces.size();
                collect(group.getChildAt(i), scale);
                for (int s = first; s < surfaces.size(); s++) {
                    if (!covered.get(s)) covered.set(s, coveredBySibling(group, i, surfaces.get(s)));
                }
            }
        }

        /** Whether a view drawn after this child, which is the surface or holds it, lies over the whole surface. */
        private static boolean coveredBySibling(ViewGroup group, int child, View surface) {
            float z = group.getChildAt(child).getZ();
            for (int i = 0; i < group.getChildCount(); i++) {
                View other = group.getChildAt(i);
                if (i == child || other.getVisibility() != View.VISIBLE) continue;
                boolean later = other.getZ() > z || (other.getZ() == z && i > child);
                if (later && covers(edges(other), edges(surface))) return true;
            }
            return false;
        }

        /** Left, top, right and bottom in the window, not scaled: rounding could move an edge. */
        private static int[] edges(View view) {
            int[] at = new int[2];
            view.getLocationInWindow(at);
            return new int[] {at[0], at[1], at[0] + view.getWidth(), at[1] + view.getHeight()};
        }

        private void window(Window window) {
            try {
                PixelCopy.request(window, picture, new PixelCopy.OnPixelCopyFinishedListener() {
                    @Override
                    public void onPixelCopyFinished(int result) {
                        if (result == PixelCopy.SUCCESS) surface(surfaces.size() - 1);
                        else failed();
                    }
                }, handler);
            } catch (Throwable t) {
                failed();
            }
        }

        private void failed() {
            picture.recycle();
            capture.none();
        }

        /** From the last one, which is on top, to the first; then the picture is complete. */
        private void surface(final int i) {
            if (i < 0) {
                capture.save(picture);
                return;
            }
            Bitmap created = null;
            try {
                final int layer = layer(hasHole(places.get(i)), covered.get(i));
                if (layer == HIDDEN) {
                    surface(i - 1);
                    return;
                }
                final Bitmap part = Bitmap.createBitmap(places.get(i).width(), places.get(i).height(), Bitmap.Config.ARGB_8888);
                created = part;
                PixelCopy.request(surfaces.get(i), part, new PixelCopy.OnPixelCopyFinishedListener() {
                    @Override
                    public void onPixelCopyFinished(int result) {
                        try {
                            // A secure surface gives an error and stays out.
                            if (result == PixelCopy.SUCCESS) draw(part, places.get(i), layer);
                        } catch (Throwable ignored) {
                        }
                        part.recycle();
                        surface(i - 1);
                    }
                }, handler);
            } catch (Throwable t) {
                if (created != null) created.recycle();
                surface(i - 1);
            }
        }

        private void draw(Bitmap part, Rect place, int layer) {
            Paint paint = null;
            if (layer == BELOW) {
                paint = new Paint();
                paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OVER));
            }
            new Canvas(picture).drawBitmap(part, place.left, place.top, paint);
        }

        private boolean hasHole(Rect place) {
            Rect seen = new Rect(0, 0, picture.getWidth(), picture.getHeight());
            if (!seen.intersect(place)) return false;
            int points = 16;
            for (int row = 0; row < points; row++) {
                for (int column = 0; column < points; column++) {
                    int x = seen.left + (2 * column + 1) * seen.width() / (2 * points);
                    int y = seen.top + (2 * row + 1) * seen.height() / (2 * points);
                    if (Color.alpha(picture.getPixel(x, y)) < 255) return true;
                }
            }
            return false;
        }
    }

    static final int HIDDEN = 0;
    static final int BELOW = 1;
    static final int ABOVE = 2;

    /**
     * Where a surface goes in the picture. It normally lies behind the window, which has a hole there: drawn below, so
     * that the app's own views over it stay visible. Without a hole, views that cover it have filled the hole (Flutter
     * keeps its paused surface under a page with a platform view), or the surface lies on top of the window.
     */
    static int layer(boolean hole, boolean covered) {
        return hole ? BELOW : covered ? HIDDEN : ABOVE;
    }

    /** Whether the first rectangle holds all of the second. Left, top, right, bottom. */
    static boolean covers(int[] over, int[] under) {
        return over[0] <= under[0] && over[1] <= under[1] && over[2] >= under[2] && over[3] >= under[3];
    }

    // ---- Size ----

    /** Never larger than 1. */
    static float scale(int width, int height) {
        return Math.min(1f, MAX_EDGE / (float) Math.max(width, height));
    }

    private static int size(int length, float scale) {
        return Math.max(1, Math.round(length * scale));
    }

    interface Encoder {
        byte[] encode(int quality, int percent) throws IOException;
    }

    /** The best picture that fits, or null when even the smallest does not. */
    static byte[] fit(Encoder encoder, int maxBytes) throws IOException {
        for (int[] step : STEPS) {
            byte[] jpeg = encoder.encode(step[0], step[1]);
            if (jpeg != null && jpeg.length <= maxBytes) return jpeg;
        }
        return null;
    }

    private static byte[] jpeg(final Bitmap bitmap) throws IOException {
        return fit(new Encoder() {
            @Override
            public byte[] encode(int quality, int percent) {
                Bitmap sized = percent == 100 ? bitmap
                    : Bitmap.createScaledBitmap(bitmap, size(bitmap.getWidth(), percent / 100f), size(bitmap.getHeight(), percent / 100f), true);
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream(MAX_BYTES);
                    return sized.compress(Bitmap.CompressFormat.JPEG, quality, out) ? out.toByteArray() : null;
                } finally {
                    if (sized != bitmap) sized.recycle();
                }
            }
        }, MAX_BYTES);
    }

    /** Nothing to see: the copy did not work, or the screen is empty. */
    private static boolean oneColour(Bitmap bitmap) {
        int[] row = new int[bitmap.getWidth()];
        bitmap.getPixels(row, 0, row.length, 0, 0, row.length, 1);
        int first = row[0];
        for (int y = 0; y < bitmap.getHeight(); y++) {
            bitmap.getPixels(row, 0, row.length, 0, y, row.length, 1);
            for (int pixel : row) if (pixel != first) return false;
        }
        return true;
    }
}
