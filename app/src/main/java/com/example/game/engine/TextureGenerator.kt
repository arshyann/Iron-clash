package com.example.game.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.opengl.GLES30
import android.opengl.GLUtils
import com.example.R
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class TextureBundle(context: Context) {
    val asphaltTex: Int = loadDrawable(context, R.drawable.img_tex_asphalt_1798291700795, true)
    val concreteTex: Int = loadDrawable(context, R.drawable.img_tex_concrete_1798291700261, true)
    val containerTex: Int = loadDrawable(context, R.drawable.img_tex_container_1798291700606, true)

    val hazardTex: Int = uploadBitmap(createHazardBitmap(), true)
    val crateTex: Int = uploadBitmap(createCrateBitmap(), true)
    val carPaintTex: Int = uploadBitmap(createMetallicFlakeBitmap(), true)
    val tireTex: Int = uploadBitmap(createTireTreadBitmap(), true)
    val windowTex: Int = uploadBitmap(createWindowBitmap(), false)
    val skidTex: Int = uploadBitmap(createSkidMarkBitmap(), false)
    val smokeTex: Int = uploadBitmap(createSmokeBitmap(), false)
    val sparkTex: Int = uploadBitmap(createSparkBitmap(), false)
    val fireTex: Int = uploadBitmap(createFireBitmap(), false)

    fun dispose() {
        val ids = intArrayOf(
            asphaltTex, concreteTex, containerTex, hazardTex, crateTex,
            carPaintTex, tireTex, windowTex, skidTex, smokeTex, sparkTex, fireTex
        )
        GLES30.glDeleteTextures(ids.size, ids, 0)
    }

    private fun loadDrawable(context: Context, resId: Int, repeat: Boolean): Int {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bmp = BitmapFactory.decodeResource(context.resources, resId, opts)
        val scaled = if (bmp.width > 1024) {
            val s = Bitmap.createScaledBitmap(bmp, 1024, 1024, true)
            bmp.recycle()
            s
        } else bmp
        val tex = uploadBitmap(scaled, repeat)
        scaled.recycle()
        return tex
    }

    private fun uploadBitmap(bmp: Bitmap, repeat: Boolean): Int {
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, ids[0])
        GLES30.glTexParameteri(
            GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER,
            if (repeat) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_LINEAR
        )
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        if (repeat) {
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        }
        return ids[0]
    }

    private fun createHazardBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(225, 162, 24))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(28, 30, 34) }
        for (i in -size..size * 2 step 64) {
            val path = android.graphics.Path().apply {
                moveTo(i.toFloat(), 0f)
                lineTo((i + 32).toFloat(), 0f)
                lineTo((i + 32 - size).toFloat(), size.toFloat())
                lineTo((i - size).toFloat(), size.toFloat())
                close()
            }
            c.drawPath(path, p)
        }
        // Subtle grime & chips
        val rng = Random(42)
        val grime = Paint()
        for (k in 0..380) {
            val alpha = rng.nextInt(15, 70)
            grime.color = Color.argb(alpha, 18, 16, 14)
            c.drawCircle(rng.nextFloat() * size, rng.nextFloat() * size, rng.nextFloat() * 6f, grime)
        }
        return bmp
    }

    private fun createCrateBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(98, 108, 104))
        val border = Paint().apply {
            color = Color.rgb(58, 64, 62)
            style = Paint.Style.STROKE
            strokeWidth = 24f
        }
        c.drawRect(12f, 12f, size - 12f, size - 12f, border)
        val brace = Paint().apply {
            color = Color.rgb(72, 80, 76)
            strokeWidth = 18f
        }
        c.drawLine(18f, 18f, size - 18f, size - 18f, brace)
        c.drawLine(size - 18f, 18f, 18f, size - 18f, brace)
        val rib = Paint().apply {
            color = Color.rgb(84, 92, 88)
            strokeWidth = 4f
        }
        for (y in 40 until size - 32 step 24) {
            c.drawLine(24f, y.toFloat(), size - 24f, y.toFloat(), rib)
        }
        // Corner bolts
        val bolt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(160, 168, 165) }
        val pts = listOf(18f, size - 18f)
        for (x in pts) for (y in pts) c.drawCircle(x, y, 5f, bolt)
        val amber = Paint().apply { color = Color.rgb(220, 128, 30) }
        c.drawRect(size * 0.3f, size * 0.44f, size * 0.7f, size * 0.56f, amber)
        return bmp
    }

    private fun createMetallicFlakeBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(232, 234, 238))
        val rng = Random(7)
        val p = Paint()
        // Fine metallic flake & brushed panel seam
        for (i in 0..2400) {
            val v = rng.nextInt(212, 255)
            p.color = Color.argb(65, v, v, v)
            val x = rng.nextFloat() * size
            val y = rng.nextFloat() * size
            c.drawRect(x, y, x + 2f, y + 1.5f, p)
        }
        val seam = Paint().apply {
            color = Color.argb(55, 40, 45, 52)
            strokeWidth = 2f
        }
        c.drawLine(0f, 128f, size.toFloat(), 128f, seam)
        return bmp
    }

    private fun createTireTreadBitmap(): Bitmap {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(34, 36, 40))
        val p = Paint().apply {
            color = Color.rgb(16, 17, 20)
            strokeWidth = 10f
        }
        for (y in 0 until size step 28) {
            c.drawLine(10f, y.toFloat(), size * 0.44f, (y + 14).toFloat(), p)
            c.drawLine(size - 10f, y.toFloat(), size * 0.56f, (y + 14).toFloat(), p)
        }
        // Center groove
        c.drawRect(size * 0.46f, 0f, size * 0.54f, size.toFloat(), p)
        return bmp
    }

    private fun createWindowBitmap(): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val grad = LinearGradient(
            0f, 0f, size.toFloat(), size.toFloat(),
            intArrayOf(
                Color.rgb(38, 56, 78),
                Color.rgb(14, 22, 34),
                Color.rgb(66, 84, 108),
                Color.rgb(18, 24, 32)
            ),
            floatArrayOf(0f, 0.35f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawRect(0f, 0f, size.toFloat(), size.toFloat(), Paint().apply { shader = grad })
        return bmp
    }

    private fun createSkidMarkBitmap(): Bitmap {
        val w = 128
        val h = 64
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(99)
        // Ribbed dual rubber tire track streaks
        for (x in 8 until w - 8) {
            val edgeFade = when {
                x < 24 -> (x - 8) / 16f
                x > w - 24 -> (w - 8 - x) / 16f
                else -> 1f
            }
            val rib = if ((x / 10) % 2 == 0) 0.95f else 0.55f
            val alpha = (210 * edgeFade * rib * rng.nextFloat().coerceIn(0.7f, 1f)).toInt()
            p.color = Color.argb(alpha, 12, 12, 14)
            c.drawLine(x.toFloat(), 0f, x.toFloat(), h.toFloat(), p)
        }
        return bmp
    }

    private fun createSmokeBitmap(): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val rng = Random(123)
        // Layered volumetric cloudy puffs
        for (i in 0 until 9) {
            val angle = i * 0.72f + rng.nextFloat() * 0.5f
            val dist = if (i == 0) 0f else rng.nextFloat() * 24f
            val cx = size * 0.5f + cos(angle) * dist
            val cy = size * 0.5f + sin(angle) * dist
            val r = rng.nextFloat() * 18f + 30f
            val grad = RadialGradient(
                cx, cy, r,
                intArrayOf(Color.argb(120, 235, 235, 235), Color.argb(40, 180, 180, 180), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            c.drawCircle(cx, cy, r, Paint().apply { shader = grad })
        }
        return bmp
    }

    private fun createSparkBitmap(): Bitmap {
        val size = 64
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val grad = RadialGradient(
            size * 0.5f, size * 0.5f, size * 0.48f,
            intArrayOf(
                Color.argb(255, 255, 255, 240),
                Color.argb(220, 255, 195, 70),
                Color.argb(80, 255, 95, 20),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.22f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.48f, Paint().apply { shader = grad })
        return bmp
    }

    private fun createFireBitmap(): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.TRANSPARENT)
        val grad = RadialGradient(
            size * 0.5f, size * 0.5f, size * 0.48f,
            intArrayOf(
                Color.argb(255, 255, 252, 220),
                Color.argb(245, 255, 175, 42),
                Color.argb(210, 235, 68, 12),
                Color.argb(65, 68, 18, 10),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.24f, 0.52f, 0.80f, 1f),
            Shader.TileMode.CLAMP
        )
        c.drawCircle(size * 0.5f, size * 0.5f, size * 0.48f, Paint().apply { shader = grad })
        return bmp
    }
}
