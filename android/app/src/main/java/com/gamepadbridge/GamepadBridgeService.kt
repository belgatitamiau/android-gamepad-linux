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
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import java.util.concurrent.ConcurrentLinkedQueue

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

    private fun doVibrate(strong: Int, weak: Int, durationMs: Int) {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        try {
            // All-zero payload (or zero duration) means "stop".
            if (durationMs <= 0 || (strong == 0 && weak == 0)) {
                vibrator.cancel()
                return
            }
            val amplitude = maxOf(strong, weak).coerceIn(1, 255)
            when {
                Build.VERSION.SDK_INT >= 33 -> {
                    // Without a usage hint Android maps the call to UNKNOWN, and
                    // devices with that channel turned off drop the vibration.
                    val effect = VibrationEffect.createOneShot(
                        durationMs.toLong(),
                        if (vibrator.hasAmplitudeControl()) amplitude
                        else VibrationEffect.DEFAULT_AMPLITUDE
                    )
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
                        .build()
                    vibrator.vibrate(effect, attrs)
                }
                Build.VERSION.SDK_INT >= 26 -> {
                    val effect = VibrationEffect.createOneShot(
                        durationMs.toLong(),
                        if (vibrator.hasAmplitudeControl()) amplitude
                        else VibrationEffect.DEFAULT_AMPLITUDE
                    )
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(
                        effect,
                        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build()
                    )
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(durationMs.toLong())
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Vibration failed: ${e.message}")
        }
    }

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
    }
}
