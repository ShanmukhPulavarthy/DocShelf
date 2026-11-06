package com.docshelf.app.domain

/**
 * A user folder. Folders are shortcuts: the real files never move.
 * - Smart folder: [keywords] not empty → every document whose name contains any keyword
 *   (case-sensitive: "QB" matches "QB_unit1.pdf" but not "qb.pdf"), plus anything added by hand.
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

    fun matchesKeywords(name: String): Boolean = keywords.any { name.contains(it) }
}

/** How often a document was opened from DocShelf. */
data class OpenStats(val count: Int, val lastMillis: Long)

/** Everything the user organised: folders, stars, open counts, dismissed suggestions. */
data class ShelfData(
    val folders: List<Folder> = emptyList(),
    val starred: Set<Long> = emptySet(),
    val opens: Map<Long, OpenStats> = emptyMap(),
    /** Suggested keywords the user said no to (exact spelling). */
    val dismissedSuggestions: Set<String> = emptySet(),
)

/** A keyword the app noticed in several file names, offered as a smart folder. */
data class FolderSuggestion(val keyword: String, val matchCount: Int)

/** Splits "a, b ,c" into clean, distinct keywords. */
fun parseKeywords(text: String): List<String> =
    text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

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
    // Keywords are case-sensitive, so "QB" and "qb" are different suggestions.
    val taken = shelf.folders.flatMap { f -> f.keywords + f.name }.toSet()
    val perWord = HashMap<String, MutableSet<Long>>()
    for (doc in documents) {
        if (doc.type == DocType.Font) continue
        val words = WORD_SPLIT.split(doc.baseName)
            .filter { it.length >= 2 && it.any(Char::isLetter) }
            .distinct()
        for (word in words) {
            val lower = word.lowercase()
            if (lower in STOP_WORDS || lower in DocType.allExtensions) continue
            perWord.getOrPut(word) { HashSet() }.add(doc.id)
        }
    }
    return perWord.asSequence()
        .filter { (word, ids) -> ids.size >= minFiles && word !in taken && word !in shelf.dismissedSuggestions }
        // Count with the same rule the folder will use (substring, case-sensitive).
        .map { (word, _) -> FolderSuggestion(word, documents.count { it.type != DocType.Font && it.name.contains(word) }) }
        .sortedByDescending { it.matchCount }
        .take(limit)
        .toList()
}

private val WORD_SPLIT = Regex("""[^\p{L}\p{N}]+""")

private val STOP_WORDS = setOf(
    "the", "and", "for", "of", "to", "in", "on", "a", "an", "is", "by", "with", "at", "from", "or",
    "new", "copy", "final", "draft", "file", "files", "document", "documents", "doc", "docs", "scan",
    "scanned", "img", "image", "page", "pages", "untitled", "v1", "v2", "v3", "part", "no", "version",
    "download", "downloads", "whatsapp", "fixed", "edited", "updated", "rev",
)
