package com.zalmoxis.app.execution

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.regex.Pattern

/**
 * Tier 1: Instant Skills (D.U.M.-E)
 * Sub-100ms deterministic handlers that bypass the LLM entirely.
 * Zero token cost, zero hallucination, verifiable execution.
 */
data class InstantSkillResult(
    val matched: Boolean,
    val skillName: String,
    val resultText: String,
    val executionTimeMs: Long,
)

object InstantSkills {

    fun tryExecute(prompt: String): InstantSkillResult? {
        val start = System.currentTimeMillis()
        val trimmed = prompt.trim()

        // 1. Current Date & Time skill
        val timeResult = handleDateTime(trimmed)
        if (timeResult != null) {
            return InstantSkillResult(true, "date_time", timeResult, System.currentTimeMillis() - start)
        }

        // 2. Arithmetic and math calculation
        val mathResult = handleMath(trimmed)
        if (mathResult != null) {
            return InstantSkillResult(true, "math_calculator", mathResult, System.currentTimeMillis() - start)
        }

        // 3. Unit conversions
        val unitResult = handleUnitConversion(trimmed)
        if (unitResult != null) {
            return InstantSkillResult(true, "unit_converter", unitResult, System.currentTimeMillis() - start)
        }

        return null
    }

    private fun handleDateTime(input: String): String? {
        val lower = input.lowercase()
        val now = Date()

        if (lower in listOf("what time is it", "what time is it?", "current time", "time now")) {
            val sdf = SimpleDateFormat("HH:mm:ss (z)", Locale.getDefault())
            return "Current time: ${sdf.format(now)}"
        }

        if (lower in listOf("what is today's date", "what is today's date?", "what is the date", "what is the date?", "today's date", "current date")) {
            val sdf = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
            return "Today is ${sdf.format(now)}"
        }

        if (lower.startsWith("day of week for ") || lower.startsWith("what day was ") || lower.startsWith("what day is ")) {
            val dateStr = lower.substringAfter("for ").substringAfter("was ").substringAfter("is ").replace("?", "").trim()
            val formats = listOf("yyyy-MM-dd", "MM/dd/yyyy", "dd/MM/yyyy")
            for (fmt in formats) {
                try {
                    val parsed = SimpleDateFormat(fmt, Locale.getDefault()).parse(dateStr)
                    if (parsed != null) {
                        val outFmt = SimpleDateFormat("EEEE", Locale.getDefault())
                        return "$dateStr is a ${outFmt.format(parsed)}."
                    }
                } catch (_: Exception) {}
            }
        }

        return null
    }

    private fun handleMath(input: String): String? {
        val lower = input.lowercase()

        // Tip calculation: e.g. "calculate 15% tip on $85" or "15% tip on 85"
        val tipMatcher = Pattern.compile("(?:calculate\\s+)?([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*tip\\s+on\\s+[$€£]?([0-9]+(?:\\.[0-9]+)?)").matcher(lower)
        if (tipMatcher.find()) {
            val pct = tipMatcher.group(1)?.toDoubleOrNull() ?: return null
            val base = tipMatcher.group(2)?.toDoubleOrNull() ?: return null
            val tip = base * (pct / 100.0)
            val total = base + tip
            return "%.1f%% tip on $%.2f is $%.2f (Total: $%.2f)".format(pct, base, tip, total)
        }

        // Percentage of: e.g. "what is 20% of 150"
        val pctMatcher = Pattern.compile("(?:what\\s+is\\s+)?([0-9]+(?:\\.[0-9]+)?)\\s*%\\s*of\\s+([0-9]+(?:\\.[0-9]+)?)").matcher(lower)
        if (pctMatcher.find()) {
            val pct = pctMatcher.group(1)?.toDoubleOrNull() ?: return null
            val base = pctMatcher.group(2)?.toDoubleOrNull() ?: return null
            val res = base * (pct / 100.0)
            return "%.1f%% of %.2f is %.2f".format(pct, base, res)
        }

        // Simple binary arithmetic: e.g. "what is 45 * 12", "calculate 1024 / 8", "125 + 375"
        val cleanMath = lower.removePrefix("what is").removePrefix("calculate").replace("?", "").trim()
        val mathMatcher = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*([+\\-*/^])\\s*([0-9]+(?:\\.[0-9]+)?)$").matcher(cleanMath)
        if (mathMatcher.find()) {
            val a = mathMatcher.group(1)?.toDoubleOrNull() ?: return null
            val op = mathMatcher.group(2) ?: return null
            val b = mathMatcher.group(3)?.toDoubleOrNull() ?: return null

            val result = when (op) {
                "+" -> a + b
                "-" -> a - b
                "*" -> a * b
                "/" -> if (b == 0.0) return "Error: Division by zero is undefined." else a / b
                "^" -> Math.pow(a, b)
                else -> return null
            }
            return if (result % 1.0 == 0.0) {
                "$a $op $b = ${result.toLong()}"
            } else {
                "$a $op $b = %.4f".format(result)
            }
        }

        return null
    }

    private fun handleUnitConversion(input: String): String? {
        val lower = input.lowercase().replace("what is", "").replace("convert", "").replace("?", "").trim()

        // Distance / Length
        val kmToMiles = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*(?:km|kilometers?)\\s+(?:to|in)\\s+miles?$").matcher(lower)
        if (kmToMiles.find()) {
            val v = kmToMiles.group(1)?.toDoubleOrNull() ?: return null
            return "%.2f km = %.2f miles".format(v, v * 0.621371)
        }
        val milesToKm = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*miles?\\s+(?:to|in)\\s+(?:km|kilometers?)$").matcher(lower)
        if (milesToKm.find()) {
            val v = milesToKm.group(1)?.toDoubleOrNull() ?: return null
            return "%.2f miles = %.2f km".format(v, v * 1.60934)
        }

        // Temperature
        val cToF = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*(?:c|celsius)\\s+(?:to|in)\\s+(?:f|fahrenheit)$").matcher(lower)
        if (cToF.find()) {
            val v = cToF.group(1)?.toDoubleOrNull() ?: return null
            return "%.1f°C = %.1f°F".format(v, (v * 9.0 / 5.0) + 32.0)
        }
        val fToC = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*(?:f|fahrenheit)\\s+(?:to|in)\\s+(?:c|celsius)$").matcher(lower)
        if (fToC.find()) {
            val v = fToC.group(1)?.toDoubleOrNull() ?: return null
            return "%.1f°F = %.1f°C".format(v, (v - 32.0) * 5.0 / 9.0)
        }

        // Weight
        val kgToLbs = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*(?:kg|kilograms?)\\s+(?:to|in)\\s+(?:lbs|pounds?)$").matcher(lower)
        if (kgToLbs.find()) {
            val v = kgToLbs.group(1)?.toDoubleOrNull() ?: return null
            return "%.2f kg = %.2f lbs".format(v, v * 2.20462)
        }
        val lbsToKg = Pattern.compile("^([0-9]+(?:\\.[0-9]+)?)\\s*(?:lbs|pounds?)\\s+(?:to|in)\\s+(?:kg|kilograms?)$").matcher(lower)
        if (lbsToKg.find()) {
            val v = lbsToKg.group(1)?.toDoubleOrNull() ?: return null
            return "%.2f lbs = %.2f kg".format(v, v * 0.453592)
        }

        return null
    }
}
