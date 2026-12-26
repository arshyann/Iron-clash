package com.example.game.engine

import android.opengl.GLES30
import com.example.game.model.VehicleArchetype
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class GpuMesh(vertices: FloatArray, indices: IntArray) {
    val vao: Int
    val indexCount: Int = indices.size
    private val vbo: Int
    private val ebo: Int

    init {
        val vaoArr = IntArray(1)
        val bufArr = IntArray(2)
        GLES30.glGenVertexArrays(1, vaoArr, 0)
        GLES30.glGenBuffers(2, bufArr, 0)
        vao = vaoArr[0]
        vbo = bufArr[0]
        ebo = bufArr[1]

        val vb: FloatBuffer = ByteBuffer.allocateDirect(vertices.size * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(vertices); position(0)
            }
        val ib: IntBuffer = ByteBuffer.allocateDirect(indices.size * 4)
            .order(ByteOrder.nativeOrder()).asIntBuffer().apply {
                put(indices); position(0)
            }

        GLES30.glBindVertexArray(vao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, vertices.size * 4, vb, GLES30.GL_STATIC_DRAW)

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, ebo)
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, indices.size * 4, ib, GLES30.GL_STATIC_DRAW)

        val stride = 8 * 4 // pos(3) + normal(3) + uv(2)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)
        GLES30.glBindVertexArray(0)
    }

    fun draw() {
        GLES30.glBindVertexArray(vao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, indexCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
    }

    fun dispose() {
        GLES30.glDeleteVertexArrays(1, intArrayOf(vao), 0)
        GLES30.glDeleteBuffers(2, intArrayOf(vbo, ebo), 0)
    }
}

class MeshDataBuilder {
    private val verts = ArrayList<Float>(1024)
    private val idx = ArrayList<Int>(512)

    private fun addVertex(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, v: Float): Int {
        val i = verts.size / 8
        verts.add(x); verts.add(y); verts.add(z)
        verts.add(nx); verts.add(ny); verts.add(nz)
        verts.add(u); verts.add(v)
        return i
    }

    private fun addQuad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        uMax: Float = 1f, vMax: Float = 1f
    ) {
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val bx = x2 - x0; val by = y2 - y0; val bz = z2 - z0
        var nx = ay * bz - az * by
        var ny = az * bx - ax * bz
        var nz = ax * by - ay * bx
        val len = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
        nx /= len; ny /= len; nz /= len

        val base = addVertex(x0, y0, z0, nx, ny, nz, 0f, vMax)
        addVertex(x1, y1, z1, nx, ny, nz, uMax, vMax)
        addVertex(x2, y2, z2, nx, ny, nz, uMax, 0f)
        addVertex(x3, y3, z3, nx, ny, nz, 0f, 0f)
        idx.add(base); idx.add(base + 1); idx.add(base + 2)
        idx.add(base); idx.add(base + 2); idx.add(base + 3)
    }

    /** Adds a box with optional bevel/taper on top edge for sculpted automotive shapes */
    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        topScaleX: Float = 1f, topScaleZ: Float = 1f,
        topShiftZ: Float = 0f,
        uTile: Float = 1f, vTile: Float = 1f
    ) {
        val bx = sx * 0.5f; val bz = sz * 0.5f
        val tx = bx * topScaleX; val tz = bz * topScaleZ
        val y0 = cy - sy * 0.5f; val y1 = cy + sy * 0.5f

        // Bottom 4 corners
        val bfl = floatArrayOf(cx - bx, y0, cz + bz)
        val bfr = floatArrayOf(cx + bx, y0, cz + bz)
        val brr = floatArrayOf(cx + bx, y0, cz - bz)
        val brl = floatArrayOf(cx - bx, y0, cz - bz)
        // Top 4 corners
        val tfl = floatArrayOf(cx - tx, y1, cz + tz + topShiftZ)
        val tfr = floatArrayOf(cx + tx, y1, cz + tz + topShiftZ)
        val trr = floatArrayOf(cx + tx, y1, cz - tz + topShiftZ)
        val trl = floatArrayOf(cx - tx, y1, cz - tz + topShiftZ)

        // Front (+Z)
        addQuad(bfl[0], bfl[1], bfl[2], bfr[0], bfr[1], bfr[2], tfr[0], tfr[1], tfr[2], tfl[0], tfl[1], tfl[2], uTile, vTile)
        // Back (-Z)
        addQuad(brr[0], brr[1], brr[2], brl[0], brl[1], brl[2], trl[0], trl[1], trl[2], trr[0], trr[1], trr[2], uTile, vTile)
        // Right (+X)
        addQuad(bfr[0], bfr[1], bfr[2], brr[0], brr[1], brr[2], trr[0], trr[1], trr[2], tfr[0], tfr[1], tfr[2], uTile, vTile)
        // Left (-X)
        addQuad(brl[0], brl[1], brl[2], bfl[0], bfl[1], bfl[2], tfl[0], tfl[1], tfl[2], trl[0], trl[1], trl[2], uTile, vTile)
        // Top (+Y)
        addQuad(tfl[0], tfl[1], tfl[2], tfr[0], tfr[1], tfr[2], trr[0], trr[1], trr[2], trl[0], trl[1], trl[2], uTile, vTile)
        // Bottom (-Y)
        addQuad(brl[0], brl[1], brl[2], brr[0], brr[1], brr[2], bfr[0], bfr[1], bfr[2], bfl[0], bfl[1], bfl[2], uTile, vTile)
    }

    /** Cylinder oriented along X axis (for wheels & barrels) */
    fun addCylinderX(cx: Float, cy: Float, cz: Float, radius: Float, width: Float, segments: Int = 20) {
        val hx = width * 0.5f
        val start = verts.size / 8
        for (i in 0..segments) {
            val a = (i.toFloat() / segments) * (Math.PI * 2.0).toFloat()
            val ny = cos(a)
            val nz = sin(a)
            val u = i.toFloat() / segments
            addVertex(cx - hx, cy + ny * radius, cz + nz * radius, 0f, ny, nz, u, 0f)
            addVertex(cx + hx, cy + ny * radius, cz + nz * radius, 0f, ny, nz, u, 1f)
        }
        for (i in 0 until segments) {
            val i0 = start + i * 2
            idx.add(i0); idx.add(i0 + 2); idx.add(i0 + 1)
            idx.add(i0 + 1); idx.add(i0 + 2); idx.add(i0 + 3)
        }
        // Caps
        val capL = addVertex(cx - hx, cy, cz, -1f, 0f, 0f, 0.5f, 0.5f)
        val capR = addVertex(cx + hx, cy, cz, 1f, 0f, 0f, 0.5f, 0.5f)
        for (i in 0 until segments) {
            val a0 = (i.toFloat() / segments) * (Math.PI * 2.0).toFloat()
            val a1 = ((i + 1).toFloat() / segments) * (Math.PI * 2.0).toFloat()
            val l0 = addVertex(cx - hx, cy + cos(a0) * radius, cz + sin(a0) * radius, -1f, 0f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f)
            val l1 = addVertex(cx - hx, cy + cos(a1) * radius, cz + sin(a1) * radius, -1f, 0f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f)
            idx.add(capL); idx.add(l1); idx.add(l0)

            val r0 = addVertex(cx + hx, cy + cos(a0) * radius, cz + sin(a0) * radius, 1f, 0f, 0f, 0.5f + cos(a0) * 0.5f, 0.5f + sin(a0) * 0.5f)
            val r1 = addVertex(cx + hx, cy + cos(a1) * radius, cz + sin(a1) * radius, 1f, 0f, 0f, 0.5f + cos(a1) * 0.5f, 0.5f + sin(a1) * 0.5f)
            idx.add(capR); idx.add(r0); idx.add(r1)
        }
    }

    /** Cylinder oriented along Z axis (for gun barrels & exhausts) */
    fun addCylinderZ(cx: Float, cy: Float, cz: Float, radius: Float, length: Float, segments: Int = 12) {
        val hz = length * 0.5f
        val start = verts.size / 8
        for (i in 0..segments) {
            val a = (i.toFloat() / segments) * (Math.PI * 2.0).toFloat()
            val nx = cos(a)
            val ny = sin(a)
            val u = i.toFloat() / segments
            addVertex(cx + nx * radius, cy + ny * radius, cz - hz, nx, ny, 0f, u, 0f)
            addVertex(cx + nx * radius, cy + ny * radius, cz + hz, nx, ny, 0f, u, 1f)
        }
        for (i in 0 until segments) {
            val i0 = start + i * 2
            idx.add(i0); idx.add(i0 + 1); idx.add(i0 + 2)
            idx.add(i0 + 1); idx.add(i0 + 3); idx.add(i0 + 2)
        }
    }

    fun addRamp(w: Float, l: Float, h: Float) {
        val hw = w * 0.5f
        val hl = l * 0.5f
        // Sloped top ascending toward +Z
        addQuad(-hw, 0f, -hl, hw, 0f, -hl, hw, h, hl, -hw, h, hl, 1f, 1.5f)
        // Vertical back face at +Z
        addQuad(-hw, 0f, hl, hw, 0f, hl, hw, h, hl, -hw, h, hl, 1f, 0.5f)
        // Sides (triangles as degenerate quads)
        addQuad(-hw, 0f, -hl, -hw, h, hl, -hw, 0f, hl, -hw, 0f, hl)
        addQuad(hw, 0f, -hl, hw, 0f, hl, hw, h, hl, hw, h, hl)
        // Bottom
        addQuad(-hw, 0f, -hl, -hw, 0f, hl, hw, 0f, hl, hw, 0f, -hl)
    }

    fun addSphere(radius: Float, stacks: Int = 10, slices: Int = 16) {
        for (i in 0..stacks) {
            val v = i.toFloat() / stacks
            val phi = v * Math.PI.toFloat()
            val y = cos(phi) * radius
            val r = sin(phi) * radius
            for (j in 0..slices) {
                val u = j.toFloat() / slices
                val theta = u * Math.PI.toFloat() * 2f
                val x = cos(theta) * r
                val z = sin(theta) * r
                addVertex(x, y, z, x / radius, y / radius, z / radius, u, v)
            }
        }
        val stride = slices + 1
        for (i in 0 until stacks) {
            for (j in 0 until slices) {
                val a = i * stride + j
                val b = a + stride
                idx.add(a); idx.add(b); idx.add(a + 1)
                idx.add(b); idx.add(b + 1); idx.add(a + 1)
            }
        }
    }

    fun build(): GpuMesh = GpuMesh(verts.toFloatArray(), idx.toIntArray())
}

class VehicleMeshSet(
    val chassis: GpuMesh,
    val glass: GpuMesh,
    val trim: GpuMesh,      // bumpers, spoiler, roll cage, exhaust, vents
    val turret: GpuMesh,    // rotating weapon turret centered at turret mount
    val headlights: GpuMesh,
    val taillights: GpuMesh,
    val turretMountY: Float,
    val turretMountZ: Float
) {
    fun dispose() {
        chassis.dispose(); glass.dispose(); trim.dispose()
        turret.dispose(); headlights.dispose(); taillights.dispose()
    }
}

class MeshLibrary {
    val unitBox: GpuMesh = MeshDataBuilder().apply { addBox(0f, 0f, 0f, 1f, 1f, 1f) }.build()
    val floorQuad: GpuMesh = MeshDataBuilder().apply {
        addBox(0f, -0.25f, 0f, 220f, 0.5f, 220f, uTile = 26f, vTile = 26f)
    }.build()
    val skyCube: GpuMesh = MeshDataBuilder().apply { addSphere(1f, 14, 24) }.build()
    val rampMesh: GpuMesh = MeshDataBuilder().apply { addRamp(1f, 1f, 1f) }.build()
    val sphereMesh: GpuMesh = MeshDataBuilder().apply { addSphere(1f, 10, 16) }.build()
    val tireMesh: GpuMesh = MeshDataBuilder().apply { addCylinderX(0f, 0f, 0f, 1f, 1f, 22) }.build()
    val rimMesh: GpuMesh = MeshDataBuilder().apply {
        // Recessed metallic 5-spoke rim silhouette
        addCylinderX(0f, 0f, 0f, 0.62f, 1.06f, 16)
        for (i in 0 until 5) {
            val a = i * (Math.PI * 2.0 / 5.0).toFloat()
            val cy = cos(a) * 0.34f
            val cz = sin(a) * 0.34f
            addBox(0f, cy, cz, 1.12f, 0.14f, 0.14f)
        }
    }.build()

    val vehicles: Map<VehicleArchetype, VehicleMeshSet> = mapOf(
        VehicleArchetype.MUSCLE to buildMuscleCar(),
        VehicleArchetype.SPORTS to buildSportsCar(),
        VehicleArchetype.TANK to buildHeavyTank(),
        VehicleArchetype.SUV to buildOffroadSuv(),
        VehicleArchetype.SUPERCAR to buildSupercar()
    )

    private fun buildMuscleCar(): VehicleMeshSet {
        val chassis = MeshDataBuilder().apply {
            // Lower sculpted body & flared muscle fenders
            addBox(0f, 0.56f, 0f, 2.08f, 0.52f, 4.82f, topScaleX = 0.94f, topScaleZ = 0.96f)
            // Long aggressive hood
            addBox(0f, 0.84f, 1.24f, 1.94f, 0.18f, 2.18f, topScaleX = 0.92f, topScaleZ = 0.94f)
            // Raised blower / twin air intake scoop
            addBox(0f, 0.98f, 1.12f, 0.72f, 0.16f, 1.02f, topScaleX = 0.85f, topScaleZ = 0.88f)
            // Fastback cabin roof
            addBox(0f, 1.14f, -0.34f, 1.66f, 0.56f, 2.05f, topScaleX = 0.82f, topScaleZ = 0.66f, topShiftZ = -0.10f)
            // Flared wheel arches
            addBox(-1.02f, 0.60f, 1.48f, 0.22f, 0.34f, 1.08f, topScaleX = 0.7f)
            addBox(1.02f, 0.60f, 1.48f, 0.22f, 0.34f, 1.08f, topScaleX = 0.7f)
            addBox(-1.02f, 0.62f, -1.52f, 0.24f, 0.36f, 1.12f, topScaleX = 0.7f)
            addBox(1.02f, 0.62f, -1.52f, 0.24f, 0.36f, 1.12f, topScaleX = 0.7f)
        }.build()
        val glass = MeshDataBuilder().apply {
            // Sloped windshield + side windows + fastback rear glass
            addBox(0f, 1.12f, -0.32f, 1.69f, 0.44f, 1.98f, topScaleX = 0.80f, topScaleZ = 0.64f, topShiftZ = -0.10f)
        }.build()
        val trim = MeshDataBuilder().apply {
            // Front armored bull-bar & grille
            addBox(0f, 0.44f, 2.48f, 2.04f, 0.34f, 0.26f)
            addBox(0f, 0.72f, 2.44f, 1.38f, 0.26f, 0.14f)
            // Rear ducktail spoiler & diffuser
            addBox(0f, 0.94f, -2.32f, 1.94f, 0.24f, 0.22f, topScaleZ = 0.5f, topShiftZ = -0.1f)
            addBox(0f, 0.38f, -2.42f, 2.02f, 0.24f, 0.24f)
            // Side exhaust pipes
            addCylinderZ(-1.04f, 0.32f, -0.35f, 0.08f, 1.85f)
            addCylinderZ(1.04f, 0.32f, -0.35f, 0.08f, 1.85f)
            // Twin rear exhaust tips
            addCylinderZ(-0.56f, 0.36f, -2.52f, 0.09f, 0.28f)
            addCylinderZ(0.56f, 0.36f, -2.52f, 0.09f, 0.28f)
        }.build()
        val turret = MeshDataBuilder().apply {
            addBox(0f, 0.12f, 0f, 0.72f, 0.22f, 0.82f, topScaleX = 0.8f, topScaleZ = 0.8f)
            addBox(0f, 0.28f, -0.06f, 0.46f, 0.26f, 0.62f)
            // Twin rotary minigun barrels
            addCylinderZ(-0.18f, 0.26f, 0.78f, 0.065f, 1.45f)
            addCylinderZ(0.18f, 0.26f, 0.78f, 0.065f, 1.45f)
            addCylinderZ(-0.18f, 0.26f, 1.44f, 0.085f, 0.12f)
            addCylinderZ(0.18f, 0.26f, 1.44f, 0.085f, 0.12f)
        }.build()
        val headlights = MeshDataBuilder().apply {
            addBox(-0.72f, 0.62f, 2.43f, 0.38f, 0.14f, 0.08f)
            addBox(0.72f, 0.62f, 2.43f, 0.38f, 0.14f, 0.08f)
        }.build()
        val taillights = MeshDataBuilder().apply {
            addBox(-0.68f, 0.68f, -2.42f, 0.46f, 0.14f, 0.08f)
            addBox(0.68f, 0.68f, -2.42f, 0.46f, 0.14f, 0.08f)
        }.build()
        return VehicleMeshSet(chassis, glass, trim, turret, headlights, taillights, 1.42f, -0.36f)
    }

    private fun buildSportsCar(): VehicleMeshSet {
        val chassis = MeshDataBuilder().apply {
            addBox(0f, 0.48f, 0f, 2.02f, 0.40f, 4.65f, topScaleX = 0.94f, topScaleZ = 0.95f)
            // Wedge nose hood
            addBox(0f, 0.62f, 1.25f, 1.88f, 0.24f, 1.95f, topScaleX = 0.86f, topScaleZ = 0.78f, topShiftZ = -0.25f)
            // Swept low cockpit
            addBox(0f, 0.96f, -0.18f, 1.56f, 0.44f, 1.90f, topScaleX = 0.76f, topScaleZ = 0.58f, topShiftZ = -0.05f)
            // Muscular rear haunches
            addBox(-0.92f, 0.66f, -1.25f, 0.42f, 0.28f, 1.68f, topScaleX = 0.78f)
            addBox(0.92f, 0.66f, -1.25f, 0.42f, 0.28f, 1.68f, topScaleX = 0.78f)
        }.build()
        val glass = MeshDataBuilder().apply {
            addBox(0f, 0.94f, -0.16f, 1.59f, 0.34f, 1.84f, topScaleX = 0.74f, topScaleZ = 0.56f, topShiftZ = -0.05f)
        }.build()
        val trim = MeshDataBuilder().apply {
            // Front carbon splitter
            addBox(0f, 0.26f, 2.38f, 2.08f, 0.09f, 0.36f)
            // Tall GT wing + struts
            addBox(0f, 1.12f, -2.14f, 2.08f, 0.07f, 0.42f)
            addBox(-0.62f, 0.88f, -2.08f, 0.08f, 0.48f, 0.26f)
            addBox(0.62f, 0.88f, -2.08f, 0.08f, 0.48f, 0.26f)
            // Rear diffuser + center quad exhaust
            addBox(0f, 0.30f, -2.30f, 1.96f, 0.22f, 0.26f)
            addCylinderZ(-0.22f, 0.34f, -2.42f, 0.07f, 0.24f)
            addCylinderZ(0.22f, 0.34f, -2.42f, 0.07f, 0.24f)
        }.build()
        val turret = MeshDataBuilder().apply {
            addBox(0f, 0.14f, 0f, 0.62f, 0.24f, 0.86f, topScaleX = 0.8f)
            // Twin sleek railgun prongs
            addBox(-0.16f, 0.20f, 0.76f, 0.09f, 0.11f, 1.38f)
            addBox(0.16f, 0.20f, 0.76f, 0.09f, 0.11f, 1.38f)
        }.build()
        val headlights = MeshDataBuilder().apply {
            addBox(-0.68f, 0.54f, 2.28f, 0.44f, 0.09f, 0.12f)
            addBox(0.68f, 0.54f, 2.28f, 0.44f, 0.09f, 0.12f)
        }.build()
        val taillights = MeshDataBuilder().apply {
            addBox(0f, 0.62f, -2.32f, 1.78f, 0.08f, 0.08f)
        }.build()
        return VehicleMeshSet(chassis, glass, trim, turret, headlights, taillights, 1.18f, -0.22f)
    }

    private fun buildHeavyTank(): VehicleMeshSet {
        val chassis = MeshDataBuilder().apply {
            // Sloped heavy armored main hull
            addBox(0f, 0.76f, 0f, 2.48f, 0.72f, 5.25f, topScaleX = 0.88f, topScaleZ = 0.90f)
            // Armored side track-skirt pods
            addBox(-1.26f, 0.62f, 0f, 0.34f, 0.56f, 5.0f, topScaleX = 0.82f)
            addBox(1.26f, 0.62f, 0f, 0.34f, 0.56f, 5.0f, topScaleX = 0.82f)
            // Glacis front reactive armor plate
            addBox(0f, 0.98f, 1.65f, 2.12f, 0.34f, 1.48f, topScaleX = 0.92f, topScaleZ = 0.68f, topShiftZ = -0.2f)
            // Armored driver cupola
            addBox(0f, 1.24f, 0.45f, 1.80f, 0.32f, 1.55f, topScaleX = 0.88f, topScaleZ = 0.82f)
        }.build()
        val glass = MeshDataBuilder().apply {
            // Narrow ballistic slit visor
            addBox(0f, 1.26f, 1.22f, 1.32f, 0.14f, 0.18f)
        }.build()
        val trim = MeshDataBuilder().apply {
            // Heavy dozer plow bumper
            addBox(0f, 0.50f, 2.74f, 2.66f, 0.46f, 0.30f)
            // Rear fuel drums
            addCylinderX(-0.62f, 1.02f, -2.56f, 0.24f, 0.78f, 14)
            addCylinderX(0.62f, 1.02f, -2.56f, 0.24f, 0.78f, 14)
            // Rear exhaust vents
            addBox(-0.62f, 0.68f, -2.68f, 0.58f, 0.30f, 0.14f)
            addBox(0.62f, 0.68f, -2.68f, 0.58f, 0.30f, 0.14f)
        }.build()
        val turret = MeshDataBuilder().apply {
            // Large armored tank turret + thick cannon barrel
            addBox(0f, 0.34f, -0.10f, 1.72f, 0.58f, 2.05f, topScaleX = 0.82f, topScaleZ = 0.78f)
            addBox(0f, 0.68f, -0.22f, 0.68f, 0.20f, 0.68f)
            addCylinderZ(0f, 0.36f, 1.72f, 0.145f, 2.65f, 16)
            // Muzzle brake
            addBox(0f, 0.36f, 2.98f, 0.38f, 0.34f, 0.34f)
        }.build()
        val headlights = MeshDataBuilder().apply {
            addBox(-0.88f, 0.88f, 2.60f, 0.32f, 0.16f, 0.10f)
            addBox(0.88f, 0.88f, 2.60f, 0.32f, 0.16f, 0.10f)
        }.build()
        val taillights = MeshDataBuilder().apply {
            addBox(-0.98f, 0.74f, -2.62f, 0.36f, 0.14f, 0.08f)
            addBox(0.98f, 0.74f, -2.62f, 0.36f, 0.14f, 0.08f)
        }.build()
        return VehicleMeshSet(chassis, glass, trim, turret, headlights, taillights, 1.38f, -0.15f)
    }

    private fun buildOffroadSuv(): VehicleMeshSet {
        val chassis = MeshDataBuilder().apply {
            // High-clearance armored SUV lower body
            addBox(0f, 0.80f, 0f, 2.22f, 0.64f, 4.98f, topScaleX = 0.96f, topScaleZ = 0.96f)
            // Tall boxy cabin
            addBox(0f, 1.44f, -0.40f, 2.02f, 0.72f, 2.96f, topScaleX = 0.90f, topScaleZ = 0.86f, topShiftZ = -0.08f)
            // Chunky wide fender flares
            addBox(-1.14f, 0.78f, 1.56f, 0.28f, 0.42f, 1.18f, topScaleX = 0.72f)
            addBox(1.14f, 0.78f, 1.56f, 0.28f, 0.42f, 1.18f, topScaleX = 0.72f)
            addBox(-1.14f, 0.78f, -1.58f, 0.28f, 0.42f, 1.18f, topScaleX = 0.72f)
            addBox(1.14f, 0.78f, -1.58f, 0.28f, 0.42f, 1.18f, topScaleX = 0.72f)
        }.build()
        val glass = MeshDataBuilder().apply {
            addBox(0f, 1.44f, -0.40f, 2.05f, 0.50f, 2.86f, topScaleX = 0.89f, topScaleZ = 0.85f, topShiftZ = -0.08f)
        }.build()
        val trim = MeshDataBuilder().apply {
            // Front steel winch bumper & grill guard
            addBox(0f, 0.62f, 2.58f, 2.24f, 0.34f, 0.32f)
            addBox(0f, 1.02f, 2.52f, 1.52f, 0.42f, 0.14f)
            // Roof cargo rack & rear spare wheel carrier
            addBox(0f, 1.84f, -0.52f, 1.68f, 0.08f, 2.15f)
            addCylinderZ(0f, 1.08f, -2.58f, 0.48f, 0.32f, 16)
            // Side running boards
            addBox(-1.12f, 0.44f, 0f, 0.24f, 0.09f, 2.2f)
            addBox(1.12f, 0.44f, 0f, 0.24f, 0.09f, 2.2f)
        }.build()
        val turret = MeshDataBuilder().apply {
            // Quad-pod rocket launcher rack
            addBox(0f, 0.16f, 0f, 0.92f, 0.24f, 0.78f)
            addBox(-0.34f, 0.40f, 0.12f, 0.44f, 0.38f, 1.08f)
            addBox(0.34f, 0.40f, 0.12f, 0.44f, 0.38f, 1.08f)
        }.build()
        val headlights = MeshDataBuilder().apply {
            addBox(-0.78f, 0.86f, 2.50f, 0.34f, 0.16f, 0.10f)
            addBox(0.78f, 0.86f, 2.50f, 0.34f, 0.16f, 0.10f)
            // Roof light bar
            addBox(0f, 1.86f, 0.62f, 1.24f, 0.12f, 0.12f)
        }.build()
        val taillights = MeshDataBuilder().apply {
            addBox(-0.88f, 0.96f, -2.50f, 0.28f, 0.30f, 0.08f)
            addBox(0.88f, 0.96f, -2.50f, 0.28f, 0.30f, 0.08f)
        }.build()
        return VehicleMeshSet(chassis, glass, trim, turret, headlights, taillights, 1.86f, -0.58f)
    }

    private fun buildSupercar(): VehicleMeshSet {
        val chassis = MeshDataBuilder().apply {
            // Ultra-wide low-slung hypercar wedge
            addBox(0f, 0.42f, 0f, 2.16f, 0.34f, 4.78f, topScaleX = 0.94f, topScaleZ = 0.95f)
            // Sculpted fender humps & razor nose
            addBox(0f, 0.50f, 1.38f, 2.02f, 0.20f, 1.92f, topScaleX = 0.82f, topScaleZ = 0.72f, topShiftZ = -0.35f)
            addBox(-0.82f, 0.60f, 0.95f, 0.48f, 0.20f, 2.25f, topScaleX = 0.76f)
            addBox(0.82f, 0.60f, 0.95f, 0.48f, 0.20f, 2.25f, topScaleX = 0.76f)
            // Teardrop canopy
            addBox(0f, 0.86f, 0.05f, 1.48f, 0.46f, 2.15f, topScaleX = 0.68f, topScaleZ = 0.55f, topShiftZ = -0.08f)
            // Engine louvre deck
            addBox(0f, 0.66f, -1.48f, 1.86f, 0.26f, 1.56f, topScaleX = 0.84f, topScaleZ = 0.85f)
        }.build()
        val glass = MeshDataBuilder().apply {
            addBox(0f, 0.85f, 0.08f, 1.51f, 0.38f, 2.05f, topScaleX = 0.66f, topScaleZ = 0.53f, topShiftZ = -0.08f)
        }.build()
        val trim = MeshDataBuilder().apply {
            // Aggressive front aero splitter
            addBox(0f, 0.22f, 2.42f, 2.18f, 0.08f, 0.36f)
            // Active wide rear wing
            addBox(0f, 1.02f, -2.28f, 2.22f, 0.06f, 0.44f)
            addBox(-0.72f, 0.80f, -2.22f, 0.08f, 0.44f, 0.26f)
            addBox(0.72f, 0.80f, -2.22f, 0.08f, 0.44f, 0.26f)
            // Huge rear diffuser + central twin turbine exhausts
            addBox(0f, 0.28f, -2.38f, 2.08f, 0.22f, 0.22f)
            addCylinderZ(-0.18f, 0.44f, -2.42f, 0.11f, 0.26f)
            addCylinderZ(0.18f, 0.44f, -2.42f, 0.11f, 0.26f)
        }.build()
        val turret = MeshDataBuilder().apply {
            // Sleek recessed plasma cannon pod
            addBox(0f, 0.12f, 0f, 0.56f, 0.18f, 0.90f, topScaleX = 0.72f)
            addCylinderZ(0f, 0.18f, 0.88f, 0.095f, 1.55f, 14)
        }.build()
        val headlights = MeshDataBuilder().apply {
            addBox(-0.78f, 0.48f, 2.28f, 0.48f, 0.07f, 0.14f)
            addBox(0.78f, 0.48f, 2.28f, 0.48f, 0.07f, 0.14f)
        }.build()
        val taillights = MeshDataBuilder().apply {
            addBox(-0.72f, 0.58f, -2.38f, 0.54f, 0.09f, 0.08f)
            addBox(0.72f, 0.58f, -2.38f, 0.54f, 0.09f, 0.08f)
        }.build()
        return VehicleMeshSet(chassis, glass, trim, turret, headlights, taillights, 1.09f, -0.35f)
    }

    fun dispose() {
        unitBox.dispose()
        floorQuad.dispose()
        skyCube.dispose()
        rampMesh.dispose()
        sphereMesh.dispose()
        tireMesh.dispose()
        rimMesh.dispose()
        vehicles.values.forEach { it.dispose() }
    }
}
