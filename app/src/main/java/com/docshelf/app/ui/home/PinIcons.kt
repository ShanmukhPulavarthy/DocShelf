package com.docshelf.app.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.verticalScroll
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
    // General
    "folder" to R.drawable.ic_folder,
    "book" to R.drawable.ic_pin_book,
    "cap" to R.drawable.ic_pin_cap,
    "pencil" to R.drawable.ic_edit,
    "presentation" to R.drawable.ic_pin_presentation,
    "bulb" to R.drawable.ic_pin_bulb,
    // Maths and sciences (Applied Maths, Physics, Chemistry)
    "sigma" to R.drawable.ic_pin_sigma,
    "pi" to R.drawable.ic_pin_pi,
    "calculator" to R.drawable.ic_pin_calculator,
    "chart" to R.drawable.ic_pin_chart,
    "atom" to R.drawable.ic_pin_atom,
    "magnet" to R.drawable.ic_pin_magnet,
    "flask" to R.drawable.ic_pin_flask,
    "dna" to R.drawable.ic_pin_dna,
    // Humanities (Professional & Communication Ethics, Human Values, Environment, Management)
    "speech" to R.drawable.ic_pin_speech,
    "scale" to R.drawable.ic_pin_scale,
    "heart" to R.drawable.ic_pin_heart,
    "leaf" to R.drawable.ic_pin_leaf,
    "globe" to R.drawable.ic_pin_globe,
    "briefcase" to R.drawable.ic_pin_briefcase,
    // Core engineering (Mechanics, Graphics, Workshop, Electrical, Thermo, Fluids, Civil)
    "gear" to R.drawable.ic_settings,
    "wrench" to R.drawable.ic_pin_wrench,
    "compass" to R.drawable.ic_pin_compass,
    "ruler" to R.drawable.ic_pin_ruler,
    "bolt" to R.drawable.ic_pin_bolt,
    "chip" to R.drawable.ic_pin_chip,
    "wave" to R.drawable.ic_pin_wave,
    "thermo" to R.drawable.ic_pin_thermo,
    "drop" to R.drawable.ic_pin_drop,
    "building" to R.drawable.ic_pin_building,
    // Computing (Programming, DSA, DBMS, Networks, AI/ML, Security, Cloud)
    "code" to R.drawable.ic_pin_code,
    "database" to R.drawable.ic_pin_database,
    "network" to R.drawable.ic_pin_network,
    "brain" to R.drawable.ic_pin_brain,
    "shield" to R.drawable.ic_pin_shield,
    "cloud" to R.drawable.ic_pin_cloud,
)

/** Unknown keys (e.g. from a newer version) fall back to the folder symbol. */
@DrawableRes
fun pinIconRes(key: String?): Int =
    // "function" was removed in 3.5 (it looked just like Σ); folders that used it show Σ.
    PinIcons.firstOrNull { it.first == (if (key == "function") "sigma" else key) }?.second ?: R.drawable.ic_folder

/** Choose a symbol and pin the folder to the top bar; or unpin it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PinFolderDialog(folder: Folder, onPin: (String) -> Unit, onUnpin: () -> Unit, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(folder.pinIcon ?: "folder") }
    val haptics = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.docshelf.app.DocShelfApp).haptics
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(painterResource(pinIconRes(chosen)), contentDescription = null) },
        title = { Text(if (folder.pinIcon == null) "Pin to top bar" else "Pinned tab") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                Text(
                    "“${folder.name}” gets its own tab next to your document types. Choose a symbol for it.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, androidx.compose.ui.Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    PinIcons.forEach { (key, res) ->
                        FilledIconToggleButton(
                            checked = key == chosen,
                            onCheckedChange = { haptics.tabSwitch(); chosen = key },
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
            androidx.compose.material3.Button(onClick = { onPin(chosen) }, shapes = ButtonDefaults.shapes()) {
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
