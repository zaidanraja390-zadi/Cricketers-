package com.example.data.remote

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicInteger

class SupabaseRealtimeClient(
    private val okHttpClient: OkHttpClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tableChangeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    val tableChangeEvents: SharedFlow<Unit> = _tableChangeEvents.asSharedFlow()

    private val refCounter = AtomicInteger(1)
    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null
    private var activeAccessToken: String? = null
    private var shouldBeConnected: Boolean = false
    private var reconnectAttempt: Int = 0

    @Synchronized
    fun connect(accessToken: String) {
        if (!SupabaseConfig.isConfigured || accessToken.isBlank()) return
        val tokenChanged = activeAccessToken != accessToken
        activeAccessToken = accessToken
        shouldBeConnected = true

        val existing = webSocket
        if (existing != null) {
            if (tokenChanged) {
                sendAccessTokenUpdate(existing, accessToken)
            }
            return
        }
        openSocket(accessToken)
    }

    @Synchronized
    fun disconnect() {
        shouldBeConnected = false
        activeAccessToken = null
        reconnectAttempt = 0
        reconnectJob?.cancel()
        reconnectJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.close(1000, "User signed out")
        webSocket = null
    }

    private fun openSocket(token: String) {
        val request = Request.Builder()
            .url(SupabaseConfig.realtimeWebSocketUrl)
            .build()

        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                sendJoinChannel(webSocket, token)
                startHeartbeat(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val json = runCatching { JSONObject(text) }.getOrNull() ?: return
                val event = json.optString("event", "")
                if (event == "postgres_changes") {
                    _tableChangeEvents.tryEmit(Unit)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                handleSocketClosed(webSocket)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                handleSocketClosed(webSocket)
            }
        })
    }

    private fun sendJoinChannel(ws: WebSocket, token: String) {
        val changesRule = JSONObject().apply {
            put("event", "*")
            put("schema", "public")
        }
        val config = JSONObject().apply {
            put("broadcast", JSONObject().apply { put("self", false) })
            put("presence", JSONObject().apply { put("key", "") })
            put("postgres_changes", JSONArray().apply { put(changesRule) })
        }
        val payload = JSONObject().apply {
            put("config", config)
            put("access_token", token)
        }
        val joinFrame = JSONObject().apply {
            put("topic", "realtime:public")
            put("event", "phx_join")
            put("payload", payload)
            put("ref", refCounter.getAndIncrement().toString())
        }
        ws.send(joinFrame.toString())
    }

    private fun sendAccessTokenUpdate(ws: WebSocket, token: String) {
        val frame = JSONObject().apply {
            put("topic", "realtime:public")
            put("event", "access_token")
            put("payload", JSONObject().apply { put("access_token", token) })
            put("ref", refCounter.getAndIncrement().toString())
        }
        ws.send(frame.toString())
    }

    private fun startHeartbeat(ws: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (isActive && shouldBeConnected) {
                delay(25_000L)
                val hb = JSONObject().apply {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", JSONObject())
                    put("ref", refCounter.getAndIncrement().toString())
                }
                if (!ws.send(hb.toString())) break
            }
        }
    }

    @Synchronized
    private fun handleSocketClosed(closedWs: WebSocket) {
        if (webSocket === closedWs) {
            webSocket = null
        }
        heartbeatJob?.cancel()
        heartbeatJob = null
        if (!shouldBeConnected) return

        reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(5)
        val backoffMs = 2_000L * reconnectAttempt
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            delay(backoffMs)
            val token = activeAccessToken
            if (shouldBeConnected && !token.isNullOrBlank() && webSocket == null) {
                openSocket(token)
            }
        }
    }
}
