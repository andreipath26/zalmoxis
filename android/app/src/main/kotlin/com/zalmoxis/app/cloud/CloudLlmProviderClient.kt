package com.zalmoxis.app.cloud

import android.content.Context
import com.zalmoxis.app.expansion.ProviderBudget
import com.zalmoxis.app.expansion.ProviderCostCircuitBreaker
import com.zalmoxis.app.security.EgressGuardPolicy
import com.zalmoxis.app.security.LocalSecretsVault
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URI

enum class CloudProviderKind(
    val displayName: String,
    val endpointUrl: String,
    val defaultModel: String,
    val secretKeyName: String,
) {
    OPENAI(
        displayName = "OpenAI",
        endpointUrl = "https://api.openai.com/v1/chat/completions",
        defaultModel = "gpt-4o-mini",
        secretKeyName = "cloud_api_key_openai",
    ),
    ANTHROPIC(
        displayName = "Anthropic",
        endpointUrl = "https://api.anthropic.com/v1/messages",
        defaultModel = "claude-3-5-haiku-latest",
        secretKeyName = "cloud_api_key_anthropic",
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        endpointUrl = "https://openrouter.ai/api/v1/chat/completions",
        defaultModel = "openai/gpt-4o-mini",
        secretKeyName = "cloud_api_key_openrouter",
    ),
}

data class CloudProviderSettings(
    val enabled: Boolean = false,
    val provider: CloudProviderKind = CloudProviderKind.OPENAI,
    val modelName: String = CloudProviderKind.OPENAI.defaultModel,
    val dailyCapUsd: Double = 2.0,
    val spentTodayUsd: Double = 0.0,
)

data class CloudCompletionResult(
    val provider: CloudProviderKind,
    val modelName: String,
    val text: String,
)

object CloudProviderSettingsStore {
    private const val PREFS = "zalmoxis_cloud_providers"

    fun load(context: Context): CloudProviderSettings {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val kindName = prefs.getString("provider", CloudProviderKind.OPENAI.name) ?: CloudProviderKind.OPENAI.name
        val kind = CloudProviderKind.values().firstOrNull { it.name == kindName } ?: CloudProviderKind.OPENAI
        val model = prefs.getString("model_name", kind.defaultModel) ?: kind.defaultModel
        return CloudProviderSettings(
            enabled = prefs.getBoolean("enabled", false),
            provider = kind,
            modelName = model,
            dailyCapUsd = prefs.getFloat("daily_cap_usd", 2.0f).toDouble(),
            spentTodayUsd = prefs.getFloat("spent_today_usd", 0.0f).toDouble(),
        )
    }

    fun save(context: Context, settings: CloudProviderSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", settings.enabled)
            .putString("provider", settings.provider.name)
            .putString("model_name", settings.modelName)
            .putFloat("daily_cap_usd", settings.dailyCapUsd.toFloat())
            .putFloat("spent_today_usd", settings.spentTodayUsd.toFloat())
            .apply()
    }
}

/**
 * Opt-in BYOK cloud LLM client for OpenAI, Anthropic, and OpenRouter.
 * Guarded by LocalSecretsVault (AES-256-GCM), EgressGuardPolicy, and ProviderCostCircuitBreaker.
 */
object CloudLlmProviderClient {

    internal fun buildRequestBody(
        provider: CloudProviderKind,
        modelName: String,
        systemPrompt: String,
        userPrompt: String,
        maxTokens: Int = 1024,
    ): String = when (provider) {
        CloudProviderKind.ANTHROPIC -> buildJsonObject {
            put("model", modelName)
            put("max_tokens", maxTokens)
            if (systemPrompt.isNotBlank()) put("system", systemPrompt)
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()

        CloudProviderKind.OPENAI, CloudProviderKind.OPENROUTER -> buildJsonObject {
            put("model", modelName)
            put("max_tokens", maxTokens)
            put("messages", buildJsonArray {
                if (systemPrompt.isNotBlank()) {
                    add(buildJsonObject {
                        put("role", "system")
                        put("content", systemPrompt)
                    })
                }
                add(buildJsonObject {
                    put("role", "user")
                    put("content", userPrompt)
                })
            })
        }.toString()
    }

    internal fun parseResponseText(provider: CloudProviderKind, responseJson: String): String {
        val root = Json.parseToJsonElement(responseJson).jsonObject
        return when (provider) {
            CloudProviderKind.ANTHROPIC -> {
                val content = root["content"] as? JsonArray ?: error("Anthropic response missing content")
                content.mapNotNull { (it as? JsonObject)?.get("text")?.jsonPrimitive?.contentOrNull }
                    .joinToString("\n")
                    .trim()
            }
            CloudProviderKind.OPENAI, CloudProviderKind.OPENROUTER -> {
                val choices = root["choices"] as? JsonArray ?: error("OpenAI/OpenRouter response missing choices")
                val first = choices.firstOrNull()?.jsonObject ?: error("No completion choices returned")
                first["message"]?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull?.trim()
                    ?: error("Completion message missing content")
            }
        }
    }

    suspend fun complete(
        context: Context,
        settings: CloudProviderSettings,
        systemPrompt: String,
        userPrompt: String,
        estimatedCostUsd: Double = 0.01,
    ): CloudCompletionResult = withContext(Dispatchers.IO) {
        require(settings.enabled) { "Cloud provider routing is disabled (Local-Only active)." }
        val budget = ProviderBudget(settings.provider.name, settings.dailyCapUsd, settings.spentTodayUsd)
        require(ProviderCostCircuitBreaker.canSpend(budget, estimatedCostUsd)) {
            "Daily cloud spend cap (\$${settings.dailyCapUsd}) reached for ${settings.provider.displayName}."
        }
        val (validUrl, urlReason) = EgressGuardPolicy.validateOutboundUrl(settings.provider.endpointUrl)
        require(validUrl) { urlReason }

        val apiKey = LocalSecretsVault(context).getSecret(settings.provider.secretKeyName, callerIsModel = false)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: error("No API key saved for ${settings.provider.displayName}. Add one in Workspace → Dashboard.")

        val body = buildRequestBody(settings.provider, settings.modelName, systemPrompt, userPrompt)
        val conn = (URI(settings.provider.endpointUrl).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 45_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            when (settings.provider) {
                CloudProviderKind.ANTHROPIC -> {
                    setRequestProperty("x-api-key", apiKey)
                    setRequestProperty("anthropic-version", "2023-06-01")
                }
                CloudProviderKind.OPENAI, CloudProviderKind.OPENROUTER -> {
                    setRequestProperty("Authorization", "Bearer $apiKey")
                }
            }
        }
        val responseBody = try {
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            require(code in 200..299) {
                "${settings.provider.displayName} returned HTTP $code: ${text.take(240)}"
            }
            text
        } finally {
            conn.disconnect()
        }

        val answer = parseResponseText(settings.provider, responseBody)
        CloudProviderSettingsStore.save(
            context,
            settings.copy(spentTodayUsd = settings.spentTodayUsd + estimatedCostUsd),
        )
        CloudCompletionResult(settings.provider, settings.modelName, answer)
    }
}
