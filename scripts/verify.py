from __future__ import annotations

import json
import sys
import unittest
from pathlib import Path

PROJECT_ROOT = Path(__file__).resolve().parent.parent

REQUIRED_FILES = (
    "AGENTS.md",
    "CLAUDE.md",
    "HANDOFF.md",
    "README.md",
    ".gitignore",
    "docs/INDEX.md",
    "docs/ERROR-LEDGER.md",
    "scripts/verify.py",
)

REQUIRED_DIRS = (
    "docs",
    "work",
    "outputs",
    "scripts",
)


def is_src_exempted(root: Path) -> bool:
    if (root / "app" / "build.gradle").is_file():
        return True
    layout_file = root / ".project-layout.json"
    if layout_file.is_file():
        try:
            payload = json.loads(layout_file.read_text(encoding="utf-8"))
            if isinstance(payload, dict):
                if payload.get("exempt_src"):
                    return True
                exempt_list = payload.get("exempt")
                if isinstance(exempt_list, list) and "src" in exempt_list:
                    return True
        except (OSError, ValueError):
            pass
    pairs = (
        ("client", "server"),
        ("raw", "wiki"),
        ("core", "web"),
        ("backend", "frontend"),
    )
    for first_dir, second_dir in pairs:
        if (root / first_dir).is_dir() and (root / second_dir).is_dir():
            return True
    if (root / "src-rust").is_dir():
        return True
    if (root / "packages").is_dir() and (
        (root / "apps").is_dir() or (root / "package.json").is_file()
    ):
        return True
    return False


def check_structure(root: Path) -> list[str]:
    errors: list[str] = []
    for rel_dir in REQUIRED_DIRS:
        if not (root / rel_dir).is_dir():
            errors.append(f"缺少目录: {rel_dir}/")
    if not is_src_exempted(root) and not (root / "src").is_dir():
        errors.append("缺少目录: src/")
    for rel_file in REQUIRED_FILES:
        if not (root / rel_file).is_file():
            errors.append(f"缺少文件: {rel_file}")
    has_brief = (root / "brief.md").is_file() or (root / "docs" / "brief.md").is_file()
    if not has_brief:
        errors.append("缺少文件: brief.md")
    claude_file = root / "CLAUDE.md"
    if claude_file.is_file():
        first_line = claude_file.read_text(encoding="utf-8").splitlines()[:1]
        if not first_line or first_line[0].strip() != "@AGENTS.md":
            errors.append("CLAUDE.md 首行必须为 @AGENTS.md")
    return errors


def run_tests(root: Path) -> int:
    tests_dir = root / "tests"
    if not tests_dir.is_dir():
        print("[verify] 未检测到 tests/，跳过单元测试。")
        return 0
    test_files = list(tests_dir.glob("test_*.py"))
    if not test_files:
        print("[verify] tests/ 下暂无 test_*.py，跳过单元测试。")
        return 0
    loader = unittest.TestLoader()
    suite = loader.discover(start_dir=str(tests_dir))
    runner = unittest.TextTestRunner(verbosity=2)
    result = runner.run(suite)
    return 0 if result.wasSuccessful() else 1


def main() -> int:
    structure_errors = check_structure(PROJECT_ROOT)
    if structure_errors:
        print("[verify] 目录与文件自检失败：", file=sys.stderr)
        for item in structure_errors:
            print(f"  - {item}", file=sys.stderr)
        return 1
    print("[verify] 项目核心结构检查通过。")
    return run_tests(PROJECT_ROOT)


if __name__ == "__main__":
    if hasattr(sys.stdout, "reconfigure"):
        try:
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
            sys.stderr.reconfigure(encoding="utf-8", errors="replace")
        except Exception:
            pass
    sys.exit(main())
