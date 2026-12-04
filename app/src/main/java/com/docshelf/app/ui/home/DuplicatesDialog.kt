package com.docshelf.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docshelf.app.R
import com.docshelf.app.data.DuplicateFinder
import com.docshelf.app.data.DuplicateGroup
import com.docshelf.app.domain.Document

/**
 * "Find duplicates" for the selected files: only files of exactly the same size are compared
 * (by content), so it's quick. Shows each file's copies and offers to trash the extra copies,
 * keeping the files you selected.
 */
@Composable
fun DuplicatesDialog(
    selected: List<Document>,
    all: List<Document>,
    onTrash: (List<Document>) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var progress by remember { mutableFloatStateOf(0f) }
    var groups by remember { mutableStateOf<List<DuplicateGroup>?>(null) }
    LaunchedEffect(selected) {
        val sizes = selected.map { it.sizeBytes }.toSet()
        val ids = selected.map { it.id }.toSet()
        val found = DuplicateFinder(context).find(all.filter { it.sizeBytes in sizes }) { done, total ->
            progress = if (total == 0) 1f else done.toFloat() / total
        }
        groups = found.filter { g -> g.kind == DuplicateGroup.Kind.Exact && g.documents.any { it.id in ids } }
    }
    val ids = selected.map { it.id }.toSet()
    val extras = groups.orEmpty().flatMap { g -> g.documents.filter { it.id !in ids } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(R.drawable.ic_cleaner), contentDescription = null) },
        title = { Text("Duplicates") },
        text = {
            val g = groups
            if (g == null) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Comparing files with the same size…", style = MaterialTheme.typography.bodyMedium)
                    LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            } else if (g.isEmpty()) {
                Text(
                    if (selected.size == 1) "No copies of “${selected[0].name}” on this phone." else "None of these files have copies on this phone.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    g.forEach { group ->
                        val mine = group.documents.first { it.id in ids }
                        Column {
                            Text(mine.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            group.documents.filter { it.id != mine.id }.forEach { copy ->
                                Text(
                                    "• " + (copy.path?.substringBeforeLast('/')?.substringAfterLast('/')?.let { "$it / " } ?: "") + copy.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (extras.isNotEmpty()) {
                Button(onClick = { onTrash(extras) }, shapes = ButtonDefaults.shapes()) {
                    Text("Trash ${extras.size} ${if (extras.size == 1) "copy" else "copies"}")
                }
            } else {
                Button(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Done") }
            }
        },
        dismissButton = if (extras.isNotEmpty()) ({ TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Keep all") } }) else null,
    )
}
