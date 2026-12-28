// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One kind of TV: what its Home Assistant integration calls the keys and which actions send them. The entries are
 * in {@link PlatformTable}, which is generated from tools/platforms.py.
 */
final class Platform {
    /** How long a long press holds the key down, in seconds. */
    static final double HOLD_SECS = 0.8;
    /** The longest text one call sends. */
    static final int MAX_TEXT = 256;

    /** Home Assistant's name for the integration, which is how a TV is recognized. */
    final String integration;
    final String name;
    /** The domain of the entity that takes the keys. */
    final String domain;
    private final String service, field, holdField, countField, delayField, textPrefix, launchService, launchField, powerService, activity;
    private final List<String> onStates;
    private final Map<String, String> keys = new LinkedHashMap<>();
    private final String[][] presets;

    Platform(String integration, String name, String domain, String service, String field, String holdField, String countField,
             String delayField, String textPrefix, String launchService, String launchField, String powerService, String activity,
             String[] onStates, String[][] keys, String[][] presets) {
        this.integration = integration;
        this.name = name;
        this.domain = domain;
        this.service = service;
        this.field = field;
        this.holdField = holdField;
        this.countField = countField;
        this.delayField = delayField;
        this.textPrefix = textPrefix;
        this.launchService = launchService;
        this.launchField = launchField;
        this.powerService = powerService;
        this.activity = activity;
        this.onStates = Collections.unmodifiableList(Arrays.asList(onStates));
        for (String[] key : keys) this.keys.put(key[0], key[1]);
        this.presets = presets;
    }

    /** The platform for an integration, or null when the plugin does not know it. */
    static Platform of(String integration) {
        for (Platform platform : PlatformTable.ALL) if (platform.integration.equals(integration)) return platform;
        return null;
    }

    /**
     * The platform an entity most likely belongs to, going by its domain alone. It stands in until Home Assistant
     * has said which integration the entity comes from, and for good if it never does.
     */
    static Platform guess(String entity) {
        String domain = Ha.domain(entity);
        for (Platform platform : PlatformTable.ALL) if (platform.domain.equals(domain)) return platform;
        return null;
    }

    /** The platform's own name for one of the remote's keys, or null when it has no such key. */
    String key(String name) {
        return keys.get(name);
    }

    /**
     * What a custom button sends: the platform's name for one of the remote's keys, such as home, or else the
     * text itself, which is then the name the TV knows the key by.
     */
    String keyOrRaw(String name) {
        String known = keys.get(name);
        return known != null ? known : Ha.validKey(name) ? name : null;
    }

    boolean takesText() {
        return textPrefix != null;
    }

    /** The message that sends a key by the platform's name for it. A long press is an ordinary one where a key cannot be held. */
    Map<String, Object> keyCall(String entity, String raw, boolean longPress) {
        if (!Ha.validKey(raw)) return null;
        Map<String, Object> data = keyData(raw);
        if (longPress && !holdField.isEmpty()) data.put(holdField, HOLD_SECS);
        return Ha.call(service, data, entity);
    }

    /** The message that types text on the TV, or null where the platform takes none. */
    Map<String, Object> textCall(String entity, String text) {
        if (textPrefix == null || text == null) return null;
        StringBuilder clean = new StringBuilder();
        text.codePoints().filter(c -> c >= 0x20 && c != 0x7f).limit(MAX_TEXT).forEach(clean::appendCodePoint);
        if (clean.length() == 0) return null;
        return Ha.call(service, keyData(textPrefix + clean), entity);
    }

    /** The message that turns the TV on or off, or null where the platform has no such action. */
    Map<String, Object> powerCall(String entity) {
        return powerService.isEmpty() ? null : Ha.call(powerService, null, entity);
    }

    /**
     * What the templates need to draw this platform's keys and send them, as card data. Each key is an action
     * and its data, which a button hands to Home Assistant as they are.
     */
    Map<String, Object> cardData(List<Map<String, Object>> appRows) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        Map<String, Object> all = new LinkedHashMap<>();
        for (Map.Entry<String, String> key : keys.entrySet()) all.put(key.getKey(), action(service, keyData(key.getValue())));
        data.put("keys", all);
        Map<String, Object> longs = new LinkedHashMap<>();
        if (!holdField.isEmpty()) {
            for (String name : PlatformTable.LONG_KEYS) {
                if (!keys.containsKey(name)) continue;
                Map<String, Object> held = keyData(keys.get(name));
                held.put(holdField, 1);
                longs.put(name, action(service, held));
            }
        }
        data.put("long", longs);
        Map<String, Object> bursts = new LinkedHashMap<>();
        if (!countField.isEmpty()) {
            for (String[] burst : PlatformTable.BURST_KEYS) {
                if (!keys.containsKey(burst[0])) continue;
                Map<String, Object> many = keyData(keys.get(burst[0]));
                many.put(countField, Integer.parseInt(burst[1]));
                if (!delayField.isEmpty()) many.put(delayField, Double.parseDouble(burst[2]));
                bursts.put(burst[0], action(service, many));
            }
        }
        data.put("burst", bursts);
        data.put("text", textPrefix != null);
        if (!powerService.isEmpty()) data.put("power", action(powerService, null));
        data.put("apps", apps(appRows));
        if (!activity.isEmpty()) data.put("activity", activity);
        data.put("on", onStates);
        return data;
    }

    /**
     * The rows of the plugin's Apps setting as this platform opens them. A row names one of the platform's
     * presets or holds a link of its own. A preset this platform lacks is left out.
     */
    List<Map<String, Object>> apps(List<Map<String, Object>> rows) {
        List<Map<String, Object>> apps = new ArrayList<>();
        if (launchService.isEmpty() || rows == null) return apps;
        for (Map<String, Object> row : rows) {
            if (apps.size() >= PlatformTable.MAX_APPS) break;
            String app = Ha.text(row.get("app")), label = Ha.text(row.get("label")).trim(), icon = Ha.text(row.get("icon"));
            String link, fallbackLabel, fallbackIcon;
            List<String> ids = new ArrayList<>();
            if (PlatformTable.CUSTOM_APP.equals(app)) {
                link = Ha.text(row.get("link")).trim();
                fallbackLabel = "App";
                fallbackIcon = "mdi:apps";
            } else {
                String[] preset = preset(app);
                if (preset == null) continue;
                link = preset[1];
                fallbackLabel = preset[0];
                fallbackIcon = preset[3];
                if (!preset[2].isEmpty()) ids.add(preset[2]);
            }
            if (link.isEmpty() || link.length() > 512) continue;
            if (!ids.contains(link)) ids.add(link);
            String tv = Ha.text(row.get("tv"));
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("label", label.isEmpty() ? fallbackLabel : label);
            entry.put("icon", icon.startsWith("mdi:") ? icon : fallbackIcon);
            entry.put("service", launchService);
            entry.put("data", Collections.singletonMap(launchField, link));
            // What the TV reports while the app is on screen: its ID or the link that opened it.
            entry.put("ids", ids);
            entry.put("tv", Ha.validEntity(tv) ? tv : "");
            apps.add(entry);
        }
        return apps;
    }

    private String[] preset(String name) {
        for (String[] preset : presets) if (preset[0].equals(name)) return preset;
        return null;
    }

    private Map<String, Object> keyData(String raw) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put(field, raw);
        return data;
    }

    private static Map<String, Object> action(String service, Map<String, Object> data) {
        Map<String, Object> action = new LinkedHashMap<>();
        action.put("service", service);
        if (data != null) action.put("data", data);
        return action;
    }
}
