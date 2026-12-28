// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.List;
import java.util.Map;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * TV Remote: a native dashboard card and a full-screen view that control a TV through Home Assistant.
 *
 * <p>The buttons are template blocks that call Home Assistant themselves, with the actions this code publishes
 * for the TV's platform. This code also draws the navigation pad, which needs raw touches for swipes and for
 * repeating a held direction, and runs the commands that take text or a key by name.
 */
public final class TvRemotePlugin implements KioskPlugin {
    static final String RENDERER = "navpad";

    private final Tuning tuning = new Tuning();
    private PluginHost host;
    private KeySender sender;
    private Tvs tvs;

    @Override public void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        tuning.read(settings);
        KeySender keys = new KeySender(host);
        Tvs known = new Tvs(host);
        sender = keys;
        tvs = known;
        host.publishCardRenderer(RENDERER, (surface, args) -> new NavPad(surface, args, keys, known, tuning));
        known.configure(settings);
        known.start();
    }

    @Override public void configure(Map<String, Object> settings) {
        tuning.read(settings);
        if (tvs != null) tvs.configure(settings);
    }

    /**
     * Runs a command. {@code key} and {@code text} come from a card or the view as a dashboard link, with the TV
     * and what to send as arguments. The rest come from gestures and shortcuts and go to the plugin's own TV.
     */
    @Override public void execute(String command, Map<String, Object> arguments) {
        if (sender == null || tvs == null) return;
        Object list = arguments == null ? null : arguments.get("args");
        String first = argument(list, 0), second = argument(list, 1);
        if ("key".equals(command) || "text".equals(command)) {
            // A gesture or a shortcut runs these without arguments, and there is nothing to send then.
            if (first.isEmpty() || second.isEmpty()) return;
            // The arguments are whatever a dashboard's author typed. Only a TV's entity is sent anything.
            Platform platform = tvs.platform(first);
            if (platform == null) {
                fail(first + " is no TV that TV Remote can control.");
            } else if ("text".equals(command)) {
                if (!sender.post(platform.textCall(first, second))) fail("The text could not be sent.");
            } else {
                String key = platform.keyOrRaw(second);
                if (key == null || !sender.send(first, platform, key, false)) fail("The key " + second + " could not be sent.");
            }
            return;
        }
        for (String[] quick : PlatformTable.QUICK_COMMANDS) {
            if (!quick[0].equals(command)) continue;
            String tv = tvs.defaultTv();
            Platform platform = tvs.platform(tv);
            if (platform == null) {
                fail("Pick a TV under Full-screen remote in this plugin's settings.");
            } else if (quick[1] == null) {
                sender.post(platform.powerCall(tv));
            } else {
                String key = platform.key(quick[1]);
                if (key != null) sender.send(tv, platform, key, false);
            }
            return;
        }
    }

    @Override public void onEvent(String event, Map<String, Object> payload) {
        if (tvs == null) return;
        if ("ks.cards.settings".equals(event)) {
            tvs.readCards();
        } else if ("settings.button".equals(event)) {
            if (payload != null && "checkTvs".equals(payload.get("id")) && payload.get("run") instanceof String) tvs.check((String) payload.get("run"));
        } else if (event != null && event.startsWith("ks.ha.entity.")) {
            // TVs are followed to keep the connection open. A report from one also means Home Assistant answers.
            Object status = payload == null ? null : payload.get("status");
            if ("available".equals(status) || "unavailable".equals(status) || "unknown".equals(status)) tvs.reachable();
        }
    }

    @Override public void stop() {
        if (tvs != null) tvs.stop();
        if (sender != null) sender.shutdown();
        tvs = null;
        sender = null;
        host = null;
    }

    private static String argument(Object list, int index) {
        if (!(list instanceof List) || ((List<?>) list).size() <= index) return "";
        Object value = ((List<?>) list).get(index);
        return value instanceof String ? (String) value : "";
    }

    private void fail(String message) {
        try {
            if (host != null) host.status(message, true);
        } catch (RuntimeException ignored) {
            // The host is gone.
        }
    }
}
