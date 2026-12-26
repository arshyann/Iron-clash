package com.example.game.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.lifecycle.AndroidViewModel
import com.example.game.audio.SoundEngine
import com.example.game.data.SettingsRepository
import com.example.game.engine.AudioCue
import com.example.game.engine.GameSimulation
import com.example.game.engine.SimulationCallbacks
import com.example.game.model.GameMode
import com.example.game.model.GameState
import com.example.game.model.HudSnapshot
import com.example.game.model.NetworkStatus
import com.example.game.model.SettingsState
import com.example.game.model.VEHICLES
import com.example.game.model.VehicleSpec
import com.example.game.model.WeaponType
import com.example.game.network.MultiplayerListener
import com.example.game.network.WebRtcMultiplayerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class GameViewModel(application: Application) : AndroidViewModel(application) {
    private val appCtx = application.applicationContext
    private val settingsRepo = SettingsRepository(appCtx)
    val sound = SoundEngine()

    private val _settings = MutableStateFlow(settingsRepo.load())
    val settings: StateFlow<SettingsState> = _settings.asStateFlow()

    private val _gameState = MutableStateFlow(GameState.MAIN_MENU)
    val gameState: StateFlow<GameState> = _gameState.asStateFlow()

    private val _hud = MutableStateFlow(HudSnapshot())
    val hud: StateFlow<HudSnapshot> = _hud.asStateFlow()

    private val _network = MutableStateFlow(NetworkStatus())
    val network: StateFlow<NetworkStatus> = _network.asStateFlow()

    private val _selectedMode = MutableStateFlow(GameMode.FREE_COMBAT)
    val selectedMode: StateFlow<GameMode> = _selectedMode.asStateFlow()

    private val _showSettingsModal = MutableStateFlow(false)
    val showSettingsModal: StateFlow<Boolean> = _showSettingsModal.asStateFlow()

    private val _showHowToPlayModal = MutableStateFlow(false)
    val showHowToPlayModal: StateFlow<Boolean> = _showHowToPlayModal.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private var lastHudEmitMs = 0L
    private var lastNetSendMs = 0L
    private var previousStateBeforeLobby = GameState.MAIN_MENU

    private lateinit var net: WebRtcMultiplayerManager

    val sim: GameSimulation = GameSimulation(object : SimulationCallbacks {
        override fun onAudioCue(cue: AudioCue, volume: Float) {
            sound.play(cue, volume)
        }

        override fun onHaptic(strength: Int) {
            triggerVibration(strength)
        }

        override fun onLocalFire(
            id: Int, weapon: WeaponType,
            x: Float, y: Float, z: Float,
            vx: Float, vy: Float, vz: Float, dmg: Float
        ) {
            if (sim.isMultiplayer) {
                net.sendFire(id, weapon, x, y, z, vx, vy, vz, dmg)
            }
        }

        override fun onLocalMine(id: Int, x: Float, z: Float) {
            if (sim.isMultiplayer) {
                net.sendMine(id, x, z)
            }
        }

        override fun onHostHitEvent(
            targetIsHost: Boolean, damage: Float,
            bx: Float, by: Float, bz: Float,
            isExplosion: Boolean, weapon: WeaponType
        ) {
            if (sim.isMultiplayer && sim.isHost) {
                net.sendHit(targetIsHost, damage, bx, by, bz, isExplosion, weapon)
            }
        }

        override fun onHostPowerUpEvent(spawnId: Int, collectorIsHost: Boolean) {
            if (sim.isMultiplayer && sim.isHost) {
                net.sendPowerUp(spawnId, collectorIsHost)
            }
        }

        override fun onHostDestroyedEvent(victimIsHost: Boolean) {
            if (sim.isMultiplayer && sim.isHost) {
                net.sendDestroyed(victimIsHost)
            }
        }
    })

    private val netListener = object : MultiplayerListener {
        override fun onStatus(text: String, error: String?) {
            _network.update { it.copy(statusText = text, errorText = error) }
        }

        override fun onRoomCreated(sixDigitCode: String) {
            _network.update {
                it.copy(isHost = true, roomCode = sixDigitCode, errorText = null, disconnectedBanner = false)
            }
            setGameState(GameState.WAITING_FOR_PLAYER)
        }

        override fun onConnected(isHost: Boolean) {
            val s = _settings.value
            _network.update {
                it.copy(
                    isConnected = true,
                    isHost = isHost,
                    statusText = "CONNECTED",
                    errorText = null,
                    disconnectedBanner = false
                )
            }
            net.sendHello(s.playerName, s.selectedVehicleId, s.selectedPaintIndex, _selectedMode.value)
            startMultiplayerMatch(isHost)
        }

        override fun onDisconnected(reason: String) {
            _network.update {
                it.copy(isConnected = false, statusText = reason, errorText = reason, disconnectedBanner = true)
            }
            sound.play(AudioCue.DEFEAT, 0.8f)
        }

        override fun onPingUpdated(pingMs: Int) {
            _network.update { it.copy(pingMs = pingMs) }
        }

        override fun onHello(name: String, vehicleId: String, paintIndex: Int, mode: GameMode) {
            _network.update {
                it.copy(opponentName = name.ifBlank { "OPPONENT" }, opponentVehicleId = vehicleId, opponentPaintIndex = paintIndex)
            }
            val oppSpec = VEHICLES.firstOrNull { it.id == vehicleId } ?: VEHICLES[1]
            synchronized(sim.lock) {
                sim.opponent.spec = oppSpec
                sim.opponent.paintIndex = paintIndex
            }
            if (!_network.value.isHost) {
                _selectedMode.value = mode
            }
        }

        override fun onStatePacket(
            x: Float, y: Float, z: Float, yaw: Float, turret: Float,
            vx: Float, vz: Float, hp: Float, drifting: Boolean, boosting: Boolean,
            steer: Float, shield: Boolean
        ) {
            sim.applyRemoteState(x, y, z, yaw, turret, vx, vz, hp, drifting, boosting, steer, shield)
        }

        override fun onFirePacket(
            id: Int, weapon: WeaponType,
            x: Float, y: Float, z: Float,
            vx: Float, vy: Float, vz: Float, dmg: Float
        ) {
            sim.applyRemoteFire(id, weapon, x, y, z, vx, vy, vz, dmg)
        }

        override fun onMinePacket(id: Int, x: Float, z: Float) {
            sim.applyRemoteMine(id, x, z)
        }

        override fun onHitPacket(
            targetIsHost: Boolean, damage: Float,
            bx: Float, by: Float, bz: Float,
            isExplosion: Boolean, weapon: WeaponType
        ) {
            sim.applyClientHitEvent(targetIsHost, damage, bx, by, bz, isExplosion, weapon)
        }

        override fun onPowerUpPacket(spawnId: Int, collectorIsHost: Boolean) {
            sim.applyPowerUpEvent(spawnId, collectorIsHost)
        }

        override fun onDestroyedPacket(victimIsHost: Boolean) {
            sim.applyDestroyedEvent(victimIsHost)
            _gameState.value = sim.gameState
        }

        override fun onRematchPacket() {
            startMultiplayerMatch(_network.value.isHost)
        }
    }

    init {
        net = WebRtcMultiplayerManager(appCtx, netListener)
        applySettingsToEngine(_settings.value)
        sound.startEngineLoop()
    }

    fun onRenderTick(dt: Float) {
        sim.step(dt)
        val playing = sim.gameState == GameState.PLAYING && sim.player.alive
        val spdNorm = (sim.player.speed() / sim.player.spec.maxSpeed).coerceIn(0f, 1.4f)
        sound.updateEngine(spdNorm, sim.player.isBoosting, sim.player.isDrifting, playing)

        val now = System.currentTimeMillis()
        if (now - lastHudEmitMs >= 33L) {
            lastHudEmitMs = now
            val snap = sim.buildHudSnapshot()
            _hud.value = snap
            if (_gameState.value != sim.gameState) {
                _gameState.value = sim.gameState
            }
        }
        if (sim.isMultiplayer && _network.value.isConnected && now - lastNetSendMs >= 50L) {
            lastNetSendMs = now
            val p = sim.player
            net.sendState(
                p.x, p.y, p.z, p.yaw, p.turretYaw,
                p.vx, p.vz, p.hp, p.isDrifting, p.isBoosting,
                p.steerAngle, p.shieldTimer > 0f
            )
        }
    }

    private fun setGameState(next: GameState) {
        _gameState.value = next
        synchronized(sim.lock) { sim.gameState = next }
    }

    fun openGarage() {
        sound.play(AudioCue.UI_CLICK, 0.8f)
        val spec = currentVehicleSpec()
        synchronized(sim.lock) {
            sim.player.resetAt(0f, 0f, 0.2f, spec, _settings.value.selectedPaintIndex)
        }
        setGameState(GameState.VEHICLE_SELECTION)
    }

    fun openMultiplayerLobby() {
        sound.play(AudioCue.UI_CLICK, 0.8f)
        previousStateBeforeLobby = _gameState.value
        _network.update { it.copy(errorText = null, disconnectedBanner = false) }
        setGameState(GameState.MULTIPLAYER_LOBBY)
    }

    fun backToMainMenu() {
        sound.play(AudioCue.UI_CLICK, 0.7f)
        if (_network.value.isConnected || _gameState.value == GameState.WAITING_FOR_PLAYER || _gameState.value == GameState.CONNECTING) {
            net.disconnect()
            _network.update { NetworkStatus() }
        }
        sim.input.joyX = 0f; sim.input.joyY = 0f
        sim.input.fire = false; sim.input.drift = false; sim.input.boost = false
        setGameState(GameState.MAIN_MENU)
    }

    fun selectMode(mode: GameMode) {
        sound.play(AudioCue.UI_CLICK, 0.7f)
        _selectedMode.value = mode
    }

    fun selectVehicle(vehicle: VehicleSpec) {
        sound.play(AudioCue.UI_CLICK, 0.8f)
        updateSettings { it.copy(selectedVehicleId = vehicle.id, selectedPaintIndex = vehicle.defaultPaint) }
        synchronized(sim.lock) {
            sim.player.resetAt(0f, 0f, 0.2f, vehicle, vehicle.defaultPaint)
        }
    }

    fun selectPaint(index: Int) {
        sound.play(AudioCue.UI_CLICK, 0.7f)
        updateSettings { it.copy(selectedPaintIndex = index) }
        synchronized(sim.lock) {
            sim.player.paintIndex = index
        }
    }

    fun startPractice() {
        sound.play(AudioCue.BOOST_START, 0.75f)
        val s = _settings.value
        val spec = currentVehicleSpec()
        _selectedMode.value = GameMode.PRACTICE
        sim.startMatch(
            newMode = GameMode.PRACTICE,
            multiplayer = false,
            asHost = true,
            playerSpec = spec,
            playerPaint = s.selectedPaintIndex,
            oppSpec = VEHICLES[1],
            oppPaint = 2
        )
        _gameState.value = GameState.PLAYING
    }

    fun createMultiplayerRoom() {
        sound.play(AudioCue.UI_CLICK, 0.9f)
        val s = _settings.value
        net.configureTurn(s.turnUrl, s.turnUsername, s.turnCredential)
        setGameState(GameState.CONNECTING)
        net.createRoom()
    }

    fun joinMultiplayerRoom(code: String) {
        sound.play(AudioCue.UI_CLICK, 0.9f)
        val s = _settings.value
        net.configureTurn(s.turnUrl, s.turnUsername, s.turnCredential)
        val clean = code.filter { it.isDigit() }
        if (clean.length != 6) {
            _network.update { it.copy(errorText = "Enter all 6 numeric digits.") }
            return
        }
        setGameState(GameState.CONNECTING)
        net.joinRoom(clean)
    }

    private fun startMultiplayerMatch(asHost: Boolean) {
        val s = _settings.value
        val pSpec = currentVehicleSpec()
        val oppSpec = VEHICLES.firstOrNull { it.id == _network.value.opponentVehicleId } ?: VEHICLES[1]
        sim.startMatch(
            newMode = if (_selectedMode.value == GameMode.PRACTICE) GameMode.FREE_COMBAT else _selectedMode.value,
            multiplayer = true,
            asHost = asHost,
            playerSpec = pSpec,
            playerPaint = s.selectedPaintIndex,
            oppSpec = oppSpec,
            oppPaint = _network.value.opponentPaintIndex
        )
        _gameState.value = GameState.PLAYING
    }

    fun pauseGame() {
        if (_gameState.value == GameState.PLAYING) {
            sound.play(AudioCue.UI_CLICK, 0.7f)
            sim.input.joyX = 0f; sim.input.joyY = 0f; sim.input.fire = false; sim.input.drift = false; sim.input.boost = false
            setGameState(GameState.PAUSED)
        }
    }

    fun resumeGame() {
        if (_gameState.value == GameState.PAUSED) {
            sound.play(AudioCue.UI_CLICK, 0.7f)
            setGameState(GameState.PLAYING)
        }
    }

    fun requestRespawnOrRematch() {
        sound.play(AudioCue.UI_CLICK, 0.85f)
        if (_gameState.value == GameState.MATCH_FINISHED && sim.isMultiplayer) {
            net.sendRematch()
            startMultiplayerMatch(_network.value.isHost)
        } else {
            sim.respawnLocalPlayer()
            _gameState.value = GameState.PLAYING
        }
    }

    fun copyRoomCode() {
        val code = _network.value.roomCode
        if (code.isBlank()) return
        val cm = appCtx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("IronClash Room Code", code))
        sound.play(AudioCue.UI_CLICK, 0.8f)
        _toastMessage.value = "COPIED CODE $code"
    }

    fun clearToast() { _toastMessage.value = null }

    fun setShowSettings(show: Boolean) {
        sound.play(AudioCue.UI_CLICK, 0.7f)
        _showSettingsModal.value = show
    }

    fun setShowHowToPlay(show: Boolean) {
        sound.play(AudioCue.UI_CLICK, 0.7f)
        _showHowToPlayModal.value = show
    }

    fun toggleMute() {
        updateSettings { it.copy(muted = !it.muted) }
    }

    fun updateSettings(transform: (SettingsState) -> SettingsState) {
        val updated = transform(_settings.value)
        _settings.value = updated
        settingsRepo.save(updated)
        applySettingsToEngine(updated)
    }

    private fun applySettingsToEngine(s: SettingsState) {
        synchronized(sim.lock) {
            sim.quality = s.graphicsQuality
            sim.rayTracingEnabled = s.rayTracingEnabled
            sim.controlSensitivity = s.controlSensitivity
            sim.camDistanceScale = s.cameraDistance
            sim.camSensitivity = s.cameraSensitivity
        }
        sound.sfxVolume = s.sfxVolume
        sound.musicVolume = s.musicVolume
        sound.muted = s.muted
        net.configureTurn(s.turnUrl, s.turnUsername, s.turnCredential)
    }

    fun onGarageDrag(dx: Float) {
        if (_gameState.value == GameState.VEHICLE_SELECTION) {
            sim.garageOrbitAngle -= dx * 0.008f
        }
    }

    fun onAimDrag(dx: Float) {
        if (_gameState.value == GameState.PLAYING) {
            sim.input.aimDeltaYaw += dx
        }
    }

    fun currentVehicleSpec(): VehicleSpec =
        VEHICLES.firstOrNull { it.id == _settings.value.selectedVehicleId } ?: VEHICLES[0]

    private fun triggerVibration(strength: Int) {
        try {
            val ms = when (strength) { 1 -> 18L; 2 -> 40L; else -> 85L }
            val amp = when (strength) { 1 -> 70; 2 -> 140; else -> 240 }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = appCtx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, amp))
            } else {
                @Suppress("DEPRECATION")
                val v = appCtx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(ms, amp))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(ms)
                }
            }
        } catch (_: Throwable) {}
    }

    override fun onCleared() {
        super.onCleared()
        net.release()
        sound.release()
    }
}
