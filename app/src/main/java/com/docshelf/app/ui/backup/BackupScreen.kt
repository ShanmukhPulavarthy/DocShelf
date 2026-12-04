package com.docshelf.app.ui.backup

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.docshelf.app.DocShelfApp
import com.docshelf.app.R
import com.docshelf.app.data.Backup
import com.docshelf.app.data.backup
import com.docshelf.app.ui.home.pinIconRes
import kotlinx.coroutines.launch

private enum class What(val label: String) { All("Everything"), Settings("Settings"), Folders("Folders") }

/**
 * Settings → Backup & sharing. Export settings and/or chosen folders to a .docshelf file (save it
 * or send it to a friend), import one, and undo an import.
 * [preselectFolder]: opened from a folder's "Export folder…" — just that folder is ticked.
 */
@Composable
fun BackupScreen(onBack: () -> Unit, preselectFolder: String? = null, importUri: String? = null) {
    val context = LocalContext.current
    val app = context.applicationContext as DocShelfApp
    val backup = remember { context.backup }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val shelf by app.shelf.data.collectAsState()
    val folders = shelf.folders

    var what by remember { mutableStateOf(if (preselectFolder != null) What.Folders else What.All) }
    var chosen by remember { mutableStateOf(if (preselectFolder != null) setOf(preselectFolder) else folders.map { it.id }.toSet()) }
    var fingerprints by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var preview by remember { mutableStateOf<Backup.Preview?>(null) }
    var canUndo by remember { mutableStateOf(backup.canUndoSettings) }
    var found by remember { mutableStateOf<List<Backup.Found>>(emptyList()) }
    var showAllFound by remember { mutableStateOf(false) }
    // Look again after each export or import, so the list stays current.
    androidx.compose.runtime.LaunchedEffect(busy, preview) { if (busy == null && preview == null) found = backup.findBackups() }

    val options = Backup.ExportOptions(
        settings = what != What.Folders,
        folderIds = if (what == What.Settings) emptySet() else chosen,
        fingerprints = fingerprints,
    )
    val kind = when {
        what == What.Settings -> "settings"
        what == What.Folders && chosen.size == 1 -> folders.firstOrNull { it.id in chosen }?.name?.replace(Regex("[^A-Za-z0-9]+"), "-") ?: "folders"
        what == What.Folders -> "folders"
        else -> "backup"
    }

    suspend fun buildText(): String {
        busy = if (fingerprints && options.folderIds.isNotEmpty()) "Fingerprinting files…" else "Preparing…"
        progress = 0f
        return backup.build(options) { done, total -> progress = if (total == 0) 0f else done.toFloat() / total }
            .also { busy = null }
    }

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = backup.write(uri, buildText())
            app.haptics.confirm()
            snackbar.showSnackbar(if (ok) "Backup saved" else "Couldn't save the backup there")
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val p = backup.read(uri)
            if (p == null) snackbar.showSnackbar("That isn't a DocShelf backup") else preview = p
        }
    }

    // Opened from "Open with DocShelf": read that file and show its import preview right away.
    androidx.compose.runtime.LaunchedEffect(importUri) {
        val uri = importUri?.let(android.net.Uri::parse) ?: return@LaunchedEffect
        val p = backup.read(uri)
        if (p == null) snackbar.showSnackbar("That file isn't a DocShelf backup") else preview = p
    }

    val canExport = what == What.Settings || chosen.isNotEmpty()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Backup & sharing") },
                subtitle = { Text("Settings and folders, in one small file") },
                navigationIcon = {
                    IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header("Export") }
            item {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Same connected buttons as the sort bar: the pressed one widens, its neighbours give way.
                        androidx.compose.material3.ButtonGroup(
                            overflowIndicator = { menuState -> androidx.compose.material3.ButtonGroupDefaults.OverflowIndicator(menuState) },
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(androidx.compose.material3.ButtonGroupDefaults.ConnectedSpaceBetween),
                        ) {
                            What.entries.forEachIndexed { i, w ->
                                customItem(
                                    buttonGroupContent = {
                                        val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                        androidx.compose.material3.ToggleButton(
                                            checked = what == w,
                                            onCheckedChange = { app.haptics.tabSwitch(); what = w },
                                            interactionSource = interaction,
                                            contentPadding = PaddingValues(horizontal = 6.dp),
                                            shapes = when (i) {
                                                0 -> androidx.compose.material3.ButtonGroupDefaults.connectedLeadingButtonShapes()
                                                What.entries.lastIndex -> androidx.compose.material3.ButtonGroupDefaults.connectedTrailingButtonShapes()
                                                else -> androidx.compose.material3.ButtonGroupDefaults.connectedMiddleButtonShapes()
                                            },
                                            modifier = Modifier.weight(1f).animateWidth(interaction),
                                        ) { Text(w.label, maxLines = 1) }
                                    },
                                    menuContent = {},
                                )
                            }
                        }
                        Text(
                            when (what) {
                                What.All -> "Your preferences, app icon, gestures and the folders you tick below."
                                What.Settings -> "Only your preferences: theme, colours, gestures, swipes, haptics and more. No folders."
                                What.Folders -> "Only the folders you tick. Perfect for sharing with a friend who has the same subjects."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (what != What.Settings) {
                item {
                    Card {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Folders (${chosen.size} of ${folders.size})", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                TextButton(
                                    onClick = { app.haptics.menuAction(); chosen = if (chosen.size == folders.size) emptySet() else folders.map { it.id }.toSet() },
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(if (chosen.size == folders.size) "None" else "All") }
                            }
                            if (folders.isEmpty()) {
                                Text("You have no folders yet.", modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            folders.forEach { f ->
                                val on = f.id in chosen
                                com.docshelf.app.ui.components.SettingsItem(
                                    headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(if (f.isSmart) f.keywords.joinToString(", ") else "Folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    leadingContent = { Icon(painterResource(pinIconRes(f.pinIcon)), contentDescription = null) },
                                    trailingContent = { Checkbox(checked = on, onCheckedChange = { app.haptics.tabSwitch(); chosen = if (it) chosen + f.id else chosen - f.id }) },
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                    modifier = Modifier.clickable { app.haptics.tabSwitch(); chosen = if (on) chosen - f.id else chosen + f.id },
                                )
                            }
                            com.docshelf.app.ui.components.SettingsItem(
                                headlineContent = { Text("Include file fingerprints", style = MaterialTheme.typography.titleMedium) },
                                supportingContent = {
                                    Text("Lets the other phone find these exact files, even if they're named differently there. Only a fingerprint of each file is saved, never the file itself.")
                                },
                                leadingContent = { Icon(painterResource(R.drawable.ic_label), contentDescription = null) },
                                trailingContent = { Switch(checked = fingerprints, onCheckedChange = { app.haptics.menuAction(); fingerprints = it }) },
                                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                modifier = Modifier.clickable { app.haptics.menuAction(); fingerprints = !fingerprints },
                            )
                        }
                    }
                }
            }
            item {
                // Material 3 expressive pair: the button you press grows, the other one shrinks.
                androidx.compose.material3.ButtonGroup(
                    overflowIndicator = { menuState -> androidx.compose.material3.ButtonGroupDefaults.OverflowIndicator(menuState) },
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    customItem(
                        buttonGroupContent = {
                            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            Button(
                                onClick = { app.haptics.menuAction(); saveLauncher.launch(Backup.fileName(kind)) },
                                enabled = canExport && busy == null,
                                shapes = ButtonDefaults.shapes(),
                                interactionSource = interaction,
                                modifier = Modifier.weight(1f).animateWidth(interaction),
                            ) {
                                Icon(painterResource(R.drawable.ic_backup), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Save to file", maxLines = 1)
                            }
                        },
                        menuContent = {},
                    )
                    customItem(
                        buttonGroupContent = {
                            val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                            FilledTonalButton(
                                onClick = {
                                    app.haptics.menuAction()
                                    scope.launch {
                                        val file = backup.shareFile(buildText(), Backup.fileName(kind))
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                                        val send = Intent(Intent.ACTION_SEND)
                                            .setType("application/json")
                                            .putExtra(Intent.EXTRA_STREAM, uri)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        runCatching { context.startActivity(Intent.createChooser(send, "Share DocShelf backup")) }
                                    }
                                },
                                enabled = canExport && busy == null,
                                shapes = ButtonDefaults.shapes(),
                                interactionSource = interaction,
                                modifier = Modifier.weight(1f).animateWidth(interaction),
                            ) {
                                Icon(painterResource(R.drawable.ic_share), contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Share", maxLines = 1)
                            }
                        },
                        menuContent = {},
                    )
                }
            }
            busy?.let { label ->
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }

            item { Header("Import") }
            // Backups already on this phone (also your backup history): one tap to import.
            if (found.isNotEmpty()) {
                item {
                    Card {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(
                                "Found on this phone",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 4.dp),
                            )
                            found.take(if (showAllFound) found.size else 4).forEach { f ->
                                com.docshelf.app.ui.components.SettingsItem(
                                    headlineContent = { Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = {
                                        Text(
                                            android.text.format.DateUtils.getRelativeTimeSpanString(f.modifiedMillis).toString() +
                                                " · " + android.text.format.Formatter.formatShortFileSize(context, f.sizeBytes),
                                        )
                                    },
                                    leadingContent = { Icon(painterResource(R.drawable.ic_history), contentDescription = null) },
                                    trailingContent = { Text("Import", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge) },
                                    modifier = Modifier.clickable {
                                        app.haptics.menuAction()
                                        scope.launch {
                                            val p = backup.read(f.uri)
                                            if (p == null) snackbar.showSnackbar("That file isn't a DocShelf backup") else preview = p
                                        }
                                    },
                                )
                            }
                            if (found.size > 4) {
                                TextButton(
                                    onClick = { app.haptics.menuAction(); showAllFound = !showAllFound },
                                    shapes = ButtonDefaults.shapes(),
                                    modifier = Modifier.padding(start = 8.dp),
                                ) { Text(if (showAllFound) "Show fewer" else "Show all ${found.size}") }
                            }
                        }
                    }
                }
            }
            item {
                Card {
                    Column {
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Choose a file…", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text("Pick a backup file from anywhere. You'll see what's inside before anything changes.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.clickable(enabled = busy == null) { openLauncher.launch(arrayOf("*/*")) },
                        )
                        val imported = folders.count { it.importedFrom != null }
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Remove imported folders", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text(if (imported == 0) "No imported folders right now." else "$imported ${if (imported == 1) "folder" else "folders"} came from backups. Your own folders stay.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.clickable(enabled = imported > 0) {
                                val n = app.shelf.removeImported()
                                app.haptics.confirm()
                                scope.launch { snackbar.showSnackbar("Removed $n imported ${if (n == 1) "folder" else "folders"}") }
                            },
                        )
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Undo last import", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text(if (canUndo) "Put your settings and folders back the way they were before you imported." else "Nothing to undo.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_history), contentDescription = null) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier.clickable(enabled = canUndo) {
                                scope.launch {
                                    val ok = backup.undoSettings()
                                    canUndo = backup.canUndoSettings
                                    app.haptics.confirm()
                                    snackbar.showSnackbar(if (ok) "Restored how things were before the import" else "Couldn't undo everything")
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    preview?.let { p ->
        ImportPreviewDialog(p) { message ->
            preview = null
            canUndo = backup.canUndoSettings
            if (message != null) scope.launch { snackbar.showSnackbar(message) }
        }
    }
}

/**
 * "Import backup": what's inside, what to apply, add or replace. Used on the Backup page and,
 * for a file opened with DocShelf from another app, on top of whatever screen is showing.
 * [onClose] gets the result message, or null when cancelled.
 */
@Composable
fun ImportPreviewDialog(p: Backup.Preview, onClose: (String?) -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as DocShelfApp
    val backup = remember { context.backup }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var useSettings by remember(p) { mutableStateOf(p.hasSettings) }
    var useFolders by remember(p) { mutableStateOf(p.folders.isNotEmpty()) }
    var replace by remember(p) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (busy == null) onClose(null) },
        icon = { Icon(painterResource(R.drawable.ic_backup), contentDescription = null) },
        title = { Text("Import backup") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (p.tooNew) {
                    Text(
                        "This backup is from a newer DocShelf. Everything this version understands will be imported.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                if (p.hasSettings) {
                    CheckRow("Settings", "Replaces your preferences. You can undo this.", useSettings) { useSettings = it }
                }
                if (p.folders.isNotEmpty()) {
                    CheckRow(
                        "${p.folders.size} ${if (p.folders.size == 1) "folder" else "folders"}",
                        p.folders.joinToString(", ") + if (p.fileCount > 0) " · ${p.fileCount} file fingerprints" else "",
                        useFolders,
                    ) { useFolders = it }
                    if (useFolders) {
                        RadioRow("Add to my folders", !replace) { replace = false }
                        RadioRow("Replace my folders (you can undo this)", replace) { replace = true }
                    }
                }
                busy?.let {
                    Text(it, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
                    LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    app.haptics.menuAction()
                    scope.launch {
                        busy = if (useFolders && p.fileCount > 0) "Finding matching files…" else "Importing…"
                        progress = 0f
                        val r = backup.import(p, useSettings, useFolders, replace) { done, total ->
                            progress = if (total == 0) 0f else done.toFloat() / total
                        }
                        busy = null
                        app.haptics.confirm()
                        onClose(
                            buildList {
                                if (r.settings) add("Settings imported")
                                if (useFolders) add("${r.folders} ${if (r.folders == 1) "folder" else "folders"}" + if (r.filesTotal > 0) ", ${r.filesMatched} of ${r.filesTotal} files found" else "")
                            }.joinToString(" · ").ifEmpty { "Nothing imported" },
                        )
                    }
                },
                enabled = busy == null && (useSettings || useFolders),
                shapes = ButtonDefaults.shapes(),
            ) { Text("Import") }
        },
        dismissButton = {
            TextButton(onClick = { app.haptics.menuAction(); onClose(null) }, enabled = busy == null, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
        },
    )
}

@Composable
private fun Header(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp),
    )
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, content = content)
}

@Composable
private fun CheckRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = (LocalContext.current.applicationContext as DocShelfApp).haptics
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { haptics.tabSwitch(); onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { haptics.tabSwitch(); onChange(it) })
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val haptics = (LocalContext.current.applicationContext as DocShelfApp).haptics
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp).clip(RoundedCornerShape(12.dp)).clickable { haptics.tabSwitch(); onClick() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = { haptics.tabSwitch(); onClick() })
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
