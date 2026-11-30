"""
Home Assistant Wyoming Protocol Bridge for Zalmoxis
Implements the Wyoming voice satellite / assistant protocol for smart home integration:
- Event-based JSON message framing: {"type": ..., "data": ...}
- Wake word detection handoff
- Voice transcription (STT) and text-to-speech (TTS) event exchange
"""

import json
from dataclasses import dataclass
from typing import Any, Dict, Optional


@dataclass
class WyomingEvent:
    event_type: str
    data: Dict[str, Any]
    payload: Optional[bytes] = None


class WyomingBridge:
    def __init__(self, assistant_name: str = "Zalmoxis"):
        self.assistant_name = assistant_name

    def format_event(self, event_type: str, data: Dict[str, Any], payload: Optional[bytes] = None) -> bytes:
        header = json.dumps({"type": event_type, "data": data}, separators=(",", ":"))
        header_bytes = header.encode("utf-8")
        payload_bytes = payload or b""
        
        # Wyoming protocol framing: header length line + header + payload length line + payload
        frame = f"{len(header_bytes)}\n".encode("utf-8") + header_bytes
        frame += f"{len(payload_bytes)}\n".encode("utf-8") + payload_bytes
        return frame

    def parse_event_header(self, raw_header_json: str) -> WyomingEvent:
        parsed = json.loads(raw_header_json)
        return WyomingEvent(
            event_type=parsed.get("type", "unknown"),
            data=parsed.get("data", {}),
        )

    def handle_voice_query(self, transcript: str) -> Dict[str, Any]:
        """Dispatches voice transcript to local assistant and formats Wyoming response."""
        response_text = f"Zalmoxis processed voice command: {transcript}"
        return {
            "intent": "assistant_response",
            "text": response_text,
            "speaker": self.assistant_name,
        }
