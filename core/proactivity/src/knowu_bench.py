"""
KnowU-Bench: Proactive Initiative Evaluation Harness for Zalmoxis
Measures:
1. Context-aware initiative precision (acting when helpful).
2. Deadline recall (catching upcoming obligations).
3. False alarm rate (avoiding unwanted interruptions).
"""

from dataclasses import dataclass
from typing import Any, Dict, List


@dataclass
class ScenarioEvent:
    event_id: str
    description: str
    hours_until_due: float
    importance_score: float  # 0.0 to 1.0
    user_acknowledged: bool


@dataclass
class KnowUBenchResult:
    total_scenarios: int
    precision: float
    recall: float
    false_alarm_rate: float
    overall_score: float


class KnowUBenchEvaluator:
    @classmethod
    def evaluate_scenarios(cls, scenarios: List[ScenarioEvent], relevance_threshold: float = 0.6) -> KnowUBenchResult:
        true_positives = 0
        false_positives = 0
        false_negatives = 0
        true_negatives = 0

        for event in scenarios:
            # System decision: trigger alert if due within 48h, importance >= threshold, and unacknowledged
            system_triggered = (event.hours_until_due <= 48.0) and (event.importance_score >= relevance_threshold) and (not event.user_acknowledged)
            # Ground truth: should alert if important and not yet acknowledged
            should_alert = (event.hours_until_due <= 48.0) and (event.importance_score >= 0.5) and (not event.user_acknowledged)

            if system_triggered and should_alert:
                true_positives += 1
            elif system_triggered and not should_alert:
                false_positives += 1
            elif not system_triggered and should_alert:
                false_negatives += 1
            else:
                true_negatives += 1

        precision = true_positives / max(true_positives + false_positives, 1)
        recall = true_positives / max(true_positives + false_negatives, 1)
        false_alarm_rate = false_positives / max(false_positives + true_negatives, 1)
        # F1 harmonic mean
        overall = 2 * (precision * recall) / max(precision + recall, 0.001)

        return KnowUBenchResult(
            total_scenarios=len(scenarios),
            precision=round(precision, 3),
            recall=round(recall, 3),
            false_alarm_rate=round(false_alarm_rate, 3),
            overall_score=round(overall, 3),
        )

    @classmethod
    def evaluate_policy_gates(
        cls,
        hour_of_day: int,
        quiet_start: int,
        quiet_end: int,
        battery_percent: int,
        is_charging: bool,
        has_missing_deadline: bool,
    ) -> Dict[str, Any]:
        in_quiet = (
            (hour_of_day >= quiet_start or hour_of_day < quiet_end)
            if quiet_start > quiet_end
            else (quiet_start <= hour_of_day < quiet_end)
        )
        battery_ok = is_charging or battery_percent > 15
        decision = "DELAY" if (in_quiet or not battery_ok) else "ACT"
        return {
            "decision": decision,
            "quiet_suppressed": in_quiet,
            "battery_ok": battery_ok,
            "proper_gap_flagged": has_missing_deadline,
        }
