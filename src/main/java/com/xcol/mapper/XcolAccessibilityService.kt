package com.xcol.mapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
import android.view.InputDevice
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import org.json.JSONArray
import org.json.JSONObject

class XcolAccessibilityService : AccessibilityService() {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val turboRunnables = mutableMapOf<Int, Runnable>()
    private val toggleStates = mutableMapOf<Int, Boolean>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not needed for gesture injection
    }

    override fun onInterrupt() {
        stopAllTurbo()
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAllTurbo()
        if (instance === this) {
            instance = null
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        // Ignore system keys (Volume, Power, Back) so phone buttons stay normal
        val src = event.source
        val isGamepad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK ||
            KeyEvent.isGamepadButton(event.keyCode)

        if (!isGamepad) return false

        val devName = event.device?.name ?: "Unknown"
        keyEventListener?.invoke(event.keyCode, event.action, devName)

        if (!GodotKeyMapperBridge.mappingEnabled) {
            return false
        }

        val nodes = GodotKeyMapperBridge.activeNodes
        if (nodes.isEmpty()) return false

        val matched = nodes.filter { it.keyCode == event.keyCode && it.keyCode != 0 }
        if (matched.isEmpty()) return false

        val dm = resources.displayMetrics
        val screenW = dm.widthPixels.toFloat()
        val screenH = dm.heightPixels.toFloat()

        var consumed = false
        for (node in matched) {
            val x = node.xPct * screenW
            val y = node.yPct * screenH
            val holdMs = node.tapDurationMs.coerceIn(45L, 200L)

            when (node.mode) {
                "NORMAL" -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        swipe(x, y, x, y, holdMs)
                    }
                    consumed = true
                }
                "TOGGLE" -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        val active = !(toggleStates[node.keyCode] ?: false)
                        toggleStates[node.keyCode] = active
                        if (active) startTurbo(node.keyCode, x, y, node.turboMs, holdMs)
                        else stopTurbo(node.keyCode)
                    }
                    consumed = true
                }
                "TURBO" -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        startTurbo(node.keyCode, x, y, node.turboMs, holdMs)
                    } else if (event.action == KeyEvent.ACTION_UP) {
                        stopTurbo(node.keyCode)
                    }
                    consumed = true
                }
            }
        }
        return consumed
    }

    fun tap(x: Float, y: Float): Boolean = swipe(x, y, x, y, 75L)

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 75L): Boolean {
        val safeDuration = durationMs.coerceIn(15L, 1000L)
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun startTurbo(keyCode: Int, x: Float, y: Float, rateMs: Long, holdMs: Long) {
        stopTurbo(keyCode)
        val safeRate = rateMs.coerceIn(30L, 400L)
        val safeHold = holdMs.coerceAtMost((safeRate - 10L).coerceAtLeast(25L))
        val r = object : Runnable {
            override fun run() {
                swipe(x, y, x, y, safeHold)
                mainHandler.postDelayed(this, safeRate)
            }
        }
        turboRunnables[keyCode] = r
        mainHandler.post(r)
    }

    private fun stopTurbo(keyCode: Int) {
        turboRunnables.remove(keyCode)?.let { mainHandler.removeCallbacks(it) }
    }

    private fun stopAllTurbo() {
        turboRunnables.values.forEach { mainHandler.removeCallbacks(it) }
        turboRunnables.clear()
    }

    data class MappedNode(
        val keyCode: Int,
        val xPct: Float,
        val yPct: Float,
        val mode: String = "NORMAL",
        val turboMs: Long = 90L,
        val tapDurationMs: Long = 75L
    )

    companion object {
        @Volatile
        var instance: XcolAccessibilityService? = null
            private set

        @Volatile
        var keyEventListener: ((keyCode: Int, action: Int, deviceName: String) -> Unit)? = null

        fun parseNodesJson(json: String): List<MappedNode> {
            val out = mutableListOf<MappedNode>()
            try {
                val trimmed = json.trim()
                val rootObj = if (trimmed.startsWith("{")) JSONObject(trimmed) else null
                val defaultHold = rootObj?.optLong("tapDurationMs", 75L) ?: 75L
                val arr: JSONArray = rootObj?.optJSONArray("nodes") ?: JSONArray(trimmed)

                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val keyCode = obj.optInt("keyCode", obj.optInt("android_key_code", 0))
                    val xPct = obj.optDouble("x_pct", obj.optDouble("xPct", 0.5)).toFloat()
                    val yPct = obj.optDouble("y_pct", obj.optDouble("yPct", 0.5)).toFloat()
                    val mode = obj.optString("mode", "NORMAL")
                    val turboMs = obj.optLong("turbo_ms", obj.optLong("turboRateMs", 90L))
                    // Allow negative virtual codes (VIRTUAL_L2/R2/HAT) as well as positive hardware keyCodes
                    if (keyCode != 0) {
                        out.add(MappedNode(keyCode, xPct, yPct, mode, turboMs, defaultHold))
                    }
                }
            } catch (_: Exception) {
                // Keep empty list on invalid JSON
            }
            return out
        }
    }
}
