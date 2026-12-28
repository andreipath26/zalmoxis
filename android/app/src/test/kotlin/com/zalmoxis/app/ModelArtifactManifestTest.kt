package com.zalmoxis.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ModelArtifactManifestTest {
    private val digest = "ab".repeat(32)

    @Test
    fun catalogEntryProducesPortableManifestWithPrimaryRoleAndPinnedIdentity() {
        val entry = ModelCatalog.find("gemma-4-e2b-it")!!

        val manifest = ModelCatalog.artifactManifest(entry)

        assertEquals(entry.id, manifest.artifactId)
        assertEquals(entry.id, manifest.catalogId)
        assertEquals(ModelArtifactManifestCodec.PRIMARY_ROLE, manifest.files.single().role)
        assertEquals(entry.fileName, manifest.files.single().path)
        assertEquals(entry.sha256, manifest.files.single().sha256)
        assertEquals(entry.revision, manifest.sourceRevision)
    }

    @Test
    fun manifestRoundTripIsDeterministicAndValidatesFileIdentity() {
        val manifest = ModelArtifactManifest(
            artifactId = "portable-test",
            format = "gguf",
            files = listOf(
                ModelArtifactFile("model.gguf", "primary", 3, digest),
                ModelArtifactFile("tokenizer.json", "tokenizer", 3, digest),
            ),
            capabilities = setOf("text", "tools"),
        )

        val encoded = ModelArtifactManifestCodec.encode(manifest)
        val decoded = ModelArtifactManifestCodec.decode(encoded)

        assertEquals(manifest, decoded)
        assertEquals(encoded.toString(Charsets.UTF_8), ModelArtifactManifestCodec.encode(decoded).toString(Charsets.UTF_8))
        assertEquals("model.gguf", ModelArtifactManifestCodec.primaryFile(decoded).path)
    }

    @Test
    fun manifestRejectsTraversalDuplicateAndMissingPrimaryEntries() {
        assertThrows(IllegalArgumentException::class.java) {
            ModelArtifactManifestCodec.validate(ModelArtifactManifest(
                artifactId = "unsafe",
                format = "gguf",
                files = listOf(ModelArtifactFile("../model.gguf", "primary", 1, digest)),
            ))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelArtifactManifestCodec.validate(ModelArtifactManifest(
                artifactId = "duplicate",
                format = "gguf",
                files = listOf(
                    ModelArtifactFile("model.gguf", "primary", 1, digest),
                    ModelArtifactFile("model.gguf", "tokenizer", 1, digest),
                ),
            ))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelArtifactManifestCodec.validate(ModelArtifactManifest(
                artifactId = "no-primary",
                format = "gguf",
                files = listOf(ModelArtifactFile("tokenizer.json", "tokenizer", 1, digest)),
            ))
        }
    }

    @Test
    fun provisioningRejectsAnInstallWithoutAValidArtifactManifest() {
        val entry = ModelCatalog.find("gemma-4-e2b-it")!!
        val model = LocalModel(
            name = entry.fileName,
            file = java.io.File("/nonexistent/${entry.fileName}"),
            sizeBytes = entry.sizeBytes,
            sha256 = entry.sha256,
            sourceDescription = "Hugging Face: ${entry.repoId} @ ${entry.revision}",
            licenseStatus = "test",
            importedAtEpochMs = 0L,
            manifestValid = false,
        )

        assertFalse(ModelProvisioningManager.isVerifiedInstall(entry, model))
        assertTrue(ModelProvisioningManager.isVerifiedInstall(entry, model.copy(manifestValid = true)))
    }

    @Test
    fun firstVerificationCreatesManifestAndReceiptForLegacyFiles() {
        val file = File.createTempFile("legacy-model", ".gguf")
        try {
            file.writeText("model")

            LocalModelCatalog.verifyFile(file)

            assertTrue(LocalModelCatalog.manifestFile(file).isFile)
            assertTrue(LocalModelCatalog.receiptFile(file).isFile)
            assertEquals(file.name, ModelArtifactManifestCodec.primaryFile(
                LocalModelCatalog.readManifest(file)!!,
            ).path)
        } finally {
            LocalModelCatalog.receiptFile(file).delete()
            LocalModelCatalog.manifestFile(file).delete()
            file.delete()
        }
    }

    @Test
    fun verificationRejectsManifestTamperingEvenWhenModelBytesAreUnchanged() {
        val file = File.createTempFile("manifest-model", ".litertlm")
        try {
            file.writeText("model")
            LocalModelCatalog.verifyFile(file)
            val manifest = LocalModelCatalog.readManifest(file)!!
            LocalModelCatalog.manifestFile(file).writeBytes(
                ModelArtifactManifestCodec.encode(manifest.copy(artifactId = "tampered")),
            )

            assertThrows(IllegalArgumentException::class.java) {
                LocalModelCatalog.verifyFile(file)
            }
        } finally {
            LocalModelCatalog.receiptFile(file).delete()
            LocalModelCatalog.manifestFile(file).delete()
            file.delete()
        }
    }
}
