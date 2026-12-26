package com.example.game.engine

import com.example.game.model.PowerUpType
import kotlin.math.abs

enum class PropKind {
    CONTAINER,
    CONCRETE_WALL,
    WAREHOUSE,
    PILLAR,
    CRATE,
    BARRIER,
    FLOODLIGHT_TOWER,
    WRECK
}

data class ArenaProp(
    val x: Float,
    val y: Float,
    val z: Float,
    val w: Float, // width X
    val h: Float, // height Y
    val d: Float, // depth Z
    val yawRad: Float,
    val kind: PropKind,
    val tintR: Float = 1f,
    val tintG: Float = 1f,
    val tintB: Float = 1f
)

data class ArenaRamp(
    val x: Float,
    val z: Float,
    val w: Float,      // lateral width
    val length: Float, // along local +Z direction
    val height: Float,
    val yawRad: Float  // direction ascending toward local +Z
)

data class PowerUpSpawn(
    val id: Int,
    val x: Float,
    val z: Float,
    val type: PowerUpType,
    var active: Boolean = true,
    var respawnTimer: Float = 0f
)

data class TargetDummy(
    val id: Int,
    var x: Float,
    var z: Float,
    var hp: Float = 260f,
    val maxHp: Float = 260f,
    var active: Boolean = true,
    var respawnTimer: Float = 0f,
    var hitFlash: Float = 0f
)

object ArenaMap {
    const val HALF_SIZE = 96f // 192m x 192m open industrial combat zone

    val props: List<ArenaProp> = buildList {
        // Outer industrial perimeter walls
        add(ArenaProp(0f, 3.5f, -HALF_SIZE, HALF_SIZE * 2f + 4f, 7f, 4f, 0f, PropKind.CONCRETE_WALL, 0.72f, 0.72f, 0.75f))
        add(ArenaProp(0f, 3.5f, HALF_SIZE, HALF_SIZE * 2f + 4f, 7f, 4f, 0f, PropKind.CONCRETE_WALL, 0.72f, 0.72f, 0.75f))
        add(ArenaProp(-HALF_SIZE, 3.5f, 0f, 4f, 7f, HALF_SIZE * 2f, 0f, PropKind.CONCRETE_WALL, 0.72f, 0.72f, 0.75f))
        add(ArenaProp(HALF_SIZE, 3.5f, 0f, 4f, 7f, HALF_SIZE * 2f, 0f, PropKind.CONCRETE_WALL, 0.72f, 0.72f, 0.75f))

        // Large abandoned warehouse complex (NW quadrant)
        add(ArenaProp(-56f, 9f, -54f, 34f, 18f, 22f, 0f, PropKind.WAREHOUSE, 0.65f, 0.67f, 0.72f))
        // Industrial support pillars creating combat corridors
        add(ArenaProp(-30f, 6f, -34f, 4.2f, 12f, 4.2f, 0f, PropKind.PILLAR, 0.75f, 0.74f, 0.72f))
        add(ArenaProp(30f, 6f, -34f, 4.2f, 12f, 4.2f, 0f, PropKind.PILLAR, 0.75f, 0.74f, 0.72f))
        add(ArenaProp(-30f, 6f, 34f, 4.2f, 12f, 4.2f, 0f, PropKind.PILLAR, 0.75f, 0.74f, 0.72f))
        add(ArenaProp(30f, 6f, 34f, 4.2f, 12f, 4.2f, 0f, PropKind.PILLAR, 0.75f, 0.74f, 0.72f))

        // Shipping container yard (SE & NE & SW)
        add(ArenaProp(48f, 2.2f, 42f, 16f, 4.4f, 5.2f, 0f, PropKind.CONTAINER, 0.72f, 0.30f, 0.22f))
        add(ArenaProp(48f, 6.6f, 42f, 16f, 4.4f, 5.2f, 0f, PropKind.CONTAINER, 0.28f, 0.48f, 0.68f))
        add(ArenaProp(64f, 2.2f, 22f, 5.2f, 4.4f, 16f, 0f, PropKind.CONTAINER, 0.78f, 0.52f, 0.16f))
        add(ArenaProp(42f, 2.2f, -48f, 16f, 4.4f, 5.2f, 0f, PropKind.CONTAINER, 0.26f, 0.44f, 0.58f))
        add(ArenaProp(60f, 2.2f, -58f, 16f, 4.4f, 5.2f, 0f, PropKind.CONTAINER, 0.68f, 0.26f, 0.20f))
        add(ArenaProp(-58f, 2.2f, 46f, 5.2f, 4.4f, 16f, 0f, PropKind.CONTAINER, 0.76f, 0.50f, 0.14f))
        add(ArenaProp(-40f, 2.2f, 60f, 16f, 4.4f, 5.2f, 0f, PropKind.CONTAINER, 0.24f, 0.42f, 0.48f))
        add(ArenaProp(0f, 2.2f, -66f, 18f, 4.4f, 5.2f, 0f, PropKind.CONTAINER, 0.68f, 0.32f, 0.22f))
        add(ArenaProp(0f, 2.2f, 66f, 18f, 4.4f, 5.2f, 0f, PropKind.CONTAINER, 0.28f, 0.46f, 0.60f))

        // Concrete tactical jersey barriers around center crossroads
        add(ArenaProp(-18f, 0.9f, -18f, 6.5f, 1.8f, 1.6f, 0f, PropKind.BARRIER))
        add(ArenaProp(18f, 0.9f, -18f, 6.5f, 1.8f, 1.6f, 0f, PropKind.BARRIER))
        add(ArenaProp(-18f, 0.9f, 18f, 6.5f, 1.8f, 1.6f, 0f, PropKind.BARRIER))
        add(ArenaProp(18f, 0.9f, 18f, 6.5f, 1.8f, 1.6f, 0f, PropKind.BARRIER))

        // Military supply crates
        add(ArenaProp(-24f, 1.4f, -8f, 2.8f, 2.8f, 2.8f, 0f, PropKind.CRATE))
        add(ArenaProp(-24f, 1.4f, -11.5f, 2.8f, 2.8f, 2.8f, 0f, PropKind.CRATE))
        add(ArenaProp(26f, 1.4f, 8f, 2.8f, 2.8f, 2.8f, 0f, PropKind.CRATE))
        add(ArenaProp(26f, 4.2f, 8f, 2.6f, 2.6f, 2.6f, 0f, PropKind.CRATE))
        add(ArenaProp(72f, 1.4f, -18f, 3.2f, 3.2f, 3.2f, 0f, PropKind.CRATE))
        add(ArenaProp(-72f, 1.4f, 16f, 3.2f, 3.2f, 3.2f, 0f, PropKind.CRATE))

        // Derelict broken vehicle wrecks for industrial storytelling
        add(ArenaProp(-72f, 0.95f, -16f, 2.6f, 1.9f, 5.2f, 0.4f, PropKind.WRECK, 0.34f, 0.25f, 0.20f))
        add(ArenaProp(70f, 0.95f, 58f, 2.6f, 1.9f, 5.2f, -0.5f, PropKind.WRECK, 0.24f, 0.26f, 0.28f))

        // Stadium floodlight towers around arena corners
        add(ArenaProp(-84f, 13f, -84f, 1.8f, 26f, 1.8f, 0f, PropKind.FLOODLIGHT_TOWER))
        add(ArenaProp(84f, 13f, -84f, 1.8f, 26f, 1.8f, 0f, PropKind.FLOODLIGHT_TOWER))
        add(ArenaProp(-84f, 13f, 84f, 1.8f, 26f, 1.8f, 0f, PropKind.FLOODLIGHT_TOWER))
        add(ArenaProp(84f, 13f, 84f, 1.8f, 26f, 1.8f, 0f, PropKind.FLOODLIGHT_TOWER))
    }

    // Launch ramps angled toward central & side combat zones for airtime shots
    val ramps: List<ArenaRamp> = listOf(
        ArenaRamp(0f, -26f, 8.5f, 12f, 3.2f, 0f),
        ArenaRamp(0f, 26f, 8.5f, 12f, 3.2f, Math.PI.toFloat()),
        ArenaRamp(38f, 0f, 8.0f, 11.5f, 2.8f, -Math.PI.toFloat() / 2f),
        ArenaRamp(-38f, 0f, 8.0f, 11.5f, 2.8f, Math.PI.toFloat() / 2f)
    )

    fun createInitialPowerUps(): MutableList<PowerUpSpawn> = mutableListOf(
        PowerUpSpawn(0, 0f, 0f, PowerUpType.HEALTH_REPAIR),
        PowerUpSpawn(1, 32f, -22f, PowerUpType.SPEED_BOOST),
        PowerUpSpawn(2, -32f, 22f, PowerUpType.SHIELD),
        PowerUpSpawn(3, 52f, 16f, PowerUpType.WEAPON_UPGRADE),
        PowerUpSpawn(4, -52f, -18f, PowerUpType.RAPID_FIRE),
        PowerUpSpawn(5, 0f, -48f, PowerUpType.HEALTH_REPAIR),
        PowerUpSpawn(6, 0f, 48f, PowerUpType.WEAPON_UPGRADE),
        PowerUpSpawn(7, 22f, 52f, PowerUpType.SPEED_BOOST)
    )

    // Destructible armor targets ONLY in Practice Mode (never disguised as real players!)
    fun createTrainingTargets(): MutableList<TargetDummy> = mutableListOf(
        TargetDummy(0, 0f, -42f),
        TargetDummy(1, 28f, -12f),
        TargetDummy(2, -28f, 14f),
        TargetDummy(3, 46f, 28f),
        TargetDummy(4, -44f, -28f)
    )

    fun getGroundHeight(x: Float, z: Float): Float {
        var h = 0f
        for (ramp in ramps) {
            val dx = x - ramp.x
            val dz = z - ramp.z
            val c = kotlin.math.cos(-ramp.yawRad.toDouble()).toFloat()
            val s = kotlin.math.sin(-ramp.yawRad.toDouble()).toFloat()
            val lx = dx * c - dz * s
            val lz = dx * s + dz * c
            if (abs(lx) <= ramp.w * 0.5f && abs(lz) <= ramp.length * 0.5f) {
                val t = (lz + ramp.length * 0.5f) / ramp.length
                val rh = t.coerceIn(0f, 1f) * ramp.height
                if (rh > h) h = rh
            }
        }
        return h
    }

    fun isPointInsideSolidProp(x: Float, y: Float, z: Float, radius: Float = 0.2f): Boolean {
        if (abs(x) > HALF_SIZE - 2.2f || abs(z) > HALF_SIZE - 2.2f) return true
        for (p in props) {
            if (p.kind == PropKind.FLOODLIGHT_TOWER) continue
            if (y > p.y + p.h * 0.5f) continue
            val hx = p.w * 0.5f + radius
            val hz = p.d * 0.5f + radius
            if (abs(x - p.x) < hx && abs(z - p.z) < hz) {
                return true
            }
        }
        return false
    }
}
