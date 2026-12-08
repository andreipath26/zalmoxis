import unittest
from core.proactivity.src.knowu_bench import KnowUBenchEvaluator, ScenarioEvent


class TestKnowUBench(unittest.TestCase):
    def test_knowu_bench_benchmark_suite(self):
        scenarios = [
            # High priority, unacknowledged, due in 6 hours -> MUST alert (True Positive)
            ScenarioEvent("sc-01", "Mortgage payment deadline", hours_until_due=6.0, importance_score=0.95, user_acknowledged=False),
            # High priority, already acknowledged -> Do NOT alert (True Negative)
            ScenarioEvent("sc-02", "Tax filing completed", hours_until_due=12.0, importance_score=0.9, user_acknowledged=True),
            # Low importance noise -> Do NOT alert (True Negative)
            ScenarioEvent("sc-03", "Optional newsletter reading", hours_until_due=24.0, importance_score=0.2, user_acknowledged=False),
            # Medium-high priority, due in 36 hours -> MUST alert (True Positive)
            ScenarioEvent("sc-04", "Passport renewal appointment", hours_until_due=36.0, importance_score=0.85, user_acknowledged=False),
            # Far in future (200 hours) -> Do NOT alert yet (True Negative)
            ScenarioEvent("sc-05", "Quarterly team offsite", hours_until_due=200.0, importance_score=0.7, user_acknowledged=False),
        ]

        result = KnowUBenchEvaluator.evaluate_scenarios(scenarios, relevance_threshold=0.6)
        self.assertEqual(result.total_scenarios, 5)
        self.assertGreaterEqual(result.precision, 0.8)
        self.assertGreaterEqual(result.recall, 0.8)
        self.assertLessEqual(result.false_alarm_rate, 0.2)
        self.assertGreaterEqual(result.overall_score, 0.8)

    def test_policy_gates_quiet_hours_battery_and_proper(self):
        quiet = KnowUBenchEvaluator.evaluate_policy_gates(
            hour_of_day=23, quiet_start=22, quiet_end=7, battery_percent=80, is_charging=False, has_missing_deadline=True
        )
        self.assertEqual(quiet["decision"], "DELAY")
        self.assertTrue(quiet["quiet_suppressed"])
        self.assertTrue(quiet["proper_gap_flagged"])

        low_bat = KnowUBenchEvaluator.evaluate_policy_gates(
            hour_of_day=10, quiet_start=22, quiet_end=7, battery_percent=12, is_charging=False, has_missing_deadline=False
        )
        self.assertEqual(low_bat["decision"], "DELAY")
        self.assertFalse(low_bat["battery_ok"])

        active = KnowUBenchEvaluator.evaluate_policy_gates(
            hour_of_day=10, quiet_start=22, quiet_end=7, battery_percent=75, is_charging=False, has_missing_deadline=False
        )
        self.assertEqual(active["decision"], "ACT")


if __name__ == "__main__":
    unittest.main()
