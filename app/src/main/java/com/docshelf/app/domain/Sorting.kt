package com.docshelf.app.domain

import java.text.Collator

/** Comparator for [SortOption]; ties are broken by name so the order is stable. */
fun SortOption.comparator(lastOpened: (Long) -> Long = { 0L }): Comparator<Document> {
    val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
    val byName: Comparator<Document> = compareBy(collator) { it.name }
    val primary: Comparator<Document> = when (field) {
        SortField.Name -> byName
        SortField.DateModified -> compareBy { it.modifiedMillis }
        SortField.Size -> compareBy { it.sizeBytes }
        SortField.Opened -> compareBy<Document> { lastOpened(it.id) }.thenBy { it.modifiedMillis }
    }
    val directed = if (ascending) primary else primary.reversed()
    return directed.then(byName).thenBy { it.id }
}
