package com.zalmoxis.app

/** Ensures a tool-loop turn emits one user-facing answer and never leaks control tags. */
internal object ToolResponseFinalizer {
    fun answer(raw: String, callOpen: String, callClose: String): String {
        return raw.replace(callOpen, "").replace(callClose, "").trim()
    }

    fun requireAnswer(raw: String, callOpen: String, callClose: String): String {
        return answer(raw, callOpen, callClose).ifBlank {
            "The model returned no final answer after completing the tool turn."
        }
    }
}
