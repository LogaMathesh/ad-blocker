# Helpers for testing on the virtual phone. Targets the emulator unless DEVICE names a phone.
ADB="$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe"
phone() { timeout "${T:-15}" "$ADB" -s "${DEVICE:-emulator-5554}" "$@"; }

# Prints "text x y" for each labelled item on screen.
screen() {
  phone exec-out uiautomator dump /dev/tty 2>/dev/null | PYTHONIOENCODING=utf-8 python -X utf8 -I -c '
import re, sys
for n in re.findall(r"<node [^>]*>", sys.stdin.buffer.read().decode("utf-8", "replace")):
    a = dict(re.findall(r"([\w-]+)=\"([^\"]*)\"", n))
    label = a.get("text") or a.get("content-desc")
    if label:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", a["bounds"]))
        print("%s\t%d %d\tchecked=%s" % (label, (x1 + x2) // 2, (y1 + y2) // 2, a.get("checked")))
' | tr -d '\r'
}

# Taps the first item whose label matches exactly.
tap() {
  local at; at=$(screen | awk -F'\t' -v t="$1" '$1==t{print $2; exit}')
  [ -n "$at" ] || { echo "not on screen: $1"; return 1; }
  phone shell input tap $at && echo "tapped: $1"
}

shot() { phone exec-out screencap -p > "build/shots/$1.png"; }

# Opens the test app fresh and prints what loaded.
run_ads() {
  phone shell am force-stop app.adblocker.testads
  local since; since=$(phone shell date +%s.000 | tr -d '\r')
  phone shell am start -n app.adblocker.testads/.TestAdsActivity >/dev/null
  local out
  for _ in $(seq 1 15); do
    out=$(phone logcat -d -T "$since" -s TestAds:I | grep -E 'TestAds *: ' | sed 's/.*TestAds *: //' | tr -d '\r')
    grep -q '^ad: ' <<<"$out" && grep -q '^content: ' <<<"$out" && break
    sleep 2
  done
  echo "${out:-no result}"
}
