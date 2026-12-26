package com.morad.housekeepermini

import com.morad.housekeepermini.engine.AppsAndPrivacyEngine
import com.morad.housekeepermini.engine.StorageScannerEngine
import com.morad.housekeepermini.model.AppEntry
import com.morad.housekeepermini.model.StorageCategory
import java.io.File
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class StorageRecoveryTest {
    @get:Rule val temp = TemporaryFolder()
    private val payload = ByteArray(4096) { (it % 257).toByte() }
    private fun file(dir: File, name: String, data: ByteArray = payload) =
        File(dir, name).apply { writeBytes(data) }
    private fun old(f: File) = f.apply { setLastModified(1_600_000_000_000) }

    @Test fun reviewedMovePreservesContentsOriginalRelativePathAndOthers() {
        val root = temp.newFolder("shared")
        val sub = File(root,"Download").apply { mkdir() }
        val a = file(sub,"study.apk")
        val review = StorageScannerEngine.scanDirectory(root, sub)
        val later = file(sub,"later.apk",byteArrayOf(77))
        assertEquals(1, StorageScannerEngine.moveReviewed(root,review + review))
        assertFalse(a.exists())
        assertArrayEquals(byteArrayOf(77),later.readBytes())
        val batch = File(root,StorageScannerEngine.REVIEW_FOLDER).listFiles()!!.single()
        assertArrayEquals(payload,File(batch,"Download/study.apk").readBytes())
        assertEquals(listOf(later.absolutePath), StorageScannerEngine.scanDirectory(root,sub).map { it.path })
    }

    @Test fun missingOrChangedKeeperDoesNotMoveTheOnlySurvivingCopy() {
        val root = temp.newFolder("shared")
        val original = old(file(root,"first.txt")); val copy = file(root,"extra.txt")
        val review = StorageScannerEngine.scanDirectory(root)
        assertEquals(StorageCategory.DUPLICATE, review.single().category)
        val parked = File(root, "parked")
        Files.move(original.toPath(), parked.toPath())
        assertEquals(0, StorageScannerEngine.moveReviewed(root,review))
        Files.move(parked.toPath(), original.toPath())
        original.writeBytes(ByteArray(4096){ 33 }); old(original) // Same path, inode, length and clock as the review.
        assertEquals(0, StorageScannerEngine.moveReviewed(root,review))
        assertArrayEquals(payload,copy.readBytes())
    }

    @Test fun staleCopyWithSameLengthAndModifiedTimeIsNotMoved() {
        val root = temp.newFolder("shared")
        old(file(root,"keeper.txt"))
        val extra = file(root,"extra.txt").apply { setLastModified(1_600_000_100_000) }
        val review = StorageScannerEngine.scanDirectory(root)
        val substitute = ByteArray(4096){ 44 }
        extra.writeBytes(substitute); extra.setLastModified(1_600_000_100_000)
        assertEquals(0, StorageScannerEngine.moveReviewed(root,review))
        assertArrayEquals(substitute,extra.readBytes())
    }

    @Test fun replacementWithSameNameSizeAndClockIsNotMoved() {
        val root = temp.newFolder("shared")
        val a = old(file(root,"file.apk")); val review = StorageScannerEngine.scanDirectory(root)
        Files.move(a.toPath(),File(root,"held").toPath())
        old(file(root,"file.apk",ByteArray(4096){ 99 }))
        assertEquals(0, StorageScannerEngine.moveReviewed(root,review))
        assertTrue(a.exists())
    }

    @Test fun batchNeverMovesBothTheExtraAndItsKeeperEvenIfSelected() {
        val root = temp.newFolder("shared")
        val a = old(file(root,"main.apk")); val b = file(root,"extra.apk")
        val review = StorageScannerEngine.scanDirectory(root)
        assertEquals(2,review.size)
        assertEquals(1,StorageScannerEngine.moveReviewed(root,review))
        assertArrayEquals(payload,a.readBytes()); assertFalse(b.exists())
    }

    @Test fun unknownIdentityDoesNotMoveEvenAnUnchangedInstaller() {
        val root = temp.newFolder("shared"); val a = file(root, "kept.apk")
        val reviewed = StorageScannerEngine.scanDirectory(root).single().copy(stamp = null)
        assertEquals(0, StorageScannerEngine.moveReviewed(root,listOf(reviewed)))
        assertArrayEquals(payload,a.readBytes())
    }

    @Test fun recoveryAndManagedStorageAreNeverScanCandidates() {
        val root = temp.newFolder("shared")
        for (dir in listOf("Android", "HousekeeperMini-Backups",".hidden",StorageScannerEngine.REVIEW_FOLDER)) {
            file(File(root,dir).apply { mkdir() }, "archived.apk")
        }
        val kept = file(root, ".working.apk"); val current = file(root, "user.apk")
        val result = StorageScannerEngine.scanDirectory(root)
        assertEquals(listOf(current.absolutePath), result.map { it.path }); assertTrue(kept.exists())
    }

    @Test fun ordinaryAliasFoldersAreNotScanned() {
        val root = temp.newFolder("shared"); val elsewhere=temp.newFolder("archive")
        file(elsewhere,"backup.apk")
        Files.createSymbolicLink(File(root,"Archive alias").toPath(), elsewhere.toPath())
        assertTrue(StorageScannerEngine.scanDirectory(root).isEmpty())
    }

    @Test fun packageCompanionsAndRecentTransfersAreNotClassedAsDisposable() {
        val root=temp.newFolder("shared")
        val downloads=File(root,"Download").apply { mkdir() }
        val dir=File(downloads,"Models").apply { mkdir() }
        val names=listOf("config.json","tokenizer.json","encoder.bin","model.lock","weights.safetensors")
        names.forEach { old(file(dir,it)) }
        val pending=file(dir,"qwen.gguf.part")
        val ancient=old(file(dir,"old.gguf.part"))
        val only=StorageScannerEngine.scanDirectory(root,downloads).single()
        assertEquals(ancient.absolutePath,only.path); assertEquals(StorageCategory.AI_JUNK,only.category)
        assertTrue(pending.exists())
    }

    @Test fun matchingSizeFilesOutsideReadBudgetAreNotCalledDuplicates() {
        val root=temp.newFolder("shared"); repeat(30){file(root,"part-$it.txt")}
        assertTrue(StorageScannerEngine.scanDirectory(root,hashBudgetBytes=4096).isEmpty())
        assertEquals(2,StorageScannerEngine.scanDirectory(root,hashBudgetBytes=3*4096).size)
    }

    @Test fun exportsDoNotReplaceAnEarlierBackupOrUseDisplayMetadataAsDirectories() {
        val root=temp.newFolder("Download"); val source=file(temp.newFolder("pkg"),"base.apk")
        val a=File(AppsAndPrivacyEngine.exportSingleApk(source,root,"dev.sample","1/2")!!)
        source.writeBytes(byteArrayOf(55))
        val b=File(AppsAndPrivacyEngine.exportSingleApk(source,root,"dev.sample","1/2")!!)
        assertNotEquals(a,b); assertTrue(a.toPath().startsWith(File(root,"HousekeeperMini-Backups").toPath()))
        assertEquals("dev.sample-1_2.apk",b.name)
        assertArrayEquals(payload,a.readBytes()); assertArrayEquals(byteArrayOf(55),b.readBytes())
    }

    @Test fun appBytesPlusDataAlreadyIncludesCache() {
        val entry=AppEntry("dev.sample","Sample","1",100,80,30,0,"",emptyList())
        assertEquals(180L,entry.totalBytes)
    }
    @Test fun sameNameAfterReinstallIsNotTheAppWeReviewed() {
        val app = AppEntry("dev.sample","Sample","1",100,80,30,0,"base.apk",emptyList(),false,5,9)
        assertTrue(AppsAndPrivacyEngine.sameInstall(app,"dev.sample","1","base.apk",5,9))
        assertFalse(AppsAndPrivacyEngine.sameInstall(app,"dev.sample","1","base.apk",10,10))
        assertFalse(AppsAndPrivacyEngine.sameInstall(app,"dev.sample","1","replacement.apk",5,9))
        assertFalse(AppsAndPrivacyEngine.sameInstall(app,"dev.sample","2","base.apk",5,12))
    }
}
