package com.linbo.androidassistant.data

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.io.File

data class NoRootCapabilityReport(
    val allFilesAccess: Boolean,
    val canInstallUnknownApps: Boolean,
    val overlayAllowed: Boolean,
    val usageAccessAllowed: Boolean,
    val batteryOptimizationIgnored: Boolean,
    val adbEnabled: Boolean,
    val shizukuInstalled: Boolean,
    val termuxInstalled: Boolean,
    val canReadSystemBuildProp: Boolean,
    val canWriteSystem: Boolean,
    val canReadOtherAppData: Boolean,
    val availableTargets: List<String>,
    val notes: List<String>,
)

data class NoRootSetupResult(
    val ok: Boolean,
    val target: String,
    val message: String,
)

class NoRootPowerService(
    private val context: Context,
) {
    private val packageManager = context.packageManager

    fun inspect(): NoRootCapabilityReport {
        val packageName = context.packageName
        return NoRootCapabilityReport(
            allFilesAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                true
            },
            canInstallUnknownApps = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                packageManager.canRequestPackageInstalls()
            } else {
                true
            },
            overlayAllowed = Settings.canDrawOverlays(context),
            usageAccessAllowed = isAppOpAllowed(AppOpsManager.OPSTR_GET_USAGE_STATS),
            batteryOptimizationIgnored = isBatteryOptimizationIgnored(packageName),
            adbEnabled = runCatching {
                Settings.Global.getInt(context.contentResolver, Settings.Global.ADB_ENABLED, 0) == 1
            }.getOrDefault(false),
            shizukuInstalled = isPackageInstalled("moe.shizuku.privileged.api"),
            termuxInstalled = isPackageInstalled("com.termux"),
            canReadSystemBuildProp = File("/system/build.prop").canRead() || File("/vendor/build.prop").canRead(),
            canWriteSystem = File("/system").canWrite() || File("/vendor").canWrite(),
            canReadOtherAppData = File("/data/data").listFiles()?.any { it.canRead() && it.name != packageName } == true,
            availableTargets = listOf(
                "all_files_access",
                "install_unknown_apps",
                "usage_access",
                "accessibility",
                "notification_listener",
                "overlay",
                "battery_optimization",
                "shizuku",
                "termux",
            ),
            notes = buildList {
                add("无 Root 可最大化：SAF/全部文件访问、Termux、Shizuku、ADB 调试、用量访问、通知读取、无障碍辅助、悬浮窗。")
                add("无 Root 不能写入 /system 或 /vendor，也不能读取其他 App 的 /data/data 私有目录。")
                add("Shizuku 可提供 ADB shell 级能力；它不是 root，但能增强包管理、设置、部分系统 API 操作。")
                add("无障碍可以在用户授权后辅助点击和输入，但不应当伪装成静默控制或绕过权限。")
                add("APK 分析建议走 Termux 的 aapt/apksigner/apktool/jadx/unzip 工具链，在用户工作区处理文件。")
            },
        )
    }

    fun openSetup(target: String): NoRootSetupResult {
        val packageUri = Uri.parse("package:${context.packageName}")
        val intent = when (target) {
            "all_files_access" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, packageUri)
            } else {
                null
            }

            "install_unknown_apps" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, packageUri)
            } else {
                null
            }

            "usage_access" -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "notification_listener" -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            "overlay" -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageUri)
            "battery_optimization" -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            "shizuku" -> packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/RikkaApps/Shizuku/releases/latest"))
            "termux" -> packageManager.getLaunchIntentForPackage("com.termux")
                ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/termux/termux-app/releases/latest"))
            else -> null
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        if (intent == null) {
            return NoRootSetupResult(false, target, "当前 Android 版本不需要或不支持打开 $target 设置。")
        }

        return runCatching {
            ContextCompat.startActivity(context, intent, null)
            NoRootSetupResult(true, target, "已打开 $target 设置入口。")
        }.getOrElse { throwable ->
            NoRootSetupResult(false, target, throwable.message ?: "无法打开 $target 设置入口。")
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean =
        runCatching { packageManager.getPackageInfo(packageName, 0) }.isSuccess

    private fun isBatteryOptimizationIgnored(packageName: String): Boolean {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        return powerManager?.isIgnoringBatteryOptimizations(packageName) == true
    }

    private fun isAppOpAllowed(op: String): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(op, android.os.Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(op, android.os.Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
        }
    }
}
