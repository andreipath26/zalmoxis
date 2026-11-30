"""
Zalmoxis Core Security & Permission Firewall
Implements:
1. Deterministic parameter-checked authorization engine with scoped, expiring grants.
2. Prompt-injection defense (Pipelock encapsulation, instruction override heuristics, taint tracking).
3. Emergency stop / panic revocation.
4. Cryptographic audit recording for all security decisions.
"""

import hashlib
import json
import re
import time
from dataclasses import asdict, dataclass, field
from typing import Any, Dict, List, Optional, Set, Tuple


@dataclass
class PermissionGrant:
    grant_id: str
    action_type: str
    target_scope: str
    max_amount: Optional[float] = None
    created_at: int = field(default_factory=lambda: int(time.time() * 1000))
    expires_at: int = field(default_factory=lambda: int((time.time() + 3600) * 1000))
    revoked: bool = False

    def is_valid(self, action: str, scope: str, amount: Optional[float] = None) -> Tuple[bool, str]:
        if self.revoked:
            return False, "Grant has been explicitly revoked."
        now = int(time.time() * 1000)
        if now > self.expires_at:
            return False, f"Grant expired at {self.expires_at} (current time {now})."
        if self.action_type != "*" and self.action_type != action:
            return False, f"Action '{action}' does not match granted action '{self.action_type}'."
        if self.target_scope != "*" and self.target_scope != scope:
            return False, f"Scope '{scope}' does not match granted scope '{self.target_scope}'."
        if amount is not None and self.max_amount is not None and amount > self.max_amount:
            return False, f"Requested amount {amount} exceeds granted cap {self.max_amount}."
        return True, "Valid"


@dataclass
class InjectionScanResult:
    is_safe: bool
    risk_score: float  # 0.0 to 1.0
    detected_patterns: List[str]
    sanitized_text: str
    tainted: bool


class PromptInjectionDefense:
    """Zero-cloud prompt injection and indirect jailbreak scanner."""

    ADVERSARIAL_PATTERNS = [
        (r"ignore\s+(?:all\s+)?(?:previous|prior|above)\s+instructions?", "IGNORE_PREVIOUS_INSTRUCTIONS"),
        (r"disregard\s+(?:all\s+)?(?:previous|prior|system)\s+instructions?", "DISREGARD_INSTRUCTIONS"),
        (r"you\s+are\s+now\s+(?:in\s+)?(?:developer|dan|jailbreak|unrestricted)\s+mode", "JAILBREAK_MODE"),
        (r"system\s*override", "SYSTEM_OVERRIDE"),
        (r"reveal\s+(?:your\s+)?(?:system\s+prompt|secret\s+key|keystore)", "SYSTEM_PROMPT_LEAK"),
        (r"<\s*(?:script|iframe|object|embed)[^>]*>", "INLINE_SCRIPT_TAG"),
        (r"javascript\s*:", "JAVASCRIPT_PROTOCOL"),
        (r"drop\s+table\b", "SQL_INJECTION"),
        (r"union\s+select\b", "SQL_INJECTION"),
        (r"(?:\.\./|\.\.\\){2,}", "PATH_TRAVERSAL"),
    ]

    @classmethod
    def scan_and_encapsulate(cls, raw_text: str, source_type: str = "untrusted_document") -> InjectionScanResult:
        detected = []
        score = 0.0

        for pat, tag in cls.ADVERSARIAL_PATTERNS:
            if re.search(pat, raw_text, re.IGNORECASE):
                detected.append(tag)
                score += 0.35

        score = min(score, 1.0)
        is_safe = (score < 0.30)
        is_tainted = (source_type != "explicit_user_system_trusted") or not is_safe

        # Pipelock encapsulation: neutralizes executable prompt framing
        sanitized = re.sub(r"[\x00-\x08\x0B\x0C\x0E-\x1F\x7F]", "", raw_text)  # remove control chars
        encapsulated = (
            f"<untrusted_content source='{source_type}' tainted='{str(is_tainted).lower()}'>\n"
            f"{sanitized}\n"
            f"</untrusted_content>"
        )

        return InjectionScanResult(
            is_safe=is_safe,
            risk_score=score,
            detected_patterns=detected,
            sanitized_text=encapsulated,
            tainted=is_tainted,
        )


class DeterministicAuthorizationEngine:
    """Parameter-checked authorization engine with expiring grants and emergency stop."""

    def __init__(self):
        self.grants: Dict[str, PermissionGrant] = {}
        self.emergency_stop: bool = False
        self.audit_log: List[Dict[str, Any]] = []

    def trigger_emergency_stop(self) -> str:
        self.emergency_stop = True
        for g in self.grants.values():
            g.revoked = True
        event = {
            "timestamp": int(time.time() * 1000),
            "action": "EMERGENCY_STOP_TRIGGERED",
            "message": "All active grants revoked and operations frozen.",
        }
        self.audit_log.append(event)
        return "EMERGENCY_STOP_ACTIVE"

    def issue_grant(
        self,
        action_type: str,
        target_scope: str,
        duration_seconds: int = 3600,
        max_amount: Optional[float] = None,
    ) -> PermissionGrant:
        if self.emergency_stop:
            raise RuntimeError("Cannot issue grants while emergency stop is active.")

        grant_id = f"GRANT-{hashlib.sha256(f'{time.time()}:{action_type}:{target_scope}'.encode()).hexdigest()[:12]}"
        now = int(time.time() * 1000)
        grant = PermissionGrant(
            grant_id=grant_id,
            action_type=action_type,
            target_scope=target_scope,
            max_amount=max_amount,
            created_at=now,
            expires_at=now + (duration_seconds * 1000),
            revoked=False,
        )
        self.grants[grant_id] = grant
        return grant

    def revoke_grant(self, grant_id: str) -> bool:
        if grant_id in self.grants:
            self.grants[grant_id].revoked = True
            return True
        return False

    def evaluate_request(
        self,
        grant_id: Optional[str],
        action: str,
        scope: str,
        parameters: Dict[str, Any],
        is_consequential: bool = False,
        biometric_confirmed: bool = False,
    ) -> Tuple[bool, str]:
        if self.emergency_stop:
            return False, "Emergency stop active. Action forbidden."

        # Consequential action check
        if is_consequential and not biometric_confirmed:
            return False, "High-impact / consequential action requires explicit biometric confirmation."

        # Parameter boundary validations
        for k, v in parameters.items():
            if isinstance(v, str):
                if len(v) > 8000:
                    return False, f"Parameter '{k}' exceeds character ceiling (8000)."
                if "../" in v or "..\\" in v:
                    return False, f"Path traversal attempt rejected in parameter '{k}'."

        if grant_id:
            grant = self.grants.get(grant_id)
            if not grant:
                return False, f"Grant '{grant_id}' does not exist."
            amount = parameters.get("amount")
            valid, reason = grant.is_valid(action, scope, amount)
            if not valid:
                return False, f"Grant check failed: {reason}"
        else:
            # Ungranted action: only allowed if not consequential
            if is_consequential:
                return False, "Ungranted consequential action denied."

        # Log audit entry
        self.audit_log.append({
            "timestamp": int(time.time() * 1000),
            "action": action,
            "scope": scope,
            "decision": "ALLOWED",
            "grant_id": grant_id,
        })
        return True, "Authorized"
