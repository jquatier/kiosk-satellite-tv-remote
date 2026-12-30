#!/usr/bin/env python3
"""Write what follows from tools/platforms.py: the card's templates, the full-screen remote, the starter dashboard,
the generated parts of the manifest and the Java table of platforms.

The card and the view are the same for every TV. The plugin's code works out which integration a TV belongs to and
publishes what its keys are as card data, which the templates read as data.tv. A key the TV lacks is not drawn.

Everything this writes is generated. Edit this file or tools/platforms.py, run it and commit the result.
"""
import json
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from platforms import KEYS, PLATFORMS, STARTER_APPS

ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / 'kiosk-satellite-plugin.json'
JAVA_TABLE = ROOT / 'src/io/github/jquatier/tvremote/PlatformTable.java'
PLUGIN = 'tv-remote'
CARD = 'remote'
VIEW = 'remote'
MIN_APP_VERSION = '2026.12.29'  # Plugin views.

GAP = 8
RADIUS = 12
PER_ROW = 4  # App and custom button tiles in a row.
MAX_APPS = 16  # The most rows the plugin's Apps list holds.
MAX_BUTTONS = 12  # The most rows a card's Custom buttons list holds.
CUSTOM = 'Custom'
BUTTON_PLACES = {'card': 'On the card', 'more': 'In More keys'}

# The movable sections in the order they are drawn, with the name of each one's setting and where it starts.
SECTIONS = {
    'nav_keys': ('Back, Home and Menu', 'card'),
    'volume': ('Volume', 'card'),
    'media': ('Media keys', 'card'),
    'apps_place': ('Apps', 'card'),
    'text_keys': ('Search, voice, keyboard, delete, enter', 'more'),
    'tv_keys': ('Settings, info, captions, record, stop', 'more'),
    'channels': ('Channels, guide and live TV', 'more'),
    'numpad': ('Numpad', 'more'),
    'colors': ('Color keys', 'hidden'),
}

# What the templates read from data.tv, which Tvs.java publishes. tools/check_templates.py holds the templates
# to these names and the Java tests hold the code to them.
DATA_FIELDS = ['tvs', 'platforms', 'domains', 'view', 'list']
TV_FIELDS = ['platform', 'integration']
PLATFORM_FIELDS = ['name', 'keys', 'long', 'burst', 'text', 'power', 'apps', 'activity', 'on']
APP_FIELDS = ['label', 'icon', 'service', 'data', 'ids', 'tv']
# Keys that take a long press, and keys that are sent several times while held: how often and how far apart.
LONG_KEYS = ['home']
BURST_KEYS = {'volume_up': (5, 0.1), 'volume_down': (5, 0.1), 'delete': (8, 0.05)}


def call(service, entity, data=None):
    action = {'action': 'perform-action', 'perform_action': service, 'target': {'entity_id': entity}}
    if data:
        action['data'] = data
    return action


def link(command, *parts):
    """Runs one of the plugin's commands with these expressions as its arguments."""
    return {'action': 'navigate',
            'navigation_path': f"='ks://plugin/{PLUGIN}/{command}'" + ''.join(f" + '/' + encode({part})" for part in parts)}


def icon(name, color='skin.text'):
    return {'type': 'icon', 'icon': name, 'size': '=bh * 0.5', 'color': color}


def label(text, scale=0.36):
    return {'type': 'text', 'text': text, 'size': f'=bh * {scale}', 'weight': 'medium', 'color': 'skin.text', 'align': 'center', 'max_lines': 1}


def button(child, tap, hold=None, width=None, visible=None, fill='skin.box', height='=bh'):
    """A key. Its size follows the Button size setting, read as bh."""
    block = {'type': 'box', 'height': height, 'radius': RADIUS, 'fill': fill, 'align': 'center', 'child': child, 'tap': tap}
    if width:
        block['width'] = width
    else:
        block['flex'] = 1
    if hold:
        block['hold'] = hold
    if visible:
        block['visible'] = visible
    return block


def row(children, visible):
    return {'type': 'row', 'gap': GAP, 'visible': visible, 'children': children}


def tile_rows(items, template, visible, most):
    """Tiles in rows of PER_ROW that share the row's width, so three or four apps fill the card from edge to edge."""
    return [{
        'type': 'repeat', 'direction': 'row', 'fill': True, 'gap': GAP,
        'items': f'=slice({items}, {start}, {start + PER_ROW})',
        'visible': f'={visible} && len({items}) > {start}',
        'template': template,
    } for start in range(0, most, PER_ROW)]


def tile(icon_expr, label_expr, tap, active='false', visible=None):
    """An icon over a label, for apps and custom buttons. It takes the width its row gives it."""
    block = {
        'type': 'box', 'height': '=bh * 1.3', 'radius': RADIUS, 'fill': 'skin.box',
        'border': f'={active} ? acc : alpha(skin.text, 0)', 'border_width': 2, 'align': 'center',
        'tap': tap,
        'child': {'type': 'column', 'gap': 3, 'align': 'center', 'justify': 'center', 'children': [
            {'type': 'icon', 'icon': icon_expr, 'size': '=bh * 0.5', 'color': f'={active} ? acc : skin.text'},
            {'type': 'text', 'text': label_expr, 'size': '=max(11, bh * 0.25)', 'color': 'skin.muted', 'align': 'center', 'max_lines': 1},
        ]},
    }
    if visible:
        block['visible'] = visible
    return block


# The TV the full-screen remote controls: the one picked in its row of names, else the one its link names, as in
# ks://view/tv-remote/remote/remote.bedroom, else the plugin's own.
VIEW_TV = "state.tv ?? view.args[0] ?? data.tv.view ?? ''"


def platform_of(entity, tv=None):
    """The expression for what the plugin published about this TV's platform. A TV the plugin has not published
    yet, such as one only a link names, goes by its entity's domain, as it does in the plugin's code."""
    tv = tv or f'data.tv.tvs[{entity}]'
    return f'data.tv.platforms[{tv} != null ? {tv}.platform : data.tv.domains[entity({entity}).domain]]'


# The plugin setting that shows each section in the full-screen remote.
VIEW_SHOWS = {
    'nav_keys': 'viewNavKeys', 'volume': 'viewVolumeKeys', 'media': 'viewMedia', 'apps_place': 'viewApps', 'text_keys': 'viewTextKeys',
    'tv_keys': 'viewTvKeys', 'channels': 'viewChannels', 'numpad': 'viewNumpad', 'colors': 'viewColors',
}
VIEW_LEFT = ('nav_keys', 'volume')
VIEW_RIGHT = ('media', 'apps_place', 'text_keys', 'tv_keys', 'channels', 'numpad', 'colors')


class Remote:
    """The remote's blocks, for the card and its popup or for the full-screen view."""

    def __init__(self, view=False):
        self.view = view

    # Values every block reads. The popup and the view have settings and no entity of their own, so the TV is read
    # by its ID. Empty entity settings read as '' or are missing.
    def let(self):
        if self.view:
            own = {
                'bh': "=view.layout == 'roomy' ? 56 : 46",
                'e': '=' + VIEW_TV,
                'mp': "=''",
                've': "=config.viewVolume ?? ''",
                'acc': '=skin.primary',
            }
        else:
            own = {
                'bh': '=config.button_size ?? 44',
                'e': "=config.entity ?? ''",
                'mp': "=config.media_player ?? ''",
                've': "=config.volume_entity ?? ''",
                'acc': "=config.accent == null || config.accent == '' || config.accent == 'default' ? skin.primary : config.accent",
                'user_buttons': '=config.buttons ?? []',
                # Room around the navigation pad, on top of the gap every block has.
                'sp': '=config.pad_spacing ?? 12',
            }
        return {
            **own,
            # What the plugin found out about the TV, then its platform, which is null for a TV it cannot control.
            'tv': '=data.tv.tvs[e]',
            'p': '=' + platform_of('e', 'tv'),
            'k': '=p.keys',
            'ext': '=len(ve) > 0',
            'vp': '=ext ? ve : mp',
            'tv_on': "=len(e) > 0 && contains(p.on ?? ['on'], state(e))",
            'cur': "=p.activity == null ? '' : (attr(e, p.activity) ?? '')",
            'apps': "=filter(p.apps ?? [], a => len(a.tv ?? '') == 0 || a.tv == e)",
        }

    # Actions.

    def key(self, name):
        """Sends a key with the action the plugin published for it."""
        assert name in KEYS, name
        return call(f'=k.{name}.service', '=e', f'=k.{name}.data')

    def long(self, name):
        """A long press, where the platform can hold a key."""
        assert name in LONG_KEYS, name
        return call(f'=p.long.{name}.service', '=e', f'=p.long.{name}.data')

    def burst(self, name):
        """A key sent several times in one call, where the platform takes a count."""
        assert name in BURST_KEYS, name
        return call(f'=p.burst.{name}.service', '=e', f'=p.burst.{name}.data')

    def keyboard(self, entity='e'):
        """Asks for text and hands it to the plugin, which knows how this TV takes text. The dialog is part of the
        action and its answer reads as value. A link's argument holds at most 256 characters."""
        return {**link('text', entity, 'value'),
                'input': {'type': 'text', 'title': 'Send text to the TV', 'placeholder': 'Type here', 'max_length': 250}}

    def power(self, entity='e', platform='p'):
        if self.view:
            return call(f"={platform}.power.service ?? 'homeassistant.toggle'", f'={entity}', f'={platform}.power.data')
        return call(f"=len(config.power_entity ?? '') > 0 ? 'homeassistant.toggle' : ({platform}.power.service ?? 'homeassistant.toggle')",
                    f"=len(config.power_entity ?? '') > 0 ? config.power_entity : {entity}")

    def have(self, *names):
        """True while the TV has one of these keys."""
        return '(' + ' || '.join(f'k.{name} != null' for name in names) + ')'

    def kb(self, child, name, hold=None, **more):
        """A key's button, drawn only while the TV has the key."""
        return button(child, self.key(name), hold=hold, visible=f'=k.{name} != null', **more)

    def shown(self, section, place, also=None):
        """True while the section belongs here: by its place setting on the card and in its popup, by its switch in the view."""
        test = f'config.{VIEW_SHOWS[section]} != false' if self.view else f"(config.{section} ?? '{SECTIONS[section][1]}') == '{place}'"
        return f'={test} && {also}' if also else '=' + test

    def sections(self, place):
        """Every movable section by name, each a list of blocks."""
        kb, shown, have = self.kb, self.shown, self.have
        nav = row([
            kb(icon('mdi:arrow-left'), 'back'),
            kb(icon('mdi:home'), 'home', hold=self.long('home')),
            kb(icon('mdi:menu'), 'menu'),
        ], shown('nav_keys', place, have('back', 'home', 'menu')))

        muted = "attr(vp, 'is_volume_muted') == true"
        mute_icon = icon('mdi:volume-mute', f'={muted} ? acc : skin.text')
        # The TV's own volume keys, unless a volume device is set: then that device's.
        volume_own = row([
            kb(icon('mdi:volume-minus'), 'volume_down', hold=self.burst('volume_down')),
            kb(mute_icon, 'mute'),
            kb(icon('mdi:volume-plus'), 'volume_up', hold=self.burst('volume_up')),
        ], shown('volume', place, '!ext && ' + have('volume_down', 'mute', 'volume_up')))
        volume_ext = row([
            button(icon('mdi:volume-minus'), call('media_player.volume_down', '=ve')),
            button(mute_icon, call('media_player.volume_mute', '=ve', {'is_volume_muted': "=!(attr(ve, 'is_volume_muted') == true)"})),
            button(icon('mdi:volume-plus'), call('media_player.volume_up', '=ve')),
        ], shown('volume', place, 'ext'))
        slider = {
            'type': 'slider', 'min': 0, 'max': 1, 'step': 0.02, 'height': '=bh * 0.64', 'radius': RADIUS,
            'value': "=attr(vp, 'volume_level') ?? 0", 'color': '=acc', 'track': 'skin.box',
            'visible': shown('volume', place, "len(vp) > 0 && attr(vp, 'volume_level') != null"),
            'on_change': call('media_player.volume_set', '=vp', {'volume_level': '=value'}),
        }

        media = row([
            kb(icon('mdi:skip-previous'), 'previous'),
            kb(icon('mdi:rewind'), 'rewind'),
            kb(icon('mdi:play-pause'), 'play_pause'),
            kb(icon('mdi:fast-forward'), 'fast_forward'),
            kb(icon('mdi:skip-next'), 'next'),
        ], shown('media', place, have('previous', 'rewind', 'play_pause', 'fast_forward', 'next')))

        # The plugin's Apps setting, as the plugin worked each row out for this platform.
        apps = tile_rows('apps', tile(
            '=item.icon', '=item.label', call('=item.service', '=e', '=item.data'),
            active='tv_on && len(cur) > 0 && contains(item.ids, cur)',
        ), shown('apps_place', place)[1:], MAX_APPS)

        text_keys = row([
            kb(icon('mdi:magnify'), 'search'),
            kb(icon('mdi:microphone'), 'assist'),
            button(icon('mdi:keyboard-outline'), self.keyboard(), visible='=p.text == true'),
            kb(icon('mdi:backspace-outline'), 'delete', hold=self.burst('delete')),
            kb(icon('mdi:keyboard-return'), 'enter'),
        ], shown('text_keys', place, '(p.text == true || ' + have('search', 'assist', 'delete', 'enter')[1:]))
        tv_keys = row([
            kb(icon('mdi:cog'), 'settings'),
            kb(icon('mdi:information-outline'), 'info'),
            kb(icon('mdi:closed-caption'), 'captions'),
            kb(icon('mdi:record-circle-outline'), 'record'),
            kb(icon('mdi:stop'), 'stop'),
        ], shown('tv_keys', place, have('settings', 'info', 'captions', 'record', 'stop')))
        channels = row([
            kb(label('CH −'), 'channel_down'),
            kb(icon('mdi:television-guide'), 'guide'),
            kb(icon('mdi:television-classic'), 'tv'),
            kb(label('CH +'), 'channel_up'),
        ], shown('channels', place, have('channel_down', 'guide', 'tv', 'channel_up')))

        digit = lambda n: button(label(str(n), scale=0.45), self.key(f'n{n}'), height='=bh * 1.15')
        blank = {'type': 'spacer', 'flex': 1}
        # A TV has every digit or none.
        numpad = {'type': 'column', 'gap': GAP, 'visible': shown('numpad', place, 'k.n0 != null'), 'children': [
            row([digit(1), digit(2), digit(3)], '=true'), row([digit(4), digit(5), digit(6)], '=true'),
            row([digit(7), digit(8), digit(9)], '=true'), row([blank, digit(0), blank], '=true')]}
        colors = row([
            kb({'type': 'spacer', 'size': 1}, name, fill=color, height='=bh * 0.7')
            for name, color in (('red', '#e53935'), ('green', '#43a047'), ('yellow', '#fdd835'), ('blue', '#1e88e5'))
        ], shown('colors', place, have('red', 'green', 'yellow', 'blue')))

        return {
            'nav_keys': [nav],
            'volume': [volume_own, volume_ext, slider],
            'media': [media],
            'apps_place': apps,
            'text_keys': [text_keys],
            'tv_keys': [tv_keys],
            'channels': [channels],
            'numpad': [numpad],
            'colors': [colors],
        }

    def custom_buttons(self, place):
        """The card's own buttons that are set to this place. A key goes to the plugin, which knows the TV's action."""
        domain = 'entity(item.target).domain'
        run = (f"={domain} == 'script' || {domain} == 'scene' ? 'homeassistant.turn_on' : "
               f"{domain} == 'button' || {domain} == 'input_button' ? {domain} + '.press' : 'homeassistant.toggle'")
        custom_icon = "=len(item.icon ?? '') > 0 ? item.icon : 'mdi:gesture-tap-button'"
        here = f"filter(user_buttons, b => (b.place ?? '{BUTTON_PLACES['card']}') == '{BUTTON_PLACES[place]}')"
        return tile_rows(here, {'type': 'stack', 'height': '=bh * 1.3', 'children': [
            tile(custom_icon, '=item.label', link('key', 'e', 'item.key'), visible="=item.kind != 'Run an entity'"),
            tile(custom_icon, '=item.label', call(run, '=item.target'), visible="=item.kind == 'Run an entity'"),
        ]}, 'true', MAX_BUTTONS)

    def movable(self, place, names=None):
        """The sections at this place, every one or the named ones, with the custom buttons after the apps."""
        blocks = []
        for name, section in self.sections(place).items():
            if names is not None and name not in names:
                continue
            blocks += section
            if name == 'apps_place' and not self.view:
                blocks += self.custom_buttons(place)
        return blocks

    def pad(self, height, mode, hold, double_tap, shown):
        """The navigation pad. The plugin's renderer draws it and sends its keys by what it knows about the TV."""
        return {
            'type': 'texture', 'renderer': 'navpad', 'touch': True, 'height': height,
            # Nothing to press on a TV whose integration the plugin does not know.
            # Nor with navigation set to none, for a remote of buttons only.
            'visible': f'=({shown}) && (tv == null || p != null)',
            'args': {
                'entity': '=e',
                'mode': mode,
                'hold': hold,
                'double_tap': double_tap,
                'dark': '=skin.dark',
                'bg': '=skin.card',
                'box': '=skin.box',
                'fg': '=skin.text',
                'muted': '=skin.muted',
                'accent': '=acc',
            },
        }

    def hints(self, missing):
        """What to do while the remote cannot work."""
        note = lambda text, visible: {'type': 'text', 'text': text, 'color': 'skin.muted', 'align': 'center', 'max_lines': 3, 'visible': visible}
        return [
            note(missing, '=len(e) == 0'),
            note("='TV Remote does not work with the ' + (tv.integration ?? 'unknown') + ' integration yet.'", '=tv != null && p == null'),
        ]

    # The card.

    def template(self):
        # The More keys button shows only while the popup has something in it.
        in_more = ' || '.join(f"(config.{section} ?? '{SECTIONS[section][1]}') == 'more'" for section in SECTIONS)
        in_more += f" || any(user_buttons, b => b.place == '{BUTTON_PLACES['more']}')"
        header = lambda visible: row([
            button(icon('mdi:power', '=tv_on ? acc : skin.muted'), self.power(), width='=bh'),
            {'type': 'spacer', 'flex': 1},
            button(icon('mdi:keyboard-outline'), self.keyboard(), width='=bh', visible='=p.text == true'),
            button(icon('mdi:dots-horizontal'), {'action': 'popup'}, width='=bh', visible='=' + in_more),
        ], visible)
        pad = self.pad('=config.pad_size ?? 220', "=config.nav ?? 'dpad'", "=config.hold ?? 'repeat'", "=config.double_tap ?? 'none'",
                       "(config.nav ?? 'dpad') != 'none'")
        # Side by side, for a landscape screen: the pad alone on the left, and the header with every button on the
        # right. The pad and the header are drawn twice and shown once, the buttons once: alone in their row they
        # take the whole width.
        side = "(config.layout ?? 'stacked') == 'side'"
        has_header = '(config.show_header ?? true)'
        has_pad = "(config.nav ?? 'dpad') != 'none' && (tv == null || p != null)"
        has_buttons = ' || '.join(f"(config.{name} ?? '{SECTIONS[name][1]}') == 'card'" for name in SECTIONS)
        has_buttons += f" || any(user_buttons, b => (b.place ?? '{BUTTON_PLACES['card']}') == '{BUTTON_PLACES['card']}')"
        has_right = f'({side} && {has_header}) || {has_buttons}'
        space = lambda: {'type': 'spacer', 'size': '=sp'}
        group = lambda children, visible, **more: {'type': 'column', 'gap': GAP, 'align': 'stretch', 'visible': visible, 'children': children, **more}
        return {
            'type': 'box', 'padding': '=size.inset', 'let': self.let(),
            # Keep a touch between two buttons from opening the popup.
            'tap': {'action': 'none'}, 'hold': {'action': 'none'},
            'child': {'type': 'column', 'gap': GAP, 'align': 'stretch', 'children': [
                *self.hints("Pick a TV in this card's settings."),
                header(f'=!({side}) && {has_header}'),
                group([space(), pad, space()], f'=!({side}) && {has_pad}', gap=0),
                {'type': 'row', 'gap': f'={GAP * 2} + sp', 'align': 'start', 'visible': f'=({side} && {has_pad}) || {has_right}', 'children': [
                    group([pad], f'={side} && {has_pad}', flex=1),
                    group([header(f'={side} && {has_header}'), *self.movable('card')], '=' + has_right, flex=1),
                ]},
            ]},
        }

    def popup(self):
        return {
            'type': 'box', 'padding': 12, 'let': self.let(),
            'child': {'type': 'column', 'gap': GAP, 'align': 'stretch', 'children': self.movable('more')},
        }

    # The full-screen remote.

    def view_template(self):
        """One page: the pad beside the keys on a wide screen, everything in one column on a narrow one."""
        sections = self.sections(None)
        pad = self.pad("=view.layout == 'roomy' ? 320 : view.layout == 'short' ? 200 : 260",
                       "=config.viewNav == 'Touchpad' ? 'touchpad' : 'dpad'", 'repeat', 'none', "config.viewNav != 'None'")
        left = [pad, *(block for name in VIEW_LEFT for block in sections[name])]
        right = [block for name in VIEW_RIGHT for block in sections[name]]
        # A side with everything switched off leaves its room to the other.
        on = lambda names: ' || '.join(f'config.{VIEW_SHOWS[name]} != false' for name in names)
        has_left = f"=config.viewNav != 'None' || {on(VIEW_LEFT)}"
        has_right = '=' + on(VIEW_RIGHT)
        panel = lambda children, **more: {
            'type': 'box', 'fill': 'skin.card', 'border': 'skin.border', 'radius': 24, 'padding': 16, **more,
            'child': {'type': 'column', 'gap': GAP, 'align': 'stretch', 'children': children}}
        # With more than one TV on the kiosk, a row of names picks which one the view controls.
        switcher = {
            'type': 'repeat', 'direction': 'wrap', 'gap': GAP, 'items': '=data.tv.list ?? []',
            'visible': '=len(data.tv.list ?? []) > 1',
            'template': {
                'type': 'box', 'radius': 999, 'padding': [8, 16], 'fill': '=item == e ? acc : skin.box',
                'tap': {'action': 'view-state', 'vars': {'tv': '=item'}},
                'child': {'type': 'text', 'text': '=name(item) ?? item', 'size': 14, 'weight': 'medium', 'max_lines': 1,
                          'color': "=item == e ? '#ffffff' : skin.text"},
            },
        }
        # The header's actions are worked out outside the page, where the names under let do not reach.
        entity = f'({VIEW_TV})'
        return {
            'actions': {
                'keyboard': self.keyboard(entity),
                'power': self.power(entity, platform_of(entity)),
            },
            'type': 'scroll', 'direction': 'vertical', 'padding': [12, 24, 24, 24], 'gap': 12, 'let': self.let(),
            'children': [
                *self.hints('Pick a TV under Settings > Plugin Manager > TV Remote, or add a TV Remote card to a dashboard.'),
                switcher,
                {'type': 'row', 'gap': 16, 'align': 'start', 'visible': "=view.layout != 'narrow'",
                 'children': [panel(left, flex=1, visible=has_left), panel(right, flex=1, visible=has_right)]},
                {**panel(left + right), 'visible': "=view.layout == 'narrow'"},
            ],
        }


def domains():
    return sorted({platform.domain for platform in PLATFORMS})


def dashboard_template():
    """A dashboard to start from: the remote, with the lights and scenes people reach for while watching."""
    return {
        'icon': 'mdi:television',
        'slots': {
            # Other things have remotes too, so a name that sounds like a TV comes first.
            'tv': {'domain': domains(), 'prefer': ['tv', 'television', 'android', 'google', 'shield', 'chromecast']},
            'lights': {'domain': 'light', 'count': 6, 'avoid': ['screen', 'display', 'backlight']},
            'scenes': {'domain': ['scene', 'script'], 'count': 4, 'recent': True},
        },
        'views': [{
            'path': 'tv', 'title': 'TV', 'icon': 'mdi:television', 'max_columns': 2,
            'sections': [
                {'cards': [{'type': f'plugin:{PLUGIN}/{CARD}', 'entity': '@tv.0', 'grid_options': {'columns': 12}}]},
                {'cards': [
                    {'type': 'heading', 'heading': 'Lights'},
                    {'for_each': 'lights', 'type': 'tile', 'entity': '@item', 'grid_options': {'columns': 6, 'rows': 1}},
                    {'type': 'heading', 'heading': 'Scenes'},
                    {'for_each': 'scenes', 'type': 'button', 'entity': '@item', 'grid_options': {'columns': 6}},
                ]},
            ],
        }],
    }


# The manifest.

def preset_names():
    """Every app a platform has a preset for, in the order they are first listed."""
    names = []
    for platform in PLATFORMS:
        names += [preset[0] for preset in platform.presets if preset[0] not in names]
    return names


def card_settings():
    """The card's settings, at most 24."""
    choice = lambda value, text: {'value': value, 'label': text}
    place = lambda key: {'key': key, 'type': 'select', 'name': SECTIONS[key][0], 'default': SECTIONS[key][1],
                         'options': [choice('card', 'On the card'), choice('more', 'In More keys'), choice('hidden', 'Hidden')]}
    return [
        {'key': 'entity', 'type': 'entity', 'name': 'TV', 'domains': domains()},
        {'key': 'media_player', 'type': 'entity', 'name': 'Media player (volume slider)', 'domains': ['media_player']},
        {'key': 'volume_entity', 'type': 'entity', 'name': 'Volume device (soundbar or receiver)', 'domains': ['media_player']},
        {'key': 'power_entity', 'type': 'entity', 'name': 'Power device (instead of the power key)',
         'domains': ['switch', 'media_player', 'remote', 'input_boolean', 'light', 'script']},
        {'key': 'layout', 'type': 'select', 'name': 'Layout', 'default': 'stacked',
         'options': [choice('stacked', 'Stacked (portrait)'), choice('side', 'Side by side (landscape)')]},
        {'key': 'nav', 'type': 'select', 'name': 'Navigation', 'default': 'dpad',
         'options': [choice('dpad', 'D-pad'), choice('touchpad', 'Touchpad'), choice('none', 'None')]},
        {'key': 'hold', 'type': 'select', 'name': 'Hold a direction', 'default': 'repeat',
         'options': [choice('repeat', 'Repeat'), choice('long', 'Long press')]},
        {'key': 'double_tap', 'type': 'select', 'name': 'Touchpad double tap', 'default': 'none',
         'options': [choice('none', 'Nothing'), choice('back', 'Back'), choice('play_pause', 'Play/pause')]},
        {'key': 'pad_size', 'type': 'number', 'name': 'Navigation pad height', 'min': 120, 'max': 480, 'step': 20, 'default': 220},
        {'key': 'pad_spacing', 'type': 'number', 'name': 'Navigation pad spacing', 'min': 0, 'max': 48, 'step': 4, 'default': 12},
        {'key': 'button_size', 'type': 'number', 'name': 'Button size', 'min': 32, 'max': 96, 'step': 4, 'default': 44},
        {'key': 'accent', 'type': 'color', 'name': 'Accent'},
        {'key': 'show_header', 'type': 'switch', 'name': 'Header: power, keyboard and More keys', 'default': True},
        *[place(key) for key in ('nav_keys', 'volume', 'media', 'apps_place')],
        {'key': 'buttons', 'type': 'list', 'name': 'Custom buttons', 'addTitle': 'Add button', 'maxItems': MAX_BUTTONS,
         'row': {'title': 'label', 'subtitle': ['key', 'target'], 'icon': 'icon'},
         'fields': [
             {'key': 'label', 'type': 'string', 'title': 'Label', 'required': True},
             {'key': 'icon', 'type': 'icon', 'title': 'Icon'},
             {'key': 'kind', 'type': 'select', 'title': 'Does', 'options': ['Send a key', 'Run an entity']},
             {'key': 'key', 'type': 'string', 'title': 'Key, by the name the TV knows it by', 'required': True,
              'visibleWhen': {'key': 'kind', 'equals': 'Send a key'}},
             {'key': 'target', 'type': 'entity', 'title': 'Entity', 'required': True,
              'domains': ['script', 'scene', 'switch', 'input_boolean', 'light', 'button', 'input_button', 'automation'],
              'visibleWhen': {'key': 'kind', 'equals': 'Run an entity'}},
             {'key': 'place', 'type': 'select', 'title': 'Shows', 'options': list(BUTTON_PLACES.values())},
         ]},
        *[place(key) for key in ('text_keys', 'tv_keys', 'channels', 'numpad', 'colors')],
    ]


def plugin_settings():
    """The plugin's own settings: what every card and the view share on this kiosk."""
    pad = 'Navigation pad'
    view = 'Full-screen remote'
    return [
        {'key': 'apps', 'type': 'list', 'title': 'Apps', 'group': 'Apps', 'addTitle': 'Add app', 'maxItems': MAX_APPS,
         'description': 'The apps every TV Remote card and the full-screen remote show, in this order. Remove the ones you do not use.',
         'row': {'title': 'app', 'subtitle': ['label', 'link', 'tv'], 'icon': 'icon'},
         'default': [{'app': name} for name in STARTER_APPS],
         'fields': [
             {'key': 'app', 'type': 'select', 'title': 'App', 'options': preset_names() + [CUSTOM]},
             {'key': 'link', 'type': 'string', 'title': 'Deep link or app ID', 'required': True,
              'visibleWhen': {'key': 'app', 'equals': CUSTOM}},
             {'key': 'label', 'type': 'string', 'title': 'Label'},
             {'key': 'icon', 'type': 'icon', 'title': 'Icon'},
             {'key': 'tv', 'type': 'entity', 'title': 'Only on this TV', 'domains': domains()},
         ]},
        {'key': 'viewTv', 'type': 'entity', 'title': 'TV', 'default': '', 'domains': domains(), 'group': view,
         'description': "The TV the full-screen remote and the plugin's actions control. Left empty, they use the TV of a TV Remote card."},
        {'key': 'viewVolume', 'type': 'entity', 'title': 'Volume device', 'default': '', 'domains': ['media_player'], 'group': view,
         'description': "A soundbar or receiver whose volume the full-screen remote changes instead of the TV's."},
        {'key': 'viewNav', 'type': 'select', 'title': 'Navigation', 'default': 'D-pad', 'options': ['D-pad', 'Touchpad', 'None'], 'group': view},
        *({'key': VIEW_SHOWS[section], 'type': 'boolean', 'title': 'Show ' + (SECTIONS[section][0] if section == 'nav_keys' else SECTIONS[section][0][0].lower() + SECTIONS[section][0][1:]),
           'default': section != 'colors', 'group': view} for section in SECTIONS),
        {'key': 'holdMs', 'type': 'number', 'title': 'Hold delay', 'default': 400, 'min': 200, 'max': 1000, 'step': 50, 'unit': 'ms', 'group': pad,
         'description': 'How long a press is held before it repeats or counts as a long press.'},
        {'key': 'repeatMs', 'type': 'number', 'title': 'Repeat interval', 'default': 140, 'min': 80, 'max': 400, 'step': 20, 'unit': 'ms', 'group': pad,
         'description': 'Time between repeated keys while a direction is held.'},
        {'key': 'sensitivity', 'type': 'select', 'title': 'Touchpad sensitivity', 'default': 'Medium', 'options': ['Low', 'Medium', 'High'], 'group': pad,
         'description': 'How far a finger travels on the touchpad for each step.'},
    ]


# Commands for gestures, the drawer and Home Assistant buttons, each with the key it sends to the plugin's TV.
QUICK_COMMANDS = {
    'power': ('Power', None),
    'home': ('Home', 'home'),
    'back': ('Back', 'back'),
    'playPause': ('Play or pause', 'play_pause'),
    'mute': ('Mute', 'mute'),
    'volumeUp': ('Volume up', 'volume_up'),
    'volumeDown': ('Volume down', 'volume_down'),
}


def commands():
    return [
        *[{'id': command, 'title': title} for command, (title, _) in QUICK_COMMANDS.items()],
        # The card and the view run these two with arguments. Without arguments they do nothing.
        {'id': 'key', 'title': 'Send a key (used by the card)'},
        {'id': 'text', 'title': 'Send text (used by the card)'},
    ]


def manifest_text():
    """The manifest with its generated parts. Its ID, name, version, description, author and license are kept."""
    manifest = json.loads(MANIFEST.read_text(encoding='utf-8'))
    manifest['minAppVersion'] = MIN_APP_VERSION
    manifest['icon'] = 'icon.png'
    manifest['capabilities'] = ['dashboard.card', 'dashboard.template', 'view', 'ha', 'host.read']
    manifest['settings'] = plugin_settings()
    manifest['commands'] = commands()
    manifest['buttons'] = [{
        'id': 'checkTvs', 'title': 'Check TVs', 'label': 'Check', 'group': 'TVs',
        'description': 'Lists every TV the cards and these settings name, with the integration Home Assistant reports for it.',
    }]
    manifest['views'] = [{
        'key': VIEW, 'title': 'TV Remote', 'icon': 'mdi:remote-tv', 'layout': 'standard', 'quickControls': True,
        'template': 'views/remote.json',
        'actions': [{'id': 'keyboard', 'label': 'Keyboard', 'icon': 'mdi:keyboard-outline'},
                    {'id': 'power', 'label': 'Power', 'icon': 'mdi:power'}],
    }]
    names = ' and '.join(dict.fromkeys(part for platform in PLATFORMS for part in platform.name.split(' / ')))
    manifest['dashboard'] = {
        'cards': [{
            'key': CARD, 'name': 'TV Remote', 'icon': 'mdi:remote-tv', 'group': 'controls',
            'description': f'A remote for {names}: D-pad or touchpad, volume, media keys, apps and more.',
            'template': 'cards/remote.json', 'size': {'columns': 6, 'rows': 'auto'},
            'popup': {'template': 'cards/remote-more.json', 'name': 'More keys', 'icon': 'mdi:dialpad'},
            'settings': card_settings(),
        }],
        'templates': [{
            'key': 'tv-room', 'name': 'TV Room', 'description': 'A TV remote with the lights and scenes you reach for while watching.',
            'template': 'templates/tv-room.json', 'preview': 'templates/tv-room.png',
        }],
    }
    return json.dumps(manifest, indent=2, ensure_ascii=False) + '\n'


# The Java table.

def java_text():
    """PlatformTable.java: tools/platforms.py for the plugin's code."""
    text = json.dumps
    cells = lambda entry: '{' + ', '.join(text(cell) for cell in entry) + '}'
    entries = []
    for p in PLATFORMS:
        entries.append(
            f'        new Platform({text(p.integration)}, {text(p.name)}, {text(p.domain)}, {text(p.service)}, {text(p.field)},\n'
            f'            {text(p.hold_field)}, {text(p.repeat_fields[0])}, {text(p.repeat_fields[1])}, {"null" if p.text_prefix is None else text(p.text_prefix)},\n'
            f'            {text(p.launch[0])}, {text(p.launch[1])}, {text(p.power)}, {text(p.activity)},\n'
            f'            new String[] {cells(p.on_states)},\n'
            f'            new String[][] {{{", ".join(cells([name, p.keys[name]]) for name in KEYS if name in p.keys)}}},\n'
            '            new String[][] {\n' + ''.join(f'                {cells(preset)},\n' for preset in p.presets) +
            '            }),\n')
    bursts = ''.join(f'        {cells([name, str(times), str(delay)])},\n' for name, (times, delay) in BURST_KEYS.items())
    quick = ''.join(f'        {{{text(command)}, {"null" if key is None else text(key)}}},\n' for command, (_, key) in QUICK_COMMANDS.items())
    return (
        '// SPDX-License-Identifier: Apache-2.0\n'
        'package io.github.jquatier.tvremote;\n\n'
        '/** Generated by tools/gen_templates.py from tools/platforms.py. Edit those and run the generator. */\n'
        'final class PlatformTable {\n'
        '    private PlatformTable() {}\n\n'
        '    static final Platform[] ALL = {\n' + ''.join(entries) + '    };\n\n'
        '    /** Keys that take a long press. */\n'
        f'    static final String[] LONG_KEYS = {cells(LONG_KEYS)};\n\n'
        '    /** Keys sent several times while held: the key, how often and how many seconds apart. */\n'
        '    static final String[][] BURST_KEYS = {\n' + bursts + '    };\n\n'
        "    /** The plugin's commands for gestures and shortcuts, each with the key it sends. Power has none. */\n"
        '    static final String[][] QUICK_COMMANDS = {\n' + quick + '    };\n\n'
        f'    static final String CUSTOM_APP = {text(CUSTOM)};\n'
        f'    static final int MAX_APPS = {MAX_APPS};\n'
        '}\n')


def render(block):
    return json.dumps(block, indent=1, ensure_ascii=False) + '\n'


def outputs():
    """Every generated file by its path, with its text and the most bytes Kiosk Satellite takes for it."""
    card, view = Remote(), Remote(view=True)
    return {
        'assets/cards/remote.json': (render(card.template()), 64 * 1024),
        'assets/cards/remote-more.json': (render(card.popup()), 64 * 1024),
        'assets/views/remote.json': (render(view.view_template()), 128 * 1024),
        'assets/templates/tv-room.json': (render(dashboard_template()), 128 * 1024),
        MANIFEST.name: (manifest_text(), 32 * 1024),
        str(JAVA_TABLE.relative_to(ROOT)): (java_text(), None),
    }


if __name__ == '__main__':
    files = outputs()
    for name, (text, limit) in files.items():
        if limit and len(text.encode()) > limit:
            raise SystemExit(f'{name} is larger than {limit // 1024} KB')
        path = ROOT / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(text, encoding='utf-8')
        print(f'{name}: {len(text.encode())} bytes')
    # A template that was renamed or removed leaves nothing behind in the package.
    for folder in ('cards', 'views', 'templates'):
        for stale in (ROOT / 'assets' / folder).glob('*.json'):
            if f'assets/{folder}/{stale.name}' not in files:
                stale.unlink()
                print(f'Removed assets/{folder}/{stale.name}')
