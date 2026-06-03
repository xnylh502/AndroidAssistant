package com.linbo.editor

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.linbo.editor.model.EditorAction
import com.linbo.editor.ui.EditorScreen
import com.linbo.editor.viewmodel.EditorViewModel
import java.io.File

object EditorModule {
    const val VERSION = "1.0.0"
    const val MODULE_NAME = "Linodx Editor"

    fun initialize(context: Context) {
        // Reserved for future shared editor bootstrap work.
    }
}

@Composable
fun LinodxEditor(
    workspacePath: String = "",
    initialFile: String? = null,
    modifier: Modifier = Modifier,
) {
    val viewModel: EditorViewModel = viewModel()
    val workspaceFile = workspacePath.takeIf { it.isNotBlank() }?.let(::File)
    val resolvedWorkspacePath = when {
        workspaceFile == null -> ""
        workspaceFile.exists() && workspaceFile.isFile -> workspaceFile.parentFile?.absolutePath ?: workspaceFile.absolutePath
        else -> workspaceFile.absolutePath
    }
    val resolvedInitialFile = when {
        !initialFile.isNullOrBlank() -> initialFile
        workspaceFile != null && workspaceFile.exists() && workspaceFile.isFile -> workspaceFile.absolutePath
        else -> null
    }

    LaunchedEffect(Unit) {
        viewModel.restoreSession()
    }

    LaunchedEffect(resolvedWorkspacePath) {
        if (resolvedWorkspacePath.isNotBlank()) {
            viewModel.setWorkspace(resolvedWorkspacePath)
        }
    }

    LaunchedEffect(resolvedInitialFile) {
        if (!resolvedInitialFile.isNullOrBlank()) {
            viewModel.dispatch(EditorAction.OpenFile(resolvedInitialFile))
        }
    }

    EditorScreen(
        viewModel = viewModel,
        modifier = modifier,
    )
}
