package com.zalmoxis.app

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationStoreInstrumentedTest {
    @Test
    fun conversationAndMessagesSurviveStoreRecreationAndRemainEncryptedAtRest() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("zalmoxis_conversations.db")
        val store = ConversationStore(context)
        val conversation = store.createConversation("Private conversation")
        store.appendMessage(conversation.id, "user", "A sensitive question")
        store.appendMessage(conversation.id, "assistant", "A private answer")

        store.close()
        val reopened = ConversationStore(context)
        val restored = reopened.listConversations().single()
        val restoredMessages = reopened.getMessages(restored.id)
        assertEquals("Private conversation", restored.title)
        assertEquals(listOf("A sensitive question", "A private answer"), restoredMessages.map { it.content })
        assertEquals(listOf("user", "assistant"), restoredMessages.map { it.role })

        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath("zalmoxis_conversations.db").path,
            null,
            SQLiteDatabase.OPEN_READONLY,
        )
        try {
            val storedValues = buildString {
                raw.rawQuery("SELECT title_cipher FROM conversations", null).use { cursor ->
                    while (cursor.moveToNext()) append(cursor.getString(0))
                }
                raw.rawQuery("SELECT content_cipher FROM messages", null).use { cursor ->
                    while (cursor.moveToNext()) append(cursor.getString(0))
                }
            }
            assertFalse(storedValues.contains("Private conversation"))
            assertFalse(storedValues.contains("A sensitive question"))
            assertFalse(storedValues.contains("A private answer"))
        } finally {
            raw.close()
            reopened.close()
            context.deleteDatabase("zalmoxis_conversations.db")
        }
    }

    @Test
    fun archiveAndPinStateArePersistedAndArchivedItemsCanBeIncluded() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("zalmoxis_conversations.db")
        val store = ConversationStore(context)
        val conversation = store.createConversation()
        assertTrue(store.setPinned(conversation.id, true))
        assertTrue(store.setArchived(conversation.id, true))
        assertTrue(store.listConversations().isEmpty())
        val archived = store.listConversations(includeArchived = true).single()
        assertTrue(archived.archived)
        assertTrue(archived.pinned)
        assertTrue(store.deleteConversation(conversation.id))
        assertTrue(store.listConversations(includeArchived = true).isEmpty())
        store.close()
        context.deleteDatabase("zalmoxis_conversations.db")
    }
}
