package com.docshelf.app.data

import android.content.Context
import com.docshelf.app.domain.Folder
import com.docshelf.app.domain.OpenStats
import com.docshelf.app.domain.ShelfData
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * Folders, stars and open counts, kept in one small private JSON file (files/shelf.json).
 * Documents are referred to by their MediaStore id, which survives a rename.
 * Uses Android's built-in org.json, so no extra library is needed.
 */
class ShelfStore(context: Context, private val scope: CoroutineScope) {
    private val file = File(context.applicationContext.filesDir, "shelf.json")
    private val writeLock = Mutex()
    private val _data = MutableStateFlow(read())
    val data: StateFlow<ShelfData> = _data.asStateFlow()

    fun createFolder(name: String, keywords: List<String>, docIds: Set<Long> = emptySet()): Folder {
        val folder = Folder(UUID.randomUUID().toString(), name.trim(), keywords, docIds)
        change { it.copy(folders = it.folders + folder) }
        return folder
    }

    fun updateFolder(id: String, name: String, keywords: List<String>) = change { d ->
        d.copy(folders = d.folders.map { if (it.id == id) it.copy(name = name.trim(), keywords = keywords) else it })
    }

    /** New folder order from a drag in the Folders tab. Unknown ids are ignored. */
    /** Adds imported folders (already given fresh ids). [replace] removes all current folders first. */
    fun importFolders(folders: List<Folder>, replace: Boolean) = change { d ->
        d.copy(folders = (if (replace) emptyList() else d.folders) + folders)
    }

    /** Saves the current folders (Undo for an import). */
    fun snapshotTo(target: File) {
        runCatching { file.copyTo(target, overwrite = true) }
    }

    /** Puts back the folders saved by [snapshotTo]; stars and open counts stay as they are now. */
    fun restoreFoldersFrom(source: File) {
        val saved = read(source)
        change { d -> d.copy(folders = saved.folders) }
    }

    /**
     * Takes a file out of a folder for good: drops a hand-added link and, if the folder's keywords
     * match it, keeps it out ([Folder.excluded]). [keepOut] = false lets it back in.
     */
    fun setExcluded(folderId: String, docId: Long, keepOut: Boolean) = change { d ->
        d.copy(
            folders = d.folders.map {
                if (it.id != folderId) it
                else if (keepOut) it.copy(docIds = it.docIds - docId, excluded = it.excluded + docId)
                else it.copy(excluded = it.excluded - docId)
            },
        )
    }

    /** A pending imported file was found: link it and stop looking for it. */
    fun resolvePending(folderId: String, docId: Long, size: Long, sha: String) = change { d ->
        d.copy(
            folders = d.folders.map {
                if (it.id != folderId) it
                else it.copy(docIds = it.docIds + docId, pending = it.pending.filterNot { p -> p.first == size && p.second == sha })
            },
        )
    }

    /** Removes every folder that came from an imported backup. Returns how many. */
    fun removeImported(): Int {
        val n = _data.value.folders.count { it.importedFrom != null }
        change { d -> d.copy(folders = d.folders.filter { it.importedFrom == null }) }
        return n
    }

    /** Pins the folder to the top bar with [icon], or unpins it (null). */
    fun setPin(id: String, icon: String?) = change { d ->
        d.copy(folders = d.folders.map { if (it.id == id) it.copy(pinIcon = icon) else it })
    }

    fun reorderFolders(orderedIds: List<String>) = change { d ->
        val byId = d.folders.associateBy { it.id }
        val moved = orderedIds.mapNotNull { byId[it] }
        d.copy(folders = moved + d.folders.filterNot { it.id in orderedIds })
    }

    /** Puts a deleted folder back where it was (Undo). */
    fun insertFolder(folder: Folder, index: Int) = change { d ->
        if (d.folders.any { it.id == folder.id }) d
        else d.copy(folders = d.folders.toMutableList().apply { add(index.coerceIn(0, size), folder) })
    }

    fun deleteFolder(id: String) = change { d -> d.copy(folders = d.folders.filterNot { it.id == id }) }

    fun setInFolder(folderId: String, docId: Long, inFolder: Boolean) = change { d ->
        d.copy(
            folders = d.folders.map {
                if (it.id != folderId) it
                else if (inFolder) it.copy(docIds = it.docIds + docId, excluded = it.excluded - docId)
                else it.copy(docIds = it.docIds - docId)
            },
        )
    }

    fun toggleStar(docId: Long) = change { d ->
        d.copy(starred = if (docId in d.starred) d.starred - docId else d.starred + docId)
    }

    fun recordOpen(docId: Long) = change { d ->
        val old = d.opens[docId]
        d.copy(opens = d.opens + (docId to OpenStats((old?.count ?: 0) + 1, System.currentTimeMillis())))
    }

    fun dismissSuggestion(keyword: String) = change { d ->
        d.copy(dismissedSuggestions = d.dismissedSuggestions + keyword)
    }

    /** Applies [transform] now and saves in the background. */
    private fun change(transform: (ShelfData) -> ShelfData) {
        _data.update(transform)
        scope.launch(Dispatchers.IO) {
            writeLock.withLock {
                runCatching {
                    val tmp = File(file.path + ".tmp")
                    tmp.writeText(_data.value.toJson().toString())
                    tmp.renameTo(file)
                }
            }
        }
    }

    private fun read(from: File = file): ShelfData = runCatching {
        if (!from.exists()) return ShelfData()
        val json = JSONObject(from.readText())
        val folders = json.optJSONArray("folders").objects().map { f ->
            Folder(
                id = f.getString("id"),
                name = f.getString("name"),
                keywords = f.optJSONArray("keywords").strings(),
                docIds = f.optJSONArray("docIds").longs().toSet(),
                createdMillis = f.optLong("created"),
                pinIcon = f.optString("pin").ifEmpty { null },
                importedFrom = f.optString("imported").ifEmpty { null },
                excluded = f.optJSONArray("excluded").longs().toSet(),
                pending = f.optJSONArray("pending").objects().map { it.optLong("size") to it.optString("sha256") },
            )
        }
        val opens = json.optJSONArray("opens").objects().associate {
            it.getLong("id") to OpenStats(it.getInt("count"), it.getLong("last"))
        }
        ShelfData(
            folders = folders,
            starred = json.optJSONArray("starred").longs().toSet(),
            opens = opens,
            dismissedSuggestions = json.optJSONArray("dismissed").strings().toSet(),
        )
    }.getOrDefault(ShelfData())

    private fun ShelfData.toJson() = JSONObject().apply {
        put(
            "folders",
            JSONArray(
                folders.map { f ->
                    JSONObject()
                        .put("id", f.id)
                        .put("name", f.name)
                        .put("keywords", JSONArray(f.keywords))
                        .put("docIds", JSONArray(f.docIds.toList()))
                        .put("created", f.createdMillis)
                        .apply { f.pinIcon?.let { put("pin", it) } }
                        .apply { f.importedFrom?.let { put("imported", it) } }
                        .apply { if (f.excluded.isNotEmpty()) put("excluded", JSONArray(f.excluded.toList())) }
                        .apply {
                            if (f.pending.isNotEmpty()) {
                                put("pending", JSONArray(f.pending.map { (size, sha) -> JSONObject().put("size", size).put("sha256", sha) }))
                            }
                        }
                },
            ),
        )
        put("starred", JSONArray(starred.toList()))
        put(
            "opens",
            JSONArray(opens.map { (id, s) -> JSONObject().put("id", id).put("count", s.count).put("last", s.lastMillis) }),
        )
        put("dismissed", JSONArray(dismissedSuggestions.toList()))
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }

    private fun JSONArray?.strings(): List<String> =
        if (this == null) emptyList() else (0 until length()).map { getString(it) }

    private fun JSONArray?.longs(): List<Long> =
        if (this == null) emptyList() else (0 until length()).map { getLong(it) }
}
