#!/usr/bin/env python3
"""Put the website (website/index.html) INTO worker_admin_v2.js, so the Worker serves it to everyone.

    python3 tools/build_site.py

The Deploy Worker GitHub action runs this by itself before every deploy, so the only thing you do is
edit website/index.html (or the Worker) and push to main.
"""
import json, re, sys
from pathlib import Path

root = Path(__file__).resolve().parents[1]
page = (root / "website" / "index.html").read_text(encoding="utf-8")
w = root / "worker_admin_v2.js"
src = w.read_text(encoding="utf-8")
# json.dumps gives a valid JS string; </script> and U+2028/9 are escaped so nothing breaks
lit = json.dumps(page, ensure_ascii=False).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029")
block = "// BEGIN_WEB_SITE\nconst WEB_SITE = " + lit + ";\n// END_WEB_SITE"
out, n = re.subn(r"// BEGIN_WEB_SITE.*?// END_WEB_SITE", lambda m: block, src, flags=re.S)
if n != 1:
    sys.exit("BEGIN_WEB_SITE / END_WEB_SITE markers not found in worker_admin_v2.js")
w.write_text(out, encoding="utf-8")
print("website put into the Worker:", len(page) // 1024, "KB")
