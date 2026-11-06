package com.docshelf.app.domain

/**
 * A user folder. Folders are shortcuts: the real files never move.
 * - Smart folder: [keywords] not empty → every document whose name contains any keyword
 *   (ignoring case), plus anything added by hand.
 * - Normal folder: no keywords → only the documents added by hand ([docIds]).
 */
data class Folder(
    val id: String,
    val name: String,
    val keywords: List<String> = emptyList(),
    val docIds: Set<Long> = emptySet(),
    val createdMillis: Long = System.currentTimeMillis(),
) {
    val isSmart: Boolean get() = keywords.isNotEmpty()

    fun contains(document: Document): Boolean =
        document.id in docIds || matchesKeywords(document.name)

    fun matchesKeywords(name: String): Boolean = keywords.any { name.contains(it, ignoreCase = true) }
}

/** How often a document was opened from DocShelf. */
data class OpenStats(val count: Int, val lastMillis: Long)

/** Everything the user organised: folders, stars, open counts, dismissed suggestions. */
data class ShelfData(
    val folders: List<Folder> = emptyList(),
    val starred: Set<Long> = emptySet(),
    val opens: Map<Long, OpenStats> = emptyMap(),
    /** Suggested keywords the user said no to (lower case). */
    val dismissedSuggestions: Set<String> = emptySet(),
)

/** A keyword the app noticed in several file names, offered as a smart folder. */
data class FolderSuggestion(val keyword: String, val matchCount: Int)

/** Splits "a, b ,c" into clean, distinct keywords. */
fun parseKeywords(text: String): List<String> =
    text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }

/**
 * Finds words that appear in the names of at least [minFiles] documents and could become
 * smart folders (e.g. "QB", "Assignment", "Rubrics"). Common filler words are skipped.
 */
fun suggestFolders(
    documents: List<Document>,
    shelf: ShelfData,
    minFiles: Int = 3,
    limit: Int = 3,
): List<FolderSuggestion> {
    val taken = shelf.folders.flatMap { f -> f.keywords.map { it.lowercase() } + f.name.lowercase() }.toSet()
    val perWord = HashMap<String, MutableSet<Long>>()
    val spelling = HashMap<String, MutableMap<String, Int>>()
    for (doc in documents) {
        if (doc.type == DocType.Font) continue
        val words = WORD_SPLIT.split(doc.baseName)
            .filter { it.length >= 2 && it.any(Char::isLetter) }
            .distinctBy { it.lowercase() }
        for (word in words) {
            val key = word.lowercase()
            if (key in STOP_WORDS || key in DocType.allExtensions) continue
            perWord.getOrPut(key) { HashSet() }.add(doc.id)
            spelling.getOrPut(key) { HashMap() }.merge(word, 1, Int::plus)
        }
    }
    return perWord.asSequence()
        .filter { (key, ids) -> ids.size >= minFiles && key !in taken && key !in shelf.dismissedSuggestions }
        .sortedByDescending { it.value.size }
        .take(limit)
        .map { (key, ids) ->
            // Use the spelling seen most often, e.g. "QB" rather than "qb".
            FolderSuggestion(spelling[key]!!.maxBy { it.value }.key, ids.size)
        }
        .toList()
}

private val WORD_SPLIT = Regex("""[^\p{L}\p{N}]+""")

private val STOP_WORDS = setOf(
    "the", "and", "for", "of", "to", "in", "on", "a", "an", "is", "by", "with", "at", "from", "or",
    "new", "copy", "final", "draft", "file", "files", "document", "documents", "doc", "docs", "scan",
    "scanned", "img", "image", "page", "pages", "untitled", "v1", "v2", "v3", "part", "no", "version",
    "download", "downloads", "whatsapp", "fixed", "edited", "updated", "rev",
)
