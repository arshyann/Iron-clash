package com.example.game.model

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class Vec3(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f) {
    fun set(nx: Float, ny: Float, nz: Float): Vec3 {
        x = nx; y = ny; z = nz; return this
    }
    fun copyFrom(o: Vec3): Vec3 {
        x = o.x; y = o.y; z = o.z; return this
    }
    fun add(o: Vec3): Vec3 = Vec3(x + o.x, y + o.y, z + o.z)
    fun sub(o: Vec3): Vec3 = Vec3(x - o.x, y - o.y, z - o.z)
    fun scale(s: Float): Vec3 = Vec3(x * s, y * s, z * s)
    fun lengthSq(): Float = x * x + y * y + z * z
    fun length(): Float = sqrt(lengthSq())
    fun normalized(): Vec3 {
        val len = length()
        return if (len > 1e-6f) Vec3(x / len, y / len, z / len) else Vec3(0f, 1f, 0f)
    }
    fun dot(o: Vec3): Float = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3): Vec3 = Vec3(
        y * o.z - z * o.y,
        z * o.x - x * o.z,
        x * o.y - y * o.x
    )
}

object MathUtil {
    const val DEG_TO_RAD = (Math.PI / 180.0).toFloat()
    const val RAD_TO_DEG = (180.0 / Math.PI).toFloat()

    fun clamp(v: Float, min: Float, max: Float): Float =
        if (v < min) min else if (v > max) max else v

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun lerpAngle(a: Float, b: Float, t: Float): Float {
        var diff = (b - a) % (2f * Math.PI.toFloat())
        if (diff > Math.PI.toFloat()) diff -= 2f * Math.PI.toFloat()
        if (diff < -Math.PI.toFloat()) diff += 2f * Math.PI.toFloat()
        return a + diff * t
    }

    fun sinF(rad: Float): Float = sin(rad.toDouble()).toFloat()
    fun cosF(rad: Float): Float = cos(rad.toDouble()).toFloat()

    fun setIdentity(m: FloatArray) {
        for (i in 0 until 16) m[i] = 0f
        m[0] = 1f; m[5] = 1f; m[10] = 1f; m[15] = 1f
    }

    fun multiplyMM(out: FloatArray, a: FloatArray, b: FloatArray) {
        for (col in 0 until 4) {
            val b0 = b[col * 4]
            val b1 = b[col * 4 + 1]
            val b2 = b[col * 4 + 2]
            val b3 = b[col * 4 + 3]
            out[col * 4]     = a[0] * b0 + a[4] * b1 + a[8]  * b2 + a[12] * b3
            out[col * 4 + 1] = a[1] * b0 + a[5] * b1 + a[9]  * b2 + a[13] * b3
            out[col * 4 + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            out[col * 4 + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
    }

    fun setPerspective(m: FloatArray, fovyDeg: Float, aspect: Float, near: Float, far: Float) {
        val f = 1f / kotlin.math.tan((fovyDeg * DEG_TO_RAD) * 0.5f)
        for (i in 0 until 16) m[i] = 0f
        m[0] = f / aspect
        m[5] = f
        m[10] = (far + near) / (near - far)
        m[11] = -1f
        m[14] = (2f * far * near) / (near - far)
    }

    fun setLookAt(
        m: FloatArray,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        centerX: Float, centerY: Float, centerZ: Float,
        upX: Float, upY: Float, upZ: Float
    ) {
        var fx = centerX - eyeX
        var fy = centerY - eyeY
        var fz = centerZ - eyeZ
        val rlf = 1f / sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-6f)
        fx *= rlf; fy *= rlf; fz *= rlf

        var sx = fy * upZ - fz * upY
        var sy = fz * upX - fx * upZ
        var sz = fx * upY - fy * upX
        val rls = 1f / sqrt(sx * sx + sy * sy + sz * sz).coerceAtLeast(1e-6f)
        sx *= rls; sy *= rls; sz *= rls

        val ux = sy * fz - sz * fy
        val uy = sz * fx - sx * fz
        val uz = sx * fy - sy * fx

        m[0] = sx;  m[4] = sy;  m[8]  = sz;  m[12] = -(sx * eyeX + sy * eyeY + sz * eyeZ)
        m[1] = ux;  m[5] = uy;  m[9]  = uz;  m[13] = -(ux * eyeX + uy * eyeY + uz * eyeZ)
        m[2] = -fx; m[6] = -fy; m[10] = -fz; m[14] = (fx * eyeX + fy * eyeY + fz * eyeZ)
        m[3] = 0f;  m[7] = 0f;  m[11] = 0f;  m[15] = 1f
    }

    fun buildModelMatrix(
        out: FloatArray,
        tx: Float, ty: Float, tz: Float,
        yawRad: Float, pitchRad: Float = 0f, rollRad: Float = 0f,
        sx: Float = 1f, sy: Float = 1f, sz: Float = 1f
    ) {
        val cy = cosF(yawRad); val syw = sinF(yawRad)
        val cp = cosF(pitchRad); val sp = sinF(pitchRad)
        val cr = cosF(rollRad); val sr = sinF(rollRad)

        // R = Ry(yaw) * Rx(pitch) * Rz(roll)
        val r00 = cy * cr + syw * sp * sr
        val r01 = -cy * sr + syw * sp * cr
        val r02 = syw * cp

        val r10 = cp * sr
        val r11 = cp * cr
        val r12 = -sp

        val r20 = -syw * cr + cy * sp * sr
        val r21 = syw * sr + cy * sp * cr
        val r22 = cy * cp

        out[0] = r00 * sx; out[4] = r01 * sy; out[8]  = r02 * sz; out[12] = tx
        out[1] = r10 * sx; out[5] = r11 * sy; out[9]  = r12 * sz; out[13] = ty
        out[2] = r20 * sx; out[6] = r21 * sy; out[10] = r22 * sz; out[14] = tz
        out[3] = 0f;       out[7] = 0f;       out[11] = 0f;       out[15] = 1f
    }
}
