// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

/**
 * Turns the touches on the navigation pad into keys. It has no Android types, so it runs in tests without a device.
 *
 * <p>Feed it {@link #down}, {@link #move}, {@link #up} and {@link #cancel} as touches arrive and {@link #tick} on
 * every frame while {@link #busy()} holds. All times are milliseconds on one clock and all places are pixels.
 *
 * <p>D-pad: a direction sends its key on touch and repeats while held, or with hold set to long press sends a short
 * key on release and a long press once held. The center sends on release, or a long press once held. Sliding off the
 * pressed zone ends the press.
 *
 * <p>Touchpad: a swipe sends its direction, each further step of travel sends another, and resting the finger after
 * a swipe repeats the last direction. A tap sends the center key, a still hold a long press of it and, when a double
 * tap key is set, two quick taps send that key instead.
 */
final class Gestures {
    interface Sink {
        void key(String key, boolean longPress);
    }

    static final int NONE = 0, UP = 1, RIGHT = 2, DOWN = 3, LEFT = 4, CENTER = 5;
    /** Part of the D-pad's radius that is the center button. */
    static final float CENTER_PART = 0.38f;
    /** A pressed direction keeps the finger this far past the rim. */
    private static final float RIM_SLACK = 1.3f;
    /** Frames stop while the card is hidden. A gap this long means the touch was lost. */
    private static final long STALE_MS = 1000;

    private final Sink sink;

    // Configuration.
    boolean touchpad;
    /** A held direction repeats. Otherwise it is one long press. */
    boolean repeat = true;
    /** The remote's names for the keys by zone. The TV's platform has its own names for them. */
    static final String[] KEYS = {null, "up", "right", "down", "left", "center"};
    /** The key two quick taps on the touchpad send, or null for none. */
    String doubleTapKey;
    long holdMs = 400;
    long repeatMs = 140;
    long doubleTapMs = 250;
    /** Touchpad travel before the first key, and between the keys after it. */
    float slop = 40, step = 90;
    /** The D-pad's circle. */
    float cx, cy, radius;

    // State.
    private boolean tracking;
    private int zone = NONE;
    private long downAt, nextRepeat, lastTick, tapAt;
    private boolean fired, held, pendingTap;
    private float anchorX, anchorY, touchX, touchY;
    private int emitted, lastDirection = NONE;
    private int flash = NONE;
    private long flashAt;

    Gestures(Sink sink) {
        this.sink = sink;
    }

    void down(float x, float y, long now) {
        tracking = false;
        zone = NONE;
        touchX = x;
        touchY = y;
        fired = held = false;
        emitted = 0;
        lastDirection = NONE;
        downAt = lastTick = now;
        if (touchpad) {
            tracking = true;
            anchorX = x;
            anchorY = y;
            return;
        }
        int at = zoneAt(x, y, 1f);
        if (at == NONE) return;
        tracking = true;
        zone = at;
        if (at != CENTER && repeat) {
            emit(at, false, now);
            fired = true;
            nextRepeat = now + holdMs;
        }
    }

    void move(float x, float y, long now) {
        if (!tracking) return;
        touchX = x;
        touchY = y;
        if (!touchpad) {
            if (zoneAt(x, y, RIM_SLACK) != zone) cancel();
            return;
        }
        if (held) return;
        float dx = x - anchorX, dy = y - anchorY;
        float needed = emitted == 0 ? slop : step;
        if (Math.max(Math.abs(dx), Math.abs(dy)) < needed) return;
        int direction = Math.abs(dx) >= Math.abs(dy) ? (dx > 0 ? RIGHT : LEFT) : (dy > 0 ? DOWN : UP);
        anchorX = x;
        anchorY = y;
        emitted++;
        lastDirection = direction;
        emit(direction, false, now);
        nextRepeat = now + holdMs;
    }

    void up(float x, float y, long now) {
        if (!tracking) return;
        tracking = false;
        if (touchpad) {
            if (emitted == 0 && !held) tap(now);
        } else if (!fired && !held) {
            emit(zone, false, now);
        }
        zone = NONE;
    }

    void cancel() {
        tracking = false;
        zone = NONE;
    }

    /** Runs what time brings: repeats, long presses and the single tap a double tap waited for. */
    void tick(long now) {
        long gap = now - lastTick;
        lastTick = now;
        if (tracking && gap > STALE_MS) cancel();
        if (pendingTap && now - tapAt >= doubleTapMs) {
            pendingTap = false;
            emit(CENTER, false, now);
        }
        if (!tracking) return;
        int direction = touchpad ? lastDirection : (zone == CENTER ? NONE : zone);
        boolean moving = touchpad ? emitted > 0 : zone != CENTER;
        if (moving && repeat) {
            if (now >= nextRepeat) {
                emit(direction, false, now);
                nextRepeat = now + repeatMs;
            }
        } else if (!held && !(touchpad && emitted > 0) && now - downAt >= holdMs) {
            held = true;
            emit(touchpad ? CENTER : zone, true, now);
        }
    }

    /** True while {@link #tick} has work to wait for. */
    boolean busy() {
        return tracking || pendingTap;
    }

    boolean touching() {
        return tracking;
    }

    /** The D-pad zone under the finger, for drawing. */
    int pressed() {
        return tracking ? zone : NONE;
    }

    float touchX() {
        return touchX;
    }

    float touchY() {
        return touchY;
    }

    /** The direction or center of the last key sent, for drawing, and when it was sent. */
    int flash() {
        return flash;
    }

    long flashAt() {
        return flashAt;
    }

    int zoneAt(float x, float y, float rim) {
        if (radius <= 0) return NONE;
        float dx = x - cx, dy = y - cy;
        double distance = Math.sqrt(dx * dx + dy * dy);
        if (distance <= radius * CENTER_PART) return CENTER;
        if (distance > radius * rim) return NONE;
        return Math.abs(dx) >= Math.abs(dy) ? (dx > 0 ? RIGHT : LEFT) : (dy > 0 ? DOWN : UP);
    }

    private void tap(long now) {
        if (doubleTapKey == null) {
            emit(CENTER, false, now);
        } else if (pendingTap && now - tapAt < doubleTapMs) {
            pendingTap = false;
            flash = CENTER;
            flashAt = now;
            sink.key(doubleTapKey, false);
        } else {
            pendingTap = true;
            tapAt = now;
        }
    }

    private void emit(int what, boolean longPress, long now) {
        if (what == NONE) return;
        flash = what;
        flashAt = now;
        sink.key(KEYS[what], longPress);
    }
}
