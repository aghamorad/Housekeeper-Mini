package com.morad.housekeepermini

import com.morad.housekeepermini.engine.StorageScannerEngine
import com.morad.housekeepermini.model.StorageCategory
import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StorageReviewRegressionTest {
    @get:Rule val temp = TemporaryFolder()
    private fun old(file: File) = file.apply { setLastModified(1_600_000_000_000) }

    @Test fun recentUnrelatedTransferIsNotAbortedAi() {
        val root = temp.newFolder("shared")
        File(root, "lecture.mp4.part").writeBytes(ByteArray(1024 * 1024))
        assertTrue(StorageScannerEngine.scanDirectory(root).none { it.category == StorageCategory.AI_JUNK })
    }

    @Test fun oldDownloadsUsesARealDirectoryBoundary() {
        val root = temp.newFolder("shared")
        val downloads = File(root, "Download").apply { mkdir() }
        val sibling = File(root, "Download Archive").apply { mkdir() }
        old(File(sibling, "thesis.pdf").apply { writeText("my writing") })
        assertTrue(StorageScannerEngine.scanDirectory(root, downloads).none { it.category == StorageCategory.OLD_DOWNLOAD })
    }

    @Test fun oneFileHasOneReviewRowAndOneSize() {
        val root = temp.newFolder("shared")
        val a = old(File(root, "original.apk").apply { writeBytes(ByteArray(2048){66}) })
        val b = File(root, "backup.apk").apply { writeBytes(a.readBytes()) }
        val candidates = StorageScannerEngine.scanDirectory(root).filter { it.path == b.absolutePath }
        assertEquals(1, candidates.size)
        assertEquals(StorageCategory.DUPLICATE, candidates.single().category)
    }

    @Test fun changedFileAtReviewedLocationSurvivesConfirm() {
        val root = temp.newFolder("shared")
        val apk = File(root,"thing.apk").apply { writeText("old") }
        val reviewed = StorageScannerEngine.scanDirectory(root)
        Files.move(apk.toPath(),File(root,"held").toPath())
        apk.writeText("a replacement the user did not review")
        assertEquals(0, StorageScannerEngine.moveReviewed(root, reviewed))
        assertEquals("a replacement the user did not review",apk.readText())
    }
}
