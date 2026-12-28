// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Home Assistant's messages and the checks on what goes into them. */
final class Ha {
    private Ha() {}

    /** A call_service message for an action named {@code domain.service}, or null when the name is not one. */
    static Map<String, Object> call(String action, Map<String, Object> data, String entity) {
        int dot = action == null ? -1 : action.indexOf('.');
        if (dot <= 0 || !action.matches("[a-z0-9_]+\\.[a-z0-9_]+") || !validEntity(entity)) return null;
        Map<String, Object> message = new HashMap<>();
        message.put("type", "call_service");
        message.put("domain", action.substring(0, dot));
        message.put("service", action.substring(dot + 1));
        if (data != null && !data.isEmpty()) message.put("service_data", data);
        message.put("target", Collections.singletonMap("entity_id", entity));
        return message;
    }

    static boolean validEntity(String entity) {
        return entity != null && entity.length() <= 255 && entity.matches("[a-z0-9_]+\\.[a-z0-9_]+");
    }

    static String domain(String entity) {
        return validEntity(entity) ? entity.substring(0, entity.indexOf('.')) : "";
    }

    /** A key name is short text with no control characters. The platform decides what it means. */
    static boolean validKey(String key) {
        return key != null && !key.isEmpty() && key.length() <= 64 && key.chars().noneMatch(c -> c < 0x20);
    }

    static String text(Object value) {
        return value instanceof String ? (String) value : "";
    }
}
