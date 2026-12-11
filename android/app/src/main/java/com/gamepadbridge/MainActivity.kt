package com.gamepadbridge

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.hardware.input.InputManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.method.ScrollingMovementMethod
import android.util.Log
import android.view.GestureDetector
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity(), InputManager.InputDeviceListener {

    private val deviceAxes = mutableMapOf<Int, Set<Int>>()
    private lateinit var inputManager: InputManager
    private lateinit var prefs: SharedPreferences

    private lateinit var etHost: EditText
    private lateinit var etPort: EditText
    private lateinit var btnConnect: Button
    private lateinit var btnScanQR: ImageButton
    private lateinit var btnDisconnect: Button
    private lateinit var btnToggleLog: Button
    private lateinit var btnCloseOptions: ImageButton
    private lateinit var optionsScrim: View
    private lateinit var tvOptions: TextView
    private lateinit var tvLog: TextView
    private lateinit var tvPlayerNumber: TextView
    private lateinit var tvGamepadStatus: TextView
    private var blinkAnimator: ObjectAnimator? = null
    private lateinit var rootLayout: ConstraintLayout
    private lateinit var connectPanel: View
    private lateinit var optionsPanel: View
    private lateinit var swScreenOff: SwitchCompat
    private lateinit var swVibrate: SwitchCompat
    private lateinit var swBattery: SwitchCompat
    private lateinit var swSounds: SwitchCompat
    private lateinit var swPlayerSound: SwitchCompat
    private lateinit var connectProgress: ProgressBar
    private lateinit var tvConnectStatus: TextView
    private lateinit var btnCancelConnect: TextView
    private lateinit var btnDismissError: TextView
    private var connectAnimator: ValueAnimator? = null
    private var connectStatusTask: Runnable? = null
    private var connectStartedAt = 0L
    private var connectingHost = ""
    private var connectingPort = 0
    private var soundsEnabled = true
    private var playerSoundEnabled = false
    private lateinit var batteryBar: BatteryBar
    private var batteryEnabled = true
    private var batteryReceiverRegistered = false

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            applyBatteryLevel(intent)
        }
    }

    private lateinit var themeBlack: View
    private lateinit var themePink: View
    private lateinit var themeBlue: View
    private lateinit var themeYellow: View
    private lateinit var themeGreen: View
    private lateinit var themeCustom: View
    private lateinit var themeBlackO: View
    private lateinit var themePinkO: View
    private lateinit var themeBlueO: View
    private lateinit var themeYellowO: View
    private lateinit var themeGreenO: View
    private lateinit var themeCustomO: View
    private val allThemeViews = mutableListOf<View>()

    private var service: GamepadBridgeService? = null
    private lateinit var soundManager: SoundManager
    private var bound = false
    private var pendingConnect: Pair<String, Int>? = null
    private var connecting = false
    private var logVisible = false
    private var optionsVisible = false
    private var screenOff = false
    private var connectionError: String? = null
    private var pixelTypeface: Typeface? = null
    private val sbLog = StringBuilder()
    private var currentTheme = 0
    private var customAccent = 0xFF3B82F6.toInt()
    private lateinit var gestureDetector: GestureDetector
    private val uiHandler = Handler(Looper.getMainLooper())

    data class ThemeColors(
        val bg: Int, val bg2: Int, val accent: Int, val accent2: Int,
        val text: Int, val text2: Int, val name: String
    )

    private val themes = listOf(
        ThemeColors(0xFF000000.toInt(), 0xFF000000.toInt(), 0xFF999999.toInt(), 0xFF666666.toInt(), 0xFFDDDDDD.toInt(), 0xFFAAAAAA.toInt(), "OLED Black"),
        ThemeColors(0xFF1A0A12.toInt(), 0xFF2A0A1A.toInt(), 0xFFFF69B4.toInt(), 0xFFFF1493.toInt(), 0xFFF0D0D8.toInt(), 0xFFB06080.toInt(), "My Melody"),
        ThemeColors(0xFF0A1220.toInt(), 0xFF0A1A2A.toInt(), 0xFF69C4FF.toInt(), 0xFF1493FF.toInt(), 0xFFD0E0F0.toInt(), 0xFF6080B0.toInt(), "Cinnamoroll"),
        ThemeColors(0xFF1A140A.toInt(), 0xFF2A1A0A.toInt(), 0xFFFFD700.toInt(), 0xFFDAA520.toInt(), 0xFFF0E8D0.toInt(), 0xFFB09860.toInt(), "Sugarbunnies"),
        ThemeColors(0xFF0A140A.toInt(), 0xFF0F200A.toInt(), 0xFFAAFF00.toInt(), 0xFF66CC00.toInt(), 0xFFE8F0C0.toInt(), 0xFF88A040.toInt(), "Lime Green"),
    )

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = (binder as GamepadBridgeService.LocalBinder).getService()
            bound = true
            log("Service bound")
            service?.vibrationEnabled = swVibrate.isChecked
            service?.onConnectionStateChanged = { runOnUiThread {
                val srv = service
                if (srv?.connected == true) {
                    uiHandler.removeCallbacksAndMessages(null)
                }
                connectionError = srv?.connectionError
                connecting = srv?.connecting == true
                updateUI()
            } }
            service?.onSoundTrigger = { playerNum -> runOnUiThread {
                if (soundsEnabled) soundManager.playConnectedSequence(playerNum, playerSoundEnabled)
            } }
            pendingConnect?.let { (h, p) ->
                log("Pending connect to $h:$p")
                service?.connect(h, p)
                pendingConnect = null
            }
            updateUI()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service?.onConnectionStateChanged = null
            service = null
            bound = false
            connecting = false
            log("Service unbound")
            updateUI()
        }
    }

    private val qrLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) {
            val host = result.data?.getStringExtra(QRScannerActivity.EXTRA_HOST) ?: ""
            val port = result.data?.getIntExtra(QRScannerActivity.EXTRA_PORT, 0) ?: 0
            if (host.isNotEmpty() && port > 0) {
                etHost.setText(host)
                etPort.setText(port.toString())
                log("QR scanned: $host:$port")
                doConnect()
            }
        } else {
            log("QR scan cancelled")
            if (bound) {
                service?.disconnect()
            } else {
                pendingConnect = null
            }
            updateUI()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

        inputManager = getSystemService(Context.INPUT_SERVICE) as InputManager
        prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        soundManager = SoundManager(this)

        etHost = findViewById(R.id.etHost)
        etPort = findViewById(R.id.etPort)
        btnConnect = findViewById(R.id.btnConnect)
        btnScanQR = findViewById(R.id.btnScanQR)
        btnDisconnect = findViewById(R.id.btnDisconnect)
        btnToggleLog = findViewById(R.id.btnToggleLog)
        btnCloseOptions = findViewById(R.id.btnCloseOptions)
        tvOptions = findViewById(R.id.tvOptions)
        tvLog = findViewById(R.id.tvLog)
        tvLog.movementMethod = ScrollingMovementMethod()
        tvPlayerNumber = findViewById(R.id.tvPlayerNumber)
        tvGamepadStatus = findViewById(R.id.tvGamepadStatus)
        rootLayout = findViewById(R.id.rootLayout)
        connectPanel = findViewById(R.id.connectPanel)
        optionsPanel = findViewById(R.id.optionsPanel)
        optionsScrim = findViewById(R.id.optionsScrim)
        swScreenOff = findViewById(R.id.swScreenOff)
        swVibrate = findViewById(R.id.swVibrate)
        swBattery = findViewById(R.id.swBattery)
        swSounds = findViewById(R.id.swSounds)
        swPlayerSound = findViewById(R.id.swPlayerSound)
        connectProgress = findViewById(R.id.connectProgress)
        tvConnectStatus = findViewById(R.id.tvConnectStatus)
        btnCancelConnect = findViewById(R.id.btnCancelConnect)
        btnDismissError = findViewById(R.id.btnDismissError)
        batteryBar = findViewById(R.id.batteryBar)
        themeBlack = findViewById(R.id.themeBlack)
        themePink = findViewById(R.id.themePink)
        themeBlue = findViewById(R.id.themeBlue)
        themeYellow = findViewById(R.id.themeYellow)
        themeGreen = findViewById(R.id.themeGreen)
        themeCustom = findViewById(R.id.themeCustom)
        themeBlackO = findViewById(R.id.themeBlackO)
        themePinkO = findViewById(R.id.themePinkO)
        themeBlueO = findViewById(R.id.themeBlueO)
        themeYellowO = findViewById(R.id.themeYellowO)
        themeGreenO = findViewById(R.id.themeGreenO)
        themeCustomO = findViewById(R.id.themeCustomO)
        allThemeViews.addAll(listOf(themeBlack, themePink, themeBlue, themeYellow, themeGreen, themeCustom,
            themeBlackO, themePinkO, themeBlueO, themeYellowO, themeGreenO, themeCustomO))

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.setOnSystemUiVisibilityChangeListener { visibility ->
            if (visibility and View.SYSTEM_UI_FLAG_FULLSCREEN == 0 && !etHost.isFocused && !etPort.isFocused) {
                window.decorView.postDelayed({ hideSystemUI() }, 3000)
            }
        }
        hideSystemUI()

        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (screenOff) {
                    screenOff = false
                    swScreenOff.isChecked = false
                    runOnUiThread { updateUI() }
                    return true
                }
                if (service?.connected == true) {
                    screenOff = true
                    swScreenOff.isChecked = true
                    runOnUiThread { updateUI() }
                    return true
                }
                return false
            }
        })
        rootLayout.setOnTouchListener { _, event -> gestureDetector.onTouchEvent(event); false }
        rootLayout.isClickable = true
        rootLayout.isFocusable = true

        prefs.getString("host", "")?.takeIf { it.isNotEmpty() }?.let { savedHost ->
            etHost.setText(savedHost)
            etPort.setText(prefs.getInt("port", 60001).toString())
        }
        currentTheme = prefs.getInt("theme", 0).coerceIn(0, CUSTOM_THEME)
        customAccent = prefs.getInt("custom_accent", customAccent)
        val vibrateOn = prefs.getBoolean("vibrate", true)
        swVibrate.isChecked = vibrateOn
        service?.vibrationEnabled = vibrateOn
        batteryEnabled = prefs.getBoolean("show_battery", true)
        swBattery.isChecked = batteryEnabled
        soundsEnabled = prefs.getBoolean("sounds", true)
        playerSoundEnabled = prefs.getBoolean("player_sound", false)
        swSounds.isChecked = soundsEnabled
        swPlayerSound.isChecked = playerSoundEnabled
        swPlayerSound.isEnabled = soundsEnabled
        updateBatteryVisibility()
        updateBatteryLevel()
        logVisible = false
        tvLog.visibility = View.GONE
        pixelTypeface = ResourcesCompat.getFont(this, R.font.press_start_2p)
        applyTheme()

        themeBlack.setOnClickListener { selectTheme(0) }
        themePink.setOnClickListener { selectTheme(1) }
        themeBlue.setOnClickListener { selectTheme(2) }
        themeYellow.setOnClickListener { selectTheme(3) }
        themeGreen.setOnClickListener { selectTheme(4) }
        themeCustom.setOnClickListener { showColorPicker() }
        themeBlackO.setOnClickListener { selectTheme(0) }
        themePinkO.setOnClickListener { selectTheme(1) }
        themeBlueO.setOnClickListener { selectTheme(2) }
        themeYellowO.setOnClickListener { selectTheme(3) }
        themeGreenO.setOnClickListener { selectTheme(4) }
        themeCustomO.setOnClickListener { showColorPicker() }

        tvOptions.setOnClickListener { toggleOptions() }
        btnCloseOptions.setOnClickListener { toggleOptions() }
        optionsScrim.setOnClickListener { toggleOptions() }
        btnConnect.setOnClickListener { doConnect() }
        btnDisconnect.setOnClickListener { doDisconnect() }
        btnScanQR.setOnClickListener { scanQR() }
        btnToggleLog.setOnClickListener { toggleLog() }
        swScreenOff.setOnCheckedChangeListener { _, checked ->
            screenOff = checked
            applyScreenOff()
        }
        swVibrate.setOnCheckedChangeListener { _, checked ->
            prefs.edit().putBoolean("vibrate", checked).apply()
            service?.vibrationEnabled = checked
        }

        swBattery.setOnCheckedChangeListener { _, checked ->
            batteryEnabled = checked
            prefs.edit().putBoolean("show_battery", checked).apply()
            updateBatteryVisibility()
        }
        swSounds.setOnCheckedChangeListener { _, checked ->
            soundsEnabled = checked
            prefs.edit().putBoolean("sounds", checked).apply()
            swPlayerSound.isEnabled = checked
        }
        swPlayerSound.setOnCheckedChangeListener { _, checked ->
            playerSoundEnabled = checked
            prefs.edit().putBoolean("player_sound", checked).apply()
        }
        btnCancelConnect.setOnClickListener { cancelConnect() }
        btnDismissError.setOnClickListener {
            connectionError = null
            updateUI()
        }

        log("App started")
        batteryReceiverRegistered = true
        ContextCompat.registerReceiver(
            this,
            batteryReceiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        updateUI()
    }

    override fun onDestroy() {
        if (batteryReceiverRegistered) {
            unregisterReceiver(batteryReceiver)
            batteryReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        hideSystemUI()
        inputManager.registerInputDeviceListener(this, null)
        val savedHost = prefs.getString("host", "") ?: ""
        val savedPort = prefs.getInt("port", 60001)
        val autoDone = prefs.getBoolean("auto_connect_done", false)
        val isConn = isConnected() || isConnecting()

        if (savedHost.isNotEmpty() && !isConn && !autoDone) {
            prefs.edit().putBoolean("auto_connect_done", true).apply()
            etHost.setText(savedHost)
            etPort.setText(savedPort.toString())
            log("Auto-connecting to $savedHost:$savedPort...")
            startService(Intent(this, GamepadBridgeService::class.java))
            connectingHost = savedHost
            connectingPort = savedPort
            pendingConnect = Pair(savedHost, savedPort)
            if (!bound) {
                bindService(Intent(this, GamepadBridgeService::class.java), connection, BIND_AUTO_CREATE)
            } else {
                service?.connect(savedHost, savedPort)
                pendingConnect = null
            }
            updateUI()
        } else if (!bound) {
            bindService(Intent(this, GamepadBridgeService::class.java), connection, BIND_AUTO_CREATE)
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !etHost.isFocused && !etPort.isFocused) hideSystemUI()
    }

    override fun onPause() {
        super.onPause()
        blinkAnimator?.cancel()
        inputManager.unregisterInputDeviceListener(this)
        if (bound) {
            unbindService(connection)
            bound = false
        }
    }

    private fun hideSystemUI() {
        if (etHost.isFocused || etPort.isFocused) return
        window.decorView.systemUiVisibility = (
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_FULLSCREEN
            or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
            or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
        )
    }

    override fun onBackPressed() {
        if (optionsVisible) {
            toggleOptions()
            return
        }
        moveTaskToBack(true)
    }

    private fun selectTheme(index: Int) {
        currentTheme = index
        prefs.edit().putInt("theme", index).apply()
        applyTheme()
        log("Skin: ${themeFor(index).name}")
    }

    private fun themeFor(index: Int): ThemeColors =
        if (index == CUSTOM_THEME) customThemeColors(customAccent) else themes[index]

    private fun customThemeColors(accent: Int): ThemeColors {
        val hsv = FloatArray(3)
        Color.colorToHSV(accent, hsv)
        val hue = hsv[0]
        fun of(sat: Float, value: Float) = Color.HSVToColor(
            floatArrayOf(hue, sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
        )
        return ThemeColors(
            bg = of(0.35f, 0.07f),
            bg2 = of(0.32f, 0.12f),
            accent = accent,
            accent2 = of(hsv[1] * 0.9f, hsv[2] * 0.72f),
            text = of(0.08f, 0.93f),
            text2 = of(0.28f, 0.62f),
            name = "Custom"
        )
    }

    private fun applyCustomSwatch() {
        val rainbow = intArrayOf(
            0xFFEF4444.toInt(), 0xFFF59E0B.toInt(), 0xFFEAB308.toInt(),
            0xFF22C55E.toInt(), 0xFF06B6D4.toInt(), 0xFF3B82F6.toInt(), 0xFF8B5CF6.toInt()
        )
        listOf(themeCustom, themeCustomO).forEach { view ->
            view.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                colors = rainbow
            }
        }
    }

    private fun showColorPicker() {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val view = layoutInflater.inflate(R.layout.dialog_color_picker, null)
        val d = resources.displayMetrics.density
        val current = themeFor(currentTheme)
        view.background = GradientDrawable().apply {
            cornerRadius = 18f * d
            setColor((current.bg2 and 0x00FFFFFF) or 0xF4000000.toInt())
            setStroke((1f * d).toInt().coerceAtLeast(1), (current.accent and 0x00FFFFFF) or 0x33000000)
        }
        dialog.setContentView(view)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            setDimAmount(0.6f)
        }

        val picker = view.findViewById<ColorPickerView>(R.id.colorPicker)
        val hex = view.findViewById<TextView>(R.id.pcHex)
        val preview = view.findViewById<View>(R.id.pcPreview)
        val cancel = view.findViewById<Button>(R.id.pcCancel)
        val apply = view.findViewById<Button>(R.id.pcApply)

        val accent = themeFor(currentTheme).accent
        apply.background = GradientDrawable().apply {
            cornerRadius = 9f * d
            setColor(accent)
        }
        apply.setTextColor(if (Color.luminance(accent) > 0.5f) Color.BLACK else Color.WHITE)
        cancel.background = GradientDrawable().apply {
            cornerRadius = 9f * d
            setStroke((1f * d).toInt().coerceAtLeast(1), accent)
        }
        cancel.setTextColor(accent)

        fun showColor(color: Int) {
            hex.text = "#%06X".format(color and 0xFFFFFF)
            preview.background = GradientDrawable().apply {
                cornerRadius = 10f * d
                setColor(color)
                setStroke((1f * d).toInt().coerceAtLeast(1), 0x33FFFFFF)
            }
        }

        picker.setColor(if (currentTheme == CUSTOM_THEME) customAccent else accent)
        picker.onColorChanged = { showColor(it) }
        showColor(picker.color)

        cancel.setOnClickListener { dialog.dismiss() }
        apply.setOnClickListener {
            val hsv = FloatArray(3)
            Color.colorToHSV(picker.color, hsv)
            // keep the accent readable on a dark UI
            if (hsv[2] < 0.30f) hsv[2] = 0.30f
            if (hsv[1] > 0.95f) hsv[1] = 0.95f
            selectCustomTheme(Color.HSVToColor(hsv))
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun selectCustomTheme(color: Int) {
        customAccent = color
        currentTheme = CUSTOM_THEME
        prefs.edit().putInt("custom_accent", color).putInt("theme", CUSTOM_THEME).apply()
        applyTheme()
        log("Skin: custom #%06X".format(color and 0xFFFFFF))
    }

    private fun applyTheme() {
        val t = themeFor(currentTheme)
        applyCustomSwatch()
        rootLayout.setBackgroundColor(t.bg)
        setViewBg(connectPanel, t.bg2)
        setViewBg(tvLog, (t.bg and 0x00FFFFFF) or 0x88000000.toInt())

        val btnStyle = GradientDrawable().apply {
            setColor(t.accent)
            setStroke(1, t.accent2)
            cornerRadius = 8f
        }
        btnConnect.background = btnStyle
        btnConnect.setTextColor(0xFFFFFFFF.toInt())
        btnScanQR.background = null
        btnScanQR.setColorFilter(t.text)
        btnDisconnect.background = btnStyle
        btnDisconnect.setTextColor(0xFFFFFFFF.toInt())
        val logBtnStyle = GradientDrawable().apply {
            setColor(t.bg2)
            setStroke(1, t.accent)
            cornerRadius = 8f
        }
        btnToggleLog.background = logBtnStyle
        btnToggleLog.setTextColor(t.accent)

        val density = resources.displayMetrics.density
        optionsPanel.background = GradientDrawable().apply {
            cornerRadius = 18f * density
            setColor((t.bg2 and 0x00FFFFFF) or 0xF4000000.toInt())
            setStroke((1f * density).toInt().coerceAtLeast(1), (t.accent and 0x00FFFFFF) or 0x55000000)
        }
        btnCloseOptions.imageTintList = ColorStateList.valueOf(t.text)
        listOf(swScreenOff, swVibrate, swBattery, swSounds, swPlayerSound).forEach { sw ->
            sw.thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(t.accent, t.text2)
            )
            sw.trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf((t.accent and 0x00FFFFFF) or 0x66000000, (t.text2 and 0x00FFFFFF) or 0x33000000)
            )
        }

        tvLog.setTextColor(t.text2)
        tvPlayerNumber.setTextColor(t.accent)
        tvGamepadStatus.setTextColor(t.text2)
        connectProgress.progressTintList = ColorStateList.valueOf(t.accent)
        connectProgress.progressBackgroundTintList = ColorStateList.valueOf((t.text2 and 0x00FFFFFF) or 0x33000000)
        tvConnectStatus.setTextColor(t.text2)
        btnCancelConnect.setTextColor(t.accent)
        btnDismissError.setTextColor(t.accent)
        batteryBar.setAccentColor(t.accent)
        tvOptions.setTextColor(0xFFFFFFFF.toInt())
        val optStyle = GradientDrawable().apply {
            setColor(t.accent2)
            setStroke(1, t.accent)
            cornerRadius = 8f
        }
        tvOptions.background = optStyle

        allThemeViews.forEachIndexed { i, v ->
            val themeIdx = i % 6
            val bg = v.background?.mutate()
            if (bg is GradientDrawable) {
                bg.setStroke(if (themeIdx == currentTheme) 3 else 2, if (themeIdx == currentTheme) 0xFFFFFFFF.toInt() else t.text2)
            }
        }
    }

    private fun setViewBg(view: View?, color: Int) {
        if (view == null) return
        val bg = view.background?.mutate()
        if (bg is GradientDrawable) {
            bg.setColor(color)
        } else {
            view.setBackgroundColor(color)
        }
    }

    private fun applyScreenOff() {
        if (screenOff) {
            tvPlayerNumber.visibility = View.GONE
            tvOptions.visibility = View.GONE
            optionsPanel.visibility = View.GONE
            tvLog.visibility = View.GONE
            optionsVisible = false
            rootLayout.setBackgroundColor(Color.BLACK)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            updateBatteryVisibility()
        } else {
            if (service?.connected == true) {
                tvPlayerNumber.visibility = View.VISIBLE
                tvOptions.visibility = View.VISIBLE
            } else {
                connectPanel.visibility = View.VISIBLE
            }
            applyTheme()
            updateBatteryVisibility()
            tvLog.visibility = if (logVisible) View.VISIBLE else View.GONE
        }
    }

    private fun updateBatteryVisibility() {
        // Only while connected: the connect screen stays clean.
        batteryBar.visibility = if (batteryEnabled && isConnected()) View.VISIBLE else View.GONE
    }

    private fun updateBatteryLevel() {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager ?: return
        val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        if (pct in 0..100) batteryBar.setLevel(pct / 100f)
    }

    private fun applyBatteryLevel(intent: Intent?) {
        intent ?: return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level >= 0 && scale > 0) batteryBar.setLevel(level.toFloat() / scale)
    }

    private fun setOptionsVisible(visible: Boolean) {
        optionsVisible = visible
        optionsPanel.visibility = if (visible) View.VISIBLE else View.GONE
        optionsScrim.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) bringOverlayToFront()
    }

    private fun toggleOptions() = setOptionsVisible(!optionsVisible)

    /** The player label and the battery bar call bringToFront(), so the
     *  overlay order has to be re-applied whenever the panel is shown. */
    private fun bringOverlayToFront() {
        optionsScrim.bringToFront()
        batteryBar.bringToFront()
        optionsPanel.bringToFront()
    }

    private fun toggleLog() {
        logVisible = !logVisible
        tvLog.visibility = if (logVisible) View.VISIBLE else View.GONE
        btnToggleLog.text = if (logVisible) "Hide" else "Log"
    }

    private fun doConnect() {
        val host = etHost.text.toString().trim()
        val portStr = etPort.text.toString().trim()
        if (host.isEmpty() || portStr.isEmpty()) {
            log("ERROR: Enter IP and port")
            return
        }
        val port = portStr.toIntOrNull()
        if (port == null) {
            log("ERROR: Invalid port")
            return
        }
        prefs.edit().putString("host", host).putInt("port", port).apply()
        connectionError = null
        connectingHost = host
        connectingPort = port
        startService(Intent(this, GamepadBridgeService::class.java))
        pendingConnect = Pair(host, port)
        if (!bound) {
            bindService(Intent(this, GamepadBridgeService::class.java), connection, BIND_AUTO_CREATE)
        } else {
            service?.connect(host, port)
            pendingConnect = null
        }
        updateUI()
    }

    private fun startConnectingUi() {
        if (connectAnimator != null) return
        connectStartedAt = SystemClock.elapsedRealtime()
        connectProgress.visibility = View.VISIBLE
        tvConnectStatus.visibility = View.VISIBLE
        btnCancelConnect.visibility = View.VISIBLE
        connectProgress.progress = 0
        connectAnimator = ValueAnimator.ofInt(0, 92).apply {
            duration = 12000
            interpolator = DecelerateInterpolator()
            addUpdateListener { connectProgress.progress = it.animatedValue as Int }
            start()
        }
        val task = object : Runnable {
            override fun run() {
                val secs = ((SystemClock.elapsedRealtime() - connectStartedAt) / 1000).toInt()
                val host = connectingHost.ifEmpty { etHost.text.toString().trim() }
                val port = if (connectingPort != 0) connectingPort else etPort.text.toString().toIntOrNull() ?: 60001
                tvConnectStatus.text = "> TCP $host:$port  ·  waiting for player slot  ${secs}s"
                uiHandler.postDelayed(this, 500)
            }
        }
        connectStatusTask = task
        uiHandler.post(task)
    }

    private fun stopConnectingUi() {
        connectAnimator?.cancel()
        connectAnimator = null
        connectStatusTask?.let { uiHandler.removeCallbacks(it) }
        connectStatusTask = null
        connectProgress.visibility = View.GONE
        tvConnectStatus.visibility = View.GONE
        btnCancelConnect.visibility = View.GONE
    }

    private fun cancelConnect() {
        log("Connect cancelled")
        doDisconnect()
    }

    private fun doDisconnect() {
        log("Disconnecting...")
        pendingConnect = null
        connecting = false
        connectionError = null
        uiHandler.removeCallbacksAndMessages(null)
        screenOff = false
        swScreenOff.isChecked = false
        logVisible = false
        setOptionsVisible(false)
        tvLog.visibility = View.GONE
        btnToggleLog.text = "Log"
        if (bound) {
            service?.disconnect()
            unbindService(connection)
            bound = false
        }
        stopService(Intent(this, GamepadBridgeService::class.java))
        prefs.edit().putBoolean("auto_connect_done", false).apply()
        updateUI()
    }

    private fun scanQR() {
        qrLauncher.launch(Intent(this, QRScannerActivity::class.java))
    }

    private fun isConnecting(): Boolean {
        return if (bound) service?.connecting == true else (connecting || pendingConnect != null)
    }

    private fun isConnected(): Boolean {
        return service?.connected == true
    }

    /** SOURCE_GAMEPAD and SOURCE_KEYBOARD share the BUTTON class bit, so the
     *  source must match the whole gamepad/joystick mask, not a single bit. */
    private fun isGamepadSource(source: Int): Boolean =
        (source and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
            (source and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK

    private fun updateUI() {
        if (screenOff) {
            applyScreenOff()
            if (isConnected() && service?.gamepadManager?.hasSlots() == true) {
                tvGamepadStatus.visibility = View.GONE
                blinkAnimator?.cancel()
            }
            return
        }

        val connected = isConnected()
        val connectingNow = isConnecting()
        if (connectingNow) startConnectingUi() else stopConnectingUi()

        btnDismissError.visibility = if (connectionError != null && !connected && !connectingNow) View.VISIBLE else View.GONE
        btnConnect.isEnabled = !connected && !connectingNow
        btnScanQR.isEnabled = !connected && !connectingNow
        btnConnect.text = if (connectingNow) "..." else "Connect"
        connectPanel.visibility = if (connected || connectingNow || connectionError != null) View.GONE else View.VISIBLE
        tvOptions.visibility = if (connected) View.VISIBLE else View.GONE
        tvLog.visibility = if (connected && logVisible) View.VISIBLE else View.GONE

        if (connected) {
            connectionError = null
            tvPlayerNumber.typeface = pixelTypeface
            val playerNum = service?.playerNumber ?: 1
            tvPlayerNumber.text = "PLAYER $playerNum"
            tvPlayerNumber.visibility = View.VISIBLE
            tvPlayerNumber.bringToFront()
            tvPlayerNumber.textSize = 72f
            val hasGamepad = service?.gamepadManager?.hasSlots() == true
            if (hasGamepad) {
                tvGamepadStatus.visibility = View.GONE
                blinkAnimator?.cancel()
            } else {
                tvGamepadStatus.visibility = View.VISIBLE
                tvGamepadStatus.bringToFront()
                blinkAnimator?.cancel()
                blinkAnimator = ObjectAnimator.ofFloat(tvGamepadStatus, "alpha", 1f, 0f).apply {
                    duration = 500
                    repeatMode = ObjectAnimator.REVERSE
                    repeatCount = ObjectAnimator.INFINITE
                    start()
                }
            }
        } else if (connectingNow) {
            tvPlayerNumber.typeface = pixelTypeface
            tvPlayerNumber.text = "CONNECTING..."
            tvPlayerNumber.textSize = 36f
            tvPlayerNumber.visibility = View.VISIBLE
            tvPlayerNumber.bringToFront()
            tvGamepadStatus.visibility = View.GONE
            blinkAnimator?.cancel()
        } else if (connectionError != null) {
            tvPlayerNumber.text = connectionError
            tvPlayerNumber.typeface = Typeface.DEFAULT
            tvPlayerNumber.textSize = 28f
            tvPlayerNumber.visibility = View.VISIBLE
            tvPlayerNumber.bringToFront()
            tvGamepadStatus.visibility = View.GONE
            blinkAnimator?.cancel()
            // Keep the message until the user taps BACK, so it can be read.
            uiHandler.removeCallbacksAndMessages(null)
        } else {
            tvPlayerNumber.visibility = View.GONE
            tvGamepadStatus.visibility = View.GONE
            blinkAnimator?.cancel()
        }

        if (optionsVisible) bringOverlayToFront()
        updateBatteryVisibility()
        applyTheme()
    }

    private fun log(msg: String) {
        Log.i(TAG, msg)
        sbLog.append("[" + SimpleDateFormat("HH:mm:ss", Locale.US).format(Date()) + "] " + msg)
        sbLog.append('\n')
        if (sbLog.length > 5000) {
            sbLog.delete(0, sbLog.length / 2)
        }
        runOnUiThread {
            tvLog.text = sbLog.toString()
            tvLog.post { tvLog.scrollTo(0, tvLog.bottom) }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val kc = event.keyCode
        // Volume and media keys must pass through untouched
        if (kc == KeyEvent.KEYCODE_VOLUME_UP || kc == KeyEvent.KEYCODE_VOLUME_DOWN ||
            kc == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) {
            return super.dispatchKeyEvent(event)
        }
        if (isGamepadSource(event.source)) {
            handleGamepadKey(event)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (isGamepadSource(event.source)) {
            handleGamepadMotion(event)
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && isGamepadSource(event.source)) {
            handleGamepadKey(event)
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (event != null && isGamepadSource(event.source)) {
            handleGamepadKey(event)
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onGenericMotionEvent(event: MotionEvent?): Boolean {
        if (event != null && isGamepadSource(event.source)) {
            handleGamepadMotion(event)
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun handleGamepadKey(event: KeyEvent) {
        val srv = service ?: return
        val mgr = srv.gamepadManager
        val deviceId = event.deviceId
        val slot = mgr.getOrAssignSlot(deviceId)
        if (slot < 0) return
        if (tvGamepadStatus.visibility == View.VISIBLE) updateUI()
        val state = mgr.getStateBySlot(slot) ?: return
        val pressed = event.action == KeyEvent.ACTION_DOWN
        val repeat = event.repeatCount > 0
        if (repeat) return

        synchronized(mgr) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_A -> state.buttons = if (pressed) state.buttons or 1 else state.buttons and 1.inv()
                KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> state.buttons = if (pressed) state.buttons or 2 else state.buttons and 2.inv()
                KeyEvent.KEYCODE_BUTTON_X -> state.buttons = if (pressed) state.buttons or 4 else state.buttons and 4.inv()
                KeyEvent.KEYCODE_BUTTON_Y -> state.buttons = if (pressed) state.buttons or 8 else state.buttons and 8.inv()
                KeyEvent.KEYCODE_BUTTON_L1 -> state.buttons = if (pressed) state.buttons or 16 else state.buttons and 16.inv()
                KeyEvent.KEYCODE_BUTTON_R1 -> state.buttons = if (pressed) state.buttons or 32 else state.buttons and 32.inv()
                KeyEvent.KEYCODE_BUTTON_L2 -> {
                    state.buttons = if (pressed) state.buttons or 64 else state.buttons and 64.inv()
                    if (!pressed) state.leftTrigger = 0
                }
                KeyEvent.KEYCODE_BUTTON_R2 -> {
                    state.buttons = if (pressed) state.buttons or 128 else state.buttons and 128.inv()
                    if (!pressed) state.rightTrigger = 0
                }
                KeyEvent.KEYCODE_BUTTON_SELECT -> state.buttons = if (pressed) state.buttons or 256 else state.buttons and 256.inv()
                KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_MENU -> state.buttons = if (pressed) state.buttons or 512 else state.buttons and 512.inv()
                KeyEvent.KEYCODE_BUTTON_THUMBL -> state.buttons = if (pressed) state.buttons or 1024 else state.buttons and 1024.inv()
                KeyEvent.KEYCODE_BUTTON_THUMBR -> state.buttons = if (pressed) state.buttons or 2048 else state.buttons and 2048.inv()
                KeyEvent.KEYCODE_DPAD_UP -> state.buttons = if (pressed) state.buttons or 4096 else state.buttons and 4096.inv()
                KeyEvent.KEYCODE_DPAD_DOWN -> state.buttons = if (pressed) state.buttons or 8192 else state.buttons and 8192.inv()
                KeyEvent.KEYCODE_DPAD_LEFT -> state.buttons = if (pressed) state.buttons or 16384 else state.buttons and 16384.inv()
                KeyEvent.KEYCODE_DPAD_RIGHT -> state.buttons = if (pressed) state.buttons or 32768 else state.buttons and 32768.inv()
                KeyEvent.KEYCODE_BUTTON_MODE -> state.buttons = if (pressed) state.buttons or 65536 else state.buttons and 65536.inv()
                else -> {
                                return
                }
            }
        }
    }

    private fun handleGamepadMotion(event: MotionEvent) {
        val srv = service ?: return
        val mgr = srv.gamepadManager
        val deviceId = event.deviceId
        val slot = mgr.getOrAssignSlot(deviceId)
        if (slot < 0) return
        if (tvGamepadStatus.visibility == View.VISIBLE) updateUI()
        val state = mgr.getStateBySlot(slot) ?: return

        val axes = deviceAxes.getOrPut(deviceId) {
            InputDevice.getDevice(deviceId)
                ?.motionRanges
                ?.map { it.axis }
                ?.toSet()
                ?: emptySet()
        }

        val x = event.getAxisValue(MotionEvent.AXIS_X)
        val y = event.getAxisValue(MotionEvent.AXIS_Y)
        val hasRX = MotionEvent.AXIS_RX in axes
        val hasRY = MotionEvent.AXIS_RY in axes

        val (rx, ry) = if (hasRX && hasRY) {
            event.getAxisValue(MotionEvent.AXIS_RX) to event.getAxisValue(MotionEvent.AXIS_RY)
        } else {
            event.getAxisValue(MotionEvent.AXIS_Z) to event.getAxisValue(MotionEvent.AXIS_RZ)
        }

        val lz = event.getAxisValue(MotionEvent.AXIS_LTRIGGER)
        val rz = event.getAxisValue(MotionEvent.AXIS_RTRIGGER)
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)

        synchronized(mgr) {
            val f = 32767f
            state.leftStickX = (x * f).toInt().coerceIn(-32768, 32767).toShort()
            state.leftStickY = (y * f).toInt().coerceIn(-32768, 32767).toShort()
            state.rightStickX = (rx * f).toInt().coerceIn(-32768, 32767).toShort()
            state.rightStickY = (ry * f).toInt().coerceIn(-32768, 32767).toShort()

            if (lz >= 0f) {
                state.leftTrigger = (255 * lz).toInt().coerceIn(0, 255)
                state.buttons = if (state.leftTrigger > 30) state.buttons or 64 else state.buttons and 64.inv()
            }
            if (rz >= 0f) {
                state.rightTrigger = (255 * rz).toInt().coerceIn(0, 255)
                state.buttons = if (state.rightTrigger > 30) state.buttons or 128 else state.buttons and 128.inv()
            }

            state.buttons = state.buttons and 0xFFFF0FFF.toInt()
            if (hatY < 0f) state.buttons = state.buttons or 4096
            if (hatY > 0f) state.buttons = state.buttons or 8192
            if (hatX < 0f) state.buttons = state.buttons or 16384
            if (hatX > 0f) state.buttons = state.buttons or 32768

        }
    }

    override fun onInputDeviceAdded(deviceId: Int) {
        val dev = InputDevice.getDevice(deviceId)
        if (dev != null && isGamepadSource(dev.sources)) {
            val slot = service?.gamepadManager?.getOrAssignSlot(deviceId) ?: return
            if (slot >= 0) {
                Log.i(TAG, "Gamepad added: ${dev.name} (id=$deviceId) -> slot $slot")
            }
        }
        updateUI()
    }

    override fun onInputDeviceRemoved(deviceId: Int) {
        service?.gamepadManager?.releaseSlot(deviceId)
        deviceAxes.remove(deviceId)
        updateUI()
    }

    override fun onInputDeviceChanged(deviceId: Int) {
        updateUI()
    }

    companion object {
        private const val TAG = "GamepadBridge"
        private const val PREFS_NAME = "gb_prefs"
        private const val CUSTOM_THEME = 5
    }
}
