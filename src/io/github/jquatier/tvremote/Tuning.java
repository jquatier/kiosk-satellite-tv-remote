// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.Map;

/** The plugin's own settings, shared by every navigation pad. Written by the plugin's worker, read by the render thread. */
final class Tuning {
    volatile long holdMs = 400;
    volatile long repeatMs = 140;
    /** Scales the touchpad's travel: above 1 a finger travels farther for each step. */
    volatile float travel = 1f;

    void read(Map<String, Object> settings) {
        holdMs = number(settings.get("holdMs"), 400, 200, 1000);
        repeatMs = number(settings.get("repeatMs"), 140, 80, 400);
        Object sensitivity = settings.get("sensitivity");
        travel = "Low".equals(sensitivity) ? 1.4f : "High".equals(sensitivity) ? 0.7f : 1f;
    }

    private static long number(Object value, long fallback, long min, long max) {
        if (!(value instanceof Number)) return fallback;
        return Math.max(min, Math.min(max, ((Number) value).longValue()));
    }
}
