package com.example.graphics

import android.content.Context
import android.graphics.SurfaceTexture
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLSurfaceView
import android.view.TextureView
import kotlin.concurrent.thread

/**
 * Hardware-composited OpenGL ES 2.0 TextureView host for Jetpack Compose.
 *
 * Unlike SurfaceView / GLSurfaceView, TextureView renders into a SurfaceTexture owned by
 * the View hierarchy's RenderThread and does NOT register a separate SurfaceView child
 * SurfaceSyncGroup transaction — completely eliminating Android 14+ SurfaceSyncGroup
 * 1000ms timeout errors when embedded inside Compose AndroidView.
 */
class GLTextureView(context: Context) : TextureView(context), TextureView.SurfaceTextureListener {

    private var renderer: GLSurfaceView.Renderer? = null
    private val lock = Object()

    @Volatile private var renderThread: Thread? = null
    @Volatile private var running = false
    @Volatile private var paused = false
    @Volatile private var surfaceTextureRef: SurfaceTexture? = null
    @Volatile private var surfaceWidth = 0
    @Volatile private var surfaceHeight = 0
    @Volatile private var sizeChanged = false
    @Volatile private var surfaceNeedsRecreate = false

    init {
        isOpaque = true
        surfaceTextureListener = this
    }

    fun setRenderer(glRenderer: GLSurfaceView.Renderer) {
        renderer = glRenderer
    }

    fun onResume() {
        synchronized(lock) {
            paused = false
            lock.notifyAll()
        }
    }

    fun onPause() {
        synchronized(lock) {
            paused = true
            lock.notifyAll()
        }
    }

    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
        synchronized(lock) {
            surfaceTextureRef = surface
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            sizeChanged = true
            surfaceNeedsRecreate = true
            if (!running) {
                running = true
                renderThread = thread(name = "MindSparQ-GLTextureThread", isDaemon = true) {
                    runRenderLoop()
                }
            }
            lock.notifyAll()
        }
    }

    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
        synchronized(lock) {
            surfaceTextureRef = surface
            surfaceWidth = width.coerceAtLeast(1)
            surfaceHeight = height.coerceAtLeast(1)
            sizeChanged = true
            lock.notifyAll()
        }
    }

    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
        val threadToJoin: Thread?
        synchronized(lock) {
            running = false
            surfaceTextureRef = null
            threadToJoin = renderThread
            renderThread = null
            lock.notifyAll()
        }
        try {
            threadToJoin?.join(450L)
        } catch (_: InterruptedException) {
            // Ignore interruption on teardown
        }
        return true
    }

    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit

    private fun runRenderLoop() {
        var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
        var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
        var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        var eglConfig: EGLConfig? = null
        var surfaceCreatedNotified = false

        try {
            eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (eglDisplay == EGL14.EGL_NO_DISPLAY) return
            val version = IntArray(2)
            if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) return

            val configAttribs = intArrayOf(
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 0,
                EGL14.EGL_DEPTH_SIZE, 16,
                EGL14.EGL_STENCIL_SIZE, 0,
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                return
            }
            eglConfig = configs[0] ?: return

            val contextAttribs = intArrayOf(
                EGL14.EGL_CONTEXT_CLIENT_VERSION, 2,
                EGL14.EGL_NONE
            )
            eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, contextAttribs, 0)
            if (eglContext == EGL14.EGL_NO_CONTEXT) return

            while (true) {
                var currentSurfaceTex: SurfaceTexture?
                var w: Int
                var h: Int
                var needsResize: Boolean
                var needsSurface: Boolean

                synchronized(lock) {
                    while (running && (paused || surfaceTextureRef == null)) {
                        try {
                            lock.wait(250L)
                        } catch (_: InterruptedException) {
                            break
                        }
                    }
                    if (!running) break
                    currentSurfaceTex = surfaceTextureRef
                    w = surfaceWidth
                    h = surfaceHeight
                    needsResize = sizeChanged
                    sizeChanged = false
                    needsSurface = surfaceNeedsRecreate || eglSurface == EGL14.EGL_NO_SURFACE
                    surfaceNeedsRecreate = false
                }

                val st = currentSurfaceTex ?: continue
                if (needsSurface) {
                    if (eglSurface != EGL14.EGL_NO_SURFACE) {
                        EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                        EGL14.eglDestroySurface(eglDisplay, eglSurface)
                        eglSurface = EGL14.EGL_NO_SURFACE
                    }
                    val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
                    eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, st, surfaceAttribs, 0)
                    if (eglSurface == EGL14.EGL_NO_SURFACE) {
                        Thread.sleep(16L)
                        continue
                    }
                    if (!EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)) {
                        Thread.sleep(16L)
                        continue
                    }
                    EGL14.eglSwapInterval(eglDisplay, 1)
                    if (!surfaceCreatedNotified) {
                        renderer?.onSurfaceCreated(null, null)
                        surfaceCreatedNotified = true
                    }
                    needsResize = true
                }

                if (needsResize) {
                    renderer?.onSurfaceChanged(null, w, h)
                }

                val frameStart = System.nanoTime()
                renderer?.onDrawFrame(null)
                if (!EGL14.eglSwapBuffers(eglDisplay, eglSurface)) {
                    val err = EGL14.eglGetError()
                    if (err == EGL14.EGL_BAD_SURFACE || err == EGL14.EGL_CONTEXT_LOST) {
                        synchronized(lock) { surfaceNeedsRecreate = true }
                    }
                }

                // Soft 60 FPS pacing cap in case an emulator ignores eglSwapInterval
                val elapsedMs = (System.nanoTime() - frameStart) / 1_000_000L
                val sleepMs = 15L - elapsedMs
                if (sleepMs > 1L) {
                    try {
                        Thread.sleep(sleepMs)
                    } catch (_: InterruptedException) {
                        break
                    }
                }
            }
        } catch (_: Throwable) {
            // Gracefully terminate GL thread on unexpected surface teardown
        } finally {
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface != EGL14.EGL_NO_SURFACE) {
                    EGL14.eglDestroySurface(eglDisplay, eglSurface)
                }
                if (eglContext != EGL14.EGL_NO_CONTEXT) {
                    EGL14.eglDestroyContext(eglDisplay, eglContext)
                }
                EGL14.eglTerminate(eglDisplay)
            }
        }
    }
}
