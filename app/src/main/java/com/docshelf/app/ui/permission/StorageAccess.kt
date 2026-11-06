package com.docshelf.app.ui.permission

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

enum class StorageAccessStatus {
    Granted,

    /** Android 11+: the user must turn on "All files access" in system settings. */
    NeedsAllFilesAccess,

    /** Android 8–10: not asked yet in this session. */
    NotRequested,

    /** Android 8–10: denied once; we may ask again. */
    Denied,

    /** Android 8–10: denied with "Don't ask again"; only system settings can grant it. */
    PermanentlyDenied,
}

@Stable
class StorageAccessState internal constructor(
    status: StorageAccessStatus,
    private val onRequest: () -> Unit,
) {
    var status by mutableStateOf(status)
        internal set

    val isGranted get() = status == StorageAccessStatus.Granted

    /** Asks for the permission, or opens the right system settings screen. */
    fun request() = onRequest()
}

/** Tracks storage access and re-checks it every time the screen resumes. */
@Composable
fun rememberStorageAccessState(): StorageAccessState {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var asked by rememberSaveable { mutableStateOf(false) }

    lateinit var state: StorageAccessState
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        asked = true
        state.status = computeStatus(context, activity, asked)
    }
    state = remember {
        StorageAccessState(computeStatus(context, activity, asked)) {
            when (state.status) {
                StorageAccessStatus.Granted -> Unit
                StorageAccessStatus.NeedsAllFilesAccess -> openAllFilesAccessSettings(context)
                StorageAccessStatus.PermanentlyDenied -> openAppDetailsSettings(context)
                StorageAccessStatus.NotRequested, StorageAccessStatus.Denied ->
                    launcher.launch(LEGACY_PERMISSIONS)
            }
        }
    }

    LifecycleResumeEffect(Unit) {
        state.status = computeStatus(context, activity, asked)
        onPauseOrDispose { }
    }
    return state
}

/** Android 8–10: read to list documents, write to rename and delete them. */
private val LEGACY_PERMISSIONS = arrayOf(
    Manifest.permission.READ_EXTERNAL_STORAGE,
    Manifest.permission.WRITE_EXTERNAL_STORAGE,
)

private fun computeStatus(context: Context, activity: Activity?, asked: Boolean): StorageAccessStatus {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        return if (Environment.isExternalStorageManager()) {
            StorageAccessStatus.Granted
        } else {
            StorageAccessStatus.NeedsAllFilesAccess
        }
    }
    val missing = LEGACY_PERMISSIONS.filter {
        ContextCompat.checkSelfPermission(context, it) != PackageManager.PERMISSION_GRANTED
    }
    if (missing.isEmpty()) return StorageAccessStatus.Granted
    if (!asked) return StorageAccessStatus.NotRequested
    val canAskAgain = missing.all { activity?.shouldShowRequestPermissionRationale(it) ?: true }
    return if (canAskAgain) StorageAccessStatus.Denied else StorageAccessStatus.PermanentlyDenied
}

private fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val forThisApp = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.fromParts("package", context.packageName, null),
    )
    try {
        context.startActivity(forThisApp)
    } catch (_: ActivityNotFoundException) {
        // Some devices only offer the general list of apps.
        context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
    }
}

private fun openAppDetailsSettings(context: Context) {
    context.startActivity(
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ),
    )
}
