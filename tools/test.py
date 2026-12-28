#!/usr/bin/env python3
"""Check the templates and run the plugin's tests against the SDK, without a device."""
import os
import sys
from pathlib import Path
import subprocess
import tempfile

sys.path.insert(0, str(Path(__file__).resolve().parent))
from android_sdk import android_platform

root = Path(__file__).resolve().parents[1]
TESTS = ['io.github.jquatier.tvremote.GesturesTest', 'io.github.jquatier.tvremote.ColorsTest', 'io.github.jquatier.tvremote.PluginTest']

subprocess.run([sys.executable, str(root / 'tools/check_templates.py')], check=True)

java_home = os.environ.get('JAVA_HOME')
def tool(name):
    return str(Path(java_home) / 'bin' / name) if java_home else name
# The SDK and the navigation pad use Android classes. The tests never draw,
# so the platform's stub classes are enough to compile and load them.
sdk_root = Path(os.environ.get('ANDROID_HOME', os.environ.get('ANDROID_SDK_ROOT', str(Path.home() / 'android-sdk'))))
try:
    platform = str(android_platform(sdk_root))
except ValueError as error:
    raise SystemExit(str(error)) from error
sources = [*sorted((root / 'sdk/src').rglob('*.java')), *sorted((root / 'src').rglob('*.java')), *sorted((root / 'tests').rglob('*.java'))]
with tempfile.TemporaryDirectory(prefix='kiosk-plugin-test-') as directory:
    subprocess.run([tool('javac'), '-encoding', 'UTF-8', '--release', '8', '-cp', platform, '-d', directory, *map(str, sources)], check=True)
    for test in TESTS:
        subprocess.run([tool('java'), '-ea', '-cp', os.pathsep.join([directory, platform]), test], check=True, cwd=root)
