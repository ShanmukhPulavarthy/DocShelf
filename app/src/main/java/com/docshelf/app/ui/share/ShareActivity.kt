package com.docshelf.app.ui.share

import android.Manifest
import android.content.ContentUris
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.docshelf.app.DocShelfApp
import com.docshelf.app.R
import com.docshelf.app.ui.home.pinIconRes
import com.docshelf.app.ui.theme.DocShelfTheme
import com.docshelf.app.ui.theme.isAppInDarkTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/**
 * Share → "Save to DocShelf". Copies the shared files into Documents/DocShelf (so they are real
 * files every app can see) and optionally adds them to one of your folders.
 */
class ShareActivity : ComponentActivity() {
    private val app get() = application as DocShelfApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = sharedUris(intent)
        if (uris.isEmpty()) {
            Toast.makeText(this, "There's no file to save here.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        if (!canWrite()) {
            Toast.makeText(this, "Open DocShelf once and allow file access, then share again.", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val names = uris.map { displayName(it) }
        val themeMode = app.settings.value.themeMode
        val colorSource = app.settings.value.colorSource
        val folders = app.shelf.data.value.folders
        setContent {
            val dark = isAppInDarkTheme(themeMode)
            DocShelfTheme(darkTheme = dark, colorSource = colorSource) {
                var folderId by remember { mutableStateOf<String?>(null) }
                var folderList by remember { mutableStateOf(folders) }
                var newName by remember { mutableStateOf<String?>(null) }
                var saving by remember { mutableStateOf(false) }
                val scope = rememberCoroutineScope()
                Box(
                    Modifier.fillMaxSize().clickable(enabled = !saving) { finish() },
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clickable(enabled = false) {},
                    ) {
                        Column(Modifier.navigationBarsPadding().padding(20.dp)) {
                            Text("Save to DocShelf", style = MaterialTheme.typography.headlineSmall)
                            Text(
                                if (names.size == 1) names[0] else "${names.size} files",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Text(
                                "Saved in Documents › DocShelf. Add to a folder:",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                            )
                            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                                item { FolderRow(null, "No folder", R.drawable.ic_close, folderId == null) { folderId = null } }
                                // Make a folder right here, without leaving this sheet.
                                item {
                                    if (newName == null) {
                                        FolderRow("new", "New folder…", R.drawable.ic_create_new_folder, false) {
                                            app.haptics.menuAction()
                                            newName = ""
                                        }
                                    } else {
                                        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            androidx.compose.material3.OutlinedTextField(
                                                value = newName.orEmpty(),
                                                onValueChange = { newName = it },
                                                placeholder = { Text("Folder name") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(16.dp),
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(
                                                onClick = {
                                                    val name = newName.orEmpty().trim()
                                                    if (name.isNotEmpty()) {
                                                        app.haptics.confirm()
                                                        val created = app.shelf.createFolder(name, emptyList())
                                                        folderList = folderList + created
                                                        folderId = created.id
                                                        newName = null
                                                    }
                                                },
                                                shapes = ButtonDefaults.shapes(),
                                            ) { Text("Create") }
                                        }
                                    }
                                }
                                items(folderList, key = { it.id }) { f ->
                                    FolderRow(f.id, f.name, pinIconRes(f.pinIcon), folderId == f.id) { folderId = f.id }
                                }
                            }
                            Row(
                                Modifier.fillMaxWidth().padding(top = 12.dp),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(onClick = { finish() }, enabled = !saving, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
                                Button(
                                    onClick = {
                                        saving = true
                                        scope.launch {
                                            val saved = save(uris, names, folderId)
                                            Toast.makeText(
                                                this@ShareActivity,
                                                if (saved == uris.size) "Saved to DocShelf" else "Saved $saved of ${uris.size} files",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            finish()
                                        }
                                    },
                                    enabled = !saving,
                                    shapes = ButtonDefaults.shapes(),
                                ) { Text(if (saving) "Saving…" else "Save") }
                            }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun FolderRow(id: String?, name: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
        ListItem(
            headlineContent = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { Icon(painterResource(icon), contentDescription = null) },
            trailingContent = { RadioButton(selected = selected, onClick = onClick) },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.clickable(onClick = onClick),
        )
    }

    private fun sharedUris(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }

    private fun canWrite(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    private fun displayName(uri: Uri): String {
        val fromProvider = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        return (fromProvider ?: uri.lastPathSegment ?: "Shared file").replace('/', '_')
    }

    /** Copies each file (never overwriting), scans it into MediaStore and files it. */
    private suspend fun save(uris: List<Uri>, names: List<String>, folderId: String?): Int = withContext(Dispatchers.IO) {
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "DocShelf")
        dir.mkdirs()
        var saved = 0
        uris.forEachIndexed { i, uri ->
            val target = uniqueFile(dir, names[i])
            val ok = runCatching {
                contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
            }.isSuccess
            if (!ok) {
                target.delete()
                return@forEachIndexed
            }
            saved++
            val scanned = scan(target)
            if (folderId != null && scanned != null) {
                runCatching { app.shelf.setInFolder(folderId, ContentUris.parseId(scanned), true) }
            }
        }
        saved
    }

    private fun uniqueFile(dir: File, name: String): File {
        var file = File(dir, name)
        val base = name.substringBeforeLast('.', name)
        val ext = name.substringAfterLast('.', "").let { if (it.isEmpty() || it == name) "" else ".$it" }
        var n = 2
        while (file.exists()) file = File(dir, "$base ($n)$ext").also { n++ }
        return file
    }

    private suspend fun scan(file: File): Uri? = suspendCancellableCoroutine { cont ->
        MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), null) { _, uri -> cont.resume(uri) }
    }
}
