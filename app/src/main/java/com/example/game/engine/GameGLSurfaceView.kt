package com.example.game.engine

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import kotlin.math.abs

class GameGLSurfaceView(
    context: Context,
    sim: GameSimulation,
    onTick: (Float) -> Unit,
    private val onGarageDrag: (Float) -> Unit,
    private val onAimDrag: (Float) -> Unit
) : GLSurfaceView(context) {

    private var lastTouchX = 0f
    private var dragging = false

    init {
        setEGLContextClientVersion(3)
        preserveEGLContextOnPause = true
        setRenderer(GameRenderer(context.applicationContext, sim, onTick))
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                dragging = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragging) {
                    val dx = event.x - lastTouchX
                    lastTouchX = event.x
                    if (abs(dx) > 0.5f) {
                        onGarageDrag(dx)
                        onAimDrag(dx)
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
