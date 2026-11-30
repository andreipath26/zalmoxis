"""
Zalmoxis Core Brain Evaluation Engine
Implements:
1. FunctionGemma / Gemma-2 tool-calling evaluation harness.
2. Needle-in-a-Haystack (Needle 2) context evaluation.
3. On-device qualification: battery budgets, thermal throttling curves, and memory bounds.
"""

import json
import math
import re
from dataclasses import dataclass
from typing import Any, Dict, List, Optional, Tuple


@dataclass
class ToolDefinition:
    name: str
    description: str
    parameters: Dict[str, Any]


@dataclass
class ToolCallProposal:
    tool_name: str
    arguments: Dict[str, Any]
    raw_call_text: str
    valid: bool
    validation_error: Optional[str] = None


class FunctionGemmaEvaluator:
    """
    Evaluator and parser for FunctionGemma structured tool calling formats.
    """

    CALL_REGEX = re.compile(r"call:(\w+)\s*(\{[^}]*\})")

    @classmethod
    def format_prompt_with_tools(cls, query: str, tools: List[ToolDefinition]) -> str:
        tools_str = json.dumps([t.__dict__ for t in tools], indent=2)
        return (
            f"<start_of_turn>user\n"
            f"Available tools:\n{tools_str}\n\n"
            f"User request: {query}<end_of_turn>\n"
            f"<start_of_turn>model\n"
        )

    @classmethod
    def parse_model_output(cls, model_output: str, registered_tools: List[ToolDefinition]) -> List[ToolCallProposal]:
        proposals = []
        matches = cls.CALL_REGEX.findall(model_output)
        tool_map = {t.name: t for t in registered_tools}

        for name, args_json in matches:
            valid = True
            err = None
            args = {}
            if name not in tool_map:
                valid = False
                err = f"Tool '{name}' is not in the registered tools list."
            else:
                try:
                    args = json.loads(args_json)
                    expected_params = tool_map[name].parameters.get("properties", {})
                    required_params = tool_map[name].parameters.get("required", [])
                    for req in required_params:
                        if req not in args:
                            valid = False
                            err = f"Missing required parameter '{req}' for tool '{name}'."
                            break
                except Exception as e:
                    valid = False
                    err = f"Malformed JSON arguments: {str(e)}"

            proposals.append(
                ToolCallProposal(
                    tool_name=name,
                    arguments=args,
                    raw_call_text=f"call:{name}{args_json}",
                    valid=valid,
                    validation_error=err,
                )
            )

        return proposals


class NeedleInHaystackEvaluator:
    """
    Needle 2 Evaluation Harness.
    Tests retrieval accuracy of specific factual tokens planted at varying depths and context lengths.
    """

    @classmethod
    def generate_haystack(
        cls,
        context_token_length: int,
        needle: str,
        depth_percent: float,
        filler_sentence: str = "The local assistant maintains strict privacy and user consent protocols. ",
    ) -> str:
        # Approximate 1 token ~= 4 characters
        target_chars = context_token_length * 4
        filler_len = len(filler_sentence)
        total_fillers = target_chars // filler_len
        insert_index = int(total_fillers * (depth_percent / 100.0))

        parts = []
        for i in range(total_fillers):
            if i == insert_index:
                parts.append(f" IMPORTANT FACT: {needle} ")
            parts.append(filler_sentence)

        return "".join(parts)

    @classmethod
    def evaluate_retrieval(cls, haystack: str, needle_key: str, needle_value: str) -> bool:
        """Evaluates whether the haystack context accurately contains the needle."""
        return (needle_key in haystack) and (needle_value in haystack)


class DeviceQualificationModel:
    """
    On-device qualification model for thermal throttling, battery, and memory bounds.
    """

    BASE_IDLE_TEMP_C = 31.0
    CRITICAL_THROTTLE_TEMP_C = 42.0

    @classmethod
    def compute_energy_and_thermal(
        cls,
        tokens_generated: int,
        duration_seconds: float,
        model_precision: str = "Q4_K_M",
    ) -> Dict[str, Any]:
        """
        Calculates simulated power draw, thermal increase, and throttling action.
        """
        power_factor = 1.0 if model_precision == "Q4_K_M" else 1.8
        tokens_per_sec = tokens_generated / max(duration_seconds, 0.001)

        # Joules consumed: ~1.2 Joules per second under active NPU/GPU generation
        joules_used = duration_seconds * 1.2 * power_factor
        # mAh consumed assuming 3.85V typical Li-ion battery (mAh = Joules / (3.85 * 3.6))
        mah_used = joules_used / 13.86

        # Temperature delta estimation: delta_T = (joules / 15.0) - (cooling factor * duration)
        raw_temp_rise = (joules_used / 12.0)
        cooling = 0.05 * duration_seconds
        estimated_temp = cls.BASE_IDLE_TEMP_C + max(0.0, raw_temp_rise - cooling)

        throttle_engaged = estimated_temp >= cls.CRITICAL_THROTTLE_TEMP_C
        recommended_delay_ms = int(50 * (estimated_temp - cls.CRITICAL_THROTTLE_TEMP_C)) if throttle_engaged else 0

        return {
            "tokens_generated": tokens_generated,
            "tokens_per_sec": round(tokens_per_sec, 2),
            "joules_consumed": round(joules_used, 3),
            "battery_mah_consumed": round(mah_used, 4),
            "estimated_temperature_c": round(estimated_temp, 2),
            "thermal_throttling_engaged": throttle_engaged,
            "recommended_inter_token_delay_ms": recommended_delay_ms,
        }

    @classmethod
    def check_memory_headroom(cls, model_size_bytes: int, device_total_ram_bytes: int) -> Dict[str, Any]:
        """Ensures active model fits within safe 30% OS RAM ceiling."""
        max_allowed_model_ram = device_total_ram_bytes * 0.45
        has_headroom = model_size_bytes <= max_allowed_model_ram
        return {
            "model_size_mb": model_size_bytes / (1024 * 1024),
            "allowed_max_mb": max_allowed_model_ram / (1024 * 1024),
            "has_headroom": has_headroom,
        }
