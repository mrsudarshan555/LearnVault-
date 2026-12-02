"""APK asset protection ki static jaanch. Chalao: python3 tests/secure_assets_check.py"""
import os
import re
import sys

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

H = os.path.dirname(os.path.abspath(__file__))
R = os.path.join(H, '..')
ASSETS = os.path.join(R, 'app/src/main/assets')
SECURE = os.path.join(ASSETS, 'secure')
NAMES = ['index.html', 'community2.js', 'logo.webp', 'ai_assistant_icon.webp']
bad = []


def read(p):
    return open(os.path.join(R, p), encoding='utf-8').read()


def ok(cond, msg):
    if not cond:
        bad.append(msg)
        print('FAIL', msg)


kt = read('app/src/main/java/app/learnvault/SecureAssets.kt')
ma = read('app/src/main/java/app/learnvault/MainActivity.kt')
bg = read('app/build.gradle.kts')
m = re.search(r'KEY_HEX\s*=\s*"([0-9a-fA-F]{64})"', kt)
ok(m is not None, 'SecureAssets.kt me KEY_HEX nahi mila')
key = bytes.fromhex(m.group(1)) if m else b''
ok(len(key) == 32, 'AES key 32 byte nahi hai')
ok('fun response(context: Context, path: String)' in kt, 'SecureAssets.response nahi mila')
ok('AES/GCM/NoPadding' in kt, 'AES-GCM decrypt nahi hai')
ok('shouldInterceptRequest' in ma and 'SecureAssets.response' in ma, 'WebView intercept nahi hai')
ok('"appassets.androidplatform.net"' in ma, 'appassets host check nahi hai')
ok('androidResources {' in bg and 'ignoreAssetsPatterns' in bg, 'asset ignore filter nahi hai')

for name in NAMES:
    ok(name in kt, name + ' SecureAssets names me nahi hai')
    ok('"' + name + '"' in bg, name + ' build.gradle ignore list me nahi hai')
    src = os.path.join(ASSETS, name)
    enc = os.path.join(SECURE, name + '.bin')
    ok(os.path.isfile(src), name + ' source asset nahi hai')
    ok(os.path.isfile(enc), name + '.bin encrypted asset nahi hai')
    if os.path.isfile(src) and os.path.isfile(enc):
        raw = open(enc, 'rb').read()
        ok(len(raw) > 29, name + '.bin bahut chhota hai')
        if len(raw) > 29:
            try:
                plain = AESGCM(key).decrypt(raw[:12], raw[12:], None)
                ok(plain == open(src, 'rb').read(), name + '.bin source se match nahi karta')
            except Exception as e:
                ok(False, name + '.bin decrypt fail: ' + str(e))

print('%d jaanch, %d samasya' % (len(NAMES) * 7 + 7, len(bad)))
sys.exit(1 if bad else 0)
