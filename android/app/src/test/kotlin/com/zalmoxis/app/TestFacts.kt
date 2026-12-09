package com.zalmoxis.app

internal fun testFact(id: String, text: String, ts: Long) =
    MemoryFact(id, "local-owner", "personal", text, "user_confirmed", "test", ts, ts, 1)
