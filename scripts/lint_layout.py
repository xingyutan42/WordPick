from __future__ import annotations

import sys
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent


def main() -> int:
    issues: list[str] = []
    claude_path = PROJECT_ROOT / "CLAUDE.md"
    if claude_path.is_file():
        lines = claude_path.read_text(encoding="utf-8").splitlines()
        if not lines or lines[0].strip() != "@AGENTS.md":
            issues.append("CLAUDE.md 首行应为 @AGENTS.md")
    index_path = PROJECT_ROOT / "docs" / "INDEX.md"
    if index_path.is_file():
        content = index_path.read_text(encoding="utf-8")
        if (PROJECT_ROOT / "brief.md").is_file() and "../brief.md" not in content:
            issues.append("docs/INDEX.md 未链接到根级 ../brief.md")
        elif (
            not (PROJECT_ROOT / "brief.md").is_file()
            and (PROJECT_ROOT / "docs" / "brief.md").is_file()
            and "brief.md" not in content
        ):
            issues.append("docs/INDEX.md 未链接到 docs/brief.md")
    if issues:
        for issue in issues:
            print(f"[lint] {issue}", file=sys.stderr)
        return 1
    print("[lint] 布局规范检查通过。")
    return 0


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        try:
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
            sys.stderr.reconfigure(encoding="utf-8", errors="replace")
        except Exception:
            pass
    sys.exit(main())
