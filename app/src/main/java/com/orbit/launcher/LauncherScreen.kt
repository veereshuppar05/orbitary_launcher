package com.orbit.launcher

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private const val COLUMNS = 5
private val ICON_SHAPE = RoundedCornerShape(percent = 28)

private data class MenuAction(
    val label: String,
    val destructive: Boolean = false,
    val run: () -> Unit,
)

@Composable
fun LauncherRoot(vm: LauncherViewModel) {
    val apps by vm.apps.collectAsState()
    val homeKeys by vm.homeKeys.collectAsState()
    val dockKeys by vm.dockKeys.collectAsState()
    val homeTick by vm.homeTick.collectAsState()
    val hiddenKeys by vm.hiddenKeys.collectAsState()
    val gridColumns by vm.gridColumns.collectAsState()
    val iconSize by vm.iconSize.collectAsState()
    val showLabels by vm.showLabels.collectAsState()
    val alphabetical by vm.alphabetical.collectAsState()
    val wallpaperStyle by vm.wallpaperStyle.collectAsState()
    val folders by vm.folders.collectAsState()

    val byKey = remember(apps) { apps.associateBy { it.key } }
    val homeApps = remember(homeKeys, byKey, alphabetical) {
        val visible = homeKeys.mapNotNull { byKey[it] }
        if (alphabetical) visible.sortedBy { it.label.lowercase() } else visible
    }
    val dockApps = remember(dockKeys, byKey) { dockKeys.mapNotNull { byKey[it] } }

    var drawerOpen by remember { mutableStateOf(false) }
    var settingsOpen by remember { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }
    var folderSource by remember { mutableStateOf<AppInfo?>(null) }
    var openedFolder by remember { mutableStateOf<LauncherViewModel.FolderGroup?>(null) }

    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            drawerOpen = false
            menuApp = null
            openedFolder = null
        }
    }

    BackHandler(enabled = drawerOpen || menuApp != null || settingsOpen || folderSource != null || openedFolder != null) {
        when {
            menuApp != null -> menuApp = null
            folderSource != null -> folderSource = null
            openedFolder != null -> openedFolder = null
            settingsOpen -> settingsOpen = false
            else -> drawerOpen = false
        }
    }

    Box(Modifier.fillMaxSize()) {
        HomeScreen(
            homeApps = homeApps.filter { app -> folders.none { app.key in it.appKeys } },
            folders = folders,
            onOpenFolder = { openedFolder = it },
            dockApps = dockApps,
            homeTick = homeTick,
            onLaunch = { vm.launch(it) },
            onLongPress = { menuApp = it },
            onMoveGesture = { app, delta -> if (!alphabetical) vm.moveHomeApp(app, delta) },
            onOpenDrawer = { drawerOpen = true },
            columns = gridColumns,
            iconSize = iconSize,
            showLabels = showLabels,
            wallpaperStyle = wallpaperStyle,
            onOpenSettings = { settingsOpen = true },
        )

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            AppDrawer(
                apps = apps.filter { it.key !in hiddenKeys },
                onLaunch = {
                    drawerOpen = false
                    vm.launch(it)
                },
                onLongPress = { menuApp = it },
                onClose = { drawerOpen = false },
            )
        }

        if (settingsOpen) {
            LauncherSettings(
                apps = apps,
                hiddenKeys = hiddenKeys.toSet(),
                columns = gridColumns,
                iconSize = iconSize,
                showLabels = showLabels,
                alphabetical = alphabetical,
                onColumnsChange = vm::setGridColumns,
                onIconSizeChange = vm::setIconSize,
                onLabelsChange = vm::setShowLabels,
                onAlphabeticalChange = vm::setAlphabetical,
                wallpaperStyle = wallpaperStyle,
                onWallpaperChange = vm::setWallpaperStyle,
                onHiddenChange = vm::setHidden,
                onDismiss = { settingsOpen = false },
            )
        }

        menuApp?.let { app ->
            val inHome = app.key in homeKeys
            val inDock = app.key in dockKeys
            val actions = buildList {
                if (inHome) {
                    add(MenuAction("Move one position earlier") { vm.moveHomeApp(app, -1) })
                    add(MenuAction("Move one position later") { vm.moveHomeApp(app, 1) })
                    add(MenuAction("Remove from home screen") { vm.removeFromHome(app) })
                } else if (!inDock) {
                    add(MenuAction("Add to home screen") { vm.addToHome(app) })
                }
                if (inDock) {
                    add(MenuAction("Remove from dock") { vm.removeFromDock(app) })
                } else if (dockKeys.size < LauncherViewModel.MAX_DOCK) {
                    add(MenuAction("Add to dock") { vm.addToDock(app) })
                }
                add(MenuAction("Create folder with…") { folderSource = app })
                add(MenuAction("App info") { vm.openAppInfo(app) })
                if (!app.isSystem) {
                    add(MenuAction("Uninstall", destructive = true) { vm.uninstall(app) })
                }
            }
            AppMenu(app = app, actions = actions, onDismiss = { menuApp = null })
        }

        folderSource?.let { source ->
            FolderPicker(
                apps = apps.filter { it.key != source.key && it.key !in dockKeys && it.key !in hiddenKeys },
                source = source,
                onPick = { other -> vm.createFolder(source, other); folderSource = null },
                onDismiss = { folderSource = null },
            )
        }

        openedFolder?.let { folder ->
            FolderContents(
                folder = folder,
                apps = folder.appKeys.mapNotNull { key -> byKey[key] },
                onLaunch = { vm.launch(it); openedFolder = null },
                onRemove = { vm.removeFolder(folder); openedFolder = null },
                onDismiss = { openedFolder = null },
            )
        }
    }
}

@Composable
private fun HomeScreen(
    homeApps: List<AppInfo>,
    folders: List<LauncherViewModel.FolderGroup>,
    onOpenFolder: (LauncherViewModel.FolderGroup) -> Unit,
    dockApps: List<AppInfo>,
    homeTick: Int,
    onLaunch: (AppInfo) -> Unit,
    onLongPress: (AppInfo) -> Unit,
    onMoveGesture: (AppInfo, Int) -> Unit,
    onOpenDrawer: () -> Unit,
    columns: Int,
    iconSize: Int,
    showLabels: Boolean,
    wallpaperStyle: Int,
    onOpenSettings: () -> Unit,
) {
    val currentOpenDrawer by rememberUpdatedState(onOpenDrawer)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(wallpaperBrush(wallpaperStyle))
            .systemBarsPadding()
            .pointerInput(Unit) {
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = { if (total < -48.dp.toPx()) currentOpenDrawer() },
                    onDragCancel = { total = 0f },
                    onVerticalDrag = { _, dy -> total += dy },
                )
            },
    ) {
        ColorOsClockWidget(onSettingsClick = onOpenSettings)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val rowHeight = (iconSize + if (showLabels) 40 else 24).dp
            val rows = maxOf(1, ((maxHeight - 28.dp) / rowHeight).toInt())
            val perPage = columns * rows
            val pages = remember(homeApps, perPage) {
                homeApps.chunked(perPage).ifEmpty { listOf(emptyList()) }
            }
            val pagerState = rememberPagerState { pages.size }

            LaunchedEffect(homeTick) {
                if (homeTick > 0) pagerState.animateScrollToPage(0)
            }

            Column(Modifier.fillMaxSize()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { page ->
                    val pageApps = pages.getOrElse(page) { emptyList() }
                    Column(Modifier.fillMaxSize()) {
                        pageApps.chunked(columns).forEach { rowApps ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight),
                            ) {
                                for (i in 0 until columns) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        rowApps.getOrNull(i)?.let { app ->
                                            AppIcon(app, showLabels, onLaunch, onLongPress, onMoveGesture = onMoveGesture, iconSize = iconSize)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                PageIndicator(count = pages.size, current = pagerState.currentPage)
            }
        }

        if (folders.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                folders.forEach { folder -> FolderTile(folder, onOpenFolder) }
            }
        }

        if (dockApps.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(32.dp))
                        .background(Color.White.copy(alpha = 0.18f))
                        .border(1.dp, Color.White.copy(alpha = 0.30f), RoundedCornerShape(32.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    dockApps.forEach { app ->
                        AppIcon(app, false, onLaunch, onLongPress, iconSize = iconSize)
                    }
                }
            }
        }
    }
}


@Composable
private fun FolderTile(folder: LauncherViewModel.FolderGroup, onClick: (LauncherViewModel.FolderGroup) -> Unit) {
    Column(
        modifier = Modifier.width(72.dp).clip(RoundedCornerShape(16.dp))
            .clickable { onClick(folder) }.padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.20f))
            .border(1.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
            Text("▦", color = Color.White, fontSize = 32.sp)
        }
        Text(folder.name, color = Color.White, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FolderPicker(
    apps: List<AppInfo>,
    source: AppInfo,
    onPick: (AppInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.62f)).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFFF5F5F8)).padding(18.dp)) {
            Text("Create folder", color = Color(0xFF17171B), fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text("Choose another app to group with ${source.label}.", color = Color(0xFF777780), fontSize = 13.sp)
            Spacer(Modifier.height(12.dp))
            apps.take(12).forEach { app ->
                Row(Modifier.fillMaxWidth().clickable { onPick(app) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, contentDescription = null, modifier = Modifier.size(34.dp).clip(ICON_SHAPE))
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, color = Color(0xFF25252B), fontSize = 15.sp)
                }
            }
            Text("Cancel", color = Color(0xFF2768C8), modifier = Modifier.align(Alignment.End).clickable(onClick = onDismiss).padding(8.dp))
        }
    }
}

@Composable
private fun FolderContents(
    folder: LauncherViewModel.FolderGroup,
    apps: List<AppInfo>,
    onLaunch: (AppInfo) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.60f)).systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Color(0xFFF5F5F8)).padding(18.dp)) {
            Text(folder.name, color = Color(0xFF17171B), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            apps.forEach { app ->
                Row(Modifier.fillMaxWidth().clickable { onLaunch(app) }.padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Image(app.icon, contentDescription = null, modifier = Modifier.size(38.dp).clip(ICON_SHAPE))
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, color = Color(0xFF25252B), fontSize = 15.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Ungroup apps", color = Color(0xFFD93025), modifier = Modifier.clickable(onClick = onRemove).padding(8.dp))
                Text("Close", color = Color(0xFF2768C8), modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp))
            }
        }
    }
}

@Composable
private fun ColorOsClockWidget(onSettingsClick: () -> Unit) {
    var now by remember { mutableStateOf(java.time.LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = java.time.LocalDateTime.now()
            delay(30_000)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 26.dp, end = 22.dp, top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column {
            Text(
                text = now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
                color = Color.White,
                fontSize = 56.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-2).sp,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.18f), Offset(0f, 2f), 8f)),
            )
            Text(
                text = now.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM")),
                color = Color.White.copy(alpha = 0.88f),
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
                .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape)
                .clickable(onClick = onSettingsClick),
            contentAlignment = Alignment.Center,
        ) {
            Text("⚙", color = Color.White, fontSize = 22.sp)
        }
    }
}

@Composable
private fun PageIndicator(count: Int, current: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(28.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (count > 1) {
            repeat(count) { index ->
                val selected = index == current
                Box(
                    Modifier
                        .padding(horizontal = 3.dp)
                        .size(if (selected) 7.dp else 5.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = if (selected) 0.95f else 0.45f)),
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppIcon(
    app: AppInfo,
    showLabel: Boolean,
    onLaunch: (AppInfo) -> Unit,
    onLongPress: (AppInfo) -> Unit,
    onMoveGesture: ((AppInfo, Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
    iconSize: Int = 56,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, label = "iconScale")
    var dragX by remember { mutableStateOf(0f) }
    var dragY by remember { mutableStateOf(0f) }

    Column(
        modifier = modifier
            .scale(scale)
            .then(if (onMoveGesture != null) Modifier.pointerInput(app.key) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragX = 0f; dragY = 0f },
                    onDrag = { change, amount ->
                        dragX += amount.x
                        dragY += amount.y
                        change.consume()
                    },
                    onDragEnd = {
                        val delta = if (kotlin.math.abs(dragX) >= kotlin.math.abs(dragY)) {
                            if (dragX > 0f) 1 else -1
                        } else {
                            if (dragY > 0f) COLUMNS else -COLUMNS
                        }
                        if (kotlin.math.abs(dragX) + kotlin.math.abs(dragY) > 24f) onMoveGesture.invoke(app, delta)
                    },
                    onDragCancel = { dragX = 0f; dragY = 0f },
                )
            } else Modifier)
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                onClick = { onLaunch(app) },
                onLongClick = { onLongPress(app) },
            )
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            bitmap = app.icon,
            contentDescription = app.label,
            modifier = Modifier
                .size(iconSize.dp)
                .clip(ICON_SHAPE),
        )
        if (showLabel) {
            Spacer(Modifier.height(5.dp))
            Text(
                text = app.label,
                color = Color.White,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.45f), blurRadius = 6f)),
                modifier = Modifier.widthIn(max = 72.dp),
            )
        }
    }
}

@Composable
private fun AppDrawer(
    apps: List<AppInfo>,
    onLaunch: (AppInfo) -> Unit,
    onLongPress: (AppInfo) -> Unit,
    onClose: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) {
        val q = query.trim()
        if (q.isEmpty()) apps else apps.filter { it.label.contains(q, ignoreCase = true) }
    }

    val currentClose by rememberUpdatedState(onClose)
    val connection = remember {
        object : NestedScrollConnection {
            var pulled = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < 0f) pulled = 0f
                return Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (available.y > 0f) pulled += available.y
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (pulled > 160f || available.y > 2500f) currentClose()
                pulled = 0f
                return Velocity.Zero
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.6f))
            .systemBarsPadding()
            .imePadding()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .nestedScroll(connection),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.4f)),
            )
        }

        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = TextStyle(color = Color.White, fontSize = 16.sp),
            cursorBrush = SolidColor(Color.White),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { filtered.firstOrNull()?.let(onLaunch) }),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Color.White.copy(alpha = 0.16f))
                .padding(horizontal = 18.dp, vertical = 12.dp),
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search apps",
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 16.sp,
                        )
                    }
                    inner()
                }
            },
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(COLUMNS),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
        ) {
            items(filtered, key = { it.key }) { app ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(app, true, onLaunch, onLongPress)
                }
            }
        }
    }
}

@Composable
private fun AppMenu(
    app: AppInfo,
    actions: List<MenuAction>,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .padding(32.dp)
                .widthIn(max = 300.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Color(0xFFF2F2F7).copy(alpha = 0.97f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {},
                )
                .padding(vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    bitmap = app.icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(ICON_SHAPE),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = app.label,
                    color = Color(0xFF1C1C1E),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            actions.forEach { action ->
                Text(
                    text = action.label,
                    color = if (action.destructive) Color(0xFFD93025) else Color(0xFF1C1C1E),
                    fontSize = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            action.run()
                            onDismiss()
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                )
            }
        }
    }
}


@Composable
private fun LauncherSettings(
    apps: List<AppInfo>,
    hiddenKeys: Set<String>,
    columns: Int,
    iconSize: Int,
    showLabels: Boolean,
    alphabetical: Boolean,
    onColumnsChange: (Int) -> Unit,
    onIconSizeChange: (Int) -> Unit,
    onLabelsChange: (Boolean) -> Unit,
    onAlphabeticalChange: (Boolean) -> Unit,
    wallpaperStyle: Int,
    onWallpaperChange: (Int) -> Unit,
    onHiddenChange: (AppInfo, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.58f))
            .systemBarsPadding()
            .padding(18.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
                .heightIn(max = 680.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color(0xFFF5F5F8).copy(alpha = 0.98f))
                .verticalScroll(rememberScrollState())
                .padding(22.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column {
                    Text("Home settings", color = Color(0xFF17171B), fontSize = 23.sp, fontWeight = FontWeight.Bold)
                    Text("Make Orbit feel like yours", color = Color(0xFF777780), fontSize = 13.sp)
                }
                Text(
                    "Done",
                    color = Color(0xFF2768C8),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(8.dp),
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("Home screen grid", color = Color(0xFF27272D), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(4, 5, 6).forEach { value ->
                    val selected = columns == value
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(15.dp))
                            .background(if (selected) Color(0xFFDCEAFF) else Color(0xFFE9E9EE))
                            .clickable { onColumnsChange(value) }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$value columns", color = if (selected) Color(0xFF1559B2) else Color(0xFF33333A), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Icon size", color = Color(0xFF27272D), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text("$iconSize dp", color = Color(0xFF686872), fontSize = 13.sp)
            }
            Slider(
                value = iconSize.toFloat(),
                onValueChange = { onIconSizeChange(it.toInt()) },
                valueRange = 44f..72f,
            )

            SettingsSwitchRow("Show app names", showLabels, onLabelsChange)
            SettingsSwitchRow("Sort home apps A–Z", alphabetical, onAlphabeticalChange)

            Spacer(Modifier.height(18.dp))
            Text("Wallpaper style", color = Color(0xFF27272D), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Choose a ColorOS-inspired home background.", color = Color(0xFF777780), fontSize = 12.sp)
            Spacer(Modifier.height(9.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                listOf("Midnight", "Ocean", "Violet", "Graphite").forEachIndexed { index, label ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (wallpaperStyle == index) Color(0xFFDCEAFF) else Color(0xFFE9E9EE))
                            .clickable { onWallpaperChange(index) }
                            .padding(7.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(34.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(wallpaperBrush(index))
                        )
                        Spacer(Modifier.height(5.dp))
                        Text(label, color = if (wallpaperStyle == index) Color(0xFF1559B2) else Color(0xFF33333A), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            Text("App visibility", color = Color(0xFF27272D), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text("Hidden apps stay installed and can be shown here again.", color = Color(0xFF777780), fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            apps.forEach { app ->
                val hidden = app.key in hiddenKeys
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onHiddenChange(app, !hidden) }
                        .padding(vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(34.dp).clip(ICON_SHAPE))
                    Spacer(Modifier.width(12.dp))
                    Text(app.label, color = Color(0xFF25252B), fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (hidden) "Show" else "Hide", color = Color(0xFF2768C8), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = Color(0xFF27272D), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}


private fun wallpaperBrush(style: Int): Brush {
    val colors = when (style.coerceIn(0, 3)) {
        1 -> listOf(Color(0xFF064B66), Color(0xFF087E8B), Color(0xFF0A2942))
        2 -> listOf(Color(0xFF44246D), Color(0xFF8255A6), Color(0xFF251C43))
        3 -> listOf(Color(0xFF353942), Color(0xFF20242B), Color(0xFF101216))
        else -> listOf(Color(0xFF243B67), Color(0xFF315C91), Color(0xFF101C37))
    }
    return Brush.verticalGradient(colors)
}
