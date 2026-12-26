package com.example

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.engine.GameGLSurfaceView
import com.example.game.model.GameState
import com.example.game.viewmodel.GameViewModel
import com.example.ui.screens.DestroyedOrFinishedOverlay
import com.example.ui.screens.GameHudScreen
import com.example.ui.screens.GarageScreen
import com.example.ui.screens.HowToPlayModal
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.MultiplayerLobbyScreen
import com.example.ui.screens.PauseOverlay
import com.example.ui.screens.SettingsModal
import com.example.ui.theme.IronClashTheme
import com.example.ui.theme.MoltenOrange
import com.example.ui.theme.ObsidianBg
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val viewModel: GameViewModel by viewModels()
    private var glView: GameGLSurfaceView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        hideSystemBars()

        setContent {
            IronClashTheme {
                IronClashApp(
                    viewModel = viewModel,
                    onSurfaceCreated = { glView = it }
                )
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        glView?.onResume()
    }

    override fun onPause() {
        super.onPause()
        glView?.onPause()
        viewModel.sound.updateEngine(0f, boosting = false, drifting = false, active = false)
    }

    private fun hideSystemBars() {
        val ctrl = WindowCompat.getInsetsController(window, window.decorView)
        ctrl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        ctrl.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun IronClashApp(
    viewModel: GameViewModel,
    onSurfaceCreated: (GameGLSurfaceView) -> Unit
) {
    val gameState by viewModel.gameState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val hud by viewModel.hud.collectAsStateWithLifecycle()
    val network by viewModel.network.collectAsStateWithLifecycle()
    val selectedMode by viewModel.selectedMode.collectAsStateWithLifecycle()
    val showSettings by viewModel.showSettingsModal.collectAsStateWithLifecycle()
    val showHowToPlay by viewModel.showHowToPlayModal.collectAsStateWithLifecycle()
    val toastMsg by viewModel.toastMessage.collectAsStateWithLifecycle()

    val selectedVehicle = viewModel.currentVehicleSpec()

    // Proper Back handling for all secondary & active game states
    BackHandler(enabled = gameState != GameState.MAIN_MENU || showSettings || showHowToPlay) {
        when {
            showSettings -> viewModel.setShowSettings(false)
            showHowToPlay -> viewModel.setShowHowToPlay(false)
            gameState == GameState.PLAYING -> viewModel.pauseGame()
            gameState == GameState.PAUSED -> viewModel.resumeGame()
            else -> viewModel.backToMainMenu()
        }
    }

    // Auto-clear transient toast banners (e.g., copied 6-digit code)
    LaunchedEffect(toastMsg) {
        if (toastMsg != null) {
            delay(2000)
            viewModel.clearToast()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(ObsidianBg)) {
        // Persistent live OpenGL ES 3.0 3D engine canvas beneath Compose UI
        val show3D = gameState == GameState.VEHICLE_SELECTION ||
            gameState == GameState.PLAYING ||
            gameState == GameState.PAUSED ||
            gameState == GameState.PLAYER_DESTROYED ||
            gameState == GameState.MATCH_FINISHED

        AndroidView(
            factory = { ctx ->
                GameGLSurfaceView(
                    context = ctx,
                    sim = viewModel.sim,
                    onTick = { dt -> viewModel.onRenderTick(dt) },
                    onGarageDrag = { dx -> viewModel.onGarageDrag(dx) },
                    onAimDrag = { dx -> viewModel.onAimDrag(dx) }
                ).also(onSurfaceCreated)
            },
            modifier = Modifier.fillMaxSize()
        )

        DisposableEffect(Unit) {
            onDispose { viewModel.sound.updateEngine(0f, boosting = false, drifting = false, active = false) }
        }

        // Active UI layer by GameState
        AnimatedVisibility(visible = gameState == GameState.MAIN_MENU, enter = fadeIn(), exit = fadeOut()) {
            MainMenuScreen(
                playerName = settings.playerName,
                selectedVehicle = selectedVehicle,
                selectedMode = selectedMode,
                muted = settings.muted,
                rayTracingEnabled = settings.rayTracingEnabled,
                onPlaySolo = viewModel::startPractice,
                onOpenMultiplayer = viewModel::openMultiplayerLobby,
                onOpenGarage = viewModel::openGarage,
                onOpenSettings = { viewModel.setShowSettings(true) },
                onOpenHowToPlay = { viewModel.setShowHowToPlay(true) },
                onToggleMute = viewModel::toggleMute
            )
        }

        AnimatedVisibility(visible = gameState == GameState.VEHICLE_SELECTION, enter = fadeIn(), exit = fadeOut()) {
            GarageScreen(
                selectedVehicle = selectedVehicle,
                selectedPaintIndex = settings.selectedPaintIndex,
                onSelectVehicle = viewModel::selectVehicle,
                onSelectPaint = viewModel::selectPaint,
                onBack = viewModel::backToMainMenu,
                onDeployPractice = viewModel::startPractice,
                onDeployMultiplayer = viewModel::openMultiplayerLobby
            )
        }

        AnimatedVisibility(
            visible = gameState == GameState.MULTIPLAYER_LOBBY ||
                gameState == GameState.CONNECTING ||
                gameState == GameState.WAITING_FOR_PLAYER,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            MultiplayerLobbyScreen(
                gameState = gameState,
                network = network,
                selectedMode = selectedMode,
                onSelectMode = viewModel::selectMode,
                onCreateRoom = viewModel::createMultiplayerRoom,
                onJoinRoom = viewModel::joinMultiplayerRoom,
                onCopyCode = viewModel::copyRoomCode,
                onBack = viewModel::backToMainMenu
            )
        }

        if (show3D && gameState != GameState.VEHICLE_SELECTION) {
            GameHudScreen(
                hud = hud,
                playerName = settings.playerName,
                network = network,
                showFps = settings.showFps,
                onJoystickChange = { x, y ->
                    viewModel.sim.input.joyX = x
                    viewModel.sim.input.joyY = y
                },
                onDriftChange = { viewModel.sim.input.drift = it },
                onBoostChange = { viewModel.sim.input.boost = it },
                onFireChange = { viewModel.sim.input.fire = it },
                onSwitchWeapon = viewModel.sim::switchWeapon,
                onReload = viewModel.sim::triggerReload,
                onSpecial = viewModel.sim::triggerSpecial,
                onPause = viewModel::pauseGame
            )
        }

        if (gameState == GameState.PAUSED) {
            PauseOverlay(
                onResume = viewModel::resumeGame,
                onOpenSettings = { viewModel.setShowSettings(true) },
                onOpenControls = { viewModel.setShowHowToPlay(true) },
                onLeave = viewModel::backToMainMenu
            )
        }

        if (gameState == GameState.PLAYER_DESTROYED || gameState == GameState.MATCH_FINISHED) {
            val finished = gameState == GameState.MATCH_FINISHED
            DestroyedOrFinishedOverlay(
                isFinished = finished,
                isVictory = hud.isVictory,
                headline = if (finished) (hud.winnerText ?: "MATCH COMPLETE") else "VEHICLE DESTROYED",
                kills = hud.kills,
                deaths = hud.deaths,
                onPrimaryAction = viewModel::requestRespawnOrRematch,
                onLeave = viewModel::backToMainMenu
            )
        }

        if (showSettings) {
            SettingsModal(
                settings = settings,
                onUpdate = viewModel::updateSettings,
                onDismiss = { viewModel.setShowSettings(false) }
            )
        }

        if (showHowToPlay) {
            HowToPlayModal(onDismiss = { viewModel.setShowHowToPlay(false) })
        }

        if (toastMsg != null) {
            Text(
                text = toastMsg!!,
                style = MaterialTheme.typography.labelLarge,
                color = ObsidianBg,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MoltenOrange)
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}
