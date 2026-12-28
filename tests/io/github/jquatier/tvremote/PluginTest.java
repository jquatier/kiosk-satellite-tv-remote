// SPDX-License-Identifier: Apache-2.0
package io.github.jquatier.tvremote;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import me.jxl.kiosk.plugins.CardRenderer;
import me.jxl.kiosk.plugins.PluginHost;

/** Checks the lifecycle, the settings, what is published for the templates and the messages sent to Home Assistant, without a device. */
public final class PluginTest {
    static final class Host implements PluginHost {
        /** Messages to Home Assistant other than registry lookups. */
        final List<Map<String, Object>> calls = new ArrayList<>();
        final List<CommandCallback> callbacks = new ArrayList<>();
        final List<String> lookups = new ArrayList<>();
        final List<String> events = new ArrayList<>();
        final List<String> statuses = new ArrayList<>();
        /** Reports on settings button runs, as run, state and message. */
        final List<String> results = new ArrayList<>();
        final Map<String, CardRenderer.Factory> renderers = new HashMap<>();
        /** The integration the entity registry names for each entity. One it does not hold fails the lookup. */
        final Map<String, String> registry = new HashMap<>();
        /** The TVs of the cards on the dashboards. */
        List<String> cards = new ArrayList<>();
        Map<String, Object> data;
        int published;
        boolean answer = true;
        boolean stopped;
        CountDownLatch latch = new CountDownLatch(1);

        @Override public synchronized void haCall(Map<String, Object> message, CommandCallback callback) {
            if (stopped) throw new IllegalStateException("Plugin stopped");
            if ("config/entity_registry/get".equals(message.get("type"))) {
                String entity = (String) message.get("entity_id");
                lookups.add(entity);
                String integration = registry.get(entity);
                if (integration == null) callback.onResult(false, null, "not_found: Entity not found");
                else callback.onResult(true, Collections.singletonMap("platform", integration), null);
                return;
            }
            calls.add(message);
            if (answer) callback.onResult(true, null, null);
            else callbacks.add(callback);
            latch.countDown();
        }

        @Override public void executeCommand(String command, Map<String, Object> arguments, CommandCallback callback) {
            if (!"getCardSettings".equals(command)) throw new IllegalArgumentException(command);
            List<Map<String, Object>> remotes = new ArrayList<>();
            for (String tv : cards) remotes.add(Collections.singletonMap("entity", tv));
            // A card with no TV picked yet has no entity.
            remotes.add(new HashMap<>());
            callback.onResult(true, Collections.singletonMap("cards", Collections.singletonMap("remote", remotes)), null);
        }

        @Override public synchronized void publishCardData(String key, Map<String, Object> value) {
            assert "tv".equals(key);
            data = value;
            published++;
        }

        @Override public synchronized void subscribe(String event) {
            events.add("+" + event);
            latch.countDown();
        }

        @Override public synchronized void unsubscribe(String event) {
            events.add("-" + event);
            latch.countDown();
        }

        @Override public synchronized void status(String message, boolean error) {
            statuses.add((error ? "error: " : "ok: ") + message);
            latch.countDown();
        }

        @Override public boolean setupResult(String run, String state, String message) {
            results.add(run + " " + state + " " + message);
            return true;
        }

        @Override public void publishCardRenderer(String key, CardRenderer.Factory factory) {
            renderers.put(key, factory);
        }

        @Override public void showWindow(String title, String message, String button) {}
        @Override public void hideWindow() {}
        @Override public void log(String message) {}

        void expect(int count) {
            synchronized (this) { latch = new CountDownLatch(count); }
        }

        void await() throws InterruptedException {
            assert latch.await(2, TimeUnit.SECONDS) : "The host was not called";
        }
    }

    static final Platform ANDROID = Platform.of("androidtv_remote");

    public static void main(String[] args) throws Exception {
        lifecycle();
        platformTable();
        publishesWhatTheTemplatesRead();
        apps();
        findsEachTvsPlatform();
        runsCommands();
        checksTvs();
        sendsKeys();
        dropsKeysWhileHomeAssistantIsSlow();
        reportsFailuresOnce();
        watchesEachRemoteOnce();
        tuning();
        System.out.println("PluginTest passed");
    }

    static void lifecycle() {
        Host host = new Host();
        TvRemotePlugin plugin = new TvRemotePlugin();
        plugin.start(host, new HashMap<>());
        assert host.renderers.containsKey("navpad");
        assert host.events.contains("+cards.settings");
        assert host.data != null && map(host.data, "platforms").containsKey("androidtv_remote");
        plugin.configure(new HashMap<>());
        plugin.execute("anything", new HashMap<>());
        plugin.execute("key", new HashMap<>());
        plugin.execute("key", null);
        plugin.onEvent("ks.ha.entity.remote.tv", new HashMap<>());
        plugin.onEvent("ks.cards.settings", new HashMap<>());
        plugin.stop();
        plugin.stop();
        plugin.execute("home", new HashMap<>());
        plugin.onEvent("ks.cards.settings", new HashMap<>());
    }

    static void platformTable() {
        assert ANDROID != null && ANDROID.domain.equals("remote") && ANDROID.takesText();
        assert Platform.of("roku") == null && Platform.of(null) == null;
        assert Platform.guess("remote.shield") == ANDROID && Platform.guess("light.lamp") == null && Platform.guess("nonsense") == null;
        assert "DPAD_UP".equals(ANDROID.key("up")) && "7".equals(ANDROID.key("n7")) && ANDROID.key("DPAD_UP") == null;
        // The navigation pad's keys are ones every platform must name.
        for (Platform platform : PlatformTable.ALL) {
            for (int zone = Gestures.UP; zone <= Gestures.CENTER; zone++) assert platform.key(Gestures.KEYS[zone]) != null : platform.integration;
        }
        // A custom button names one of the remote's keys or a key of the TV's own.
        assert "HOME".equals(ANDROID.keyOrRaw("home")) && "KEYCODE_F1".equals(ANDROID.keyOrRaw("KEYCODE_F1"));
        assert ANDROID.keyOrRaw("") == null && ANDROID.keyOrRaw("UP\n") == null;
        for (String[] quick : PlatformTable.QUICK_COMMANDS) assert quick[1] == null || ANDROID.key(quick[1]) != null : quick[0];
    }

    /** The names here are the ones tools/gen_templates.py lists as PLATFORM_FIELDS and APP_FIELDS. */
    static void publishesWhatTheTemplatesRead() {
        Map<String, Object> data = ANDROID.cardData(Collections.singletonList(Collections.singletonMap("app", "YouTube")));
        assert data.keySet().equals(new java.util.LinkedHashSet<>(Arrays.asList("name", "keys", "long", "burst", "text", "power", "apps", "activity", "on"))) : data.keySet();
        Map<String, Object> home = map(map(data, "keys"), "home");
        assert "remote.send_command".equals(home.get("service")) && "HOME".equals(map(home, "data").get("command")) && map(home, "data").size() == 1;
        Map<String, Object> held = map(map(map(data, "long"), "home"), "data");
        assert "HOME".equals(held.get("command")) && Integer.valueOf(1).equals(held.get("hold_secs"));
        Map<String, Object> louder = map(map(map(data, "burst"), "volume_up"), "data");
        assert "VOLUME_UP".equals(louder.get("command")) && Integer.valueOf(5).equals(louder.get("num_repeats")) && Double.valueOf(0.1).equals(louder.get("delay_secs"));
        assert map(data, "burst").containsKey("delete") && map(data, "burst").containsKey("volume_down");
        assert Boolean.TRUE.equals(data.get("text")) && "current_activity".equals(data.get("activity")) && Arrays.asList("on").equals(data.get("on"));
        assert "remote.toggle".equals(map(data, "power").get("service")) && !map(data, "power").containsKey("data");
        Map<String, Object> app = list(data, "apps").get(0);
        assert app.keySet().equals(new java.util.LinkedHashSet<>(Arrays.asList("label", "icon", "service", "data", "ids", "tv"))) : app.keySet();
    }

    static void apps() {
        List<Map<String, Object>> rows = new ArrayList<>();
        rows.add(row("app", "Netflix"));
        rows.add(row("app", "Plex", "label", " Movies ", "icon", "mdi:movie", "tv", "remote.den"));
        rows.add(row("app", "Custom", "link", "com.example.app", "label", "", "icon", "not an icon", "tv", "nonsense"));
        rows.add(row("app", "Custom", "link", " "));
        rows.add(row("app", "An app no platform has"));
        rows.add(row("app", "Max"));
        List<Map<String, Object>> apps = ANDROID.apps(rows);
        assert apps.size() == 4 : apps;
        Map<String, Object> netflix = apps.get(0);
        assert "Netflix".equals(netflix.get("label")) && "mdi:netflix".equals(netflix.get("icon")) && "".equals(netflix.get("tv"));
        assert "remote.turn_on".equals(netflix.get("service")) && "netflix://".equals(map(netflix, "data").get("activity"));
        // The TV names the app on screen by its ID or by the link that opened it.
        assert Arrays.asList("com.netflix.ninja", "netflix://").equals(netflix.get("ids"));
        Map<String, Object> plex = apps.get(1);
        assert "Movies".equals(plex.get("label")) && "mdi:movie".equals(plex.get("icon")) && "remote.den".equals(plex.get("tv"));
        Map<String, Object> custom = apps.get(2);
        assert "App".equals(custom.get("label")) && "mdi:apps".equals(custom.get("icon")) && "".equals(custom.get("tv"));
        assert Arrays.asList("com.example.app").equals(custom.get("ids"));
        // A preset with no known ID is found by its link alone.
        assert Arrays.asList("https://play.max.com").equals(apps.get(3).get("ids"));
        assert ANDROID.apps(null).isEmpty();
        List<Map<String, Object>> many = new ArrayList<>();
        for (int i = 0; i < 40; i++) many.add(row("app", "YouTube"));
        assert ANDROID.apps(many).size() == PlatformTable.MAX_APPS;
    }

    static void findsEachTvsPlatform() {
        Host host = new Host();
        host.registry.put("remote.shield", "androidtv_remote");
        host.registry.put("remote.roku", "roku");
        host.registry.put("remote.bedroom", "androidtv_remote");
        host.cards = Arrays.asList("remote.shield", "remote.roku", "remote.lost", "remote.shield", "not an entity");
        Map<String, Object> settings = new HashMap<>();
        settings.put("viewTv", "remote.bedroom");
        settings.put("apps", Arrays.asList(row("app", "YouTube"), row("app", "Netflix", "tv", "remote.den")));
        Tvs tvs = new Tvs(host);
        tvs.configure(settings);
        tvs.start();

        Map<String, Object> known = map(host.data, "tvs");
        assert "androidtv_remote".equals(map(known, "remote.shield").get("platform"));
        // A TV of an integration the plugin does not know is named, so the card can say so.
        assert "roku".equals(map(known, "remote.roku").get("integration")) && !map(known, "remote.roku").containsKey("platform");
        // A TV the registry does not answer for counts as what its domain suggests.
        assert "androidtv_remote".equals(map(known, "remote.lost").get("platform"));
        assert !known.containsKey("not an entity");
        assert "remote.bedroom".equals(host.data.get("view"));
        assert "androidtv_remote".equals(map(host.data, "domains").get("remote"));
        assert Arrays.asList("remote.bedroom", "remote.shield", "remote.lost", "remote.den").equals(host.data.get("list")) : host.data.get("list");
        assert list(map(map(host.data, "platforms"), "androidtv_remote"), "apps").size() == 2;
        assert tvs.platform("remote.shield") == ANDROID && tvs.platform("remote.lost") == ANDROID && tvs.platform("remote.roku") == null;
        // A TV only a dashboard link names goes by its domain, and nothing else is a TV.
        assert tvs.platform("remote.elsewhere") == ANDROID && tvs.platform("light.lamp") == null && tvs.platform("") == null && tvs.platform(null) == null;
        // Each TV is looked up once.
        assert host.lookups.size() == 5 && new java.util.HashSet<>(host.lookups).size() == 5 : host.lookups;

        // Nothing is published again while nothing changed.
        int before = host.published;
        tvs.configure(settings);
        tvs.readCards();
        assert host.published == before;
        assert host.lookups.size() == 5 : "A failed lookup is not repeated at once";

        // Without a TV in the settings, the plugin's own TV is the first card's.
        settings.put("viewTv", "");
        tvs.configure(settings);
        assert "remote.shield".equals(tvs.defaultTv()) && "remote.shield".equals(host.data.get("view"));
        assert !map(host.data, "tvs").containsKey("remote.bedroom");
        host.cards = new ArrayList<>();
        tvs.readCards();
        assert "".equals(tvs.defaultTv()) && "".equals(host.data.get("view"));
        assert Arrays.asList("remote.den").equals(host.data.get("list"));

        // After the plugin stops, a late answer publishes nothing.
        before = host.published;
        tvs.stop();
        host.cards = Arrays.asList("remote.shield");
        tvs.readCards();
        assert host.published == before;
    }

    static void checksTvs() {
        Host host = new Host();
        host.registry.put("remote.shield", "androidtv_remote");
        host.cards = Arrays.asList("remote.shield");
        TvRemotePlugin plugin = new TvRemotePlugin();
        plugin.start(host, new HashMap<>());
        Map<String, Object> press = new HashMap<>();
        press.put("id", "checkTvs");
        press.put("run", "r1");
        plugin.onEvent("settings.button", press);
        assert host.results.size() == 2 && host.results.get(0).startsWith("r1 running ") : host.results;
        assert "r1 success remote.shield: Android TV / Google TV".equals(host.results.get(1)) : host.results;

        // A TV of another integration and one Home Assistant does not answer for are named with what is wrong.
        host.registry.put("remote.roku", "roku");
        host.cards = Arrays.asList("remote.shield", "remote.roku", "remote.lost");
        press.put("run", "r2");
        plugin.onEvent("settings.button", press);
        String report = host.results.get(host.results.size() - 1);
        assert report.startsWith("r2 error remote.shield: Android TV / Google TV\nremote.roku: the roku integration is not supported yet\nremote.lost: Home Assistant did not say what it is (not_found") : report;
        assert report.endsWith("Treated as Android TV / Google TV") : report;
        // The check asks again about a TV whose lookup failed, without waiting.
        int lookups = host.lookups.size();
        press.put("run", "r3");
        plugin.onEvent("settings.button", press);
        assert host.lookups.size() == lookups + 1 && host.lookups.get(lookups).equals("remote.lost") : host.lookups;

        // Another button, or a press without a run, is not answered.
        int before = host.results.size();
        press.put("id", "other");
        plugin.onEvent("settings.button", press);
        press.put("id", "checkTvs");
        press.remove("run");
        plugin.onEvent("settings.button", press);
        assert host.results.size() == before;
        plugin.stop();

        Host empty = new Host();
        TvRemotePlugin idle = new TvRemotePlugin();
        idle.start(empty, new HashMap<>());
        press.put("run", "r4");
        idle.onEvent("settings.button", press);
        assert empty.results.get(empty.results.size() - 1).startsWith("r4 error No TV yet") : empty.results;
        idle.stop();
    }

    @SuppressWarnings("unchecked")
    static void runsCommands() throws Exception {
        Host host = new Host();
        host.registry.put("remote.shield", "androidtv_remote");
        host.registry.put("remote.roku", "roku");
        host.cards = Arrays.asList("remote.shield", "remote.roku");
        TvRemotePlugin plugin = new TvRemotePlugin();
        plugin.start(host, new HashMap<>());

        // A card's custom button and its keyboard, as dashboard links.
        send(host, plugin, "key", "remote.shield", "home");
        send(host, plugin, "key", "remote.shield", "KEYCODE_F1");
        send(host, plugin, "text", "remote.shield", "Blade Runner\n2049");
        assert "HOME".equals(serviceData(host.calls.get(0)).get("command"));
        assert "KEYCODE_F1".equals(serviceData(host.calls.get(1)).get("command"));
        assert "text:Blade Runner2049".equals(serviceData(host.calls.get(2)).get("command"));
        assert "remote.shield".equals(((Map<String, Object>) host.calls.get(2).get("target")).get("entity_id"));

        // Gestures and shortcuts go to the plugin's own TV.
        send(host, plugin, "playPause");
        send(host, plugin, "power");
        assert "MEDIA_PLAY_PAUSE".equals(serviceData(host.calls.get(3)).get("command"));
        assert "remote".equals(host.calls.get(4).get("domain")) && "toggle".equals(host.calls.get(4).get("service")) && !host.calls.get(4).containsKey("service_data");

        // A link is whatever a dashboard's author typed. Nothing but a TV is sent anything.
        int sent = host.calls.size();
        for (String[] bad : new String[][] {{"key", "light.kitchen", "home"}, {"key", "remote.roku", "home"}, {"key", "remote.tv; drop", "home"},
                {"text", "script.unlock_door", "hello"}, {"key", "remote.shield", "UP\n"}, {"text", "remote.shield", "\n"}}) {
            host.expect(1);
            plugin.execute(bad[0], Collections.singletonMap("args", Arrays.asList(bad[1], bad[2])));
            host.await();
        }
        assert host.calls.size() == sent && host.statuses.size() == 6 : host.statuses;
        plugin.execute("key", Collections.singletonMap("args", Arrays.asList("remote.shield")));
        plugin.execute("text", Collections.singletonMap("args", "remote.shield"));
        assert host.calls.size() == sent;
        plugin.stop();

        // With no TV to go to, a shortcut says what to do.
        Host empty = new Host();
        TvRemotePlugin idle = new TvRemotePlugin();
        idle.start(empty, new HashMap<>());
        idle.execute("home", new HashMap<>());
        assert empty.calls.isEmpty() && empty.statuses.size() == 1 && empty.statuses.get(0).contains("Pick a TV");
        idle.stop();
    }

    private static void send(Host host, TvRemotePlugin plugin, String command, String... arguments) throws Exception {
        host.expect(1);
        plugin.execute(command, arguments.length == 0 ? new HashMap<>() : Collections.singletonMap("args", Arrays.asList(arguments)));
        host.await();
    }

    @SuppressWarnings("unchecked")
    static void sendsKeys() throws Exception {
        Host host = new Host();
        KeySender sender = new KeySender(host);
        host.expect(1);
        assert sender.send("remote.living_room_tv", ANDROID, "DPAD_UP", false);
        host.await();
        Map<String, Object> message = host.calls.get(0);
        assert "call_service".equals(message.get("type")) && "remote".equals(message.get("domain")) && "send_command".equals(message.get("service"));
        assert "remote.living_room_tv".equals(((Map<String, Object>) message.get("target")).get("entity_id"));
        assert "DPAD_UP".equals(serviceData(message).get("command")) && !serviceData(message).containsKey("hold_secs");
        assert !message.containsKey("id");

        host.expect(1);
        assert sender.send("remote.living_room_tv", ANDROID, "DPAD_CENTER", true);
        host.await();
        assert Double.valueOf(Platform.HOLD_SECS).equals(serviceData(host.calls.get(1)).get("hold_secs"));

        // Nothing is sent without a TV, and an entity ID is never taken on trust.
        assert !sender.send("", ANDROID, "DPAD_UP", false);
        assert !sender.send(null, ANDROID, "DPAD_UP", false);
        assert !sender.send("remote.tv; drop", ANDROID, "DPAD_UP", false);
        assert !sender.send("remote.tv", ANDROID, "", false);
        assert !sender.send("remote.tv", ANDROID, "UP\n", false);
        assert !sender.send("remote.tv", null, "DPAD_UP", false);
        assert !sender.post(null);
        assert sender.pending() == 0;

        // A platform with its own action and field, no long press, no text and no power.
        Platform other = new Platform("webostv", "LG webOS", "media_player", "webostv.button", "button", "", "", "", null, "", "", "", "",
            new String[] {"on"}, new String[][] {{"center", "ENTER"}}, new String[0][]);
        host.expect(1);
        assert sender.send("media_player.lg", other, other.key("center"), true);
        host.await();
        message = host.calls.get(2);
        assert "webostv".equals(message.get("domain")) && "button".equals(message.get("service"));
        assert "ENTER".equals(serviceData(message).get("button")) && serviceData(message).size() == 1;
        assert other.textCall("media_player.lg", "hello") == null && other.powerCall("media_player.lg") == null;
        Map<String, Object> data = other.cardData(Collections.singletonList(row("app", "YouTube")));
        assert map(data, "long").isEmpty() && map(data, "burst").isEmpty() && list(data, "apps").isEmpty();
        assert Boolean.FALSE.equals(data.get("text")) && !data.containsKey("power") && !data.containsKey("activity");

        sender.shutdown();
        assert !sender.send("remote.living_room_tv", ANDROID, "DPAD_UP", false);
        assert sender.pending() == 0;
    }

    static void dropsKeysWhileHomeAssistantIsSlow() throws Exception {
        Host host = new Host();
        host.answer = false;
        KeySender sender = new KeySender(host);
        host.expect(KeySender.MAX_PENDING);
        for (int i = 0; i < KeySender.MAX_PENDING; i++) assert sender.send("remote.tv", ANDROID, "DPAD_DOWN", false);
        assert !sender.send("remote.tv", ANDROID, "DPAD_DOWN", false);
        host.await();
        assert host.calls.size() == KeySender.MAX_PENDING;
        synchronized (host) { host.callbacks.remove(0).onResult(true, null, null); }
        assert sender.send("remote.tv", ANDROID, "DPAD_DOWN", false);
        sender.shutdown();
    }

    static void reportsFailuresOnce() throws Exception {
        Host host = new Host();
        host.answer = false;
        KeySender sender = new KeySender(host);
        host.expect(3);
        for (int i = 0; i < 3; i++) sender.send("remote.tv", ANDROID, "HOME", false);
        host.await();
        List<PluginHost.CommandCallback> callbacks;
        synchronized (host) { callbacks = new ArrayList<>(host.callbacks); }
        callbacks.get(0).onResult(false, null, "unreachable: no answer");
        callbacks.get(1).onResult(false, null, "unreachable: no answer");
        assert host.statuses.size() == 1 && host.statuses.get(0).startsWith("error: ") && host.statuses.get(0).contains("unreachable");
        callbacks.get(2).onResult(true, null, null);
        assert host.statuses.size() == 2 && host.statuses.get(1).startsWith("ok: ");
        assert sender.pending() == 0;
        sender.shutdown();
    }

    static void watchesEachRemoteOnce() throws Exception {
        Host host = new Host();
        KeySender sender = new KeySender(host);
        host.expect(2);
        sender.watch("remote.tv");
        sender.watch("remote.tv");
        sender.watch("");
        sender.unwatch("remote.tv");
        sender.unwatch("remote.other");
        sender.unwatch("remote.tv");
        host.await();
        assert host.events.equals(Arrays.asList("+ha.entity.remote.tv", "-ha.entity.remote.tv")) : host.events;
        sender.shutdown();
    }

    static void tuning() {
        Tuning tuning = new Tuning();
        Map<String, Object> settings = new HashMap<>();
        settings.put("holdMs", 650);
        settings.put("repeatMs", 100.0);
        settings.put("sensitivity", "High");
        tuning.read(settings);
        assert tuning.holdMs == 650 && tuning.repeatMs == 100 && tuning.travel < 1f;
        settings.put("holdMs", 5);
        settings.put("repeatMs", "fast");
        settings.put("sensitivity", "Low");
        tuning.read(settings);
        assert tuning.holdMs == 200 && tuning.repeatMs == 140 && tuning.travel > 1f;
        // Cards from before 0.4 stored Android TV's own names for the double tap.
        assert "back".equals(NavPad.doubleTap("back")) && "back".equals(NavPad.doubleTap("BACK")) && "play_pause".equals(NavPad.doubleTap("MEDIA_PLAY_PAUSE"));
        assert NavPad.doubleTap("none") == null && NavPad.doubleTap(null) == null && NavPad.doubleTap(7) == null;
    }

    private static Map<String, Object> row(String... pairs) {
        Map<String, Object> row = new HashMap<>();
        for (int i = 0; i < pairs.length; i += 2) row.put(pairs[i], pairs[i + 1]);
        return row;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Map<String, Object> from, String key) {
        Object value = from.get(key);
        assert value instanceof Map : key + " is " + value;
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> list(Map<String, Object> from, String key) {
        return (List<Map<String, Object>>) from.get(key);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> serviceData(Map<String, Object> message) {
        return (Map<String, Object>) message.get("service_data");
    }
}
