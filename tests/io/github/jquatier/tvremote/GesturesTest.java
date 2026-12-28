// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.ArrayList;
import java.util.List;

/** Checks the navigation pad's gestures without a device. */
public final class GesturesTest {
    private static final List<String> keys = new ArrayList<>();

    private static Gestures dpad() {
        keys.clear();
        Gestures g = new Gestures((key, longPress) -> keys.add(longPress ? key + "!" : key));
        g.cx = 100;
        g.cy = 100;
        g.radius = 100;
        return g;
    }

    private static Gestures touchpad() {
        Gestures g = dpad();
        g.touchpad = true;
        g.slop = 20;
        g.step = 50;
        return g;
    }

    private static void expect(String... wanted) {
        assert keys.equals(java.util.Arrays.asList(wanted)) : "Expected " + java.util.Arrays.asList(wanted) + " but got " + keys;
    }

    public static void main(String[] args) {
        zones();
        dpadTapAndRepeat();
        dpadSlideOffEndsThePress();
        dpadCenter();
        dpadLongPressMode();
        staleTouchIsDropped();
        touchpadTapAndHold();
        touchpadSwipeStepsAndRepeat();
        touchpadLongModeDoesNotRepeat();
        touchpadDoubleTap();
        System.out.println("GesturesTest passed");
    }

    static void zones() {
        Gestures g = dpad();
        assert g.zoneAt(100, 100, 1f) == Gestures.CENTER;
        assert g.zoneAt(100, 20, 1f) == Gestures.UP;
        assert g.zoneAt(180, 100, 1f) == Gestures.RIGHT;
        assert g.zoneAt(100, 180, 1f) == Gestures.DOWN;
        assert g.zoneAt(20, 100, 1f) == Gestures.LEFT;
        // The corners of the surface are outside the circle.
        assert g.zoneAt(5, 5, 1f) == Gestures.NONE;
        g.down(5, 5, 0);
        g.up(5, 5, 50);
        assert !g.busy();
        expect();
    }

    static void dpadTapAndRepeat() {
        Gestures g = dpad();
        g.down(100, 20, 0);
        expect("up");
        assert g.pressed() == Gestures.UP && g.busy();
        g.tick(100);
        g.tick(399);
        expect("up");
        g.tick(400);
        g.tick(450);
        expect("up", "up");
        g.tick(540);
        g.tick(680);
        expect("up", "up", "up", "up");
        g.up(100, 20, 700);
        g.tick(2000);
        expect("up", "up", "up", "up");
        assert !g.busy() && g.pressed() == Gestures.NONE;
    }

    static void dpadSlideOffEndsThePress() {
        Gestures g = dpad();
        g.down(180, 100, 0);
        g.move(100, 180, 100);
        assert !g.busy();
        g.tick(1000);
        g.up(100, 180, 1100);
        expect("right");
        // A little past the rim still holds the direction.
        g = dpad();
        g.down(190, 100, 0);
        g.move(215, 100, 50);
        assert g.busy();
    }

    static void dpadCenter() {
        Gestures g = dpad();
        g.down(100, 100, 0);
        expect();
        g.up(100, 100, 120);
        expect("center");
        g = dpad();
        g.down(100, 100, 0);
        g.tick(399);
        expect();
        g.tick(400);
        g.tick(900);
        g.up(100, 100, 1000);
        expect("center!");
    }

    static void dpadLongPressMode() {
        Gestures g = dpad();
        g.repeat = false;
        g.down(20, 100, 0);
        expect();
        g.up(20, 100, 100);
        expect("left");
        g = dpad();
        g.repeat = false;
        g.down(20, 100, 0);
        g.tick(500);
        g.tick(1500);
        g.up(20, 100, 1600);
        expect("left!");
    }

    static void staleTouchIsDropped() {
        Gestures g = dpad();
        g.down(100, 180, 0);
        g.tick(100);
        // The card was hidden with the finger down: no frames, then one much later.
        g.tick(5000);
        expect("down");
        assert !g.busy();
    }

    static void touchpadTapAndHold() {
        Gestures g = touchpad();
        g.down(30, 30, 0);
        g.move(38, 35, 40);
        g.up(38, 35, 90);
        expect("center");
        assert !g.busy();
        g = touchpad();
        g.down(30, 30, 0);
        g.tick(400);
        g.move(90, 30, 500);
        g.up(90, 30, 600);
        expect("center!");
    }

    static void touchpadSwipeStepsAndRepeat() {
        Gestures g = touchpad();
        g.down(100, 100, 0);
        g.move(110, 100, 10);
        expect();
        g.move(125, 104, 20);
        expect("right");
        // The next key needs a whole step from where the last one was sent.
        g.move(160, 104, 40);
        expect("right");
        g.move(176, 104, 60);
        expect("right", "right");
        // Turning sends the new direction.
        g.move(176, 40, 80);
        expect("right", "right", "up");
        // Resting repeats the last direction.
        g.tick(300);
        expect("right", "right", "up");
        g.tick(480);
        g.tick(620);
        expect("right", "right", "up", "up", "up");
        g.up(176, 40, 700);
        g.tick(1500);
        expect("right", "right", "up", "up", "up");
    }

    static void touchpadLongModeDoesNotRepeat() {
        Gestures g = touchpad();
        g.repeat = false;
        g.down(100, 100, 0);
        g.move(100, 130, 20);
        g.tick(600);
        g.tick(1200);
        g.up(100, 130, 1300);
        expect("down");
    }

    static void touchpadDoubleTap() {
        Gestures g = touchpad();
        g.doubleTapKey = "BACK";
        g.down(50, 50, 0);
        g.up(50, 50, 60);
        expect();
        assert g.busy();
        g.down(52, 50, 150);
        g.up(52, 50, 200);
        expect("BACK");
        assert !g.busy();
        // A single tap sends the center key once the double tap window has passed.
        g = touchpad();
        g.doubleTapKey = "BACK";
        g.down(50, 50, 0);
        g.up(50, 50, 60);
        g.tick(200);
        expect();
        g.tick(310);
        expect("center");
        assert !g.busy();
    }
}
