package com.zalmoxis.app

import com.zalmoxis.app.security.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64

class FinalLedgerCompletionTest {

    @Test
    fun tufUpdateVerifierChecksRollbackExpiryAndSignature() {
        val kpg = KeyPairGenerator.getInstance("Ed25519")
        val kp = kpg.generateKeyPair()
        val pubB64 = Base64.getEncoder().encodeToString(kp.public.encoded)

        val payload = "200:5000:abcsha"
        val sig = Signature.getInstance("Ed25519").apply {
            initSign(kp.private)
            update(payload.toByteArray(Charsets.UTF_8))
        }.sign()
        val sigB64 = Base64.getEncoder().encodeToString(sig)

        val valid = TufUpdateManifest(200, 5000L, "abcsha", sigB64)
        assertTrue(TufUpdateMetadataVerifier.verify(valid, 100, 1000L, pubB64).first)
        assertFalse(TufUpdateMetadataVerifier.verify(valid, 200, 1000L, pubB64).first) // rollback blocked
        assertFalse(TufUpdateMetadataVerifier.verify(valid, 100, 6000L, pubB64).first) // expired
    }

    @Test
    fun capabilityStateMachineAndMcpL4Tunnel() {
        assertEquals(
            RuntimeCapabilityState.EMERGENCY_STOPPED,
            CapabilityStateMachine.resolve(true, false, true, true, false),
        )
        assertEquals(
            RuntimeCapabilityState.HYBRID_BRIDGED,
            CapabilityStateMachine.resolve(false, false, true, true, false),
        )
        assertTrue(McpL4TunnelPolicy.validate(McpL4TunnelEndpoint("tailscale", "100.64.0.1", 8443, "a".repeat(64))).first)
        assertFalse(McpL4TunnelPolicy.validate(McpL4TunnelEndpoint("http", "example.com", 80, "short")).first)
    }
}
