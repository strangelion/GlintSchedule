package com.glintschedule.app.control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Base64
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.glintschedule.app.ai.EncodedImageAttachment
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/** Live runtime handle for the optional user-enabled AccessibilityService. */
object GlintAccessibilityRuntime {
    private var serviceRef: WeakReference<GlintAccessibilityService>? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _emergencyStopped = MutableStateFlow(false)
    val emergencyStopped: StateFlow<Boolean> = _emergencyStopped.asStateFlow()

    internal fun attach(service: GlintAccessibilityService) {
        serviceRef = WeakReference(service)
        _connected.value = true
        _emergencyStopped.value = false
    }

    internal fun detach() {
        serviceRef = null
        _connected.value = false
    }

    fun emergencyStop() {
        _emergencyStopped.value = true
        serviceRef?.get()?.dismissOverlay()
    }

    fun clearEmergencyStop() {
        _emergencyStopped.value = false
    }

    fun currentService(): GlintAccessibilityService? {
        if (_emergencyStopped.value) return null
        return serviceRef?.get()
    }

    fun openAccessibilitySettings(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}

/**
 * Optional, zero-polling official Android AccessibilityService for on-demand AI screen
 * inspection and interaction. Enforces SensitiveAppGuard hard blocklists on every action.
 */
class GlintAccessibilityService : AccessibilityService() {
    private var overlay: ScreenControlOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = ScreenControlOverlay(this) {
            GlintAccessibilityRuntime.emergencyStop()
        }
        GlintAccessibilityRuntime.attach(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Deliberately zero background processing / zero idle battery drain.
    }

    override fun onInterrupt() {
        overlay?.dismissAll()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        overlay?.dismissAll()
        overlay = null
        GlintAccessibilityRuntime.detach()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        overlay?.dismissAll()
        overlay = null
        GlintAccessibilityRuntime.detach()
        super.onDestroy()
    }

    fun dismissOverlay() {
        overlay?.dismissAll()
    }

    fun inspectUiTree(): Result<JsonObject> {
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("当前无活跃窗口可读取"))
        val pkg = root.packageName?.toString().orEmpty()
        if (SensitiveAppGuard.isSensitivePackage(pkg)) {
            return Result.failure(SecurityException(SensitiveAppGuard.explainBlock(pkg)))
        }
        overlay?.showStatus("正在读取屏幕控件")

        val collected = mutableListOf<JsonObject>()
        val visibleTexts = mutableListOf<String>()
        val bounds = Rect()

        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            if (node == null || depth > 14 || collected.size >= 60) return
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            if (text.isNotEmpty()) visibleTexts.add(text)
            if (desc.isNotEmpty()) visibleTexts.add(desc)

            val interesting = text.isNotEmpty() || desc.isNotEmpty() || node.isClickable || node.isEditable
            if (interesting && node.isVisibleToUser) {
                node.getBoundsInScreen(bounds)
                if (bounds.width() > 0 && bounds.height() > 0) {
                    collected.add(buildJsonObject {
                        put("index", collected.size)
                        if (text.isNotEmpty()) put("text", text.take(80))
                        if (desc.isNotEmpty()) put("desc", desc.take(60))
                        put("cx", bounds.centerX())
                        put("cy", bounds.centerY())
                        put("clickable", node.isClickable)
                        put("editable", node.isEditable)
                    })
                }
            }
            for (i in 0 until node.childCount) {
                walk(node.getChild(i), depth + 1)
                if (collected.size >= 60) break
            }
        }

        walk(root, 0)
        if (SensitiveAppGuard.isSensitiveScreenContent(pkg, visibleTexts)) {
            return Result.failure(SecurityException(SensitiveAppGuard.explainBlock(pkg)))
        }
        return Result.success(
            buildJsonObject {
                put("package", pkg)
                put("nodeCount", collected.size)
                put("nodes", buildJsonArray { collected.forEach { add(it) } })
            }
        )
    }

    suspend fun captureCurrentScreen(): Result<EncodedImageAttachment> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return Result.failure(UnsupportedOperationException("实时截屏需要 Android 11 及以上系统"))
        }
        val pkg = rootInActiveWindow?.packageName?.toString()
        val texts = mutableListOf<String>()
        rootInActiveWindow?.let { collectTextsQuick(it, texts, 0) }
        if (SensitiveAppGuard.isSensitiveScreenContent(pkg, texts)) {
            return Result.failure(SecurityException(SensitiveAppGuard.explainBlock(pkg)))
        }

        // Temporarily hide aura overlay so the captured screenshot stays clean for vision models
        overlay?.setTemporarilyHidden(true)
        return suspendCancellableCoroutine { cont ->
            takeScreenshot(
                Display.DEFAULT_DISPLAY,
                mainExecutor,
                object : TakeScreenshotCallback {
                    override fun onSuccess(screenshot: ScreenshotResult) {
                        overlay?.setTemporarilyHidden(false)
                        overlay?.showStatus("已捕获当前屏幕")
                        val res = runCatching {
                            val hwBuf = screenshot.hardwareBuffer
                            val wrapped = Bitmap.wrapHardwareBuffer(hwBuf, screenshot.colorSpace)
                            hwBuf.close()
                            val raw = wrapped ?: error("屏幕图像转换失败")
                            val soft = raw.copy(Bitmap.Config.ARGB_8888, false)
                            raw.recycle()
                            val scaled = scaleDown(soft, 1280)
                            if (scaled !== soft) soft.recycle()
                            val out = ByteArrayOutputStream()
                            scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
                            val bytes = out.toByteArray()
                            val w = scaled.width
                            val h = scaled.height
                            scaled.recycle()
                            EncodedImageAttachment(
                                base64Jpeg = Base64.encodeToString(bytes, Base64.NO_WRAP),
                                jpegBytes = bytes,
                                width = w,
                                height = h
                            )
                        }
                        if (cont.isActive) cont.resume(res)
                    }

                    override fun onFailure(errorCode: Int) {
                        overlay?.setTemporarilyHidden(false)
                        if (cont.isActive) {
                            cont.resume(Result.failure(IllegalStateException("无障碍截屏失败（code=$errorCode）")))
                        }
                    }
                }
            )
        }
    }

    suspend fun tap(x: Float, y: Float, label: String = "点击屏幕"): Result<String> {
        ensureSafeForeground().getOrElse { return Result.failure(it) }
        overlay?.showTapRipple(x, y, label)
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        return dispatchAndAwait(GestureDescription.Builder().addStroke(stroke).build(), "已点击 (${x.toInt()}, ${y.toInt()})")
    }

    suspend fun tapByText(query: String): Result<String> {
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("当前无活跃窗口"))
        ensureSafeForeground().getOrElse { return Result.failure(it) }
        val found = findNodeByText(root, query.trim())
            ?: return Result.failure(IllegalArgumentException("未在当前屏幕找到文本：$query"))
        val rect = Rect()
        found.getBoundsInScreen(rect)
        return tap(rect.centerX().toFloat(), rect.centerY().toFloat(), "点击「${query.take(10)}」")
    }

    suspend fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 320L): Result<String> {
        ensureSafeForeground().getOrElse { return Result.failure(it) }
        val safeDur = durationMs.coerceIn(100L, 1200L)
        overlay?.showSwipeTrail(x1, y1, x2, y2, safeDur, "滑动屏幕")
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, safeDur)
        return dispatchAndAwait(
            GestureDescription.Builder().addStroke(stroke).build(),
            "已滑动 (${x1.toInt()},${y1.toInt()})→(${x2.toInt()},${y2.toInt()})"
        )
    }

    fun inputText(text: String, targetText: String? = null): Result<String> {
        val root = rootInActiveWindow ?: return Result.failure(IllegalStateException("当前无活跃窗口"))
        ensureSafeForeground().getOrElse { return Result.failure(it) }
        val target = if (!targetText.isNullOrBlank()) {
            findNodeByText(root, targetText.trim(), requireEditable = true)
        } else {
            root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)
                ?: findFirstEditable(root)
        } ?: return Result.failure(IllegalStateException("未找到可输入文本框"))

        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        val ok = target.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        if (ok) overlay?.showStatus("已输入文本")
        return if (ok) Result.success("已输入文本")
        else Result.failure(IllegalStateException("目标输入框不支持无障碍文本写入"))
    }

    fun performGlobal(action: String): Result<String> {
        val id = when (action.uppercase()) {
            "BACK" -> GLOBAL_ACTION_BACK
            "HOME" -> GLOBAL_ACTION_HOME
            "RECENTS" -> GLOBAL_ACTION_RECENTS
            "NOTIFICATIONS" -> GLOBAL_ACTION_NOTIFICATIONS
            else -> return Result.failure(IllegalArgumentException("不支持的全局操作：$action"))
        }
        val ok = performGlobalAction(id)
        if (ok) overlay?.showStatus("全局操作：$action")
        return if (ok) Result.success("已执行全局操作：$action")
        else Result.failure(IllegalStateException("全局操作执行失败：$action"))
    }

    private fun ensureSafeForeground(): Result<Unit> {
        val root = rootInActiveWindow ?: return Result.success(Unit)
        val pkg = root.packageName?.toString()
        val texts = mutableListOf<String>()
        collectTextsQuick(root, texts, 0)
        return if (SensitiveAppGuard.isSensitiveScreenContent(pkg, texts)) {
            Result.failure(SecurityException(SensitiveAppGuard.explainBlock(pkg)))
        } else Result.success(Unit)
    }

    private suspend fun dispatchAndAwait(gesture: GestureDescription, okMsg: String): Result<String> =
        suspendCancellableCoroutine { cont ->
            val started = dispatchGesture(
                gesture,
                object : GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(Result.success(okMsg))
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        if (cont.isActive) cont.resume(Result.failure(IllegalStateException("手势操作被系统中断")))
                    }
                },
                null
            )
            if (!started && cont.isActive) {
                cont.resume(Result.failure(IllegalStateException("无法派发手势操作")))
            }
        }

    private fun collectTextsQuick(node: AccessibilityNodeInfo?, out: MutableList<String>, depth: Int) {
        if (node == null || depth > 10 || out.size >= 80) return
        node.text?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        node.contentDescription?.toString()?.takeIf { it.isNotBlank() }?.let { out.add(it) }
        for (i in 0 until node.childCount) {
            collectTextsQuick(node.getChild(i), out, depth + 1)
        }
    }

    private fun findNodeByText(
        root: AccessibilityNodeInfo,
        query: String,
        requireEditable: Boolean = false
    ): AccessibilityNodeInfo? {
        val q = query.lowercase()
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 200) {
            val n = stack.removeFirst()
            visited++
            val t = n.text?.toString().orEmpty().lowercase()
            val d = n.contentDescription?.toString().orEmpty().lowercase()
            val matches = t.contains(q) || d.contains(q)
            if (matches && (!requireEditable || n.isEditable)) return n
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.add(it) }
            }
        }
        return null
    }

    private fun findFirstEditable(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val stack = ArrayDeque<AccessibilityNodeInfo>()
        stack.add(root)
        var visited = 0
        while (stack.isNotEmpty() && visited < 200) {
            val n = stack.removeFirst()
            visited++
            if (n.isEditable && n.isVisibleToUser) return n
            for (i in 0 until n.childCount) {
                n.getChild(i)?.let { stack.add(it) }
            }
        }
        return null
    }

    private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val largest = max(src.width, src.height)
        if (largest <= maxEdge) return src
        val ratio = maxEdge.toFloat() / largest.toFloat()
        return Bitmap.createScaledBitmap(
            src,
            (src.width * ratio).roundToInt().coerceAtLeast(1),
            (src.height * ratio).roundToInt().coerceAtLeast(1),
            true
        )
    }
}
