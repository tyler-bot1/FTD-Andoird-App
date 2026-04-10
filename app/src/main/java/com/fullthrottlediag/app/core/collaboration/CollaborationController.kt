package com.fullthrottlediag.app.core.collaboration

import android.content.Context
import com.fullthrottlediag.app.core.api.FtdApiService
import com.fullthrottlediag.app.debug.DebugAgentLog
import com.fullthrottlediag.app.core.bt.ObdFrame
import com.fullthrottlediag.app.core.model.SessionNoteDto
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import javax.inject.Inject
import javax.inject.Singleton

enum class CollabConnectionStatus { Disconnected, Connecting, Connected, Reconnecting }

data class TechPresenceUi(
    val id: String,
    val name: String,
    val color: String,
    val joinedAt: Long = 0L,
)

data class CollaborationUiState(
    val sessionId: Int? = null,
    val status: CollabConnectionStatus = CollabConnectionStatus.Disconnected,
    val techs: List<TechPresenceUi> = emptyList(),
    val notes: List<SessionNoteDto> = emptyList(),
    val myTechId: String? = null,
    val myColor: String,
    /** Latest OBD snapshot from another tech in the room ([`type: reading`]). */
    val lastRemoteReading: JsonObject? = null,
)

@EntryPoint
@InstallIn(SingletonComponent::class)
interface CollaborationEntryPoint {
    fun collaborationController(): CollaborationController
}

@Singleton
class CollaborationController @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val api: FtdApiService,
    @ApplicationContext private val appContext: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true }

    private val prefs by lazy {
        appContext.getSharedPreferences("ftd_collab", Context.MODE_PRIVATE)
    }

    private val _state = MutableStateFlow(CollaborationUiState(myColor = pickStoredColor()))
    val state: StateFlow<CollaborationUiState> = _state.asStateFlow()

    private var socket: WebSocket? = null
    private var pingJob: Job? = null
    private var activeSessionId: Int? = null
    private var debugIncomingLogCount = 0
    private var debugReadingSent = 0
    private var debugLoggedSkipNoSocket = false
    private var debugLoggedSkipNoSession = false

    private fun techName(): String {
        val t = prefs.getString(KEY_TECH, null)?.trim()
        return if (t.isNullOrBlank()) "Technician" else t
    }

    private fun pickStoredColor(): String {
        val existing = prefs.getString(KEY_COLOR, null)
        if (!existing.isNullOrBlank()) return existing
        val c = TECH_COLORS.random()
        prefs.edit().putString(KEY_COLOR, c).apply()
        return c
    }

    fun setTechName(name: String) {
        prefs.edit().putString(KEY_TECH, name.trim()).apply()
    }

    fun activate(sessionId: Int) {
        if (activeSessionId == sessionId && socket != null) return
        activeSessionId = sessionId
        debugIncomingLogCount = 0
        debugReadingSent = 0
        debugLoggedSkipNoSocket = false
        debugLoggedSkipNoSession = false
        _state.value = _state.value.copy(
            sessionId = sessionId,
            status = CollabConnectionStatus.Connecting,
            lastRemoteReading = null,
        )
        scope.launch(Dispatchers.IO) {
            runCatching {
                val rest = api.listSessionNotes(sessionId)
                if (rest.isSuccessful) {
                    val list = rest.body().orEmpty().sortedBy { it.id }
                    _state.value = _state.value.copy(notes = list.asReversed())
                }
            }
            connectWs()
        }
    }

    fun deactivate() {
        activeSessionId = null
        pingJob?.cancel()
        pingJob = null
        _state.value = CollaborationUiState(myColor = _state.value.myColor)
        socket?.close(1000, "leave")
        socket = null
    }

    /** Broadcast live OBD frame to other techs in the room (server [`websocket-manager`] `type: reading`). */
    fun sendReading(frame: ObdFrame) {
        if (activeSessionId == null) {
            if (!debugLoggedSkipNoSession) {
                debugLoggedSkipNoSession = true
                // #region agent log
                DebugAgentLog.emit(
                    "H5",
                    "CollaborationController.kt:sendReading",
                    "sendReading_skip",
                    mapOf("reason" to "no_active_session"),
                )
                // #endregion
            }
            return
        }
        if (socket == null) {
            if (!debugLoggedSkipNoSocket) {
                debugLoggedSkipNoSocket = true
                // #region agent log
                DebugAgentLog.emit(
                    "H5",
                    "CollaborationController.kt:sendReading",
                    "sendReading_skip",
                    mapOf("reason" to "no_socket"),
                )
                // #endregion
            }
            return
        }
        val data = buildJsonObject {
            frame.rpm?.let { put("rpm", it) }
            frame.speed?.let { put("speed", it) }
            frame.coolantTemp?.let { put("coolantTemp", it) }
            frame.intakeTemp?.let { put("intakeTemp", it) }
            frame.throttlePos?.let { put("throttlePos", it) }
            frame.mafRate?.let { put("mafRate", it) }
            frame.o2Voltage?.let { put("o2Voltage", it) }
            frame.fuelTrim?.let { put("fuelTrim", it) }
            frame.engineLoad?.let { put("engineLoad", it) }
            frame.fuelPressure?.let { put("fuelPressure", it) }
            frame.voltage?.let { put("voltage", it) }
            if (frame.dtcCodes.isNotEmpty()) {
                put("dtcCodes", JsonArray(frame.dtcCodes.map { JsonPrimitive(it) }))
            }
            put("timestamp", frame.timestamp)
        }
        val payload = buildJsonObject {
            put("type", "reading")
            put("data", data)
        }
        socket?.send(json.encodeToString(JsonElement.serializer(), payload as JsonElement))
        if (debugReadingSent < 8) {
            debugReadingSent++
            // #region agent log
            DebugAgentLog.emit(
                "H5",
                "CollaborationController.kt:sendReading",
                "sendReading_sent",
                mapOf("n" to debugReadingSent, "sessionId" to (activeSessionId ?: -1)),
            )
            // #endregion
        }
    }

    private fun connectWs() {
        pingJob?.cancel()
        socket?.close(1000, "reconnect")
        val wsUrl = WsUrlBuilder.fromApiBase()
        // #region agent log
        DebugAgentLog.emit(
            "H2",
            "CollaborationController.kt:connectWs",
            "ws_connect_start",
            mapOf("wsUrl" to wsUrl),
        )
        // #endregion
        val req = Request.Builder().url(wsUrl).build()
        _state.value = _state.value.copy(status = CollabConnectionStatus.Connecting)
        socket = okHttpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                // #region agent log
                DebugAgentLog.emit(
                    "H2",
                    "CollaborationController.kt:onOpen",
                    "ws_open",
                    mapOf("http" to response.code, "sessionId" to (activeSessionId ?: -1)),
                )
                // #endregion
                _state.value = _state.value.copy(status = CollabConnectionStatus.Connected)
                activeSessionId?.let { sid ->
                    webSocket.send(joinPayload(sid))
                    startPing(webSocket)
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncoming(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                pingJob?.cancel()
                _state.value = _state.value.copy(status = CollabConnectionStatus.Disconnected)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // #region agent log
                DebugAgentLog.emit(
                    "H2",
                    "CollaborationController.kt:onFailure",
                    "ws_failure",
                    mapOf(
                        "type" to t.javaClass.simpleName,
                        "msg" to (t.message?.take(120) ?: ""),
                        "http" to (response?.code ?: -1),
                    ),
                )
                // #endregion
                pingJob?.cancel()
                _state.value = _state.value.copy(status = CollabConnectionStatus.Reconnecting)
                scope.launch(Dispatchers.IO) {
                    delay(2000)
                    if (activeSessionId != null) connectWs()
                }
            }
        })
    }

    private fun startPing(ws: WebSocket) {
        pingJob?.cancel()
        pingJob = scope.launch(Dispatchers.IO) {
            while (isActive) {
                delay(25_000)
                ws.send("""{"type":"ping"}""")
            }
        }
    }

    private fun joinPayload(sessionId: Int): String {
        val obj = buildJsonObject {
            put("type", "join")
            put("sessionId", sessionId)
            put("techName", techName())
            put("color", _state.value.myColor)
        }
        return json.encodeToString(JsonElement.serializer(), obj as JsonElement)
    }

    private fun handleIncoming(text: String) {
        val obj = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: run {
            if (debugIncomingLogCount < 12) {
                debugIncomingLogCount++
                // #region agent log
                DebugAgentLog.emit(
                    "H3",
                    "CollaborationController.kt:handleIncoming",
                    "ws_parse_fail",
                    mapOf("len" to text.length, "n" to debugIncomingLogCount),
                )
                // #endregion
            }
            return
        }
        val msgType = obj["type"]?.jsonPrimitive?.contentOrNull ?: "?"
        if (debugIncomingLogCount < 35) {
            debugIncomingLogCount++
            // #region agent log
            DebugAgentLog.emit(
                "H3",
                "CollaborationController.kt:handleIncoming",
                "ws_msg",
                mapOf("type" to msgType, "n" to debugIncomingLogCount),
            )
            // #endregion
        }
        when (msgType) {
            "joined" -> {
                val id = obj["techId"]?.jsonPrimitive?.contentOrNull
                _state.value = _state.value.copy(myTechId = id)
            }
            "presence" -> {
                val arr = obj["techs"]?.jsonArray ?: return
                val techs = arr.mapNotNull { el ->
                    val o = el.jsonObject
                    val id = o["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
                    TechPresenceUi(
                        id = id,
                        name = o["name"]?.jsonPrimitive?.contentOrNull ?: "?",
                        color = o["color"]?.jsonPrimitive?.contentOrNull ?: "#888",
                        joinedAt = o["joinedAt"]?.jsonPrimitive?.content?.toLongOrNull() ?: 0L,
                    )
                }
                _state.value = _state.value.copy(techs = techs)
            }
            "note" -> {
                val noteEl = obj["note"] ?: return
                val note = parseNote(noteEl.jsonObject) ?: return
                val cur = _state.value.notes.toMutableList()
                if (cur.none { it.id == note.id }) {
                    cur.add(0, note)
                    _state.value = _state.value.copy(notes = cur)
                }
            }
            "reading" -> {
                val data = obj["data"]?.jsonObject ?: return
                _state.value = _state.value.copy(lastRemoteReading = data)
            }
            "dtc_alert" -> Unit
            "pong" -> Unit
        }
    }

    private fun parseNote(o: JsonObject): SessionNoteDto? {
        val idPrim = o["id"]?.jsonPrimitive ?: return null
        val id = idPrim.intOrNull ?: idPrim.content.hashCode()
        return SessionNoteDto(
            id = id,
            sessionId = o["sessionId"]?.jsonPrimitive?.intOrNull,
            authorName = o["authorName"]?.jsonPrimitive?.contentOrNull,
            authorColor = o["authorColor"]?.jsonPrimitive?.contentOrNull,
            content = o["content"]?.jsonPrimitive?.contentOrNull ?: "",
            noteType = o["noteType"]?.jsonPrimitive?.contentOrNull,
            createdAt = o["createdAt"]?.jsonPrimitive?.contentOrNull,
        )
    }

    fun sendNoteWs(content: String, noteType: String = "observation") {
        val obj = buildJsonObject {
            put("type", "note")
            put("authorName", techName())
            put("authorColor", _state.value.myColor)
            put("content", content)
            put("noteType", noteType)
        }
        socket?.send(json.encodeToString(JsonElement.serializer(), obj as JsonElement))
    }

    companion object {
        private const val KEY_TECH = "tech_name"
        private const val KEY_COLOR = "tech_color"
        private val TECH_COLORS = listOf(
            "#f97316", "#3b82f6", "#10b981", "#8b5cf6",
            "#ec4899", "#14b8a6", "#f59e0b", "#6366f1",
        )

        fun fromContext(context: Context): CollaborationController =
            EntryPointAccessors.fromApplication(context.applicationContext, CollaborationEntryPoint::class.java)
                .collaborationController()
    }
}
