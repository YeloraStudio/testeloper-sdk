package com.yelora.testeloper.sdk;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ShakeListenerTest {
    private static final class Sensor implements ShakeListener.Accelerometer {
        String calls = "";
        boolean works = true;

        @Override
        public boolean start() {
            calls += "start ";
            return works;
        }

        @Override
        public void stop() {
            calls += "stop ";
        }
    }

    private final Sensor sensor = new Sensor();

    @Test
    public void with_the_switch_off_the_sensor_is_never_touched() {
        ShakeListener listener = new ShakeListener(false, sensor);
        listener.paired(true);
        listener.inFront(true);
        listener.inFront(false);
        listener.paired(false);
        assertEquals("", sensor.calls);
    }

    @Test
    public void an_unpaired_install_never_touches_the_sensor() {
        ShakeListener listener = new ShakeListener(true, sensor);
        listener.inFront(true);
        listener.inFront(false);
        assertEquals("", sensor.calls);
    }

    @Test
    public void it_runs_only_while_an_activity_is_in_front() {
        ShakeListener listener = new ShakeListener(true, sensor);
        listener.paired(true);
        assertEquals("", sensor.calls);
        listener.inFront(true);
        listener.inFront(true); // another activity took over
        listener.inFront(false);
        listener.inFront(false);
        assertEquals("start stop ", sensor.calls);
    }

    @Test
    public void pairing_with_the_app_open_starts_it_and_losing_the_pairing_stops_it() {
        ShakeListener listener = new ShakeListener(true, sensor);
        listener.inFront(true);
        listener.paired(true);
        assertEquals("start ", sensor.calls);
        listener.paired(false);
        assertEquals("start stop ", sensor.calls);
    }

    @Test
    public void a_sensor_that_did_not_start_is_not_stopped_and_is_tried_again() {
        sensor.works = false;
        ShakeListener listener = new ShakeListener(true, sensor);
        listener.paired(true);
        listener.inFront(true);
        listener.inFront(false);
        listener.inFront(true);
        assertEquals("start start ", sensor.calls);
    }
}
