package com.ispepelitel.actionscheduler.runtime;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Records everything the runner does, with the tick it happened on. */
class FakeSink implements InputSink {
    final List<String> log = new ArrayList<>();
    final Set<String> down = new HashSet<>();
    double yaw;
    double pitch;
    int tick;

    @Override public void press(String key, boolean click) {
        down.add(key);
        log.add(tick + ":press:" + key + (click ? ":click" : ""));
    }

    @Override public void release(String key) {
        down.remove(key);
        log.add(tick + ":release:" + key);
    }

    @Override public void turn(double y, double p) {
        yaw += y;
        pitch += p;
    }

    @Override public void look(double y, double p) {
        if (!Double.isNaN(y)) yaw = y;
        if (!Double.isNaN(p)) pitch = p;
        log.add(tick + ":look");
    }

    @Override public void selectSlot(int slot) { log.add(tick + ":slot:" + slot); }
    @Override public void takeItem(String item, int slot) { log.add(tick + ":take:" + item + ":" + slot); }
    @Override public void say(String text, int ticks) { log.add(tick + ":say:" + text + ":" + ticks); }
    @Override public void sendChat(String text) { log.add(tick + ":chat:" + text); }
    @Override public void walk(boolean f, boolean s, boolean j) { log.add(tick + ":walk:" + f + ":" + s + ":" + j); }
}
