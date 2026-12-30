package com.docshelf.app.data

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import com.docshelf.app.DocShelfApp
import com.docshelf.app.domain.Document
import com.docshelf.app.domain.Folder
import com.docshelf.app.domain.folderContents
import com.docshelf.app.domain.nameWords
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup and sharing (Settings → Backup & sharing, and "Export folder…" on a folder).
 *
 * File format: JSON, exported as DocShelf-<kind>-<date>.json (see fileName; .json because
 * WhatsApp / file managers turn an unknown .docshelf into .bin). findBackups() still finds
 * legacy DocShelf-*.docshelf files for import.
 * {
 *   "format": "docshelf-backup", "version": 1, "app": "3.5", "created": <millis>,
 *   "settings": { "<pref name>": { "t": "b|i|l|f|d|s|ss", "v": … }, … },     (optional)
 *   "folders": [ { "name", "keywords": [], "pin", "files": [ { "name", "size", "sha256" } ] } ]  (optional)
 * }
 * Compatibility: readers ignore fields they don't know and fill in what's missing, settings are
 * stored by name (never by position), and "version" only increases for breaking changes —
 * a newer DocShelf still reads version 1, and an older one reads a newer file as best it can.
 *
 * Fingerprints: each file in a folder is saved as its SHA-256 (of the content, not the name) and
 * size. On import, only local files of exactly the same size are hashed, so a friend's copy is
 * found even when it's renamed or stored elsewhere, without reading every file on the phone.
 */
class Backup(private val app: DocShelfApp) {
    private val resolver: ContentResolver = app.contentResolver
    // Undo points, written by the first import after the last undo, so a second import never
    // replaces your originals with the first backup's values.
    private val undoFile = File(app.filesDir, "settings_before_import.json")
    private val undoFolders = File(app.filesDir, "folders_before_import.json")

    data class ExportOptions(
        val settings: Boolean,
        /** Folder ids to include (empty = no folders). */
        val folderIds: Set<String>,
        val fingerprints: Boolean,
    )

    data class Preview(
        val json: JSONObject,
        val hasSettings: Boolean,
        val folders: List<String>,
        val fileCount: Int,
        val tooNew: Boolean,
    )

    data class ImportResult(val folders: Int, val filesMatched: Int, val filesTotal: Int, val settings: Boolean)

    /** Builds the backup; [onProgress] gets (done, total) while fingerprinting. */
    suspend fun build(options: ExportOptions, onProgress: (Int, Int) -> Unit = { _, _ -> }): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("app", com.docshelf.app.BuildConfig.VERSION_NAME)
            .put("created", System.currentTimeMillis())
        if (options.settings) root.put("settings", settingsWithIcon())
        if (options.folderIds.isNotEmpty()) {
            val shelf = app.shelf.data.value
            val chosen = shelf.folders.filter { it.id in options.folderIds }
            val docs = if (options.fingerprints) app.documentRepository.loadDocuments() else emptyList()
            val words = docs.associate { it.id to nameWords(it.name) }
            val contents = folderContents(chosen, docs, words)
            val total = contents.sumOf { it.size }
            var done = 0
            val cache = HashMap<Long, String?>()
            val arr = JSONArray()
            chosen.forEachIndexed { i, folder ->
                val files = JSONArray()
                if (options.fingerprints) {
                    contents[i].forEach { doc ->
                        val hash = cache.getOrPut(doc.id) { sha256(doc.uri) }
                        if (hash != null) {
                            files.put(JSONObject().put("name", doc.name).put("size", doc.sizeBytes).put("sha256", hash))
                        }
                        onProgress(++done, total)
                    }
                }
                arr.put(
                    JSONObject()
                        .put("name", folder.name)
                        .put("keywords", JSONArray(folder.keywords))
                        .apply { folder.pinIcon?.let { put("pin", it) } }
                        .put("files", files),
                )
            }
            root.put("folders", arr)
        }
        root.toString(2)
    }

    suspend fun write(uri: Uri, text: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { resolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
    }

    /** A copy in the app's cache for sharing straight to another app. */
    suspend fun shareFile(text: String, name: String): File = withContext(Dispatchers.IO) {
        val dir = File(app.cacheDir, "share").apply { mkdirs() }
        // Only clear old shares: an app may still be reading the last one.
        val hourAgo = System.currentTimeMillis() - 60 * 60 * 1000
        dir.listFiles()?.filter { it.lastModified() < hourAgo }?.forEach { it.delete() }
        File(dir, name).apply { writeText(text) }
    }

    suspend fun read(uri: Uri): Preview? = withContext(Dispatchers.IO) {
        runCatching {
            val text = resolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
            val json = JSONObject(text)
            if (json.optString("format") != FORMAT) return@runCatching null
            val folders = json.optJSONArray("folders")
            Preview(
                json = json,
                hasSettings = json.has("settings"),
                folders = (0 until (folders?.length() ?: 0)).map { folders!!.getJSONObject(it).optString("name") },
                fileCount = (0 until (folders?.length() ?: 0)).sumOf { folders!!.getJSONObject(it).optJSONArray("files")?.length() ?: 0 },
                tooNew = json.optInt("version", 1) > VERSION,
            )
        }.getOrNull()
    }

    /**
     * Applies a backup. Settings: the current ones are saved first (Undo). Folders: added, or
     * [replaceFolders] swaps yours out; each gets its files back by fingerprint.
     */
    suspend fun import(
        preview: Preview,
        settings: Boolean,
        folders: Boolean,
        replaceFolders: Boolean,
        onProgress: (Int, Int) -> Unit = { _, _ -> },
    ): ImportResult = withContext(Dispatchers.IO) {
        val json = preview.json
        var settingsDone = false
        if (settings && preview.hasSettings) {
            if (!undoFile.exists()) undoFile.writeText(settingsWithIcon().toString())
            applySettings(json.getJSONObject("settings"), clearFirst = false)
            settingsDone = true
        }
        var matched = 0
        var total = 0
        var count = 0
        if (folders) {
            if (!undoFolders.exists()) app.shelf.snapshotTo(undoFolders)
            val arr = json.optJSONArray("folders") ?: JSONArray()
            val docs = app.documentRepository.loadDocuments()
            val bySize: Map<Long, List<Document>> = docs.groupBy { it.sizeBytes }
            val hashCache = HashMap<Long, String?>()
            val wanted = (0 until arr.length()).sumOf { arr.getJSONObject(it).optJSONArray("files")?.length() ?: 0 }
            var done = 0
            val tag = UUID.randomUUID().toString()
            val existingNames = app.shelf.data.value.folders.map { it.name.lowercase() }.toMutableSet()
            val created = ArrayList<Folder>()
            for (i in 0 until arr.length()) {
                val f = arr.getJSONObject(i)
                val ids = HashSet<Long>()
                val notFound = ArrayList<Pair<Long, String>>()
                val files = f.optJSONArray("files") ?: JSONArray()
                for (j in 0 until files.length()) {
                    val file = files.getJSONObject(j)
                    total++
                    val hash = file.optString("sha256")
                    val candidates = bySize[file.optLong("size", -1)].orEmpty()
                    val hit = candidates.firstOrNull { d -> hashCache.getOrPut(d.id) { sha256(d.uri) } == hash }
                    if (hit != null) {
                        ids += hit.id
                        matched++
                    } else if (hash.isNotEmpty()) {
                        // Not on this phone yet: keep looking for it (e.g. downloaded later).
                        notFound += file.optLong("size", -1) to hash
                    }
                    onProgress(++done, wanted)
                }
                var name = f.optString("name").ifBlank { "Imported folder" }
                if (!replaceFolders && name.lowercase() in existingNames) name = "$name (shared)"
                existingNames += name.lowercase()
                val keywords = f.optJSONArray("keywords")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()
                created += Folder(
                    id = UUID.randomUUID().toString(),
                    name = name,
                    keywords = keywords,
                    // Files a smart folder would find anyway don't need to be added by hand.
                    docIds = ids,
                    pinIcon = f.optString("pin").ifEmpty { null },
                    importedFrom = tag,
                    pending = notFound,
                )
            }
            // Drop hand-added ids that the folder's own keywords already match.
            val words = docs.associate { it.id to nameWords(it.name) }
            val byId = docs.associateBy { it.id }
            val cleaned = created.map { folder ->
                if (!folder.isSmart) folder else {
                    val matchedByKeywords = folderContents(listOf(folder.copy(docIds = emptySet())), folder.docIds.mapNotNull { byId[it] }, words)
                        .first().map { it.id }.toSet()
                    folder.copy(docIds = folder.docIds - matchedByKeywords)
                }
            }
            app.shelf.importFolders(cleaned, replaceFolders)
            count = cleaned.size
        }
        ImportResult(count, matched, total, settingsDone)
    }

    /** True while there's an import to undo (settings and/or folders). */
    /** A backup file found on the phone. */
    data class Found(val uri: Uri, val name: String, val modifiedMillis: Long, val sizeBytes: Long)

    /**
     * DocShelf backups anywhere in storage (Downloads, WhatsApp Documents…), newest first: files
     * named "DocShelf-….json" (or the older ".docshelf"). One MediaStore query, no file reading.
     */
    suspend fun findBackups(): List<Found> = withContext(Dispatchers.IO) {
        runCatching {
            val files = android.provider.MediaStore.Files.getContentUri("external")
            val cols = arrayOf(
                android.provider.MediaStore.MediaColumns._ID,
                android.provider.MediaStore.MediaColumns.DISPLAY_NAME,
                android.provider.MediaStore.MediaColumns.DATE_MODIFIED,
                android.provider.MediaStore.MediaColumns.SIZE,
            )
            val where = "${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? AND " +
                "(${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ? OR ${android.provider.MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?)"
            resolver.query(files, cols, where, arrayOf("DocShelf-%", "%.json", "%.docshelf"),
                "${android.provider.MediaStore.MediaColumns.DATE_MODIFIED} DESC")?.use { c ->
                buildList {
                    while (c.moveToNext()) {
                        add(
                            Found(
                                android.content.ContentUris.withAppendedId(files, c.getLong(0)),
                                c.getString(1).orEmpty(),
                                c.getLong(2) * 1000,
                                c.getLong(3),
                            ),
                        )
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    val canUndoSettings: Boolean get() = undoFile.exists() || undoFolders.exists()

    /** Puts back the settings and folders from before the first import since the last undo. */
    suspend fun undoSettings(): Boolean = withContext(Dispatchers.IO) {
        var ok = true
        if (undoFile.exists()) {
            ok = runCatching { applySettings(JSONObject(undoFile.readText()), clearFirst = true) }.isSuccess
            if (ok) undoFile.delete()
        }
        if (undoFolders.exists()) {
            val restored = runCatching { app.shelf.restoreFoldersFrom(undoFolders) }.isSuccess
            if (restored) undoFolders.delete()
            ok = ok && restored
        }
        ok
    }

    /** Preferences plus the app icon style (a launcher entry, not a preference). */
    private suspend fun settingsWithIcon(): JSONObject =
        app.settingsRepository.exportPrefs()
            .put(ICON_KEY, JSONObject().put("t", "icon").put("v", AppIconManager(app).current.name))

    private suspend fun applySettings(json: JSONObject, clearFirst: Boolean) {
        app.settingsRepository.importPrefs(json, clearFirst) // skips the icon entry (unknown type)
        json.optJSONObject(ICON_KEY)?.optString("v")?.let { name ->
            AppIcon.entries.firstOrNull { it.name == name }?.let { runCatching { AppIconManager(app).set(it) } }
        }
    }

    // Files already checked this session that matched nothing (id:modified), so a same-size file
    // that isn't a match is hashed at most once per app run.
    private val checked = HashSet<String>()

    /**
     * Imported folders' files that weren't on the phone at import time: after each scan, new
     * files of exactly the same size are fingerprinted, and a match is added to its folder.
     * Almost every file is skipped on size alone, so this costs next to nothing.
     */
    suspend fun matchPending(documents: List<Document>) = withContext(Dispatchers.IO) {
        val folders = app.shelf.data.value.folders.filter { it.pending.isNotEmpty() }
        if (folders.isEmpty()) return@withContext
        val wanted = folders.flatMap { f -> f.pending.map { it.first } }.toSet()
        val candidates = documents.filter { it.sizeBytes in wanted && "${it.id}:${it.modifiedMillis}" !in checked }
        for (doc in candidates) {
            val hash = sha256(doc.uri) ?: continue
            var used = false
            folders.forEach { f ->
                if (f.pending.any { it.first == doc.sizeBytes && it.second == hash } && doc.id !in f.excluded) {
                    app.shelf.resolvePending(f.id, doc.id, doc.sizeBytes, hash)
                    used = true
                }
            }
            if (!used) checked += "${doc.id}:${doc.modifiedMillis}"
        }
    }

    private fun sha256(uri: Uri): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        resolver.openInputStream(uri)!!.use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                digest.update(buffer, 0, n)
            }
        }
        digest.digest().joinToString("") { "%02x".format(it) }
    }.getOrNull()

    companion object {
        const val FORMAT = "docshelf-backup"
        const val VERSION = 1
        private const val ICON_KEY = "__app_icon"

        fun fileName(kind: String): String {
            val date = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            // .json, so WhatsApp and file managers recognise it (a .docshelf file became ".bin").
            return "DocShelf-$kind-$date.json"
        }
    }
}

/** The app's single [Backup] helper. */
val Context.backup: Backup get() = (applicationContext as DocShelfApp).backup
