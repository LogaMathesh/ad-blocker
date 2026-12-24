"""Lists on-screen Inshorts elements for each saved card. Usage: describe.py DIR [CARD...]"""
import glob, os, re, sys, html
d = sys.argv[1]; only = sys.argv[2:]
for f in sorted(glob.glob(d + "/*.xml")):
    n = os.path.basename(f)[:2]
    if only and n not in only: continue
    s = open(f, encoding="utf-8", errors="replace").read()
    ids, title, seen = [], "", []
    for node in re.findall(r"<node [^>]*>", s):
        a = dict(re.findall(r'([\w-]+)="([^"]*)"', node))
        x1, y1, x2, y2 = map(int, re.findall(r"-?\d+", a["bounds"]))
        if y2 <= 183 or y1 >= 2191 or y2 - y1 < 5 or x2 <= 0 or x1 >= 1080: continue
        i = a.get("resource-id", "").split("/")[-1]
        t = html.unescape(a.get("text") or a.get("content-desc") or "")
        if i == "news_title": title = t
        if i or t: seen.append(i or a.get("class", "").split(".")[-1])
        if re.search(r"ad_|_ad|^ad|sponsor|native|banner|web|video|cta", i, re.I) or re.search(r"\b(ad|sponsored|install|advert)\b", t, re.I):
            ids.append(f"{i or a.get('class', '').split('.')[-1]}[{y1}-{y2}]{(':'+t[:30]) if t else ''}")
    print(n, "|", title[:50] or "(no title) " + ",".join(dict.fromkeys(seen))[:160], "|", " ".join(dict.fromkeys(ids))[:330])
