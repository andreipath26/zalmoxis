package com.zalmoxis.app.bridge

/**
 * Phase 4: Pre-Understanding Module, Mercury Provider Fallback,
 * Prompt Caching (0.1x / 1.25x), and User-Visible Routing Log.
 */

data class PreUnderstandingResult(
    val compressedText: String,
    val originalChars: Int,
    val compressedChars: Int,
    val redactedCount: Int,
    val estimatedTokensSaved: Int,
)

object PreUnderstandingModule {
    private val SECRET_PATTERNS = listOf(
        Regex("""\b(?:sk|pk|ghp|gho|xoxb)-[A-Za-z0-9_-]{12,}\b"""),
        Regex("""\b\d{3}-\d{2}-\d{4}\b"""),
        Regex("""(?i)(?:password|secret|token|pin)\s*[:=]\s*\S+"""),
    )

    fun compressAndRedact(rawContext: String, maxChars: Int = 1200): PreUnderstandingResult {
        var sanitized = rawContext.trim()
        var redactions = 0
        for (pattern in SECRET_PATTERNS) {
            val matches = pattern.findAll(sanitized).count()
            if (matches > 0) {
                redactions += matches
                sanitized = pattern.replace(sanitized, "[REDACTED]")
            }
        }
        val dedupedLines = sanitized.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")

        val compressed = if (dedupedLines.length > maxChars) {
            dedupedLines.take(maxChars).trimEnd() + "…"
        } else {
            dedupedLines
        }
        val charsSaved = (rawContext.length - compressed.length).coerceAtLeast(0)
        return PreUnderstandingResult(
            compressedText = compressed,
            originalChars = rawContext.length,
            compressedChars = compressed.length,
            redactedCount = redactions,
            estimatedTokensSaved = charsSaved / 4,
        )
    }
}

object PromptCachePolicy {
    /**
     * Roadmap Phase 4 pricing model:
     * - Cache hit read: 0.1x
     * - Cache write (new prefix > 50 chars): 1.25x
     * - Uncached: 1.0x
     */
    fun computeEffectiveTokens(
        baseTokens: Int,
        prefixHash: String?,
        knownPrefixHashes: MutableSet<String>,
    ): Pair<Int, Boolean> {
        if (prefixHash.isNullOrBlank()) return baseTokens to false
        return if (knownPrefixHashes.contains(prefixHash)) {
            ((baseTokens * 0.1).toInt().coerceAtLeast(1)) to true
        } else {
            knownPrefixHashes.add(prefixHash)
            ((baseTokens * 1.25).toInt()) to false
        }
    }
}

object MercuryFallbackChain {
    fun resolveWithFailover(
        preferredIds: List<String>,
        isNetworkAvailable: Boolean,
        requiresImage: Boolean,
        isSensitiveQuery: Boolean,
        endpoints: List<ProviderEndpoint>,
    ): RouteResolution {
        if (isSensitiveQuery || !isNetworkAvailable) {
            return ProviderRouter.resolveRoute(
                requestedProviderId = null,
                isNetworkAvailable = isNetworkAvailable,
                requiresImage = requiresImage,
                isSensitiveMemoryQuery = isSensitiveQuery,
                configuredEndpoints = endpoints,
            )
        }
        for (candidateId in preferredIds) {
            val ep = endpoints.firstOrNull { it.id == candidateId && it.isAvailable }
            if (ep != null && (!requiresImage || ep.supportsImages)) {
                return RouteResolution(selectedEndpoint = ep)
            }
        }
        return ProviderRouter.resolveRoute(
            requestedProviderId = null,
            isNetworkAvailable = isNetworkAvailable,
            requiresImage = requiresImage,
            isSensitiveMemoryQuery = false,
            configuredEndpoints = endpoints,
        )
    }
}

data class RoutingLogEntry(
    val timestampMs: Long,
    val route: String,
    val endpointId: String,
    val fallbackReason: String?,
    val effectiveTokens: Int,
    val cacheHit: Boolean,
    val e2eeEnabled: Boolean,
)

object BridgeRoutingLog {
    private val entries = mutableListOf<RoutingLogEntry>()

    @Synchronized
    fun record(entry: RoutingLogEntry) {
        entries.add(0, entry)
        if (entries.size > 30) {
            entries.removeAt(entries.lastIndex)
        }
    }

    @Synchronized
    fun listRecent(limit: Int = 10): List<RoutingLogEntry> = entries.take(limit)

    @Synchronized
    fun clearForTesting() {
        entries.clear()
    }
}
