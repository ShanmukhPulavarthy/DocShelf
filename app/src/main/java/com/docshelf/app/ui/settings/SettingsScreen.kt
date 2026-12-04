package com.docshelf.app.ui.settings

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.docshelf.app.BuildConfig
import com.docshelf.app.R
import com.docshelf.app.domain.ShakeAction
import com.docshelf.app.domain.SwipeAction
import com.docshelf.app.domain.SwipeAreas
import com.docshelf.app.domain.DocumentSwipeActions
import androidx.compose.material3.Slider
import com.docshelf.app.data.AppIcon
import com.docshelf.app.data.AppIconManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.docshelf.app.domain.Changelog
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.FilledTonalButton
import com.docshelf.app.domain.DocTab
import com.docshelf.app.domain.DocType
import com.docshelf.app.ui.theme.iconRes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.border
import androidx.compose.ui.res.colorResource
import com.docshelf.app.domain.ThemeMode
import com.docshelf.app.ui.home.iconRes
import androidx.compose.foundation.clickable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.DpOffset
import com.docshelf.app.haptics.HapticsSource
import com.docshelf.app.ui.components.MorphShape

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenWhatsNew: () -> Unit,
    onOpenFeatures: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenCleaner: () -> Unit,
    viewModel: SettingsViewModel = viewModel(factory = SettingsViewModel.Factory),
) {
    val tick = rememberTick()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val appIcon by viewModel.appIcon.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            viewModel.onBack()
                            onBack()
                        },
                        shapes = IconButtonDefaults.shapes(),
                    ) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = "Back")
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // After an icon-style change: a card that waits here until the shortcuts are back.
            item {
                val context = LocalContext.current
                var pending by remember { mutableStateOf(com.docshelf.app.data.Shortcuts.restorePending(context)) }
                var list by remember { mutableStateOf<List<com.docshelf.app.data.Shortcuts.Pinned>?>(null) }
                if (pending) {
                    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Restore your home-screen shortcuts", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text("Changing the icon style removed them. Tap to add them back.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_add_home), contentDescription = null) },
                            trailingContent = {
                                IconButton(onClick = {
                                    tick()
                                    com.docshelf.app.data.Shortcuts.setRestorePending(context, false)
                                    pending = false
                                }, shapes = IconButtonDefaults.shapes()) { Icon(painterResource(R.drawable.ic_close), contentDescription = "Dismiss") }
                            },
                            modifier = Modifier.clickable {
                                tick()
                                list = com.docshelf.app.data.Shortcuts.remembered(context)
                            },
                        )
                    }
                }
                list?.let { items ->
                    AlertDialog(
                        onDismissRequest = { list = null },
                        icon = { Icon(painterResource(R.drawable.ic_add_home), contentDescription = null) },
                        title = { Text("Restore shortcuts") },
                        text = {
                            Column {
                                Text(
                                    "Tap Add for each shortcut you want back. Your launcher asks you to confirm each one.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 8.dp),
                                )
                                if (items.isEmpty()) Text("All done.", style = MaterialTheme.typography.bodyLarge)
                                items.forEach { p ->
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                        Text(p.label, style = MaterialTheme.typography.bodyLarge, maxLines = 1, modifier = Modifier.weight(1f))
                                        TextButton(onClick = {
                                            tick()
                                            com.docshelf.app.data.Shortcuts.restore(context, p)
                                            list = items - p
                                        }, shapes = ButtonDefaults.shapes()) { Text("Add") }
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            Button(onClick = {
                                tick()
                                if (items.isEmpty()) {
                                    com.docshelf.app.data.Shortcuts.setRestorePending(context, false)
                                    pending = false
                                }
                                list = null
                            }, shapes = ButtonDefaults.shapes()) { Text("Done") }
                        },
                    )
                }
            }
            item { SectionHeader("Appearance") }
            item {
                ThemeOptions(selected = settings.themeMode, onSelect = viewModel::selectTheme)
            }
            item {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Floating sort buttons", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text("Show the sort buttons on a raised pill instead of the classic row.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_sort), contentDescription = null) },
                            trailingContent = { Switch(checked = settings.floatingSort, onCheckedChange = viewModel::setFloatingSort) },
                            modifier = Modifier.clickable { viewModel.setFloatingSort(!settings.floatingSort) },
                        )
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Same sort everywhere", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = {
                                Text(
                                    if (settings.universalSort) "One sort for every tab and folder." else "Each tab and folder remembers its own sort.",
                                )
                            },
                            leadingContent = { Icon(painterResource(R.drawable.ic_sort), contentDescription = null) },
                            trailingContent = { Switch(checked = settings.universalSort, onCheckedChange = viewModel::setUniversalSort) },
                            modifier = Modifier.clickable { viewModel.setUniversalSort(!settings.universalSort) },
                        )
                        ChoiceRow(
                            icon = R.drawable.ic_auto_mode,
                            title = "Wallpaper colours",
                            value = settings.colorSource,
                            options = com.docshelf.app.domain.ColorSource.entries,
                            label = { it.label },
                            note = if (com.docshelf.app.ui.theme.WallpaperScheme.systemPaletteUnreliable) {
                                "Automatic uses DocShelf's own palette on this phone, because its system palette ignores the wallpaper."
                            } else {
                                "Automatic uses Android's palette on this phone, the same one other apps use."
                            },
                            onOpen = viewModel::onMenuOpen,
                            onSelect = viewModel::setColorSource,
                        )
                    }
                }
            }
            item { SectionHeader("Home screen") }
            item {
                HomeScreenSettings(
                    defaultTab = settings.defaultTab,
                    allDocsTypes = settings.allDocsTypes,
                    onOpen = viewModel::onMenuOpen,
                    onDefaultTab = viewModel::setDefaultTab,
                    onAllDocsTypes = viewModel::setAllDocsTypes,
                    searchOnStart = settings.searchOnStart,
                    onSearchOnStart = viewModel::setSearchOnStart,
                    pdfThumbnails = settings.pdfThumbnails,
                    onPdfThumbnails = viewModel::setPdfThumbnails,
                    randomFont = settings.randomFont,
                    onRandomFont = viewModel::setRandomFont,
                    showAllTypes = settings.showAllTypes,
                    onShowAllTypes = viewModel::setShowAllTypes,
                )
            }
            item { SectionHeader("App icon") }
            item {
                // Android removes home-screen shortcuts when the icon style changes (they belong to
                // the old launcher entry). Warn first, then offer to add them back.
                val context = LocalContext.current
                var pendingIcon by remember { mutableStateOf<AppIcon?>(null) }
                AppIconPicker(selected = appIcon, onSelect = { icon ->
                    val saved = com.docshelf.app.data.Shortcuts.remembered(context)
                    if (saved.isEmpty()) viewModel.setAppIcon(icon) else pendingIcon = icon
                })
                pendingIcon?.let { icon ->
                    val n = com.docshelf.app.data.Shortcuts.remembered(context).size
                    AlertDialog(
                        onDismissRequest = { pendingIcon = null },
                        icon = { Icon(painterResource(R.drawable.ic_add_home), contentDescription = null) },
                        title = { Text("Change the icon style?") },
                        text = {
                            Text(
                                "Android removes home-screen shortcuts when an app's icon style changes, so your " +
                                    "$n DocShelf ${if (n == 1) "shortcut" else "shortcuts"} will disappear. You can add them back right after.",
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                tick()
                                pendingIcon = null
                                // Remember to offer the restore: the launcher may send you home
                                // while it swaps the icon, so a card waits here in Settings.
                                com.docshelf.app.data.Shortcuts.setRestorePending(context, true)
                                viewModel.setAppIcon(icon)
                            }, shapes = ButtonDefaults.shapes()) { Text("Change") }
                        },
                        dismissButton = {
                            TextButton(onClick = { tick(); pendingIcon = null }, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
                        },
                    )
                }
            }
            item { SectionHeader("Feedback") }
            item {
                // Compatible mode re-resolves the effects, so read the source again when it changes.
                val compat = settings.compatibleHaptics
                val source = remember(compat) { viewModel.hapticsSource }
                val supported = source != HapticsSource.None
                HapticsSetting(
                    source = source,
                    supported = supported,
                    checked = settings.hapticsEnabled && supported,
                    onCheckedChange = viewModel::setHapticsEnabled,
                )
            }
            item { SectionHeader("Swipe on a file") }
            item {
                SwipeSettings(
                    right = settings.swipeRight,
                    left = settings.swipeLeft,
                    options = DocumentSwipeActions,
                    onOpen = viewModel::onMenuOpen,
                    onChange = viewModel::setSwipe,
                )
            }
            item { SectionHeader("Swipe on an APK") }
            item {
                SwipeSettings(
                    right = settings.apkSwipeRight,
                    left = settings.apkSwipeLeft,
                    options = SwipeAction.entries,
                    onOpen = viewModel::onMenuOpen,
                    onChange = viewModel::setApkSwipe,
                )
            }
            item { SectionHeader("Gestures") }
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        val twoFingers = settings.dragSelect != com.docshelf.app.domain.DragSelect.Off
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Select with two fingers", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text("Put two fingers on a file and slide to select many at once. Start on a selected file to unselect.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_select_all), contentDescription = null) },
                            trailingContent = {
                                Switch(checked = twoFingers, onCheckedChange = {
                                    viewModel.setDragSelect(if (it) com.docshelf.app.domain.DragSelect.TwoFingers else com.docshelf.app.domain.DragSelect.Off)
                                })
                            },
                            modifier = Modifier.clickable {
                                viewModel.setDragSelect(if (twoFingers) com.docshelf.app.domain.DragSelect.Off else com.docshelf.app.domain.DragSelect.TwoFingers)
                            },
                        )
                        ChoiceRow(
                            icon = R.drawable.ic_vibration,
                            title = "Shake with files selected",
                            value = settings.shakeAction,
                            options = ShakeAction.entries,
                            label = { it.label },
                            note = "Works only while files are selected; the motion sensor stays off the rest of the time.",
                            onOpen = viewModel::onMenuOpen,
                            onSelect = viewModel::setShakeAction,
                        )
                    }
                }
            }
            item { SectionHeader("Swipe areas") }
            item {
                SwipeAreaSettings(
                    areas = settings.swipeAreas,
                    onToggle = viewModel::onToggle,
                    onStep = viewModel::onSliderStep,
                    onChange = viewModel::setSwipeAreas,
                )
            }
            item { SectionHeader("Files") }
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    com.docshelf.app.ui.components.SettingsItem(
                        headlineContent = { Text("Recently deleted", style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text("Bring back anything deleted in the last 30 days.") },
                        leadingContent = { Icon(painterResource(R.drawable.ic_delete), contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable {
                            viewModel.onMenuOpen()
                            onOpenTrash()
                        },
                    )
                }
            }
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    com.docshelf.app.ui.components.SettingsItem(
                        headlineContent = { Text("Document cleaner", style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text("Find duplicate files and free up space.") },
                        leadingContent = { Icon(painterResource(R.drawable.ic_cleaner), contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable {
                            viewModel.onMenuOpen()
                            onOpenCleaner()
                        },
                    )
                }
            }
            item { SectionHeader("Backup & sharing") }
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    com.docshelf.app.ui.components.SettingsItem(
                        headlineContent = { Text("Backup & sharing", style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text("Save your settings and folders, restore them, or send folders to a friend.") },
                        leadingContent = { Icon(painterResource(R.drawable.ic_backup), contentDescription = null) },
                        trailingContent = { Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable {
                            viewModel.onMenuOpen()
                            onOpenBackup()
                        },
                    )
                }
            }
            item { SectionHeader("Discover") }
            item {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                  Column(Modifier.padding(vertical = 6.dp)) {
                    com.docshelf.app.ui.components.SettingsItem(
                        headlineContent = { Text("Features", style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text("Everything DocShelf can do, in one place.") },
                        leadingContent = { Icon(painterResource(R.drawable.ic_sparkle), contentDescription = null, tint = MaterialTheme.colorScheme.tertiary) },
                        trailingContent = { Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable {
                            viewModel.onMenuOpen()
                            onOpenFeatures()
                        },
                    )
                    com.docshelf.app.ui.components.SettingsItem(
                        headlineContent = { Text("What's new", style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text("See what changed in version ${Changelog.first().version} and earlier.") },
                        leadingContent = { Icon(painterResource(R.drawable.ic_star), contentDescription = null) },
                        trailingContent = { Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable {
                            viewModel.onMenuOpen()
                            onOpenWhatsNew()
                        },
                    )
                    com.docshelf.app.ui.components.SettingsItem(
                        headlineContent = { Text("Show What's new after updates", style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text("A short summary of the highlights the first time you open a new version.") },
                        leadingContent = { Icon(painterResource(R.drawable.ic_star), contentDescription = null) },
                        trailingContent = { Switch(checked = settings.whatsNewPopup, onCheckedChange = viewModel::setWhatsNewPopup) },
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        modifier = Modifier.clickable { viewModel.setWhatsNewPopup(!settings.whatsNewPopup) },
                    )
                  }
                }
            }
            item { SectionHeader("Contact") }
            item {
                val context = LocalContext.current
                fun mail(subject: String, body: String) {
                    viewModel.onMenuOpen()
                    val info = "\n\n—\nDocShelf ${BuildConfig.VERSION_NAME} · ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}"
                    val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:"))
                        .putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(FEEDBACK_EMAIL))
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, subject)
                        .putExtra(android.content.Intent.EXTRA_TEXT, body + info)
                    runCatching { context.startActivity(android.content.Intent.createChooser(intent, "Send with")) }
                }
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Report a bug", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text("Something not working? An email opens with your phone's details filled in.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_info), contentDescription = null) },
                            trailingContent = { Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null) },
                            modifier = Modifier.clickable {
                                mail("DocShelf bug report", "What happened:\n\nWhat I expected:\n\nSteps to repeat it:\n1. ")
                            },
                        )
                        com.docshelf.app.ui.components.SettingsItem(
                            headlineContent = { Text("Suggest a feature", style = MaterialTheme.typography.titleMedium) },
                            supportingContent = { Text("Share an idea that would make DocShelf better for you.") },
                            leadingContent = { Icon(painterResource(R.drawable.ic_pin_bulb), contentDescription = null) },
                            trailingContent = { Icon(painterResource(R.drawable.ic_arrow_forward), contentDescription = null) },
                            modifier = Modifier.clickable {
                                mail("DocShelf idea", "My idea:\n\nHow it would help me:\n")
                            },
                        )
                    }
                }
            }
            item { SectionHeader("About") }
            item { AboutCard(appIcon) }
            item {
                MadeByCard(
                    alternate = settings.altSignature,
                    onTap = viewModel::onSignatureTap,
                    onUnlocked = viewModel::onSignatureUnlocked,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 4.dp),
    )
}

private data class ThemeOption(
    val mode: ThemeMode,
    val label: String,
    @param:DrawableRes val icon: Int,
    val shape: RoundedPolygon,
)

@Composable
private fun ThemeOptions(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val options = remember {
        listOf(
            ThemeOption(ThemeMode.Light, "Light", R.drawable.ic_light_mode, MaterialShapes.Sunny),
            ThemeOption(ThemeMode.Dark, "Dark", R.drawable.ic_dark_mode, MaterialShapes.Cookie9Sided),
            ThemeOption(ThemeMode.System, "System", R.drawable.ic_auto_mode, MaterialShapes.Clover4Leaf),
            ThemeOption(ThemeMode.Black, "Black", R.drawable.ic_dark_mode, MaterialShapes.Gem),
        )
    }
    Row(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        options.forEach { option ->
            ThemeOptionCard(
                option = option,
                selected = option.mode == selected,
                onClick = { onSelect(option.mode) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemeOptionCard(
    option: ThemeOption,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = MaterialTheme.motionScheme
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.92f
            selected -> 1f
            else -> 0.96f
        },
        animationSpec = motion.fastSpatialSpec(),
        label = "cardScale",
    )
    // Icon container morphs from a circle into the option's expressive shape when selected.
    val morphProgress by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = motion.slowSpatialSpec(),
        label = "morph",
    )
    val container by animateColorAsState(
        if (selected) colors.secondaryContainer else colors.surfaceContainerLow,
        motion.defaultEffectsSpec(),
        label = "container",
    )
    val iconContainer by animateColorAsState(
        if (selected) colors.primary else colors.surfaceContainerHighest,
        motion.defaultEffectsSpec(),
        label = "iconContainer",
    )
    val iconTint by animateColorAsState(
        if (selected) colors.onPrimary else colors.onSurfaceVariant,
        motion.defaultEffectsSpec(),
        label = "iconTint",
    )
    val morph = remember(option.shape) { Morph(MaterialShapes.Circle, option.shape) }

    Surface(
        onClick = onClick,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            },
        shape = RoundedCornerShape(28.dp),
        color = container,
        interactionSource = interaction,
    ) {
        Box {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(MorphShape(morph, morphProgress))
                        .background(iconContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(option.icon),
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(30.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.Center,
                    color = if (selected) colors.onSecondaryContainer else colors.onSurface,
                    minLines = 2,
                    maxLines = 2,
                )
            }
            AnimatedVisibility(
                visible = selected,
                enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
            ) {
                Box(
                    modifier = Modifier.size(24.dp).background(colors.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = colors.onPrimary,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HapticsSetting(
    source: HapticsSource,
    supported: Boolean,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
      Column {
        com.docshelf.app.ui.components.SettingsItem(
            headlineContent = { Text("Haptic feedback", style = MaterialTheme.typography.titleMedium) },
            supportingContent = {
                Text(
                    when (source) {
                        HapticsSource.Primitives -> "Short, crisp taps as you use the app."
                        HapticsSource.TunedEffects -> "Short, crisp taps, tuned by your phone's maker."
                        HapticsSource.Mixed -> "Short, crisp taps as you use the app."
                        HapticsSource.Vibration -> "Short, light vibrations (this phone has no crisp taps)."
                        HapticsSource.None -> "This phone has no vibration motor."
                    },
                )
            },
            trailingContent = {
                Switch(
                    checked = checked,
                    onCheckedChange = onCheckedChange,
                    enabled = supported,

                )
            },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        )
      }
    }
}


@Composable
private fun AboutCard(icon: AppIcon) {
    val context = LocalContext.current
    // The real launcher icon in the chosen style (re-read when the style changes).
    val bitmap = remember(icon) {
        runCatching {
            AppIconManager(context).currentDrawable()?.toBitmap(144, 144)?.asImageBitmap()
        }.getOrNull()
    }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        com.docshelf.app.ui.components.SettingsItem(
            headlineContent = { Text("DocShelf", style = MaterialTheme.typography.titleMedium) },
            supportingContent = {
                Text("Version ${BuildConfig.VERSION_NAME}")
            },
            leadingContent = {
                if (bitmap != null) {
                    Image(bitmap, contentDescription = "DocShelf icon", modifier = Modifier.size(52.dp))
                } else {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(painterResource(R.mipmap.ic_launcher_foreground), contentDescription = "DocShelf icon")
                    }
                }
            },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        )
    }
}

@Composable
private fun SwipeSettings(
    right: SwipeAction,
    left: SwipeAction,
    options: List<SwipeAction>,
    onOpen: () -> Unit,
    onChange: (right: SwipeAction, left: SwipeAction) -> Unit,
) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 6.dp)) {
            SwipeRow("Swipe right", R.drawable.ic_arrow_forward, right, options, onOpen) { onChange(it, left) }
            SwipeRow("Swipe left", R.drawable.ic_arrow_back, left, options, onOpen) { onChange(right, it) }
        }
    }
}

@Composable
private fun SwipeRow(
    title: String,
    @DrawableRes directionIcon: Int,
    value: SwipeAction,
    options: List<SwipeAction>,
    onOpen: () -> Unit,
    onSelect: (SwipeAction) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        com.docshelf.app.ui.components.SettingsItem(
            headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(value.label) },
            leadingContent = { Icon(painterResource(directionIcon), contentDescription = null) },
            trailingContent = {
                Box(
                    Modifier.size(40.dp).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painterResource(value.iconRes()),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            modifier = Modifier.clickable {
                onOpen()
                open = true
            },
        )
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            offset = DpOffset(56.dp, 0.dp),
            shape = RoundedCornerShape(20.dp),
        ) {
            options.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    leadingIcon = { Icon(painterResource(action.iconRes()), contentDescription = null) },
                    trailingIcon = if (action == value) {
                        { Icon(painterResource(R.drawable.ic_check), contentDescription = "Current") }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        if (action != value) onSelect(action)
                    },
                )
            }
        }
    }
}

@Composable
private fun AppIconPicker(selected: AppIcon, onSelect: (AppIcon) -> Unit) {
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AppIcon.available.forEach { icon ->
                    IconStyleOption(icon, icon == selected) { onSelect(icon) }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                when (selected) {
                    AppIcon.Material -> "Takes its colours from your wallpaper and changes with it."
                    AppIcon.Theme -> "Has no background of its own, so your icon theme can add one. Without a theme, the icon sits directly on the wallpaper."
                    else -> "Your home screen may take a few seconds to update. If the icon disappears, add it again from the app drawer."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun IconStyleOption(icon: AppIcon, selected: Boolean, onClick: () -> Unit) {
    val motion = MaterialTheme.motionScheme
    val ring by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.primary else androidx.compose.ui.graphics.Color.Transparent,
        motion.defaultEffectsSpec(),
        label = "iconRing",
    )
    val scale by animateFloatAsState(if (selected) 1f else 0.9f, motion.fastSpatialSpec(), label = "iconScale")
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .semantics {
                this.selected = selected
                role = Role.RadioButton
            }
            .padding(6.dp),
    ) {
        Box(
            Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .border(3.dp, ring, CircleShape)
                .padding(5.dp)
                .clip(CircleShape)
                .background(
                    if (icon == AppIcon.Theme) {
                        // Preview of what a dark theme would put behind it.
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            listOf(androidx.compose.ui.graphics.Color(0xFF3A3A3F), androidx.compose.ui.graphics.Color(0xFF0E0E10)),
                        )
                    } else {
                        androidx.compose.ui.graphics.SolidColor(colorResource(icon.background))
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painterResource(icon.foreground),
                contentDescription = null,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    // The foreground is drawn on a 108 dp canvas; launchers show the middle 72 dp.
                    scaleX = 1.4f
                    scaleY = 1.4f
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(icon.label, style = MaterialTheme.typography.labelLarge)
    }
}

/** Readable name of a document type, as used on the tabs. */
private fun DocType.title(): String = DocTab.entries.first { it.type == this }.title

@Composable
private fun HomeScreenSettings(
    defaultTab: DocTab,
    allDocsTypes: Set<DocType>,
    onOpen: () -> Unit,
    onDefaultTab: (DocTab) -> Unit,
    onAllDocsTypes: (Set<DocType>) -> Unit,
    searchOnStart: Boolean,
    onSearchOnStart: (Boolean) -> Unit,
    pdfThumbnails: Boolean,
    onPdfThumbnails: (Boolean) -> Unit,
    randomFont: Boolean,
    onRandomFont: (Boolean) -> Unit,
    showAllTypes: Boolean,
    onShowAllTypes: (Boolean) -> Unit,
) {
    val tick = rememberTick()
    var tabMenu by remember { mutableStateOf(false) }
    var typesDialog by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 6.dp)) {
            Box {
                com.docshelf.app.ui.components.SettingsItem(
                    headlineContent = { Text("Open on", style = MaterialTheme.typography.titleMedium) },
                    supportingContent = { Text("DocShelf opens on ${defaultTab.title}.") },
                    leadingContent = { Icon(painterResource(defaultTab.iconRes()), contentDescription = null) },
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.clickable {
                        onOpen()
                        tabMenu = true
                    },
                )
                DropdownMenu(
                    expanded = tabMenu,
                    onDismissRequest = { tabMenu = false },
                    offset = DpOffset(56.dp, 0.dp),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    DocTab.entries.forEach { tab ->
                        DropdownMenuItem(
                            text = { Text(tab.title) },
                            leadingIcon = { Icon(painterResource(tab.iconRes()), contentDescription = null) },
                            trailingIcon = if (tab == defaultTab) {
                                { Icon(painterResource(R.drawable.ic_check), contentDescription = "Current") }
                            } else {
                                null
                            },
                            onClick = {
                                tabMenu = false
                                if (tab != defaultTab) onDefaultTab(tab)
                            },
                        )
                    }
                }
            }
            com.docshelf.app.ui.components.SettingsItem(
                headlineContent = { Text("“All Docs” shows", style = MaterialTheme.typography.titleMedium) },
                supportingContent = {
                    Text(
                        DocType.entries.filter { it in allDocsTypes }.joinToString(", ") { it.title() }.ifEmpty { "Nothing" },
                    )
                },
                leadingContent = { Icon(painterResource(R.drawable.ic_doc_all), contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickable {
                    onOpen()
                    typesDialog = true
                },
            )
            com.docshelf.app.ui.components.SettingsItem(
                headlineContent = { Text("Search on start", style = MaterialTheme.typography.titleMedium) },
                supportingContent = { Text("Open DocShelf with the keyboard ready, so you can start typing right away.") },
                leadingContent = { Icon(painterResource(R.drawable.ic_search), contentDescription = null) },
                trailingContent = { Switch(checked = searchOnStart, onCheckedChange = onSearchOnStart) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickable { onSearchOnStart(!searchOnStart) },
            )
            com.docshelf.app.ui.components.SettingsItem(
                headlineContent = { Text("PDF thumbnails", style = MaterialTheme.typography.titleMedium) },
                supportingContent = { Text("Show each PDF's first page on its card instead of the type icon.") },
                leadingContent = { Icon(painterResource(R.drawable.ic_doc_pdf), contentDescription = null) },
                trailingContent = { Switch(checked = pdfThumbnails, onCheckedChange = onPdfThumbnails) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickable { onPdfThumbnails(!pdfThumbnails) },
            )
            com.docshelf.app.ui.components.SettingsItem(
                headlineContent = { Text("Random font button", style = MaterialTheme.typography.titleMedium) },
                supportingContent = { Text("A shuffle button above New folder on the Fonts tab opens a font at random. When you come back, the list shows where it is.") },
                leadingContent = { Icon(painterResource(R.drawable.ic_shuffle), contentDescription = null) },
                trailingContent = { Switch(checked = randomFont, onCheckedChange = onRandomFont) },
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                modifier = Modifier.clickable { onRandomFont(!randomFont) },
            )
            com.docshelf.app.ui.components.SettingsItem(
                headlineContent = { Text("Show all document types", style = MaterialTheme.typography.titleMedium) },
                supportingContent = { Text("Keep a tab for every type, even ones with no files on this phone, like APKs or text files.") },
                leadingContent = { Icon(painterResource(R.drawable.ic_doc_all), contentDescription = null) },
                trailingContent = { Switch(checked = showAllTypes, onCheckedChange = onShowAllTypes) },
                modifier = Modifier.clickable { onShowAllTypes(!showAllTypes) },
            )
        }
    }
    if (typesDialog) {
        var picked by remember { mutableStateOf(allDocsTypes) }
        AlertDialog(
            onDismissRequest = { typesDialog = false },
            icon = { Icon(painterResource(R.drawable.ic_doc_all), contentDescription = null) },
            title = { Text("“All Docs” shows") },
            text = {
                Column {
                    DocType.entries.forEach { type ->
                        val checked = type in picked
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { picked = if (checked) picked - type else picked + type },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { picked = if (it) picked + type else picked - type })
                            Icon(painterResource(type.iconRes()), contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Text(type.title(), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        tick()
                        typesDialog = false
                        onAllDocsTypes(picked)
                    },
                    enabled = picked.isNotEmpty(),
                    shapes = ButtonDefaults.shapes(),
                ) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = { tick(); typesDialog = false }, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun SwipeAreaSettings(
    areas: SwipeAreas,
    onToggle: () -> Unit,
    onStep: () -> Unit,
    onChange: (SwipeAreas) -> Unit,
) {
    // Sliders move locally and are saved when the finger lifts.
    var edge by remember(areas.edgeWidthDp) { mutableStateOf(areas.edgeWidthDp.toFloat()) }
    var distance by remember(areas.tabDistanceDp) { mutableStateOf(areas.tabDistanceDp.toFloat()) }
    val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)

    @Composable
    fun SwitchRow(title: String, subtitle: String, checked: Boolean, enabled: Boolean = true, onCheck: (Boolean) -> Unit) {
        com.docshelf.app.ui.components.SettingsItem(
            headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
            supportingContent = { Text(subtitle) },
            trailingContent = {
                Switch(checked = checked, enabled = enabled, onCheckedChange = {
                    onToggle()
                    onCheck(it)
                })
            },
            colors = itemColors,
        )
    }

    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(vertical = 6.dp)) {
            SwitchRow(
                "File swipes from card edges only",
                if (areas.edgeOnly) {
                    "Start a file swipe within ${edge.toInt()} dp of a card's edge: from the left edge to swipe right, from the right edge to swipe left."
                } else {
                    "Swiping anywhere on a card runs its file action."
                },
                areas.edgeOnly,
            ) { onChange(areas.copy(edgeOnly = it)) }
            if (areas.edgeOnly) {
                Slider(
                    value = edge,
                    // Dots every 4 dp; a tick only when the thumb reaches a new dot.
                    onValueChange = {
                        if (it != edge) onStep()
                        edge = it
                    },
                    onValueChangeFinished = { onChange(areas.copy(edgeWidthDp = edge.toInt())) },
                    valueRange = 12f..56f,
                    steps = 10,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            SwitchRow(
                "Swipe to change tabs",
                "Swipe left or right anywhere except a card's edge to move between tabs.",
                areas.tabSwipes,
            ) { onChange(areas.copy(tabSwipes = it)) }
            if (areas.tabSwipes) {
                Text(
                    "Swipe distance: ${distance.toInt()} dp",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                Slider(
                    value = distance,
                    // Dots every 8 dp; a tick only when the thumb reaches a new dot.
                    onValueChange = {
                        if (it != distance) onStep()
                        distance = it
                    },
                    onValueChangeFinished = { onChange(areas.copy(tabDistanceDp = distance.toInt())) },
                    valueRange = 48f..160f,
                    steps = 13,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
                SwitchRow(
                    "Diagonal swipes count",
                    "Slanted swipes also change tabs, not just straight sideways ones.",
                    areas.diagonal,
                ) { onChange(areas.copy(diagonal = it)) }
            }
        }
    }
}


/**
 * One setting with a few choices, in the same style as every other row: the current choice is
 * shown underneath, and tapping opens a dialog with radio buttons.
 */
@Composable
private fun <T> ChoiceRow(
    @androidx.annotation.DrawableRes icon: Int,
    title: String,
    value: T,
    options: List<T>,
    label: (T) -> String,
    note: String?,
    onOpen: () -> Unit,
    onSelect: (T) -> Unit,
) {
    val tick = rememberTick()
    var open by remember { mutableStateOf(false) }
    com.docshelf.app.ui.components.SettingsItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.titleMedium) },
        supportingContent = { Text(label(value)) },
        leadingContent = { Icon(painterResource(icon), contentDescription = null) },
        trailingContent = { Icon(painterResource(R.drawable.ic_expand_more), contentDescription = null) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.clickable {
            onOpen()
            open = true
        },
    )
    if (open) {
        var picked by remember { mutableStateOf(value) }
        AlertDialog(
            onDismissRequest = { open = false },
            icon = { Icon(painterResource(icon), contentDescription = null) },
            title = { Text(title) },
            text = {
                Column {
                    if (note != null) {
                        Text(
                            note,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    options.forEach { option ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onOpen(); picked = option },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = option == picked, onClick = { onOpen(); picked = option })
                            Text(label(option), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        tick()
                        open = false
                        if (picked != value) onSelect(picked)
                    },
                    shapes = ButtonDefaults.shapes(),
                ) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = { tick(); open = false }, shapes = ButtonDefaults.shapes()) { Text("Cancel") }
            },
        )
    }
}

/** Where "Report a bug" and "Suggest a feature" go. */
private const val FEEDBACK_EMAIL = "echowave.pulse@gmail.com"

/** A light tick for dialog buttons (Done, Cancel…), so every choice in Settings is felt. */
@Composable
private fun rememberTick(): () -> Unit {
    val haptics = (LocalContext.current.applicationContext as com.docshelf.app.DocShelfApp).haptics
    return remember(haptics) { { haptics.menuAction() } }
}
