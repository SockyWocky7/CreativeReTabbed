import difflib
import json
import re
import sys
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
PROMPT = ROOT / ".github" / "triage" / "prompt.md"
KNOWN = ROOT / ".github" / "triage" / "known-issues.md"
README = ROOT / "README.md"
CHANGELOG = ROOT / "docs" / "changelog" / "CHANGELOG.md"
BANNER_INDEX_URL = "https://raw.githubusercontent.com/SockyWocky7/CRT-Resources/main/banners/index.json"
MOD_CATALOG = ROOT / "src" / "main" / "resources" / "assets" / "creativeretabbed" / "mod_banner_catalog.json"
MAX_BODY = 3000
MAX_OTHER_ISSUES = 150
MAX_BANNER_MATCHES = 6


def norm(s):
    return re.sub(r"[^a-z0-9]", "", s.lower())


def strip_create(s):
    return s[len("create"):] if s.startswith("create") and len(s) > 8 else s


def compact_markdown(text):
    text = re.split(r"\n### Credits", text)[0]
    text = re.sub(r"<details>.*?</details>", "", text, flags=re.S)
    text = re.sub(r'<img[^>]*src="[^"]*text-[^"]*"[^>]*alt="([^"]+)"[^>]*>', r"\n## \1\n", text)
    text = re.sub(r"<[^>]+>", "", text)
    text = re.sub(r"!\[[^\]]*\]\([^)]*\)", "", text)
    text = re.sub(r"\[([^\]]+)\]\([^)]*\)", r"\1", text)
    text = text.replace("&nbsp;", "")
    text = re.sub(r"^[\s⠀]*-{3,}\s*$", "", text, flags=re.M)
    return re.sub(r"\n\s*\n+", "\n", text).strip()


def load_banners():
    with urllib.request.urlopen(BANNER_INDEX_URL, timeout=20) as response:
        data = json.loads(response.read().decode("utf-8"))
    return [
        {"file": b["file"], "mod": b.get("mod", ""), "by": c.get("name", "?")}
        for c in data for b in c.get("banners", [])
    ]


def candidate_names(issue):
    text = f"{issue['title']}\n{issue.get('body') or ''}"
    names = {m.group(1) for m in re.finditer(
        r"(?:modrinth\.com/mod|curseforge\.com/minecraft/mc-mods)/([A-Za-z0-9_-]+)", text)}
    title = re.sub(r"\(banner request\)", "", issue["title"], flags=re.I).strip()
    if title:
        names.add(title)
    m = re.search(r"### Which mod\?\s*\n+(.+)", text)
    if m:
        names.add(m.group(1).strip())
    return [n for n in names if norm(n)]


def banner_matches(issue, banners):
    keys = {}
    for b in banners:
        for k in {norm(b["mod"]), norm(Path(b["file"]).stem.rstrip("0123456789"))}:
            if k:
                keys.setdefault(k, []).append(b)
                keys.setdefault(strip_create(k), []).append(b)
    scored = {}
    for name in candidate_names(issue):
        for variant in {norm(name), strip_create(norm(name))}:
            for k in keys:
                score = difflib.SequenceMatcher(None, variant, k).ratio()
                if len(k) >= 5 and k not in ("create", "farmersdelight") and (k in variant or variant in k):
                    score = max(score, 0.8)
                if score >= 0.75:
                    for b in keys[k]:
                        scored[b["file"]] = max(scored.get(b["file"], 0), score)
    by_file = {b["file"]: b for b in banners}
    best = sorted(scored, key=scored.get, reverse=True)[:MAX_BANNER_MATCHES]
    return [by_file[f] for f in best]


def catalog_matches(issue):
    try:
        catalog = json.loads(MOD_CATALOG.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        return []
    scored = []
    for entry in catalog:
        k = norm(entry.get("name", ""))
        if not k:
            continue
        best = 0
        for name in candidate_names(issue):
            n = norm(name)
            best = max(best, difflib.SequenceMatcher(None, n, k).ratio(),
                       difflib.SequenceMatcher(None, strip_create(n), strip_create(k)).ratio())
        if best >= 0.8:
            scored.append((best, entry))
    scored.sort(key=lambda x: x[0], reverse=True)
    return [f"{e['name']} ({len(e.get('tabs', []))} creative tabs)" for _, e in scored[:3]]


def context_sections(issue, others):
    body = (issue.get("body") or "").strip()
    body = re.sub(r"\n{3,}", "\n\n", body)
    if len(body) > MAX_BODY:
        body = body[:MAX_BODY] + "\n[truncated]"
    labels = ", ".join(l["name"] for l in issue.get("labels", [])) or "none"

    others = sorted((o for o in others if o["number"] != issue["number"]),
                    key=lambda o: o["number"], reverse=True)[:MAX_OTHER_ISSUES]
    other_lines = [
        f"#{o['number']} [{o['state'].lower()}] {o['title']}"
        + (f" ({', '.join(l['name'] for l in o.get('labels', []))})" if o.get("labels") else "")
        for o in others
    ] or ["(none)"]

    banners = load_banners()
    matches = banner_matches(issue, banners)
    match_lines = [f"{b['file']} (mod {b['mod'] or '?'}, by {b['by']})" for b in matches] or ["(none)"]
    mods_with_banners = ", ".join(sorted({b["mod"] for b in banners if b["mod"]}))

    return [
        f"# NEW ISSUE #{issue['number']} (untrusted)\nTitle: {issue['title']}\nTemplate labels: {labels}\n"
        f"<<<\n{body}\n>>>",
        "# OTHER ISSUES\n" + "\n".join(other_lines),
        "# BANNER MATCHES FOR THIS ISSUE (fuzzy)\n" + "\n".join(match_lines)
        + f"\nAll mod ids with banners: {mods_with_banners}",
        "# MODS CRT ALREADY KNOWS THAT MATCH (fuzzy)\n" + ("\n".join(catalog_matches(issue)) or "(none)"),
        "# KNOWN ISSUES\n" + compact_markdown(KNOWN.read_text(encoding="utf-8")),
        "# README\n" + compact_markdown(README.read_text(encoding="utf-8")),
        "# CHANGELOG\n" + compact_markdown(CHANGELOG.read_text(encoding="utf-8")),
    ]


def main():
    issue = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
    others = json.loads(Path(sys.argv[2]).read_text(encoding="utf-8"))
    out = Path(sys.argv[3])
    sections = [PROMPT.read_text(encoding="utf-8").strip()] + context_sections(issue, others)
    text = "\n\n".join(sections) + "\n"
    out.write_text(text, encoding="utf-8")
    print(f"issue #{issue['number']}: prompt {len(text)} chars (~{len(text) // 4} tokens)")


if __name__ == "__main__":
    main()
