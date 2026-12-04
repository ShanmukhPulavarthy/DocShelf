package com.docshelf.app.domain

/**
 * A user folder. Folders are shortcuts: the real files never move.
 * - Smart folder: [keywords] not empty → every document whose name contains any keyword
 *   as a whole word (upper/lower case and plural "s" don't matter: "QB" matches "qb_unit1.pdf",
 *   "AP" matches "AP QB.pdf" but not "applied.pdf" or "app.apk"), plus anything added by hand.
 * - Normal folder: no keywords → only the documents added by hand ([docIds]).
 */
data class Folder(
    val id: String,
    val name: String,
    val keywords: List<String> = emptyList(),
    val docIds: Set<Long> = emptySet(),
    val createdMillis: Long = System.currentTimeMillis(),
    /** Symbol key when the folder is pinned as a tab in the top bar; null = not pinned. */
    val pinIcon: String? = null,
    /** Set when the folder came from an imported backup (lets you remove imported folders). */
    val importedFrom: String? = null,
    /** Files kept out even though a keyword matches (e.g. "AC circuit" in an Applied Chemistry "AC" folder). */
    val excluded: Set<Long> = emptySet(),
    /**
     * Files from an imported backup not found yet: (size, SHA-256). When a matching file appears
     * later (e.g. downloaded after the import), it's added and removed from this list.
     */
    val pending: List<Pair<Long, String>> = emptyList(),
) {
    val isSmart: Boolean get() = keywords.isNotEmpty()

    fun contains(document: Document): Boolean =
        document.id !in excluded && (document.id in docIds || matchesKeywords(document.name))

    fun matchesKeywords(name: String): Boolean = keywords.any { nameHasKeyword(name, it) }
}

/** How often a document was opened from DocShelf. */
data class OpenStats(val count: Int, val lastMillis: Long)

/** Everything the user organised: folders, stars, open counts, dismissed suggestions. */
data class ShelfData(
    val folders: List<Folder> = emptyList(),
    val starred: Set<Long> = emptySet(),
    val opens: Map<Long, OpenStats> = emptyMap(),
    /** Suggested keywords the user said no to (stored as typed; compared by [keywordKey]). */
    val dismissedSuggestions: Set<String> = emptySet(),
)

/** A keyword the app noticed in several file names, offered as a smart folder. */
data class FolderSuggestion(val keyword: String, val matchCount: Int)

/**
 * Comparison key that treats similar keywords as one: case is ignored and a plural "s"/"es"
 * is dropped, so "Assignment", "assignment" and "Assignments" share the key "assignment".
 */
fun keywordKey(word: String): String {
    val w = word.trim().lowercase()
    return when {
        w.length > 4 && w.endsWith("es") && !w.endsWith("ses") -> w.dropLast(2)
        w.length > 3 && w.endsWith("s") && !w.endsWith("ss") -> w.dropLast(1)
        else -> w
    }
}

/** Splits "a, b ,c" into clean keywords; similar ones are merged (the first spelling is kept). */
fun parseKeywords(text: String): List<String> =
    text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy(::keywordKey)

/** Keywords in [text] that were merged into an earlier similar one ("assignments" → "Assignment"). */
fun mergedKeywords(text: String): List<Pair<String, String>> {
    val seen = LinkedHashMap<String, String>()
    val merged = ArrayList<Pair<String, String>>()
    text.split(',', ';', '\n').map { it.trim() }.filter { it.isNotEmpty() }.forEach { word ->
        val kept = seen.getOrPut(keywordKey(word)) { word }
        if (kept != word) merged += word to kept
    }
    return merged
}

/**
 * Words from file names that look like [typed] (same key, or starting with it), most used
 * first, with how many files contain them. Used under the Keywords field while typing.
 */
fun similarKeywords(documents: List<Document>, typed: String, exclude: List<String>, limit: Int = 6): List<FolderSuggestion> {
    val t = typed.trim().lowercase()
    if (t.length < 2) return emptyList()
    val excluded = exclude.map(::keywordKey).toSet()
    val counts = HashMap<String, MutableSet<Long>>()
    val spelling = HashMap<String, MutableMap<String, Int>>()
    for (doc in documents) {
        if (doc.type == DocType.Font) continue
        for (word in WORD_SPLIT.split(doc.baseName)) {
            if (word.length < 2 || word.none(Char::isLetter)) continue
            val key = keywordKey(word)
            if (key in excluded || !(key.startsWith(keywordKey(t)) || word.lowercase().startsWith(t))) continue
            counts.getOrPut(key) { HashSet() }.add(doc.id)
            spelling.getOrPut(key) { HashMap() }.merge(word, 1, Int::plus)
        }
    }
    return counts.entries.sortedByDescending { it.value.size }.take(limit).map { (key, ids) ->
        FolderSuggestion(spelling[key]!!.maxBy { it.value }.key, ids.size)
    }
}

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
    // Similar words ("Assignment", "assignments") count as one suggestion.
    val taken = shelf.folders.flatMap { f -> f.keywords + f.name }.map(::keywordKey).toSet()
    val dismissed = shelf.dismissedSuggestions.map(::keywordKey).toSet()
    val perWord = HashMap<String, MutableSet<Long>>()
    val spelling = HashMap<String, MutableMap<String, Int>>()
    for (doc in documents) {
        if (doc.type == DocType.Font) continue
        val words = WORD_SPLIT.split(doc.baseName).filter { it.length >= 2 && it.any(Char::isLetter) }
        for (word in words) {
            val lower = word.lowercase()
            if (lower in STOP_WORDS || lower in DocType.allExtensions) continue
            val key = keywordKey(word)
            perWord.getOrPut(key) { HashSet() }.add(doc.id)
            spelling.getOrPut(key) { HashMap() }.merge(word, 1, Int::plus)
        }
    }
    return perWord.asSequence()
        .filter { (key, ids) -> ids.size >= minFiles && key !in taken && key !in dismissed }
        // The word sets above already use the folder rule (whole words, case/plural-insensitive),
        // so their size is the match count — no second pass over every file.
        .sortedByDescending { it.value.size }
        .take(limit)
        .map { (key, ids) -> FolderSuggestion(spelling[key]!!.maxBy { it.value }.key, ids.size) }
        .toList()
}

private val WORD_SPLIT = Regex("""[^\p{L}\p{N}]+""")

/** Words of a file name without its extension: "AP_QB unit-2.pdf" → [ap, qb, unit, 2] (as keys). */
fun nameWords(name: String): List<String> {
    val base = if ('.' in name) name.substringBeforeLast('.') else name
    return WORD_SPLIT.split(base).filter { it.isNotEmpty() }.map(::keywordKey)
}

/**
 * True when [keyword] appears in [name] as whole word(s): "AP" matches "AP QB.pdf" and
 * "notes_ap.pdf", but not "applied.pdf" or "app.apk" (the extension is ignored). A keyword with
 * several words ("Unit 2") must appear as that sequence. Case and plural "s" don't matter.
 */
fun nameHasKeyword(name: String, keyword: String): Boolean = wordsHaveKeyword(nameWords(name), keywordWords(keyword))

/** A keyword as word keys: "Unit 2" → [unit, 2]. */
fun keywordWords(keyword: String): List<String> =
    WORD_SPLIT.split(keyword.trim()).filter { it.isNotEmpty() }.map(::keywordKey)

/** Fast form of [nameHasKeyword] when the name's words are already split (see [nameWords]). */
fun wordsHaveKeyword(words: List<String>, wanted: List<String>): Boolean {
    if (wanted.isEmpty() || wanted.size > words.size) return false
    if (wanted.size == 1) return wanted[0] in words
    return (0..words.size - wanted.size).any { start -> wanted.indices.all { words[start + it] == wanted[it] } }
}

/** Folder contents in one pass, with each file name split into words only once. */
fun folderContents(folders: List<Folder>, documents: List<Document>, words: Map<Long, List<String>>): List<List<Document>> =
    folders.map { f ->
        val wanted = f.keywords.map(::keywordWords).filter { it.isNotEmpty() }
        documents.filter { d ->
            d.id !in f.excluded &&
                (d.id in f.docIds || (wanted.isNotEmpty() && words[d.id].let { w -> w != null && wanted.any { wordsHaveKeyword(w, it) } }))
        }
    }

private val STOP_WORDS = setOf(
    "the", "and", "for", "of", "to", "in", "on", "a", "an", "is", "by", "with", "at", "from", "or",
    "new", "copy", "final", "draft", "file", "files", "document", "documents", "doc", "docs", "scan",
    "scanned", "img", "image", "page", "pages", "untitled", "v1", "v2", "v3", "part", "no", "version",
    "download", "downloads", "whatsapp", "fixed", "edited", "updated", "rev",
)
