import unittest
from server.src.wyoming_bridge import WyomingBridge


class TestWyomingBridge(unittest.TestCase):
    def setUp(self):
        self.bridge = WyomingBridge(assistant_name="Zalmoxis-LivingRoom")

    def test_wyoming_event_formatting_and_parsing(self):
        event_bytes = self.bridge.format_event(
            event_type="wake",
            data={"name": "hey_zalmoxis", "timestamp": 123456789},
        )
        self.assertTrue(b"wake" in event_bytes)
        self.assertTrue(b"hey_zalmoxis" in event_bytes)

        # Parse header
        raw_json = '{"type": "transcript", "data": {"text": "Turn off living room lights"}}'
        parsed = self.bridge.parse_event_header(raw_json)
        self.assertEqual(parsed.event_type, "transcript")
        self.assertEqual(parsed.data["text"], "Turn off living room lights")

    def test_voice_query_dispatch(self):
        resp = self.bridge.handle_voice_query("Set thermostat to 21 degrees")
        self.assertEqual(resp["intent"], "assistant_response")
        self.assertIn("Set thermostat to 21 degrees", resp["text"])
        self.assertEqual(resp["speaker"], "Zalmoxis-LivingRoom")


if __name__ == "__main__":
    unittest.main()
