package com.example.game.engine

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import com.example.game.model.GameMode
import com.example.game.model.GameState
import com.example.game.model.GraphicsQuality
import com.example.game.model.MathUtil
import com.example.game.model.VEHICLE_PAINTS
import com.example.game.model.WeaponType
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class GameRenderer(
    private val context: Context,
    private val sim: GameSimulation,
    private val onTick: (Float) -> Unit
) : GLSurfaceView.Renderer {

    private var pbrProg = 0
    private var skyProg = 0
    private var partProg = 0
    private var decalProg = 0

    private lateinit var textures: TextureBundle
    private lateinit var meshes: MeshLibrary

    // Reflection FBO (real-time planar ray-traced reflection pass for wet asphalt)
    private var reflFbo = 0
    private var reflTex = 0
    private var reflDepth = 0
    private var reflW = 512
    private var reflH = 288

    // Dynamic vertex buffers for particles & skid decals
    private var partVao = 0
    private var partVbo = 0
    private lateinit var partData: FloatArray
    private lateinit var partBuf: FloatBuffer

    private var decalVao = 0
    private var decalVbo = 0
    private lateinit var decalData: FloatArray
    private lateinit var decalBuf: FloatBuffer

    // Uniform locations cached once
    private var uMvp = -1; private var uModel = -1; private var uUvScale = -1
    private var uTex = -1; private var uReflTex = -1; private var uUseTex = -1
    private var uIsFloor = -1; private var uRayTrace = -1
    private var uColor = -1; private var uEmissive = -1
    private var uMetallic = -1; private var uRoughness = -1; private var uAlpha = -1
    private var uTime = -1; private var uCamPos = -1
    private var uSunDir = -1; private var uSunColor = -1
    private var uFogColor = -1; private var uFogDensity = -1
    private var uPointPos = IntArray(4); private var uPointColor = IntArray(4)
    private var uHeadPos = IntArray(2); private var uHeadDir = IntArray(2)

    private var uSkyVp = -1; private var uSkySun = -1; private var uSkyTime = -1
    private var uPartVp = -1; private var uPartRight = -1; private var uPartUp = -1; private var uPartTex = -1
    private var uDecalVp = -1; private var uDecalTex = -1

    // Reusable matrices (zero GC per frame)
    private val viewMat = FloatArray(16)
    private val projMat = FloatArray(16)
    private val viewProjMat = FloatArray(16)
    private val modelMat = FloatArray(16)
    private val mvpMat = FloatArray(16)
    private val childMat = FloatArray(16)
    private val subMat = FloatArray(16)

    private var width = 1280
    private var height = 720
    private var lastFrameNs = System.nanoTime()
    private val sunDir = floatArrayOf(-0.48f, 0.34f, -0.80f)
    private val rng = Random(31)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glClearColor(0.06f, 0.08f, 0.12f, 1f)

        pbrProg = Shaders.compileProgram(Shaders.PBR_VERTEX, Shaders.PBR_FRAGMENT)
        skyProg = Shaders.compileProgram(Shaders.SKY_VERTEX, Shaders.SKY_FRAGMENT)
        partProg = Shaders.compileProgram(Shaders.PARTICLE_VERTEX, Shaders.PARTICLE_FRAGMENT)
        decalProg = Shaders.compileProgram(Shaders.DECAL_VERTEX, Shaders.DECAL_FRAGMENT)

        cacheUniforms()
        textures = TextureBundle(context)
        meshes = MeshLibrary()
        initDynamicBuffers()
        initReflectionFbo(512, 288)
        lastFrameNs = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        width = w.coerceAtLeast(1)
        height = h.coerceAtLeast(1)
        GLES30.glViewport(0, 0, width, height)
        val rw = (width / 2).coerceIn(256, 640)
        val rh = (height / 2).coerceIn(144, 360)
        initReflectionFbo(rw, rh)
    }

    private fun initReflectionFbo(w: Int, h: Int) {
        if (reflFbo != 0) {
            GLES30.glDeleteFramebuffers(1, intArrayOf(reflFbo), 0)
            GLES30.glDeleteTextures(1, intArrayOf(reflTex), 0)
            GLES30.glDeleteRenderbuffers(1, intArrayOf(reflDepth), 0)
        }
        reflW = w; reflH = h

        val t = IntArray(1)
        GLES30.glGenTextures(1, t, 0)
        reflTex = t[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, reflTex)
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, w, h, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        val d = IntArray(1)
        GLES30.glGenRenderbuffers(1, d, 0)
        reflDepth = d[0]
        GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, reflDepth)
        GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, w, h)

        val f = IntArray(1)
        GLES30.glGenFramebuffers(1, f, 0)
        reflFbo = f[0]
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, reflFbo)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, reflTex, 0)
        GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, reflDepth)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
    }

    private fun initDynamicBuffers() {
        // 6 vertices per particle quad * 11 floats (center3 + corner2 + size1 + color4 + angle1)
        val maxP = 600
        partData = FloatArray(maxP * 6 * 11)
        partBuf = ByteBuffer.allocateDirect(partData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val vaoP = IntArray(1); val vboP = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoP, 0); GLES30.glGenBuffers(1, vboP, 0)
        partVao = vaoP[0]; partVbo = vboP[0]
        GLES30.glBindVertexArray(partVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, partVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, partData.size * 4, null, GLES30.GL_STREAM_DRAW)
        val pStride = 11 * 4
        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, pStride, 0)
        GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, pStride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2); GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, pStride, 5 * 4)
        GLES30.glEnableVertexAttribArray(3); GLES30.glVertexAttribPointer(3, 4, GLES30.GL_FLOAT, false, pStride, 6 * 4)
        GLES30.glEnableVertexAttribArray(4); GLES30.glVertexAttribPointer(4, 1, GLES30.GL_FLOAT, false, pStride, 10 * 4)
        GLES30.glBindVertexArray(0)

        // 6 vertices per skid quad * 6 floats (pos3 + uv2 + alpha1)
        val maxS = 640
        decalData = FloatArray(maxS * 6 * 6)
        decalBuf = ByteBuffer.allocateDirect(decalData.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()
        val vaoD = IntArray(1); val vboD = IntArray(1)
        GLES30.glGenVertexArrays(1, vaoD, 0); GLES30.glGenBuffers(1, vboD, 0)
        decalVao = vaoD[0]; decalVbo = vboD[0]
        GLES30.glBindVertexArray(decalVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, decalVbo)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, decalData.size * 4, null, GLES30.GL_STREAM_DRAW)
        val dStride = 6 * 4
        GLES30.glEnableVertexAttribArray(0); GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, dStride, 0)
        GLES30.glEnableVertexAttribArray(1); GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, dStride, 3 * 4)
        GLES30.glEnableVertexAttribArray(2); GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, dStride, 5 * 4)
        GLES30.glBindVertexArray(0)
    }

    private fun cacheUniforms() {
        uMvp = GLES30.glGetUniformLocation(pbrProg, "uMvp")
        uModel = GLES30.glGetUniformLocation(pbrProg, "uModel")
        uUvScale = GLES30.glGetUniformLocation(pbrProg, "uUvScale")
        uTex = GLES30.glGetUniformLocation(pbrProg, "uTex")
        uReflTex = GLES30.glGetUniformLocation(pbrProg, "uReflTex")
        uUseTex = GLES30.glGetUniformLocation(pbrProg, "uUseTex")
        uIsFloor = GLES30.glGetUniformLocation(pbrProg, "uIsFloor")
        uRayTrace = GLES30.glGetUniformLocation(pbrProg, "uRayTrace")
        uColor = GLES30.glGetUniformLocation(pbrProg, "uColor")
        uEmissive = GLES30.glGetUniformLocation(pbrProg, "uEmissive")
        uMetallic = GLES30.glGetUniformLocation(pbrProg, "uMetallic")
        uRoughness = GLES30.glGetUniformLocation(pbrProg, "uRoughness")
        uAlpha = GLES30.glGetUniformLocation(pbrProg, "uAlpha")
        uTime = GLES30.glGetUniformLocation(pbrProg, "uTime")
        uCamPos = GLES30.glGetUniformLocation(pbrProg, "uCamPos")
        uSunDir = GLES30.glGetUniformLocation(pbrProg, "uSunDir")
        uSunColor = GLES30.glGetUniformLocation(pbrProg, "uSunColor")
        uFogColor = GLES30.glGetUniformLocation(pbrProg, "uFogColor")
        uFogDensity = GLES30.glGetUniformLocation(pbrProg, "uFogDensity")
        for (i in 0 until 4) {
            uPointPos[i] = GLES30.glGetUniformLocation(pbrProg, "uPointPos[$i]")
            uPointColor[i] = GLES30.glGetUniformLocation(pbrProg, "uPointColor[$i]")
        }
        for (h in 0 until 2) {
            uHeadPos[h] = GLES30.glGetUniformLocation(pbrProg, "uHeadPos[$h]")
            uHeadDir[h] = GLES30.glGetUniformLocation(pbrProg, "uHeadDir[$h]")
        }

        uSkyVp = GLES30.glGetUniformLocation(skyProg, "uViewProj")
        uSkySun = GLES30.glGetUniformLocation(skyProg, "uSunDir")
        uSkyTime = GLES30.glGetUniformLocation(skyProg, "uTime")

        uPartVp = GLES30.glGetUniformLocation(partProg, "uViewProj")
        uPartRight = GLES30.glGetUniformLocation(partProg, "uCamRight")
        uPartUp = GLES30.glGetUniformLocation(partProg, "uCamUp")
        uPartTex = GLES30.glGetUniformLocation(partProg, "uTex")

        uDecalVp = GLES30.glGetUniformLocation(decalProg, "uViewProj")
        uDecalTex = GLES30.glGetUniformLocation(decalProg, "uTex")
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNs) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.05f)
        lastFrameNs = now
        onTick(dt)

        val aspect = width.toFloat() / height.toFloat()
        val rtActive = sim.rayTracingEnabled && sim.quality != GraphicsQuality.LOW
        val isGarage = sim.gameState == GameState.VEHICLE_SELECTION

        // Camera selection: Garage orbit turntable vs active combat chase camera
        val eyeX: Float; val eyeY: Float; val eyeZ: Float
        val lkX: Float; val lkY: Float; val lkZ: Float
        val fov: Float

        if (isGarage) {
            val a = sim.garageOrbitAngle
            // Shift camera look slightly right so car frames cleanly on the left 60% beside the garage panel
            eyeX = sin(a) * 8.4f
            eyeY = 2.6f
            eyeZ = cos(a) * 8.4f
            lkX = cos(a) * 1.45f
            lkY = 0.85f
            lkZ = -sin(a) * 1.45f
            fov = 48f
        } else {
            val shakeX = if (sim.camShake > 0.01f) (rng.nextFloat() - 0.5f) * sim.camShake * 0.6f else 0f
            val shakeY = if (sim.camShake > 0.01f) (rng.nextFloat() - 0.5f) * sim.camShake * 0.45f else 0f
            eyeX = sim.camX + shakeX
            eyeY = sim.camY + shakeY
            eyeZ = sim.camZ
            lkX = sim.camLookX
            lkY = sim.camLookY
            lkZ = sim.camLookZ
            fov = if (sim.player.isBoosting) 68f else 60f
        }

        MathUtil.setPerspective(projMat, fov, aspect, 0.4f, 450f)

        // PASS 1: Real-time planar ray-traced reflection pass (mirrors entire world across y=0 wet floor!)
        if (rtActive && (isGarage || sim.gameState == GameState.PLAYING || sim.gameState == GameState.PAUSED || sim.gameState == GameState.PLAYER_DESTROYED || sim.gameState == GameState.MATCH_FINISHED)) {
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, reflFbo)
            GLES30.glViewport(0, 0, reflW, reflH)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
            MathUtil.setLookAt(viewMat, eyeX, -eyeY, eyeZ, lkX, -lkY, lkZ, 0f, 1f, 0f)
            MathUtil.multiplyMM(viewProjMat, projMat, viewMat)
            drawSkyDome()
            setupPbrFrameUniforms(eyeX, -eyeY, eyeZ, rtActive = false)
            if (isGarage) {
                drawGarageVehicle(isReflection = true)
            } else {
                drawArenaWorld(includeFloor = false, rtActive = false)
                drawVehicles(isReflection = true)
            }
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            GLES30.glViewport(0, 0, width, height)
        }

        // PASS 2: Main high-resolution scene pass
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        MathUtil.setLookAt(viewMat, eyeX, eyeY, eyeZ, lkX, lkY, lkZ, 0f, 1f, 0f)
        MathUtil.multiplyMM(viewProjMat, projMat, viewMat)

        drawSkyDome()
        setupPbrFrameUniforms(eyeX, eyeY, eyeZ, rtActive = rtActive)

        if (isGarage) {
            drawGarageTurntable(rtActive)
            drawGarageVehicle(isReflection = false)
        } else {
            drawArenaWorld(includeFloor = true, rtActive = rtActive)
            drawSkidMarks()
            drawVehicles(isReflection = false)
            drawPowerUpsAndTargets()
            drawProjectilesAndMines()
            drawParticles()
        }
    }

    private fun drawSkyDome() {
        GLES30.glDepthMask(false)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glCullFace(GLES30.GL_FRONT)
        GLES30.glUseProgram(skyProg)
        GLES30.glUniformMatrix4fv(uSkyVp, 1, false, viewProjMat, 0)
        GLES30.glUniform3f(uSkySun, sunDir[0], sunDir[1], sunDir[2])
        GLES30.glUniform1f(uSkyTime, sim.worldTime)
        meshes.skyCube.draw()
        GLES30.glCullFace(GLES30.GL_BACK)
        GLES30.glDepthFunc(GLES30.GL_LESS)
        GLES30.glDepthMask(true)
    }

    private fun setupPbrFrameUniforms(camX: Float, camY: Float, camZ: Float, rtActive: Boolean) {
        GLES30.glUseProgram(pbrProg)
        GLES30.glUniform3f(uCamPos, camX, camY, camZ)
        GLES30.glUniform3f(uSunDir, sunDir[0], sunDir[1], sunDir[2])
        GLES30.glUniform3f(uSunColor, 1.0f, 0.78f, 0.56f)
        GLES30.glUniform3f(uFogColor, 0.14f, 0.13f, 0.17f)
        GLES30.glUniform1f(uFogDensity, 0.0052f)
        GLES30.glUniform1f(uTime, sim.worldTime)
        GLES30.glUniform1i(uRayTrace, if (rtActive) 1 else 0)

        // Bind reflection texture on unit 1
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, reflTex)
        GLES30.glUniform1i(uReflTex, 1)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glUniform1i(uTex, 0)

        for (i in 0 until 4) {
            val f = sim.flashes[i]
            GLES30.glUniform4f(uPointPos[i], f.x, f.y, f.z, f.intensity)
            GLES30.glUniform3f(uPointColor[i], f.r, f.g, f.b)
        }

        // Player & opponent headlights illuminating asphalt & walls
        val p = sim.player
        GLES30.glUniform3f(uHeadPos[0], p.x + sin(p.yaw) * 2.3f, p.y + 0.85f, p.z + cos(p.yaw) * 2.3f)
        GLES30.glUniform3f(uHeadDir[0], sin(p.yaw), -0.14f, cos(p.yaw))

        val o = sim.opponent
        if (sim.isMultiplayer && o.alive) {
            GLES30.glUniform3f(uHeadPos[1], o.x + sin(o.yaw) * 2.3f, o.y + 0.85f, o.z + cos(o.yaw) * 2.3f)
            GLES30.glUniform3f(uHeadDir[1], sin(o.yaw), -0.14f, cos(o.yaw))
        } else {
            GLES30.glUniform3f(uHeadPos[1], 0f, -100f, 0f)
            GLES30.glUniform3f(uHeadDir[1], 0f, -1f, 0f)
        }
    }

    private fun bindDraw(
        mesh: GpuMesh,
        texId: Int,
        r: Float, g: Float, b: Float,
        metallic: Float, roughness: Float,
        uvX: Float = 1f, uvY: Float = 1f,
        emR: Float = 0f, emG: Float = 0f, emB: Float = 0f,
        isFloor: Boolean = false,
        alpha: Float = 1f
    ) {
        MathUtil.multiplyMM(mvpMat, viewProjMat, modelMat)
        GLES30.glUniformMatrix4fv(uModel, 1, false, modelMat, 0)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, mvpMat, 0)
        GLES30.glUniform2f(uUvScale, uvX, uvY)
        GLES30.glUniform1i(uUseTex, if (texId != 0) 1 else 0)
        GLES30.glUniform1i(uIsFloor, if (isFloor) 1 else 0)
        GLES30.glUniform3f(uColor, r, g, b)
        GLES30.glUniform3f(uEmissive, emR, emG, emB)
        GLES30.glUniform1f(uMetallic, metallic)
        GLES30.glUniform1f(uRoughness, roughness)
        GLES30.glUniform1f(uAlpha, alpha)
        if (texId != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        }
        mesh.draw()
    }

    private fun drawGarageTurntable(rtActive: Boolean) {
        // Textured wet concrete showroom floor with ray-traced reflection
        MathUtil.setIdentity(modelMat)
        bindDraw(meshes.floorQuad, textures.asphaltTex, 0.85f, 0.88f, 0.94f, 0.25f, 0.22f, 1f, 1f, isFloor = true)
        // Raised steel turntable ring under car
        MathUtil.buildModelMatrix(modelMat, 0f, 0.04f, 0f, 0f, 0f, 0f, 7.6f, 0.12f, 7.6f)
        bindDraw(meshes.unitBox, textures.concreteTex, 0.35f, 0.39f, 0.46f, 0.65f, 0.35f, 2f, 2f)
        // Subtle glowing orange border accent strips
        MathUtil.buildModelMatrix(modelMat, 0f, 0.11f, 3.85f, 0f, 0f, 0f, 7.7f, 0.06f, 0.10f)
        bindDraw(meshes.unitBox, 0, 1f, 0.42f, 0.1f, 0.2f, 0.4f, emR = 1f, emG = 0.42f, emB = 0.08f)
        MathUtil.buildModelMatrix(modelMat, 0f, 0.11f, -3.85f, 0f, 0f, 0f, 7.7f, 0.06f, 0.10f)
        bindDraw(meshes.unitBox, 0, 1f, 0.42f, 0.1f, 0.2f, 0.4f, emR = 1f, emG = 0.42f, emB = 0.08f)
        // Background industrial backdrop containers for depth
        MathUtil.buildModelMatrix(modelMat, -18f, 3.5f, -20f, 0.2f, 0f, 0f, 18f, 7f, 6f)
        bindDraw(meshes.unitBox, textures.containerTex, 0.35f, 0.45f, 0.56f, 0.45f, 0.62f, 2f, 1f)
        MathUtil.buildModelMatrix(modelMat, 18f, 3.5f, -22f, -0.25f, 0f, 0f, 16f, 7f, 6f)
        bindDraw(meshes.unitBox, textures.containerTex, 0.55f, 0.28f, 0.20f, 0.45f, 0.62f, 2f, 1f)
    }

    private fun drawGarageVehicle(isReflection: Boolean) {
        val v = sim.player
        drawVehicleInternal(
            v = v, x = 0f, y = 0.11f, z = 0f,
            yaw = 0.2f, turretYaw = 0.2f + sin(sim.worldTime * 0.6f) * 0.45f,
            pitch = 0f, roll = 0f, isReflection = isReflection
        )
    }

    private fun drawArenaWorld(includeFloor: Boolean, rtActive: Boolean) {
        if (includeFloor) {
            MathUtil.setIdentity(modelMat)
            bindDraw(
                meshes.floorQuad, textures.asphaltTex,
                0.96f, 0.96f, 0.98f,
                metallic = 0.18f, roughness = 0.38f,
                isFloor = true
            )
            // Concrete central combat apron slightly raised visually via crisp texture
            MathUtil.buildModelMatrix(modelMat, 0f, 0.015f, 0f, 0f, 0f, 0f, 34f, 0.02f, 34f)
            bindDraw(meshes.unitBox, textures.concreteTex, 0.92f, 0.90f, 0.88f, 0.08f, 0.62f, 6f, 6f)
        }

        // Launch ramps (hazard striped side trim + textured steel deck)
        for (ramp in ArenaMap.ramps) {
            MathUtil.buildModelMatrix(modelMat, ramp.x, 0f, ramp.z, ramp.yawRad, 0f, 0f, ramp.w, ramp.height, ramp.length)
            bindDraw(meshes.rampMesh, textures.hazardTex, 0.95f, 0.92f, 0.88f, 0.35f, 0.48f, 2f, 1.2f)
        }

        // Arena architectural props & industrial cover
        for (p in ArenaMap.props) {
            when (p.kind) {
                PropKind.CONTAINER -> {
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, p.yawRad, 0f, 0f, p.w, p.h, p.d)
                    bindDraw(meshes.unitBox, textures.containerTex, p.tintR, p.tintG, p.tintB, 0.42f, 0.58f, 2.2f, 1f)
                }
                PropKind.CONCRETE_WALL, PropKind.PILLAR -> {
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, p.yawRad, 0f, 0f, p.w, p.h, p.d)
                    bindDraw(meshes.unitBox, textures.concreteTex, p.tintR, p.tintG, p.tintB, 0.08f, 0.78f, p.w / 10f, p.h / 6f)
                    if (p.kind == PropKind.PILLAR) {
                        // Hazard warning base collar
                        MathUtil.buildModelMatrix(modelMat, p.x, 1.1f, p.z, p.yawRad, 0f, 0f, p.w + 0.16f, 1.4f, p.d + 0.16f)
                        bindDraw(meshes.unitBox, textures.hazardTex, 0.9f, 0.88f, 0.85f, 0.2f, 0.6f, 2f, 0.5f)
                    }
                }
                PropKind.WAREHOUSE -> {
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, p.yawRad, 0f, 0f, p.w, p.h, p.d)
                    bindDraw(meshes.unitBox, textures.concreteTex, p.tintR, p.tintG, p.tintB, 0.15f, 0.72f, 4f, 2.4f)
                    // Corrugated steel roof band + glowing industrial skylight strip
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y + p.h * 0.5f + 0.5f, p.z, p.yawRad, 0f, 0f, p.w + 1.4f, 1.2f, p.d + 1.4f)
                    bindDraw(meshes.unitBox, textures.containerTex, 0.35f, 0.38f, 0.44f, 0.52f, 0.45f, 3f, 2f)
                    MathUtil.buildModelMatrix(modelMat, p.x, 5.2f, p.z + p.d * 0.5f + 0.12f, p.yawRad, 0f, 0f, p.w * 0.72f, 1.1f, 0.22f)
                    bindDraw(meshes.unitBox, 0, 1f, 0.68f, 0.24f, 0.1f, 0.3f, emR = 0.85f, emG = 0.48f, emB = 0.14f)
                }
                PropKind.BARRIER -> {
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, p.yawRad, 0f, 0f, p.w, p.h, p.d)
                    bindDraw(meshes.unitBox, textures.concreteTex, 0.76f, 0.76f, 0.74f, 0.08f, 0.76f, 1.5f, 0.6f)
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y + p.h * 0.32f, p.z, p.yawRad, 0f, 0f, p.w + 0.06f, 0.32f, p.d + 0.06f)
                    bindDraw(meshes.unitBox, textures.hazardTex, 0.95f, 0.9f, 0.8f, 0.15f, 0.5f, 2.5f, 0.25f)
                }
                PropKind.CRATE -> {
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, p.yawRad, 0f, 0f, p.w, p.h, p.d)
                    bindDraw(meshes.unitBox, textures.crateTex, 0.94f, 0.92f, 0.90f, 0.22f, 0.68f, 1f, 1f)
                }
                PropKind.WRECK -> {
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, p.yawRad, 0.04f, -0.06f, p.w, p.h, p.d)
                    bindDraw(meshes.unitBox, textures.containerTex, p.tintR, p.tintG, p.tintB, 0.35f, 0.82f, 1.5f, 1f)
                }
                PropKind.FLOODLIGHT_TOWER -> {
                    MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, 0f, 0f, 0f, p.w, p.h, p.d)
                    bindDraw(meshes.unitBox, textures.containerTex, 0.26f, 0.29f, 0.34f, 0.72f, 0.45f, 1f, 4f)
                    // Glowing amber stadium lamp head visible in wet-floor reflections!
                    val yawToCenter = kotlin.math.atan2(-p.x, -p.z)
                    MathUtil.buildModelMatrix(modelMat, p.x, p.h + 0.8f, p.z, yawToCenter, 0.25f, 0f, 5.5f, 2.4f, 0.8f)
                    bindDraw(meshes.unitBox, 0, 1f, 0.86f, 0.65f, 0.1f, 0.2f, emR = 2.1f, emG = 1.45f, emB = 0.75f)
                }
            }
        }
    }

    private fun drawVehicles(isReflection: Boolean) {
        if (sim.player.alive || sim.gameState == GameState.PLAYER_DESTROYED || sim.gameState == GameState.MATCH_FINISHED) {
            drawVehicleInternal(
                v = sim.player,
                x = sim.player.x, y = sim.player.y, z = sim.player.z,
                yaw = sim.player.yaw, turretYaw = sim.player.turretYaw,
                pitch = sim.player.suspPitch, roll = sim.player.suspRoll,
                isReflection = isReflection
            )
        }
        if (sim.isMultiplayer && sim.opponent.alive) {
            drawVehicleInternal(
                v = sim.opponent,
                x = sim.opponent.x, y = sim.opponent.y, z = sim.opponent.z,
                yaw = sim.opponent.yaw, turretYaw = sim.opponent.turretYaw,
                pitch = sim.opponent.suspPitch, roll = sim.opponent.suspRoll,
                isReflection = isReflection
            )
        }
    }

    private fun drawVehicleInternal(
        v: VehicleBody,
        x: Float, y: Float, z: Float,
        yaw: Float, turretYaw: Float,
        pitch: Float, roll: Float,
        isReflection: Boolean
    ) {
        val set = meshes.vehicles[v.spec.archetype] ?: return
        val paint = VEHICLE_PAINTS.getOrElse(v.paintIndex) { VEHICLE_PAINTS[0] }.second
        // Slightly darken destroyed wreck
        val aliveMul = if (v.alive) 1f else 0.24f
        val bodyY = y - v.suspBounce * 0.65f

        // Build parent vehicle chassis matrix
        MathUtil.buildModelMatrix(modelMat, x, bodyY, z, yaw, pitch, roll)
        val parentCopy = modelMat.copyOf()

        // Main metallic paint chassis
        bindDraw(set.chassis, textures.carPaintTex, paint[0] * aliveMul, paint[1] * aliveMul, paint[2] * aliveMul, 0.82f, 0.24f, 2f, 2f)
        // Reflective tinted windows
        System.arraycopy(parentCopy, 0, modelMat, 0, 16)
        bindDraw(set.glass, textures.windowTex, 0.85f, 0.92f, 1.0f, 0.92f, 0.08f, 1f, 1f)
        // Gunmetal / carbon armor trim, spoilers, bumpers, exhausts
        System.arraycopy(parentCopy, 0, modelMat, 0, 16)
        bindDraw(set.trim, textures.carPaintTex, 0.14f, 0.16f, 0.19f, 0.72f, 0.36f, 1.5f, 1.5f)
        // Emissive Headlights
        if (v.alive) {
            System.arraycopy(parentCopy, 0, modelMat, 0, 16)
            bindDraw(set.headlights, 0, 1f, 0.95f, 0.85f, 0.1f, 0.1f, emR = 2.4f, emG = 2.1f, emB = 1.6f)
            // Emissive Taillights / Brake lights brighten vividly when braking or drifting!
            val brakeGlow = if (v.isBraking || v.isDrifting) 2.8f else 0.85f
            System.arraycopy(parentCopy, 0, modelMat, 0, 16)
            bindDraw(set.taillights, 0, 1f, 0.12f, 0.08f, 0.1f, 0.1f, emR = brakeGlow, emG = 0.08f, emB = 0.06f)
        }

        // Rotating roof weapon turret
        val relTurretYaw = turretYaw - yaw
        MathUtil.buildModelMatrix(childMat, 0f, set.turretMountY, set.turretMountZ, relTurretYaw)
        MathUtil.multiplyMM(modelMat, parentCopy, childMat)
        bindDraw(set.turret, textures.carPaintTex, 0.24f, 0.27f, 0.31f, 0.85f, 0.32f, 1f, 1f)

        // 4 Rotating & Steering Wheels (tires + metallic 5-spoke rims)
        val wx = v.spec.wheelOffsetX
        val wz = v.spec.wheelOffsetZ
        val wr = v.spec.wheelRadius
        val ww = v.spec.wheelWidth
        val wheelCoords = arrayOf(
            floatArrayOf(-wx, wr, wz, v.steerAngle),
            floatArrayOf(wx, wr, wz, v.steerAngle),
            floatArrayOf(-wx, wr, -wz, 0f),
            floatArrayOf(wx, wr, -wz, 0f)
        )
        MathUtil.buildModelMatrix(subMat, x, y, z, yaw, 0f, 0f) // wheels stay planted to axle height
        for (wc in wheelCoords) {
            // Yaw steering then X-axis wheel spin
            MathUtil.buildModelMatrix(childMat, wc[0], wc[1], wc[2], wc[3], v.wheelAngle, 0f, ww, wr, wr)
            MathUtil.multiplyMM(modelMat, subMat, childMat)
            bindDraw(meshes.tireMesh, textures.tireTex, 0.32f, 0.33f, 0.36f, 0.08f, 0.88f, 2f, 1f)
            bindDraw(meshes.rimMesh, textures.carPaintTex, 0.72f, 0.75f, 0.80f, 0.92f, 0.22f, 1f, 1f)
        }

        // Translucent energy shield bubble when active
        if (!isReflection && v.shieldTimer > 0f && v.alive) {
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            MathUtil.buildModelMatrix(modelMat, x, y + 1.1f, z, sim.worldTime * 0.8f, 0f, 0f, 3.1f, 1.95f, 3.6f)
            val pulse = 0.20f + 0.08f * sin(sim.worldTime * 6f)
            bindDraw(meshes.sphereMesh, 0, 0.16f, 0.65f, 1f, 0.4f, 0.1f, emR = 0.15f, emG = 0.55f, emB = 1.1f, alpha = pulse)
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)
        }
    }

    private fun drawPowerUpsAndTargets() {
        val bob = sin(sim.worldTime * 3.2f) * 0.35f
        val spin = sim.worldTime * 2.1f
        for (pu in sim.powerUps) {
            if (!pu.active) continue
            val col = pu.type.rgb
            MathUtil.buildModelMatrix(modelMat, pu.x, 1.35f + bob, pu.z, spin, spin * 0.6f, 0f, 1.05f, 1.05f, 1.05f)
            bindDraw(meshes.unitBox, 0, col[0], col[1], col[2], 0.5f, 0.2f, emR = col[0] * 1.4f, emG = col[1] * 1.4f, emB = col[2] * 1.4f)
            // Outer halo ring box
            MathUtil.buildModelMatrix(modelMat, pu.x, 0.14f, pu.z, -spin * 0.7f, 0f, 0f, 2.2f, 0.08f, 2.2f)
            bindDraw(meshes.unitBox, 0, col[0], col[1], col[2], 0.2f, 0.2f, emR = col[0] * 0.8f, emG = col[1] * 0.8f, emB = col[2] * 0.8f)
        }

        if (sim.mode == GameMode.PRACTICE) {
            for (t in sim.targets) {
                if (!t.active) continue
                val flash = t.hitFlash
                MathUtil.buildModelMatrix(modelMat, t.x, 1.6f, t.z, 0f, 0f, 0f, 2.1f, 3.2f, 2.1f)
                bindDraw(
                    meshes.unitBox, textures.hazardTex,
                    0.95f, 0.38f + flash * 0.6f, 0.25f + flash * 0.6f,
                    0.35f, 0.55f,
                    emR = 0.25f + flash * 1.4f, emG = 0.08f + flash * 0.8f, emB = 0.04f + flash * 0.4f
                )
            }
        }
    }

    private fun drawProjectilesAndMines() {
        for (p in sim.projectiles) {
            if (!p.active) continue
            val yaw = kotlin.math.atan2(p.vx, p.vz)
            val col = p.weapon.colorRgb
            val (sx, sy, sz) = when (p.weapon) {
                WeaponType.MACHINE_GUN -> Triple(0.16f, 0.16f, 2.2f)
                WeaponType.ROCKET_LAUNCHER -> Triple(0.32f, 0.32f, 1.6f)
                WeaponType.ENERGY_CANNON -> Triple(0.45f, 0.45f, 3.0f)
                WeaponType.MINE -> Triple(0.8f, 0.3f, 0.8f)
            }
            MathUtil.buildModelMatrix(modelMat, p.x, p.y, p.z, yaw, 0f, 0f, sx, sy, sz)
            bindDraw(meshes.unitBox, 0, col[0], col[1], col[2], 0.2f, 0.1f, emR = col[0] * 3.0f, emG = col[1] * 3.0f, emB = col[2] * 3.0f)
        }
        for (m in sim.mines) {
            if (!m.active) continue
            val blink = if (sin(m.blinkPhase) > 0f) 2.6f else 0.2f
            MathUtil.buildModelMatrix(modelMat, m.x, 0.18f, m.z, 0f, 0f, 0f, 1.15f, 0.28f, 1.15f)
            bindDraw(meshes.unitBox, textures.hazardTex, 0.32f, 0.34f, 0.36f, 0.7f, 0.4f)
            MathUtil.buildModelMatrix(modelMat, m.x, 0.36f, m.z, 0f, 0f, 0f, 0.35f, 0.22f, 0.35f)
            bindDraw(meshes.sphereMesh, 0, 1f, 0.12f, 0.12f, 0.1f, 0.1f, emR = blink, emG = 0.05f, emB = 0.05f)
        }
    }

    private fun drawSkidMarks() {
        var idx = 0
        for (s in sim.skids) {
            if (!s.active) continue
            val dx = s.x1 - s.x0
            val dz = s.z1 - s.z0
            val len = sqrt(dx * dx + dz * dz)
            if (len < 0.05f) continue
            val px = (-dz / len) * s.halfW
            val pz = (dx / len) * s.halfW
            val a = s.alpha
            val y = s.y

            // Two triangles forming quad strip
            idx = writeDecalV(idx, s.x0 - px, y, s.z0 - pz, 0f, 0f, a)
            idx = writeDecalV(idx, s.x0 + px, y, s.z0 + pz, 1f, 0f, a)
            idx = writeDecalV(idx, s.x1 + px, y, s.z1 + pz, 1f, 1f, a)
            idx = writeDecalV(idx, s.x0 - px, y, s.z0 - pz, 0f, 0f, a)
            idx = writeDecalV(idx, s.x1 + px, y, s.z1 + pz, 1f, 1f, a)
            idx = writeDecalV(idx, s.x1 - px, y, s.z1 - pz, 0f, 1f, a)
        }
        if (idx == 0) return

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(decalProg)
        GLES30.glUniformMatrix4fv(uDecalVp, 1, false, viewProjMat, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.skidTex)
        GLES30.glUniform1i(uDecalTex, 0)

        decalBuf.position(0)
        decalBuf.put(decalData, 0, idx)
        decalBuf.position(0)
        GLES30.glBindVertexArray(decalVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, decalVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, idx * 4, decalBuf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, idx / 6)
        GLES30.glBindVertexArray(0)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun writeDecalV(i: Int, x: Float, y: Float, z: Float, u: Float, v: Float, a: Float): Int {
        decalData[i] = x; decalData[i + 1] = y; decalData[i + 2] = z
        decalData[i + 3] = u; decalData[i + 4] = v; decalData[i + 5] = a
        return i + 6
    }

    private fun drawParticles() {
        val rightX = viewMat[0]; val rightY = viewMat[4]; val rightZ = viewMat[8]
        val upX = viewMat[1]; val upY = viewMat[5]; val upZ = viewMat[9]

        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(partProg)
        GLES30.glUniformMatrix4fv(uPartVp, 1, false, viewProjMat, 0)
        GLES30.glUniform3f(uPartRight, rightX, rightY, rightZ)
        GLES30.glUniform3f(uPartUp, upX, upY, upZ)
        GLES30.glUniform1i(uPartTex, 0)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)

        // Batch 1: Alpha-blended Smoke, Dust & Heavy Rocket Pollution Plumes
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.smokeTex)
        flushParticleBatch(kind = 0)

        // Batch 2: Additive Explosions, Fireballs & Muzzle Flashes
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.fireTex)
        flushParticleBatch(kind = 2)

        // Batch 3: Additive Hot Metallic Sparks
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textures.sparkTex)
        flushParticleBatch(kind = 1)

        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun flushParticleBatch(kind: Int) {
        var idx = 0
        for (p in sim.particles) {
            if (!p.active || p.kind != kind) continue
            val t = (p.life / p.maxLife).coerceIn(0f, 1f)
            val alpha = p.a * (if (kind == 0) t * 0.9f else t)
            idx = writePartV(idx, p, -1f, -1f, alpha)
            idx = writePartV(idx, p, 1f, -1f, alpha)
            idx = writePartV(idx, p, 1f, 1f, alpha)
            idx = writePartV(idx, p, -1f, -1f, alpha)
            idx = writePartV(idx, p, 1f, 1f, alpha)
            idx = writePartV(idx, p, -1f, 1f, alpha)
        }
        if (idx == 0) return
        partBuf.position(0)
        partBuf.put(partData, 0, idx)
        partBuf.position(0)
        GLES30.glBindVertexArray(partVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, partVbo)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, idx * 4, partBuf)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, idx / 11)
        GLES30.glBindVertexArray(0)
    }

    private fun writePartV(i: Int, p: Particle, cx: Float, cy: Float, alpha: Float): Int {
        partData[i] = p.x; partData[i + 1] = p.y; partData[i + 2] = p.z
        partData[i + 3] = cx; partData[i + 4] = cy
        partData[i + 5] = p.size
        partData[i + 6] = p.r; partData[i + 7] = p.g; partData[i + 8] = p.b; partData[i + 9] = alpha
        partData[i + 10] = p.angle
        return i + 11
    }
}
