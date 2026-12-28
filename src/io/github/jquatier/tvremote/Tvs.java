// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import me.jxl.kiosk.plugins.PluginHost;

/**
 * The TVs on this kiosk: the ones its TV Remote cards name and the one in the plugin's settings. For each it asks
 * Home Assistant which integration the entity comes from, and publishes what the templates need to draw that
 * platform's keys as the card data {@code tv}.
 *
 * <p>Until Home Assistant answers, and if it never does, a TV counts as the platform its entity's domain suggests,
 * so the remote works without the answer.
 */
final class Tvs {
    /** The card data the templates read as data.tv. */
    static final String DATA_KEY = "tv";
    /** The key of the TV Remote card in the manifest. */
    static final String CARD_KEY = "remote";
    /** Kiosk Satellite takes ten changes of card data a second. Changes closer together than this wait for the next. */
    static final long PUBLISH_GAP_MS = 150;
    /** A lookup that failed is tried again no sooner than this. */
    static final long RETRY_MS = 15_000;
    /** A published map holds 256 entries under keys of up to 64 characters. */
    private static final int MAX_TVS = 64, MAX_ID = 64;

    private final PluginHost host;
    /** Each TV's platform, for the threads that send keys. A TV of an integration the plugin does not know has none. */
    private final Map<String, Platform> platforms = new ConcurrentHashMap<>();
    /** The integration Home Assistant named for each entity. */
    private final Map<String, String> integrations = new HashMap<>();
    private final Set<String> looking = new HashSet<>();
    private final Map<String, Long> failedAt = new HashMap<>();
    /** Why the last lookup of an entity failed. */
    private final Map<String, String> errors = new HashMap<>();
    /** The run of the Check TVs button that waits for its report, or null. */
    private String checkRun;
    private boolean checkAwaitsCards;
    private List<String> cardTvs = new ArrayList<>();
    private List<Map<String, Object>> apps = new ArrayList<>();
    private String viewTv = "";
    private volatile String defaultTv = "";
    private Map<String, Object> published;
    private long publishedAt;
    private boolean stopped;

    Tvs(PluginHost host) {
        this.host = host;
    }

    /** Reads the plugin's settings, then publishes what follows from them. */
    @SuppressWarnings("unchecked")
    synchronized void configure(Map<String, Object> settings) {
        viewTv = Ha.text(settings.get("viewTv"));
        if (!Ha.validEntity(viewTv)) viewTv = "";
        List<Map<String, Object>> rows = new ArrayList<>();
        Object list = settings.get("apps");
        if (list instanceof List) {
            for (Object row : (List<?>) list) if (row instanceof Map) rows.add((Map<String, Object>) row);
        }
        apps = rows;
        refresh();
    }

    /** Follows the cards on this kiosk's dashboards, to know which TVs they name. */
    void start() {
        try {
            host.subscribe("cards.settings");
        } catch (RuntimeException unavailable) {
            // Without it the cards are read once, which is enough until one is set to another TV.
        }
        readCards();
    }

    synchronized void stop() {
        stopped = true;
    }

    /** Reads which TVs the cards name. Called at the start and whenever a card is added, removed or changed. */
    void readCards() {
        try {
            host.executeCommand("getCardSettings", Collections.emptyMap(), (ok, data, error) -> cards(ok ? data : null));
        } catch (RuntimeException unavailable) {
            // The TV in the plugin's settings still works.
            cards(null);
        }
    }

    /**
     * Answers the Check TVs button: reads the cards again, asks again about each TV Home Assistant did not answer
     * for, and reports every TV with what it turned out to be.
     */
    synchronized void check(String run) {
        if (stopped || run == null) return;
        checkRun = run;
        checkAwaitsCards = true;
        failedAt.clear();
        result(run, "running", "Asking Home Assistant about each TV.");
        readCards();
    }

    private synchronized void cards(Object data) {
        checkAwaitsCards = false;
        // Without an answer the cards count as they were.
        if (data == null) {
            refresh();
            return;
        }
        List<String> tvs = new ArrayList<>();
        Object cards = data instanceof Map ? ((Map<?, ?>) data).get("cards") : null;
        Object remotes = cards instanceof Map ? ((Map<?, ?>) cards).get(CARD_KEY) : null;
        if (remotes instanceof List) {
            for (Object card : (List<?>) remotes) {
                String entity = card instanceof Map ? Ha.text(((Map<?, ?>) card).get("entity")) : "";
                if (Ha.validEntity(entity) && !tvs.contains(entity)) tvs.add(entity);
            }
        }
        cardTvs = tvs;
        refresh();
    }

    /** The TV's platform, or null for an entity that is no TV the plugin can control. Safe from any thread. */
    Platform platform(String entity) {
        if (!Ha.validEntity(entity)) return null;
        Platform known = platforms.get(entity);
        if (known != null) return known;
        // A TV the cards have not been read for yet, or one a dashboard link names.
        synchronized (this) {
            return integrations.containsKey(entity) ? null : Platform.guess(entity);
        }
    }

    /** The TV the full-screen remote and the plugin's own commands control: the one in the settings, else a card's. */
    String defaultTv() {
        return defaultTv;
    }

    /** Home Assistant reported on a TV, so it can be reached: a good time to ask again what a TV is. */
    synchronized void reachable() {
        if (!failedAt.isEmpty()) refresh();
    }

    /** Every TV the plugin has a use for, the one in the settings first. */
    private List<String> wanted() {
        Set<String> tvs = new LinkedHashSet<>();
        if (!viewTv.isEmpty()) tvs.add(viewTv);
        tvs.addAll(cardTvs);
        for (Map<String, Object> app : apps) {
            String tv = Ha.text(app.get("tv"));
            if (Ha.validEntity(tv)) tvs.add(tv);
        }
        List<String> list = new ArrayList<>();
        for (String tv : tvs) if (tv.length() <= MAX_ID && list.size() < MAX_TVS) list.add(tv);
        return list;
    }

    /** Looks up the TVs not yet known and publishes the rest as it stands. */
    private void refresh() {
        if (stopped) return;
        List<String> tvs = wanted();
        long now = System.currentTimeMillis();
        for (String tv : tvs) {
            if (integrations.containsKey(tv) || looking.contains(tv)) continue;
            Long failed = failedAt.get(tv);
            if (failed != null && now - failed < RETRY_MS) continue;
            lookUp(tv);
        }
        platforms.keySet().retainAll(tvs);
        for (String tv : tvs) {
            Platform platform = integrations.containsKey(tv) ? Platform.of(integrations.get(tv)) : Platform.guess(tv);
            if (platform != null) platforms.put(tv, platform);
            else platforms.remove(tv);
        }
        defaultTv = !viewTv.isEmpty() ? viewTv : cardTvs.isEmpty() ? "" : cardTvs.get(0);
        publish(tvs, looking.isEmpty());
        if (checkRun != null && !checkAwaitsCards && looking.isEmpty()) {
            String run = checkRun;
            checkRun = null;
            report(run, tvs);
        }
    }

    /** One line for each TV: its platform, or why the remote cannot control it. */
    private void report(String run, List<String> tvs) {
        if (tvs.isEmpty()) {
            result(run, "error", "No TV yet. Add a TV Remote card to a dashboard and pick its TV, or pick one under Full-screen remote.");
            return;
        }
        StringBuilder lines = new StringBuilder();
        boolean good = true;
        for (String tv : tvs) {
            Platform platform = platforms.get(tv);
            String integration = integrations.get(tv);
            String line;
            if (integration != null && platform != null) {
                line = platform.name;
            } else if (integration != null) {
                line = "the " + integration + " integration is not supported yet";
                good = false;
            } else {
                String error = errors.get(tv);
                line = "Home Assistant did not say what it is" + (error == null || error.isEmpty() ? "" : " (" + error + ")")
                    + (platform != null ? ". Treated as " + platform.name : ". Nothing is sent to it");
                good = false;
            }
            if (lines.length() > 0) lines.append('\n');
            lines.append(tv).append(": ").append(line);
        }
        result(run, good ? "success" : "error", lines.length() > 1000 ? lines.substring(0, 1000) : lines.toString());
    }

    private void result(String run, String state, String message) {
        try {
            host.setupResult(run, state, message);
        } catch (RuntimeException | LinkageError unavailable) {
            // A release without settings buttons never sends the press either.
        }
    }

    /** Asks Home Assistant's entity registry which integration an entity comes from. */
    private void lookUp(String entity) {
        Map<String, Object> message = new HashMap<>();
        message.put("type", "config/entity_registry/get");
        message.put("entity_id", entity);
        looking.add(entity);
        try {
            host.haCall(message, (ok, data, error) ->
                found(entity, ok && data instanceof Map ? Ha.text(((Map<?, ?>) data).get("platform")) : "", ok ? "it named no integration" : error));
        } catch (RuntimeException unavailable) {
            looking.remove(entity);
            failedAt.put(entity, System.currentTimeMillis());
            errors.put(entity, Ha.text(unavailable.getMessage()));
        }
    }

    private synchronized void found(String entity, String integration, String error) {
        looking.remove(entity);
        if (integration.isEmpty()) {
            failedAt.put(entity, System.currentTimeMillis());
            errors.put(entity, error == null ? "" : error);
        } else {
            failedAt.remove(entity);
            errors.remove(entity);
            integrations.put(entity, integration);
        }
        refresh();
    }

    /**
     * Publishes the card data if it changed. Answers that arrive together are published together: a change that
     * comes too soon after the last waits, unless nothing more is on its way.
     */
    private void publish(List<String> tvs, boolean settled) {
        Map<String, Object> data = data(tvs);
        if (data.equals(published)) return;
        long now = System.currentTimeMillis();
        if (!settled && now - publishedAt < PUBLISH_GAP_MS) return;
        try {
            host.publishCardData(DATA_KEY, data);
            published = data;
            publishedAt = now;
        } catch (RuntimeException refused) {
            // Too many changes in a second, or a release without card data. The next change publishes again.
        }
    }

    /** What the templates read as data.tv. tools/gen_templates.py names the same fields. */
    Map<String, Object> data(List<String> tvs) {
        Map<String, Object> known = new LinkedHashMap<>();
        List<String> list = new ArrayList<>();
        for (String tv : tvs) {
            Map<String, Object> entry = new LinkedHashMap<>();
            Platform platform = platforms.get(tv);
            String integration = integrations.get(tv);
            if (platform != null) {
                entry.put("platform", platform.integration);
                list.add(tv);
            }
            entry.put("integration", integration != null ? integration : platform != null ? platform.integration : "");
            // A TV nothing is known about yet is left out, and the templates wait for it.
            if (platform != null || integration != null) known.put(tv, entry);
        }
        Map<String, Object> all = new LinkedHashMap<>();
        for (Platform platform : PlatformTable.ALL) all.put(platform.integration, platform.cardData(apps));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tvs", known);
        data.put("platforms", all);
        // The platform an entity of each domain counts as until Home Assistant has named its integration.
        Map<String, Object> domains = new LinkedHashMap<>();
        for (Platform platform : PlatformTable.ALL) if (!domains.containsKey(platform.domain)) domains.put(platform.domain, platform.integration);
        data.put("domains", domains);
        data.put("view", platforms.containsKey(defaultTv) ? defaultTv : "");
        data.put("list", list);
        return data;
    }
}
