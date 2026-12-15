from __future__ import annotations

import datetime
import json
import sys
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent


def main() -> int:
    outputs_dir = PROJECT_ROOT / "outputs"
    if not outputs_dir.is_dir():
        print("[release_sync] 缺少 outputs/ 目录。", file=sys.stderr)
        return 1
    artifacts = sorted(
        item.name for item in outputs_dir.iterdir() if not item.name.startswith(".")
    )
    summary = {
        "project": PROJECT_ROOT.name,
        "checked_at": datetime.date.today().isoformat(),
        "outputs_count": len(artifacts),
        "artifacts": artifacts,
    }
    print(json.dumps(summary, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        try:
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
            sys.stderr.reconfigure(encoding="utf-8", errors="replace")
        except Exception:
            pass
    sys.exit(main())
