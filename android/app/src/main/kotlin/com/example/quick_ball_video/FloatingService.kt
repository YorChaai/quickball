package com.example.quick_ball_video

import android.app.*
import android.content.*
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.IBinder
import android.os.SystemClock
import android.os.Handler
import android.os.Looper
import android.view.*
import android.widget.*
import kotlin.math.abs
import org.json.JSONArray

class FloatingService : Service() {
    private lateinit var window: WindowManager
    private lateinit var layout: LinearLayout
    private lateinit var params: WindowManager.LayoutParams
    private var expanded = false
    private val menuViews = mutableListOf<View>()
    private var trashView: View? = null
    private var lastSession: MediaSession.Token? = null
    private var anchoredRight = false
    private val idleHandler = Handler(Looper.getMainLooper())
    private var faded = false
    private var reopenAfterFade = false
    private val idleAction = Runnable {
        if (getSharedPreferences("quickball", MODE_PRIVATE).getBoolean("autoFade", true)) {
            reopenAfterFade = expanded
            expanded = false
            render()
            faded = true
            layout.animate().alpha(0.1f).setDuration(300).start()
        }
    }
    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun opacity() = getSharedPreferences("quickball", MODE_PRIVATE).getInt("opacity", 100).coerceIn(10, 100) / 100f
    private fun awake() {
        layout.animate().cancel()
        layout.alpha = opacity()
        menuViews.forEach { it.alpha = opacity() }
        idleHandler.removeCallbacks(idleAction)
        if (getSharedPreferences("quickball", MODE_PRIVATE).getBoolean("autoFade", true)) {
            idleHandler.postDelayed(idleAction, 5000)
        }
    }
    private fun square() = getSharedPreferences("quickball", MODE_PRIVATE).getString("shape", "circle") == "square"
    private fun menuPoints(): List<Pair<Int, Int>> {
        return listOf(
            0 to -44, 44 to -44, 44 to 0, 44 to 44, 0 to 44,
            0 to -88, 88 to -44, 88 to 44, 0 to 88,
            44 to -88, 88 to -88, 88 to 0, 44 to 88, 88 to 88
        )
    }

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel("floating", "Kontrol video mengambang", NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(this, "floating")
            .setContentTitle("Quick Ball Video aktif")
            .setContentText("Ketuk untuk membuka pengaturan")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentIntent(open).setOngoing(true).build()
        startForeground(1, notification)
        window = getSystemService(WINDOW_SERVICE) as WindowManager
        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START; x = dp(10); y = dp(200) }
        layout = object : LinearLayout(this) {
            override fun dispatchTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    val restoreMenu = faded && reopenAfterFade
                    faded = false
                    awake()
                    if (restoreMenu) {
                        expanded = true
                        render()
                    }
                    return true
                }
                return super.dispatchTouchEvent(event)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
        }
        render()
        window.addView(layout, params)
        awake()
    }

    private fun button(text: String, action: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = if (square()) GradientDrawable.RECTANGLE else GradientDrawable.OVAL
                if (square()) cornerRadius = dp(8).toFloat()
                setColor(0xE6223038.toInt())
            }
            layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        awake()
                        view.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start()
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> view.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                }
                false
            }
            setOnClickListener { action() }
        }
    }

    private fun render() {
        clearMenu()
        layout.removeAllViews()
        val handle = button(if (expanded) "×" else "▶") {
            expanded = !expanded
            render()
        }
        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var reopenAfterDrag = false
        handle.setOnTouchListener { view, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    faded = false
                    awake()
                    view.animate().scaleX(0.88f).scaleY(0.88f).setDuration(90).start()
                    initialX = params.x; initialY = params.y
                    touchX = event.rawX; touchY = event.rawY; moved = false
                    reopenAfterDrag = expanded
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX; val dy = event.rawY - touchY
                    if (!moved && (abs(dx) > dp(5) || abs(dy) > dp(5))) {
                        moved = true
                        if (expanded) {
                            expanded = false
                            clearMenu()
                            (view as? TextView)?.text = "▶"
                        }
                    }
                    if (moved) {
                        idleHandler.removeCallbacks(idleAction)
                        showTrash()
                        params.x = (initialX + dx.toInt()).coerceIn(0, (resources.displayMetrics.widthPixels - dp(40)).coerceAtLeast(0))
                        params.y = (initialY + dy.toInt()).coerceIn(0, (resources.displayMetrics.heightPixels - dp(40)).coerceAtLeast(0))
                        window.updateViewLayout(layout, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    awake()
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                    if (!moved) view.performClick()
                    else {
                        val trashX = resources.displayMetrics.widthPixels / 2f
                        val trashY = resources.displayMetrics.heightPixels - dp(90).toFloat()
                        val dropped = abs(event.rawX - trashX) < dp(60) && abs(event.rawY - trashY) < dp(65)
                        hideTrash()
                        if (dropped) {
                            stopSelf()
                            return@setOnTouchListener true
                        }
                        anchoredRight = params.x + dp(20) >= resources.displayMetrics.widthPixels / 2
                        params.x = if (!anchoredRight) 0
                            else (resources.displayMetrics.widthPixels - dp(40)).coerceAtLeast(0)
                        window.updateViewLayout(layout, params)
                        if (reopenAfterDrag) {
                            expanded = true
                            render()
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.animate().scaleX(1f).scaleY(1f).setDuration(160).start()
                    hideTrash()
                    true
                }
                else -> false
            }
        }
        layout.addView(handle)
        if (expanded) showMenu()
    }

    private fun clearMenu() {
        menuViews.forEach { window.removeViewImmediate(it) }
        menuViews.clear()
    }

    private fun showMenu() {
        clearMenu()
        val seconds = getSharedPreferences("quickball", MODE_PRIVATE).getInt("seconds", 5)
        val available: Map<String, Pair<String, () -> Unit>> = mapOf(
            "back" to ("−${seconds}s" to { seek(-seconds) }),
            "play" to ("▶" to { setPlaying(true) }),
            "pause" to ("Ⅱ" to { setPlaying(false) }),
            "playpause" to ("⏯" to { togglePlayback() }),
            "forward" to ("+${seconds}s" to { seek(seconds) }),
            "back3" to ("−3s" to { seek(-3) }),
            "forward3" to ("+3s" to { seek(3) }),
            "back10" to ("−10s" to { seek(-10) }),
            "forward10" to ("+10s" to { seek(10) }),
            "back60" to ("−1m" to { seek(-60) }),
            "forward60" to ("+1m" to { seek(60) }),
            "settings" to ("⚙" to { startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }),
            "close" to ("×" to { expanded = false; render() }),
            "previous" to ("|◀" to { skip(false) }),
            "next" to ("▶|" to { skip(true) }),
            "speed" to ("1.5×" to { speed() })
        )
        val saved = getSharedPreferences("quickball", MODE_PRIVATE).getString("actions", null)
        val keys = try {
            if (saved == null) listOf("back", "play", "pause", "forward", "settings")
            else JSONArray(saved).let { json -> (0 until json.length()).map { json.getString(it) } }
        } catch (_: Exception) { listOf("back", "play", "pause", "forward", "settings") }
        val savedSlots = getSharedPreferences("quickball", MODE_PRIVATE).getString("slots", null)
        val slotKeys = try {
            if (savedSlots == null) keys
            else JSONArray(savedSlots).let { json -> (0 until json.length()).map { json.getString(it) } }
        } catch (_: Exception) { keys }
        val width = resources.displayMetrics.widthPixels
        val height = resources.displayMetrics.heightPixels
        val direction = if (params.x + dp(20) < width / 2) 1 else -1
        val points = menuPoints()
        val visible = points.filterIndexed { index, _ -> slotKeys.getOrNull(index)?.let { available.containsKey(it) } == true }
        if (visible.isNotEmpty()) {
            val minY = visible.minOf { dp(it.second) }
            val maxY = visible.maxOf { dp(it.second) }
            val lower = (-minY).coerceAtLeast(0)
            val upper = (height - dp(40) - maxY).coerceAtLeast(lower)
            val safeY = params.y.coerceIn(lower, upper)
            if (safeY != params.y) {
                params.y = safeY
                if (layout.isAttachedToWindow) window.updateViewLayout(layout, params)
            }
        }
        slotKeys.take(points.size).forEachIndexed { index, key ->
            val (label, action) = available[key] ?: return@forEachIndexed
            val point = points[index]
            val xOffset = dp(point.first)
            val yOffset = dp(point.second)
            val x = (params.x + direction * xOffset).toInt()
                .coerceIn(0, (width - dp(40)).coerceAtLeast(0))
            val y = (params.y + yOffset).toInt()
                .coerceIn(0, (height - dp(40)).coerceAtLeast(0))
            val menuParams = WindowManager.LayoutParams(
                dp(40), dp(40), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT
            ).apply { gravity = Gravity.TOP or Gravity.START; this.x = x; this.y = y }
            val view = button(label, action)
            view.alpha = opacity()
            window.addView(view, menuParams)
            menuViews.add(view)
        }
    }

    private fun showTrash() {
        if (trashView != null) return
        val view = TextView(this).apply {
            text = "🗑"
            textSize = 24f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xDD8B3030.toInt())
            }
        }
        val trashParams = WindowManager.LayoutParams(
            dp(56), dp(56), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (resources.displayMetrics.widthPixels - dp(56)) / 2
            y = resources.displayMetrics.heightPixels - dp(118)
        }
        window.addView(view, trashParams)
        trashView = view
    }

    private fun hideTrash() {
        trashView?.let { window.removeView(it) }
        trashView = null
    }

    private fun controller(): MediaController? {
        return try {
            val manager = getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
            val sessions = manager.getActiveSessions(ComponentName(this, MediaAccessService::class.java))
                .filter {
                    val state = it.playbackState
                    state != null && state.state != PlaybackState.STATE_ERROR &&
                        state.state != PlaybackState.STATE_NONE && state.actions != 0L
                }
            val playing = sessions.filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            val selected = when {
                playing.size == 1 -> playing.first()
                playing.size > 1 -> { toast("Beberapa media sedang diputar. Jeda yang lain dahulu."); null }
                lastSession != null && sessions.any { it.sessionToken == lastSession } ->
                    sessions.first { it.sessionToken == lastSession }
                sessions.size == 1 -> sessions.first()
                sessions.isEmpty() -> { toast("Tidak ada sesi media. Putar video terlebih dahulu."); null }
                else -> { toast("Ada beberapa sesi media. Putar media yang ingin dikendalikan."); null }
            }
            if (selected != null) lastSession = selected.sessionToken
            selected
        } catch (_: SecurityException) {
            toast("Aktifkan akses notifikasi untuk Quick Ball Video."); null
        }
    }

    private fun setPlaying(play: Boolean) {
        val c = controller() ?: return
        val state = c.playbackState ?: run { toast("Status video belum tersedia."); return }
        if (play) {
            if (state.state == PlaybackState.STATE_PLAYING) return
            if (state.actions and PlaybackState.ACTION_PLAY == 0L) { toast("Aplikasi ini tidak menyediakan play."); return }
            c.transportControls.play()
        } else {
            if (state.state == PlaybackState.STATE_PAUSED) return
            if (state.actions and PlaybackState.ACTION_PAUSE == 0L) { toast("Aplikasi ini tidak menyediakan pause."); return }
            c.transportControls.pause()
        }
    }

    private fun togglePlayback() {
        val c = controller() ?: return
        val state = c.playbackState ?: run { toast("Status video belum tersedia."); return }
        val playing = state.state == PlaybackState.STATE_PLAYING
        val action = if (playing) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY
        if (state.actions and action != 0L) {
            if (playing) c.transportControls.pause() else c.transportControls.play()
        } else if (state.actions and PlaybackState.ACTION_PLAY_PAUSE != 0L) {
            c.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
            c.dispatchMediaButtonEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        } else {
            toast("Aplikasi ini tidak menyediakan play/pause.")
        }
    }

    private fun seek(seconds: Int) {
        val c = controller() ?: return
        val state = c.playbackState ?: run { toast("Status video belum tersedia."); return }
        if (state.actions and PlaybackState.ACTION_SEEK_TO == 0L || state.position < 0) {
            toast("Video ini tidak menyediakan kontrol lompat."); return
        }
        val elapsed = if (state.state == PlaybackState.STATE_PLAYING && state.lastPositionUpdateTime > 0)
            ((SystemClock.elapsedRealtime() - state.lastPositionUpdateTime) * state.playbackSpeed).toLong() else 0L
        val duration = c.metadata?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        var target = (state.position + elapsed + seconds * 1000L).coerceAtLeast(0L)
        if (duration > 0) target = target.coerceAtMost(duration)
        c.transportControls.seekTo(target)
    }

    private fun skip(next: Boolean) {
        val c = controller() ?: return
        val state = c.playbackState ?: run { toast("Status video belum tersedia."); return }
        val action = if (next) PlaybackState.ACTION_SKIP_TO_NEXT else PlaybackState.ACTION_SKIP_TO_PREVIOUS
        if (state.actions and action == 0L) { toast("Video ini tidak mendukung tombol tersebut."); return }
        if (next) c.transportControls.skipToNext() else c.transportControls.skipToPrevious()
    }

    private fun speed() {
        val c = controller() ?: return
        val state = c.playbackState ?: run { toast("Status video belum tersedia."); return }
        if (state.actions and PlaybackState.ACTION_SET_PLAYBACK_SPEED == 0L) {
            toast("Aplikasi ini tidak menyediakan kontrol kecepatan untuk video ini."); return
        }
        val value = if (state.playbackSpeed >= 1.4f) 1f else 1.5f
        c.transportControls.setPlaybackSpeed(value)
        toast("Kecepatan diminta: ${value}×")
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Handler(Looper.getMainLooper()).post {
            if (!::layout.isInitialized || !layout.isAttachedToWindow) return@post
            val width = resources.displayMetrics.widthPixels
            val height = resources.displayMetrics.heightPixels
            params.x = if (anchoredRight) (width - dp(40)).coerceAtLeast(0) else 0
            params.y = params.y.coerceIn(0, (height - dp(40)).coerceAtLeast(0))
            window.updateViewLayout(layout, params)
            if (expanded) showMenu()
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        idleHandler.removeCallbacksAndMessages(null)
        hideTrash()
        clearMenu()
        if (::layout.isInitialized) window.removeView(layout)
        super.onDestroy()
    }
}
