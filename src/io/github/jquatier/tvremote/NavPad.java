// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import java.util.Map;
import me.jxl.kiosk.plugins.CardRenderer;
import me.jxl.kiosk.plugins.CardSurface;

/**
 * Draws the navigation pad of one TV Remote card or of the full-screen remote, as a D-pad or a touchpad, and sends the keys its touches make.
 * Every callback runs on the plugin's render thread.
 */
final class NavPad implements CardRenderer {
    /** How long a sent key stays lit. */
    private static final long FLASH_MS = 180;

    private final KeySender sender;
    private final Tvs tvs;
    private final Tuning tuning;
    private final Gestures gestures;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();

    private String entity = "";
    private Integer background;
    private int box, foreground, muted, accent;

    NavPad(CardSurface surface, Map<String, Object> args, KeySender sender, Tvs tvs, Tuning tuning) {
        this.sender = sender;
        this.tvs = tvs;
        this.tuning = tuning;
        this.gestures = new Gestures(this::send);
        read(args);
        layout(surface);
    }

    @Override public void onArgs(CardSurface surface, Map<String, Object> args) {
        read(args);
        layout(surface);
        surface.requestFrame();
    }

    @Override public void onResize(CardSurface surface, int width, int height) {
        layout(surface);
    }

    @Override public void onTouch(CardSurface surface, int action, float x, float y) {
        long now = now();
        apply(surface);
        if (action == CardSurface.TOUCH_DOWN) gestures.down(x, y, now);
        else if (action == CardSurface.TOUCH_MOVE) gestures.move(x, y, now);
        else if (action == CardSurface.TOUCH_UP) gestures.up(x, y, now);
        else gestures.cancel();
        surface.requestFrame();
    }

    @Override public void onFrame(CardSurface surface, long frameTimeNanos) {
        long now = now();
        gestures.tick(now);
        Canvas canvas = surface.lockCanvas();
        if (canvas != null) {
            try {
                draw(canvas, surface, now);
            } finally {
                surface.unlockCanvasAndPost(canvas);
            }
        }
        // Frames run only while a touch, a repeat or a highlight is going.
        if (gestures.busy() || now - gestures.flashAt() < FLASH_MS) surface.requestFrame();
    }

    @Override public void onDestroy() {
        gestures.cancel();
        sender.unwatch(entity);
    }

    /** Sends one of the remote's keys as the TV's platform names it. A TV without that key gets nothing. */
    private void send(String key, boolean longPress) {
        Platform platform = tvs.platform(entity);
        String raw = platform == null ? null : platform.key(key);
        if (raw != null) sender.send(entity, platform, raw, longPress);
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    private void read(Map<String, Object> args) {
        String next = Ha.text(args.get("entity"));
        if (!next.equals(entity)) {
            sender.unwatch(entity);
            sender.watch(next);
        }
        entity = next;
        gestures.touchpad = "touchpad".equals(args.get("mode"));
        gestures.repeat = !"long".equals(args.get("hold"));
        gestures.doubleTapKey = doubleTap(args.get("double_tap"));

        boolean dark = !Boolean.FALSE.equals(args.get("dark"));
        foreground = Colors.parse(args.get("fg"), dark ? 0xffe8eaed : 0xff1f2328);
        muted = Colors.parse(args.get("muted"), Colors.withAlpha(foreground, 0.55f));
        box = Colors.parse(args.get("box"), dark ? 0xff2a2d33 : 0xffe9ebef);
        accent = Colors.parse(args.get("accent"), 0xff03a9f4);
        // An opaque card color is painted, so the pad looks right even where the surface cannot be see-through.
        Integer card = Colors.parse(args.get("bg"));
        background = card != null && (card >>> 24) == 0xff ? card : null;
    }

    /** The key two taps send, by the remote's name for it. Cards from before 0.4 stored Android TV's own names. */
    static String doubleTap(Object value) {
        if ("back".equals(value) || "BACK".equals(value)) return "back";
        if ("play_pause".equals(value) || "MEDIA_PLAY_PAUSE".equals(value)) return "play_pause";
        return null;
    }

    /** Places the D-pad's circle and sizes the touchpad's steps for this surface. */
    private void layout(CardSurface surface) {
        float density = surface.density() > 0 ? surface.density() : 1f;
        gestures.cx = surface.width() / 2f;
        gestures.cy = surface.height() / 2f;
        gestures.radius = Math.max(0f, Math.min(surface.width(), surface.height()) / 2f - 4f * density);
        apply(surface);
    }

    private void apply(CardSurface surface) {
        float density = surface.density() > 0 ? surface.density() : 1f;
        gestures.holdMs = tuning.holdMs;
        gestures.repeatMs = tuning.repeatMs;
        gestures.slop = 22f * density * tuning.travel;
        gestures.step = 52f * density * tuning.travel;
    }

    private void draw(Canvas canvas, CardSurface surface, long now) {
        if (background != null) canvas.drawColor(background);
        else canvas.drawColor(0, PorterDuff.Mode.CLEAR);
        float density = surface.density() > 0 ? surface.density() : 1f;
        float lit = Math.max(0f, 1f - (now - gestures.flashAt()) / (float) FLASH_MS);
        if (gestures.touchpad) drawTouchpad(canvas, surface, density, lit);
        else drawDpad(canvas, density, lit);
    }

    private void drawDpad(Canvas canvas, float density, float lit) {
        float cx = gestures.cx, cy = gestures.cy, r = gestures.radius;
        if (r <= 0) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(box);
        canvas.drawCircle(cx, cy, r, paint);

        int pressed = gestures.pressed();
        int shown = pressed != Gestures.NONE ? pressed : (lit > 0 ? gestures.flash() : Gestures.NONE);
        float strength = pressed != Gestures.NONE ? 1f : lit;
        if (shown >= Gestures.UP && shown <= Gestures.LEFT) {
            // Canvas angles run clockwise from 3 o'clock.
            float start = shown == Gestures.RIGHT ? -45 : shown == Gestures.DOWN ? 45 : shown == Gestures.LEFT ? 135 : 225;
            rect.set(cx - r, cy - r, cx + r, cy + r);
            paint.setColor(Colors.withAlpha(accent, 0.30f * strength));
            canvas.drawArc(rect, start, 90, true, paint);
        }

        float inner = r * Gestures.CENTER_PART;
        paint.setColor(Colors.mix(box, foreground, 0.10f));
        canvas.drawCircle(cx, cy, inner, paint);
        if (shown == Gestures.CENTER) {
            paint.setColor(Colors.withAlpha(accent, 0.45f * strength));
            canvas.drawCircle(cx, cy, inner, paint);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(density);
        paint.setColor(Colors.withAlpha(foreground, 0.12f));
        canvas.drawCircle(cx, cy, inner, paint);

        float reach = r * (1f + Gestures.CENTER_PART) / 2f, size = Math.min(r * 0.11f, 14f * density);
        for (int direction = Gestures.UP; direction <= Gestures.LEFT; direction++) {
            chevron(canvas, cx, cy, reach, size, direction, shown == direction ? Colors.mix(foreground, accent, strength) : foreground, density);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(foreground);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setFakeBoldText(true);
        paint.setTextSize(Math.min(inner * 0.5f, 20f * density));
        canvas.drawText("OK", cx, cy - (paint.ascent() + paint.descent()) / 2f, paint);
        paint.setFakeBoldText(false);
    }

    private void drawTouchpad(Canvas canvas, CardSurface surface, float density, float lit) {
        float inset = 2f * density, w = surface.width(), h = surface.height();
        rect.set(inset, inset, w - inset, h - inset);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(box);
        canvas.drawRoundRect(rect, 18f * density, 18f * density, paint);

        float cx = w / 2f, cy = h / 2f, size = 9f * density, edge = 22f * density;
        int flash = lit > 0 ? gestures.flash() : Gestures.NONE;
        for (int direction = Gestures.UP; direction <= Gestures.LEFT; direction++) {
            boolean vertical = direction == Gestures.UP || direction == Gestures.DOWN;
            float reach = (vertical ? h : w) / 2f - edge;
            int color = flash == direction ? Colors.mix(muted, accent, lit) : Colors.withAlpha(muted, 0.6f);
            chevron(canvas, cx, cy, reach, size, direction, color, density);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(flash == Gestures.CENTER ? Colors.mix(muted, accent, lit) : Colors.withAlpha(muted, 0.6f));
        canvas.drawCircle(cx, cy, (flash == Gestures.CENTER ? 5f + 3f * lit : 5f) * density, paint);

        if (gestures.touching()) {
            paint.setColor(Colors.withAlpha(accent, 0.28f));
            canvas.drawCircle(gestures.touchX(), gestures.touchY(), 26f * density, paint);
        }
    }

    /** A chevron {@code reach} from the center, pointing away from it. */
    private void chevron(Canvas canvas, float cx, float cy, float reach, float size, int direction, int color, float density) {
        float ux = direction == Gestures.RIGHT ? 1 : direction == Gestures.LEFT ? -1 : 0;
        float uy = direction == Gestures.DOWN ? 1 : direction == Gestures.UP ? -1 : 0;
        float tipX = cx + ux * (reach + size / 2f), tipY = cy + uy * (reach + size / 2f);
        // The two arms run back from the tip, to either side of the direction.
        float backX = -ux * size, backY = -uy * size, sideX = -uy * size, sideY = ux * size;
        path.reset();
        path.moveTo(tipX + backX + sideX, tipY + backY + sideY);
        path.lineTo(tipX, tipY);
        path.lineTo(tipX + backX - sideX, tipY + backY - sideY);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.6f * density);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setColor(color);
        canvas.drawPath(path, paint);
    }
}
