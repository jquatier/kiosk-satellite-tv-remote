// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * Sends keys to a TV with its platform's action, such as {@code remote.send_command}, and keeps Home Assistant's
 * connection open for the TVs on screen. Every host call runs on this class's own thread, so a slow call never holds up a frame.
 */
final class KeySender {
    /** Repeats are dropped while this many keys wait for Home Assistant, so a slow link does not queue them up. */
    static final int MAX_PENDING = 4;

    private final PluginHost host;
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "tv-remote-keys");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicInteger pending = new AtomicInteger();
    private final AtomicBoolean failing = new AtomicBoolean();
    /** How many navigation pads show each remote. Touched only on the worker. */
    private final Map<String, Integer> watched = new HashMap<>();

    KeySender(PluginHost host) {
        this.host = host;
    }

    /** Sends one key by the platform's name for it. Returns false when it was dropped. */
    boolean send(String entity, Platform platform, String key, boolean longPress) {
        return platform != null && post(platform.keyCall(entity, key, longPress));
    }

    /** Sends a message to Home Assistant. Returns false when there was none or it was dropped. */
    boolean post(Map<String, Object> message) {
        if (message == null) return false;
        if (pending.get() >= MAX_PENDING) return false;
        pending.incrementAndGet();
        return run(() -> {
            try {
                host.haCall(message, (ok, result, error) -> {
                    pending.decrementAndGet();
                    report(ok, error);
                });
            } catch (RuntimeException error) {
                pending.decrementAndGet();
                report(false, error.getMessage());
            }
        }, pending::decrementAndGet);
    }

    /**
     * Follows a remote while a navigation pad shows it. The shared connection closes after a minute with nothing
     * to carry, and the subscription keeps it open so the first key is not late.
     */
    void watch(String entity) {
        if (!Ha.validEntity(entity)) return;
        run(() -> {
            int count = watched.containsKey(entity) ? watched.get(entity) : 0;
            // A plugin follows at most 16 entities.
            if (count == 0 && watched.size() >= 16) return;
            watched.put(entity, count + 1);
            if (count == 0) quietly(() -> host.subscribe("ha.entity." + entity));
        }, null);
    }

    void unwatch(String entity) {
        if (!Ha.validEntity(entity)) return;
        run(() -> {
            Integer count = watched.get(entity);
            if (count == null) return;
            if (count > 1) {
                watched.put(entity, count - 1);
            } else {
                watched.remove(entity);
                quietly(() -> host.unsubscribe("ha.entity." + entity));
            }
        }, null);
    }

    void shutdown() {
        worker.shutdownNow();
    }

    int pending() {
        return pending.get();
    }

    private boolean run(Runnable task, Runnable rejected) {
        try {
            worker.execute(task);
            return true;
        } catch (RejectedExecutionException stopped) {
            if (rejected != null) rejected.run();
            return false;
        }
    }

    /** Shows a failure on the plugin's page once, and clears it with the next key that gets through. */
    private void report(boolean ok, String error) {
        if (ok ? failing.compareAndSet(true, false) : failing.compareAndSet(false, true)) {
            quietly(() -> host.status(ok ? "Keys are getting through again." : "A key did not reach the TV: " + error, !ok));
        }
    }

    private static void quietly(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException ignored) {
            // The host is gone or this release lacks the call. Neither stops the remote.
        }
    }
}
