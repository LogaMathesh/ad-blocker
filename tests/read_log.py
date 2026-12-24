"""Scrolls the blocker's Log screen and prints one app's entries only. Usage: read_log.py ADB SERIAL APP_NAME"""
import re, subprocess, sys, html
adb, serial, app = sys.argv[1:4]
def phone(*a): return subprocess.run([adb, "-s", serial, *a], capture_output=True, timeout=20).stdout.decode("utf-8", "replace")
found, last = {}, None
for _ in range(45):
    x = phone("exec-out", "uiautomator", "dump", "/dev/tty")
    texts = [html.unescape(t) for t in re.findall(r'text="([^"]+)"', x)]
    for d, src, res in zip(texts, texts[1:], texts[2:]):
        if src.startswith(app + " ·") and res in ("Blocked", "Allowed"):
            m = re.search(r"(\d+)×", src); key = (res, d, src)
            found[key] = int(m[1]) if m else 1
    if texts == last: break
    last = texts
    phone("shell", "input swipe 540 1900 540 500 250")
tot = {}
for (res, d, _), n in found.items(): tot[res, d] = tot.get((res, d), 0) + n
for (res, d), n in sorted(tot.items(), key=lambda t: (t[0][0], -t[1])): print(f"{res:8} {n:4}  {d}")
