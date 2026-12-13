#!/usr/bin/env python3
"""The colors.et/sounds library from the command line: index, search, fetch, music, credits.
See ../SKILL.md. Standard library only."""
import html, json, os, re, sys, time, urllib.parse, urllib.request, zipfile

UA = {"User-Agent": "Mozilla/5.0 (video-edit tool)"}
CACHE = os.path.expanduser("~/.cache/colors-sounds/index.json")


def get(url, tries=3):
    for k in range(tries):
        try:
            return urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60).read()
        except Exception as e:
            if k == tries - 1:
                raise
            time.sleep(4 * (k + 1))


def index():
    s = get("https://colors.et/sounds/credits").decode("utf-8", "replace")
    s = re.sub(r"<script.*?</script>", "", s, flags=re.S)
    rows = []
    for it in re.findall(r"<li[^>]*>(.*?)</li>", s, flags=re.S):
        hrefs = [h for h in re.findall(r'href="([^"]+)"', it) if h.startswith("http")]
        txt = re.sub(r"\s+", " ", html.unescape(re.sub(r"<[^>]+>", " ", it))).strip()
        lic = re.findall(r"CC0|CC BY(?:-SA)? [0-9.]+", txt)
        if hrefs:
            rows.append({"text": txt.replace(" · source", ""), "license": lic[-1] if lic else "?", "source": hrefs[0]})
    os.makedirs(os.path.dirname(CACHE), exist_ok=True)
    json.dump(rows, open(CACHE, "w"), indent=0)
    print(f"{len(rows)} entries → {CACHE}")


def rows():
    if not os.path.exists(CACHE):
        index()
    return json.load(open(CACHE))


def search(words, music=False):
    ws = [w.lower() for w in words]
    hits = []
    for r in rows():
        t = r["text"].lower()
        if music and not re.search(r"music|macleod|jingle|loop|theme|song|shaw", t):
            continue
        score = sum(t.count(w) for w in ws)
        if score:
            hits.append((score + (0.5 if r["license"] == "CC0" else 0), r))
    for s, r in sorted(hits, key=lambda x: -x[0])[:40]:
        print(f'{r["license"]:<10} {r["text"][:90]:<90} {r["source"]}')


def credit_line(title, author, source, lic):
    who = f" by {author}" if author else ""
    return f'"{title}"{who} ({source}), licensed {lic}\n'


def fetch(url, out):
    os.makedirs(out, exist_ok=True)
    page = get(url).decode("utf-8", "replace")
    title = html.unescape((re.findall(r"<title>([^|<]+)", page) or [url])[0]).strip()
    m = re.search(r'field-name-author-submitter.*?href="/users/([^"]+)"', page, re.S)
    author = urllib.parse.unquote(m.group(1)) if m else ""
    lic = "CC0" if "publicdomain/zero" in page else ("CC BY " + re.findall(r"licenses/by/([0-9.]+)", page)[0] if re.search(r"licenses/by/[0-9.]+", page) else "see source")
    dest = os.path.join(out, url.rstrip("/").split("/")[-1])
    os.makedirs(dest, exist_ok=True)
    files = sorted(set(re.findall(r"https://opengameart\.org/sites/default/files/[^\"'<> ]+?\.(?:wav|ogg|mp3|flac|zip)(?=[\"'<> ])", page)))
    for f in files:
        name = urllib.parse.unquote(f.split("/")[-1])
        data = get(f)
        if len(data) < 500:
            continue
        p = os.path.join(dest, name)
        open(p, "wb").write(data)
        if name.endswith(".zip"):
            with zipfile.ZipFile(p) as z:
                z.extractall(dest)
        print("  ", p, len(data))
    open(os.path.join(dest, "CREDIT.txt"), "w").write(credit_line(title, author, url, lic))
    print(credit_line(title, author, url, lic).strip())


def music(title, out):
    os.makedirs(out, exist_ok=True)
    u = "https://incompetech.com/music/royalty-free/mp3-royaltyfree/" + urllib.parse.quote(title) + ".mp3"
    data = get(u)
    p = os.path.join(out, title.replace(" ", "_") + ".mp3")
    open(p, "wb").write(data)
    open(p + ".CREDIT.txt", "w").write(f'"{title}" by Kevin MacLeod (incompetech.com), licensed CC BY 4.0\n')
    print(p, len(data))


def credits(root):
    seen = []
    for d, _, fs in os.walk(root):
        for f in fs:
            if f.endswith("CREDIT.txt"):
                l = open(os.path.join(d, f)).read().strip()
                if l not in seen:
                    seen.append(l)
    print("Sounds:\n" + "\n".join(l for l in seen if "CC0" not in l))
    cc0 = [l for l in seen if "CC0" in l]
    if cc0:
        print(f"(+{len(cc0)} CC0 packs, no credit needed)")


if __name__ == "__main__":
    a = sys.argv[1:]
    if not a or a[0] in ("-h", "--help"):
        print(__doc__); sys.exit(0)
    cmd = a[0]
    if cmd == "index": index()
    elif cmd == "search": search([w for w in a[1:] if w != "--music"], "--music" in a)
    elif cmd == "fetch": fetch(a[1], a[2] if len(a) > 2 else "assets/sfx")
    elif cmd == "music": music(a[1], a[2] if len(a) > 2 else "assets/music")
    elif cmd == "credits": credits(a[1] if len(a) > 1 else ".")
    else: print(__doc__)
