#!/usr/bin/env python3
"""Check what tools/gen_templates.py writes against Kiosk Satellite's limits, against what is committed and against
the plugin's code, without a device."""
import json
import re
import struct
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import gen_templates as gen
from platforms import KEYS, PLATFORMS, STARTER_APPS

ROOT = Path(__file__).resolve().parents[1]
RESERVED = {'type', 'grid_options', 'visibility', 'tap_action', 'hold_action', 'double_tap_action', 'view_layout', 'layout_options', 'background_color'}
ROW_TYPES = ('string', 'boolean', 'number', 'select', 'color', 'entity', 'icon', 'dashboard', 'cameraView')
# What an expression reads without a let: the names and functions of docs/dashboard-cards.md and docs/views.md.
NAMES = {'card', 'entity', 'config', 'skin', 'size', 'now', 'views', 'view', 'forecast', 'data', 'player', 'calendars', 'todo_lists',
         'item', 'index', 'value', 'user', 'state', 'true', 'false', 'null'}
FUNCTIONS = {'state', 'attr', 'entity', 'name', 'icon', 'text', 'active', 'color', 'domain_color', 'mix', 'alpha', 'date', 'time', 'ago',
             'minutes_until', 'hours_until', 'days_until', 'round', 'floor', 'ceil', 'abs', 'min', 'max', 'clamp', 'sin', 'cos', 'tan',
             'atan2', 'sqrt', 'pow', 'num', 'str', 'lower', 'upper', 'len', 'contains', 'join', 'fixed', 'pad', 'slice', 'filter', 'find',
             'map', 'count', 'any', 'all', 'sum', 'encode'}
errors = []


def check(ok, message):
    if not ok and message not in errors:
        errors.append(message)


def strings(node):
    if isinstance(node, dict):
        for value in node.values():
            yield from strings(value)
    elif isinstance(node, list):
        for value in node:
            yield from strings(value)
    elif isinstance(node, str):
        yield node


def blocks(node):
    if isinstance(node, dict):
        yield node
        for value in node.values():
            yield from blocks(value)
    elif isinstance(node, list):
        for value in node:
            yield from blocks(value)
    else:
        check(node is not None, 'A template holds a null where a block or a value belongs')


def balanced(expression):
    depth, quote, escaped = [], None, False
    for char in expression:
        if quote:
            if escaped:
                escaped = False
            elif char == '\\':
                escaped = True
            elif char == quote:
                quote = None
        elif char in '\'"':
            quote = char
        elif char in '([':
            depth.append(char)
        elif char in ')]':
            if not depth or depth.pop() != {')': '(', ']': '['}[char]:
                return False
    return not depth and quote is None


def bare_names(expression):
    """The names an expression reads that are not keys of something else, without its text literals."""
    code = re.sub(r"'(?:[^'\\]|\\.)*'|\"(?:[^\"\\]|\\.)*\"", "''", expression[1:])
    own = set(re.findall(r'\b([a-z_]\w*)\s*=>', code))
    return {name for name in re.findall(r'(?<![.\w])([A-Za-z_]\w*)', code) if name not in own}


def check_expressions(name, template, settings, fields, lets, outside_let=()):
    """Every expression parses as far as can be told here and reads only what exists."""
    for value in strings(template):
        if not value.startswith('='):
            continue
        check(balanced(value), f'{name}: unbalanced expression {value}')
        check('{' not in re.sub(r"'[^']*'", '', value), f'{name}: expressions have no map literals: {value}')
        for unknown in bare_names(value) - NAMES - FUNCTIONS - set(lets):
            check(False, f'{name}: {unknown} is no name an expression can read, in {value}')
        for key in re.findall(r'\bconfig\.([A-Za-z0-9_]+)', value):
            check(key in settings, f'{name}: config.{key} is no setting')
        for key in re.findall(r'\bitem\.([a-z0-9_]+)', value):
            check(key in fields, f'{name}: item.{key} is no field of a list row or an app')
        # What the plugin publishes, by the names tools/gen_templates.py and the Java code share.
        for key in re.findall(r'\bdata\.([a-z_]+)', value):
            check(key == 'tv', f'{name}: data.{key} is not published')
        for key in re.findall(r'\bdata\.tv\.([a-z_]+)', value):
            check(key in gen.DATA_FIELDS, f'{name}: data.tv.{key} is not published')
        for key in re.findall(r'(?<![.\w])tv\.([a-z_]+)', value) + re.findall(r'data\.tv\.tvs\[[^\]]*\]\.([a-z_]+)', value):
            check(key in gen.TV_FIELDS, f'{name}: a TV has no {key}')
        for key in re.findall(r'(?<![.\w])p\.([a-z_]+)', value) + re.findall(r'data\.tv\.platforms\[.*?\]\]\.([a-z_]+)', value):
            check(key in gen.PLATFORM_FIELDS, f'{name}: a platform has no {key}')
        for key in re.findall(r'(?<![.\w])k\.([a-z0-9_]+)', value):
            check(key in KEYS, f'{name}: {key} is no key of the remote')
        for key in re.findall(r'\.long\.([a-z0-9_]+)', value):
            check(key in gen.LONG_KEYS, f'{name}: {key} takes no long press')
        for key in re.findall(r'\.burst\.([a-z0-9_]+)', value):
            check(key in gen.BURST_KEYS, f'{name}: {key} is not sent in bursts')
        if 'ks://plugin/' in value:
            check(value.count('encode(') <= 8 and f'ks://plugin/{gen.PLUGIN}/' in value, f'{name}: a link runs this plugin with at most 8 arguments')
            check(re.search(r"ks://plugin/[a-z-]+/([A-Za-z]+)'", value).group(1) in {c['id'] for c in gen.commands()}, f'{name}: a link runs a command the manifest lacks')
    for part in outside_let:
        for value in strings(part):
            if value.startswith('='):
                for used in bare_names(value) & set(lets):
                    check(False, f'{name}: {used} is named under let, which a header action cannot read, in {value}')


def check_blocks(name, template):
    for block in blocks(template):
        if block.get('type') == 'texture':
            check(isinstance(block.get('height'), (int, float, str)), f'{name}: a texture needs a height')
            check(block.get('renderer') == 'navpad', f'{name}: an unknown renderer')
        if block.get('type') in ('row', 'column') and 'children' in block:
            check(len(block['children']) > 0, f'{name}: an empty {block["type"]}')
        if block.get('action') == 'perform-action':
            check('entity_id' in block.get('target', {}), f'{name}: an action without a target')
            data = block.get('data', {})
            check(isinstance(data, str) or 'input' not in data, f'{name}: input belongs on the action, not in its data')
        if block.get('type') == 'repeat':
            check(block.get('direction') in (None, 'column', 'row', 'wrap'), f'{name}: a repeat goes by column, row or wrap')


def check_list(who, setting, most):
    check(1 <= len(setting['fields']) <= 16, f"{who}: {setting['key']} has too many fields")
    check(setting.get('maxItems', 32) <= most, f"{who}: the templates draw at most {most} rows of {setting['key']}")
    seen = []
    for field in setting['fields']:
        check(re.fullmatch(r'[A-Za-z][A-Za-z0-9_]*', field['key']) is not None, f"{who}: bad field key {field['key']}")
        check(0 < len(field['title']) <= 80, f"{who}: the title of {field['key']} is too long")
        when = field.get('visibleWhen')
        check(not when or when['key'] in seen, f"{who}: visibleWhen of {field['key']} names a field that is not declared before it")
        if field['type'] == 'select':
            check(1 <= len(field['options']) <= 32 and len(set(field['options'])) == len(field['options']), f"{who}: {field['key']} takes 1 to 32 different options")
            check(all(len(option) <= 64 for option in field['options']), f"{who}: an option of {field['key']} is too long")
        seen.append(field['key'])
    return seen


def check_card(card):
    """What Kiosk Satellite's manifest validator asks of a card. Returns its setting keys and list row fields."""
    who, settings = card['key'], card['settings']
    keys = [setting['key'] for setting in settings]
    check(re.fullmatch(r'[a-z][a-z0-9-]*', who) and len(who) <= 40, f'{who}: bad card key')
    check(len(settings) <= 24, f'{who}: {len(settings)} settings, at most 24')
    check(len(keys) == len(set(keys)), f'{who}: setting keys repeat')
    check(0 < len(card['name']) <= 40 and len(card['description']) <= 120, f'{who}: name or description is too long')
    fields = set()
    for setting in settings:
        check(re.fullmatch(r'[a-z][a-z0-9_]*', setting['key']) and len(setting['key']) <= 32 and setting['key'] not in RESERVED,
              f"{who}: bad setting key {setting['key']}")
        # Kiosk Satellite refuses the package with "Invalid name" past this length.
        check(0 < len(setting['name']) <= 40, f"{who}: the name of {setting['key']} is longer than 40 characters")
        if setting['type'] == 'entity':
            check(1 <= len(setting['domains']) <= 8, f"{who}: {setting['key']} takes 1 to 8 domains")
        if setting['type'] == 'select':
            check(1 <= len(setting['options']) <= 24, f"{who}: {setting['key']} needs 1 to 24 options")
            check(all(len(option['label']) <= 40 and len(option['value']) <= 64 for option in setting['options']), f"{who}: {setting['key']} has an option that is too long")
            check(setting.get('default') in [option['value'] for option in setting['options']], f"{who}: the default of {setting['key']} is no option")
        if setting['type'] == 'list':
            check('default' not in setting, f"{who}: a card's list setting takes no default")
            check(all(field['type'] in ROW_TYPES for field in setting['fields']), f"{who}: a card list row takes no such field")
            fields.update(check_list(who, setting, gen.MAX_BUTTONS))
    return keys, fields


def check_plugin_settings(settings):
    """The plugin's own settings. Returns their keys."""
    keys = [setting['key'] for setting in settings]
    check(len(settings) <= 50 and len(keys) == len(set(keys)), 'The plugin has too many settings or two with one key')
    for setting in settings:
        who = setting['key']
        check(re.fullmatch(r'[A-Za-z][A-Za-z0-9_]*', who) is not None, f'{who}: bad setting key')
        check('default' in setting and 0 < len(setting['title']) <= 80, f'{who}: a setting needs a default and a short title')
        check(len(setting.get('description', '')) <= 400, f'{who}: its description is too long')
        if setting['type'] == 'select':
            check(setting['default'] in setting['options'], f'{who}: its default is no option')
        if setting['type'] == 'entity':
            check(1 <= len(setting['domains']) <= 8, f'{who}: takes 1 to 8 domains')
        if setting['type'] == 'list':
            fields = check_list('the plugin', setting, gen.MAX_APPS)
            for row in setting['default']:
                check(set(row) <= set(fields), f'{who}: a default row has a field the list lacks')
    apps = next(setting for setting in settings if setting['key'] == 'apps')
    options = next(field for field in apps['fields'] if field['key'] == 'app')['options']
    check([row['app'] for row in apps['default']] == STARTER_APPS and set(STARTER_APPS) <= set(options), 'The starter apps are not all presets')
    check(options[-1] == gen.CUSTOM and options[:-1] == gen.preset_names(), 'The Apps list does not offer every preset and Custom')
    return keys


def png_size(path):
    data = path.read_bytes()
    check(data[:8] == b'\x89PNG\r\n\x1a\n', f'{path.name} is no PNG')
    return struct.unpack('>II', data[16:24]), len(data)


# What is committed is what the generator writes.
files = gen.outputs()
for name, (text, limit) in files.items():
    path = ROOT / name
    check(path.is_file() and path.read_text(encoding='utf-8') == text, f'{name} is out of date: run tools/gen_templates.py')
    check(limit is None or len(text.encode()) <= limit, f'{name} is larger than Kiosk Satellite takes')
for folder in ('cards', 'views', 'templates'):
    for path in (ROOT / 'assets' / folder).glob('*.json'):
        check(f'assets/{folder}/{path.name}' in files, f'assets/{folder}/{path.name} belongs to nothing: run tools/gen_templates.py')

manifest = json.loads(gen.manifest_text())
check(len(manifest['description']) <= 1000 and len(manifest['name']) <= 80, 'The plugin name or description is too long')
check(manifest['id'] == gen.PLUGIN, 'The templates link to another plugin ID')
for capability in ('dashboard.card', 'dashboard.template', 'view', 'ha', 'host.read'):
    check(capability in manifest['capabilities'], f'The manifest lacks the {capability} capability')
check(len(manifest['buttons']) <= 20 and all(f'"{b["id"]}"' in (ROOT / 'src/io/github/jquatier/tvremote/TvRemotePlugin.java').read_text(encoding='utf-8') for b in manifest['buttons']), 'The plugin does not answer a settings button')
check(len(manifest['commands']) <= 20 and all(re.fullmatch(r'[a-z][a-zA-Z0-9]*', c['id']) for c in manifest['commands']), 'Bad commands')

# The card and its popup.
card = manifest['dashboard']['cards'][0]
card_keys, card_fields = check_card(card)
plugin_keys = check_plugin_settings(manifest['settings'])
remote = gen.Remote()
for name, template in (('the card', remote.template()), ('the popup', remote.popup())):
    check_expressions(name, template, card_keys, card_fields | set(gen.APP_FIELDS), remote.let())
    check_blocks(name, template)

# The full-screen remote reads the plugin's settings.
views = manifest['views']
check(len(views) <= 4, 'A plugin brings at most 4 views')
view = views[0]
check(re.fullmatch(r'[a-z][a-z0-9_-]{0,39}', view['key']) and 0 < len(view['title']) <= 60 and len(view['actions']) <= 3, 'Bad view')
remote_view = gen.Remote(view=True)
page = remote_view.view_template()
check(set(page['actions']) == {action['id'] for action in view['actions']}, "The view's header actions and its template's do not match")
check_expressions('the view', {key: value for key, value in page.items() if key != 'actions'}, plugin_keys, set(gen.APP_FIELDS), remote_view.let())
check_expressions('the view header', page['actions'], plugin_keys, set(), remote_view.let(), outside_let=[page['actions']])
check_blocks('the view', page)

# The starter dashboard.
starter = manifest['dashboard']['templates'][0]
check(len(manifest['dashboard']['templates']) <= 8 and len(starter['name']) <= 40 and len(starter['description']) <= 120, 'Bad dashboard template entry')
dashboard = gen.dashboard_template()
types = [block['type'] for block in blocks(dashboard) if isinstance(block.get('type'), str)]
check(f"plugin:{manifest['id']}/{card['key']}" in types, 'The starter dashboard has no TV Remote card')
slots = set(dashboard['slots'])
for value in strings(dashboard):
    if value.startswith('@') and value not in ('@item', '@area', '@group', '@name'):
        check(value[1:].split('.')[0] in slots, f'The starter dashboard names a slot it lacks: {value}')

# Pictures.
for name, wanted, limit in ((manifest['icon'], (256, 256), 256 * 1024), (starter['preview'], None, 512 * 1024)):
    path = ROOT / 'assets' / name
    if not path.is_file():
        check(False, f'assets/{name} is missing: run tools/gen_art.py')
        continue
    size, weight = png_size(path)
    check(weight <= limit and (wanted is None or size == wanted), f'assets/{name} is the wrong size')

# The plugin's code agrees with the templates.
source = {path.name: path.read_text(encoding='utf-8') for path in (ROOT / 'src/io/github/jquatier/tvremote').glob('*.java')}
check('"navpad"' in source['TvRemotePlugin.java'], 'The templates name a renderer the plugin does not publish')
check(f'CARD_KEY = "{card["key"]}"' in source['Tvs.java'] and 'DATA_KEY = "tv"' in source['Tvs.java'], "Tvs.java reads another card's settings or publishes under another key")
for field in gen.DATA_FIELDS + gen.TV_FIELDS:
    check(f'put("{field}"' in source['Tvs.java'], f'Tvs.java does not publish {field}')
for field in gen.PLATFORM_FIELDS + gen.APP_FIELDS:
    check(f'put("{field}"' in source['Platform.java'], f'Platform.java does not publish {field}')
for setting in ('viewTv', 'apps', 'holdMs', 'repeatMs', 'sensitivity'):
    check(setting in plugin_keys and any(f'get("{setting}")' in text for text in source.values()), f'The code or the manifest lacks the setting {setting}')
for command in ('key', 'text'):
    check(f'"{command}".equals(command)' in source['TvRemotePlugin.java'], f'The plugin does not run the {command} command')

# Each platform has what the navigation pad sends, and no two share an integration.
check(len({platform.integration for platform in PLATFORMS}) == len(PLATFORMS), 'Two platforms share an integration')
for platform in PLATFORMS:
    check(all(name in platform.keys for name in ('up', 'right', 'down', 'left', 'center')), f'{platform.integration}: the navigation pad needs all five keys')
    check(platform.domain in card['settings'][0]['domains'], f'{platform.integration}: the TV picker does not offer its domain')
    check(all(len(preset) == 4 and len(preset[0]) <= 64 for preset in platform.presets), f'{platform.integration}: a preset is name, link, ID and icon')

if errors:
    raise SystemExit('\n'.join(errors))
print(f'The card, the view and the starter dashboard match the manifest and the code, for {len(PLATFORMS)} platform(s)')
