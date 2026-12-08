"""
Track 2 (Part 3): Privacy-Preserving Federated Aggregation Engine for Zalmoxis Server.
Validates L2 norm bounds on differentially private weight deltas, performs FedAvg aggregation,
and publishes SHA-256 / TUF-compatible adapter checkpoint manifests.
"""

import hashlib
import json
import math
import time
from typing import Dict, List


class FederatedAggregator:
    def __init__(self, max_l2_norm: float = 1.5):
        self.max_l2_norm = max_l2_norm
        self._pending_deltas: Dict[str, List[List[float]]] = {}
        self._checkpoints: Dict[str, dict] = {}

    def submit_delta(self, adapter_id: str, delta: List[float]) -> dict:
        if not adapter_id or not delta:
            raise ValueError("adapter_id and non-empty delta are required.")
        norm = math.sqrt(sum(float(x) * float(x) for x in delta))
        if norm > self.max_l2_norm:
            raise ValueError(f"Delta L2 norm {norm:.4f} exceeds max bound {self.max_l2_norm:.4f}.")
        self._pending_deltas.setdefault(adapter_id, []).append([float(x) for x in delta])
        return {"accepted": True, "adapter_id": adapter_id, "queued_updates": len(self._pending_deltas[adapter_id])}

    def publish_checkpoint(self, adapter_id: str, version_code: int, ttl_ms: int = 7 * 24 * 3600 * 1000) -> dict:
        updates = self._pending_deltas.get(adapter_id, [])
        if not updates:
            raise ValueError(f"No pending federated updates for adapter '{adapter_id}'.")
        dim = len(updates[0])
        if any(len(u) != dim for u in updates):
            raise ValueError("Inconsistent delta dimensions.")
        averaged = [sum(u[i] for u in updates) / len(updates) for i in range(dim)]
        payload_bytes = json.dumps({"adapter_id": adapter_id, "weights": averaged}, sort_keys=True).encode("utf-8")
        checkpoint_sha256 = hashlib.sha256(payload_bytes).hexdigest()
        now_ms = int(time.time() * 1000)
        checkpoint = {
            "adapter_id": adapter_id,
            "version_code": version_code,
            "expires_at_ms": now_ms + ttl_ms,
            "contributor_count": len(updates),
            "weights": averaged,
            "checkpoint_sha256": checkpoint_sha256,
        }
        self._checkpoints[adapter_id] = checkpoint
        self._pending_deltas[adapter_id] = []
        return checkpoint

    def get_checkpoint(self, adapter_id: str) -> dict | None:
        return self._checkpoints.get(adapter_id)
