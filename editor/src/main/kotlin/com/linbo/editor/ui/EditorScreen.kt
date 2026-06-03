package com.linbo.editor.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.KeyboardArrowLeft
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.linbo.editor.model.EditorAction
import com.linbo.editor.ui.theme.EditorColors
import com.linbo.editor.viewmodel.EditorUiState
import com.linbo.editor.viewmodel.EditorViewModel

@Composable
fun EditorScreen(
    viewModel: EditorViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsState()
    val colors = state.colors
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val isCompactMobile = configuration.screenWidthDp < 700 && !isLandscape
    var showMobileToolbar by remember { mutableStateOf(false) }

    val mobileSidebarWidth = (configuration.screenWidthDp * 0.78f).dp.coerceIn(240.dp, 320.dp)
    val bottomPanelHeight = if (isCompactMobile) {
        if (state.bottomPanelHeight.dp > 200.dp) 200.dp else state.bottomPanelHeight.dp
    } else {
        state.bottomPanelHeight.dp
    }

    LaunchedEffect(isCompactMobile, state.workspacePath, state.tabs.size) {
        if (!isCompactMobile) return@LaunchedEffect
        when {
            state.workspacePath.isBlank() -> showMobileToolbar = false
            state.tabs.isEmpty() -> showMobileToolbar = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.editorBackground),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            EditorTabBar(
                tabs = state.tabs,
                activeTabId = state.activeTabId,
                colors = colors,
                onSelectTab = { viewModel.dispatch(EditorAction.SelectTab(it)) },
                onCloseTab = { viewModel.dispatch(EditorAction.CloseTab(it)) },
                onPinTab = { viewModel.pinTab(it) },
            )

            if (isCompactMobile) {
                Box(modifier = Modifier.weight(1f)) {
                    EditorWorkspaceContent(
                        state = state,
                        viewModel = viewModel,
                        colors = colors,
                        bottomPanelHeight = bottomPanelHeight,
                        modifier = Modifier.fillMaxSize(),
                    )

                    MobileToolbarToggle(
                        expanded = showMobileToolbar,
                        colors = colors,
                        onToggle = { showMobileToolbar = !showMobileToolbar },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 2.dp, end = 2.dp),
                    )

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showMobileToolbar,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 6.dp, top = 8.dp, bottom = 8.dp),
                        enter = fadeIn(),
                        exit = fadeOut(),
                    ) {
                        ActivityBar(
                            currentView = state.sidebarView,
                            showSidebar = state.showSidebar,
                            colors = colors,
                            onViewSelected = { viewModel.dispatch(EditorAction.SwitchSidebarView(it)) },
                            onTogglePanel = { viewModel.dispatch(EditorAction.ToggleBottomPanel) },
                            onToggleCommandPalette = { viewModel.dispatch(EditorAction.ToggleCommandPalette) },
                            modifier = Modifier,
                            width = 42.dp,
                            showDivider = false,
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showMobileToolbar && state.showSidebar,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 46.dp),
                        enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
                        exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut(),
                    ) {
                        Surface(
                            modifier = Modifier
                                .fillMaxHeight()
                                .width(mobileSidebarWidth),
                            shape = RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp),
                            color = colors.sidebarBackground,
                            tonalElevation = 8.dp,
                            shadowElevation = 10.dp,
                        ) {
                            SidePanel(
                                state = state,
                                viewModel = viewModel,
                                colors = colors,
                                width = mobileSidebarWidth,
                            )
                        }
                    }
                }
            } else {
                Row(modifier = Modifier.weight(1f)) {
                    ActivityBar(
                        currentView = state.sidebarView,
                        showSidebar = state.showSidebar,
                        colors = colors,
                        onViewSelected = { viewModel.dispatch(EditorAction.SwitchSidebarView(it)) },
                        onTogglePanel = { viewModel.dispatch(EditorAction.ToggleBottomPanel) },
                        onToggleCommandPalette = { viewModel.dispatch(EditorAction.ToggleCommandPalette) },
                    )

                    AnimatedVisibility(
                        visible = state.showSidebar,
                        enter = expandHorizontally() + fadeIn(),
                        exit = shrinkHorizontally() + fadeOut(),
                    ) {
                        SidePanel(
                            state = state,
                            viewModel = viewModel,
                            colors = colors,
                            width = if (isLandscape) 260.dp else 240.dp,
                        )
                    }

                    EditorWorkspaceContent(
                        state = state,
                        viewModel = viewModel,
                        colors = colors,
                        bottomPanelHeight = bottomPanelHeight,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            StatusBar(
                state = state,
                colors = colors,
                onToggleBottomPanel = { viewModel.dispatch(EditorAction.ToggleBottomPanel) },
                onChangeLanguage = { },
                onChangeEncoding = { },
                onChangeLineEnding = { },
                onGoToLine = { viewModel.dispatch(EditorAction.ToggleCommandPalette) },
            )
        }

        if (state.showCommandPalette) {
            CommandPalette(
                commands = state.commands,
                filter = state.commandFilter,
                colors = colors,
                onFilterChange = { viewModel.updateCommandFilter(it) },
                onSelect = { viewModel.executeCommand(it) },
                onDismiss = { viewModel.dispatch(EditorAction.ToggleCommandPalette) },
            )
        }
    }
}

@Composable
private fun EditorWorkspaceContent(
    state: EditorUiState,
    viewModel: EditorViewModel,
    colors: EditorColors,
    bottomPanelHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        if (state.activeFile != null) {
            Breadcrumb(
                file = state.activeFile!!,
                workspaceName = state.workspaceName,
                colors = colors,
            )
        }

        Box(modifier = Modifier.weight(1f)) {
            if (state.tabs.isEmpty() && state.workspacePath.isNotBlank()) {
                ExplorerPanel(
                    state = state,
                    viewModel = viewModel,
                    colors = colors,
                )
            } else if (state.tabs.isEmpty()) {
                WelcomeScreen(colors = colors)
            } else {
                EditorPane(
                    state = state,
                    viewModel = viewModel,
                    colors = colors,
                )
            }
        }

        AnimatedVisibility(
            visible = state.showBottomPanel,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            BottomPanel(
                state = state,
                viewModel = viewModel,
                colors = colors,
                height = bottomPanelHeight,
            )
        }
    }
}

@Composable
private fun MobileToolbarToggle(
    expanded: Boolean,
    colors: EditorColors,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.size(34.dp),
        shape = CircleShape,
        color = colors.activityBarBackground.copy(alpha = 0.94f),
        tonalElevation = 4.dp,
        shadowElevation = 8.dp,
        onClick = onToggle,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = if (expanded) Icons.Outlined.KeyboardArrowLeft else Icons.Outlined.Description,
                contentDescription = if (expanded) "收起工具栏" else "展开工具栏",
                tint = colors.activityBarForeground,
            )
        }
    }
}
