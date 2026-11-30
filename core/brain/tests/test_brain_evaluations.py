import unittest
from core.brain.src.evaluation_engine import (
    DeviceQualificationModel,
    FunctionGemmaEvaluator,
    NeedleInHaystackEvaluator,
    ToolDefinition,
)


class TestBrainEvaluations(unittest.TestCase):
    def setUp(self):
        self.calendar_tool = ToolDefinition(
            name="calendar_create_event",
            description="Create an event on the local calendar",
            parameters={
                "type": "object",
                "properties": {
                    "title": {"type": "string"},
                    "start_time": {"type": "string"},
                },
                "required": ["title", "start_time"],
            },
        )
        self.tools = [self.calendar_tool]

    def test_function_gemma_formatting_and_parsing(self):
        prompt = FunctionGemmaEvaluator.format_prompt_with_tools("Schedule meeting tomorrow at 9am", self.tools)
        self.assertIn("Available tools:", prompt)
        self.assertIn("calendar_create_event", prompt)

        # Valid model output
        model_output = 'I will schedule that.\ncall:calendar_create_event{"title": "Team Sync", "start_time": "09:00"}'
        proposals = FunctionGemmaEvaluator.parse_model_output(model_output, self.tools)
        self.assertEqual(len(proposals), 1)
        prop = proposals[0]
        self.assertTrue(prop.valid)
        self.assertEqual(prop.tool_name, "calendar_create_event")
        self.assertEqual(prop.arguments["title"], "Team Sync")

        # Invalid tool name output
        bad_output = 'call:unknown_tool{"query": "test"}'
        bad_proposals = FunctionGemmaEvaluator.parse_model_output(bad_output, self.tools)
        self.assertEqual(len(bad_proposals), 1)
        self.assertFalse(bad_proposals[0].valid)

        # Missing required parameter
        missing_param_output = 'call:calendar_create_event{"title": "Team Sync"}'
        missing_proposals = FunctionGemmaEvaluator.parse_model_output(missing_param_output, self.tools)
        self.assertEqual(len(missing_proposals), 1)
        self.assertFalse(missing_proposals[0].valid)
        self.assertIn("Missing required parameter", missing_proposals[0].validation_error)

    def test_needle_in_haystack_evaluator(self):
        needle = "PIN_CODE is 99482"
        haystack = NeedleInHaystackEvaluator.generate_haystack(
            context_token_length=1000,
            needle=needle,
            depth_percent=50.0,
        )
        self.assertIn(needle, haystack)
        found = NeedleInHaystackEvaluator.evaluate_retrieval(haystack, "PIN_CODE", "99482")
        self.assertTrue(found)

    def test_device_qualification_battery_and_thermal(self):
        # 500 tokens in 25 seconds
        metrics = DeviceQualificationModel.compute_energy_and_thermal(
            tokens_generated=500,
            duration_seconds=25.0,
            model_precision="Q4_K_M",
        )
        self.assertEqual(metrics["tokens_per_sec"], 20.0)
        self.assertTrue(metrics["joules_consumed"] > 0)
        self.assertTrue(metrics["battery_mah_consumed"] > 0)
        self.assertFalse(metrics["thermal_throttling_engaged"])

        # High burst generation causing simulated thermal rise over 42C
        hot_metrics = DeviceQualificationModel.compute_energy_and_thermal(
            tokens_generated=5000,
            duration_seconds=120.0,
            model_precision="FP16",
        )
        self.assertTrue(hot_metrics["thermal_throttling_engaged"])
        self.assertTrue(hot_metrics["recommended_inter_token_delay_ms"] > 0)

    def test_memory_headroom_check(self):
        # 1.5 GB model on 6 GB device RAM -> safe
        headroom = DeviceQualificationModel.check_memory_headroom(
            model_size_bytes=1500 * 1024 * 1024,
            device_total_ram_bytes=6 * 1024 * 1024 * 1024,
        )
        self.assertTrue(headroom["has_headroom"])

        # 4 GB model on 6 GB device RAM -> exceed 45% ceiling
        headroom_tight = DeviceQualificationModel.check_memory_headroom(
            model_size_bytes=4000 * 1024 * 1024,
            device_total_ram_bytes=6 * 1024 * 1024 * 1024,
        )
        self.assertFalse(headroom_tight["has_headroom"])


if __name__ == "__main__":
    unittest.main()
