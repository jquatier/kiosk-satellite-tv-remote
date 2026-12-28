// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Reads the colors a card template hands the renderer, as ARGB. It has no Android types. */
final class Colors {
    private static final Map<String, Integer> NAMES = new HashMap<>();

    static {
        // Home Assistant's color names, as its card color picker offers them.
        String[] names = {"red", "pink", "purple", "deep-purple", "indigo", "blue", "light-blue", "cyan", "teal", "green",
            "light-green", "lime", "yellow", "amber", "orange", "deep-orange", "brown", "light-grey", "grey", "dark-grey",
            "blue-grey", "black", "white"};
        int[] values = {0xf44336, 0xe91e63, 0x926bc7, 0x6e41ab, 0x3f51b5, 0x2196f3, 0x03a9f4, 0x00bcd4, 0x009688, 0x4caf50,
            0x8bc34a, 0xcddc39, 0xffeb3b, 0xffc107, 0xff9800, 0xff6f22, 0x795548, 0xbdbdbd, 0x9e9e9e, 0x606060,
            0x607d8b, 0x000000, 0xffffff};
        for (int i = 0; i < names.length; i++) NAMES.put(names[i], 0xff000000 | values[i]);
    }

    private Colors() {}

    /** The color as ARGB, or {@code fallback} when the value is no color this reads. */
    static int parse(Object value, int fallback) {
        Integer color = parse(value);
        return color == null ? fallback : color;
    }

    /** {@code #rgb}, {@code #rrggbb}, {@code #rrggbbaa}, {@code rgb()}, {@code rgba()}, a color name or an ARGB number. */
    static Integer parse(Object value) {
        if (value instanceof Number) {
            long number = ((Number) value).longValue();
            // A number without alpha is an opaque RGB color.
            return (int) (number >= 0 && number <= 0xffffff ? 0xff000000L | number : number);
        }
        if (!(value instanceof String)) return null;
        String text = ((String) value).trim().toLowerCase(Locale.ROOT);
        try {
            if (text.startsWith("#")) return hex(text.substring(1));
            if (text.startsWith("rgb")) return rgb(text);
        } catch (RuntimeException error) {
            return null;
        }
        return NAMES.get(text.replace('_', '-').replace("gray", "grey"));
    }

    static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 0xff) * Math.max(0f, Math.min(1f, alpha)));
        return (a << 24) | (color & 0xffffff);
    }

    /** A color part of the way from {@code a} to {@code b}. */
    static int mix(int a, int b, float t) {
        int result = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int from = (a >>> shift) & 0xff, to = (b >>> shift) & 0xff;
            result |= (Math.round(from + (to - from) * t) & 0xff) << shift;
        }
        return result;
    }

    private static Integer hex(String digits) {
        if (digits.length() == 3) {
            StringBuilder wide = new StringBuilder();
            for (char c : digits.toCharArray()) wide.append(c).append(c);
            digits = wide.toString();
        }
        if (digits.length() == 6) return 0xff000000 | Integer.parseInt(digits, 16);
        if (digits.length() != 8) return null;
        long rgba = Long.parseLong(digits, 16);
        return (int) (((rgba & 0xff) << 24) | (rgba >>> 8));
    }

    private static Integer rgb(String text) {
        int open = text.indexOf('('), close = text.lastIndexOf(')');
        if (open < 0 || close < open) return null;
        String[] parts = text.substring(open + 1, close).split("[,/\\s]+");
        int count = 0;
        float[] values = new float[4];
        for (String part : parts) {
            if (part.isEmpty()) continue;
            if (count == 4) return null;
            boolean percent = part.endsWith("%");
            float number = Float.parseFloat(percent ? part.substring(0, part.length() - 1) : part);
            values[count] = percent ? number / 100f * (count == 3 ? 1f : 255f) : number;
            count++;
        }
        if (count < 3) return null;
        int alpha = count == 4 ? Math.round(Math.max(0f, Math.min(1f, values[3])) * 255) : 255;
        return (alpha << 24) | (channel(values[0]) << 16) | (channel(values[1]) << 8) | channel(values[2]);
    }

    private static int channel(float value) {
        return Math.max(0, Math.min(255, Math.round(value)));
    }
}
