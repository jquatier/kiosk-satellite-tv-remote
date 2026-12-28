"""The TVs the plugin knows: what each integration calls its keys, which actions send them and which apps it opens.

To add a platform, add an entry to PLATFORMS, run tools/gen_templates.py and try the card on a device of that kind.
The card, its popup and the full-screen remote are the same for every platform. They show the keys a TV has.
"""

# Every key the remote can show, by the card's own name for it. A platform maps the ones it has.
KEYS = [
    'up', 'right', 'down', 'left', 'center',
    'back', 'home', 'menu',
    'volume_up', 'volume_down', 'mute',
    'previous', 'rewind', 'play_pause', 'fast_forward', 'next', 'record', 'stop',
    'search', 'assist', 'delete', 'enter',
    'settings', 'info', 'captions',
    'channel_up', 'channel_down', 'guide', 'tv',
    'n0', 'n1', 'n2', 'n3', 'n4', 'n5', 'n6', 'n7', 'n8', 'n9',
    'red', 'green', 'yellow', 'blue',
]


class Platform:
    """What one integration needs from the plugin."""

    def __init__(self, integration, name, domain, keys, presets, service, field, hold_field='', repeat_fields=('', ''),
                 text_prefix=None, launch=('', ''), power='', activity='', on_states=('on',)):
        self.integration = integration  # Home Assistant's name for the integration, which is how a TV is recognized.
        self.name = name
        self.domain = domain  # The domain of the entity that takes the keys.
        self.keys = keys  # The card's names for keys, to the platform's own.
        self.presets = presets  # name, what launches it, the ID the platform reports for it, icon.
        self.service = service  # The action that sends a key, and the field that names the key.
        self.field = field
        self.hold_field = hold_field  # The field that holds a key down, for a long press.
        self.repeat_fields = repeat_fields  # The fields for sending a key several times: count, delay in seconds.
        self.text_prefix = text_prefix  # Before text typed on the kiosk, sent as a key. None where text cannot be sent.
        self.launch = launch  # The action that opens an app, and its field.
        self.power = power  # The action that turns the TV on and off.
        self.activity = activity  # The attribute that names the app on screen.
        self.on_states = on_states  # The entity's states that mean the TV is on.
        unknown = set(keys) - set(KEYS)
        if unknown:
            raise ValueError(f'{integration} names keys the remote does not have: {sorted(unknown)}')


# name, what launches it, the ID the TV reports while it is on screen, icon.
#
# What launches each app comes from Home Assistant's Android TV Remote documentation and from the default sources of
# Nerwyn's universal-remote-card, which collects them from the Home Assistant community's deep linking guide. Not
# every one has been tried. A deep link is used where one is known: launching by app ID is unreliable on many devices.
#
# The IDs only light up the app's tile. Those of YouTube, Netflix, Prime Video, Disney+, Plex, Kodi and Twitch are
# from Home Assistant's documentation, an app launched by its ID has that ID, and the rest are best guesses.
ANDROID_TV_APPS = [
    ['YouTube', 'vnd.youtube://', 'com.google.android.youtube.tv', 'mdi:youtube'],
    ['Netflix', 'netflix://', 'com.netflix.ninja', 'mdi:netflix'],
    ['Prime Video', 'https://app.primevideo.com', 'com.amazon.amazonvideo.livingroom', 'mdi:television-play'],
    ['Disney+', 'https://www.disneyplus.com', 'com.disney.disneyplus', 'mdi:television-play'],
    ['Plex', 'plex://', 'com.plexapp.android', 'mdi:plex'],
    ['Max', 'https://play.max.com', '', 'mdi:television-play'],
    ['Hulu', 'com.hulu.livingroomplus', 'com.hulu.livingroomplus', 'mdi:hulu'],
    ['Apple TV', 'https://tv.apple.com', 'com.apple.atve.androidtv.appletv', 'mdi:apple'],
    ['YouTube TV', 'https://tv.youtube.com', 'com.google.android.youtube.tvunplugged', 'mdi:youtube-tv'],
    ['Spotify', 'spotify://', 'com.spotify.tv.android', 'mdi:spotify'],
    ['Twitch', 'tv.twitch.android.app', 'tv.twitch.android.app', 'mdi:twitch'],
    ['Peacock', 'com.peacocktv.peacockandroid', 'com.peacocktv.peacockandroid', 'mdi:television-play'],
    ['Discovery+', 'discoveryplus://', '', 'mdi:television-play'],
    ['Crunchyroll', 'crunchyroll://', 'com.crunchyroll.crunchyroid', 'mdi:television-play'],
    ['Tubi', 'tubitv://open', 'com.tubitv', 'mdi:television-play'],
    ['PBS', 'com.pbs.video', 'com.pbs.video', 'mdi:television-play'],
    ['BritBox', 'com.britbox.tv', 'com.britbox.tv', 'mdi:television-play'],
    ['SkyShowtime', 'https://www.skyshowtime.com/deeplink', '', 'mdi:television-play'],
    ['Viaplay', 'viaplay://deeplink/film', '', 'mdi:television-play'],
    ['Nebula', 'https://nebula.tv', '', 'mdi:television-play'],
    ['DAZN', 'https://open.dazn.com/', '', 'mdi:soccer'],
    ['F1 TV', 'com.formulaone.production', 'com.formulaone.production', 'mdi:racing-helmet'],
    ['MLB', 'mlbatbat://', '', 'mdi:baseball'],
    ['NBA', 'gametime://', '', 'mdi:basketball'],
    ['Jellyfin', 'org.jellyfin.androidtv', 'org.jellyfin.androidtv', 'mdi:jellyfish'],
    ['Emby', 'embyatv://tv.emby.embyatv/startapp', 'tv.emby.embyatv', 'mdi:emby'],
    ['Kodi', 'org.xbmc.kodi', 'org.xbmc.kodi', 'mdi:kodi'],
    ['VLC', 'org.videolan.vlc', 'org.videolan.vlc', 'mdi:vlc'],
    ['Stremio', 'stremio://', 'com.stremio.one', 'mdi:television-play'],
    ['Pandora', 'com.pandora.android.atv', 'com.pandora.android.atv', 'mdi:pandora'],
    ['Steam Link', 'com.valvesoftware.steamlink', 'com.valvesoftware.steamlink', 'mdi:steam'],
]

ANDROID_TV = Platform(
    integration='androidtv_remote',
    name='Android TV / Google TV',
    domain='remote',
    keys={
        'up': 'DPAD_UP', 'right': 'DPAD_RIGHT', 'down': 'DPAD_DOWN', 'left': 'DPAD_LEFT', 'center': 'DPAD_CENTER',
        'back': 'BACK', 'home': 'HOME', 'menu': 'MENU',
        'volume_up': 'VOLUME_UP', 'volume_down': 'VOLUME_DOWN', 'mute': 'MUTE',
        'previous': 'MEDIA_PREVIOUS', 'rewind': 'MEDIA_REWIND', 'play_pause': 'MEDIA_PLAY_PAUSE',
        'fast_forward': 'MEDIA_FAST_FORWARD', 'next': 'MEDIA_NEXT', 'record': 'MEDIA_RECORD', 'stop': 'MEDIA_STOP',
        'search': 'SEARCH', 'assist': 'ASSIST', 'delete': 'DEL', 'enter': 'ENTER',
        'settings': 'SETTINGS', 'info': 'INFO', 'captions': 'CAPTIONS',
        'channel_up': 'CHANNEL_UP', 'channel_down': 'CHANNEL_DOWN', 'guide': 'GUIDE', 'tv': 'TV',
        **{f'n{n}': str(n) for n in range(10)},
        'red': 'PROG_RED', 'green': 'PROG_GREEN', 'yellow': 'PROG_YELLOW', 'blue': 'PROG_BLUE',
    },
    presets=ANDROID_TV_APPS,
    service='remote.send_command',
    field='command',
    hold_field='hold_secs',
    repeat_fields=('num_repeats', 'delay_secs'),
    text_prefix='text:',
    launch=('remote.turn_on', 'activity'),
    power='remote.toggle',
    activity='current_activity',
)

PLATFORMS = [ANDROID_TV]

# The apps a new install starts with. They are ordinary rows of the Apps setting, so people remove what they lack.
STARTER_APPS = ['YouTube', 'Netflix', 'Prime Video', 'Disney+']
