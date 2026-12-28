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
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationSet
import android.view.animation.ScaleAnimation
import android.view.animation.TranslateAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class OverlayService : Service() {
    companion object {
        const val ACTION_SHOW = "com.zora.eploverlay.SHOW"
        const val ACTION_HIDE = "com.zora.eploverlay.HIDE"
        const val ACTION_TIMER_UPDATE = "com.zora.eploverlay.TIMER_UPDATE"
        private const val CHANNEL = "zora_overlay_channel"
        private const val NOTIFICATION_ID = 2601
    }

    private lateinit var wm: WindowManager
    private var overlay: LinearLayout? = null
    private val handler = Handler(Looper.getMainLooper())
    private var hideEvent: Runnable? = null
    private var clockView: TextView? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        createChannel()
        val notification = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, CHANNEL).setContentTitle("ZORA EPL Overlay aktif")
                .setContentText("Kontrol grafis pertandingan dari aplikasi")
                .setSmallIcon(android.R.drawable.ic_media_play).setOngoing(true).build()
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
            ACTION_TIMER_UPDATE -> clockView?.text = intent.getStringExtra("minute") ?: "00:00"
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
            background = shape(Color.rgb(28, 18, 40), 15)
            setPadding(dp(15), dp(11), dp(15), dp(10))
            elevation = dp(14).toFloat()
        }
        val accent = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(Color.rgb(210,255,70), Color.rgb(148,105,205), Color.rgb(210,255,70)))
        }
        root.addView(accent, LinearLayout.LayoutParams(-1, dp(3)))

        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(5))
        }
        top.addView(text("ZORA  /  LIVE", 10, Color.rgb(210, 255, 70), true), LinearLayout.LayoutParams(0, -2, 1f))
        clockView = text(minute, 12, Color.WHITE, true)
        top.addView(clockView)
        root.addView(top)

        if (type == "GOAL") {
            val goalRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val photoString = i.getStringExtra("photo")
            if (!photoString.isNullOrBlank()) {
                val photo = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    background = shape(0xFF51415F.toInt(), 12)
                    clipToOutline = true
                    try { setImageURI(Uri.parse(photoString)) } catch (_: Exception) {}
                }
                goalRow.addView(photo, LinearLayout.LayoutParams(dp(82), dp(82)).apply { rightMargin = dp(13) })
            }
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            details.addView(text("GOAL!", 34, Color.rgb(210,255,70), true))
            details.addView(text(i.getStringExtra("scorer") ?: "GOALSCORER", 17, Color.WHITE, true))
            val assist = i.getStringExtra("assist").orEmpty()
            if (assist.isNotBlank()) details.addView(text("ASSIST  •  $assist", 11, 0xFFD7CDDF.toInt(), false))
            goalRow.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            root.addView(goalRow)
        } else if (type == "SUB") {
            root.addView(text("SUBSTITUTION", 19, Color.rgb(210,255,70), true).apply {
                gravity = Gravity.CENTER; setPadding(0, dp(7), 0, dp(5))
            })
            val incoming = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            incoming.addView(text("↑", 22, Color.rgb(210,255,70), true))
            incoming.addView(text(i.getStringExtra("on") ?: "PLAYER ON", 15, Color.WHITE, true).apply { setPadding(dp(10),0,0,0) })
            root.addView(incoming)
            val outgoing = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            outgoing.addView(text("↓", 22, 0xFFFF9A9A.toInt(), true))
            outgoing.addView(text(i.getStringExtra("off") ?: "PLAYER OFF", 14, 0xFFD7CDDF.toInt(), false).apply { setPadding(dp(10),0,0,0) })
            root.addView(outgoing)
        }

        val score = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(9), 0, dp(3))
        }
        score.addView(text(home.uppercase(), 13, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        score.addView(text("$hs  :  $ascore", 24, Color.WHITE, true).apply { gravity = Gravity.CENTER })
        score.addView(text(away.uppercase(), 13, Color.WHITE, true).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(score)

        val drag = text("DRAG TO MOVE     × CLOSE", 9, 0xFFBFB5CA.toInt(), true).apply {
            gravity = Gravity.END; setPadding(0, dp(9), 0, 0)
            setOnClickListener { removeOverlay(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        root.addView(drag)

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = dp(42) }

        drag.setOnTouchListener(object : View.OnTouchListener {
            private var downX = 0f
            private var downY = 0f
            private var initialX = 0
            private var initialY = 0
            private var moved = false
            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX; downY = e.rawY
                        initialX = lp.x; initialY = lp.y; moved = false
                        return true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - downX).toInt()
                        val dy = (e.rawY - downY).toInt()
                        if (kotlin.math.abs(dx) + kotlin.math.abs(dy) > dp(5)) moved = true
                        lp.x = initialX + dx
                        lp.y = initialY + dy
                        try { wm.updateViewLayout(root, lp) } catch (_: Exception) {}
                        return true
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!moved && e.rawX > v.width * .70f) {
                            removeOverlay(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
                        }
                        return true
                    }
                }
                return true
            }
        })

        overlay = root
        try { wm.addView(root, lp) } catch (_: Exception) { overlay = null; stopSelf(); return }
        animateIn(root, type)
        if (type == "GOAL" || type == "SUB") {
            hideEvent?.let { handler.removeCallbacks(it) }
            val task = Runnable { animateOut(root) }
            hideEvent = task
            handler.postDelayed(task, if (type == "GOAL") 8500L else 7000L)
        }
    }

    private fun animateIn(view: View, type: String) {
        val set = AnimationSet(true).apply {
            addAnimation(AlphaAnimation(0f, 1f))
            addAnimation(TranslateAnimation(0f, 0f, -dp(if (type == "GOAL") 65 else 28).toFloat(), 0f))
            addAnimation(ScaleAnimation(.94f, 1f, .94f, 1f, Animation.RELATIVE_TO_SELF, .5f, Animation.RELATIVE_TO_SELF, .5f))
            duration = if (type == "GOAL") 620 else 420
            interpolator = android.view.animation.DecelerateInterpolator()
            fillAfter = true
        }
        view.startAnimation(set)
        if (type == "GOAL") {
            handler.postDelayed({
                if (overlay === view) {
                    val pulse = ScaleAnimation(1f, 1.025f, 1f, 1.025f,
                        Animation.RELATIVE_TO_SELF, .5f, Animation.RELATIVE_TO_SELF, .5f).apply {
                        duration = 420; repeatMode = Animation.REVERSE; repeatCount = 1
                    }
                    view.startAnimation(pulse)
                }
            }, 650L)
        }
    }

    private fun animateOut(view: View) {
        if (overlay !== view) return
        val out = AnimationSet(true).apply {
            addAnimation(AlphaAnimation(1f, 0f))
            addAnimation(TranslateAnimation(0f, 0f, 0f, -dp(32).toFloat()))
            duration = 360
            interpolator = android.view.animation.AccelerateInterpolator()
            fillAfter = true
        }
        out.setAnimationListener(object : Animation.AnimationListener {
            override fun onAnimationStart(animation: Animation?) {}
            override fun onAnimationRepeat(animation: Animation?) {}
            override fun onAnimationEnd(animation: Animation?) { if (overlay === view) removeOverlay() }
        })
        view.startAnimation(out)
    }

    private fun removeOverlay() {
        hideEvent?.let { handler.removeCallbacks(it) }
        hideEvent = null
        overlay?.let { it.clearAnimation(); try { wm.removeView(it) } catch (_: Exception) {} }
        overlay = null
        clockView = null
    }

    private fun text(value: String, size: Int, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size.toFloat(); setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif-condensed", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        includeFontPadding = false
    }

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), 0x557F6A91)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL, "ZORA Overlay", NotificationManager.IMPORTANCE_LOW))
        }
    }

    override fun onDestroy() {
        removeOverlay()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
