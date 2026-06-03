package com.linbo.editor.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.linbo.editor.model.SidebarView
import com.linbo.editor.ui.theme.EditorColors

@Composable
fun ActivityBar(
    currentView: SidebarView,
    showSidebar: Boolean,
    colors: EditorColors,
    onViewSelected: (SidebarView) -> Unit,
    onTogglePanel: () -> Unit,
    onToggleCommandPalette: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp = 48.dp,
    showDivider: Boolean = true,
) {
    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(width)
            .background(colors.activityBarBackground)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        ActivityBarItem(
            icon = Icons.Outlined.Description,
            label = "Explorer",
            isActive = showSidebar && currentView == SidebarView.EXPLORER,
            activeColor = colors.activityBarForeground,
            inactiveColor = colors.activityBarInactiveForeground,
            accentColor = colors.accentColor,
            onClick = { onViewSelected(SidebarView.EXPLORER) },
        )
        ActivityBarItem(
            icon = Icons.Outlined.Search,
            label = "Search",
            isActive = showSidebar && currentView == SidebarView.SEARCH,
            activeColor = colors.activityBarForeground,
            inactiveColor = colors.activityBarInactiveForeground,
            accentColor = colors.accentColor,
            onClick = { onViewSelected(SidebarView.SEARCH) },
        )

        Spacer(modifier = Modifier.weight(1f))

        ActivityBarItem(
            icon = Icons.Outlined.Terminal,
            label = "Terminal",
            isActive = false,
            activeColor = colors.activityBarForeground,
            inactiveColor = colors.activityBarInactiveForeground,
            accentColor = colors.accentColor,
            onClick = onTogglePanel,
        )
    }

    if (showDivider) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(1.dp)
                .background(colors.activityBarBorder),
        )
    }
}

@Composable
private fun ActivityBarItem(
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    activeColor: Color,
    inactiveColor: Color,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .width(2.dp)
                    .height(24.dp)
                    .background(accentColor),
            )
        }

        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (isActive) activeColor else inactiveColor,
            modifier = Modifier.width(24.dp),
        )
    }
}
