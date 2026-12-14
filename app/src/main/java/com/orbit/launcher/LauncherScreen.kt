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

    val byKey = remember(apps) { apps.associateBy { it.key } }
    val homeApps = remember(homeKeys, byKey) { homeKeys.mapNotNull { byKey[it] } }
    val dockApps = remember(dockKeys, byKey) { dockKeys.mapNotNull { byKey[it] } }

    var drawerOpen by remember { mutableStateOf(false) }
    var menuApp by remember { mutableStateOf<AppInfo?>(null) }

    LaunchedEffect(homeTick) {
        if (homeTick > 0) {
            drawerOpen = false
            menuApp = null
        }
    }

    BackHandler(enabled = drawerOpen || menuApp != null) {
        if (menuApp != null) menuApp = null else drawerOpen = false
    }

    Box(Modifier.fillMaxSize()) {
        HomeScreen(
            homeApps = homeApps,
            dockApps = dockApps,
            homeTick = homeTick,
            onLaunch = { vm.launch(it) },
            onLongPress = { menuApp = it },
            onOpenDrawer = {},
        )

        AnimatedVisibility(
            visible = drawerOpen,
            enter = slideInVertically { it / 2 } + fadeIn(),
            exit = slideOutVertically { it / 2 } + fadeOut(),
        ) {
            AppDrawer(
                apps = apps,
                onLaunch = {
                    drawerOpen = false
                    vm.launch(it)
                },
                onLongPress = { menuApp = it },
                onClose = { drawerOpen = false },
            )
        }

        menuApp?.let { app ->
            val inHome = app.key in homeKeys
            val inDock = app.key in dockKeys
            val actions = buildList {
                if (inHome) {
                    add(MenuAction("Remove from home screen") { vm.removeFromHome(app) })
                } else if (!inDock) {
                    add(MenuAction("Add to home screen") { vm.addToHome(app) })
                }
                if (inDock) {
                    add(MenuAction("Remove from dock") { vm.removeFromDock(app) })
                } else if (dockKeys.size < LauncherViewModel.MAX_DOCK) {
                    add(MenuAction("Add to dock") { vm.addToDock(app) })
                }
                add(MenuAction("App info") { vm.openAppInfo(app) })
                if (!app.isSystem) {
                    add(MenuAction("Uninstall", destructive = true) { vm.uninstall(app) })
                }
            }
            AppMenu(app = app, actions = actions, onDismiss = { menuApp = null })
        }
    }
}

@Composable
private fun HomeScreen(
    homeApps: List<AppInfo>,
    dockApps: List<AppInfo>,
    homeTick: Int,
    onLaunch: (AppInfo) -> Unit,
    onLongPress: (AppInfo) -> Unit,
    onOpenDrawer: () -> Unit,
) {
    val currentOpenDrawer by rememberUpdatedState(onOpenDrawer)

    Column(
        modifier = Modifier
            .fillMaxSize()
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
        ColorOsClockWidget()
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            val rowHeight = 96.dp
            val rows = maxOf(1, ((maxHeight - 28.dp) / rowHeight).toInt())
            val perPage = COLUMNS * rows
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
                        pageApps.chunked(COLUMNS).forEach { rowApps ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .height(rowHeight),
                            ) {
                                for (i in 0 until COLUMNS) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .fillMaxHeight(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        rowApps.getOrNull(i)?.let { app ->
                                            AppIcon(app, true, onLaunch, onLongPress)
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
                        AppIcon(app, false, onLaunch, onLongPress)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorOsClockWidget() {
    var now by remember { mutableStateOf(java.time.LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = java.time.LocalDateTime.now()
            delay(30_000)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 26.dp, end = 26.dp, top = 18.dp, bottom = 10.dp),
    ) {
        Text(
            text = now.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
            color = Color.White,
            fontSize = 54.sp,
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
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, label = "iconScale")

    Column(
        modifier = modifier
            .scale(scale)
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
                .size(56.dp)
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
