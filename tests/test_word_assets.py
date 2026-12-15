from __future__ import annotations

import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"


class WordAssetsTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.cet4 = json.loads((ASSETS / "words_cet4.json").read_text(encoding="utf-8"))
        cls.cet6 = json.loads((ASSETS / "words_cet6.json").read_text(encoding="utf-8"))
        cls.banks = json.loads((ASSETS / "banks.json").read_text(encoding="utf-8"))
        cls.index = json.loads((ASSETS / "word_index.json").read_text(encoding="utf-8"))

    def test_banks_only_contain_cet4_and_cet6(self) -> None:
        ids = [bank["id"] for bank in self.banks["banks"]]
        self.assertEqual(["cet4", "cet6"], ids)
        self.assertFalse((ASSETS / "words_sxb.json").exists())

    def test_counts_match_metadata(self) -> None:
        by_id = {bank["id"]: bank["count"] for bank in self.banks["banks"]}
        self.assertEqual(by_id["cet4"], len(self.cet4["words"]))
        self.assertEqual(by_id["cet6"], len(self.cet6["words"]))
        self.assertGreaterEqual(len(self.cet4["words"]), 4000)
        self.assertGreaterEqual(len(self.cet6["words"]), 1500)

    def test_entries_have_compact_fields_and_clean_translation(self) -> None:
        for payload in (self.cet4, self.cet6):
            for entry in payload["words"]:
                self.assertEqual({"id", "word", "translation"}, set(entry.keys()))
                self.assertTrue(entry["word"])
                self.assertTrue(entry["translation"].strip())
                self.assertLessEqual(len(entry["translation"]), 120)

    def test_cet6_excludes_cet4_words(self) -> None:
        cet4_words = {entry["word"].lower() for entry in self.cet4["words"]}
        cet6_words = {entry["word"].lower() for entry in self.cet6["words"]}
        self.assertFalse(cet4_words & cet6_words)

    def test_lookup_index_covers_common_words(self) -> None:
        self.assertGreater(len(self.index), 100000)
        self.assertIn("apple", self.index)
        self.assertIn("abandon", self.index)


if __name__ == "__main__":
    unittest.main()
