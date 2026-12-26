package com.example.game.data

import android.content.Context
import com.example.game.model.GraphicsQuality
import com.example.game.model.SettingsState

class SettingsRepository(context: Context) {
    private val prefs = context.getSharedPreferences("ironclash_settings", Context.MODE_PRIVATE)

    fun load(): SettingsState {
        val qualityStr = prefs.getString("quality", GraphicsQuality.HIGH.name) ?: GraphicsQuality.HIGH.name
        val quality = runCatching { GraphicsQuality.valueOf(qualityStr) }.getOrDefault(GraphicsQuality.HIGH)
        return SettingsState(
            playerName = prefs.getString("player_name", "DRIVER-01") ?: "DRIVER-01",
            selectedVehicleId = prefs.getString("vehicle_id", "muscle") ?: "muscle",
            selectedPaintIndex = prefs.getInt("paint_index", 1),
            graphicsQuality = quality,
            rayTracingEnabled = prefs.getBoolean("ray_tracing", true),
            showFps = prefs.getBoolean("show_fps", false),
            sfxVolume = prefs.getFloat("sfx_vol", 0.85f),
            musicVolume = prefs.getFloat("music_vol", 0.45f),
            muted = prefs.getBoolean("muted", false),
            controlSensitivity = prefs.getFloat("ctrl_sens", 1.0f),
            cameraDistance = prefs.getFloat("cam_dist", 1.0f),
            cameraSensitivity = prefs.getFloat("cam_sens", 1.0f),
            turnUrl = prefs.getString("turn_url", "") ?: "",
            turnUsername = prefs.getString("turn_user", "") ?: "",
            turnCredential = prefs.getString("turn_pass", "") ?: ""
        )
    }

    fun save(s: SettingsState) {
        prefs.edit()
            .putString("player_name", s.playerName.take(16))
            .putString("vehicle_id", s.selectedVehicleId)
            .putInt("paint_index", s.selectedPaintIndex)
            .putString("quality", s.graphicsQuality.name)
            .putBoolean("ray_tracing", s.rayTracingEnabled)
            .putBoolean("show_fps", s.showFps)
            .putFloat("sfx_vol", s.sfxVolume)
            .putFloat("music_vol", s.musicVolume)
            .putBoolean("muted", s.muted)
            .putFloat("ctrl_sens", s.controlSensitivity)
            .putFloat("cam_dist", s.cameraDistance)
            .putFloat("cam_sens", s.cameraSensitivity)
            .putString("turn_url", s.turnUrl.trim())
            .putString("turn_user", s.turnUsername.trim())
            .putString("turn_pass", s.turnCredential)
            .apply()
    }
}
