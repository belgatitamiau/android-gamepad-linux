package com.gamepadbridge

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.abs
import kotlin.math.roundToInt

class GamepadBridgeService : Service() {

    private val binder = LocalBinder()
    val gamepadManager = GamepadManager()
    private var networkClient: NetworkClient? = null
    private var senderThread: Thread? = null
    private val reconnectHandler = Handler(Looper.getMainLooper())
    private var lastHost: String? = null
    private var lastPort: Int = 60001
    private var userStopped = true
    private var reconnectAttempt = 0
    var onConnectionStateChanged: (() -> Unit)? = null
    var onSoundTrigger: ((Int) -> Unit)? = null

    @Volatile
    var connected: Boolean = false
        private set

    @Volatile
    var connecting: Boolean = false
        private set

    @Volatile
    var playerNumber: Int = 1
        private set

    @Volatile
    var connectionError: String? = null
        private set

    @Volatile
    var vibrationEnabled: Boolean = true

    // Rumble coalescing state. All of it is touched only from the main looper.
    private val rumbleHandler = Handler(Looper.getMainLooper())
    private var rumbleRunning = false

    private var rumbleMotor = 0
    // Raw amplitudes seen lately, on the main looper only. Used to rebuild the
    // game's own texture as a repeating waveform.
    private val rumbleSamples = ArrayDeque<Pair<Long, Int>>()
    private var rumbleTarget = 0
    private var rumbleStopAt = 0L
    private var rumbleLastChangeAt = 0L
    private var rumbleApplyTask: Runnable? = null
    private var rumbleStopTask: Runnable? = null
    private var rumbleRefreshTask: Runnable? = null

    inner class LocalBinder : Binder() {
        fun getService(): GamepadBridgeService = this@GamepadBridgeService
    }

    override fun onBind(intent: Intent): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Do not let the system recreate the service after the task is gone.
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Log.i(TAG, "Task removed, stopping the service")
        disconnect()
        super.onTaskRemoved(rootIntent)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        Log.i(TAG, "Service created")
    }

    fun connect(host: String, port: Int) {
        lastHost = host
        lastPort = port
        userStopped = false
        reconnectAttempt = 0
        reconnectHandler.removeCallbacksAndMessages(null)
        openConnection(host, port)
    }

    private fun openConnection(host: String, port: Int) {
        Log.i(TAG, "Connecting to $host:$port")
        networkClient?.stop()
        networkClient = null
        startForeground(NOTIF_ID, buildNotification())
        connected = false
        connecting = true
        playerNumber = 1
        connectionError = null
        onConnectionStateChanged?.invoke()
        networkClient = NetworkClient(
            host = host,
            port = port,
            onConnected = { playerNum ->
                Log.i(TAG, "Network connected as player $playerNum, starting state sender")
                connected = true
                connecting = false
                reconnectAttempt = 0
                playerNumber = playerNum
                connectionError = null
                onConnectionStateChanged?.invoke()
                onSoundTrigger?.invoke(playerNum)
                startStateSender()
            },
            onDisconnected = { ex ->
                connected = false
                connecting = false
                connectionError = simplifyError(ex)
                onConnectionStateChanged?.invoke()
                Log.e(TAG, "Network disconnected: $connectionError")
                maybeReconnect()
            },
            onVibrate = { strong, weak, duration ->
                if (vibrationEnabled) {
                    doVibrate(strong, weak, duration)
                }
            }
        )
        networkClient?.start()
    }

    /**
     * Retry a dropped connection a few times with exponential backoff.
     * The first connect attempt is not retried: if the user taps Connect and
     * the server is down, show the error instead of spinning.
     */
    private fun maybeReconnect() {
        if (userStopped) return
        val host = lastHost ?: return
        if (reconnectAttempt >= MAX_RECONNECT_ATTEMPTS) {
            Log.w(TAG, "Giving up after $MAX_RECONNECT_ATTEMPTS reconnect attempts")
            return
        }
        val delay = RECONNECT_BASE_DELAY_MS shl reconnectAttempt
        reconnectAttempt++
        connecting = true
        onConnectionStateChanged?.invoke()
        Log.i(TAG, "Reconnecting in ${delay}ms (attempt $reconnectAttempt/$MAX_RECONNECT_ATTEMPTS)")
        reconnectHandler.postDelayed({
            if (!userStopped && !connected) openConnection(host, lastPort)
        }, delay)
    }

    private fun startStateSender() {
        val thread = Thread({ ->
            var lastHeartbeat = 0L
            while (connected) {
                val now = System.currentTimeMillis()
                synchronized(gamepadManager) {
                    val activeSlots = gamepadManager.getActiveSlotIds()
                    if (activeSlots.isNotEmpty()) {
                        for (slot in activeSlots) {
                            val state = gamepadManager.getStateBySlot(slot) ?: continue
                            networkClient?.send(state)
                        }
                        lastHeartbeat = now
                    } else if (now - lastHeartbeat >= 1000L) {
                        networkClient?.send(GamepadState(gamepadId = playerNumber - 1))
                        lastHeartbeat = now
                    }
                }
                try {
                    Thread.sleep(SEND_INTERVAL_MS)
                } catch (_: InterruptedException) {
                }
            }
            Log.i(TAG, "State sender stopped")
        }, "state-sender")
        thread.start()
        senderThread = thread
    }

    fun disconnect() {
        Log.i(TAG, "Disconnecting")
        userStopped = true
        reconnectAttempt = 0
        reconnectHandler.removeCallbacksAndMessages(null)
        connected = false
        connecting = false
        playerNumber = 1
        networkClient?.stop()
        networkClient = null
        senderThread?.interrupt()
        senderThread = null
        rumbleHandler.post { stopRumble() }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        Log.i(TAG, "Service destroyed")
        disconnect()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL_ID, "KairoPad", NotificationManager.IMPORTANCE_LOW)
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("KairoPad")
            .setContentText("Gamepad forwarding active")
            .setSmallIcon(android.R.drawable.ic_menu_manage)
            .setOngoing(true)
            .apply {
                if (Build.VERSION.SDK_INT >= 31) {
                    setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
                }
            }
            .build()
    }

    /**
     * Games replay the rumble effect over and over: GTA sends the same play
     * request every 20-50 ms and signals "stop" by replaying it with amplitude
     * 0. Android restarts the hardware on every vibrate() call, so forwarding
     * each request verbatim turns a steady buzz into a 30 ms stutter.
     *
     * A longer effect does not help either: HyperOS ends any one-shot after
     * about one second (dumpsys reports "finished | duration: 1005ms" for a
     * 60 s effect). So the motor is driven with short effects and refreshed
     * while the game keeps asking for rumble.
     */
    private fun doVibrate(strong: Int, weak: Int, durationMs: Int) {
        val requested = if (durationMs <= 0) 0 else maxOf(strong, weak).coerceIn(0, 255)
        rumbleHandler.post { updateRumble(requested) }
    }

    private fun updateRumble(requested: Int) {
        val now = SystemClock.uptimeMillis()
        rumbleSamples.addLast(now to requested)
        while (rumbleSamples.isNotEmpty() &&
            (rumbleSamples.size > RUMBLE_TEXTURE_MAX_SAMPLES ||
                now - rumbleSamples.first().first > RUMBLE_TEXTURE_WINDOW_MS)
        ) {
            rumbleSamples.removeFirst()
        }
        // Every command, silence included, postpones the stop: the motor only
        // stops once the game has been quiet for RUMBLE_HOLD_MS. That rides out
        // a single zero report (~50 ms) and still reproduces real pauses.
        if (rumbleRunning) {
            rumbleStopAt = now + RUMBLE_HOLD_MS
            scheduleStop()
        }
        if (requested <= 0) return
        // Smooth the level used for change detection; the texture itself goes
        // to the vibrator as a waveform.
        rumbleTarget = if (rumbleTarget == 0) {
            requested
        } else {
            (rumbleTarget * 0.7 + requested * 0.3).roundToInt().coerceIn(1, 255)
        }
        if (!rumbleRunning) {
            startRumble()
            return
        }
        val level = shapeAmplitude(rumbleTarget)
        if (abs(level - rumbleMotor) < RUMBLE_AMP_STEP) {
            // Close enough: the running vibration (and its refresh) carries on.
            return
        }
        if (rumbleApplyTask != null) {
            return
        }
        // At most one amplitude change per RUMBLE_MIN_INTERVAL_MS.
        val wait = (rumbleLastChangeAt + RUMBLE_MIN_INTERVAL_MS - SystemClock.uptimeMillis())
            .coerceAtLeast(0L)
        val task = Runnable {
            rumbleApplyTask = null
            val next = shapeAmplitude(rumbleTarget)
            if (abs(next - rumbleMotor) >= RUMBLE_AMP_STEP) {
                changeRumble()
            }
        }
        rumbleApplyTask = task
        rumbleHandler.postDelayed(task, wait)
    }

    private fun startRumble() {
        // A fresh start must not inherit samples from the previous burst: mixing
        // a stop with the new level used to build a 0/amp loop that pulsed.
        rumbleSamples.clear()
        rumbleRunning = true
        rumbleLastChangeAt = SystemClock.uptimeMillis()
        rumbleStopAt = rumbleLastChangeAt + RUMBLE_HOLD_MS
        scheduleStop()
        issueRumble()
        scheduleRefresh()
    }

    private fun changeRumble() {
        rumbleLastChangeAt = SystemClock.uptimeMillis()
        issueRumble()
    }

    private fun scheduleRefresh() {
        rumbleRefreshTask?.let { rumbleHandler.removeCallbacks(it) }
        val task = Runnable {
            rumbleRefreshTask = null
            if (rumbleRunning) {
                // HyperOS already ended the previous one-shot, so re-issue it.
                issueRumble()
                scheduleRefresh()
            }
        }
        rumbleRefreshTask = task
        rumbleHandler.postDelayed(task, RUMBLE_REFRESH_MS)
    }

    private fun issueRumble() {
        val vibrator = findVibrator() ?: return
        try {
            val effect = buildEffect(vibrator)
            when {
                Build.VERSION.SDK_INT >= 33 -> {
                    // Without a usage hint Android maps the call to UNKNOWN, and
                    // devices with that channel turned off drop the vibration.
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
                        .build()
                    vibrator.vibrate(effect, attrs)
                }
                Build.VERSION.SDK_INT >= 26 -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(
                        effect,
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
                    )
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect)
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed: ${e.message}")
        }
    }

    /**
     * Replay the game's own amplitude sequence as one repeating waveform.
     *
     * Games build texture by changing the amplitude on a fixed tick (~20 Hz for
     * GTA). Feeding that sequence back as waveform steps lets the hardware
     * apply it without cancelling the motor, so ramps, noise and 0/amp pulses
     * keep their shape. Below the change threshold the amplitude is steady and
     * a plain one-shot is enough.
     */
    private fun buildEffect(vibrator: Vibrator): VibrationEffect {
        val samples = rumbleSamples.toList()
        if (samples.size >= 6 && vibrator.hasAmplitudeControl()) {
            val shaped = samples.map { shapeAmplitude(it.second) }
            if (shaped.max() - shaped.min() >= RUMBLE_TEXTURE_MIN_DELTA) {
                val intervals = samples.zipWithNext { a, b -> b.first - a.first }
                    .filter { it in 10..300 }
                    .sorted()
                val fallback = (if (intervals.isEmpty()) 50L
                else intervals[intervals.size / 2]).coerceIn(20L, 120L)
                val last = samples.takeLast(RUMBLE_TEXTURE_MAX_STEPS)
                val strong = IntArray(last.size) { shapeAmplitude(last[it].second) }
                // Keep the real timing between samples: 0/amp pulses depend on
                // their duty cycle, not on a uniform step.
                val durs = LongArray(last.size) { i ->
                    val next = if (i + 1 < last.size) last[i + 1].first else last[i].first + fallback
                    (next - last[i].first).coerceIn(10L, 200L)
                }
                rumbleMotor = strong.max()
                return VibrationEffect.createWaveform(durs, strong, 0)
            }
        }
        // No samples yet (fresh start) or a steady level: fall back to the last
        // requested level. createOneShot rejects amplitude 0.
        rumbleMotor = shapeAmplitude(samples.lastOrNull()?.second ?: rumbleTarget)
            .coerceIn(1, 255)
        return VibrationEffect.createOneShot(
            RUMBLE_MAX_MS.toLong(),
            if (vibrator.hasAmplitudeControl()) rumbleMotor
            else VibrationEffect.DEFAULT_AMPLITUDE
        )
    }

    private fun scheduleStop() {
        rumbleStopTask?.let { rumbleHandler.removeCallbacks(it) }
        val task = Runnable {
            rumbleStopTask = null
            if (rumbleStopAt != 0L && SystemClock.uptimeMillis() >= rumbleStopAt) {
                stopRumble()
            }
        }
        rumbleStopTask = task
        rumbleHandler.postDelayed(task, RUMBLE_HOLD_MS)
    }

    private fun cancelStop() {
        rumbleStopTask?.let { rumbleHandler.removeCallbacks(it) }
        rumbleStopTask = null
        rumbleStopAt = 0L
    }

    private fun stopRumble() {
        rumbleApplyTask?.let { rumbleHandler.removeCallbacks(it) }
        rumbleApplyTask = null
        rumbleStopTask?.let { rumbleHandler.removeCallbacks(it) }
        rumbleStopTask = null
        rumbleRefreshTask?.let { rumbleHandler.removeCallbacks(it) }
        rumbleRefreshTask = null
        rumbleStopAt = 0L
        rumbleRunning = false
        rumbleMotor = 0
        rumbleTarget = 0
        rumbleSamples.clear()
        try {
            findVibrator()?.cancel()
        } catch (e: Exception) {
            Log.w(TAG, "Vibration cancel failed: ${e.message}")
        }
    }

    private fun findVibrator(): Vibrator? {
        return if (Build.VERSION.SDK_INT >= 31) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private fun shapeAmplitude(requested: Int): Int = requested.coerceIn(0, 255)

    private fun simplifyError(ex: Exception?): String {
        val msg = ex?.message ?: return "Unknown error"
        val lower = msg.lowercase()
        return when {
            lower.contains("network is unreachable") -> "No connection (WiFi off?)"
            lower.contains("no route to host") -> "PC not on this network"
            lower.contains("connection refused") -> "Server not running on PC"
            lower.contains("failed to connect to") || lower.contains("timed out") -> "Can't reach PC — check firewall"
            lower.contains("permission denied") -> "Permission denied"
            lower.contains("reset") || lower.contains("broken pipe") -> "Connection lost"
            lower.contains("eof") || lower.contains("end of file") -> "Server disconnected"
            lower.contains("host not responding") -> "Host not responding — check firewall"
            else -> msg
        }
    }

    companion object {
        private const val TAG = "GBService"
        private const val CHANNEL_ID = "gamepad_bridge_channel"
        private const val NOTIF_ID = 1
        private const val MAX_RECONNECT_ATTEMPTS = 3
        private const val RECONNECT_BASE_DELAY_MS = 500L
        const val SEND_INTERVAL_MS = 16L
        // A single rumble request restarts the hardware, so only restart it for
        // real amplitude changes and keep one effect playing in between.
        // The game renders its texture as a 20 Hz swing between two levels.
        // Following that only restarts the motor; a third of the range is
        // already a real level change.
        private const val RUMBLE_AMP_STEP = 80          // ~31% of 255
        private const val RUMBLE_MIN_INTERVAL_MS = 250L
        // HyperOS ends a one-shot after ~1 s, so re-issue it while active.
        private const val RUMBLE_REFRESH_MS = 900L
        private const val RUMBLE_TEXTURE_WINDOW_MS = 500L
        private const val RUMBLE_TEXTURE_MAX_SAMPLES = 16
        private const val RUMBLE_TEXTURE_MAX_STEPS = 12
        private const val RUMBLE_WEAK_MS = 12L
        private const val RUMBLE_TEXTURE_MIN_DELTA = 40
        // Long enough to ride out a single zero report (games emit one every
        // ~50 ms while modulating), short enough to reproduce a real pause.
        private const val RUMBLE_HOLD_MS = 350L
        private const val RUMBLE_MAX_MS = 1_000
    }
}
