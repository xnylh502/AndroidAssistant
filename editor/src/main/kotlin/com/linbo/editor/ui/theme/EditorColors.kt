package com.linbo.editor.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * VS Code 风格的编辑器颜色系统
 * 与 VS Code Dark Modern / Light Modern 主题完全对标
 */
data class EditorColors(
    // ─── 基础背景色 ──────────────────────────────────
    val editorBackground: Color,
    val sidebarBackground: Color,
    val activityBarBackground: Color,
    val statusBarBackground: Color,
    val panelBackground: Color,
    val titleBarBackground: Color,
    val tabBarBackground: Color,

    // ─── 前景/文字色 ─────────────────────────────────
    val editorForeground: Color,
    val sidebarForeground: Color,
    val activityBarForeground: Color,
    val activityBarInactiveForeground: Color,
    val statusBarForeground: Color,
    val tabActiveForeground: Color,
    val tabInactiveForeground: Color,

    // ─── 边框色 ──────────────────────────────────────
    val borderColor: Color,
    val activityBarBorder: Color,
    val sidebarBorder: Color,
    val panelBorder: Color,
    val tabBorder: Color,

    // ─── 交互色 ──────────────────────────────────────
    val accentColor: Color,
    val focusBorder: Color,
    val selectionBackground: Color,
    val hoverBackground: Color,
    val listActiveBackground: Color,
    val listHoverBackground: Color,

    // ─── 编辑器特定色 ────────────────────────────────
    val lineNumberForeground: Color,
    val lineNumberActiveForeground: Color,
    val editorLineHighlight: Color,
    val editorSelectionBackground: Color,
    val editorCursorForeground: Color,
    val editorWhitespace: Color,
    val editorIndentGuide: Color,

    // ─── 编辑器组件色 ────────────────────────────────
    val scrollbarThumb: Color,
    val scrollbarTrack: Color,
    val minimapBackground: Color,
    val breadcrumbForeground: Color,
    val breadcrumbFocusForeground: Color,

    // ─── 终端色 ──────────────────────────────────────
    val terminalBackground: Color,
    val terminalForeground: Color,
    val terminalCursor: Color,
    val terminalSelectionBackground: Color,

    // ─── 状态栏特殊色 ────────────────────────────────
    val statusBarDebuggingBackground: Color,
    val statusBarNoFolderBackground: Color,

    // ─── 搜索高亮 ───────────────────────────────────
    val searchMatchBackground: Color,
    val searchMatchBorder: Color,

    // ─── 差异编辑器 ──────────────────────────────────
    val diffInsertedBackground: Color,
    val diffRemovedBackground: Color,

    // ─── 文件修改指示 ────────────────────────────────
    val modifiedIndicator: Color,
    val addedIndicator: Color,
    val deletedIndicator: Color,

    // ─── Badge ───────────────────────────────────────
    val badgeBackground: Color,
    val badgeForeground: Color,

    // ─── Input ───────────────────────────────────────
    val inputBackground: Color,
    val inputForeground: Color,
    val inputBorder: Color,
    val inputPlaceholder: Color,

    // ─── Button ──────────────────────────────────────
    val buttonBackground: Color,
    val buttonForeground: Color,
    val buttonHoverBackground: Color,

    // ─── Dropdown ────────────────────────────────────
    val dropdownBackground: Color,
    val dropdownForeground: Color,
    val dropdownBorder: Color,
) {
    companion object {
        /** VS Code Dark Modern — 默认深色主题 */
        val DarkModern = EditorColors(
            // 基础背景
            editorBackground = Color(0xFF1F1F1F),
            sidebarBackground = Color(0xFF181818),
            activityBarBackground = Color(0xFF181818),
            statusBarBackground = Color(0xFF181818),
            panelBackground = Color(0xFF1F1F1F),
            titleBarBackground = Color(0xFF181818),
            tabBarBackground = Color(0xFF181818),
            // 前景
            editorForeground = Color(0xFFCCCCCC),
            sidebarForeground = Color(0xFFCCCCCC),
            activityBarForeground = Color(0xFFD7D7D7),
            activityBarInactiveForeground = Color(0xFF868686),
            statusBarForeground = Color(0xFFCCCCCC),
            tabActiveForeground = Color(0xFFFFFFFF),
            tabInactiveForeground = Color(0xFF9D9D9D),
            // 边框
            borderColor = Color(0xFF2B2B2B),
            activityBarBorder = Color(0xFF2B2B2B),
            sidebarBorder = Color(0xFF2B2B2B),
            panelBorder = Color(0xFF2B2B2B),
            tabBorder = Color(0xFF2B2B2B),
            // 交互
            accentColor = Color(0xFF0078D4),
            focusBorder = Color(0xFF0078D4),
            selectionBackground = Color(0xFF04395E),
            hoverBackground = Color(0xFF2A2D2E),
            listActiveBackground = Color(0xFF04395E),
            listHoverBackground = Color(0xFF2A2D2E),
            // 编辑器
            lineNumberForeground = Color(0xFF6E7681),
            lineNumberActiveForeground = Color(0xFFCCCCCC),
            editorLineHighlight = Color(0xFF2A2D2E),
            editorSelectionBackground = Color(0xFF264F78),
            editorCursorForeground = Color(0xFFAEAFAD),
            editorWhitespace = Color(0xFF3B3B3B),
            editorIndentGuide = Color(0xFF404040),
            // 组件
            scrollbarThumb = Color(0xFF424242),
            scrollbarTrack = Color.Transparent,
            minimapBackground = Color(0xFF1F1F1F),
            breadcrumbForeground = Color(0xFF9D9D9D),
            breadcrumbFocusForeground = Color(0xFFE0E0E0),
            // 终端
            terminalBackground = Color(0xFF1F1F1F),
            terminalForeground = Color(0xFFCCCCCC),
            terminalCursor = Color(0xFFAEAFAD),
            terminalSelectionBackground = Color(0xFF264F78),
            // 状态栏
            statusBarDebuggingBackground = Color(0xFFCC6633),
            statusBarNoFolderBackground = Color(0xFF68217A),
            // 搜索
            searchMatchBackground = Color(0xFF9E6A03),
            searchMatchBorder = Color.Transparent,
            // Diff
            diffInsertedBackground = Color(0x3334D058),
            diffRemovedBackground = Color(0x33F85149),
            // 指示器
            modifiedIndicator = Color(0xFFE2C08D),
            addedIndicator = Color(0xFF73C991),
            deletedIndicator = Color(0xFFC74E39),
            // Badge
            badgeBackground = Color(0xFF0078D4),
            badgeForeground = Color(0xFFFFFFFF),
            // Input
            inputBackground = Color(0xFF313131),
            inputForeground = Color(0xFFCCCCCC),
            inputBorder = Color(0xFF3C3C3C),
            inputPlaceholder = Color(0xFF989898),
            // Button
            buttonBackground = Color(0xFF0078D4),
            buttonForeground = Color(0xFFFFFFFF),
            buttonHoverBackground = Color(0xFF1177BB),
            // Dropdown
            dropdownBackground = Color(0xFF313131),
            dropdownForeground = Color(0xFFCCCCCC),
            dropdownBorder = Color(0xFF3C3C3C),
        )

        /** VS Code Light Modern — 默认浅色主题 */
        val LightModern = EditorColors(
            editorBackground = Color(0xFFFFFFFF),
            sidebarBackground = Color(0xFFF8F8F8),
            activityBarBackground = Color(0xFFF8F8F8),
            statusBarBackground = Color(0xFFF8F8F8),
            panelBackground = Color(0xFFFFFFFF),
            titleBarBackground = Color(0xFFF8F8F8),
            tabBarBackground = Color(0xFFF8F8F8),
            editorForeground = Color(0xFF3B3B3B),
            sidebarForeground = Color(0xFF3B3B3B),
            activityBarForeground = Color(0xFF424242),
            activityBarInactiveForeground = Color(0xFF868686),
            statusBarForeground = Color(0xFF3B3B3B),
            tabActiveForeground = Color(0xFF3B3B3B),
            tabInactiveForeground = Color(0xFF8B949E),
            borderColor = Color(0xFFE5E5E5),
            activityBarBorder = Color(0xFFE5E5E5),
            sidebarBorder = Color(0xFFE5E5E5),
            panelBorder = Color(0xFFE5E5E5),
            tabBorder = Color(0xFFE5E5E5),
            accentColor = Color(0xFF005FB8),
            focusBorder = Color(0xFF005FB8),
            selectionBackground = Color(0xFFADD6FF),
            hoverBackground = Color(0xFFE8E8E8),
            listActiveBackground = Color(0xFFD6EBFF),
            listHoverBackground = Color(0xFFE8E8E8),
            lineNumberForeground = Color(0xFF6E7681),
            lineNumberActiveForeground = Color(0xFF0B216F),
            editorLineHighlight = Color(0xFFF0F0F0),
            editorSelectionBackground = Color(0xFFADD6FF),
            editorCursorForeground = Color(0xFF000000),
            editorWhitespace = Color(0xFFD3D3D3),
            editorIndentGuide = Color(0xFFD3D3D3),
            scrollbarThumb = Color(0xFFBFBFBF),
            scrollbarTrack = Color.Transparent,
            minimapBackground = Color(0xFFFFFFFF),
            breadcrumbForeground = Color(0xFF8B949E),
            breadcrumbFocusForeground = Color(0xFF3B3B3B),
            terminalBackground = Color(0xFFFFFFFF),
            terminalForeground = Color(0xFF3B3B3B),
            terminalCursor = Color(0xFF000000),
            terminalSelectionBackground = Color(0xFFADD6FF),
            statusBarDebuggingBackground = Color(0xFFCC6633),
            statusBarNoFolderBackground = Color(0xFF68217A),
            searchMatchBackground = Color(0xFFE8C400),
            searchMatchBorder = Color.Transparent,
            diffInsertedBackground = Color(0x33239B56),
            diffRemovedBackground = Color(0x33CB2431),
            modifiedIndicator = Color(0xFFC18401),
            addedIndicator = Color(0xFF2EA043),
            deletedIndicator = Color(0xFFCB2431),
            badgeBackground = Color(0xFF005FB8),
            badgeForeground = Color(0xFFFFFFFF),
            inputBackground = Color(0xFFFFFFFF),
            inputForeground = Color(0xFF3B3B3B),
            inputBorder = Color(0xFFCECECE),
            inputPlaceholder = Color(0xFF767676),
            buttonBackground = Color(0xFF005FB8),
            buttonForeground = Color(0xFFFFFFFF),
            buttonHoverBackground = Color(0xFF0258A8),
            dropdownBackground = Color(0xFFFFFFFF),
            dropdownForeground = Color(0xFF3B3B3B),
            dropdownBorder = Color(0xFFCECECE),
        )
    }
}
