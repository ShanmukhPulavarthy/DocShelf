package com.docshelf.app.ui.home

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
import com.docshelf.app.R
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
    Rename("Rename", R.drawable.ic_edit),
    Info("File info", R.drawable.ic_info),
    Delete("Delete", R.drawable.ic_delete),
}

private val StarAmber = Color(0xFFE8A000)

/** Bottom sheet shown after press-and-hold on a document. */
@Composable
fun DocumentActionsSheet(
    document: Document,
    isStarred: Boolean,
    /** Shown inside a folder the document was added to by hand. */
    canRemoveFromFolder: Boolean,
    onAction: (DocumentAction) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            DocumentHeader(document, Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            HorizontalDivider(Modifier.padding(vertical = 8.dp, horizontal = 24.dp))
            val actions = DocumentAction.entries.filter {
                when (it) {
                    DocumentAction.Star -> !isStarred
                    DocumentAction.Unstar -> isStarred
                    DocumentAction.RemoveFromFolder -> canRemoveFromFolder
                    else -> true
                }
            }
            actions.forEach { action ->
                val isDelete = action == DocumentAction.Delete
                ActionRow(
                    icon = action.icon,
                    label = action.label,
                    tint = when {
                        isDelete -> MaterialTheme.colorScheme.error
                        action == DocumentAction.Unstar -> StarAmber
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    container = if (isDelete) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    onClick = {
                        // Close the sheet first so dialogs and the share chooser open cleanly.
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onAction(action) }
                    },
                )
            }
        }
    }
}

@Composable
private fun DocumentHeader(document: Document, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val colors = docColors(document.type)
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(colors.container),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(document.type.iconRes()), null, tint = colors.accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(document.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "${document.label} · ${Formatter.formatShortFileSize(context, document.sizeBytes)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ActionRow(@DrawableRes icon: Int, label: String, tint: Color, container: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).background(container, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(16.dp))
        Text(label, style = MaterialTheme.typography.titleMedium, color = tint)
    }
}

/** Rename: edits the name only; the extension stays so the file keeps opening correctly. */
@Composable
fun RenameDialog(
    document: Document,
    validate: (String) -> String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var value by remember {
        mutableStateOf(TextFieldValue(document.baseName, selection = TextRange(0, document.baseName.length)))
    }
    val error = validate(value.text).takeIf { value.text != document.baseName }
    val canSave = error == null && value.text.trim() != document.baseName
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_edit), contentDescription = null) },
        title = { Text("Rename") },
        text = {
            Column {
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    singleLine = true,
                    isError = error != null,
                    suffix = if (document.extension.isNotEmpty()) ({ Text(".${document.extension}") }) else null,
                    supportingText = {
                        Text(error ?: "The file is renamed on the phone, for every app.")
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (canSave) onConfirm(value.text) }),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(value.text) }, enabled = canSave, shapes = ButtonDefaults.shapes()) {
                Text("Rename")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
        },
    )
}

@Composable
fun DeleteDialog(
    document: Document,
    hasTrash: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
        title = { Text(if (hasTrash) "Move to trash?" else "Delete permanently?") },
        text = {
            Text(
                if (hasTrash) {
                    "“${document.name}” will be moved to the system trash. Android keeps it there for 30 days, so you can still restore it."
                } else {
                    "“${document.name}” will be deleted from the phone. Android 10 and older have no trash, so this can't be undone."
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

/** Opens [document] in the system's default viewer app. */
fun Context.openDocument(document: Document): OpenResult = launch(viewIntent(document))

/** Always shows the system "Open with" list, even when a default app is set. */
fun Context.openDocumentWith(document: Document): OpenResult =
    launch(Intent.createChooser(viewIntent(document), "Open with"))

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
