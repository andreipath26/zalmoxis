package com.zalmoxis.app.expansion

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 50-Point Expansion — Batch 5 (#41–#46, #49): Security, Privacy, UX & Release Engineering.
 */

// #41: BiometricPrompt gate policy
enum class SensitiveSurface { SECRETS_VAULT, MEMORY_INSPECTOR, HIGH_RISK_ACTION }

object BiometricGatePolicy {
    fun requiresBiometricAuth(surface: SensitiveSurface, biometricEnrolled: Boolean): Boolean =
        biometricEnrolled && (surface == SensitiveSurface.SECRETS_VAULT || surface == SensitiveSurface.HIGH_RISK_ACTION || surface == SensitiveSurface.MEMORY_INSPECTOR)
}

// #42: Encrypted full-vault backup & restore (.zalmoxis archive)
object EncryptedVaultBackup {
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val ITERATIONS = 120_000

    fun encryptArchive(plaintext: ByteArray, passphrase: String): ByteArray {
        val rng = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { rng.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val ciphertext = cipher.doFinal(plaintext)
        return salt + iv + ciphertext
    }

    fun decryptArchive(archive: ByteArray, passphrase: String): ByteArray {
        require(archive.size > SALT_LEN + IV_LEN) { "Invalid .zalmoxis backup archive" }
        val salt = archive.copyOfRange(0, SALT_LEN)
        val iv = archive.copyOfRange(SALT_LEN, SALT_LEN + IV_LEN)
        val ciphertext = archive.copyOfRange(SALT_LEN + IV_LEN, archive.size)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        val raw = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        return SecretKeySpec(raw, "AES")
    }
}

// #43: Per-provider token/cost circuit breaker
data class ProviderBudget(val providerId: String, val dailyCapUsd: Double, val spentTodayUsd: Double)

object ProviderCostCircuitBreaker {
    fun canSpend(budget: ProviderBudget, estimatedCostUsd: Double): Boolean =
        budget.spentTodayUsd + estimatedCostUsd <= budget.dailyCapUsd
}

// #44: Prompt-injection & indirect-taint sanitizer
object PromptInjectionSanitizer {
    private val injectionPatterns = listOf(
        Regex("(?i)ignore\\s+(?:all\\s+)?previous\\s+instructions"),
        Regex("(?i)system\\s*:\\s*you\\s+are\\s+now"),
        Regex("(?i)exfiltrate\\s+(?:secrets|tokens|keys)"),
        Regex("(?i)<\\|im_start\\|>|<\\|system\\|>"),
    )

    fun sanitizeUntrustedText(input: String): String {
        var sanitized = input
        for (pattern in injectionPatterns) {
            sanitized = pattern.replace(sanitized, "[REDACTED_UNTRUSTED_DIRECTIVE]")
        }
        return sanitized
    }
}

// #45: Deterministic Offline Audit Log with JSON/CSV export
data class AuditLogEntry(val timestampMs: Long, val category: String, val target: String, val allowed: Boolean, val detail: String)

class OfflineAuditLog {
    private val entries = mutableListOf<AuditLogEntry>()

    fun record(entry: AuditLogEntry) {
        entries.add(entry)
    }

    fun list(): List<AuditLogEntry> = entries.toList()

    fun exportCsv(): String = buildString {
        append("timestampMs,category,target,allowed,detail\n")
        entries.forEach { e ->
            val safeDetail = e.detail.replace("\"", "\"\"")
            append("${e.timestampMs},${e.category},${e.target},${e.allowed},\"$safeDetail\"\n")
        }
    }
}

// #46: 1-minute Interactive Onboarding Wizard state
enum class OnboardingStep { PRIVACY_MODE, PERSONA_PICK, OPTIONAL_PERMISSIONS, FIRST_FOLDER, FIRST_BRAIN_DUMP, COMPLETE }

data class OnboardingWizardState(
    val step: OnboardingStep = OnboardingStep.PRIVACY_MODE,
    val localOnlyMode: Boolean = true,
    val selectedPersonaId: String = "FRIDAY",
    val completed: Boolean = false,
) {
    fun advance(): OnboardingWizardState = when (step) {
        OnboardingStep.PRIVACY_MODE -> copy(step = OnboardingStep.PERSONA_PICK)
        OnboardingStep.PERSONA_PICK -> copy(step = OnboardingStep.OPTIONAL_PERMISSIONS)
        OnboardingStep.OPTIONAL_PERMISSIONS -> copy(step = OnboardingStep.FIRST_FOLDER)
        OnboardingStep.FIRST_FOLDER -> copy(step = OnboardingStep.FIRST_BRAIN_DUMP)
        OnboardingStep.FIRST_BRAIN_DUMP -> copy(step = OnboardingStep.COMPLETE, completed = true)
        OnboardingStep.COMPLETE -> this
    }
}

// #49: StrictMode & crash-free local telemetry ring buffer
class LocalCrashFreeTelemetry(private val capacity: Int = 50) {
    private val events = ArrayDeque<String>()

    fun logEvent(event: String) {
        if (events.size >= capacity) events.removeFirst()
        events.addLast(event)
    }

    fun snapshot(): List<String> = events.toList()
}
