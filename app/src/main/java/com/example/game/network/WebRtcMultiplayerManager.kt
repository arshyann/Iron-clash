package com.example.game.network

import android.content.Context
import android.util.Log
import com.example.game.model.GameMode
import com.example.game.model.WeaponType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import kotlin.random.Random

interface MultiplayerListener {
    fun onStatus(text: String, error: String? = null)
    fun onRoomCreated(sixDigitCode: String)
    fun onConnected(isHost: Boolean)
    fun onDisconnected(reason: String)
    fun onPingUpdated(pingMs: Int)
    fun onHello(name: String, vehicleId: String, paintIndex: Int, mode: GameMode)
    fun onStatePacket(
        x: Float, y: Float, z: Float, yaw: Float, turret: Float,
        vx: Float, vz: Float, hp: Float, drifting: Boolean, boosting: Boolean,
        steer: Float, shield: Boolean
    )
    fun onFirePacket(id: Int, weapon: WeaponType, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, dmg: Float)
    fun onMinePacket(id: Int, x: Float, z: Float)
    fun onHitPacket(targetIsHost: Boolean, damage: Float, bx: Float, by: Float, bz: Float, isExplosion: Boolean, weapon: WeaponType)
    fun onPowerUpPacket(spawnId: Int, collectorIsHost: Boolean)
    fun onDestroyedPacket(victimIsHost: Boolean)
    fun onRematchPacket()
}

/**
 * Real online peer-to-peer WebRTC multiplayer manager speaking the PeerJS cloud signaling protocol
 * (wss://0.peerjs.com/peerjs) with 6-digit numeric OTP room IDs (ironclash-XXXXXX).
 */
class WebRtcMultiplayerManager(
    context: Context,
    private val listener: MultiplayerListener
) {
    private val appContext = context.applicationContext
    private val tag = "IronClashNet"
    private val prefix = "ironclash-"

    private val okHttp = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .connectTimeout(12, TimeUnit.SECONDS)
        .build()

    private val scheduler = Executors.newSingleThreadScheduledExecutor()
    private var heartbeatTask: ScheduledFuture<*>? = null
    private var pingTask: ScheduledFuture<*>? = null

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var stateChannel: DataChannel? = null
    private var eventChannel: DataChannel? = null
    private var socket: WebSocket? = null

    private var myPeerId = ""
    private var remotePeerId = ""
    private var activeRoomCode = ""
    private var isHost = false
    private var isClosed = false
    private var connectedNotified = false
    private var lastPingSentMs = 0L

    private var customTurnUrl = ""
    private var customTurnUser = ""
    private var customTurnPass = ""

    private fun ensureFactory(): PeerConnectionFactory {
        factory?.let { return it }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )
        val created = PeerConnectionFactory.builder()
            .setOptions(PeerConnectionFactory.Options())
            .createPeerConnectionFactory()
        factory = created
        return created
    }

    fun configureTurn(url: String, user: String, pass: String) {
        customTurnUrl = url.trim()
        customTurnUser = user.trim()
        customTurnPass = pass
    }

    fun createRoom() {
        disconnect(silent = true)
        isClosed = false
        isHost = true
        connectedNotified = false
        activeRoomCode = Random.nextInt(100000, 999999).toString()
        myPeerId = "$prefix$activeRoomCode"
        remotePeerId = ""
        listener.onStatus("REGISTERING ROOM $activeRoomCode...")
        openSignalingSocket()
    }

    fun joinRoom(sixDigitCode: String) {
        val clean = sixDigitCode.filter { it.isDigit() }
        if (clean.length != 6) {
            listener.onStatus("INVALID CODE", "Enter a 6-digit numeric room code.")
            return
        }
        disconnect(silent = true)
        isClosed = false
        isHost = false
        connectedNotified = false
        activeRoomCode = clean
        remotePeerId = "$prefix$clean"
        myPeerId = "$prefix${clean}-c${Random.nextInt(1000, 9999)}"
        listener.onStatus("CONNECTING TO $clean...")
        openSignalingSocket()
    }

    private fun openSignalingSocket() {
        val token = UUID.randomUUID().toString().replace("-", "").take(16)
        val url = "wss://0.peerjs.com/peerjs?key=peerjs&id=$myPeerId&token=$token"
        val req = Request.Builder().url(url).build()
        socket = okHttp.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                startHeartbeat()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleSignalingMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!isClosed) {
                    Log.e(tag, "Signaling error", t)
                    listener.onStatus("SIGNALING ERROR", "Unable to reach PeerJS server: ${t.message ?: "network error"}")
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!isClosed && !connectedNotified) {
                    listener.onStatus("DISCONNECTED", "Signaling closed ($reason)")
                }
            }
        })
    }

    private fun handleSignalingMessage(raw: String) {
        try {
            val json = JSONObject(raw)
            when (json.optString("type")) {
                "OPEN" -> {
                    if (isHost) {
                        listener.onRoomCreated(activeRoomCode)
                        listener.onStatus("WAITING FOR OPPONENT...")
                    } else {
                        listener.onStatus("NEGOTIATING PEER LINK...")
                        createPeerConnectionAndOffer()
                    }
                }
                "ID-TAKEN" -> {
                    if (isHost) {
                        // Automatically regenerate a fresh unique 6-digit OTP code
                        activeRoomCode = Random.nextInt(100000, 999999).toString()
                        myPeerId = "$prefix$activeRoomCode"
                        socket?.cancel()
                        openSignalingSocket()
                    } else {
                        listener.onStatus("ERROR", "Room ID collision. Retry.")
                    }
                }
                "ERROR" -> {
                    val msg = json.optJSONObject("payload")?.optString("msg") ?: "Room not found or unreachable."
                    listener.onStatus("CONNECTION FAILED", msg)
                }
                "OFFER" -> {
                    if (!isHost) return
                    val src = json.optString("src")
                    if (remotePeerId.isNotEmpty() && remotePeerId != src) {
                        // Ignore duplicate connections
                        return
                    }
                    remotePeerId = src
                    val payload = json.optJSONObject("payload") ?: return
                    val sdpObj = payload.optJSONObject("sdp") ?: return
                    val sdpStr = sdpObj.optString("sdp")
                    val connId = payload.optString("connectionId", "dc_ironclash")
                    handleIncomingOffer(sdpStr, connId)
                }
                "ANSWER" -> {
                    val payload = json.optJSONObject("payload") ?: return
                    val sdpObj = payload.optJSONObject("sdp") ?: return
                    val sdpStr = sdpObj.optString("sdp")
                    peerConnection?.setRemoteDescription(
                        SimpleSdpObserver(),
                        SessionDescription(SessionDescription.Type.ANSWER, sdpStr)
                    )
                }
                "CANDIDATE" -> {
                    val payload = json.optJSONObject("payload") ?: return
                    val c = payload.optJSONObject("candidate") ?: return
                    val cand = IceCandidate(
                        c.optString("sdpMid"),
                        c.optInt("sdpMLineIndex"),
                        c.optString("candidate")
                    )
                    peerConnection?.addIceCandidate(cand)
                }
                "EXPIRE" -> {
                    listener.onStatus("ROOM NOT FOUND", "No host found for code $activeRoomCode.")
                }
                "LEAVE" -> {
                    if (connectedNotified) listener.onDisconnected("OPPONENT LEFT THE ARENA")
                }
            }
        } catch (e: Exception) {
            Log.e(tag, "Signal parse error", e)
        }
    }

    private fun buildIceServers(): List<PeerConnection.IceServer> {
        val list = mutableListOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:global.stun.twilio.com:3478").createIceServer()
        )
        if (customTurnUrl.isNotBlank()) {
            val b = PeerConnection.IceServer.builder(customTurnUrl)
            if (customTurnUser.isNotBlank()) b.setUsername(customTurnUser)
            if (customTurnPass.isNotBlank()) b.setPassword(customTurnPass)
            list.add(b.createIceServer())
        }
        return list
    }

    private fun setupPeerConnection(connId: String): PeerConnection? {
        val f = ensureFactory()
        val rtcConfig = PeerConnection.RTCConfiguration(buildIceServers()).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = f.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                if (remotePeerId.isBlank()) return
                val msg = JSONObject()
                    .put("type", "CANDIDATE")
                    .put("dst", remotePeerId)
                    .put(
                        "payload",
                        JSONObject()
                            .put("type", "data")
                            .put("connectionId", connId)
                            .put(
                                "candidate",
                                JSONObject()
                                    .put("candidate", candidate.sdp)
                                    .put("sdpMid", candidate.sdpMid)
                                    .put("sdpMLineIndex", candidate.sdpMLineIndex)
                            )
                    )
                socket?.send(msg.toString())
            }

            override fun onDataChannel(dc: DataChannel) {
                attachChannel(dc)
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                Log.d(tag, "PeerConnection state=$newState")
                when (newState) {
                    PeerConnection.PeerConnectionState.DISCONNECTED,
                    PeerConnection.PeerConnectionState.FAILED,
                    PeerConnection.PeerConnectionState.CLOSED -> {
                        if (!isClosed) {
                            if (connectedNotified) {
                                listener.onDisconnected("DISCONNECTED — LINK LOST")
                            } else {
                                listener.onStatus("CONNECTION FAILED", "WebRTC peer connection failed. Try again or add TURN in Settings.")
                            }
                        }
                    }
                    else -> Unit
                }
            }

            override fun onSignalingChange(p0: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(p0: PeerConnection.IceConnectionState?) {}
            override fun onIceConnectionReceivingChange(p0: Boolean) {}
            override fun onIceGatheringChange(p0: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(p0: Array<out IceCandidate>?) {}
            override fun onAddStream(p0: MediaStream?) {}
            override fun onRemoveStream(p0: MediaStream?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(p0: RtpReceiver?, p1: Array<out MediaStream>?) {}
        })
        peerConnection = pc
        return pc
    }

    private fun createPeerConnectionAndOffer() {
        val connId = "dc_${UUID.randomUUID().toString().take(8)}"
        val pc = setupPeerConnection(connId) ?: return

        val fastInit = DataChannel.Init().apply {
            ordered = false
            maxRetransmits = 0
        }
        stateChannel = pc.createDataChannel("state", fastInit)?.also { attachChannel(it) }

        val relInit = DataChannel.Init().apply { ordered = true }
        eventChannel = pc.createDataChannel("events", relInit)?.also { attachChannel(it) }

        val constraints = MediaConstraints()
        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(desc: SessionDescription) {
                pc.setLocalDescription(SimpleSdpObserver(), desc)
                val msg = JSONObject()
                    .put("type", "OFFER")
                    .put("dst", remotePeerId)
                    .put(
                        "payload",
                        JSONObject()
                            .put("type", "data")
                            .put("label", "ironclash")
                            .put("connectionId", connId)
                            .put("reliable", true)
                            .put("serialization", "raw")
                            .put("sdp", JSONObject().put("type", "offer").put("sdp", desc.description))
                    )
                socket?.send(msg.toString())
            }
        }, constraints)
    }

    private fun handleIncomingOffer(sdp: String, connId: String) {
        val pc = setupPeerConnection(connId) ?: return
        pc.setRemoteDescription(
            object : SimpleSdpObserver() {
                override fun onSetSuccess() {
                    pc.createAnswer(object : SimpleSdpObserver() {
                        override fun onCreateSuccess(desc: SessionDescription) {
                            pc.setLocalDescription(SimpleSdpObserver(), desc)
                            val msg = JSONObject()
                                .put("type", "ANSWER")
                                .put("dst", remotePeerId)
                                .put(
                                    "payload",
                                    JSONObject()
                                        .put("type", "data")
                                        .put("connectionId", connId)
                                        .put("sdp", JSONObject().put("type", "answer").put("sdp", desc.description))
                                )
                            socket?.send(msg.toString())
                        }
                    }, MediaConstraints())
                }
            },
            SessionDescription(SessionDescription.Type.OFFER, sdp)
        )
    }

    private fun attachChannel(dc: DataChannel) {
        when (dc.label()) {
            "state" -> stateChannel = dc
            "events" -> eventChannel = dc
        }
        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(p0: Long) {}
            override fun onStateChange() {
                if (dc.state() == DataChannel.State.OPEN && !connectedNotified) {
                    if (eventChannel?.state() == DataChannel.State.OPEN) {
                        connectedNotified = true
                        startPingLoop()
                        listener.onConnected(isHost)
                    }
                } else if (dc.state() == DataChannel.State.CLOSED && connectedNotified && !isClosed) {
                    listener.onDisconnected("DISCONNECTED")
                }
            }
            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                val text = String(bytes, StandardCharsets.UTF_8)
                handleGamePacket(text)
            }
        })
    }

    private fun handleGamePacket(raw: String) {
        try {
            val j = JSONObject(raw)
            when (j.optString("t")) {
                "ping" -> sendReliable(JSONObject().put("t", "pong").put("ts", j.optLong("ts")))
                "pong" -> {
                    val rtt = (System.currentTimeMillis() - j.optLong("ts")).toInt().coerceIn(0, 999)
                    listener.onPingUpdated(rtt)
                }
                "hello" -> {
                    val mode = runCatching { GameMode.valueOf(j.optString("m")) }.getOrDefault(GameMode.FREE_COMBAT)
                    listener.onHello(j.optString("n"), j.optString("v"), j.optInt("p"), mode)
                }
                "s" -> {
                    listener.onStatePacket(
                        j.optDouble("x").toFloat(),
                        j.optDouble("y").toFloat(),
                        j.optDouble("z").toFloat(),
                        j.optDouble("yaw").toFloat(),
                        j.optDouble("tur").toFloat(),
                        j.optDouble("vx").toFloat(),
                        j.optDouble("vz").toFloat(),
                        j.optDouble("hp").toFloat(),
                        j.optBoolean("dr"),
                        j.optBoolean("bo"),
                        j.optDouble("st").toFloat(),
                        j.optBoolean("sh")
                    )
                }
                "f" -> {
                    val w = runCatching { WeaponType.valueOf(j.optString("w")) }.getOrDefault(WeaponType.MACHINE_GUN)
                    listener.onFirePacket(
                        j.optInt("id"), w,
                        j.optDouble("x").toFloat(), j.optDouble("y").toFloat(), j.optDouble("z").toFloat(),
                        j.optDouble("vx").toFloat(), j.optDouble("vy").toFloat(), j.optDouble("vz").toFloat(),
                        j.optDouble("d").toFloat()
                    )
                }
                "m" -> listener.onMinePacket(j.optInt("id"), j.optDouble("x").toFloat(), j.optDouble("z").toFloat())
                "h" -> {
                    val w = runCatching { WeaponType.valueOf(j.optString("w")) }.getOrDefault(WeaponType.MACHINE_GUN)
                    listener.onHitPacket(
                        j.optBoolean("th"), j.optDouble("d").toFloat(),
                        j.optDouble("x").toFloat(), j.optDouble("y").toFloat(), j.optDouble("z").toFloat(),
                        j.optBoolean("ex"), w
                    )
                }
                "pu" -> listener.onPowerUpPacket(j.optInt("id"), j.optBoolean("ch"))
                "ko" -> listener.onDestroyedPacket(j.optBoolean("vh"))
                "rm" -> listener.onRematchPacket()
            }
        } catch (e: Exception) {
            Log.w(tag, "Packet parse error: ${e.message}")
        }
    }

    fun sendHello(name: String, vehicleId: String, paintIndex: Int, mode: GameMode) {
        sendReliable(
            JSONObject().put("t", "hello").put("n", name).put("v", vehicleId).put("p", paintIndex).put("m", mode.name)
        )
    }

    fun sendState(
        x: Float, y: Float, z: Float, yaw: Float, turret: Float,
        vx: Float, vz: Float, hp: Float, drifting: Boolean, boosting: Boolean,
        steer: Float, shield: Boolean
    ) {
        val dc = stateChannel ?: return
        if (dc.state() != DataChannel.State.OPEN) return
        val j = JSONObject()
            .put("t", "s")
            .put("x", r2(x)).put("y", r2(y)).put("z", r2(z))
            .put("yaw", r3(yaw)).put("tur", r3(turret))
            .put("vx", r2(vx)).put("vz", r2(vz))
            .put("hp", hp.toInt())
            .put("dr", drifting).put("bo", boosting)
            .put("st", r2(steer)).put("sh", shield)
        val bytes = j.toString().toByteArray(StandardCharsets.UTF_8)
        dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    fun sendFire(id: Int, weapon: WeaponType, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, dmg: Float) {
        sendReliable(
            JSONObject().put("t", "f").put("id", id).put("w", weapon.name)
                .put("x", r2(x)).put("y", r2(y)).put("z", r2(z))
                .put("vx", r2(vx)).put("vy", r2(vy)).put("vz", r2(vz))
                .put("d", dmg.toInt())
        )
    }

    fun sendMine(id: Int, x: Float, z: Float) {
        sendReliable(JSONObject().put("t", "m").put("id", id).put("x", r2(x)).put("z", r2(z)))
    }

    fun sendHit(targetIsHost: Boolean, damage: Float, bx: Float, by: Float, bz: Float, isExplosion: Boolean, weapon: WeaponType) {
        sendReliable(
            JSONObject().put("t", "h").put("th", targetIsHost).put("d", damage.toInt())
                .put("x", r2(bx)).put("y", r2(by)).put("z", r2(bz))
                .put("ex", isExplosion).put("w", weapon.name)
        )
    }

    fun sendPowerUp(spawnId: Int, collectorIsHost: Boolean) {
        sendReliable(JSONObject().put("t", "pu").put("id", spawnId).put("ch", collectorIsHost))
    }

    fun sendDestroyed(victimIsHost: Boolean) {
        sendReliable(JSONObject().put("t", "ko").put("vh", victimIsHost))
    }

    fun sendRematch() {
        sendReliable(JSONObject().put("t", "rm"))
    }

    private fun sendReliable(json: JSONObject) {
        val dc = eventChannel ?: return
        if (dc.state() != DataChannel.State.OPEN) return
        val bytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        dc.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), false))
    }

    private fun startHeartbeat() {
        heartbeatTask?.cancel(true)
        heartbeatTask = scheduler.scheduleAtFixedRate({
            if (!isClosed) socket?.send("""{"type":"HEARTBEAT"}""")
        }, 5, 5, TimeUnit.SECONDS)
    }

    private fun startPingLoop() {
        pingTask?.cancel(true)
        pingTask = scheduler.scheduleAtFixedRate({
            if (!isClosed && connectedNotified) {
                lastPingSentMs = System.currentTimeMillis()
                sendReliable(JSONObject().put("t", "ping").put("ts", lastPingSentMs))
            }
        }, 1, 2, TimeUnit.SECONDS)
    }

    fun disconnect(silent: Boolean = false) {
        isClosed = true
        heartbeatTask?.cancel(true)
        pingTask?.cancel(true)
        connectedNotified = false
        try { stateChannel?.close(); stateChannel?.dispose() } catch (_: Throwable) {}
        try { eventChannel?.close(); eventChannel?.dispose() } catch (_: Throwable) {}
        try { peerConnection?.close(); peerConnection?.dispose() } catch (_: Throwable) {}
        try { socket?.close(1000, "bye") } catch (_: Throwable) {}
        stateChannel = null
        eventChannel = null
        peerConnection = null
        socket = null
        if (!silent) listener.onStatus("OFFLINE")
    }

    fun release() {
        disconnect(silent = true)
        scheduler.shutdownNow()
        try { factory?.dispose() } catch (_: Throwable) {}
        factory = null
    }

    private fun r2(v: Float): Double = ((v * 100f).toInt() / 100.0)
    private fun r3(v: Float): Double = ((v * 1000f).toInt() / 1000.0)

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(err: String?) { Log.w("IronClashNet", "SDP create fail: $err") }
        override fun onSetFailure(err: String?) { Log.w("IronClashNet", "SDP set fail: $err") }
    }
}
