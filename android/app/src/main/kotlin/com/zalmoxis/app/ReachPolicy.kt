package com.zalmoxis.app

import android.content.Context

/** Explicit per-device choices. Never grants model-generated requests authority. */
internal object ReachPolicy {
    private fun prefs(c: Context) = c.getSharedPreferences("reach_policy_v1",Context.MODE_PRIVATE)
    fun publicEnabled(c: Context) = prefs(c).getBoolean("public",true)
    fun automaticEnabled(c: Context) = prefs(c).getBoolean("automatic",false)
    fun backgroundEnabled(c: Context) = prefs(c).getBoolean("background",false)
    fun multilingualEnabled(c: Context) = prefs(c).getBoolean("multilingual",false)
    fun setPublic(c: Context, enabled: Boolean) { prefs(c).edit().putBoolean("public",enabled).apply() }
    fun setAutomatic(c: Context, enabled: Boolean) { prefs(c).edit().putBoolean("automatic",enabled).apply() }
    fun setBackground(c: Context, enabled: Boolean) { prefs(c).edit().putBoolean("background",enabled).apply() }
    fun setMultilingual(c: Context, enabled: Boolean) { prefs(c).edit().putBoolean("multilingual",enabled).apply() }
    fun requirePublic(c: Context) { check(publicEnabled(c)) { "Public research is disabled in Research settings." } }
    fun topic(c: Context, text: String): String? =
        researchTopicFromChat(text) ?: if (automaticEnabled(c)) ReachChannels.currentQuestion(text) else null
}
