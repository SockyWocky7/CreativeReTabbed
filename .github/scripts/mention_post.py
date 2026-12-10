import re
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from triage_post import clean  # noqa: E402

MAX_REPLY = 1500


def main():
    raw = Path(sys.argv[1]).read_text(encoding="utf-8")
    requester = sys.argv[3]
    lines, in_notice = [], False
    for line in raw.splitlines():
        if re.match(r"^\s*[●✗✓]", line):
            in_notice = True
            continue
        if in_notice and line.startswith("   "):
            continue
        in_notice = False
        lines.append(line)
    reply = clean("\n".join(lines), MAX_REPLY) or "I couldn't come up with an answer for that."
    footer = (
        "\n\n<!-- issue-helper-reply -->\n"
        f"<sub>Automated reply by GitHub Copilot, because {requester} asked. It can be wrong.</sub>\n"
    )
    Path(sys.argv[2]).write_text(reply + footer, encoding="utf-8")
    print(reply)


if __name__ == "__main__":
    main()
