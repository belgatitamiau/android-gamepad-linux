package com.gamepadbridge

import android.util.Log
import java.io.DataInputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentLinkedQueue

class NetworkClient(
    private val host: String,
    private val port: Int,
    private val onConnected: (Int) -> Unit,
    private val onDisconnected: (Exception?) -> Unit,
    private val onVibrate: ((Int, Int, Int) -> Unit)? = null
) {
    private var socket: Socket? = null
    private var outputStream: OutputStream? = null
    private var inputStream: InputStream? = null
    private var connectThread: Thread? = null
    private var sendThread: Thread? = null
    private var watchThread: Thread? = null
    private var receiveThread: Thread? = null
    @Volatile
    private var lastRecvOk = 0L
    @Volatile
    private var running = false
    @Volatile
    private var expectedStop = false
    private val sendQueue = ConcurrentLinkedQueue<ByteArray>()

    fun start() {
        running = true
        lastRecvOk = System.currentTimeMillis()
        val thread = Thread({ ->
            try {
                Log.i(TAG, "Connecting to $host:$port...")
                val sock = Socket()
                sock.connect(InetSocketAddress(host, port), TIMEOUT_MS)
                sock.tcpNoDelay = true
                sock.keepAlive = true
                socket = sock
                outputStream = sock.getOutputStream()
                inputStream = sock.getInputStream()
                val playerByte = inputStream?.read() ?: 1
                val playerNum = playerByte.coerceIn(1, 4)
                Log.i(TAG, "Connected to $host:$port as player $playerNum")
                onConnected(playerNum)
                sendLoop()
                watchConnection()
                receiveLoop()
            } catch (e: Exception) {
                Log.e(TAG, "Connection failed: ${e.message}")
                running = false
                if (!expectedStop) onDisconnected(e)
            }
        }, "net-connect")
        thread.start()
        connectThread = thread
    }

    private fun receiveLoop() {
        val stream = inputStream ?: return
        val dataInput = DataInputStream(stream)
        receiveThread = Thread({
            try {
                while (running) {
                    val cmd = stream.read()
                    if (cmd == -1) {
                        running = false
                        break
                    }
                    lastRecvOk = System.currentTimeMillis()
                    when (cmd.toChar()) {
                        'A' -> {
                            // keepalive from the server; the timestamp above is enough
                        }
                        'V' -> {
                            // 'V' + strong + weak + duration (u16 little-endian)
                            val payload = ByteArray(4)
                            dataInput.readFully(payload)
                            val strong = payload[0].toInt() and 0xFF
                            val weak = payload[1].toInt() and 0xFF
                            val duration = (payload[2].toInt() and 0xFF) or
                                ((payload[3].toInt() and 0xFF) shl 8)
                            Log.d(TAG, "Vibration: strong=$strong weak=$weak duration=${duration}ms")
                            onVibrate?.invoke(strong, weak, duration)
                        }
                        else -> {
                            Log.d(TAG, "Unknown command from server: ${cmd.toChar()} (0x%02x)".format(cmd))
                        }
                    }
                }
            } catch (e: Exception) {
                if (running) {
                    Log.e(TAG, "Receive error: ${e.message}")
                }
            }
        }, "net-receive")
        receiveThread?.start()
    }

    private fun sendLoop() {
        val thread = Thread({ ->
            try {
                while (running) {
                    val data = sendQueue.poll()
                    if (data == null) {
                        Thread.sleep(1)
                    } else {
                        try {
                            outputStream?.write(data)
                            outputStream?.flush()
                        } catch (e: Exception) {
                            Log.e(TAG, "Send failed: ${e.message}")
                            running = false
                        }
                    }
                }
            } finally {
                cleanup()
            }
        }, "net-send")
        thread.start()
        sendThread = thread
    }

    private fun watchConnection() {
        var reported = false
        watchThread = Thread({
            while (running) {
                Thread.sleep(500)
                if (!running) break
                val silence = System.currentTimeMillis() - lastRecvOk
                if (silence > SERVER_SILENCE_MS) {
                    Log.w(TAG, "No data from server for ${silence}ms, disconnecting")
                    running = false
                }
            }
            if (!expectedStop && !reported) {
                reported = true
                onDisconnected(SocketException("Host not responding"))
            }
        }, "net-watch")
        watchThread?.start()
    }

    fun send(state: GamepadState) {
        if (running) {
            sendQueue.offer(state.toByteArray())
        }
    }

    fun stop() {
        expectedStop = true
        running = false
        cleanup()
    }

    private fun cleanup() {
        try { outputStream?.close() } catch (_: Exception) {}
        try { inputStream?.close() } catch (_: Exception) {}
        try { socket?.close() } catch (_: Exception) {}
        outputStream = null
        inputStream = null
        socket = null
        Log.i(TAG, "Disconnected")
    }

    companion object {
        private const val TAG = "NetworkClient"
        private const val TIMEOUT_MS = 5000
        private const val SERVER_SILENCE_MS = 3000L
    }
}
