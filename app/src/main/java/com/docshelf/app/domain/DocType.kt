package com.docshelf.app.domain

/** Supported document families, classified by MIME type with a file-extension fallback. */
enum class DocType(
    val mimeTypes: Set<String>,
    val extensions: Set<String>,
) {
    Pdf(
        mimeTypes = setOf("application/pdf"),
        extensions = setOf("pdf"),
    ),
    Word(
        mimeTypes = setOf(
            "application/msword",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/rtf",
            "text/rtf",
            "application/vnd.oasis.opendocument.text",
        ),
        extensions = setOf("doc", "docx", "rtf", "odt"),
    ),
    PowerPoint(
        mimeTypes = setOf(
            "application/vnd.ms-powerpoint",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.oasis.opendocument.presentation",
        ),
        extensions = setOf("ppt", "pptx", "odp"),
    ),
    Excel(
        mimeTypes = setOf(
            "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "text/csv",
            "text/comma-separated-values",
            "application/vnd.oasis.opendocument.spreadsheet",
        ),
        extensions = setOf("xls", "xlsx", "csv", "ods"),
    ),
    Text(
        mimeTypes = setOf("text/plain"),
        extensions = setOf("txt"),
    ),
    Font(
        mimeTypes = setOf(
            "font/ttf",
            "font/otf",
            "font/sfnt",
            "application/x-font-ttf",
            "application/x-font-otf",
            "application/x-font-opentype",
            "application/x-font-truetype",
            "application/font-sfnt",
            "application/vnd.ms-opentype",
        ),
        extensions = setOf("ttf", "otf"),
    ),
    Apk(
        mimeTypes = setOf("application/vnd.android.package-archive"),
        extensions = setOf("apk"),
    );

    companion object {
        val allMimeTypes: Set<String> = entries.flatMapTo(mutableSetOf()) { it.mimeTypes }
        val allExtensions: Set<String> = entries.flatMapTo(mutableSetOf()) { it.extensions }

        private val byMime = entries.flatMap { t -> t.mimeTypes.map { it to t } }.toMap()
        private val byExtension = entries.flatMap { t -> t.extensions.map { it to t } }.toMap()

        /**
         * MIME first, extension as fallback (MIME is often null or generic). A known extension
         * wins over a plain-text MIME, so e.g. a .csv reported as text/plain is still Excel.
         */
        fun classify(mimeType: String?, extension: String): DocType? {
            val fromMime = mimeType?.lowercase()?.substringBefore(';')?.trim()?.let { byMime[it] }
            val fromExtension = byExtension[extension]
            return when {
                fromMime == Text && fromExtension != null -> fromExtension
                fromMime != null -> fromMime
                else -> fromExtension
            }
        }

        /** Canonical MIME to hand to viewer apps when the stored one is missing/generic. */
        fun mimeForExtension(extension: String): String? = when (extension) {
            "pdf" -> "application/pdf"
            "doc" -> "application/msword"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "rtf" -> "application/rtf"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "ppt" -> "application/vnd.ms-powerpoint"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "odp" -> "application/vnd.oasis.opendocument.presentation"
            "xls" -> "application/vnd.ms-excel"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "csv" -> "text/csv"
            "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
            "txt" -> "text/plain"
            "ttf" -> "font/ttf"
            "otf" -> "font/otf"
            "apk" -> "application/vnd.android.package-archive"
            else -> null
        }
    }
}

/** Top tabs, in default display order (the user can reorder them). */
enum class DocTab(val title: String, val type: DocType?, val kind: Kind = Kind.Type) {
    Starred("Starred", null, Kind.Starred),
    Folders("Folders", null, Kind.Folders),
    Pdf("PDF", DocType.Pdf),
    Word("Word", DocType.Word),
    PowerPoint("PowerPoint", DocType.PowerPoint),
    Excel("Excel", DocType.Excel),
    Text("Text", DocType.Text),
    Fonts("Fonts", DocType.Font),
    Apks("APKs", DocType.Apk),
    All("All Docs", null, Kind.All);

    enum class Kind { Type, All, Starred, Folders }

    /** Search bar text, e.g. "Search PDF Files", "Search APK Files", "Search Starred Files". */
    val searchHint: String
        get() = when (this) {
            All -> "Search All Documents"
            Starred -> "Search Starred Files"
            Folders -> "Search Folders"
            Fonts -> "Search Fonts"
            Apks -> "Search APK Files"
            else -> "Search $title Files"
        }

    /** Tabs that show a plain filtered document list. */
    val isDocumentList: Boolean get() = kind == Kind.Type || kind == Kind.All

    /** "All Docs" means documents, so fonts only appear in their own tab. */
    fun matches(document: Document) = when (kind) {
        Kind.Type -> document.type == type
        Kind.All -> document.type != DocType.Font && document.type != DocType.Apk
        Kind.Starred, Kind.Folders -> false
    }
}
