#!/usr/bin/env python3
"""Look at a kiosk from here while working on the remote: open a dashboard on it, take a screenshot of what it
shows and run the plugin's commands, through the kiosk's remote admin API.

    export KS_URL=http://kiosk.local:2324
    export KS_TOKEN=...            # from: python3 tools/kiosk.py login
    python3 tools/kiosk.py open tv            # the native dashboard at the path "tv"
    python3 tools/kiosk.py screenshot shot.jpg
    python3 tools/kiosk.py view               # the full-screen remote
    python3 tools/kiosk.py plugin key remote.living_room_tv home
    python3 tools/kiosk.py textures           # frame times of the navigation pads on screen

The kiosk needs Remote management on with a password. login asks for that password here and prints a token. The
token is as good as the password, so keep it out of files that are shared.
"""
import argparse
import getpass
import json
import os
import ssl
import sys
import urllib.error
import urllib.request

PLUGIN = 'tv-remote'


def request(path, body=None, token=True):
    base = os.environ.get('KS_URL', '').rstrip('/')
    if not base:
        raise SystemExit('Set KS_URL to the kiosk, such as http://kiosk.local:2324')
    headers = {'Content-Type': 'application/json'}
    if token:
        if not os.environ.get('KS_TOKEN'):
            raise SystemExit('Set KS_TOKEN. Get one with: python3 tools/kiosk.py login')
        headers['Authorization'] = 'Bearer ' + os.environ['KS_TOKEN']
    data = None if body is None else json.dumps(body).encode()
    # A kiosk that serves HTTPS with its own certificate is not in this machine's trust store.
    context = ssl._create_unverified_context() if os.environ.get('KS_INSECURE') == '1' else None
    try:
        with urllib.request.urlopen(urllib.request.Request(base + path, data=data, headers=headers), timeout=20, context=context) as response:
            return response.read()
    except urllib.error.HTTPError as error:
        raise SystemExit(f'{path}: {error.code} {error.read().decode(errors="replace")[:300]}') from error
    except urllib.error.URLError as error:
        raise SystemExit(f'{base} did not answer: {error.reason}') from error


def command(name, **params):
    result = json.loads(request('/api/commands/' + name, params))
    if isinstance(result, dict) and result.get('ok') is False:
        raise SystemExit(f'{name}: {result.get("error")}')
    return result.get('data') if isinstance(result, dict) else result


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n\n')[0])
    actions = parser.add_subparsers(dest='action', required=True)
    actions.add_parser('login', help='Ask for the admin password and print a token')
    opened = actions.add_parser('open', help='Show a native dashboard on the kiosk')
    opened.add_argument('path')
    opened.add_argument('view', nargs='?')
    actions.add_parser('shown', help='The native dashboard view on screen')
    actions.add_parser('close', help='Close the native dashboard on screen')
    actions.add_parser('view', help='Open the full-screen remote')
    shot = actions.add_parser('screenshot', help='Save what the display shows')
    shot.add_argument('file', nargs='?', default='kiosk.jpg')
    actions.add_parser('textures', help='Each navigation pad on screen with its frame time')
    plugin = actions.add_parser('plugin', help="Run one of the plugin's commands, as a dashboard link does")
    plugin.add_argument('command')
    plugin.add_argument('args', nargs='*')
    args = parser.parse_args()

    if args.action == 'login':
        password = getpass.getpass('Remote admin password: ')
        token = json.loads(request('/api/login', {'password': password, 'ttl_days': 30}, token=False)).get('token')
        print(f'export KS_TOKEN={token}' if token else 'The kiosk gave no token')
    elif args.action == 'open':
        print(command('openNativeDashboard', path=args.path, **({'view': args.view} if args.view else {})))
    elif args.action == 'shown':
        print(command('nativeDashboardShown'))
    elif args.action == 'close':
        print(command('closeNativeDashboard'))
    elif args.action == 'view':
        print(command('openPluginView', id=f'{PLUGIN}/remote'))
    elif args.action == 'screenshot':
        image = request('/api/screenshot')
        with open(args.file, 'wb') as file:
            file.write(image)
        print(f'{args.file}: {len(image)} bytes')
    elif args.action == 'textures':
        print(json.dumps(command('dashboardTextureStats'), indent=2))
    elif args.action == 'plugin':
        print(command('runPluginCommand', id=PLUGIN, command=args.command, **({'args': args.args} if args.args else {})))


if __name__ == '__main__':
    sys.exit(main())
