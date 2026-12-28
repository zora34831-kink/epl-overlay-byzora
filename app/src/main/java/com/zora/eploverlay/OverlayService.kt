package com.zora.eploverlay

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class OverlayService : Service() {
    companion object {
        const val ACTION_SHOW = "com.zora.eploverlay.SHOW"
        const val ACTION_HIDE = "com.zora.eploverlay.HIDE"
        private const val CHANNEL = "zora_overlay_channel"
        private const val NOTIFICATION_ID = 2601
    }

    private lateinit var wm: WindowManager
    private var overlay: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private val handler = Handler(Looper.getMainLooper())
    private var hideEvent: Runnable? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL)
                .setContentTitle("ZORA EPL Overlay aktif")
                .setContentText("Kontrol grafis pertandingan dari aplikasi")
                .setSmallIcon(android.R.drawable.ic_media_play)
                .setOngoing(true).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle("ZORA EPL Overlay aktif")
                .setSmallIcon(android.R.drawable.ic_media_play).build()
        }
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else startForeground(NOTIFICATION_ID, notification)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_HIDE -> {
                removeOverlay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_SHOW -> render(intent)
        }
        return START_NOT_STICKY
    }

    private fun render(i: Intent) {
        val type = i.getStringExtra("type") ?: "SCORE"
        val home = i.getStringExtra("home") ?: "HOME"
        val away = i.getStringExtra("away") ?: "AWAY"
        val hs = i.getStringExtra("hs") ?: "0"
        val ascore = i.getStringExtra("as") ?: "0"
        val minute = i.getStringExtra("minute") ?: "00:00"

        removeOverlay()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = shape(Color.rgb(28, 18, 40), 16)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            elevation = dp(12).toFloat()
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(text("ZORA  /  LIVE", 10, Color.rgb(210, 255, 70), true), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(text(minute, 12, Color.WHITE, true))
        root.addView(top)

        if (type == "GOAL") {
            val event = text("GOAL!", 30, Color.rgb(210, 255, 70), true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(4), 0, 0)
            }
            root.addView(event)
            root.addView(text(i.getStringExtra("scorer") ?: "GOALSCORER", 17, Color.WHITE, true).apply { gravity = Gravity.CENTER })
            val assist = i.getStringExtra("assist").orEmpty()
            if (assist.isNotBlank()) root.addView(text("ASSIST  •  $assist", 11, 0xFFD7CDDF.toInt(), false).apply { gravity = Gravity.CENTER })
        } else if (type == "SUB") {
            root.addView(text("SUBSTITUTION", 18, Color.rgb(210, 255, 70), true).apply { gravity = Gravity.CENTER; setPadding(0, dp(5), 0, dp(3)) })
            root.addView(text("↑  " + (i.getStringExtra("on") ?: "PLAYER ON"), 14, Color.WHITE, true))
            root.addView(text("↓  " + (i.getStringExtra("off") ?: "PLAYER OFF"), 14, 0xFFD7CDDF.toInt(), false))
        }

        val score = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, dp(2))
        }
        score.addView(text(home.uppercase(), 13, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        score.addView(text("$hs  :  $ascore", 23, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        score.addView(text(away.uppercase(), 13, Color.WHITE, true).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(score)

        val close = text("×  CLOSE", 10, 0xFFBFB5CA.toInt(), true).apply {
            gravity = Gravity.END; setPadding(0, dp(8), 0, 0)
            setOnClickListener { removeOverlay(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        root.addView(close)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(42)
        }
        root.setOnTouchListener(object : View.OnTouchListener {
            private var startY = 0
            private var initialY = 0
            override fun onTouch(v: View, event: MotionEvent): Boolean {
                when (event.action) {
                    MotionEvent.ACTION_DOWN -> { startY = event.rawY.toInt(); initialY = lp.y; return true }
                    MotionEvent.ACTION_MOVE -> {
                        lp.y = initialY + event.rawY.toInt() - startY
                        try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                        return true
                    }
                }
                return false
            }
        })
        overlay = root
        params = lp
        try { wm.addView(root, lp) } catch (_: Exception) { overlay = null; stopSelf(); return }

        if (type == "GOAL" || type == "SUB") {
            hideEvent?.let { handler.removeCallbacks(it) }
            val task = Runnable { removeOverlay() }
            hideEvent = task
            handler.postDelayed(task, 6500L)
        }
    }

    private fun removeOverlay() {
        hideEvent?.let { handler.removeCallbacks(it) }
        hideEvent = null
        overlay?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        overlay = null
        params = null
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-condensed", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        includeFontPadding = false
    }

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), 0x557F6A91)
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "ZORA Overlay", NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
