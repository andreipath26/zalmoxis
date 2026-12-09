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
    def __init__(
        self,
        assistant_name: str = "Zalmoxis",
        memory_engine: Optional[Any] = None,
        scope_user: str = "server-owner",
        scope_client: str = "desktop-sync",
    ):
        self.assistant_name = assistant_name
        self.memory_engine = memory_engine
        self.scope_user = scope_user
        self.scope_client = scope_client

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

    def read_event_frame(self, raw: bytes) -> WyomingEvent:
        nl1 = raw.find(b"\n")
        if nl1 < 0:
            raise ValueError("Malformed Wyoming frame: missing header length delimiter")
        header_len = int(raw[:nl1].decode("utf-8"))
        hdr_start = nl1 + 1
        hdr_end = hdr_start + header_len
        if hdr_end > len(raw):
            raise ValueError("Truncated Wyoming frame header")
        header_json = raw[hdr_start:hdr_end].decode("utf-8")
        event = self.parse_event_header(header_json)

        nl2 = raw.find(b"\n", hdr_end)
        if nl2 >= 0:
            payload_len = int(raw[hdr_end:nl2].decode("utf-8"))
            p_start = nl2 + 1
            p_end = p_start + payload_len
            if p_end > len(raw):
                raise ValueError("Truncated Wyoming frame payload")
            if payload_len > 0:
                event.payload = raw[p_start:p_end]
        return event

    def handle_voice_query(self, transcript: str) -> Dict[str, Any]:
        """Dispatches voice transcript to local MemoryEngine when present and formats Wyoming response."""
        citations = []
        if self.memory_engine is not None and transcript.strip():
            hits = self.memory_engine.search_semantic(
                transcript,
                scope_user=self.scope_user,
                scope_client=self.scope_client,
                top_k=3,
            )
            q_lower = transcript.lower()
            for node, score in hits:
                if score > 0.1 or any(tok in node.content.lower() for tok in q_lower.split() if len(tok) >= 3):
                    citations.append({"node_id": node.id, "content": node.content, "score": round(float(score), 4)})

        if citations:
            summary = "; ".join(c["content"] for c in citations[:2])
            response_text = f"Zalmoxis confirmed from local memory: {summary}"
        else:
            response_text = f"Zalmoxis processed voice command: {transcript}"
        return {
            "intent": "assistant_response",
            "text": response_text,
            "speaker": self.assistant_name,
            "citations": citations,
        }
