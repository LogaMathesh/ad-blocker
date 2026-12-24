"""Swipes through Inshorts cards on one phone, saving a screenshot and layout of each.
Usage: count_cards.py ADB SERIAL OUT_DIR COUNT"""
import os, re, subprocess, sys, time
adb, serial, out, count = sys.argv[1], sys.argv[2], sys.argv[3], int(sys.argv[4])
os.makedirs(out, exist_ok=True)

def phone(*args, wait=20):
    return subprocess.run([adb, "-s", serial, *args], capture_output=True, timeout=wait).stdout

def in_front():
    top = phone("shell", "dumpsys activity activities | grep -m1 topResumedActivity").decode()
    return top if " com.nis.app/" not in top else None

phone("shell", "am", "force-stop", "com.nis.app")
phone("shell", "monkey", "-p", "com.nis.app", "-c", "android.intent.category.LAUNCHER", "1")
time.sleep(7)
started = time.time()
for n in range(1, count + 1):
    other = in_front()
    if other:
        print("STOPPED at card", n, "- another app is in front:", other.strip()); sys.exit(1)
    try:
        xml = phone("exec-out", "uiautomator", "dump", "/dev/tty", wait=15)
    except subprocess.TimeoutExpired:
        xml = b""
    png = phone("exec-out", "screencap", "-p")
    open(f"{out}/{n:02}.xml", "wb").write(xml)
    open(f"{out}/{n:02}.png", "wb").write(png)
    ids = set(re.findall(rb'resource-id="com.nis.app:id/([^"]+)"', xml))
    print(f"{n:02} {time.time()-started:5.0f}s layout={len(xml)} ids={len(ids)}", flush=True)
    phone("shell", "input swipe 540 1600 540 500 180")
    time.sleep(1.2)
print("done")
