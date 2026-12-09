package com.zalmoxis.app

import android.content.Context
import android.content.Intent
import android.net.Uri

/** User-operated browser handoff. No browser cookies, credentials, DOM, or history are imported. */
internal object ReachBrowserHandoff {
    fun open(c: Context,url: String) {
        ReachPolicy.requirePublic(c)
        require(GeneralWebResearch.validUrl(url))
        val intent=Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        c.startActivity(intent)
    }
    fun reviewedText(url: String,title: String,text: String): ResearchResult {
        require(GeneralWebResearch.validUrl(url))
        val body=text.trim()
        require(body.isNotBlank() && body.length<=16000)
        return ResearchResult("user-browser-excerpt",url,url,title.take(140).ifBlank { "User-provided browser excerpt" },
            body,System.currentTimeMillis(),ReachPersistence.hash(body),body.toByteArray().size,false)
    }
}
