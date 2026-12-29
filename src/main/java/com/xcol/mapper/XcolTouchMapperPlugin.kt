package com.xcol.mapper

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import org.godotengine.godot.Godot
import org.godotengine.godot.plugin.GodotPlugin
import org.godotengine.godot.plugin.SignalInfo
import org.godotengine.godot.plugin.UsedByGodot

class XcolTouchMapperPlugin(godot: Godot) : GodotPlugin(godot) {

    init {
        XcolAccessibilityService.keyEventListener = { keyCode, action, deviceName ->
            runOnUiThread {
                emitSignal("gamepad_key_event", keyCode, action, deviceName)
            }
        }
    }

    override fun getPluginName(): String = "XcolTouchMapper"

    override fun getPluginSignals(): MutableSet<SignalInfo> {
        return mutableSetOf(
            SignalInfo(
                "gamepad_key_event",
                Integer::class.java,
                Integer::class.java,
                String::class.java
            )
        )
    }

    @UsedByGodot
    fun isServiceActive(): Boolean = GodotKeyMapperBridge.isServiceActive()

    @UsedByGodot
    fun isOverlayPermissionGranted(): Boolean {
        val act: Activity = activity ?: return false
        return Settings.canDrawOverlays(act)
    }

    @UsedByGodot
    fun dispatchTap(x: Float, y: Float): Boolean = GodotKeyMapperBridge.dispatchTap(x, y)

    @UsedByGodot
    fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean =
        GodotKeyMapperBridge.dispatchSwipe(x1, y1, x2, y2, durationMs)

    @UsedByGodot
    fun setMappingEnabled(enabled: Boolean) {
        GodotKeyMapperBridge.mappingEnabled = enabled
    }

    @UsedByGodot
    fun setProfileJson(json: String) {
        GodotKeyMapperBridge.setProfileJson(json)
    }

    @UsedByGodot
    fun openAccessibilitySettings() {
        val act: Activity = activity ?: return
        act.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    @UsedByGodot
    fun openOverlaySettings() {
        val act: Activity = activity ?: return
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${act.packageName}")
        )
        act.startActivity(intent)
    }
}
