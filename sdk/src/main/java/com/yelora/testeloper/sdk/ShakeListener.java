package com.yelora.testeloper.sdk;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;

/**
 * Decides when the accelerometer runs: only when the app switched shaking on, the install is paired and an activity of
 * the app is in front. Pure logic, unit tested; {@link Phone} is the real sensor. Main thread only.
 */
final class ShakeListener {
    interface Accelerometer {
        /** False when it could not be started. */
        boolean start();

        void stop();
    }

    private final boolean switchedOn;
    private final Accelerometer accelerometer;
    private boolean paired;
    private boolean inFront;
    private boolean running;

    ShakeListener(boolean switchedOn, Accelerometer accelerometer) {
        this.switchedOn = switchedOn;
        this.accelerometer = accelerometer;
    }

    void paired(boolean now) {
        paired = now;
        update();
    }

    void inFront(boolean now) {
        inFront = now;
        update();
    }

    private void update() {
        boolean wanted = switchedOn && paired && inFront;
        if (wanted == running) return;
        if (wanted) {
            running = accelerometer.start();
        } else {
            running = false;
            accelerometer.stop();
        }
    }

    /** Whether this phone has the sensor at all. */
    static boolean available(Context context) {
        try {
            SensorManager sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            return sensors != null && sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null;
        } catch (Throwable t) {
            return false;
        }
    }

    /** The phone's sensor; no permission needed at this rate. Calls back on the main thread. */
    static final class Phone implements Accelerometer, SensorEventListener {
        private final Context context;
        private final Runnable onShake;
        private final ShakeDetector detector = new ShakeDetector();

        Phone(Context context, Runnable onShake) {
            this.context = context;
            this.onShake = onShake;
        }

        @Override
        public boolean start() {
            SensorManager sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            Sensor sensor = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            return sensor != null && sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI);
        }

        @Override
        public void stop() {
            SensorManager sensors = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
            if (sensors != null) sensors.unregisterListener(this);
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            try {
                if (detector.onAcceleration(event.values[0], event.values[1], event.values[2], event.timestamp / 1_000_000)) onShake.run();
            } catch (Throwable ignored) {
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    }
}
