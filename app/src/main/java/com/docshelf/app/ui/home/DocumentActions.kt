package com.docshelf.app.ui.home

import androidx.compose.material3.Checkbox
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.docshelf.app.R
import com.docshelf.app.domain.DocType
import com.docshelf.app.domain.Document
import com.docshelf.app.ui.theme.docColors
import com.docshelf.app.ui.theme.iconRes
import kotlinx.coroutines.launch

/** What the press-and-hold sheet can do. */
enum class DocumentAction(val label: String, @DrawableRes val icon: Int) {
    Star("Star", R.drawable.ic_star_border),
    Unstar("Remove from Starred", R.drawable.ic_star),
    OpenWith("Open with…", R.drawable.ic_open_in_new),
    Share("Share", R.drawable.ic_share),
    AddToFolder("Add to folder", R.drawable.ic_create_new_folder),
    RemoveFromFolder("Remove from this folder", R.drawable.ic_close),
    Select("Select", R.drawable.ic_check),
    Rename("Rename", R.drawable.ic_edit),
    Info("File info", R.drawable.ic_info),
    AddToHome("Add to home screen", R.drawable.ic_add_home),
    Delete("Delete", R.drawable.ic_delete),
}

/**
 * Rename: edits the name only; the extension stays so the file keeps opening correctly.
 * Full width and multi-line, so long names are completely visible. If the new name is taken,
 * the dialog stays open, says so as you type, and offers to open or delete the other file.
 */
@Composable
fun RenameDialog(
    document: Document,
    validate: (String) -> String?,
    /** The other document already using this name, if DocShelf lists it. */
    existing: (String) -> Document?,
    /** Shows that other file as its real card, with all its actions underneath. */
    clashCard: @Composable (Document) -> Unit,
    /** The file's own card at the top (hold a PDF's icon to preview it). */
    header: (@Composable () -> Unit)? = null,
    /** Smart folders, to show which ones the new name would put the file in. */
    smartFolders: List<com.docshelf.app.domain.Folder> = emptyList(),
    /** Keep the file out of (true) or let it back into (false) a folder, applied on Rename. */
    onKeepOut: (com.docshelf.app.domain.Folder, Boolean) -> Unit = { _, _ -> },
    onTick: () -> Unit = {},
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
    /** Batch rename: (this file's number, how many). Null for a single file. */
    step: Pair<Int, Int>? = null,
    /** Batch rename: go to the next file without renaming this one. */
    onSkip: (() -> Unit)? = null,
) {
    // Folders the user unticked (ids); starts with the ones this file is already kept out of.
    var keepOut by remember(document.id) { mutableStateOf(smartFolders.filter { document.id in it.excluded }.map { it.id }.toSet()) }
    var value by remember {
        mutableStateOf(TextFieldValue(document.baseName, selection = TextRange(0, document.baseName.length)))
    }
    fun confirm() {
        val newFull = value.text.trim() + if (document.extension.isNotEmpty()) ".${document.extension}" else ""
        smartFolders.filter { it.matchesKeywords(newFull) }.forEach { f ->
            val out = f.id in keepOut
            if (out != (document.id in f.excluded)) onKeepOut(f, out)
        }
        onConfirm(value.text)
    }
    val changed = value.text.trim() != document.baseName
    val error = if (changed) validate(value.text) else null
    val clash = if (changed) existing(value.text) else null
    val canSave = error == null && changed
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        icon = { Icon(painterResource(R.drawable.ic_edit), contentDescription = null) },
        title = { Text(if (step == null) "Rename" else "Rename ${step.first} of ${step.second}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (header != null) {
                    header()
                } else {
                    Text(
                        "Now: ${document.name}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = value,
                    // One line in the file name, but wrapped on screen so nothing is hidden.
                    onValueChange = { value = it.copy(text = it.text.replace("\n", "")) },
                    minLines = 1,
                    maxLines = 5,
                    isError = error != null,
                    suffix = if (document.extension.isNotEmpty()) ({ Text(".${document.extension}") }) else null,
                    supportingText = {
                        Text(error ?: "The file is renamed on the phone, for every app.")
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSave) confirm() }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                if (clash != null) {
                    clashCard(clash)
                }
                // Smart folders whose keywords this name matches: untick one to keep the file out
                // of it (e.g. "AC circuit" isn't for the Applied Chemistry "AC" folder).
                val newFull = value.text.trim() + if (document.extension.isNotEmpty()) ".${document.extension}" else ""
                val matched = smartFolders.filter { it.matchesKeywords(newFull) }
                if (matched.isNotEmpty()) {
                    Text(
                        "Will also appear in",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    matched.forEach { f ->
                        val add = f.id !in keepOut
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                onTick()
                                keepOut = if (add) keepOut + f.id else keepOut - f.id
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = add, onCheckedChange = {
                                onTick()
                                keepOut = if (it) keepOut - f.id else keepOut + f.id
                            })
                            Text(f.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(
                                if (add) f.keywords.joinToString(", ") else "Don't add",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (add) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { confirm() }, enabled = canSave, shapes = ButtonDefaults.shapes()) {
                Text(if (step == null) "Rename" else if (step.first < step.second) "Save & next" else "Save")
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text(if (step == null) "Cancel" else "Stop") }
                if (onSkip != null) {
                    TextButton(onClick = onSkip, shapes = ButtonDefaults.shapes()) {
                        Text(if (step != null && step.first < step.second) "Skip" else "Skip & finish")
                    }
                }
            }
        },
    )
}

@Composable
fun DeleteDialog(
    documents: List<Document>,
    hasTrash: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
        title = { Text(if (hasTrash) "Move to trash?" else "Delete permanently?") },
        text = {
            val what = if (documents.size == 1) "“${documents[0].name}”" else "${documents.size} files"
            val it = if (documents.size == 1) "it" else "them"
            Text(
                if (hasTrash) {
                    "$what will be moved to the system trash. Android keeps $it there for 30 days, so you can still restore $it."
                } else {
                    "$what will be deleted from the phone. Android 10 and older have no trash, so this can't be undone."
                },
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(if (hasTrash) "Move to trash" else "Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
        },
    )
}

@Composable
fun FileInfoDialog(
    document: Document,
    pageInfo: String?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val rows = buildList {
        add("Name" to document.name)
        add("Type" to "${document.label} · ${document.mimeType}")
        add(
            "Size" to "${Formatter.formatFileSize(context, document.sizeBytes)} (${"%,d".format(document.sizeBytes)} bytes)",
        )
        pageInfo?.let { add("Length" to it) }
        add(
            "Modified" to DateUtils.formatDateTime(
                context,
                document.modifiedMillis,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_SHOW_TIME,
            ),
        )
        add("Location" to (document.folder ?: "Unknown"))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_info), contentDescription = null) },
        title = { Text("File info") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEach { (label, value) ->
                    Column {
                        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        Text(value, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Close") }
        },
    )
}

enum class OpenResult { Opened, NoApp, Failed }

private fun Context.launch(intent: Intent): OpenResult = try {
    startActivity(intent)
    OpenResult.Opened
} catch (_: ActivityNotFoundException) {
    OpenResult.NoApp
} catch (_: SecurityException) {
    OpenResult.Failed
}

/**
 * Opens [document] in the system's default viewer app. APKs go to the "Install with" list
 * instead: DocShelf has no install permission, so the user's file manager (or another
 * installer app) installs them, with Android's usual warnings for apps from outside the Play Store.
 */
fun Context.openDocument(document: Document): OpenResult =
    if (document.type == DocType.Apk) openApkFolder(document) else launch(viewIntent(document))

/**
 * APKs: Android only lets an installer run when the app that opened it may install apps. DocShelf
 * doesn't ask for that (it brought back the Play Protect warning), so the system installer closed
 * straight away when DocShelf opened it. Instead, the APK's folder opens in the system Files app:
 * tapping the APK there starts the installer from Files, which works normally.
 * Falls back to the "Install with" list if no files app can show the folder.
 */
fun Context.openApkFolder(document: Document): OpenResult {
    val dir = document.path?.substringBeforeLast('/', "")
    val root = android.os.Environment.getExternalStorageDirectory().absolutePath
    if (dir != null && dir.startsWith(root)) {
        val relative = dir.removePrefix(root).trimStart('/')
        val folder = android.provider.DocumentsContract.buildDocumentUri(
            "com.android.externalstorage.documents",
            "primary:$relative",
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(folder, android.provider.DocumentsContract.Document.MIME_TYPE_DIR)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        if (launch(intent) == OpenResult.Opened) {
            android.widget.Toast.makeText(this, "Tap ${document.name} to install it", android.widget.Toast.LENGTH_LONG).show()
            return OpenResult.Opened
        }
    }
    return openDocumentWith(document)
}

/** Always shows the system "Open with" list, even when a default app is set. */
fun Context.openDocumentWith(document: Document): OpenResult =
    launch(Intent.createChooser(viewIntent(document), if (document.type == DocType.Apk) "Install with" else "Open with"))

/** Shares several files in one go (system list of every app that accepts them). */
fun Context.shareDocuments(documents: List<Document>): OpenResult {
    if (documents.size == 1) return shareDocument(documents[0])
    val mimes = documents.map { it.mimeType }.distinct()
    val type = when {
        mimes.size == 1 -> mimes[0]
        mimes.map { it.substringBefore('/') }.distinct().size == 1 -> mimes[0].substringBefore('/') + "/*"
        else -> "*/*"
    }
    val uris = ArrayList(documents.map { it.uri })
    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType(type)
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newUri(contentResolver, documents[0].name, uris[0]).apply {
        uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    return launch(Intent.createChooser(send, "Share ${documents.size} files"))
}

/** System "Share with" list: every app that accepts this file type is shown. */
fun Context.shareDocument(document: Document): OpenResult {
    val send = Intent(Intent.ACTION_SEND)
        .setType(document.mimeType)
        .putExtra(Intent.EXTRA_STREAM, document.uri)
        .putExtra(Intent.EXTRA_TITLE, document.name)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newUri(contentResolver, document.name, document.uri)
    return launch(Intent.createChooser(send, "Share ${document.name}"))
}

private fun viewIntent(document: Document) = Intent(Intent.ACTION_VIEW)
    .setDataAndType(document.uri, document.mimeType)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
