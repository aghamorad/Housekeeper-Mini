package com.morad.housekeepermini.engine

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.morad.housekeepermini.model.StorageCategory
import com.morad.housekeepermini.model.StorageItem
import java.io.File
import android.Manifest
import android.content.pm.PackageManager
import com.morad.housekeepermini.model.DuplicateWitness
import com.morad.housekeepermini.model.StorageStamp
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

object StorageScannerEngine {

    private const val LARGE_FILE_BYTES = 25L * 1024L * 1024L
    private const val OLD_DOWNLOAD_DAYS = 30L
    private const val MAX_HASH_SIZE_BYTES = 200L * 1024L * 1024L

    private val MODEL_WEIGHT_EXTENSIONS = setOf(
        "gguf", "ggml", "safetensors", "onnx", "tflite", "mlmodel", "ckpt", "npz", "pt", "pth"
    )

    private val AI_JUNK_SUFFIXES = listOf(
        ".incomplete", ".part", ".download"
    )

    fun openSystemStorageManager(context: Context): Boolean {
        val intents = listOf(
            Intent("android.os.storage.action.MANAGE_STORAGE"),
            Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
                // Try next fallback intent for Quest / TV
            }
        }
        return false
    }

    fun hasFullStorageAccess(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Environment.isExternalStorageLegacy())
        }
    }

    fun openStoragePermissionSettings(context: Context): Boolean {
        val intents = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) listOf(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
        ) else listOf(
            Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                Uri.parse("package:${context.packageName}")
            ),
            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            )
        )
        for (intent in intents) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
                // Try next fallback intent (important on Meta Quest / TV)
            }
        }
        return false
    }

    fun scan(): List<StorageItem> {
        val root = Environment.getExternalStorageDirectory() ?: error("Shared storage is unavailable")
        check(Files.isDirectory(root.toPath(), NOFOLLOW_LINKS) && root.canRead()) { "Shared storage is unavailable" }
        val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        return scanDirectory(root, downloadsDir)
    }

    internal fun scanDirectory(root: File, downloadsDir: File? = null, hashBudgetBytes: Long = 512L * 1024L * 1024L): List<StorageItem> {
        if (!Files.isDirectory(root.toPath(), NOFOLLOW_LINKS) || !root.canRead()) return emptyList()

        val aiJunk = mutableListOf<StorageItem>()
        val apks = mutableListOf<StorageItem>()
        val large = mutableListOf<StorageItem>()
        val oldDownloads = mutableListOf<StorageItem>()
        val sizeBuckets = HashMap<Long, MutableList<File>>()

        val now = System.currentTimeMillis()
        val oldCutoff = now - TimeUnit.DAYS.toMillis(OLD_DOWNLOAD_DAYS)
        val downloads = downloadsDir?.toPath()?.toAbsolutePath()?.normalize()
        val rootPath = root.absolutePath

        fun relativeParent(file: File): String {
            val parent = file.parentFile?.absolutePath ?: return "Storage"
            val rel = parent.removePrefix(rootPath).trimStart('/')
            return rel.ifEmpty { "Internal Storage" }
        }

        walkSafe(root, depth = 0, maxDepth = 6) { file ->
            val len = file.length()
            if (len <= 0L) return@walkSafe
            val name = file.name
            val lower = name.lowercase()
            val ext = lower.substringAfterLast('.', "")
            val mod = file.lastModified()
            val relParent = relativeParent(file)
            val parentLower = relParent.lowercase()

            // Strictly protect completed local AI model weights (.gguf, .safetensors, etc.)
            // so Large Files and Old Downloads never offer to delete downloaded models.
            val modelFolder = parentLower.split('/').any {
                it in setOf("model", "models", "llm", "ollama", "huggingface", "pocketpal", "whisper") ||
                    it.endsWith(".mlmodelc") || it.endsWith(".mlpackage") || it.startsWith("models--")
            }
            val isCompletedModelWeight = ext in MODEL_WEIGHT_EXTENSIONS ||
                ext == "bin" && (modelFolder || lower.startsWith("pytorch_model"))
            if (isCompletedModelWeight) {
                return@walkSafe
            }

            // Catch aborted local AI download fragments & runtime temp clutter.
            val isAiFragment = AI_JUNK_SUFFIXES.any { lower.endsWith(it) } || lower.endsWith("-partial")
            val looksAiRelated = lower.contains("gguf") ||
                lower.contains("safetensors") ||
                lower.contains("mlx") ||
                lower.contains("llama") ||
                lower.contains("qwen") ||
                lower.contains("ollama") ||
                lower.contains("huggingface") ||
                parentLower.contains("model") ||
                parentLower.contains("llm") ||
                parentLower.contains("ollama") ||
                parentLower.contains("huggingface") ||
                parentLower.contains("pocketpal") ||
                parentLower.contains("whisper")

            if (isAiFragment && looksAiRelated && mod in 1..oldCutoff) {
                aiJunk.add(
                    StorageItem(
                        path = file.absolutePath,
                        name = name,
                        sizeBytes = len,
                        modifiedMs = mod,
                        category = StorageCategory.AI_JUNK,
                        detail = "Unchanged for 30+ days; check before moving • $relParent"
                    )
                )
                return@walkSafe
            }

            // A transfer, package manifest, tokenizer, or active lock cannot be inferred to be
            // unused from size or extension. Never reclassify these as duplicate/old/large.
            if (modelFolder || isAiFragment || lower.endsWith(".lock") || lower.endsWith(".tmp")) return@walkSafe

            if (lower.endsWith(".apk")) {
                apks.add(
                    StorageItem(
                        path = file.absolutePath,
                        name = name,
                        sizeBytes = len,
                        modifiedMs = mod,
                        category = StorageCategory.APK,
                        detail = relParent
                    )
                )
            }

            if (len >= LARGE_FILE_BYTES) {
                large.add(
                    StorageItem(
                        path = file.absolutePath,
                        name = name,
                        sizeBytes = len,
                        modifiedMs = mod,
                        category = StorageCategory.LARGE,
                        detail = relParent
                    )
                )
            }

            if (downloads != null &&
                file.toPath().toAbsolutePath().normalize().startsWith(downloads) &&
                mod in 1..oldCutoff &&
                !lower.endsWith(".apk")
            ) {
                val days = TimeUnit.MILLISECONDS.toDays(now - mod)
                oldDownloads.add(
                    StorageItem(
                        path = file.absolutePath,
                        name = name,
                        sizeBytes = len,
                        modifiedMs = mod,
                        category = StorageCategory.OLD_DOWNLOAD,
                        detail = "Untouched for $days days • $relParent"
                    )
                )
            }

            if (len in 1024..MAX_HASH_SIZE_BYTES) {
                sizeBuckets.getOrPut(len) { mutableListOf() }.add(file)
            }
        }

        val duplicates = mutableListOf<StorageItem>()
        var hashBudget = hashBudgetBytes.coerceAtLeast(0)
        for ((size, files) in sizeBuckets.toSortedMap()) {
            if (files.size < 2) continue
            val byHash = HashMap<String, MutableList<File>>()
            for (f in files.sortedBy { it.absolutePath }) {
                if (size > hashBudget) break
                hashBudget -= size
                val hash = quickSha256(f, size) ?: continue
                byHash.getOrPut(hash) { mutableListOf() }.add(f)
            }
            for ((hashOfGroup, group) in byHash) {
                if (group.size < 2) continue
                val sorted = group.sortedWith(compareBy<File> { it.lastModified() }.thenBy { it.absolutePath })
                val originalName = sorted.first().name
                val original = sorted.first()
                val originalStamp = stamp(original.toPath()) ?: continue
                val witness = DuplicateWitness(original.absolutePath, originalStamp, hashOfGroup)
                // Keep the oldest copy untouched; surface the extra copies
                for (dup in sorted.drop(1)) {
                    duplicates.add(
                        StorageItem(
                            path = dup.absolutePath,
                            name = dup.name,
                            sizeBytes = size,
                            modifiedMs = dup.lastModified(),
                            category = StorageCategory.DUPLICATE,
                            detail = "Copy of $originalName • ${relativeParent(dup)}",
                            keeper = witness
                        )
                    )
                }
            }
        }

        return (aiJunk.sortedByDescending { it.sizeBytes } +
            duplicates.sortedByDescending { it.sizeBytes } +
            apks.sortedByDescending { it.sizeBytes } +
            large.sortedByDescending { it.sizeBytes }.take(80) +
            oldDownloads.sortedByDescending { it.sizeBytes }.take(80))
            .distinctBy { it.path }
            .mapNotNull { item ->
                val f = File(item.path)
                val key = stamp(f.toPath())
                if (f.length() != item.sizeBytes || f.lastModified() != item.modifiedMs) null else item.copy(stamp = key)
            }
    }

    const val REVIEW_FOLDER = "HousekeeperMini-Recovery"

    /** Moving is reversible. No path from a stale review is ever unlinked here. */
    fun moveReviewed(items: List<StorageItem>): Int =
        moveReviewed(Environment.getExternalStorageDirectory(), items)

    internal fun moveReviewed(root: File, items: List<StorageItem>): Int {
        val base = root.toPath().toAbsolutePath().normalize()
        if (!Files.isDirectory(base, NOFOLLOW_LINKS)) return 0
        val byPath = items.distinctBy { it.path }
        val keepers = byPath.mapNotNull { it.keeper?.path }.toSet()
        var batch: Path? = null
        var moved = 0
        for (item in byPath) {
            val src = File(item.path).toPath()
            try {
                if (item.path in keepers || !eligiblePath(base, src) || item.stamp == null || stamp(src) != item.stamp) continue
                val witness = item.keeper
                if (item.category == StorageCategory.DUPLICATE) {
                    if (witness == null || witness.path == item.path) continue
                    val keep = File(witness.path).toPath()
                    if (!eligiblePath(base, keep) || stamp(keep) != witness.stamp ||
                        quickSha256(keep.toFile(), witness.stamp.size) != witness.digest || quickSha256(src.toFile(), item.sizeBytes) != witness.digest ||
                        stamp(keep) != witness.stamp) continue
                }
                val recovery = base.resolve(REVIEW_FOLDER)
                ensureDirectory(recovery)
                val targetBatch = batch ?: Files.createTempDirectory(recovery, "Review-").also { batch = it }
                check(Files.isDirectory(targetBatch, NOFOLLOW_LINKS))
                val relative = base.relativize(src)
                var output = targetBatch
                relative.parent?.forEach { component ->
                    output = output.resolve(component)
                    ensureDirectory(output)
                }
                // Validate after any expensive duplicate comparison. Keep original folders and names
                // for manual recovery; never overwrite a target or erase an unapproved file.
                if (!eligiblePath(base, src) || stamp(src) != item.stamp ||
                    witness != null && stamp(File(witness.path).toPath()) != witness.stamp) continue
                if (!intactDirectories(base, output)) continue
                Files.move(src, output.resolve(relative.fileName))
                moved++
            } catch (_: Exception) {
                // Refuse unknown identity, unavailable storage, or an occupied destination.
            }
        }
        return moved
    }

    private fun ensureDirectory(dir: Path) {
        try {
            Files.createDirectory(dir)
        } catch (_: java.nio.file.FileAlreadyExistsException) {
            check(Files.isDirectory(dir, NOFOLLOW_LINKS))
        }
    }

    private fun intactDirectories(root: Path, dir: Path): Boolean {
        if (!dir.startsWith(root) || !Files.isDirectory(root, NOFOLLOW_LINKS)) return false
        var current = root
        return root.relativize(dir).all { component ->
            current = current.resolve(component)
            Files.isDirectory(current, NOFOLLOW_LINKS)
        }
    }

    private fun eligiblePath(root: Path, path: Path): Boolean {
        if (!path.isAbsolute || path != path.normalize() || !path.startsWith(root) || path == root) return false
        if (root.relativize(path).any { excluded(it.toString()) }) return false
        return intactDirectories(root, path.parent) && Files.isRegularFile(path, NOFOLLOW_LINKS)
    }

    private fun excluded(name: String): Boolean =
        name.startsWith(".") || name == "Android" || name == "HousekeeperMini-Backups" || name == REVIEW_FOLDER

    private fun stamp(path: Path): StorageStamp? = try {
        val a = Files.readAttributes(path, BasicFileAttributes::class.java, NOFOLLOW_LINKS)
        if (!a.isRegularFile) null else a.fileKey()?.let { StorageStamp(it.toString(), a.size(), a.lastModifiedTime().toString()) }
    } catch (_: Exception) { null }

    private fun walkSafe(dir: File, depth: Int, maxDepth: Int, onFile: (File) -> Unit) {
        if (depth > maxDepth) return
        val name = dir.name
        // Skip Android/data and hidden system/backup folders for speed & safety
        if (depth > 0 && excluded(name)) {
            return
        }
        val children = dir.listFiles() ?: return
        for (child in children) {
            if (excluded(child.name)) continue
            if (Files.isDirectory(child.toPath(), NOFOLLOW_LINKS)) {
                walkSafe(child, depth + 1, maxDepth, onFile)
            } else if (Files.isRegularFile(child.toPath(), NOFOLLOW_LINKS)) {
                onFile(child)
            }
        }
    }

    private fun quickSha256(file: File, expectedSize: Long): String? {
        if (expectedSize !in 1..MAX_HASH_SIZE_BYTES || file.length() != expectedSize) return null
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            Files.newInputStream(file.toPath(), NOFOLLOW_LINKS).use { input ->
                val buf = ByteArray(16 * 1024)
                var count = 0L
                var read = input.read(buf)
                while (read != -1) {
                    count += read
                    if (count > expectedSize) return null
                    digest.update(buf, 0, read)
                    read = input.read(buf)
                }
                if (count != expectedSize) return null
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        } catch (_: Exception) {
            null
        }
    }
}
