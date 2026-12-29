package com.xcol.mapper

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Handler
import android.os.Looper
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

            when (node.mode) {
                "NORMAL" -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        tap(x, y)
                    }
                    consumed = true
                }
                "TOGGLE" -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        val active = !(toggleStates[node.keyCode] ?: false)
                        toggleStates[node.keyCode] = active
                        if (active) startTurbo(node.keyCode, x, y, node.turboMs) else stopTurbo(node.keyCode)
                    }
                    consumed = true
                }
                "TURBO" -> {
                    if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                        startTurbo(node.keyCode, x, y, node.turboMs)
                    } else if (event.action == KeyEvent.ACTION_UP) {
                        stopTurbo(node.keyCode)
                    }
                    consumed = true
                }
            }
        }
        return consumed
    }

    fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 45L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    fun swipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long = 80L): Boolean {
        val safeDuration = durationMs.coerceIn(10L, 1000L)
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0L, safeDuration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun startTurbo(keyCode: Int, x: Float, y: Float, rateMs: Long) {
        stopTurbo(keyCode)
        val safeRate = rateMs.coerceIn(30L, 400L)
        val r = object : Runnable {
            override fun run() {
                tap(x, y)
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
        val turboMs: Long = 90L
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
                val arr: JSONArray = if (trimmed.startsWith("{")) {
                    JSONObject(trimmed).optJSONArray("nodes") ?: JSONArray()
                } else {
                    JSONArray(trimmed)
                }
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val keyCode = obj.optInt("keyCode", obj.optInt("android_key_code", 0))
                    val xPct = obj.optDouble("x_pct", obj.optDouble("xPct", 0.5)).toFloat()
                    val yPct = obj.optDouble("y_pct", obj.optDouble("yPct", 0.5)).toFloat()
                    val mode = obj.optString("mode", "NORMAL")
                    val turboMs = obj.optLong("turbo_ms", obj.optLong("turboRateMs", 90L))
                    if (keyCode > 0) {
                        out.add(MappedNode(keyCode, xPct, yPct, mode, turboMs))
                    }
                }
            } catch (_: Exception) {
                // Keep empty list on invalid JSON
            }
            return out
        }
    }
}
