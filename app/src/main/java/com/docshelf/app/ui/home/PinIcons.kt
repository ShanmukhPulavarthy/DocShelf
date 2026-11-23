package com.docshelf.app.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.docshelf.app.R
import com.docshelf.app.domain.Folder

/** Symbols for pinned folder tabs, mostly for study and engineering. Keys are stored in shelf.json. */
val PinIcons: List<Pair<String, Int>> = listOf(
    "folder" to R.drawable.ic_folder,
    "book" to R.drawable.ic_pin_book,
    "cap" to R.drawable.ic_pin_cap,
    "pencil" to R.drawable.ic_edit,
    "flask" to R.drawable.ic_pin_flask,
    "atom" to R.drawable.ic_pin_atom,
    "dna" to R.drawable.ic_pin_dna,
    "calculator" to R.drawable.ic_pin_calculator,
    "function" to R.drawable.ic_pin_function,
    "sigma" to R.drawable.ic_pin_sigma,
    "pi" to R.drawable.ic_pin_pi,
    "chart" to R.drawable.ic_pin_chart,
    "chip" to R.drawable.ic_pin_chip,
    "bolt" to R.drawable.ic_pin_bolt,
    "gear" to R.drawable.ic_settings,
    "code" to R.drawable.ic_pin_code,
    "ruler" to R.drawable.ic_pin_ruler,
    "globe" to R.drawable.ic_pin_globe,
    "bulb" to R.drawable.ic_pin_bulb,
)

/** Unknown keys (e.g. from a newer version) fall back to the folder symbol. */
@DrawableRes
fun pinIconRes(key: String?): Int = PinIcons.firstOrNull { it.first == key }?.second ?: R.drawable.ic_folder

/** Choose a symbol and pin the folder to the top bar; or unpin it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinFolderDialog(folder: Folder, onPin: (String) -> Unit, onUnpin: () -> Unit, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(folder.pinIcon ?: "folder") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(pinIconRes(chosen)), contentDescription = null) },
        title = { Text(if (folder.pinIcon == null) "Pin to top bar" else "Pinned tab") },
        text = {
            Column {
                Text(
                    "“${folder.name}” gets its own tab next to your document types. Choose a symbol for it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PinIcons.forEach { (key, res) ->
                        FilledIconToggleButton(
                            checked = key == chosen,
                            onCheckedChange = { chosen = key },
                            shapes = IconButtonDefaults.toggleableShapes(),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(painterResource(res), contentDescription = key, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPin(chosen) }, shapes = ButtonDefaults.shapes()) {
                Text(if (folder.pinIcon == null) "Pin" else "Save")
            }
        },
        dismissButton = {
            if (folder.pinIcon != null) {
                TextButton(onClick = onUnpin, shapes = ButtonDefaults.shapes()) { Text("Unpin") }
            } else {
                TextButton(onClick = onDismiss, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
            }
        },
    )
}
