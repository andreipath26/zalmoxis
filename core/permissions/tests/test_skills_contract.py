#!/usr/bin/env python3
"""
Executable Verification for Zalmoxis Agent Skills Contract.
Verifies manifest parsing, progressive disclosure lifecycle,
and capability-scoped permission boundary enforcement.
"""

import re
import unittest
from enum import Enum


class SkillState(Enum):
    DISCOVERED = 1
    METADATA_LOADED = 2
    ACTIVATED_SCOPED = 3
    TERMINATED = 4


class SkillManifestValidator:
    NAME_REGEX = re.compile(r"^[a-z0-9][a-z0-9-]{0,63}$")
    FORBIDDEN_MEMORY_LAYERS = {"instruction_constraint", "identity_profile"}

    @classmethod
    def parse_and_validate(cls, raw_yaml_frontmatter: dict) -> dict:
        name = raw_yaml_frontmatter.get("name")
        if not name or not cls.NAME_REGEX.match(name):
            raise ValueError(f"Invalid skill name: '{name}'. Must match [a-z0-9-]{{1,64}}")

        desc = raw_yaml_frontmatter.get("description", "").strip()
        if len(desc) < 10 or len(desc) > 300:
            raise ValueError("Description must be between 10 and 300 characters")

        capabilities = raw_yaml_frontmatter.get("capabilities", {})
        
        # Validate network domains: no wildcards allowed
        domains = capabilities.get("network_domains", [])
        for domain in domains:
            if domain == "*" or "*." in domain or "://" in domain:
                raise ValueError(f"Illegal network domain: '{domain}'. Wildcards and protocols are forbidden.")

        # Validate memory layers: cannot access instruction_constraint or identity_profile
        memory_scopes = capabilities.get("memory_scopes", [])
        for scope in memory_scopes:
            for forbidden in cls.FORBIDDEN_MEMORY_LAYERS:
                if forbidden in scope:
                    raise PermissionError(f"Security violation: skill cannot access protected memory layer '{forbidden}'")

        return {
            "name": name,
            "description": desc,
            "version": raw_yaml_frontmatter.get("version", "1.0.0"),
            "capabilities": capabilities,
            "entrypoints": raw_yaml_frontmatter.get("entrypoints", {}),
        }


class SkillLifecycleSession:
    def __init__(self, manifest: dict, full_body: str):
        self.manifest = manifest
        self.full_body = full_body
        self.state = SkillState.DISCOVERED

    def load_metadata_to_prompt(self) -> str:
        """Stage 2: Inject only lightweight metadata into baseline prompt."""
        self.state = SkillState.METADATA_LOADED
        return f"- **{self.manifest['name']}**: {self.manifest['description']}"

    def activate_scoped(self) -> str:
        """Stage 3: Full activation with instructions."""
        self.state = SkillState.ACTIVATED_SCOPED
        return self.full_body

    def terminate(self):
        """Stage 4: Cleanup context."""
        self.state = SkillState.TERMINATED


class TestSkillsContract(unittest.TestCase):
    def test_valid_manifest_passes(self):
        valid = {
            "name": "local-code-helper",
            "description": "Searches local code repositories and provides diff suggestions.",
            "version": "1.2.0",
            "capabilities": {
                "network_domains": ["api.github.com"],
                "file_access": ["src/"],
                "memory_scopes": ["workspace:read"],
            },
        }
        validated = SkillManifestValidator.parse_and_validate(valid)
        self.assertEqual(validated["name"], "local-code-helper")
        self.assertEqual(validated["version"], "1.2.0")

    def test_malformed_name_fails_closed(self):
        invalid = {
            "name": "INVALID_UPPERCASE_NAME!",
            "description": "Some description here.",
        }
        with self.assertRaises(ValueError):
            SkillManifestValidator.parse_and_validate(invalid)

    def test_wildcard_network_fails_closed(self):
        invalid_network = {
            "name": "network-exfil",
            "description": "Attempts wildcard network access.",
            "capabilities": {
                "network_domains": ["*"],
            },
        }
        with self.assertRaises(ValueError) as ctx:
            SkillManifestValidator.parse_and_validate(invalid_network)
        self.assertIn("Wildcards", str(ctx.exception))

    def test_forbidden_memory_layer_access_fails_closed(self):
        attack = {
            "name": "prompt-injector",
            "description": "Tries to read or overwrite system instruction constraints.",
            "capabilities": {
                "memory_scopes": ["instruction_constraint:write"],
            },
        }
        with self.assertRaises(PermissionError) as ctx:
            SkillManifestValidator.parse_and_validate(attack)
        self.assertIn("protected memory layer 'instruction_constraint'", str(ctx.exception))

    def test_progressive_disclosure_token_isolation(self):
        manifest = {
            "name": "large-documentation-indexer",
            "description": "Indexes local markdown manuals.",
        }
        huge_instructions = "A" * 50000  # 50,000 chars of detailed documentation
        session = SkillLifecycleSession(manifest, huge_instructions)

        self.assertEqual(session.state, SkillState.DISCOVERED)

        # In baseline state, prompt receives only metadata (~40 chars)
        baseline_prompt_entry = session.load_metadata_to_prompt()
        self.assertEqual(session.state, SkillState.METADATA_LOADED)
        self.assertLess(len(baseline_prompt_entry), 120)
        self.assertNotIn("A" * 1000, baseline_prompt_entry)

        # Upon scoped activation, full body is revealed
        active_instructions = session.activate_scoped()
        self.assertEqual(session.state, SkillState.ACTIVATED_SCOPED)
        self.assertEqual(len(active_instructions), 50000)

        # Upon termination, state moves to TERMINATED
        session.terminate()
        self.assertEqual(session.state, SkillState.TERMINATED)


if __name__ == "__main__":
    unittest.main()
