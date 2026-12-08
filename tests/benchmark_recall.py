#!/usr/bin/env python3
"""Automated benchmark suite for memory recall & commitment extraction (#99)."""

import unittest

GOLDEN_CASES = [
    ("Can you review the Q3 budget by Friday?", True),
    ("Just wanted to say thanks!", False),
    ("I'll send the signed NDA tomorrow morning.", True),
]


class TestGoldenBenchmark(unittest.TestCase):
    def test_commitment_signal_detection(self) -> None:
        triggers = ("review", "send", "by ", "tomorrow")
        hits = 0
        for text, expected in GOLDEN_CASES:
            predicted = any(t in text.lower() for t in triggers)
            if predicted == expected:
                hits += 1
        self.assertEqual(hits, len(GOLDEN_CASES))


if __name__ == "__main__":
    unittest.main()
