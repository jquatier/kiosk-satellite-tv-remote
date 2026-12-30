<img src="assets/icon.png" alt="" width="96" align="right">

# TV Remote

A universal remote for [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite-plugins): a card for native dashboards and a full-screen remote, controlling a TV through Home Assistant.

| Works with | Through |
| --- | --- |
| Android TV and Google TV, such as Chromecast with Google TV, Nvidia Shield and TVs from Sony, TCL and Hisense | Home Assistant's [Android TV Remote](https://www.home-assistant.io/integrations/androidtv_remote/) integration |

There is one card for every TV. The plugin asks Home Assistant which integration a TV belongs to and the card shows the keys that TV has. More kinds of TV can be added without a new card. See [Add a platform](#add-a-platform).

- D-pad or swipe touchpad, with hold to repeat
- Back, Home and Menu
- Volume keys and a volume slider, for the TV or for a soundbar or receiver
- Media keys
- App launchers that light up while their app is on screen
- A keyboard that types into the focused field on the TV
- Search, the numpad, channels, the guide and the color keys, on the card or in a **More keys** popup
- Your own buttons for any key, script, scene or switch
- A full-screen remote for Compass, Quick Controls, gestures and links
- A **TV Room** dashboard to start from
- Actions such as Play or pause and Home for gestures, the drawer and Home Assistant buttons

<p align="center">
  <img src="docs/card-thinksmart-view.jpg" alt="The TV Remote card filling a portrait dashboard: power, keyboard and More keys at the top, the navigation pad, then Back, Home and Menu, volume, media keys and app launchers" width="360">
</p>

<p align="center"><em>The card on a Lenovo ThinkSmart View in portrait, with larger buttons, controlling a Google TV.</em></p>

<p align="center">
  <img src="docs/card-echo-show-5.jpg" alt="The TV Remote card on a landscape dashboard: the navigation pad on the left, and power, keyboard, More keys, Back, Home and Menu, volume, media keys and app launchers on the right" width="640">
</p>

<p align="center"><em>The card on an Echo Show 5, with the Side by side layout.</em></p>

The card follows the dashboard's skin. Every section can go on the card, into the popup or away, and the buttons come in any size.

## Requirements

- Kiosk Satellite 2026.12.29 or later
- For Android TV and Google TV: the Android TV Remote integration set up in Home Assistant, which gives the TV a `remote` entity
- For the keyboard: **Enable IME** turned on in the integration's options

Fire TV is not supported by the integration.

## Installation

TV Remote is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=jquatier/kiosk-satellite-tv-remote)

### Manual

1. Open **Settings > Plugin Manager** in Kiosk Satellite and turn on **Enable Plugins**.
2. Choose **Add plugin**, paste `https://github.com/jquatier/kiosk-satellite-tv-remote` and choose **Preview**.
3. Review the plugin and choose **Trust and install**.

## Where it sends data

Nowhere but your own Home Assistant. The plugin calls Home Assistant's actions for the TV you pick and asks it which integration the TV belongs to. It makes no other connection and stores nothing but its settings.

## Add the card

1. Install the plugin and turn it on.
2. Edit a native dashboard, choose **Add card** and pick **TV Remote** under Controls.
3. Pick the **TV**.

Or make a whole dashboard: **Start from template** offers **TV Room**, with the remote beside the lights and scenes you used last.

## Card settings

| Setting | What it does |
| --- | --- |
| TV | The TV's `remote` entity. Required |
| Media player | The TV's `media_player` entity. Adds the volume slider |
| Volume device | A soundbar or receiver. The volume keys and the slider then control it instead of the TV |
| Power device | An entity to toggle instead of sending the power key, for a TV that does not wake over the network |
| Layout | **Stacked** puts the pad above the buttons, for a portrait screen or a narrow card. **Side by side** puts the pad on the left and the header with every button on the right, for a landscape screen such as an Echo Show. Give a side-by-side card the full width under **Size**, and raise **Navigation pad height** until the pad is as tall as the buttons beside it |
| Navigation | **D-pad**, **Touchpad** or **None**, which leaves the pad out |
| Hold a direction | **Repeat** sends the key again and again while held. **Long press** sends one long press |
| Touchpad double tap | Nothing, Back or Play/pause. With a double tap set, a single tap waits a moment to see whether a second follows |
| Navigation pad height | How tall the pad is |
| Navigation pad spacing | Empty room around the pad, on top of the gap between buttons: above and below it when stacked, between it and the buttons when side by side. 0 packs the pad as tightly as the buttons |
| Button size | How tall every button is. Icons, labels, app tiles and the volume slider grow with it |
| Accent | The highlight color. The skin's own when left on Default |
| Header | Shows or hides the row with power, the keyboard and More keys. The power icon is lit while the TV is on |
| Custom buttons | Buttons of your own. Each one shows on the card or in More keys |

### Sections

Each of these has its own setting with three choices: **On the card**, **In More keys** or **Hidden**.

| Section | Starts |
| --- | --- |
| Back, Home and Menu | On the card |
| Volume | On the card |
| Media keys | On the card |
| Apps | On the card |
| Search, voice, keyboard, delete, enter | In More keys |
| Settings, info, captions, record, stop | In More keys |
| Channels, guide and live TV | In More keys |
| Numpad | In More keys |
| Color keys | Hidden |

**More keys** is a popup that opens from the button with three dots in the header. The button shows only while something is set to **In More keys**, and it sits in the header, so keep the header on to reach the popup.

To hide a single key of a section, hide the section and add the keys you want as custom buttons.

### Navigation pad

**D-pad**: touch a direction to send it. Hold it to repeat. Touch **OK** to select, and hold it for a long press.

**Touchpad**: swipe to move, and keep dragging to keep moving. Rest your finger after a swipe to repeat. Tap to select, and hold still for a long press.

Hold **Home** for a long press of it. Hold one of the TV's own volume keys to step five times.

### Custom buttons

A button sends a key or runs an entity.

- **Send a key** takes one of the remote's own key names, such as `home`, `guide` or `play_pause`, or any key name the TV's integration accepts, such as `TV_INPUT_HDMI_1` or `F1`.
- **Run an entity** turns on a script or scene, presses a button and toggles anything else.

## Plugin settings

These are under **Settings > Plugin Manager > TV Remote** and apply to every card and to the full-screen remote on this kiosk.

### Apps

The app launchers, in the order they show. The list starts with YouTube, Netflix, Prime Video and Disney+. Remove the ones you do not use and add your own.

Each app is one of 31 presets or **Custom**. A custom app takes a deep link such as `netflix://` or an app ID such as `com.netflix.ninja`. Deep links are more reliable, because many devices no longer launch apps by ID. The presets' links come from Home Assistant's Android TV Remote documentation and from the [universal-remote-card](https://github.com/Nerwyn/universal-remote-card)'s list, and not every one has been tried on a device. If one does not open its app, add the app as **Custom**.

A label and an icon are optional. Some brands have no Material Design icon and show a generic one until you pick another. **Only on this TV** keeps an app off the other TVs' remotes.

Tiles sit four to a row and share its width. A card hides them all with its **Apps** setting.

### TVs

**Check TVs** lists every TV the cards and these settings name, with what Home Assistant says it is. Use it when a remote shows no keys or a TV does not react:

- `Android TV / Google TV`: the plugin knows the TV.
- `the … integration is not supported yet`: the entity belongs to an integration the plugin has no keys for.
- `Home Assistant did not say what it is`: the lookup failed, with the reason. The TV then counts as what its entity's domain suggests, so an Android TV still works.

### Full-screen remote

| Setting | What it does |
| --- | --- |
| TV | The TV the full-screen remote and the plugin's actions control. Left empty, they use the TV of a TV Remote card |
| Volume device | A soundbar or receiver whose volume the full-screen remote changes instead of the TV's |
| Navigation | **D-pad**, **Touchpad** or **None**, which leaves the pad out |
| Show … | One switch for each row of buttons: Back, Home and Menu; volume; media keys; apps; the text keys; the TV keys; channels; the numpad; the color keys. All are on but the color keys |

### Navigation pad

| Setting | What it does |
| --- | --- |
| Hold delay | How long a press is held before it repeats or counts as a long press |
| Repeat interval | Time between repeated keys |
| Touchpad sensitivity | How far a finger travels for each step |

## The full-screen remote

**TV Remote** is also a view of its own, with the navigation pad beside every key on a wide screen and above them on a narrow one. Keyboard and Power are in its header. With more than one TV on the kiosk, a row of names picks which one it controls.

Open it from Compass, a Quick Controls tile, a gesture or the link `ks://view/tv-remote/remote`.

A link can name the TV: `ks://view/tv-remote/remote/remote.bedroom_tv` opens the remote for that one, whichever TV is in the settings. Put it on a button of the bedroom's dashboard.

## Actions

**Power**, **Home**, **Back**, **Play or pause**, **Mute**, **Volume up** and **Volume down** are actions of the plugin, so a gesture can run them and the plugin's page can put them in the drawer or expose them to Home Assistant as buttons. They go to the TV under **Full-screen remote**.

## Known limits

- A key such as `MENU` or `GUIDE` does what the TV and the app on screen make of it, which can be nothing.
- The highlighted launcher comes from the app the integration reports, so an app the TV reports under an ID the plugin does not know is not highlighted.
- Keys from the navigation pad are dropped while four are still waiting for Home Assistant, so a slow connection does not queue up a burst.
- The keyboard sends up to 250 characters at a time.
- Apps are set on each kiosk, in the plugin's settings.
- A TV whose integration the plugin does not know shows a line saying so instead of keys.

## Build

Install Python 3, JDK 17 or newer and an Android SDK with a platform and build-tools. Set `ANDROID_HOME` and `JAVA_HOME` as needed.

```sh
python3 tools/gen_templates.py
python3 tools/test.py
python3 tools/build.py
```

`tools/gen_templates.py` writes the templates under `assets/`, the settings, commands, view and cards in `kiosk-satellite-plugin.json` and `PlatformTable.java`. Change the generator or `tools/platforms.py` and run it instead of editing those. `tools/test.py` fails while they are out of date.

`tools/gen_art.py` renders the icon from `tools/icon.svg` and draws the starter dashboard's preview. It needs librsvg (`rsvg-convert`) and Pillow, and runs only when the pictures change.

`tools/build.py` writes the ZIP to `dist/`. Install it with **Plugin Manager > Developer Tools > Install from ZIP**.

To publish, push the repository to GitHub and publish a release. The workflow in `.github/workflows/build.yml` tests, builds and attaches the package.

### Look at a kiosk from your computer

`tools/kiosk.py` opens a dashboard on a kiosk, saves a screenshot of what it shows and runs the plugin's commands, through the kiosk's remote admin API. The kiosk needs **Remote management** on with a password.

```sh
export KS_URL=http://kiosk.local:2324
python3 tools/kiosk.py login
export KS_TOKEN=...
python3 tools/kiosk.py open tv
python3 tools/kiosk.py screenshot card.jpg
python3 tools/kiosk.py view
python3 tools/kiosk.py plugin key remote.living_room_tv home
python3 tools/kiosk.py textures
```

`login` asks for the password and prints a token that lasts 30 days. The token is as good as the password.

## How it works

`Tvs` reads which TVs the cards and the settings name, asks Home Assistant's entity registry which integration each one comes from and publishes what the templates need as card data: for each platform, every key as an action and its data. A button hands those to Home Assistant itself, so a press does not pass through the plugin's code. Until Home Assistant answers, and if it never does, a TV counts as the platform its entity's domain suggests.

The navigation pad is a texture: `NavPad` draws it and feeds its touches to `Gestures`, and `KeySender` sends the keys. The keyboard and a custom button's key reach the plugin as a `ks://plugin/tv-remote/…` link with the TV and what to send, because how text and keys are sent differs by platform. The plugin sends them only to an entity that is a TV.

## Add a platform

A platform is one `Platform` entry in `tools/platforms.py`:

- `integration`: Home Assistant's name for the integration, such as `androidtv_remote`. A TV is recognized by it.
- `domain`: the domain of the entity that takes the keys.
- `keys`: the platform's name for each of the remote's keys. Leave out the ones it lacks, and they are not drawn. It must name `up`, `right`, `down`, `left` and `center`.
- `service` and `field`: the action that sends a key and the field that names it, such as `remote.send_command` and `command`.
- `hold_field`, `repeat_fields`, `text_prefix`, `launch`, `power`, `activity`, `on_states`: set the ones the platform supports. Without them the remote leaves out long presses, held volume steps, the keyboard and apps.
- `presets`: its apps, each with what launches it and the ID the platform reports.

Add the entry to `PLATFORMS`, run `tools/gen_templates.py` and `tools/test.py`, then try the remote on a device of that kind before publishing it. A platform that nobody has tried on a device does not belong in a release.

The card, its settings and the manifest stay the same size however many platforms there are.

## License

[Apache-2.0](LICENSE). The `sdk/` folder and the build tools under `tools/` come from the Kiosk Satellite plugin template, also Apache-2.0.

This plugin is not affiliated with Google or with the makers of any TV or app it names. Android TV and Google TV are trademarks of Google LLC.
