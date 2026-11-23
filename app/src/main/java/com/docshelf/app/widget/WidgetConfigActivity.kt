package com.docshelf.app.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.docshelf.app.DocShelfApp
import com.docshelf.app.R
import com.docshelf.app.ui.home.pinIconRes
import com.docshelf.app.ui.theme.DocShelfTheme
import com.docshelf.app.ui.theme.isAppInDarkTheme

/** Shown when the widget is added (and on long-press → reconfigure): what should it list? */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // Backing out cancels adding the widget.
        setResult(Activity.RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val app = application as DocShelfApp
        val themeMode = app.settings.value.themeMode
        val colorSource = app.settings.value.colorSource
        val folders = app.shelf.data.value.folders
        val current = WidgetPrefs.source(this, widgetId)

        fun choose(source: String) {
            WidgetPrefs.setSource(this, widgetId, source)
            DocShelfWidget.refreshAll(this)
            setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }

        setContent {
            DocShelfTheme(darkTheme = isAppInDarkTheme(themeMode), colorSource = colorSource) {
                Box(Modifier.fillMaxSize().clickable { finish() }, contentAlignment = Alignment.BottomCenter) {
                    Surface(
                        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clickable(enabled = false) {},
                    ) {
                        Column(Modifier.navigationBarsPadding().padding(vertical = 20.dp)) {
                            Text(
                                "What should this widget show?",
                                style = MaterialTheme.typography.headlineSmall,
                                modifier = Modifier.padding(horizontal = 24.dp),
                            )
                            Text(
                                "You can change it later: press and hold the widget and choose its settings.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 8.dp),
                            )
                            LazyColumn(Modifier.heightIn(max = 420.dp)) {
                                item { Row("Recent", "Files you opened lately, then the newest", R.drawable.ic_history, current == "recent") { choose("recent") } }
                                item { Row("Starred", "Your starred files", R.drawable.ic_star, current == "starred") { choose("starred") } }
                                items(folders, key = { it.id }) { f ->
                                    Row(f.name, if (f.isSmart) f.keywords.joinToString(", ") else "Folder", pinIconRes(f.pinIcon), current == "folder:${f.id}") {
                                        choose("folder:${f.id}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Row(title: String, subtitle: String, icon: Int, selected: Boolean, onClick: () -> Unit) {
        ListItem(
            headlineContent = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            supportingContent = { Text(subtitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingContent = { Icon(painterResource(icon), contentDescription = null) },
            trailingContent = if (selected) ({ Icon(painterResource(R.drawable.ic_check), contentDescription = "Current") }) else null,
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.padding(horizontal = 8.dp).clickable(onClick = onClick),
        )
    }
}
