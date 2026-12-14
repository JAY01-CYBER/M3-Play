/*
 * M3Play — Music, thoughtfully crafted.
 * SPDX-License-Identifier: GPL-3.0-only
 *
 * This file is part of M3Play. See the repository LICENSE for terms.
 * Existing copyright and attribution notices are preserved below.
 */

package com.my.kizzy.gateway

import com.my.kizzy.gateway.entities.Heartbeat
import com.my.kizzy.gateway.entities.Identify.Companion.toIdentifyPayload
import com.my.kizzy.gateway.entities.Payload
import com.my.kizzy.gateway.entities.Ready
import com.my.kizzy.gateway.entities.Resume
import com.my.kizzy.gateway.entities.op.OpCode
import com.my.kizzy.gateway.entities.op.OpCode.DISPATCH
import com.my.kizzy.gateway.entities.op.OpCode.HEARTBEAT
import com.my.kizzy.gateway.entities.op.OpCode.HELLO
import com.my.kizzy.gateway.entities.op.OpCode.IDENTIFY
import com.my.kizzy.gateway.entities.op.OpCode.INVALID_SESSION
import com.my.kizzy.gateway.entities.op.OpCode.PRESENCE_UPDATE
import com.my.kizzy.gateway.entities.op.OpCode.RECONNECT
import com.my.kizzy.gateway.entities.op.OpCode.RESUME
import com.my.kizzy.gateway.entities.presence.Presence
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocketSession
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.jsonPrimitive
import java.util.concurrent.atomic.AtomicBoolean
import java.util.logging.Level
import java.util.logging.Level.INFO
import java.util.logging.Logger
import kotlin.coroutines.CoroutineContext
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

open class DiscordWebSocket(
    token: String,
    private val appId: String = "1447278780795064401",
) : CoroutineScope {
    private val cleanToken = token.trim().removeSurrounding("\"").let { raw ->
        if (raw.startsWith("Bearer ", ignoreCase = true) || raw.count { it == '.' } >= 2) raw else "Bearer $raw"
    }
    private val gatewayUrl = "wss://gateway.discord.gg/?v=10&encoding=json"

    @Volatile
    private var websocket: DefaultClientWebSocketSession? = null

    @Volatile
    private var sequence = 0

    @Volatile
    private var sessionId: String? = null

    @Volatile
    private var heartbeatInterval = 0L

    @Volatile
    private var resumeGatewayUrl: String? = null

    @Volatile
    private var heartbeatJob: Job? = null

    @Volatile
    private var connected = false

    @Volatile
    private var manuallyClosed = false

    @Volatile
    private var reconnectAttempts = 0

    private val connecting = AtomicBoolean(false)
    private val scopeJob = SupervisorJob()

    private val client: HttpClient = HttpClient {
        install(WebSockets)
    }
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    override val coroutineContext: CoroutineContext
        get() = scopeJob + Dispatchers.Default

    fun connect() {
        if (manuallyClosed) return
        if (isSocketConnectedToAccount() || !connecting.compareAndSet(false, true)) return

        launch {
            try {
                Logger.getLogger("Kizzy").log(INFO, "Gateway: Connect called")
                val url = resumeGatewayUrl ?: gatewayUrl
                val session = client.webSocketSession(url)
                websocket = session
                connecting.set(false)

                session.incoming.receiveAsFlow()
                    .collect {
                        when (it) {
                            is Frame.Text -> {
                                val jsonString = it.readText()
                                onMessage(json.decodeFromString(jsonString))
                            }
                            else -> {}
                        }
                    }
                handleClose()
            } catch (e: Exception) {
                connecting.set(false)
                connected = false
                Logger.getLogger("Kizzy").log(INFO, "Gateway: Connect error: ${e.message}")
                if (!manuallyClosed) {
                    scheduleReconnect(resetSession = false)
                }
            }
        }
    }

    private suspend fun handleClose() {
        heartbeatJob?.cancel()
        connected = false
        val close = runCatching { websocket?.closeReason?.await() }.getOrNull()
        val code = close?.code?.toInt() ?: 1006
        Logger.getLogger("Kizzy").log(INFO, "Gateway: Closed with code: $code, reason: ${close?.message}")

        if (manuallyClosed) return

        // Fatal Discord close codes where reconnecting with the same token/config is invalid
        val fatalCodes = setOf(4004, 4010, 4011, 4012, 4013, 4014)
        if (code in fatalCodes) {
            sessionId = null
            resumeGatewayUrl = null
            sequence = 0
            return
        }

        val nonResumableCodes = setOf(1000, 4003, 4007, 4009)
        scheduleReconnect(resetSession = code in nonResumableCodes)
    }

    private suspend fun scheduleReconnect(resetSession: Boolean) {
        if (manuallyClosed) return
        if (resetSession) {
            sessionId = null
            resumeGatewayUrl = null
            sequence = 0
        }
        if (reconnectAttempts >= 7) {
            Logger.getLogger("Kizzy").log(INFO, "Gateway: Max reconnect attempts reached")
            reconnectAttempts = 0
            return
        }
        reconnectAttempts++
        val base = (1000L * (1L shl (reconnectAttempts - 1))).coerceAtMost(30_000L)
        val jitter = abs(Random.nextLong((base / 4).coerceAtLeast(1L)))
        delay((base + jitter).milliseconds)
        connect()
    }

    private suspend fun onMessage(payload: Payload) {
        payload.s?.let {
            if (it > 0) sequence = it
        }
        when (payload.op) {
            DISPATCH -> payload.handleDispatch()
            HEARTBEAT -> sendHeartBeat()
            RECONNECT -> reconnectWebSocket()
            INVALID_SESSION -> payload.handleInvalidSession()
            HELLO -> payload.handleHello()
            else -> {}
        }
    }

    open fun Payload.handleDispatch() {
        when (this.t.toString()) {
            "READY" -> {
                val ready = json.decodeFromJsonElement<Ready>(this.d!!)
                sessionId = ready.sessionId
                resumeGatewayUrl = ready.resumeGatewayUrl?.trimEnd('/')?.plus("/?v=10&encoding=json")
                reconnectAttempts = 0
                Logger.getLogger("Kizzy").log(INFO, "Gateway: READY session_id=$sessionId")
                connected = true
            }
            "RESUMED" -> {
                reconnectAttempts = 0
                connected = true
                Logger.getLogger("Kizzy").log(INFO, "Gateway: Session Resumed")
            }
            else -> {}
        }
    }

    private suspend fun Payload.handleInvalidSession() {
        val resumable = runCatching { this.d?.jsonPrimitive?.booleanOrNull }.getOrNull() ?: false
        Logger.getLogger("Kizzy").log(INFO, "Gateway: Handling Invalid Session (resumable=$resumable)")
        if (!resumable) {
            sessionId = null
            resumeGatewayUrl = null
            sequence = 0
        }
        delay(1000.milliseconds)
        if (resumable && !sessionId.isNullOrBlank()) {
            sendResume()
        } else {
            sendIdentify()
        }
    }

    private suspend fun Payload.handleHello() {
        if (sequence > 0 && !sessionId.isNullOrBlank()) {
            sendResume()
        } else {
            sendIdentify()
        }
        heartbeatInterval = json.decodeFromJsonElement<Heartbeat>(this.d!!).heartbeatInterval
        Logger.getLogger("Kizzy").log(INFO, "Gateway: Setting heartbeatInterval=$heartbeatInterval")
        startHeartbeatJob(heartbeatInterval)
    }

    private suspend fun sendHeartBeat() {
        val seqElement: JsonElement = if (sequence > 0) JsonPrimitive(sequence) else JsonNull
        sendRaw(op = HEARTBEAT, d = seqElement)
    }

    private suspend fun reconnectWebSocket() {
        runCatching {
            websocket?.close(
                CloseReason(
                    code = 4000,
                    message = "Attempting to reconnect",
                )
            )
        }
    }

    private suspend fun sendIdentify() {
        Logger.getLogger("Kizzy").log(INFO, "Gateway: Sending IDENTIFY")
        send(
            op = IDENTIFY,
            d = cleanToken.toIdentifyPayload(appId),
        )
    }

    private suspend fun sendResume() {
        Logger.getLogger("Kizzy").log(INFO, "Gateway: Sending RESUME")
        send(
            op = RESUME,
            d = Resume(
                seq = sequence,
                sessionId = sessionId,
                token = cleanToken,
            ),
        )
    }

    private fun startHeartbeatJob(interval: Long) {
        heartbeatJob?.cancel()
        val safeInterval = interval.coerceAtLeast(5_000L)
        heartbeatJob = launch {
            while (isActive && !manuallyClosed) {
                delay(safeInterval)
                if (!isActive || manuallyClosed) break
                sendHeartBeat()
            }
        }
    }

    private fun isSocketConnectedToAccount(): Boolean {
        return connected && websocket?.isActive == true
    }

    @OptIn(DelicateCoroutinesApi::class)
    fun isWebSocketConnected(): Boolean {
        return websocket?.incoming != null && websocket?.outgoing?.isClosedForSend == false
    }

    fun isFullyConnected(): Boolean {
        return isSocketConnectedToAccount()
    }

    suspend fun waitForConnection(timeoutMs: Long = 15000L): Boolean {
        val startTime = System.currentTimeMillis()
        while (!isSocketConnectedToAccount()) {
            if (manuallyClosed) return false
            if (System.currentTimeMillis() - startTime > timeoutMs) {
                Logger.getLogger("Kizzy").log(INFO, "Gateway: Connection timeout after ${timeoutMs}ms")
                return false
            }
            delay(50.milliseconds)
        }
        return true
    }

    private suspend inline fun <reified T> send(op: OpCode, d: T?) {
        sendRaw(op = op, d = json.encodeToJsonElement(d))
    }

    private suspend fun sendRaw(op: OpCode, d: JsonElement) {
        val ws = websocket
        if (ws?.isActive == true) {
            val payload = json.encodeToString(
                Payload(
                    op = op,
                    d = d,
                )
            )
            ws.send(Frame.Text(payload))
        }
    }

    fun close() {
        manuallyClosed = true
        heartbeatJob?.cancel()
        heartbeatJob = null
        resumeGatewayUrl = null
        sessionId = null
        connected = false
        runBlocking {
            runCatching { websocket?.close(CloseReason(CloseReason.Codes.NORMAL, "Closing")) }
            Logger.getLogger("Kizzy").log(Level.SEVERE, "Gateway: Connection to gateway closed")
        }
        scopeJob.cancel()
        runCatching { client.close() }
    }

    suspend fun sendActivity(presence: Presence): Boolean {
        if (!isSocketConnectedToAccount() && !manuallyClosed) {
            connect()
        }
        val startTime = System.currentTimeMillis()
        val timeout = 15000L
        while (!isSocketConnectedToAccount()) {
            if (manuallyClosed || System.currentTimeMillis() - startTime > timeout) {
                Logger.getLogger("Kizzy").log(INFO, "Gateway: sendActivity timeout - not connected to account")
                return false
            }
            delay(50.milliseconds)
        }
        Logger.getLogger("Kizzy").log(INFO, "Gateway: Sending PRESENCE_UPDATE")
        send(
            op = PRESENCE_UPDATE,
            d = presence,
        )
        return true
    }
}
