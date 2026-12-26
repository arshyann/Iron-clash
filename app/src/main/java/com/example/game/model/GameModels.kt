package com.example.game.model

enum class GameState {
    MAIN_MENU,
    VEHICLE_SELECTION,
    MULTIPLAYER_LOBBY,
    CONNECTING,
    WAITING_FOR_PLAYER,
    PLAYING,
    PAUSED,
    PLAYER_DESTROYED,
    MATCH_FINISHED
}

enum class GameMode(val label: String, val subtitle: String) {
    FREE_COMBAT("FREE COMBAT", "Open arena duel with unlimited respawns"),
    SURVIVAL_COMBAT("SURVIVAL", "Last vehicle standing wins the round"),
    PRACTICE("PRACTICE", "Test driving, drifting, jumps & weapons solo")
}

enum class GraphicsQuality(
    val label: String,
    val maxParticles: Int,
    val maxSkidMarks: Int,
    val reflectionScale: Float,
    val drawDistance: Float
) {
    LOW("LOW", 160, 180, 0f, 150f),
    MEDIUM("MEDIUM", 320, 360, 0.35f, 200f),
    HIGH("HIGH", 560, 620, 0.5f, 260f)
}

enum class WeaponType(
    val label: String,
    val shortLabel: String,
    val cooldownSec: Float,
    val damage: Float,
    val speed: Float,
    val blastRadius: Float,
    val maxAmmo: Int,
    val reloadSec: Float,
    val colorRgb: FloatArray
) {
    MACHINE_GUN(
        "M240 VULCAN", "MG", 0.085f, 24f, 145f, 0f, 45, 1.4f,
        floatArrayOf(1.0f, 0.78f, 0.28f)
    ),
    ROCKET_LAUNCHER(
        "HYDRA ROCKETS", "RCK", 0.78f, 135f, 68f, 9.5f, 6, 2.2f,
        floatArrayOf(1.0f, 0.38f, 0.08f)
    ),
    ENERGY_CANNON(
        "ARC RAILGUN", "NRG", 1.15f, 185f, 125f, 4.0f, 4, 2.4f,
        floatArrayOf(0.14f, 0.88f, 1.0f)
    ),
    MINE(
        "PROX MINES", "MINE", 1.3f, 220f, 0f, 10.5f, 3, 3.0f,
        floatArrayOf(1.0f, 0.18f, 0.18f)
    )
}

enum class PowerUpType(val label: String, val colorHex: Long, val rgb: FloatArray) {
    HEALTH_REPAIR("REPAIR +350", 0xFF10B981, floatArrayOf(0.06f, 0.85f, 0.52f)),
    SPEED_BOOST("OVERDRIVE", 0xFFFFB020, floatArrayOf(1.0f, 0.72f, 0.12f)),
    SHIELD("AEGIS SHIELD", 0xFF3B82F6, floatArrayOf(0.24f, 0.55f, 1.0f)),
    WEAPON_UPGRADE("AMP ROUNDS", 0xFFFF6A1A, floatArrayOf(1.0f, 0.42f, 0.10f)),
    RAPID_FIRE("RAPID FIRE", 0xFF22D3EE, floatArrayOf(0.14f, 0.88f, 1.0f))
}

enum class VehicleArchetype {
    MUSCLE,
    SPORTS,
    TANK,
    SUV,
    SUPERCAR
}

data class VehicleSpec(
    val id: String,
    val name: String,
    val role: String,
    val archetype: VehicleArchetype,
    val maxSpeed: Float,        // m/s (1 m/s = 3.6 km/h)
    val reverseSpeed: Float,
    val acceleration: Float,
    val braking: Float,
    val handling: Float,        // rad/s base turn rate
    val maxHp: Float,
    val weight: Float,
    val grip: Float,
    val driftSlip: Float,
    val primaryWeapon: WeaponType,
    val specialName: String,
    val specialCooldown: Float,
    val bodyLength: Float,
    val bodyWidth: Float,
    val bodyHeight: Float,
    val wheelRadius: Float,
    val wheelWidth: Float,
    val wheelOffsetX: Float,
    val wheelOffsetZ: Float,
    val defaultPaint: Int,
    // Stat ratings 0..100 for garage UI
    val statSpeed: Int,
    val statAccel: Int,
    val statHandling: Int,
    val statArmor: Int,
    val statWeight: Int
)

val VEHICLE_PAINTS: List<Pair<String, FloatArray>> = listOf(
    "GUNMETAL" to floatArrayOf(0.22f, 0.27f, 0.33f),
    "MOLTEN" to floatArrayOf(0.92f, 0.32f, 0.08f),
    "COBALT" to floatArrayOf(0.12f, 0.38f, 0.78f),
    "CRIMSON" to floatArrayOf(0.76f, 0.12f, 0.16f),
    "OLIVE" to floatArrayOf(0.28f, 0.34f, 0.20f),
    "PHANTOM" to floatArrayOf(0.08f, 0.09f, 0.12f),
    "TITANIUM" to floatArrayOf(0.68f, 0.72f, 0.76f),
    "AMBER" to floatArrayOf(0.88f, 0.62f, 0.10f)
)

val VEHICLES: List<VehicleSpec> = listOf(
    VehicleSpec(
        id = "muscle",
        name = "IRON FANG",
        role = "BALANCED BRAWLER",
        archetype = VehicleArchetype.MUSCLE,
        maxSpeed = 38f,
        reverseSpeed = 16f,
        acceleration = 28f,
        braking = 40f,
        handling = 2.45f,
        maxHp = 1000f,
        weight = 1.65f,
        grip = 6.2f,
        driftSlip = 2.1f,
        primaryWeapon = WeaponType.MACHINE_GUN,
        specialName = "OVERDRIVE BARRAGE",
        specialCooldown = 14f,
        bodyLength = 4.9f,
        bodyWidth = 2.15f,
        bodyHeight = 1.38f,
        wheelRadius = 0.44f,
        wheelWidth = 0.36f,
        wheelOffsetX = 1.06f,
        wheelOffsetZ = 1.56f,
        defaultPaint = 1,
        statSpeed = 76,
        statAccel = 78,
        statHandling = 75,
        statArmor = 72,
        statWeight = 62
    ),
    VehicleSpec(
        id = "sports",
        name = "VIPER RS",
        role = "AGILE FLANKER",
        archetype = VehicleArchetype.SPORTS,
        maxSpeed = 44f,
        reverseSpeed = 18f,
        acceleration = 35f,
        braking = 46f,
        handling = 2.85f,
        maxHp = 820f,
        weight = 1.3f,
        grip = 7.4f,
        driftSlip = 2.4f,
        primaryWeapon = WeaponType.ENERGY_CANNON,
        specialName = "NITRO SURGE",
        specialCooldown = 12f,
        bodyLength = 4.7f,
        bodyWidth = 2.08f,
        bodyHeight = 1.18f,
        wheelRadius = 0.40f,
        wheelWidth = 0.34f,
        wheelOffsetX = 1.04f,
        wheelOffsetZ = 1.48f,
        defaultPaint = 2,
        statSpeed = 89,
        statAccel = 91,
        statHandling = 92,
        statArmor = 54,
        statWeight = 42
    ),
    VehicleSpec(
        id = "tank",
        name = "BASTION X",
        role = "HEAVY JUGGERNAUT",
        archetype = VehicleArchetype.TANK,
        maxSpeed = 27f,
        reverseSpeed = 12f,
        acceleration = 18f,
        braking = 32f,
        handling = 1.85f,
        maxHp = 1550f,
        weight = 3.2f,
        grip = 8.0f,
        driftSlip = 3.4f,
        primaryWeapon = WeaponType.ROCKET_LAUNCHER,
        specialName = "REACTIVE SHIELD",
        specialCooldown = 16f,
        bodyLength = 5.4f,
        bodyWidth = 2.7f,
        bodyHeight = 1.85f,
        wheelRadius = 0.56f,
        wheelWidth = 0.48f,
        wheelOffsetX = 1.28f,
        wheelOffsetZ = 1.72f,
        defaultPaint = 4,
        statSpeed = 52,
        statAccel = 48,
        statHandling = 55,
        statArmor = 100,
        statWeight = 98
    ),
    VehicleSpec(
        id = "suv",
        name = "NOMAD 4X4",
        role = "ALL-TERRAIN BRUISER",
        archetype = VehicleArchetype.SUV,
        maxSpeed = 34f,
        reverseSpeed = 15f,
        acceleration = 24f,
        braking = 36f,
        handling = 2.35f,
        maxHp = 1220f,
        weight = 2.25f,
        grip = 6.8f,
        driftSlip = 2.5f,
        primaryWeapon = WeaponType.ROCKET_LAUNCHER,
        specialName = "EMP SHOCKWAVE",
        specialCooldown = 15f,
        bodyLength = 5.1f,
        bodyWidth = 2.32f,
        bodyHeight = 1.76f,
        wheelRadius = 0.54f,
        wheelWidth = 0.42f,
        wheelOffsetX = 1.15f,
        wheelOffsetZ = 1.62f,
        defaultPaint = 7,
        statSpeed = 68,
        statAccel = 66,
        statHandling = 78,
        statArmor = 86,
        statWeight = 78
    ),
    VehicleSpec(
        id = "supercar",
        name = "APEX ZERO",
        role = "INTERCEPTOR",
        archetype = VehicleArchetype.SUPERCAR,
        maxSpeed = 50f,
        reverseSpeed = 20f,
        acceleration = 41f,
        braking = 52f,
        handling = 2.95f,
        maxHp = 720f,
        weight = 1.15f,
        grip = 8.2f,
        driftSlip = 2.2f,
        primaryWeapon = WeaponType.ENERGY_CANNON,
        specialName = "PHASE DASH",
        specialCooldown = 11f,
        bodyLength = 4.8f,
        bodyWidth = 2.18f,
        bodyHeight = 1.08f,
        wheelRadius = 0.39f,
        wheelWidth = 0.36f,
        wheelOffsetX = 1.08f,
        wheelOffsetZ = 1.50f,
        defaultPaint = 3,
        statSpeed = 100,
        statAccel = 98,
        statHandling = 96,
        statArmor = 44,
        statWeight = 34
    )
)

data class SettingsState(
    val playerName: String = "DRIVER-01",
    val selectedVehicleId: String = "muscle",
    val selectedPaintIndex: Int = 1,
    val graphicsQuality: GraphicsQuality = GraphicsQuality.HIGH,
    val rayTracingEnabled: Boolean = true,
    val showFps: Boolean = false,
    val sfxVolume: Float = 0.85f,
    val musicVolume: Float = 0.45f,
    val muted: Boolean = false,
    val controlSensitivity: Float = 1.0f,
    val cameraDistance: Float = 1.0f,
    val cameraSensitivity: Float = 1.0f,
    val turnUrl: String = "",
    val turnUsername: String = "",
    val turnCredential: String = ""
)

data class NetworkStatus(
    val isConnected: Boolean = false,
    val isHost: Boolean = false,
    val roomCode: String = "",
    val statusText: String = "OFFLINE",
    val errorText: String? = null,
    val pingMs: Int = 0,
    val opponentName: String = "OPPONENT",
    val opponentVehicleId: String = "sports",
    val opponentPaintIndex: Int = 2,
    val disconnectedBanner: Boolean = false
)

data class MinimapBlip(
    val nx: Float, // -1..1 normalized arena x
    val nz: Float, // -1..1 normalized arena z
    val kind: Int  // 0=player, 1=opponent, 2=powerup, 3=mine, 4=target
)

data class HudSnapshot(
    val mode: GameMode = GameMode.PRACTICE,
    val playerHp: Float = 1000f,
    val playerMaxHp: Float = 1000f,
    val opponentHp: Float = 1000f,
    val opponentMaxHp: Float = 1000f,
    val speedKmh: Int = 0,
    val boostPct: Float = 1f,
    val isDrifting: Boolean = false,
    val isBoosting: Boolean = false,
    val isAirborne: Boolean = false,
    val activeWeapon: WeaponType = WeaponType.MACHINE_GUN,
    val ammo: Int = 45,
    val maxAmmo: Int = 45,
    val reloadPct: Float = 0f,
    val specialReadyPct: Float = 1f,
    val specialName: String = "OVERDRIVE BARRAGE",
    val shieldActive: Boolean = false,
    val speedBuffActive: Boolean = false,
    val damageBuffActive: Boolean = false,
    val rapidFireActive: Boolean = false,
    val hitMarkerAlpha: Float = 0f,
    val damageFlashAlpha: Float = 0f,
    val damageAngleDeg: Float = 0f,
    val bannerMessage: String? = null,
    val kills: Int = 0,
    val deaths: Int = 0,
    val targetsDestroyed: Int = 0,
    val fps: Int = 60,
    val winnerText: String? = null,
    val isVictory: Boolean = false,
    val playerYawDeg: Float = 0f,
    val blips: List<MinimapBlip> = emptyList(),
    val rayTracingActive: Boolean = true
)
