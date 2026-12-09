package com.zalmoxis.app

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
    fun deleteAllConversationsRemovesActiveArchivedRowsAndCascadesMessages() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("zalmoxis_conversations.db")
        val store = ConversationStore(context)
        try {
            val active = store.createConversation("Active")
            store.appendMessage(active.id, "user", "Active private text")
            val archived = store.createConversation("Archived")
            store.appendMessage(archived.id, "assistant", "Archived private text")
            store.setArchived(archived.id, true)

            assertEquals(2, store.listConversations(includeArchived = true).size)
            assertEquals(2, store.deleteAllConversations())
            assertTrue(store.listConversations(includeArchived = true).isEmpty())
            assertTrue(store.getMessages(active.id).isEmpty())
            assertTrue(store.getMessages(archived.id).isEmpty())
            assertEquals(0, store.deleteAllConversations())
        } finally {
            store.close()
            context.deleteDatabase("zalmoxis_conversations.db")
        }
    }

    @Test
    fun archivePinSearchEditAndExportAreDurableStoreOperations() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("zalmoxis_conversations.db")
        val store = ConversationStore(context)
        try {
            val conversation = store.createConversation()
            val first = store.appendMessage(conversation.id, "user", "Plan Project Cobalt. Include milestones.")
            assertEquals("Plan Project Cobalt", store.listConversations().single().title)
            store.appendMessage(conversation.id, "assistant", "I found three useful steps.")

            assertEquals(conversation.id, store.searchConversations("cobalt").single().id)
            val export = store.exportConversation(conversation.id)
            assertNotNull(export)
            assertEquals(2, export?.messages?.size)

            assertTrue(store.updateMessage(first.id, "Plan Project Juniper"))
            assertTrue(store.searchConversations("cobalt").isEmpty())
            assertEquals(conversation.id, store.searchConversations("juniper").single().id)
            assertTrue(store.renameConversation(conversation.id, "Juniper plan"))
            assertEquals("Juniper plan", store.listConversations().single().title)

            assertTrue(store.setPinned(conversation.id, true))
            assertTrue(store.setArchived(conversation.id, true))
            assertTrue(store.listConversations().isEmpty())
            val archived = store.listConversations(includeArchived = true).single()
            assertTrue(archived.archived)
            assertTrue(archived.pinned)
            val snapshot = store.exportAllConversations()
            assertEquals(1, snapshot.size)
            assertEquals(2, snapshot.single().messages.size)
            assertTrue(store.deleteConversation(conversation.id))
            assertTrue(store.listConversations(includeArchived = true).isEmpty())
        } finally {
            store.close()
            context.deleteDatabase("zalmoxis_conversations.db")
        }
    }
}
