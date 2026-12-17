package com.floatingcontrol.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import kotlin.math.abs

class OverlayService : Service() {

    companion object {
        private const val CHANNEL_ID = "floating_control"
        private const val NOTIFICATION_ID = 1
        const val ACTION_STOP = "com.floatingcontrol.overlay.STOP"

        // Broadcast sent to the target app (e.g. your Mines demo game).
        // The target app must register a receiver for this action itself.
        const val ACTION_SET_OPACITY = "com.floatingcontrol.ACTION_SET_OPACITY"
        const val EXTRA_OPACITY = "opacity" // Int, 0..100
    }

    private var wm: WindowManager? = null
    private var currentView: View? = null

    // Kept across minimize/restore so the panel comes back where it was.
    private var posX = 0
    private var posY = 0
    private var opacity = 100

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate() {
        super.onCreate()

        // Must call startForeground() soon after startForegroundService(),
        // even if we stop right away, or Android crashes the app.
        startForegroundNotification()

        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }

        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        posX = dp(20)
        posY = dp(100)
        showPanel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) stopSelf()
        return START_NOT_STICKY
    }

    private fun startForegroundNotification() {
        val ch = NotificationChannel(
            CHANNEL_ID,
            "Floating Control",
            NotificationManager.IMPORTANCE_LOW
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(ch)

        val openApp = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, OverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Floating Control")
            .setContentText("Floating panel is running")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openApp)
            .addAction(
                Notification.Action.Builder(null, "Stop", stop).build()
            )
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                NOTIFICATION_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun overlayParams(width: Int, height: Int) =
        WindowManager.LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = posX
            y = posY
        }

    /** Replaces whatever is on screen (panel or mini icon) with [view]. */
    private fun swapView(view: View, lp: WindowManager.LayoutParams) {
        val manager = wm ?: return
        currentView?.let { old ->
            try { manager.removeView(old) } catch (_: Exception) {}
        }
        currentView = view
        manager.addView(view, lp)
    }

    private fun smallButton(label: String, onClick: () -> Unit) =
        Button(this).apply {
            text = label
            textSize = 16f
            minWidth = 0
            minimumWidth = 0
            minHeight = 0
            minimumHeight = 0
            setPadding(0, 0, 0, 0)
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(40))
            setOnClickListener { onClick() }
        }

    private fun showPanel() {
        val background = GradientDrawable().apply {
            setColor(Color.rgb(29, 32, 42))
            cornerRadius = dp(18).toFloat()
            setStroke(dp(1), Color.rgb(75, 85, 105))
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(12), dp(15), dp(15))
            this.background = background
        }

        // Header: drag handle + minimize + close
        val header = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "FLOAT CONTROL"
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, dp(40), 1f)
        }
        header.addView(title)
        header.addView(smallButton("–") { showMiniIcon() })
        header.addView(smallButton("×") { stopSelf() })
        root.addView(header)

        // Opacity controls
        val label = TextView(this).apply {
            textSize = 13f
            setTextColor(Color.WHITE)
            setPadding(0, dp(10), 0, dp(5))
        }
        root.addView(label)

        fun applyOpacity(value: Int) {
            opacity = value.coerceIn(0, 100)
            label.text = "Game Tile Opacity: $opacity%"
            sendOpacityToTarget(opacity)
        }

        val slider = SeekBar(this).apply {
            max = 100
            progress = opacity
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, value: Int, fromUser: Boolean) {
                    applyOpacity(value)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        }
        root.addView(slider)

        val quick = LinearLayout(this).apply { gravity = Gravity.CENTER }
        listOf(0, 30, 60, 100).forEach { value ->
            quick.addView(Button(this).apply {
                text = "$value%"
                textSize = 11f
                minWidth = 0
                minimumWidth = 0
                layoutParams = LinearLayout.LayoutParams(0, dp(44), 1f)
                setOnClickListener { slider.progress = value } // triggers applyOpacity
            })
        }
        root.addView(quick)

        applyOpacity(opacity)

        val lp = overlayParams(dp(290), WindowManager.LayoutParams.WRAP_CONTENT)
        header.setOnTouchListener(DragTouch(lp))
        swapView(root, lp)
    }

    /**
     * Tells the target app to change its own tiles' opacity.
     * Android doesn't let one app change another app's views directly,
     * so the target app listens for this broadcast and applies it itself.
     */
    private fun sendOpacityToTarget(value: Int) {
        sendBroadcast(
            Intent(ACTION_SET_OPACITY).putExtra(EXTRA_OPACITY, value)
        )
    }

    private fun showMiniIcon() {
        val lp = overlayParams(dp(58), dp(58))

        val mini = TextView(this).apply {
            text = "FC"
            textSize = 16f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.rgb(40, 100, 190))
            }
        }
        // Drag to move, tap to open the full panel again.
        mini.setOnTouchListener(DragTouch(lp) { showPanel() })

        swapView(mini, lp)
    }

    /** Drags the overlay window; calls [onTap] if the finger didn't move. */
    private inner class DragTouch(
        private val lp: WindowManager.LayoutParams,
        private val onTap: (() -> Unit)? = null
    ) : View.OnTouchListener {

        private val slop = ViewConfiguration.get(this@OverlayService).scaledTouchSlop
        private var startX = 0
        private var startY = 0
        private var touchX = 0f
        private var touchY = 0f
        private var moved = false

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouch(v: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    if (!moved && abs(dx) < slop && abs(dy) < slop) return true
                    moved = true
                    lp.x = startX + dx.toInt()
                    lp.y = startY + dy.toInt()
                    posX = lp.x
                    posY = lp.y
                    currentView?.let { wm?.updateViewLayout(it, lp) }
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        v.performClick()
                        onTap?.invoke()
                    }
                    return true
                }
            }
            return false
        }
    }

    override fun onDestroy() {
        currentView?.let { view ->
            try { wm?.removeView(view) } catch (_: Exception) {}
        }
        currentView = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
