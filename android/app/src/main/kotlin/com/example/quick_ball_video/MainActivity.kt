package com.example.quick_ball_video

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.ComponentName
import android.app.NotificationManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel
import org.json.JSONArray

class MainActivity : FlutterActivity() {
    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "quickball/control").setMethodCallHandler { call, result ->
            val prefs = getSharedPreferences("quickball", MODE_PRIVATE)
            when (call.method) {
                "status" -> {
                    val manager = getSystemService(NotificationManager::class.java)
                    result.success(mapOf(
                        "overlay" to Settings.canDrawOverlays(this),
                        "media" to manager.isNotificationListenerAccessGranted(ComponentName(this, MediaAccessService::class.java)),
                        "seconds" to prefs.getInt("seconds", 5),
                        "actions" to readActions(),
                        "slots" to readSlots(),
                        "opacity" to prefs.getInt("opacity", 100),
                        "autoFade" to prefs.getBoolean("autoFade", true),
                        "shape" to prefs.getString("shape", "circle")
                    ))
                }
                "overlayPermission" -> {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                    result.success(null)
                }
                "mediaPermission" -> {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                    result.success(null)
                }
                "save" -> {
                    prefs.edit().putInt("seconds", (call.argument<Int>("seconds") ?: 5).coerceIn(1, 600)).apply()
                    val opacity = call.argument<Int>("opacity")
                    val autoFade = call.argument<Boolean>("autoFade")
                    if (opacity != null) prefs.edit().putInt("opacity", opacity.coerceIn(10, 100)).apply()
                    if (autoFade != null) prefs.edit().putBoolean("autoFade", autoFade).apply()
                    val shape = call.argument<String>("shape")
                    if (shape == "circle" || shape == "square") prefs.edit().putString("shape", shape).apply()
                    val allowed = setOf("back", "play", "pause", "playpause", "forward", "settings", "close", "previous", "next", "speed",
                        "back3", "forward3", "back10", "forward10", "back60", "forward60")
                    val actions = call.argument<List<String>>("actions")
                    if (actions != null && actions.size in 4..9 && actions.distinct().size == actions.size && actions.all { it in allowed }) {
                        prefs.edit().putString("actions", JSONArray(actions).toString()).apply()
                        val slots = call.argument<List<String>>("slots")
                        if (slots != null && slots.size == 14 &&
                            slots.filter { it.isNotEmpty() }.toSet() == actions.toSet() &&
                            slots.count { it.isNotEmpty() } == actions.size) {
                            prefs.edit().putString("slots", JSONArray(slots).toString()).apply()
                        }
                    }
                    result.success(null)
                }
                "start" -> {
                    if (!Settings.canDrawOverlays(this)) result.error("permission", "Izinkan tampil di atas aplikasi lain terlebih dahulu.", null)
                    else {
                        startForegroundService(Intent(this, FloatingService::class.java))
                        result.success(null)
                    }
                }
                "stop" -> {
                    stopService(Intent(this, FloatingService::class.java))
                    result.success(null)
                }
                else -> result.notImplemented()
            }
        }
    }

    private fun readActions(): List<String> {
        val fallback = listOf("back", "play", "pause", "forward", "settings")
        return try {
            val json = JSONArray(getSharedPreferences("quickball", MODE_PRIVATE).getString("actions", null) ?: return fallback)
            (0 until json.length()).map { json.getString(it) }
        } catch (_: Exception) { fallback }
    }

    private fun readSlots(): List<String> {
        return try {
            val json = JSONArray(getSharedPreferences("quickball", MODE_PRIVATE).getString("slots", null) ?: return emptyList())
            (0 until json.length()).map { json.getString(it) }
        } catch (_: Exception) { emptyList() }
    }
}
