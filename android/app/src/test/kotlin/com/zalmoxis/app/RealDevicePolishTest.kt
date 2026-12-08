package com.zalmoxis.app

import com.zalmoxis.app.cloud.CloudProviderKind
import com.zalmoxis.app.cloud.CloudProviderSettings
import com.zalmoxis.app.expansion.EncryptedVaultBackup
import com.zalmoxis.app.expansion.TodayWidgetSnapshotProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealDevicePolishTest {

    @Test
    fun encryptedBackupAndCloudSettingsWork() {
        val raw = "ZALMOXIS_VAULT_EXPORT".toByteArray(Charsets.UTF_8)
        val enc = EncryptedVaultBackup.encryptArchive(raw, "strong-passphrase-123")
        val dec = EncryptedVaultBackup.decryptArchive(enc, "strong-passphrase-123")
        assertEquals("ZALMOXIS_VAULT_EXPORT", dec.toString(Charsets.UTF_8))

        val custom = CloudProviderSettings(
            enabled = true,
            provider = CloudProviderKind.CUSTOM_OPENAI,
            modelName = "llama3.2",
            customEndpointUrl = "https://my-nas.ts.net/v1/chat/completions",
            dailyCapUsd = 5.0,
        )
        assertEquals("https://my-nas.ts.net/v1/chat/completions", custom.resolvedEndpointUrl())
    }

    @Test
    fun widgetSnapshotBuildsTopThree() {
        val snap = TodayWidgetSnapshotProvider.buildSnapshot(emptyList(), "Deep Work", 1000L)
        assertTrue(snap.topTitles.isEmpty())
        assertEquals("Focus: Deep Work", snap.focusBanner)
    }
}
