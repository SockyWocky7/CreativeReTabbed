import json
import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from triage_prep import ROOT, context_sections  # noqa: E402

PROMPT = ROOT / ".github" / "triage" / "mention-prompt.md"
MAX_COMMENTS = 15
MAX_COMMENT = 1500
MAX_REQUEST = 2000


def flatten(pages):
    return [c for page in pages for c in (page if isinstance(page, list) else [page])]


def trim(text, limit):
    text = re.sub(r"<!--.*?-->", "", (text or "")).strip()
    return text if len(text) <= limit else text[:limit] + " [truncated]"


def main():
    issue = json.loads(Path(sys.argv[1]).read_text(encoding="utf-8"))
    others = json.loads(Path(sys.argv[2]).read_text(encoding="utf-8"))
    comments = flatten(json.loads(Path(sys.argv[3]).read_text(encoding="utf-8")))
    request_id = int(sys.argv[4])
    out = Path(sys.argv[5])

    request = next((c for c in comments if c["id"] == request_id), None)
    earlier = [c for c in comments if c["id"] != request_id and (not request or c["id"] < request_id)]
    earlier = earlier[-MAX_COMMENTS:]

    thread = [
        f"[{c['user']['login']}{' (bot)' if c['user'].get('type') == 'Bot' else ''}]: {trim(c['body'], MAX_COMMENT)}"
        for c in earlier
    ] or ["(no comments)"]
    req = trim(request["body"], MAX_REQUEST) if request else "(request comment not found)"
    who = request["user"]["login"] if request else "?"

    sections = (
        [PROMPT.read_text(encoding="utf-8").strip()]
        + context_sections(issue, others)
        + ["# THREAD SO FAR (untrusted)\n<<<\n" + "\n\n".join(thread) + "\n>>>",
           f"# REQUEST from maintainer {who}\n{req}"]
    )
    text = "\n\n".join(sections) + "\n"
    out.write_text(text, encoding="utf-8")
    print(f"issue #{issue['number']}: {len(earlier)} earlier comments, prompt {len(text)} chars (~{len(text) // 4} tokens)")


if __name__ == "__main__":
    main()
