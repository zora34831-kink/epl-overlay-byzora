package com.zora.eploverlay

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var home: EditText
    private lateinit var away: EditText
    private lateinit var homeScore: EditText
    private lateinit var awayScore: EditText
    private lateinit var minute: EditText
    private lateinit var scorer: EditText
    private lateinit var assist: EditText
    private lateinit var playerOut: EditText
    private lateinit var playerIn: EditText
    private var playerPhoto: Uri? = null
    private lateinit var timerLabel: TextView
    private val timerHandler = Handler(Looper.getMainLooper())
    private var elapsedSeconds = 0L
    private var startedAt = 0L
    private var timerRunning = false
    private val timerPrefs by lazy { getSharedPreferences("match_clock", MODE_PRIVATE) }
    private val timerTick = object : Runnable {
        override fun run() {
            if (timerRunning) {
                timerLabel.text = timerText()
                publishTimer()
                timerHandler.postDelayed(this, 1000L)
            }
        }
    }

    private val purple = Color.rgb(55, 26, 82)
    private val ink = Color.rgb(25, 18, 34)
    private val lime = Color.rgb(210, 255, 70)
    private val photoRequest = 721

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        elapsedSeconds = timerPrefs.getLong("elapsed", 0L)
        timerRunning = timerPrefs.getBoolean("running", false)
        startedAt = timerPrefs.getLong("started_at", 0L)
        if (timerRunning && startedAt > 0L) timerHandler.post(timerTick) else timerRunning = false
        buildScreen()
    }

    private fun buildScreen() {
        val scroll = ScrollView(this).apply { setBackgroundColor(ink) }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(20), dp(18), dp(28))
        }
        scroll.addView(page)
        setContentView(scroll)

        page.addView(TextView(this).apply {
            text = "ZORA  /  MATCH GRAPHICS"
            setTextColor(lime); textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            letterSpacing = .16f
        })
        page.addView(TextView(this).apply {
            text = "EPL OVERLAY 2026"
            setTextColor(Color.WHITE); textSize = 29f
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            setPadding(0, dp(5), 0, dp(2))
        })
        page.addView(TextView(this).apply {
            text = "MANUAL BROADCAST CONTROL  •  ANIMATED GRAPHICS"
            setTextColor(0xFFBDB4C7.toInt()); textSize = 10f
        })
        page.addView(section("MATCH SETUP"))
        home = field(page, "HOME CLUB", "Arsenal")
        away = field(page, "AWAY CLUB", "Liverpool")
        val scoreRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        homeScore = field(scoreRow, "HOME SCORE", "0", true)
        awayScore = field(scoreRow, "AWAY SCORE", "0", true)
        page.addView(scoreRow)
        page.addView(section("LIVE MATCH CLOCK"))
        timerLabel = TextView(this).apply {
            text = timerText(); textSize = 30f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(lime); gravity = android.view.Gravity.CENTER
            background = rounded(0xFF30263A.toInt(), 12)
            setPadding(dp(12), dp(14), dp(12), dp(14))
        }
        page.addView(timerLabel, LinearLayout.LayoutParams(-1, -2))
        actionButton(page, "KICK-OFF / RESUME", lime, ink) { startTimer() }
        actionButton(page, "PAUSE", 0xFF3B3542.toInt(), Color.WHITE) { pauseTimer() }
        val periodRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actionButton(periodRow, "HALF-TIME", 0xFF59416F.toInt(), Color.WHITE) { halfTime() }
        actionButton(periodRow, "SECOND HALF", 0xFF59416F.toInt(), Color.WHITE) { secondHalf() }
        page.addView(periodRow)
        actionButton(page, "FULL-TIME", 0xFF7A48B8.toInt(), Color.WHITE) { fullTime() }
        actionButton(page, "RESET MATCH CLOCK", 0xFF3B3542.toInt(), Color.WHITE) { resetTimer() }
        minute = field(page, "MANUAL TIME OVERRIDE (OPTIONAL)", "00:00")

        page.addView(section("GOAL EVENT"))
        scorer = field(page, "GOALSCORER", "Player name")
        assist = field(page, "ASSIST (OPTIONAL)", "Player name")
        actionButton(page, "CHOOSE PLAYER PHOTO", 0xFF3B3542.toInt(), Color.WHITE) { choosePhoto() }
        actionButton(page, "SHOW ANIMATED GOAL", lime, ink) { sendOverlay("GOAL") }

        page.addView(section("SUBSTITUTION"))
        playerOut = field(page, "PLAYER OFF", "Player name")
        playerIn = field(page, "PLAYER ON", "Player name")
        actionButton(page, "SHOW SUBSTITUTION", 0xFF7A48B8.toInt(), Color.WHITE) {
            sendOverlay("SUB")
        }

        page.addView(section("SCOREBOARD"))
        actionButton(page, "SHOW ANIMATED SCORE", Color.WHITE, purple) {
            sendOverlay("SCORE")
        }
        actionButton(page, "HIDE OVERLAY", 0xFF3B3542.toInt(), Color.WHITE) {
            val intent = Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_HIDE)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        }
        page.addView(TextView(this).apply {
            text = "Pilih foto pemain dari galeri untuk grafik GOAL. Overlay dapat digeser dan animasi tampil otomatis."
            setTextColor(0xFFAAA1B4.toInt()); textSize = 12f
            setPadding(0, dp(16), 0, 0)
        })
    }

    private fun choosePhoto() {
        val pick = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "image/*"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(pick, photoRequest)
    }

    @Deprecated("Legacy callback used for broad Android compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == photoRequest && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}
                playerPhoto = uri
                Toast.makeText(this, "Foto pemain dipilih", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun section(label: String): TextView = TextView(this).apply {
        text = label
        setTextColor(lime); textSize = 11f; typeface = Typeface.DEFAULT_BOLD
        letterSpacing = .12f
        setPadding(0, dp(24), 0, dp(10))
    }

    private fun field(parent: ViewGroup, label: String, hint: String, compact: Boolean = false): EditText {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(if (compact) dp(5) else 0, dp(3), if (compact) dp(5) else 0, dp(7))
        }
        wrap.addView(TextView(this).apply {
            text = label; setTextColor(0xFFBEB5C7.toInt()); textSize = 10f
            typeface = Typeface.DEFAULT_BOLD
        })
        val edit = EditText(this).apply {
            setSingleLine(true); setTextSize(15f); setTextColor(Color.WHITE)
            setHintTextColor(0xFF8E8499.toInt()); setHint(hint)
            setPadding(dp(12), 0, dp(12), 0)
            background = rounded(0xFF30263A.toInt(), 10)
            if (label.contains("SCORE")) inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        wrap.addView(edit, LinearLayout.LayoutParams(-1, dp(48)))
        val lp = if (compact) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(-1, -2)
        parent.addView(wrap, lp)
        return edit
    }

    private fun actionButton(parent: LinearLayout, label: String, bg: Int, fg: Int, action: () -> Unit) {
        val button = Button(this).apply {
            text = label; textSize = 12f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(fg); background = rounded(bg, 12)
            isAllCaps = false; setOnClickListener { action() }
        }
        val lp = LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(8) }
        parent.addView(button, lp)
    }

    private fun sendOverlay(type: String) {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Izinkan Display over other apps terlebih dahulu", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val intent = Intent(this, OverlayService::class.java).apply {
            action = OverlayService.ACTION_SHOW
            putExtra("type", type)
            putExtra("home", value(home, "HOME"))
            putExtra("away", value(away, "AWAY"))
            putExtra("hs", value(homeScore, "0"))
            putExtra("as", value(awayScore, "0"))
            putExtra("minute", if (timerRunning || elapsedSeconds > 0L) timerText() else value(minute, "00:00"))
            putExtra("scorer", value(scorer, "GOAL"))
            putExtra("assist", value(assist, ""))
            putExtra("off", value(playerOut, "PLAYER OFF"))
            putExtra("on", value(playerIn, "PLAYER ON"))
            playerPhoto?.let { putExtra("photo", it.toString()) }
        }
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
    }

    private fun currentSeconds(): Long =
        elapsedSeconds + if (timerRunning) ((SystemClock.elapsedRealtime() - startedAt) / 1000L).coerceAtLeast(0L) else 0L

    private fun timerText(): String {
        val total = currentSeconds()
        val mins = total / 60L
        val secs = total % 60L
        return when {
            mins > 90L -> "90+${mins - 90L}'"
            mins >= 90L -> "90:${secs.toString().padStart(2, '0')}"
            mins > 45L -> "45+${mins - 45L}'"
            mins >= 45L -> "45:${secs.toString().padStart(2, '0')}"
            else -> "${mins.toString().padStart(2, '0')}:${secs.toString().padStart(2, '0')}"
        }
    }

    private fun saveTimer() {
        timerPrefs.edit().putLong("elapsed", elapsedSeconds).putBoolean("running", timerRunning)
            .putLong("started_at", startedAt).apply()
    }

    private fun publishTimer() {
        if (!::timerLabel.isInitialized) return
        val value = timerText()
        timerLabel.text = value
        val intent = Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_TIMER_UPDATE)
            .putExtra("minute", value)
        try { startService(intent) } catch (_: Exception) {}
        saveTimer()
    }

    private fun startTimer() {
        if (timerRunning) return
        timerRunning = true
        startedAt = SystemClock.elapsedRealtime()
        saveTimer()
        timerHandler.removeCallbacks(timerTick)
        timerHandler.post(timerTick)
    }

    private fun pauseTimer() {
        if (!timerRunning) return
        elapsedSeconds = currentSeconds()
        timerRunning = false
        startedAt = 0L
        timerHandler.removeCallbacks(timerTick)
        publishTimer()
        saveTimer()
    }

    private fun halfTime() {
        pauseTimer()
        elapsedSeconds = 45L * 60L
        publishTimer()
        saveTimer()
    }

    private fun secondHalf() {
        if (currentSeconds() < 45L * 60L) elapsedSeconds = 45L * 60L
        timerRunning = false
        startedAt = 0L
        saveTimer()
        startTimer()
        publishTimer()
    }

    private fun fullTime() {
        pauseTimer()
        if (elapsedSeconds < 90L * 60L) elapsedSeconds = 90L * 60L
        publishTimer()
        saveTimer()
    }

    private fun resetTimer() {
        timerHandler.removeCallbacks(timerTick)
        timerRunning = false
        startedAt = 0L
        elapsedSeconds = 0L
        publishTimer()
        saveTimer()
    }

    override fun onDestroy() {
        timerHandler.removeCallbacks(timerTick)
        super.onDestroy()
    }

    private fun value(edit: EditText, fallback: String) = edit.text.toString().trim().ifBlank { fallback }
    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
