package com.docshelf.app.ui.permission

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.docshelf.app.R
import com.docshelf.app.ui.components.EmptyState

/** Expressive explanation shown until DocShelf can read documents. */
@Composable
fun PermissionContent(status: StorageAccessStatus, onRequest: () -> Unit, modifier: Modifier = Modifier) {
    val (headline, supporting, button) = when (status) {
        StorageAccessStatus.NeedsAllFilesAccess -> Triple(
            "Allow access to your documents",
            "DocShelf lists the PDFs and Office files on this phone. Android only lets it see " +
                "files made by other apps with \"All files access\". DocShelf never changes, " +
                "uploads or deletes anything.",
            "Open settings",
        )
        StorageAccessStatus.PermanentlyDenied -> Triple(
            "Storage permission is off",
            "Permission was denied and Android won't ask again. Open DocShelf's app settings, " +
                "tap Permissions and allow Storage.",
            "Open app settings",
        )
        StorageAccessStatus.Denied -> Triple(
            "DocShelf needs storage access",
            "Without it DocShelf can't find any documents. It only reads file names and " +
                "details, and never changes your files.",
            "Try again",
        )
        else -> Triple(
            "Allow access to your documents",
            "DocShelf needs permission to read storage so it can list the documents on " +
                "this phone. It never changes, uploads or deletes anything.",
            "Allow access",
        )
    }
    Box(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        EmptyState(
            icon = R.drawable.ic_folder_lock,
            headline = headline,
            supporting = supporting,
            action = {
                Button(
                    onClick = onRequest,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight),
                    contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
                ) {
                    Text(button, style = MaterialTheme.typography.titleMedium)
                }
            },
        )
    }
}
