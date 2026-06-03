package com.linbo.androidassistant

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import com.linbo.androidassistant.data.TermuxBridge
import androidx.activity.viewModels
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.linbo.androidassistant.ui.AssistantApp
import com.linbo.androidassistant.ui.theme.AndroidAssistantTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestLegacyStoragePermissionIfNeeded()
        requestTermuxRunCommandPermissionIfNeeded()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val workspacePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree(),
            ) { uri ->
                if (uri != null) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching {
                        contentResolver.takePersistableUriPermission(uri, flags)
                    }
                    viewModel.onWorkspacePicked(uri)
                }
            }
            val fileWorkspacePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    runCatching {
                        contentResolver.takePersistableUriPermission(uri, flags)
                    }
                    viewModel.onWorkspaceFilePicked(uri)
                }
            }
            val attachmentFilePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    runCatching {
                        contentResolver.takePersistableUriPermission(uri, flags)
                    }
                    viewModel.onAttachmentPicked(uri, preferImage = false)
                }
            }
            val attachmentImagePicker = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri ->
                if (uri != null) {
                    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                    runCatching {
                        contentResolver.takePersistableUriPermission(uri, flags)
                    }
                    viewModel.onAttachmentPicked(uri, preferImage = true)
                }
            }
            val termuxRunCommandPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                Toast.makeText(
                    this,
                    if (granted) "Termux RUN_COMMAND 已授权" else "Termux RUN_COMMAND 未授权，请在系统权限弹窗中允许",
                    Toast.LENGTH_SHORT,
                ).show()
            }

            val settings = uiState.settings
            val draft = uiState.settingsDraft
            AndroidAssistantTheme(
                themeMode = draft.themeMode.ifBlank { settings.themeMode },
                accentHex = draft.accentColor.ifBlank { settings.accentColor },
                backgroundHex = draft.backgroundColor.ifBlank { settings.backgroundColor },
                foregroundHex = draft.foregroundColor.ifBlank { settings.foregroundColor },
            ) {
                var showAllFilesAccessPrompt by remember {
                    mutableStateOf(shouldPromptAllFilesAccess())
                }
                AssistantApp(
                    viewModel = viewModel,
                    onPickWorkspace = { workspacePicker.launch(null) },
                    onPickFileWorkspace = { fileWorkspacePicker.launch(arrayOf("*/*")) },
                    onPickAttachmentFile = { attachmentFilePicker.launch(arrayOf("*/*")) },
                    onPickAttachmentImage = { attachmentImagePicker.launch(arrayOf("image/*")) },
                    onUseDeviceStorage = viewModel::useDeviceStorageWorkspace,
                    onRequestAllFilesAccess = { requestAllFilesAccess() },
                    onRequestTermuxRunCommand = {
                        termuxRunCommandPermissionLauncher.launch(TermuxBridge.RUN_COMMAND_PERMISSION)
                    },
                )
                if (showAllFilesAccessPrompt) {
                    AlertDialog(
                        onDismissRequest = { showAllFilesAccessPrompt = false },
                        title = { Text("开启全部文件访问") },
                        text = {
                            Text(
                                "要像文件管理器一样浏览 /sdcard、下载目录、APK 解包工程和代码文件，需要在系统设置里允许“管理所有文件”。不授权时仍可用系统文件选择器，但可访问范围会明显受限。",
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showAllFilesAccessPrompt = false
                                    requestAllFilesAccess()
                                },
                            ) {
                                Text("去开启")
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showAllFilesAccessPrompt = false }) {
                                Text("稍后")
                            }
                        },
                    )
                }
            }
        }
    }

    private fun requestAllFilesAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            Uri.parse("package:$packageName"),
                        ),
                    )
                }.onFailure {
                    runCatching {
                        startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                    }
                }
            }
        }
    }

    private fun shouldPromptAllFilesAccess(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()

    private fun requestLegacyStoragePermissionIfNeeded() {
        if (Build.VERSION.SDK_INT in Build.VERSION_CODES.M..Build.VERSION_CODES.P) {
            requestPermissions(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE,
                ),
                1001,
            )
        }
    }

    private fun requestTermuxRunCommandPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return
        }
        val termuxInstalled = runCatching {
            packageManager.getPackageInfo(TermuxBridge.TERMUX_PACKAGE, 0)
        }.isSuccess
        if (!termuxInstalled) {
            return
        }
        if (checkSelfPermission(TermuxBridge.RUN_COMMAND_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(TermuxBridge.RUN_COMMAND_PERMISSION), 1002)
        }
    }
}
