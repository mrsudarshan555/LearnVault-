#!/usr/bin/env python3
"""Re-encrypt the protected web assets after editing them.

Source files stay in app/src/main/assets for editing/tests. The APK excludes
them and loads only the encrypted copies in app/src/main/assets/secure.
Run this after changing index.html, community2.js, logo.webp or
ai_assistant_icon.webp.
"""
from pathlib import Path
import os
import re
import sys

from cryptography.hazmat.primitives.ciphers.aead import AESGCM

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/assets"
SECURE = ASSETS / "secure"
KOTLIN = ROOT / "app/src/main/java/app/learnvault/SecureAssets.kt"
FILES = ["index.html", "community2.js", "logo.webp", "ai_assistant_icon.webp"]


def key():
    text = KOTLIN.read_text(encoding="utf-8")
    m = re.search(r'KEY_HEX\s*=\s*"([0-9a-fA-F]{64})"', text)
    if not m:
        sys.exit("KEY_HEX not found in SecureAssets.kt")
    return bytes.fromhex(m.group(1))


def main():
    k = key()
    SECURE.mkdir(parents=True, exist_ok=True)
    for name in FILES:
        src = ASSETS / name
        if not src.exists():
            sys.exit(f"missing source asset: {src}")
        iv = os.urandom(12)
        body = AESGCM(k).encrypt(iv, src.read_bytes(), None)
        out = SECURE / (name + ".bin")
        out.write_bytes(iv + body)
        print(f"{name}: {src.stat().st_size} -> {out.stat().st_size} bytes")
    print("protected assets written to", SECURE)


if __name__ == "__main__":
    main()
