package com.example.game.engine

import com.example.game.model.GameMode
import com.example.game.model.GameState
import com.example.game.model.GraphicsQuality
import com.example.game.model.HudSnapshot
import com.example.game.model.MathUtil
import com.example.game.model.MinimapBlip
import com.example.game.model.PowerUpType
import com.example.game.model.VEHICLES
import com.example.game.model.VehicleSpec
import com.example.game.model.WeaponType
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class VehicleBody(var spec: VehicleSpec) {
    var x = 0f
    var y = 0f
    var z = 0f
    var vx = 0f
    var vy = 0f
    var vz = 0f
    var yaw = 0f           // radians, 0 = facing +Z
    var angularVel = 0f
    var turretYaw = 0f     // relative to world
    var wheelAngle = 0f    // spin angle
    var steerAngle = 0f    // front wheel turn angle
    var suspPitch = 0f     // chassis acceleration/braking pitch
    var suspRoll = 0f      // chassis cornering roll
    var suspBounce = 0f    // landing compression
    var isAirborne = false
    var isDrifting = false
    var isBraking = false
    var isBoosting = false
    var hp = spec.maxHp
    var boost = 1f
    var paintIndex = spec.defaultPaint
    var activeWeapon = spec.primaryWeapon
    var ammo = spec.primaryWeapon.maxAmmo
    var reloadTimer = 0f
    var fireCooldown = 0f
    var specialTimer = 0f
    var shieldTimer = 0f
    var speedBuffTimer = 0f
    var damageBuffTimer = 0f
    var rapidFireTimer = 0f
    var alive = true
    var prevRearLx = 0f; var prevRearLz = 0f
    var prevRearRx = 0f; var prevRearRz = 0f
    var hasPrevSkid = false
    var smokeAccum = 0f

    // Remote interpolation targets
    var targetX = 0f; var targetY = 0f; var targetZ = 0f
    var targetYaw = 0f; var targetTurretYaw = 0f
    var targetVx = 0f; var targetVz = 0f

    fun speed(): Float = sqrt(vx * vx + vz * vz)

    fun resetAt(nx: Float, nz: Float, nyaw: Float, newSpec: VehicleSpec, newPaint: Int) {
        spec = newSpec
        paintIndex = newPaint
        x = nx; y = 0f; z = nz
        targetX = nx; targetY = 0f; targetZ = nz
        vx = 0f; vy = 0f; vz = 0f
        yaw = nyaw; targetYaw = nyaw
        turretYaw = nyaw; targetTurretYaw = nyaw
        angularVel = 0f
        wheelAngle = 0f; steerAngle = 0f
        suspPitch = 0f; suspRoll = 0f; suspBounce = 0f
        isAirborne = false; isDrifting = false; isBraking = false; isBoosting = false
        hp = spec.maxHp
        boost = 1f
        activeWeapon = spec.primaryWeapon
        ammo = activeWeapon.maxAmmo
        reloadTimer = 0f; fireCooldown = 0f; specialTimer = 0f
        shieldTimer = 0f; speedBuffTimer = 0f; damageBuffTimer = 0f; rapidFireTimer = 0f
        alive = true
        hasPrevSkid = false
    }
}

class Projectile {
    var active = false
    var id = 0
    var ownerIsPlayer = true
    var weapon = WeaponType.MACHINE_GUN
    var x = 0f; var y = 0f; var z = 0f
    var vx = 0f; var vy = 0f; var vz = 0f
    var life = 0f
    var damage = 0f
    var trailAccum = 0f
}

class DeployedMine {
    var active = false
    var id = 0
    var ownerIsPlayer = true
    var x = 0f; var z = 0f
    var life = 0f
    var blinkPhase = 0f
}

class Particle {
    var active = false
    var kind = 0 // 0=smoke/pollution (alpha), 1=spark (additive), 2=fire/muzzle (additive)
    var x = 0f; var y = 0f; var z = 0f
    var vx = 0f; var vy = 0f; var vz = 0f
    var size = 1f
    var growRate = 0f
    var r = 1f; var g = 1f; var b = 1f; var a = 1f
    var life = 0f; var maxLife = 1f
    var angle = 0f; var spin = 0f
    var gravity = 0f
}

class SkidSegment {
    var active = false
    var x0 = 0f; var z0 = 0f
    var x1 = 0f; var z1 = 0f
    var y = 0.03f
    var halfW = 0.22f
    var alpha = 0.72f
    var age = 0f
}

class PointFlash {
    var x = 0f; var y = 0f; var z = 0f
    var r = 1f; var g = 0.5f; var b = 0.1f
    var intensity = 0f
    var decay = 4f
}

data class ControlInput(
    var joyX: Float = 0f,     // -1 left .. +1 right
    var joyY: Float = 0f,     // +1 forward gas .. -1 reverse/brake
    var drift: Boolean = false,
    var boost: Boolean = false,
    var fire: Boolean = false,
    var aimDeltaYaw: Float = 0f
)

enum class AudioCue {
    MACHINE_GUN, ROCKET, ENERGY, MINE_DROP, EXPLOSION, HIT_METAL,
    COLLISION, POWERUP, BOOST_START, UI_CLICK, VICTORY, DEFEAT, RELOAD
}

interface SimulationCallbacks {
    fun onAudioCue(cue: AudioCue, volume: Float = 1f)
    fun onHaptic(strength: Int) // 1=light, 2=medium, 3=heavy
    fun onLocalFire(id: Int, weapon: WeaponType, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, dmg: Float)
    fun onLocalMine(id: Int, x: Float, z: Float)
    fun onHostHitEvent(targetIsHost: Boolean, damage: Float, bx: Float, by: Float, bz: Float, isExplosion: Boolean, weapon: WeaponType)
    fun onHostPowerUpEvent(spawnId: Int, collectorIsHost: Boolean)
    fun onHostDestroyedEvent(victimIsHost: Boolean)
}

class GameSimulation(private val callbacks: SimulationCallbacks) {
    val lock = Any()

    var gameState = GameState.MAIN_MENU
    var mode = GameMode.PRACTICE
    var quality = GraphicsQuality.HIGH
    var rayTracingEnabled = true
    var isHost = true
    var isMultiplayer = false

    val player = VehicleBody(VEHICLES[0])
    val opponent = VehicleBody(VEHICLES[1])

    val powerUps = ArenaMap.createInitialPowerUps()
    val targets = ArenaMap.createTrainingTargets()

    val projectiles = Array(96) { Projectile() }
    val mines = Array(20) { DeployedMine() }
    val particles = Array(600) { Particle() }
    val skids = Array(640) { SkidSegment() }
    val flashes = Array(4) { PointFlash() }

    private var skidCursor = 0
    private var particleCursor = 0
    private var flashCursor = 0
    private var nextProjectileId = 1
    private var nextMineId = 1

    // Camera state
    var camX = 0f; var camY = 6f; var camZ = -14f
    var camLookX = 0f; var camLookY = 1.5f; var camLookZ = 0f
    var camYawOffset = 0f
    var camShake = 0f
    var camDistanceScale = 1f
    var camSensitivity = 1f
    var controlSensitivity = 1f
    var worldTime = 0f
    var garageOrbitAngle = 0.65f

    // HUD transient feedback
    private var hitMarkerAlpha = 0f
    private var damageFlashAlpha = 0f
    private var damageAngleDeg = 0f
    private var bannerMessage: String? = null
    private var bannerTimer = 0f
    private var kills = 0
    private var deaths = 0
    private var targetsDestroyed = 0
    private var winnerText: String? = null
    private var isVictory = false
    private var fpsSmooth = 60f

    val input = ControlInput()

    // Cached HUD snapshot to minimize allocations
    private val rng = Random(System.currentTimeMillis())

    fun startMatch(
        newMode: GameMode,
        multiplayer: Boolean,
        asHost: Boolean,
        playerSpec: VehicleSpec,
        playerPaint: Int,
        oppSpec: VehicleSpec,
        oppPaint: Int
    ) = synchronized(lock) {
        mode = newMode
        isMultiplayer = multiplayer
        isHost = asHost
        gameState = GameState.PLAYING
        clearPools()
        powerUps.forEach { it.active = true; it.respawnTimer = 0f }
        targets.forEachIndexed { idx, t ->
            t.active = true; t.hp = t.maxHp; t.respawnTimer = 0f; t.hitFlash = 0f
        }
        if (multiplayer) {
            if (asHost) {
                player.resetAt(0f, -20f, 0f, playerSpec, playerPaint)
                opponent.resetAt(0f, 20f, PI.toFloat(), oppSpec, oppPaint)
            } else {
                player.resetAt(0f, 20f, PI.toFloat(), playerSpec, playerPaint)
                opponent.resetAt(0f, -20f, 0f, oppSpec, oppPaint)
            }
        } else {
            player.resetAt(0f, -14f, 0f, playerSpec, playerPaint)
            opponent.resetAt(0f, 38f, PI.toFloat(), oppSpec, oppPaint)
            opponent.alive = false
        }
        camYawOffset = 0f
        camX = player.x - sin(player.yaw) * 11f
        camY = 4.6f
        camZ = player.z - cos(player.yaw) * 11f
        camLookX = player.x; camLookY = 1.6f; camLookZ = player.z
        hitMarkerAlpha = 0f; damageFlashAlpha = 0f
        winnerText = null; isVictory = false
        showBanner(
            when (newMode) {
                GameMode.PRACTICE -> "PRACTICE ARENA READY"
                GameMode.FREE_COMBAT -> "FREE COMBAT ENGAGED"
                GameMode.SURVIVAL_COMBAT -> "SURVIVAL DUEL ENGAGED"
            }
        )
    }

    fun respawnLocalPlayer() = synchronized(lock) {
        val sx = if (isMultiplayer && !isHost) -12f else 12f
        val sz = if (isMultiplayer && !isHost) 24f else -24f
        val yaw = atan2(-sx, -sz)
        player.resetAt(sx, sz, yaw, player.spec, player.paintIndex)
        camYawOffset = 0f
        if (gameState == GameState.PLAYER_DESTROYED || gameState == GameState.MATCH_FINISHED) {
            gameState = GameState.PLAYING
        }
        winnerText = null
        showBanner("VEHICLE REDEPLOYED")
    }

    fun switchWeapon(weapon: WeaponType) = synchronized(lock) {
        if (player.activeWeapon != weapon) {
            player.activeWeapon = weapon
            player.ammo = weapon.maxAmmo
            player.reloadTimer = 0f
            callbacks.onAudioCue(AudioCue.UI_CLICK, 0.7f)
        }
    }

    fun cycleWeapon() = synchronized(lock) {
        val list = WeaponType.entries
        val next = list[(list.indexOf(player.activeWeapon) + 1) % list.size]
        switchWeapon(next)
    }

    fun triggerReload() = synchronized(lock) {
        if (player.reloadTimer <= 0f && player.ammo < player.activeWeapon.maxAmmo) {
            player.reloadTimer = player.activeWeapon.reloadSec
            callbacks.onAudioCue(AudioCue.RELOAD, 0.8f)
        }
    }

    fun triggerSpecial() = synchronized(lock) {
        if (gameState != GameState.PLAYING || !player.alive || player.specialTimer > 0f) return
        player.specialTimer = player.spec.specialCooldown
        callbacks.onAudioCue(AudioCue.POWERUP, 1f)
        callbacks.onHaptic(2)
        when (player.spec.id) {
            "muscle" -> {
                player.rapidFireTimer = 5.5f
                player.damageBuffTimer = 5.5f
                showBanner("OVERDRIVE BARRAGE!")
                spawnFlash(player.x, player.y + 2f, player.z, 1f, 0.6f, 0.1f, 6f, 3f)
            }
            "sports" -> {
                player.boost = 1f
                player.speedBuffTimer = 5.0f
                val fx = sin(player.yaw); val fz = cos(player.yaw)
                player.vx += fx * 22f; player.vz += fz * 22f
                showBanner("NITRO SURGE!")
                spawnExplosionParticles(player.x - fx * 2.5f, player.y + 0.6f, player.z - fz * 2.5f, 0.5f, false)
            }
            "tank" -> {
                player.shieldTimer = 6.5f
                player.hp = (player.hp + 150f).coerceAtMost(player.spec.maxHp)
                showBanner("REACTIVE SHIELD!")
                spawnFlash(player.x, player.y + 2f, player.z, 0.2f, 0.6f, 1f, 7f, 2.5f)
            }
            "suv" -> {
                // EMP shockwave pushes opponent & blasts nearby mines/targets
                showBanner("EMP SHOCKWAVE!")
                spawnFlash(player.x, player.y + 1.5f, player.z, 0.15f, 0.9f, 1f, 14f, 3.2f)
                for (i in 0 until 26) {
                    val a = i * (2f * PI.toFloat() / 26f)
                    spawnParticle(1, player.x, player.y + 0.8f, player.z, cos(a) * 28f, rng.nextFloat() * 4f, sin(a) * 28f, 1.3f, 3f, 0.2f, 0.88f, 1f, 1f, 0.5f, 0f)
                }
                if (isMultiplayer && isHost && opponent.alive) {
                    val d = distXZ(player.x, player.z, opponent.x, opponent.z)
                    if (d < 22f) {
                        applyAuthoritativeDamage(targetIsHost = false, damage = 140f, bx = opponent.x, by = opponent.y + 1f, bz = opponent.z, isExplosion = true, weapon = WeaponType.ENERGY_CANNON)
                    }
                }
                for (t in targets) {
                    if (t.active && distXZ(player.x, player.z, t.x, t.z) < 22f) {
                        damageTarget(t, 200f)
                    }
                }
            }
            else -> {
                // Supercar Phase Dash
                val fx = sin(player.yaw); val fz = cos(player.yaw)
                player.vx += fx * 30f; player.vz += fz * 30f
                player.shieldTimer = 2.0f
                showBanner("PHASE DASH!")
                spawnFlash(player.x, player.y + 1f, player.z, 0.3f, 0.85f, 1f, 8f, 4f)
            }
        }
    }

    fun showBanner(msg: String, duration: Float = 2.2f) {
        bannerMessage = msg
        bannerTimer = duration
    }

    fun applyRemoteState(
        rx: Float, ry: Float, rz: Float,
        ryaw: Float, rturret: Float,
        rvx: Float, rvz: Float,
        rhp: Float, rdrifting: Boolean, rboosting: Boolean,
        rsteer: Float, rshield: Boolean
    ) = synchronized(lock) {
        opponent.alive = rhp > 0f
        opponent.targetX = rx
        opponent.targetY = ry
        opponent.targetZ = rz
        opponent.targetYaw = ryaw
        opponent.targetTurretYaw = rturret
        opponent.targetVx = rvx
        opponent.targetVz = rvz
        opponent.isDrifting = rdrifting
        opponent.isBoosting = rboosting
        opponent.steerAngle = rsteer
        opponent.shieldTimer = if (rshield) 0.5f else 0f
        if (!isHost) {
            opponent.hp = rhp
        }
    }

    fun applyRemoteFire(id: Int, weapon: WeaponType, x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, dmg: Float) = synchronized(lock) {
        spawnProjectile(id, ownerIsPlayer = false, weapon, x, y, z, vx, vy, vz, dmg)
        spawnMuzzleFlash(x, y, z, vx, vz, weapon)
        callbacks.onAudioCue(
            when (weapon) {
                WeaponType.MACHINE_GUN -> AudioCue.MACHINE_GUN
                WeaponType.ROCKET_LAUNCHER -> AudioCue.ROCKET
                WeaponType.ENERGY_CANNON -> AudioCue.ENERGY
                WeaponType.MINE -> AudioCue.MINE_DROP
            }, 0.55f
        )
    }

    fun applyRemoteMine(id: Int, x: Float, z: Float) = synchronized(lock) {
        spawnMine(id, ownerIsPlayer = false, x, z)
    }

    fun applyClientHitEvent(targetIsHost: Boolean, damage: Float, bx: Float, by: Float, bz: Float, isExplosion: Boolean, weapon: WeaponType) = synchronized(lock) {
        val targetIsLocalPlayer = (isHost && targetIsHost) || (!isHost && !targetIsHost)
        if (targetIsLocalPlayer) {
            player.hp = (player.hp - damage).coerceAtLeast(0f)
            damageFlashAlpha = 0.85f
            damageAngleDeg = (atan2(bx - player.x, bz - player.z) - player.yaw) * MathUtil.RAD_TO_DEG
            camShake = (camShake + if (isExplosion) 0.9f else 0.25f).coerceAtMost(1.3f)
            callbacks.onHaptic(if (isExplosion) 3 else 1)
        } else {
            opponent.hp = (opponent.hp - damage).coerceAtLeast(0f)
            hitMarkerAlpha = 1f
        }
        if (isExplosion) {
            spawnExplosionParticles(bx, by, bz, if (weapon == WeaponType.MINE) 1.25f else 1.0f, true)
            callbacks.onAudioCue(AudioCue.EXPLOSION, 0.9f)
        } else {
            spawnSparkBurst(bx, by, bz, if (weapon == WeaponType.ENERGY_CANNON) 0 else 1, 14)
            callbacks.onAudioCue(AudioCue.HIT_METAL, 0.65f)
        }
    }

    fun applyPowerUpEvent(spawnId: Int, collectorIsHost: Boolean) = synchronized(lock) {
        val p = powerUps.firstOrNull { it.id == spawnId } ?: return
        p.active = false
        p.respawnTimer = 14f
        val localCollected = (isHost && collectorIsHost) || (!isHost && !collectorIsHost)
        val v = if (localCollected) player else opponent
        applyPowerUpToVehicle(v, p.type, localCollected)
    }

    fun applyDestroyedEvent(victimIsHost: Boolean) = synchronized(lock) {
        val localDied = (isHost && victimIsHost) || (!isHost && !victimIsHost)
        if (localDied) {
            player.hp = 0f
            player.alive = false
            deaths++
            spawnExplosionParticles(player.x, player.y + 1.2f, player.z, 1.65f, true)
            callbacks.onAudioCue(AudioCue.EXPLOSION, 1f)
            callbacks.onAudioCue(AudioCue.DEFEAT, 0.9f)
            callbacks.onHaptic(3)
            camShake = 1.5f
            if (mode == GameMode.SURVIVAL_COMBAT) {
                gameState = GameState.MATCH_FINISHED
                isVictory = false
                winnerText = "DEFEAT — ${opponent.spec.name}"
            } else {
                gameState = GameState.PLAYER_DESTROYED
            }
        } else {
            opponent.hp = 0f
            opponent.alive = false
            kills++
            spawnExplosionParticles(opponent.x, opponent.y + 1.2f, opponent.z, 1.65f, true)
            callbacks.onAudioCue(AudioCue.EXPLOSION, 1f)
            callbacks.onAudioCue(AudioCue.VICTORY, 0.9f)
            showBanner("OPPONENT DESTROYED!")
            if (mode == GameMode.SURVIVAL_COMBAT) {
                gameState = GameState.MATCH_FINISHED
                isVictory = true
                winnerText = "VICTORY — ARENA DOMINATED"
            }
        }
    }

    fun step(rawDt: Float) = synchronized(lock) {
        val dt = rawDt.coerceIn(0.001f, 0.05f)
        worldTime += dt
        if (rawDt > 0.0001f) {
            fpsSmooth = MathUtil.lerp(fpsSmooth, (1f / rawDt).coerceIn(1f, 120f), 0.08f)
        }

        if (gameState == GameState.VEHICLE_SELECTION) {
            garageOrbitAngle += dt * 0.42f
            updateParticles(dt)
            updateFlashes(dt)
            return
        }

        if (gameState == GameState.MAIN_MENU || gameState == GameState.MULTIPLAYER_LOBBY ||
            gameState == GameState.CONNECTING || gameState == GameState.WAITING_FOR_PLAYER
        ) {
            garageOrbitAngle += dt * 0.16f
            updateParticles(dt)
            return
        }

        if (gameState == GameState.PAUSED) return

        // Update transient HUD timers
        hitMarkerAlpha = (hitMarkerAlpha - dt * 3.8f).coerceAtLeast(0f)
        damageFlashAlpha = (damageFlashAlpha - dt * 2.2f).coerceAtLeast(0f)
        if (bannerTimer > 0f) {
            bannerTimer -= dt
            if (bannerTimer <= 0f) bannerMessage = null
        }

        if (player.alive && gameState == GameState.PLAYING) {
            stepPlayerVehicle(dt)
        } else {
            // Keep smoke billowing off wreck
            if (rng.nextFloat() < dt * 12f) {
                spawnSmokePuff(player.x + rng.nextFloat() * 1.6f - 0.8f, player.y + 0.9f, player.z + rng.nextFloat() * 1.6f - 0.8f, 0.12f, 0.11f, 0.11f, 0.65f, 1.4f, 1.6f)
            }
        }

        if (isMultiplayer) {
            stepRemoteOpponent(dt)
        }

        stepProjectiles(dt)
        stepMines(dt)
        stepPowerUps(dt)
        if (mode == GameMode.PRACTICE) stepTargets(dt)
        updateParticles(dt)
        updateSkids(dt)
        updateFlashes(dt)
        updateCamera(dt)
    }

    private fun stepPlayerVehicle(dt: Float) {
        val v = player
        val spec = v.spec

        // Cooldowns & buffs
        if (v.fireCooldown > 0f) v.fireCooldown -= dt
        if (v.specialTimer > 0f) v.specialTimer = (v.specialTimer - dt).coerceAtLeast(0f)
        if (v.shieldTimer > 0f) v.shieldTimer -= dt
        if (v.speedBuffTimer > 0f) v.speedBuffTimer -= dt
        if (v.damageBuffTimer > 0f) v.damageBuffTimer -= dt
        if (v.rapidFireTimer > 0f) v.rapidFireTimer -= dt
        if (v.reloadTimer > 0f) {
            v.reloadTimer -= dt
            if (v.reloadTimer <= 0f) {
                v.ammo = v.activeWeapon.maxAmmo
            }
        }

        // Single dynamic joystick controls BOTH gas/reverse AND steering!
        val throttleRaw = input.joyY.coerceIn(-1f, 1f)
        val steerRaw = input.joyX.coerceIn(-1f, 1f) * controlSensitivity.coerceIn(0.6f, 1.6f)
        val steer = steerRaw.coerceIn(-1f, 1f)

        val fx = sin(v.yaw)
        val fz = cos(v.yaw)
        val rx = cos(v.yaw)
        val rz = -sin(v.yaw)

        val forwardSpeed = v.vx * fx + v.vz * fz
        val lateralSpeed = v.vx * rx + v.vz * rz

        val speedMult = if (v.speedBuffTimer > 0f) 1.28f else 1f
        val wantBoost = input.boost && v.boost > 0.06f && throttleRaw > 0.1f
        v.isBoosting = wantBoost
        if (wantBoost) {
            v.boost = (v.boost - dt * 0.34f).coerceAtLeast(0f)
        } else {
            v.boost = (v.boost + dt * 0.14f).coerceAtMost(1f)
        }

        val maxSpd = spec.maxSpeed * speedMult * (if (wantBoost) 1.42f else 1f)
        val accelForce = spec.acceleration * speedMult * (if (wantBoost) 1.75f else 1f)

        v.isBraking = false
        var newFwd = forwardSpeed
        if (throttleRaw > 0.08f) {
            if (forwardSpeed < -1f) {
                v.isBraking = true
                newFwd += spec.braking * throttleRaw * dt
            } else {
                newFwd += accelForce * throttleRaw * dt
            }
        } else if (throttleRaw < -0.08f) {
            if (forwardSpeed > 1.5f) {
                v.isBraking = true
                newFwd += spec.braking * throttleRaw * dt
            } else {
                newFwd += spec.acceleration * 0.65f * throttleRaw * dt
            }
        } else {
            // Natural rolling drag
            val drag = 11.5f * dt
            if (abs(newFwd) <= drag) newFwd = 0f else newFwd -= kotlin.math.sign(newFwd) * drag
        }

        if (input.drift && !v.isAirborne) {
            v.isBraking = true
            newFwd *= (1f - 0.55f * dt)
        }

        newFwd = newFwd.coerceIn(-spec.reverseSpeed, maxSpd)

        // Smooth speed-dependent steering
        val speedFactor = MathUtil.clamp(abs(forwardSpeed) / 10f, 0f, 1f)
        val turnSign = if (forwardSpeed >= -0.4f) 1f else -1f
        val driftTurnBoost = if (input.drift) 1.38f else 1f
        // NOTE: positive joyX (right) turns clockwise in XZ (+Z forward, +X right => yaw decreases)
        val targetAngVel = -steer * spec.handling * driftTurnBoost * speedFactor * turnSign
        v.angularVel = MathUtil.lerp(v.angularVel, targetAngVel, (dt * 10f).coerceAtMost(1f))
        if (!v.isAirborne) {
            v.yaw += v.angularVel * dt
        }
        v.steerAngle = MathUtil.lerp(v.steerAngle, -steer * 0.52f, (dt * 12f).coerceAtMost(1f))

        // Lateral grip vs handbrake drifting slip
        val isSlipping = !v.isAirborne && (input.drift || (abs(lateralSpeed) > 6.5f && abs(steer) > 0.3f)) && abs(forwardSpeed) > 6f
        v.isDrifting = isSlipping
        val gripRate = if (input.drift) spec.driftSlip else spec.grip
        val newLat = if (v.isAirborne) lateralSpeed else MathUtil.lerp(lateralSpeed, 0f, (gripRate * dt).coerceAtMost(1f))

        val nfx = sin(v.yaw); val nfz = cos(v.yaw)
        val nrx = cos(v.yaw); val nrz = -sin(v.yaw)
        v.vx = nfx * newFwd + nrx * newLat
        v.vz = nfz * newFwd + nrz * newLat

        // Integrate horizontal position & resolve arena prop collisions
        val nextX = v.x + v.vx * dt
        val nextZ = v.z + v.vz * dt
        resolveCollisions(v, nextX, nextZ)

        // Ground height, launch ramps & airborne jump physics
        val groundH = ArenaMap.getGroundHeight(v.x, v.z)
        if (v.y > groundH + 0.08f || v.vy > 0.5f) {
            v.isAirborne = true
            v.vy -= 26f * dt // snappy arcade gravity
            v.y += v.vy * dt
            if (v.y <= groundH) {
                if (v.vy < -6f) {
                    v.suspBounce = (-v.vy * 0.025f).coerceAtMost(0.38f)
                    camShake = (camShake + 0.28f).coerceAtMost(0.9f)
                    spawnDustBurst(v.x, groundH + 0.1f, v.z, 8)
                    callbacks.onAudioCue(AudioCue.COLLISION, 0.45f)
                }
                v.y = groundH
                v.vy = 0f
                v.isAirborne = false
            }
        } else {
            val prevGround = v.y
            v.y = groundH
            // Ramp launch kick!
            val slopeVy = (groundH - prevGround) / dt
            if (slopeVy > 2.2f && v.speed() > 14f) {
                v.vy = slopeVy.coerceAtMost(16f)
            } else {
                v.vy = 0f
            }
            v.isAirborne = false
        }

        // Suspension pitch/roll visuals
        val accelDiff = (newFwd - forwardSpeed) / dt
        val targetPitch = (-accelDiff * 0.0028f).coerceIn(-0.10f, 0.10f)
        val targetRoll = (-steer * (abs(forwardSpeed) / maxSpd) * (if (input.drift) 0.14f else 0.08f)).coerceIn(-0.15f, 0.15f)
        v.suspPitch = MathUtil.lerp(v.suspPitch, targetPitch, (dt * 9f).coerceAtMost(1f))
        v.suspRoll = MathUtil.lerp(v.suspRoll, targetRoll, (dt * 9f).coerceAtMost(1f))
        v.suspBounce = MathUtil.lerp(v.suspBounce, 0f, (dt * 8f).coerceAtMost(1f))
        v.wheelAngle += (newFwd / spec.wheelRadius) * dt

        // Turret aiming smoothly tracks camera look direction
        if (abs(input.aimDeltaYaw) > 0.0001f) {
            camYawOffset -= input.aimDeltaYaw * 0.0055f * camSensitivity
            input.aimDeltaYaw = 0f
        } else if (abs(steer) > 0.15f && abs(forwardSpeed) > 2f) {
            // Gently recenter camera behind car while driving
            camYawOffset = MathUtil.lerp(camYawOffset, 0f, (dt * 1.4f).coerceAtMost(1f))
        }
        val desiredTurret = v.yaw + camYawOffset
        v.turretYaw = MathUtil.lerpAngle(v.turretYaw, desiredTurret, (dt * 14f).coerceAtMost(1f))

        // Vehicle-to-vehicle bump collision
        if (isMultiplayer && opponent.alive) {
            val dx = v.x - opponent.x
            val dz = v.z - opponent.z
            val dSq = dx * dx + dz * dz
            val minD = 3.8f
            if (dSq < minD * minD && dSq > 0.001f) {
                val d = sqrt(dSq)
                val nx = dx / d; val nz = dz / d
                val push = (minD - d) * 0.65f
                v.x += nx * push; v.z += nz * push
                val rel = (v.vx - opponent.vx) * nx + (v.vz - opponent.vz) * nz
                if (rel < -2f) {
                    v.vx -= nx * rel * 0.7f
                    v.vz -= nz * rel * 0.7f
                    spawnSparkBurst((v.x + opponent.x) * 0.5f, v.y + 0.9f, (v.z + opponent.z) * 0.5f, 1, 10)
                    callbacks.onAudioCue(AudioCue.COLLISION, 0.7f)
                    callbacks.onHaptic(2)
                    camShake = (camShake + 0.4f).coerceAtMost(1f)
                }
            }
        }

        // Persistent TIRE SKID MARKS + drift smoke!
        emitSkidMarksAndSmoke(v, dt)

        // Boost exhaust flames & sparks
        if (wantBoost) {
            val bx = v.x - nfx * (spec.bodyLength * 0.54f)
            val bz = v.z - nfz * (spec.bodyLength * 0.54f)
            spawnParticle(
                kind = 2, x = bx + (rng.nextFloat() - 0.5f) * 0.7f, y = v.y + 0.42f, z = bz + (rng.nextFloat() - 0.5f) * 0.7f,
                vx = -nfx * 10f, vy = 0.6f, vz = -nfz * 10f,
                size = 0.85f, growRate = 1.6f, r = 0.35f, g = 0.85f, b = 1f, a = 0.92f,
                life = 0.16f, gravity = 0f
            )
        }

        // Engine damage smoke & fire when damaged
        val hpRatio = v.hp / spec.maxHp
        if (hpRatio < 0.6f) {
            v.smokeAccum += dt * (if (hpRatio < 0.28f) 28f else 12f)
            while (v.smokeAccum >= 1f) {
                v.smokeAccum -= 1f
                val hx = v.x + nfx * (spec.bodyLength * 0.32f) + (rng.nextFloat() - 0.5f) * 0.6f
                val hz = v.z + nfz * (spec.bodyLength * 0.32f) + (rng.nextFloat() - 0.5f) * 0.6f
                val dark = if (hpRatio < 0.28f) 0.10f else 0.24f
                spawnSmokePuff(hx, v.y + 1.15f, hz, dark, dark, dark, 0.58f, 0.9f, 2.2f)
                if (hpRatio < 0.28f && rng.nextFloat() < 0.45f) {
                    spawnParticle(2, hx, v.y + 1.1f, hz, (rng.nextFloat() - 0.5f) * 1.5f, 3.5f, (rng.nextFloat() - 0.5f) * 1.5f, 0.75f, 0.5f, 1f, 0.48f, 0.08f, 0.9f, 0.25f, 0f)
                }
            }
        }

        // Firing weapons
        if (input.fire) {
            tryFirePlayerWeapon()
        }
    }

    private fun tryFirePlayerWeapon() {
        val v = player
        if (v.fireCooldown > 0f || v.reloadTimer > 0f) return
        if (v.ammo <= 0) {
            triggerReload()
            return
        }
        val w = v.activeWeapon
        val cdMult = if (v.rapidFireTimer > 0f) 0.5f else 1f
        val dmgMult = if (v.damageBuffTimer > 0f) 1.55f else 1f
        v.fireCooldown = w.cooldownSec * cdMult
        v.ammo--

        val tx = sin(v.turretYaw)
        val tz = cos(v.turretYaw)
        val mountY = v.y + v.spec.bodyHeight + 0.32f
        val spawnX = v.x + tx * 2.1f
        val spawnZ = v.z + tz * 2.1f

        if (w == WeaponType.MINE) {
            val id = nextMineId++
            val mx = v.x - sin(v.yaw) * 3.0f
            val mz = v.z - cos(v.yaw) * 3.0f
            spawnMine(id, ownerIsPlayer = true, mx, mz)
            callbacks.onLocalMine(id, mx, mz)
            callbacks.onAudioCue(AudioCue.MINE_DROP, 0.85f)
            callbacks.onHaptic(1)
        } else {
            val id = nextProjectileId++
            val spread = if (w == WeaponType.MACHINE_GUN) (rng.nextFloat() - 0.5f) * 0.035f else 0f
            val fireYaw = v.turretYaw + spread
            val fx = sin(fireYaw)
            val fz = cos(fireYaw)
            val vx = fx * w.speed + v.vx * 0.2f
            val vy = if (w == WeaponType.ROCKET_LAUNCHER) 0.5f else 0f
            val vz = fz * w.speed + v.vz * 0.2f
            val dmg = w.damage * dmgMult
            spawnProjectile(id, ownerIsPlayer = true, w, spawnX, mountY, spawnZ, vx, vy, vz, dmg)
            spawnMuzzleFlash(spawnX, mountY, spawnZ, fx, fz, w)
            callbacks.onLocalFire(id, w, spawnX, mountY, spawnZ, vx, vy, vz, dmg)
            callbacks.onAudioCue(
                when (w) {
                    WeaponType.MACHINE_GUN -> AudioCue.MACHINE_GUN
                    WeaponType.ROCKET_LAUNCHER -> AudioCue.ROCKET
                    WeaponType.ENERGY_CANNON -> AudioCue.ENERGY
                    WeaponType.MINE -> AudioCue.MINE_DROP
                }, 0.9f
            )
            if (w == WeaponType.ROCKET_LAUNCHER || w == WeaponType.ENERGY_CANNON) {
                camShake = (camShake + 0.22f).coerceAtMost(0.8f)
                callbacks.onHaptic(2)
            }
        }

        if (v.ammo == 0) {
            triggerReload()
        }
    }

    private fun stepRemoteOpponent(dt: Float) {
        val o = opponent
        val t = (dt * 12f).coerceAtMost(1f)
        o.x = MathUtil.lerp(o.x, o.targetX, t)
        o.y = MathUtil.lerp(o.y, o.targetY, t)
        o.z = MathUtil.lerp(o.z, o.targetZ, t)
        o.yaw = MathUtil.lerpAngle(o.yaw, o.targetYaw, t)
        o.turretYaw = MathUtil.lerpAngle(o.turretYaw, o.targetTurretYaw, t)
        o.vx = MathUtil.lerp(o.vx, o.targetVx, t)
        o.vz = MathUtil.lerp(o.vz, o.targetVz, t)
        o.wheelAngle += (o.speed() / o.spec.wheelRadius) * dt
        emitSkidMarksAndSmoke(o, dt)
    }

    private fun emitSkidMarksAndSmoke(v: VehicleBody, dt: Float) {
        if (v.isAirborne || !v.alive) {
            v.hasPrevSkid = false
            return
        }
        val shouldSkid = v.isDrifting || (v.isBraking && v.speed() > 9f)
        if (shouldSkid) {
            val fx = sin(v.yaw); val fz = cos(v.yaw)
            val rx = cos(v.yaw); val rz = -sin(v.yaw)
            val rearOffset = -v.spec.wheelOffsetZ
            val trackHalf = v.spec.wheelOffsetX * 0.96f
            val rlx = v.x + fx * rearOffset - rx * trackHalf
            val rlz = v.z + fz * rearOffset - rz * trackHalf
            val rrx = v.x + fx * rearOffset + rx * trackHalf
            val rrz = v.z + fz * rearOffset + rz * trackHalf

            if (v.hasPrevSkid) {
                val dl = distXZ(v.prevRearLx, v.prevRearLz, rlx, rlz)
                if (dl in 0.25f..6f) {
                    addSkidSegment(v.prevRearLx, v.prevRearLz, rlx, rlz, v.y + 0.035f, v.spec.wheelWidth * 0.52f)
                    addSkidSegment(v.prevRearRx, v.prevRearRz, rrx, rrz, v.y + 0.035f, v.spec.wheelWidth * 0.52f)
                }
            }
            v.prevRearLx = rlx; v.prevRearLz = rlz
            v.prevRearRx = rrx; v.prevRearRz = rrz
            v.hasPrevSkid = true

            // Billowing tire drift smoke
            if (rng.nextFloat() < dt * 42f) {
                val side = if (rng.nextBoolean()) rlx to rlz else rrx to rrz
                spawnSmokePuff(side.first, v.y + 0.25f, side.second, 0.78f, 0.78f, 0.80f, 0.42f, 0.75f, 2.1f)
            }
        } else {
            v.hasPrevSkid = false
            // Light dust kickup at high speed
            if (v.speed() > 16f && rng.nextFloat() < dt * 10f) {
                val fx = sin(v.yaw); val fz = cos(v.yaw)
                spawnSmokePuff(v.x - fx * 2.2f + (rng.nextFloat() - 0.5f) * 1.4f, v.y + 0.2f, v.z - fz * 2.2f + (rng.nextFloat() - 0.5f) * 1.4f, 0.55f, 0.50f, 0.44f, 0.22f, 0.65f, 1.4f)
            }
        }
    }

    private fun resolveCollisions(v: VehicleBody, nextX: Float, nextZ: Float) {
        val radius = v.spec.bodyWidth * 0.58f
        var fx = nextX.coerceIn(-ArenaMap.HALF_SIZE + 3.2f, ArenaMap.HALF_SIZE - 3.2f)
        var fz = nextZ.coerceIn(-ArenaMap.HALF_SIZE + 3.2f, ArenaMap.HALF_SIZE - 3.2f)
        if (fx != nextX) { v.vx = -v.vx * 0.35f; onImpactSpark(fx, v.y + 0.8f, fz) }
        if (fz != nextZ) { v.vz = -v.vz * 0.35f; onImpactSpark(fx, v.y + 0.8f, fz) }

        for (p in ArenaMap.props) {
            if (p.kind == PropKind.FLOODLIGHT_TOWER) continue
            if (v.y > p.y + p.h * 0.5f) continue
            val hx = p.w * 0.5f + radius
            val hz = p.d * 0.5f + radius
            val dx = fx - p.x
            val dz = fz - p.z
            if (abs(dx) < hx && abs(dz) < hz) {
                val overlapX = hx - abs(dx)
                val overlapZ = hz - abs(dz)
                if (overlapX < overlapZ) {
                    val sign = if (dx >= 0f) 1f else -1f
                    fx = p.x + sign * hx
                    if (abs(v.vx) > 6f) {
                        onImpactSpark(fx - sign * 0.4f, v.y + 0.8f, fz)
                    }
                    v.vx = -v.vx * 0.3f
                } else {
                    val sign = if (dz >= 0f) 1f else -1f
                    fz = p.z + sign * hz
                    if (abs(v.vz) > 6f) {
                        onImpactSpark(fx, v.y + 0.8f, fz - sign * 0.4f)
                    }
                    v.vz = -v.vz * 0.3f
                }
            }
        }
        v.x = fx
        v.z = fz
    }

    private fun onImpactSpark(x: Float, y: Float, z: Float) {
        spawnSparkBurst(x, y, z, 1, 9)
        camShake = (camShake + 0.2f).coerceAtMost(0.75f)
        callbacks.onAudioCue(AudioCue.COLLISION, 0.5f)
    }

    private fun stepProjectiles(dt: Float) {
        for (p in projectiles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) {
                p.active = false
                continue
            }
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt

            // Continuous rocket smoke + pollution exhaust & glowing tracer trails!
            p.trailAccum += dt
            if (p.weapon == WeaponType.ROCKET_LAUNCHER && p.trailAccum >= 0.018f) {
                p.trailAccum = 0f
                // Thick dark pollution smoke plume
                spawnSmokePuff(p.x, p.y, p.z, 0.18f, 0.17f, 0.16f, 0.72f, 0.78f, 2.8f)
                // Bright fiery rocket booster core
                spawnParticle(2, p.x, p.y, p.z, (rng.nextFloat() - 0.5f) * 2f, (rng.nextFloat() - 0.5f) * 2f, (rng.nextFloat() - 0.5f) * 2f, 0.65f, 1.5f, 1f, 0.52f, 0.12f, 0.95f, 0.16f, 0f)
            } else if (p.weapon == WeaponType.ENERGY_CANNON && p.trailAccum >= 0.022f) {
                p.trailAccum = 0f
                spawnParticle(2, p.x, p.y, p.z, 0f, 0f, 0f, 0.68f, -0.5f, 0.14f, 0.92f, 1f, 0.85f, 0.22f, 0f)
            }

            // World prop hit check
            if (p.y <= 0.1f || ArenaMap.isPointInsideSolidProp(p.x, p.y, p.z, 0.35f)) {
                detonateProjectile(p, hitVehicle = null)
                continue
            }

            // Practice targets hit check
            if (mode == GameMode.PRACTICE) {
                var hitTarget = false
                for (t in targets) {
                    if (!t.active) continue
                    if (distXZ(p.x, p.z, t.x, t.z) < 2.4f && p.y < 3.6f) {
                        damageTarget(t, p.damage)
                        detonateProjectile(p, hitVehicle = null)
                        hitTarget = true
                        break
                    }
                }
                if (hitTarget) continue
            }

            // Vehicle hit check (host authoritative in multiplayer)
            if (isMultiplayer) {
                val target = if (p.ownerIsPlayer) opponent else player
                if (target.alive && distXZ(p.x, p.z, target.x, target.z) < 2.55f && abs(p.y - (target.y + 1.0f)) < 2.2f) {
                    if (isHost) {
                        val targetIsHost = !p.ownerIsPlayer
                        applyAuthoritativeDamage(
                            targetIsHost, p.damage, p.x, p.y, p.z,
                            isExplosion = p.weapon.blastRadius > 0f, weapon = p.weapon
                        )
                    } else if (p.ownerIsPlayer) {
                        // Immediate visual spark confirmation on client while awaiting host validation
                        spawnSparkBurst(p.x, p.y, p.z, 1, 12)
                        hitMarkerAlpha = 0.6f
                    }
                    detonateProjectile(p, hitVehicle = target)
                }
            }
        }
    }

    private fun detonateProjectile(p: Projectile, hitVehicle: VehicleBody?) {
        p.active = false
        val isBlast = p.weapon.blastRadius > 0f
        if (isBlast) {
            spawnExplosionParticles(p.x, p.y.coerceAtLeast(0.4f), p.z, if (p.weapon == WeaponType.ROCKET_LAUNCHER) 1.15f else 0.7f, p.weapon == WeaponType.ROCKET_LAUNCHER)
            callbacks.onAudioCue(AudioCue.EXPLOSION, 0.75f)
            if (isMultiplayer && isHost && hitVehicle == null) {
                // Area blast splash check
                val r = p.weapon.blastRadius
                if (player.alive && distXZ(p.x, p.z, player.x, player.z) < r) {
                    val splash = p.damage * (1f - distXZ(p.x, p.z, player.x, player.z) / r) * 0.65f
                    if (splash > 12f) applyAuthoritativeDamage(targetIsHost = true, splash, p.x, p.y, p.z, true, p.weapon)
                }
                if (opponent.alive && distXZ(p.x, p.z, opponent.x, opponent.z) < r) {
                    val splash = p.damage * (1f - distXZ(p.x, p.z, opponent.x, opponent.z) / r) * 0.85f
                    if (splash > 12f) applyAuthoritativeDamage(targetIsHost = false, splash, p.x, p.y, p.z, true, p.weapon)
                }
            }
            if (mode == GameMode.PRACTICE) {
                for (t in targets) {
                    if (t.active && distXZ(p.x, p.z, t.x, t.z) < p.weapon.blastRadius) {
                        damageTarget(t, p.damage * 0.75f)
                    }
                }
            }
        } else {
            // Crisp metallic ricochet sparks when machine gun bullets strike!
            spawnSparkBurst(p.x, p.y.coerceAtLeast(0.3f), p.z, 1, 14)
            spawnFlash(p.x, p.y.coerceAtLeast(0.3f), p.z, 1f, 0.75f, 0.25f, 3.2f, 12f)
            if (hitVehicle != null) {
                callbacks.onAudioCue(AudioCue.HIT_METAL, 0.6f)
            }
        }
    }

    private fun applyAuthoritativeDamage(
        targetIsHost: Boolean,
        damage: Float,
        bx: Float, by: Float, bz: Float,
        isExplosion: Boolean,
        weapon: WeaponType
    ) {
        val victim = if (targetIsHost) player else opponent
        if (!victim.alive) return
        val actualDmg = if (victim.shieldTimer > 0f) damage * 0.35f else damage
        callbacks.onHostHitEvent(targetIsHost, actualDmg, bx, by, bz, isExplosion, weapon)
        applyClientHitEvent(targetIsHost, actualDmg, bx, by, bz, isExplosion, weapon)
        if (victim.hp <= 0f) {
            callbacks.onHostDestroyedEvent(targetIsHost)
            applyDestroyedEvent(targetIsHost)
        }
    }

    private fun stepMines(dt: Float) {
        for (m in mines) {
            if (!m.active) continue
            m.life -= dt
            m.blinkPhase += dt * 7f
            if (m.life <= 0f) {
                detonateMine(m)
                continue
            }
            if (isMultiplayer && isHost) {
                val target = if (m.ownerIsPlayer) opponent else player
                if (target.alive && distXZ(m.x, m.z, target.x, target.z) < 4.5f) {
                    applyAuthoritativeDamage(!m.ownerIsPlayer, WeaponType.MINE.damage, m.x, 0.8f, m.z, true, WeaponType.MINE)
                    detonateMine(m)
                }
            } else if (mode == GameMode.PRACTICE) {
                for (t in targets) {
                    if (t.active && distXZ(m.x, m.z, t.x, t.z) < 5.0f) {
                        damageTarget(t, WeaponType.MINE.damage)
                        detonateMine(m)
                        break
                    }
                }
            }
        }
    }

    private fun detonateMine(m: DeployedMine) {
        m.active = false
        spawnExplosionParticles(m.x, 0.8f, m.z, 1.35f, true)
        callbacks.onAudioCue(AudioCue.EXPLOSION, 0.9f)
        camShake = (camShake + 0.55f).coerceAtMost(1.2f)
    }

    private fun stepPowerUps(dt: Float) {
        for (pu in powerUps) {
            if (!pu.active) {
                pu.respawnTimer -= dt
                if (pu.respawnTimer <= 0f) pu.active = true
                continue
            }
            if (player.alive && distXZ(player.x, player.z, pu.x, pu.z) < 3.4f) {
                if (!isMultiplayer || isHost) {
                    if (isMultiplayer) callbacks.onHostPowerUpEvent(pu.id, true)
                    applyPowerUpEvent(pu.id, true)
                }
            } else if (isMultiplayer && isHost && opponent.alive && distXZ(opponent.x, opponent.z, pu.x, pu.z) < 3.4f) {
                callbacks.onHostPowerUpEvent(pu.id, false)
                applyPowerUpEvent(pu.id, false)
            }
        }
    }

    private fun applyPowerUpToVehicle(v: VehicleBody, type: PowerUpType, isLocal: Boolean) {
        when (type) {
            PowerUpType.HEALTH_REPAIR -> v.hp = (v.hp + 350f).coerceAtMost(v.spec.maxHp)
            PowerUpType.SPEED_BOOST -> { v.speedBuffTimer = 8f; v.boost = 1f }
            PowerUpType.SHIELD -> v.shieldTimer = 8f
            PowerUpType.WEAPON_UPGRADE -> v.damageBuffTimer = 10f
            PowerUpType.RAPID_FIRE -> v.rapidFireTimer = 8f
        }
        if (isLocal) {
            showBanner(type.label)
            callbacks.onAudioCue(AudioCue.POWERUP, 0.9f)
            callbacks.onHaptic(1)
        }
        spawnSparkBurst(v.x, v.y + 1.2f, v.z, 0, 14)
        spawnFlash(v.x, v.y + 1.2f, v.z, type.rgb[0], type.rgb[1], type.rgb[2], 6f, 4f)
    }

    private fun stepTargets(dt: Float) {
        for (t in targets) {
            if (t.hitFlash > 0f) t.hitFlash = (t.hitFlash - dt * 6f).coerceAtLeast(0f)
            if (!t.active) {
                t.respawnTimer -= dt
                if (t.respawnTimer <= 0f) {
                    t.active = true; t.hp = t.maxHp
                }
            }
        }
    }

    private fun damageTarget(t: TargetDummy, dmg: Float) {
        if (!t.active) return
        t.hp -= dmg
        t.hitFlash = 1f
        hitMarkerAlpha = 1f
        spawnSparkBurst(t.x, 1.5f, t.z, 1, 14)
        callbacks.onAudioCue(AudioCue.HIT_METAL, 0.65f)
        if (t.hp <= 0f) {
            t.active = false
            t.respawnTimer = 6f
            targetsDestroyed++
            spawnExplosionParticles(t.x, 1.3f, t.z, 1.15f, true)
            callbacks.onAudioCue(AudioCue.EXPLOSION, 0.85f)
            showBanner("TARGET DESTROYED ($targetsDestroyed)")
            camShake = (camShake + 0.35f).coerceAtMost(0.9f)
        }
    }

    private fun spawnProjectile(
        id: Int, ownerIsPlayer: Boolean, weapon: WeaponType,
        x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, dmg: Float
    ) {
        val p = projectiles.firstOrNull { !it.active } ?: projectiles[0]
        p.active = true; p.id = id; p.ownerIsPlayer = ownerIsPlayer
        p.weapon = weapon; p.x = x; p.y = y; p.z = z
        p.vx = vx; p.vy = vy; p.vz = vz; p.damage = dmg
        p.life = if (weapon == WeaponType.ROCKET_LAUNCHER) 3.4f else 1.8f
        p.trailAccum = 0f
    }

    private fun spawnMine(id: Int, ownerIsPlayer: Boolean, x: Float, z: Float) {
        val m = mines.firstOrNull { !it.active } ?: mines[0]
        m.active = true; m.id = id; m.ownerIsPlayer = ownerIsPlayer
        m.x = x; m.z = z; m.life = 28f; m.blinkPhase = 0f
    }

    private fun spawnMuzzleFlash(x: Float, y: Float, z: Float, fx: Float, fz: Float, weapon: WeaponType) {
        val col = weapon.colorRgb
        spawnParticle(2, x, y, z, fx * 6f, 0f, fz * 6f, 1.35f, -3f, col[0], col[1], col[2], 1f, 0.08f, 0f)
        spawnFlash(x, y, z, col[0], col[1], col[2], 5.5f, 18f)
        // Hot sparks shooting from muzzle
        for (i in 0 until 5) {
            spawnParticle(
                1, x, y, z,
                fx * (12f + rng.nextFloat() * 14f) + (rng.nextFloat() - 0.5f) * 6f,
                (rng.nextFloat() - 0.3f) * 5f,
                fz * (12f + rng.nextFloat() * 14f) + (rng.nextFloat() - 0.5f) * 6f,
                0.35f, -0.4f, 1f, 0.85f, 0.35f, 1f, 0.16f + rng.nextFloat() * 0.1f, -12f
            )
        }
    }

    private fun spawnSparkBurst(x: Float, y: Float, z: Float, warm: Int, count: Int) {
        val n = (count * (quality.maxParticles / 560f)).toInt().coerceAtLeast(4)
        for (i in 0 until n) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val spd = 6f + rng.nextFloat() * 18f
            val r = if (warm == 1) 1f else 0.2f
            val g = if (warm == 1) (0.55f + rng.nextFloat() * 0.4f) else 0.9f
            val b = if (warm == 1) 0.15f else 1f
            spawnParticle(
                kind = 1, x = x, y = y, z = z,
                vx = cos(a) * spd, vy = 3f + rng.nextFloat() * 10f, vz = sin(a) * spd,
                size = 0.28f + rng.nextFloat() * 0.25f, growRate = -0.35f,
                r = r, g = g, b = b, a = 1f, life = 0.25f + rng.nextFloat() * 0.25f, gravity = -24f
            )
        }
    }

    private fun spawnExplosionParticles(x: Float, y: Float, z: Float, scale: Float, heavyPollution: Boolean) {
        val fireCount = (18 * scale).toInt().coerceAtLeast(8)
        for (i in 0 until fireCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val spd = rng.nextFloat() * 11f * scale
            spawnParticle(
                kind = 2, x = x, y = y, z = z,
                vx = cos(a) * spd, vy = 2f + rng.nextFloat() * 12f * scale, vz = sin(a) * spd,
                size = (1.6f + rng.nextFloat() * 1.4f) * scale, growRate = 4.2f * scale,
                r = 1f, g = 0.45f + rng.nextFloat() * 0.4f, b = 0.08f, a = 0.98f,
                life = 0.35f + rng.nextFloat() * 0.35f, gravity = -2f
            )
        }
        // Heavy dark billowing pollution cloud (black/charcoal smoke!)
        val smokeCount = if (heavyPollution) (22 * scale).toInt() else (10 * scale).toInt()
        for (i in 0 until smokeCount) {
            val a = rng.nextFloat() * 2f * PI.toFloat()
            val spd = rng.nextFloat() * 8f * scale
            val shade = 0.08f + rng.nextFloat() * 0.14f
            spawnParticle(
                kind = 0, x = x, y = y + 0.4f, z = z,
                vx = cos(a) * spd, vy = 3.5f + rng.nextFloat() * 7f * scale, vz = sin(a) * spd,
                size = (1.8f + rng.nextFloat() * 1.8f) * scale, growRate = 3.6f * scale,
                r = shade, g = shade, b = shade * 1.05f, a = 0.85f,
                life = 1.6f + rng.nextFloat() * 1.5f, gravity = 1.2f
            )
        }
        spawnSparkBurst(x, y, z, 1, (24 * scale).toInt())
        spawnFlash(x, y + 1.8f, z, 1f, 0.50f, 0.12f, 16f * scale, 2.8f)
    }

    private fun spawnDustBurst(x: Float, y: Float, z: Float, count: Int) {
        for (i in 0 until count) {
            val a = i * (2f * PI.toFloat() / count)
            spawnSmokePuff(x + cos(a) * 1.1f, y + 0.2f, z + sin(a) * 1.1f, 0.58f, 0.52f, 0.46f, 0.45f, 0.9f, 2.2f)
        }
    }

    private fun spawnSmokePuff(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, a: Float, size: Float, grow: Float) {
        spawnParticle(
            kind = 0, x = x, y = y, z = z,
            vx = (rng.nextFloat() - 0.5f) * 2.2f, vy = 1.4f + rng.nextFloat() * 2.4f, vz = (rng.nextFloat() - 0.5f) * 2.2f,
            size = size, growRate = grow, r = r, g = g, b = b, a = a,
            life = 0.85f + rng.nextFloat() * 0.7f, gravity = 0.8f
        )
    }

    private fun spawnParticle(
        kind: Int, x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        size: Float, growRate: Float,
        r: Float, g: Float, b: Float, a: Float,
        life: Float, gravity: Float
    ) {
        val cap = quality.maxParticles
        val p = particles[particleCursor % cap]
        particleCursor = (particleCursor + 1) % cap
        p.active = true; p.kind = kind
        p.x = x; p.y = y; p.z = z
        p.vx = vx; p.vy = vy; p.vz = vz
        p.size = size; p.growRate = growRate
        p.r = r; p.g = g; p.b = b; p.a = a
        p.life = life; p.maxLife = life
        p.angle = rng.nextFloat() * 2f * PI.toFloat()
        p.spin = (rng.nextFloat() - 0.5f) * 4f
        p.gravity = gravity
    }

    private fun addSkidSegment(x0: Float, z0: Float, x1: Float, z1: Float, y: Float, halfW: Float) {
        val cap = quality.maxSkidMarks
        val s = skids[skidCursor % cap]
        skidCursor = (skidCursor + 1) % cap
        s.active = true
        s.x0 = x0; s.z0 = z0; s.x1 = x1; s.z1 = z1
        s.y = y; s.halfW = halfW; s.alpha = 0.82f; s.age = 0f
    }

    private fun spawnFlash(x: Float, y: Float, z: Float, r: Float, g: Float, b: Float, intensity: Float, decay: Float) {
        val f = flashes[flashCursor % flashes.size]
        flashCursor = (flashCursor + 1) % flashes.size
        f.x = x; f.y = y; f.z = z; f.r = r; f.g = g; f.b = b
        f.intensity = intensity; f.decay = decay
    }

    private fun updateParticles(dt: Float) {
        for (p in particles) {
            if (!p.active) continue
            p.life -= dt
            if (p.life <= 0f) { p.active = false; continue }
            p.vy += p.gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.z += p.vz * dt
            if (p.y < 0.08f && p.gravity < 0f) {
                p.y = 0.08f; p.vy = -p.vy * 0.42f; p.vx *= 0.7f; p.vz *= 0.7f
            }
            p.size = (p.size + p.growRate * dt).coerceAtLeast(0.05f)
            p.angle += p.spin * dt
        }
    }

    private fun updateSkids(dt: Float) {
        for (s in skids) {
            if (!s.active) continue
            s.age += dt
            if (s.age > 35f) {
                s.alpha = (s.alpha - dt * 0.12f).coerceAtLeast(0f)
                if (s.alpha <= 0.01f) s.active = false
            }
        }
    }

    private fun updateFlashes(dt: Float) {
        for (f in flashes) {
            if (f.intensity > 0f) f.intensity = (f.intensity - f.decay * dt).coerceAtLeast(0f)
        }
    }

    private fun updateCamera(dt: Float) {
        val v = player
        val followYaw = v.yaw + camYawOffset
        val spd = v.speed()
        val distBase = (10.5f + spd * 0.06f) * camDistanceScale.coerceIn(0.75f, 1.4f)
        val heightBase = (4.2f + (if (v.isBoosting) 0.2f else 0f) + spd * 0.015f) * camDistanceScale.coerceIn(0.8f, 1.3f)

        val desiredX = v.x - sin(followYaw) * distBase
        val desiredZ = v.z - cos(followYaw) * distBase
        val desiredY = (v.y + heightBase).coerceAtLeast(1.8f)

        val smooth = (dt * 7.5f).coerceAtMost(1f)
        camX = MathUtil.lerp(camX, desiredX, smooth)
        camY = MathUtil.lerp(camY, desiredY, smooth)
        camZ = MathUtil.lerp(camZ, desiredZ, smooth)

        camLookX = MathUtil.lerp(camLookX, v.x + sin(followYaw) * 4.5f, (dt * 12f).coerceAtMost(1f))
        camLookY = MathUtil.lerp(camLookY, v.y + 1.5f, (dt * 12f).coerceAtMost(1f))
        camLookZ = MathUtil.lerp(camLookZ, v.z + cos(followYaw) * 4.5f, (dt * 12f).coerceAtMost(1f))

        if (camShake > 0f) {
            camShake = (camShake - dt * 2.4f).coerceAtLeast(0f)
        }
    }

    private fun clearPools() {
        projectiles.forEach { it.active = false }
        mines.forEach { it.active = false }
        particles.forEach { it.active = false }
        skids.forEach { it.active = false }
        flashes.forEach { it.intensity = 0f }
    }

    fun buildHudSnapshot(): HudSnapshot = synchronized(lock) {
        val blips = ArrayList<MinimapBlip>(16)
        blips.add(MinimapBlip(player.x / ArenaMap.HALF_SIZE, player.z / ArenaMap.HALF_SIZE, 0))
        if (isMultiplayer && opponent.alive) {
            blips.add(MinimapBlip(opponent.x / ArenaMap.HALF_SIZE, opponent.z / ArenaMap.HALF_SIZE, 1))
        }
        for (pu in powerUps) {
            if (pu.active) blips.add(MinimapBlip(pu.x / ArenaMap.HALF_SIZE, pu.z / ArenaMap.HALF_SIZE, 2))
        }
        for (m in mines) {
            if (m.active) blips.add(MinimapBlip(m.x / ArenaMap.HALF_SIZE, m.z / ArenaMap.HALF_SIZE, 3))
        }
        if (mode == GameMode.PRACTICE) {
            for (t in targets) {
                if (t.active) blips.add(MinimapBlip(t.x / ArenaMap.HALF_SIZE, t.z / ArenaMap.HALF_SIZE, 4))
            }
        }
        val relPct = if (player.reloadTimer > 0f) 1f - (player.reloadTimer / player.activeWeapon.reloadSec) else 0f
        HudSnapshot(
            mode = mode,
            playerHp = player.hp,
            playerMaxHp = player.spec.maxHp,
            opponentHp = opponent.hp,
            opponentMaxHp = opponent.spec.maxHp,
            speedKmh = (player.speed() * 3.6f).toInt(),
            boostPct = player.boost,
            isDrifting = player.isDrifting,
            isBoosting = player.isBoosting,
            isAirborne = player.isAirborne,
            activeWeapon = player.activeWeapon,
            ammo = player.ammo,
            maxAmmo = player.activeWeapon.maxAmmo,
            reloadPct = relPct,
            specialReadyPct = 1f - (player.specialTimer / player.spec.specialCooldown).coerceIn(0f, 1f),
            specialName = player.spec.specialName,
            shieldActive = player.shieldTimer > 0f,
            speedBuffActive = player.speedBuffTimer > 0f,
            damageBuffActive = player.damageBuffTimer > 0f,
            rapidFireActive = player.rapidFireTimer > 0f,
            hitMarkerAlpha = hitMarkerAlpha,
            damageFlashAlpha = damageFlashAlpha,
            damageAngleDeg = damageAngleDeg,
            bannerMessage = bannerMessage,
            kills = kills,
            deaths = deaths,
            targetsDestroyed = targetsDestroyed,
            fps = fpsSmooth.toInt(),
            winnerText = winnerText,
            isVictory = isVictory,
            playerYawDeg = player.yaw * MathUtil.RAD_TO_DEG,
            blips = blips,
            rayTracingActive = rayTracingEnabled && quality != GraphicsQuality.LOW
        )
    }

    private fun distXZ(ax: Float, az: Float, bx: Float, bz: Float): Float {
        val dx = ax - bx; val dz = az - bz
        return sqrt(dx * dx + dz * dz)
    }
}
