import json
import re
import sys
from pathlib import Path

CATEGORIES = {"bug": "bug", "feature": "enhancement", "banner": "banner request", "question": "question", "other": None}
VERDICTS = {"duplicate", "known", "already_supported", "banner_exists", "needs_info", "invalid", "new"}
MAX_SUMMARY = 700

FOOTER = (
    "\n\n<!-- issue-triage -->\n<sub>Automated message by GitHub Copilot. This is a one-time message. It can be wrong: if it is, reply here and a "
    "human will take a look.</sub>"
)


def clean(text, limit):
    text = str(text or "").strip()
    text = re.sub(r"<[^>]*>", "", text)
    text = re.sub(r"!\[[^\]]*\]\([^)]*\)", "", text)
    text = re.sub(r"\b(gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,})", "[redacted]", text)
    text = text.replace("@", "@​")
    return text[:limit].strip()


def parse(path):
    raw = Path(path).read_text(encoding="utf-8").strip()
    objs = [o for o in re.findall(r"\{[^{}]*\}", raw, re.S) if '"verdict"' in o]
    data = json.loads(objs[-1] if objs else raw)
    category = data.get("category") if data.get("category") in CATEGORIES else "other"
    verdict = data.get("verdict") if data.get("verdict") in VERDICTS else "new"
    related = [int(n) for n in data.get("related_issues", []) if str(n).isdigit()][:3]
    if verdict == "duplicate" and not related:
        verdict = "new"
    missing = [clean(x, 120) for x in data.get("missing_info", []) if str(x).strip()][:5]
    return category, verdict, related, missing, clean(data.get("summary"), MAX_SUMMARY)


def main():
    try:
        category, verdict, related, missing, summary = parse(sys.argv[1])
    except Exception as e:
        print(f"could not parse model output ({e}), falling back to a plain notify")
        category, verdict, related, missing, summary = "other", "fallback", [], [], ""
    out = Path(sys.argv[2])
    owner = sys.argv[3]

    parts = []
    if verdict == "duplicate":
        refs = ", ".join(f"#{n}" for n in related)
        parts.append(f"This looks like a duplicate of {refs}.")
    if summary:
        parts.append(summary)
    if verdict == "needs_info" and missing:
        parts.append("Could you add:\n" + "\n".join(f"- {m}" for m in missing))
    if verdict == "new":
        if category == "banner":
            parts.append(f"This is a valid banner request. @{owner} has been notified and will be on it soon.")
        else:
            parts.append(f"This hasn't come up before. @{owner} has been notified and will be on it soon.")

    if verdict == "fallback":
        parts.append(f"Thanks for the report. @{owner} has been notified and will be on it soon.")

    labels = []
    if CATEGORIES.get(category):
        labels.append(CATEGORIES[category])
    if verdict == "duplicate":
        labels.append("duplicate")
    if verdict == "invalid":
        labels.append("invalid")
    if verdict == "needs_info":
        labels.append("needs info")

    (out / "comment.md").write_text("\n\n".join(parts) + FOOTER + "\n", encoding="utf-8")
    (out / "labels.txt").write_text("\n".join(labels) + "\n", encoding="utf-8")
    print(f"category={category} verdict={verdict} related={related} labels={labels}")


if __name__ == "__main__":
    main()
