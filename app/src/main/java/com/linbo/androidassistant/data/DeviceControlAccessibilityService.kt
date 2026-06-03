package com.linbo.androidassistant.data

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class DeviceUiNode(
    val index: Int,
    val className: String,
    val packageName: String,
    val text: String,
    val contentDescription: String,
    val bounds: Rect,
    val clickable: Boolean,
    val enabled: Boolean,
    val focused: Boolean,
)

data class DeviceUiSnapshot(
    val active: Boolean,
    val packageName: String,
    val nodeCount: Int,
    val nodes: List<DeviceUiNode>,
    val message: String,
)

object DeviceControlBridge {
    @Volatile
    private var service: DeviceControlAccessibilityService? = null

    fun attach(service: DeviceControlAccessibilityService) {
        this.service = service
    }

    fun detach(service: DeviceControlAccessibilityService) {
        if (this.service === service) {
            this.service = null
        }
    }

    fun isActive(): Boolean = service != null

    fun scan(maxNodes: Int = 80): DeviceUiSnapshot =
        service?.scanUi(maxNodes.coerceIn(1, 200)) ?: DeviceUiSnapshot(
            active = false,
            packageName = "",
            nodeCount = 0,
            nodes = emptyList(),
            message = "Device control accessibility service is not enabled.",
        )

    suspend fun tap(x: Int, y: Int): Boolean =
        service?.tap(x, y) ?: false

    suspend fun swipe(startX: Int, startY: Int, endX: Int, endY: Int, durationMs: Long): Boolean =
        service?.swipe(startX, startY, endX, endY, durationMs.coerceIn(80L, 2_000L)) ?: false

    fun inputText(text: String): Boolean =
        service?.inputText(text) ?: false

    fun globalAction(action: String): Boolean =
        service?.performNamedGlobalAction(action) ?: false
}

class DeviceControlAccessibilityService : AccessibilityService() {
    override fun onServiceConnected() {
        super.onServiceConnected()
        DeviceControlBridge.attach(this)
    }

    override fun onDestroy() {
        DeviceControlBridge.detach(this)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    internal fun scanUi(maxNodes: Int): DeviceUiSnapshot {
        val root = rootInActiveWindow ?: return DeviceUiSnapshot(
            active = true,
            packageName = "",
            nodeCount = 0,
            nodes = emptyList(),
            message = "Accessibility is enabled, but no active window is available.",
        )
        val nodes = mutableListOf<DeviceUiNode>()
        traverse(root, nodes, maxNodes)
        return DeviceUiSnapshot(
            active = true,
            packageName = root.packageName?.toString().orEmpty(),
            nodeCount = nodes.size,
            nodes = nodes,
            message = "Screen scanned.",
        )
    }

    internal suspend fun tap(x: Int, y: Int): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply { moveTo(x.toFloat(), y.toFloat()) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, 80L))
            .build()
        return dispatchGestureAwait(gesture)
    }

    internal suspend fun swipe(startX: Int, startY: Int, endX: Int, endY: Int, durationMs: Long): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return false
        val path = Path().apply {
            moveTo(startX.toFloat(), startY.toFloat())
            lineTo(endX.toFloat(), endY.toFloat())
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0L, durationMs))
            .build()
        return dispatchGestureAwait(gesture)
    }

    internal fun inputText(text: String): Boolean {
        val root = rootInActiveWindow ?: return false
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
            ?: findEditableNode(root)
            ?: return false
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focused.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    internal fun performNamedGlobalAction(action: String): Boolean {
        val mapped = when (action.lowercase()) {
            "back" -> GLOBAL_ACTION_BACK
            "home" -> GLOBAL_ACTION_HOME
            "recents", "recent" -> GLOBAL_ACTION_RECENTS
            "notifications" -> GLOBAL_ACTION_NOTIFICATIONS
            "quick_settings" -> GLOBAL_ACTION_QUICK_SETTINGS
            else -> return false
        }
        return performGlobalAction(mapped)
    }

    private suspend fun dispatchGestureAwait(gesture: GestureDescription): Boolean =
        suspendCancellableCoroutine { continuation ->
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
                continuation.resume(false)
                return@suspendCancellableCoroutine
            }
            val accepted = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resume(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                },
                null,
            )
            if (!accepted && continuation.isActive) {
                continuation.resume(false)
            }
        }

    private fun traverse(node: AccessibilityNodeInfo, out: MutableList<DeviceUiNode>, maxNodes: Int) {
        if (out.size >= maxNodes) return
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        val visibleText = node.text?.toString().orEmpty()
        val description = node.contentDescription?.toString().orEmpty()
        if (
            visibleText.isNotBlank() ||
            description.isNotBlank() ||
            node.isClickable ||
            node.isEditable ||
            node.isFocused
        ) {
            out += DeviceUiNode(
                index = out.size,
                className = node.className?.toString().orEmpty(),
                packageName = node.packageName?.toString().orEmpty(),
                text = visibleText.take(160),
                contentDescription = description.take(160),
                bounds = Rect(bounds),
                clickable = node.isClickable,
                enabled = node.isEnabled,
                focused = node.isFocused,
            )
        }
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            traverse(child, out, maxNodes)
            child.recycle()
            if (out.size >= maxNodes) break
        }
    }

    private fun findEditableNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (node.isEditable && node.isEnabled) return node
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            val editable = findEditableNode(child)
            if (editable != null) return editable
            child.recycle()
        }
        return null
    }
}
