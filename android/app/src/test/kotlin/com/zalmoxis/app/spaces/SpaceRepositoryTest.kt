package com.zalmoxis.app.spaces

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceRepositoryTest {
    @Test
    fun `durable repository round trips all space fields across instances`() {
        val directory = Files.createTempDirectory("zalmoxis-spaces").toFile()
        val file = directory.resolve("spaces.properties")
        try {
            val first = DurableSpaceRepository(file)
            val created = assertSuccess(first.create(SpaceDraft(
                title = "Launch plan",
                description = "A private project",
                instructions = "Prefer evidence before proposing work.",
                memoryScope = "project:launch",
                attachedJobIds = setOf("job:weekly-review", "job:brief"),
            ), nowMillis = 100L))
            val updated = assertSuccess(first.update(created.id, SpaceUpdate(instructions = "Use local sources first."), 200L))
            assertSuccess(first.archive(created.id, 300L))

            val reloaded = DurableSpaceRepository(file)
            val restored = assertSuccess(reloaded.get(created.id))
            assertEquals(updated.title, restored.title)
            assertEquals("Use local sources first.", restored.instructions)
            assertEquals(setOf("job:weekly-review", "job:brief"), restored.attachedJobIds)
            assertEquals("project:launch", restored.memoryScope)
            assertTrue(restored.archived)
            assertEquals(listOf(SpaceActivityType.CREATED, SpaceActivityType.UPDATED, SpaceActivityType.ARCHIVED),
                restored.activity.map { it.type })
            assertEquals(1, assertSuccess(reloaded.list(includeArchived = true)).size)
            assertTrue(assertSuccess(reloaded.list()).isEmpty())
        } finally {
            file.delete()
            directory.delete()
        }
    }

    @Test
    fun `create update archive and unarchive are durable operations`() {
        val repository = InMemorySpaceRepository()
        val created = assertSuccess(repository.create(SpaceDraft("Initial"), 1L))
        assertEquals("Initial", created.title)
        val updated = assertSuccess(repository.update(created.id, SpaceUpdate(title = "Renamed", description = "Details"), 2L))
        assertEquals("Renamed", updated.title)
        assertEquals("Details", updated.description)
        assertTrue(assertSuccess(repository.archive(created.id, 3L)).archived)
        assertTrue(assertSuccess(repository.unarchive(created.id, 4L)).archived.not())
        assertEquals(4, assertSuccess(repository.get(created.id)).activity.size)
    }

    @Test
    fun `validation rejects blank and oversized values without writing`() {
        val repository = InMemorySpaceRepository()
        val blank = repository.create(SpaceDraft("  "))
        assertInvalid(blank, "title")
        val oversized = repository.create(SpaceDraft("x".repeat(121)))
        assertInvalid(oversized, "title")
        assertTrue(assertSuccess(repository.list(includeArchived = true)).isEmpty())
    }

    @Test
    fun `missing and invalid identifiers return typed failures`() {
        val repository = DurableSpaceRepository(Files.createTempDirectory("zalmoxis-spaces").resolve("spaces.db").toFile())
        val missing = repository.get("does-not-exist")
        assertTrue(missing is SpaceResult.Failure && missing.error is SpaceError.NotFound)
        val blank = repository.get("  ")
        assertInvalid(blank, "spaceId")
    }

    private fun <T> assertSuccess(result: SpaceResult<T>): T {
        assertTrue("Expected success but got $result", result is SpaceResult.Success)
        return (result as SpaceResult.Success).value
    }

    private fun assertInvalid(result: SpaceResult<*>, field: String) {
        assertTrue(result is SpaceResult.Failure && result.error is SpaceError.InvalidInput)
        assertEquals(field, (result as SpaceResult.Failure).error.let { it as SpaceError.InvalidInput }.field)
    }
}
