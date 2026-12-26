package com.morad.housekeepermini

import com.morad.housekeepermini.engine.StorageScannerEngine
import com.morad.housekeepermini.model.StorageCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class StorageScannerEngineTest {

    @Test
    fun scanDirectory_findsApksAndKeepsOldestDuplicate() {
        val tempRoot = createTempDirectory("hkmini-test").toFile()
        try {
            val downloads = File(tempRoot, "Download").apply { mkdirs() }
            val sub = File(downloads, "Sub").apply { mkdirs() }

            val payload = ByteArray(2048) { (it % 251).toByte() }
            val olderCopy = File(downloads, "photo.jpg").apply {
                writeBytes(payload)
                setLastModified(1_700_000_000_000L)
            }
            val newerCopy = File(sub, "photo_copy.jpg").apply {
                writeBytes(payload)
                setLastModified(1_700_000_500_000L)
            }
            val apk = File(downloads, "app-installer.apk").apply {
                writeBytes(ByteArray(4096) { 1 })
            }

            val items = StorageScannerEngine.scanDirectory(tempRoot, downloads)

            val apkItems = items.filter { it.category == StorageCategory.APK }
            assertEquals(1, apkItems.size)
            assertEquals(apk.absolutePath, apkItems.first().path)
            assertEquals("Download", apkItems.first().detail)

            val dupItems = items.filter { it.category == StorageCategory.DUPLICATE }
            assertEquals(1, dupItems.size)
            assertEquals(newerCopy.absolutePath, dupItems.first().path)
            assertTrue(dupItems.first().detail.contains("Copy of ${olderCopy.name}"))
            assertTrue(dupItems.first().detail.contains("Download/Sub"))
        } finally {
            tempRoot.deleteRecursively()
        }
    }

    @Test
    fun scanDirectory_findsAiJunkAndProtectsModelWeights() {
        val tempRoot = createTempDirectory("hkmini-ai-test").toFile()
        try {
            val modelsDir = File(tempRoot, "Models").apply { mkdirs() }
            val completedModel = File(modelsDir, "qwen3-8b-q4.gguf").apply {
                writeBytes(ByteArray(30 * 1024 * 1024 / 1024) { 2 }) // small test weight with .gguf ext
            }
            val incompleteDownload = File(modelsDir, "qwen3-14b.gguf.incomplete").apply {
                writeBytes(ByteArray(4096) { 3 })
                setLastModified(1_600_000_000_000L)
            }

            val items = StorageScannerEngine.scanDirectory(tempRoot, File(tempRoot, "Download"))

            val aiItems = items.filter { it.category == StorageCategory.AI_JUNK }
            assertEquals(1, aiItems.size)
            assertEquals(incompleteDownload.absolutePath, aiItems.first().path)
            assertTrue(items.none { it.path == completedModel.absolutePath })
        } finally {
            tempRoot.deleteRecursively()
        }
    }
}
