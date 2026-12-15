from __future__ import annotations

import argparse
import csv
import json
import re
from pathlib import Path

WORD_RE = re.compile(r"^[a-z][a-z'-]{1,31}$", re.I)
POS_RE = re.compile(r"^(?:a|ad|adj|adv|n|v|vt|vi|prep|conj|pron|num|art|int)\.\s*", re.I)


def clean_translation(raw: str) -> str:
    lines: list[str] = []
    seen: set[str] = set()
    for line in (raw or "").replace("\\n", "\n").splitlines():
        line = re.sub(r"\[[^\]]*\]", "", line).strip()
        if not line:
            continue
        pos = ""
        match = POS_RE.match(line)
        if match:
            pos = match.group(0).strip() + " "
            line = line[match.end():].strip()
        meanings = []
        for meaning in re.split(r"[，,；;、]", line):
            meaning = re.sub(r"\s+", " ", meaning).strip(" ，,；;、")
            if meaning and meaning not in seen:
                seen.add(meaning)
                meanings.append(meaning)
        if meanings:
            lines.append(pos + "，".join(meanings))
        if len(lines) >= 2:
            break
    result = "；".join(lines)
    return result[:119].rstrip("；，、 ") + ("…" if len(result) > 120 else "")


def main() -> int:
    parser = argparse.ArgumentParser(description="Build compact CET-4/CET-6 assets and ECDICT lookup index")
    parser.add_argument("--ecdict", required=True, type=Path)
    parser.add_argument("--out", required=True, type=Path)
    args = parser.parse_args()
    rows: dict[str, dict[str, str]] = {}
    with args.ecdict.open(encoding="utf-8-sig", newline="", errors="replace") as handle:
        for row in csv.DictReader(handle):
            word = (row.get("word") or "").strip().lower()
            translation = clean_translation(row.get("translation") or "")
            if WORD_RE.fullmatch(word) and translation:
                rows.setdefault(word, {"word": word, "translation": translation, "tag": row.get("tag") or ""})

    cet4: dict[str, str] = {}
    cet6: dict[str, str] = {}
    for word, row in rows.items():
        tags = set(re.split(r"[\s,;]+", row["tag"].lower()))
        if tags & {"cet4", "gk", "zk"}:
            cet4[word] = row["translation"]
        elif "cet6" in tags:
            cet6[word] = row["translation"]
    cet6 = {word: meaning for word, meaning in cet6.items() if word not in cet4}
    if not (4000 <= len(cet4) <= 6000):
        raise SystemExit(f"Unexpected CET-4 count {len(cet4)}; expected a complete ECDICT list (4,000–6,000).")
    if not (1500 <= len(cet6) <= 3000):
        raise SystemExit(f"Unexpected CET-6 additional count {len(cet6)}; inspect ECDICT tag coverage.")

    args.out.mkdir(parents=True, exist_ok=True)
    banks = []
    for bank_id, name, desc, vocab in (
        ("cet4", "四级", "大学英语四级核心词汇", cet4),
        ("cet6", "六级", "六级新增核心词汇（已排除四级）", cet6),
    ):
        entries = [{"id": i + 1, "word": word, "translation": vocab[word]} for i, word in enumerate(sorted(vocab))]
        payload = {"id": bank_id, "name": name, "desc": desc, "count": len(entries), "words": entries}
        (args.out / f"words_{bank_id}.json").write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
        banks.append({"id": bank_id, "name": name, "desc": desc, "count": len(entries)})
    (args.out / "banks.json").write_text(json.dumps({"banks": banks}, ensure_ascii=False, indent=2), encoding="utf-8")
    index = {word: row["translation"] for word, row in sorted(rows.items())}
    (args.out / "word_index.json").write_text(json.dumps(index, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
    print(f"CET-4: {len(cet4)} words; CET-6 additional: {len(cet6)} words; lookup index: {len(index)} words")
    print("Source: ECDICT (MIT) https://github.com/skywind3000/ECDICT")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
