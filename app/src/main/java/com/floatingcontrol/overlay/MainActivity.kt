package com.floatingcontrol.overlay

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {

    private lateinit var status: TextView
    private lateinit var start: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val pad = (24 * resources.displayMetrics.density).toInt()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(0xFF17191F.toInt())
        }

        val title = TextView(this).apply {
            text = "FLOATING CONTROL"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(0xFFFFFFFF.toInt())
        }

        status = TextView(this).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(0xFFB0B8C8.toInt())
            setPadding(0, pad / 2, 0, pad)
        }

        start = Button(this).apply {
            setOnClickListener { onStartClicked() }
        }

        val stop = Button(this).apply {
            text = "STOP FLOATING PANEL"
            setOnClickListener {
                stopService(Intent(this@MainActivity, OverlayService::class.java))
            }
        }

        layout.addView(title)
        layout.addView(status)
        layout.addView(start)
        layout.addView(stop)
        setContentView(layout)

        requestNotificationPermissionIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        // Re-check when the user comes back from the overlay settings screen.
        if (Settings.canDrawOverlays(this)) {
            status.text = "Overlay permission: granted"
            start.text = "START FLOATING PANEL"
        } else {
            status.text = "Overlay permission: not granted yet"
            start.text = "GRANT OVERLAY PERMISSION"
        }
    }

    private fun onStartClicked() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        // minSdk is 26, so a foreground service must be started this way.
        startForegroundService(Intent(this, OverlayService::class.java))
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }
}
