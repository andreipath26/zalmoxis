package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Test

class ToolResponseFinalizerTest {
    @Test
    fun removesControlTagsAndWhitespace() {
        assertEquals(
            "Done",
            ToolResponseFinalizer.answer("\n<call>Done</call>\n", "<call>", "</call>"),
        )
    }

    @Test
    fun suppliesSafeFallbackForEmptyFinalAnswer() {
        assertEquals(
            "The model returned no final answer after completing the tool turn.",
            ToolResponseFinalizer.requireAnswer(" <call></call> ", "<call>", "</call>"),
        )
    }
}
