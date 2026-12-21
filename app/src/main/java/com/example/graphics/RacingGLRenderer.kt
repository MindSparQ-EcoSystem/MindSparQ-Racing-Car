package com.example.graphics

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.example.ai.RaceSimulation
import com.example.audio.EngineSoundSynthesizer
import com.example.audio.HapticFeedbackManager
import com.example.model.AppScreen
import com.example.model.CameraMode
import com.example.model.ControlInput
import com.example.model.GameCatalog
import com.example.model.GameSettings
import com.example.model.GhostSample
import com.example.model.GraphicsQuality
import com.example.model.OpponentSnapshot
import com.example.model.PhotoFilter
import com.example.model.PhotoModeState
import com.example.model.TelemetrySnapshot
import com.example.model.TimeOfDay
import com.example.model.VehicleSpec
import com.example.model.WeatherType
import com.example.world.MountainRoute
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Core OpenGL ES 2.0 3D Renderer driving MindSparQ Mountain Racing:
 * - Atmospheric Sky Dome (gradient, glowing sun/moon halo, starfield, drifting alpine clouds)
 * - Procedural Textured Asphalt with Wet Puddle Fresnel & Real-Time Car Mirror Reflections
 * - Dynamic Ground Contact Shadows under every vehicle
 * - Pooled 3D Tire Skidmarks, Drift Smoke, Rain Spray, Collision Sparks, & Damaged Hood Smoke
 * - Visible Chassis Damage (scuffed bodywork, dented bumper/hood overlay, cracked glass)
 * - Auto-Optimizing 60 FPS Adaptive Engine dynamically tuning chunk horizon & VFX budget
 */
class RacingGLRenderer(
    private val simulation: RaceSimulation,
    private val audioSynth: EngineSoundSynthesizer,
    private val haptics: HapticFeedbackManager,
    private val onTelemetryUpdate: (TelemetrySnapshot) -> Unit,
    private val onTimeTrialRecord: (Float, List<GhostSample>) -> Unit
) : GLSurfaceView.Renderer {

    @Volatile var currentScreen: AppScreen = AppScreen.MENU
    @Volatile var selectedVehicleId: String = GameCatalog.vehicles.first().id
    @Volatile var selectedPaintId: String = GameCatalog.vehicles.first().defaultPaintId
    @Volatile var selectedRimId: String = GameCatalog.vehicles.first().defaultRimId
    @Volatile var selectedRacingStripe: Boolean = false
    @Volatile var selectedAeroStage: Int = 0
    @Volatile var stagePreviewIndex: Int? = null
    @Volatile var gameSettings: GameSettings = GameSettings()
    @Volatile var controlInput: ControlInput = ControlInput()
    @Volatile var garageOrbitYawDeg: Float = 38f
    @Volatile var garageOrbitPitchDeg: Float = 16f
    @Volatile var photoState: PhotoModeState = PhotoModeState()

    // GL shaders & scene caches
    private var shader: LitShaderProgram? = null
    private var skyShader: SkyShaderProgram? = null
    private val chunkStreamer = WorldChunkStreamer()
    private val effectsEngine = EffectsEngine()
    private val vehicleMeshCache = HashMap<String, VehicleRenderAssets>()
    private var garagePedestalMesh: MeshData? = null
    private var rainDropsMesh: MeshData? = null
    private var contactShadowMesh: MeshData? = null

    // Pre-allocated matrices (zero per-frame GC)
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val identityMatrix = FloatArray(16).apply { Matrix.setIdentityM(this, 0) }
    private val mvpMatrix = FloatArray(16)
    private val wheelMatrix = FloatArray(16)

    // Viewport, timing & adaptive 60 FPS optimizer state
    private var viewportW = 1280
    private var viewportH = 720
    private var lastFrameNanos = 0L
    private var telemetryEmitTimer = 0f
    private var fpsFrameCount = 0
    private var fpsAccumSec = 0f
    private var measuredFps = 60
    private var adaptiveChunkPenalty = 0
    private var adaptiveParticleBudget = 1.0f
    private var adaptiveAllowWetMirror = true
    private var garageAutoSpinDeg = 0f
    private var worldClockSec = 0f
    private var lastRenderedSessionVersion = -1
    private var surfaceFramesRendered = 0

    // Smooth camera state & basis for sky/billboards
    private var camX = 0f; private var camY = 625f; private var camZ = -8f
    private var camInitialized = false
    private var lastSunDx = 0.3f; private var lastSunDy = 0.85f; private var lastSunDz = 0.35f

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        shader = null
        skyShader = null
        vehicleMeshCache.clear()
        chunkStreamer.clear()
        effectsEngine.clear()
        garagePedestalMesh = null
        rainDropsMesh = null
        contactShadowMesh = null
        lastFrameNanos = System.nanoTime()
        camInitialized = false
        surfaceFramesRendered = 0
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportW = width.coerceAtLeast(1)
        viewportH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, viewportW, viewportH)
    }

    override fun onDrawFrame(gl: GL10?) {
        // Fast first swap immediately after surface creation so Android SurfaceSyncGroup
        // receives a ready frame well within its 1000ms window before GLSL compilation & mesh builds.
        if (surfaceFramesRendered == 0) {
            surfaceFramesRendered = 1
            GLES20.glClearColor(0.05f, 0.07f, 0.11f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            lastFrameNanos = System.nanoTime()
            return
        }
        // Frame 1: compile primary lit shader and allocate small helper meshes, then swap cleanly
        // so secondary SurfaceSyncGroup layout/insets passes never wait behind full scene startup.
        if (surfaceFramesRendered == 1) {
            surfaceFramesRendered = 2
            if (shader == null) shader = LitShaderProgram()
            if (contactShadowMesh == null) {
                contactShadowMesh = buildContactShadowMesh()
                rainDropsMesh = buildRainStreaksMesh()
                garagePedestalMesh = buildGaragePedestal()
            }
            GLES20.glClearColor(0.05f, 0.07f, 0.11f, 1f)
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
            lastFrameNanos = System.nanoTime()
            return
        }
        val activeShader = shader ?: LitShaderProgram().also { shader = it }
        if (skyShader == null) {
            skyShader = SkyShaderProgram()
        }
        surfaceFramesRendered++

        val now = System.nanoTime()
        val rawDt = if (lastFrameNanos == 0L) 0.016f else ((now - lastFrameNanos) / 1_000_000_000.0).toFloat()
        lastFrameNanos = now
        val dt = rawDt.coerceIn(0.001f, 0.05f)

        // FPS & Auto-Optimize 60 FPS Adaptive Controller
        fpsFrameCount++
        fpsAccumSec += rawDt
        if (fpsAccumSec >= 0.5f) {
            measuredFps = (fpsFrameCount / fpsAccumSec).toInt().coerceIn(1, 120)
            fpsFrameCount = 0
            fpsAccumSec = 0f
            if (gameSettings.graphicsQuality == GraphicsQuality.ADAPTIVE) {
                when {
                    measuredFps < 36 -> {
                        adaptiveChunkPenalty = (adaptiveChunkPenalty + 1).coerceAtMost(4)
                        adaptiveParticleBudget = 0.45f
                        adaptiveAllowWetMirror = false
                    }
                    measuredFps < 50 -> {
                        adaptiveChunkPenalty = (adaptiveChunkPenalty + 1).coerceAtMost(2)
                        adaptiveParticleBudget = 0.72f
                        adaptiveAllowWetMirror = true
                    }
                    measuredFps >= 57 -> {
                        adaptiveChunkPenalty = (adaptiveChunkPenalty - 1).coerceAtLeast(0)
                        adaptiveParticleBudget = 1.0f
                        adaptiveAllowWetMirror = true
                    }
                }
            } else {
                adaptiveChunkPenalty = 0
                adaptiveParticleBudget = when (gameSettings.graphicsQuality) {
                    GraphicsQuality.LOW -> 0.45f
                    GraphicsQuality.MEDIUM -> 0.75f
                    else -> 1.0f
                }
                adaptiveAllowWetMirror = gameSettings.graphicsQuality != GraphicsQuality.LOW
            }
        }

        worldClockSec += dt

        when (currentScreen) {
            AppScreen.GARAGE -> renderGarageShowroom(activeShader, dt)
            AppScreen.MENU -> renderMenuAttractScene(activeShader, dt, stageOverride = null)
            AppScreen.STAGE_SELECT -> renderMenuAttractScene(activeShader, dt, stageOverride = stagePreviewIndex)
            AppScreen.DRIVING, AppScreen.RESULTS -> renderDrivingScene(activeShader, dt)
        }
    }

    private fun renderGarageShowroom(shader: LitShaderProgram, dt: Float) {
        audioSynth.updateParameters(
            rpm = 950f, maxRpm = 7800f, throttle = 0f, speedKmh = 0f, slipRatio = 0f,
            basePitchHz = 60f, bodyStyle = GameCatalog.vehicleById(selectedVehicleId).bodyStyle,
            raining = false, inTunnel = false, active = false,
            muted = !gameSettings.soundEnabled, masterVolume = gameSettings.masterVolume
        )

        garageAutoSpinDeg = (garageAutoSpinDeg + dt * 11f) % 360f
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 44f, aspect, 0.2f, 120f)

        GLES20.glClearColor(0.045f, 0.062f, 0.098f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        val yawRad = Math.toRadians((garageOrbitYawDeg + garageAutoSpinDeg).toDouble()).toFloat()
        val pitchRad = Math.toRadians(garageOrbitPitchDeg.coerceIn(6f, 45f).toDouble()).toFloat()
        val radius = if (aspect < 1f) 7.4f else 5.8f
        val eyeX = sin(yawRad) * cos(pitchRad) * radius
        val eyeY = 0.85f + sin(pitchRad) * radius
        val eyeZ = cos(yawRad) * cos(pitchRad) * radius

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, 0f, 0.72f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        shader.use()
        GLES20.glUniform3f(shader.uLightDir, 0.45f, 0.82f, 0.35f)
        GLES20.glUniform3f(shader.uLightColor, 1.05f, 1.02f, 0.98f)
        GLES20.glUniform3f(shader.uSkyAmbient, 0.38f, 0.46f, 0.58f)
        GLES20.glUniform3f(shader.uGroundAmbient, 0.14f, 0.16f, 0.22f)
        GLES20.glUniform3f(shader.uCameraPos, eyeX, eyeY, eyeZ)
        GLES20.glUniform3f(shader.uFogColor, 0.045f, 0.062f, 0.098f)
        GLES20.glUniform1f(shader.uFogDensity, 0.018f)
        GLES20.glUniform1f(shader.uHeadlightIntensity, 0f)
        GLES20.glUniform3f(shader.uTintColor, 1f, 1f, 1f)
        GLES20.glUniform1f(shader.uWetness, 0.45f)
        GLES20.glUniform3f(shader.uZenithColor, 0.14f, 0.22f, 0.36f)
        GLES20.glUniform3f(shader.uHorizonColor, 0.08f, 0.11f, 0.18f)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)
        GLES20.glUniform3f(shader.uCarPos, 0f, 0f, 0f)
        GLES20.glUniform3f(shader.uCarForward, 0f, 0f, 1f)
        GLES20.glUniform1f(shader.uBrakeGlow, 0f)

        // Draw showroom turntable pedestal & subtle studio contact shadow
        Matrix.setIdentityM(modelMatrix, 0)
        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        applyModelAndDraw(shader, garagePedestalMesh, specStrength = 0.55f, shininess = 48f, alpha = 1f, emissive = 0f)
        drawContactShadow(shader, x = 0f, y = 0.025f, z = 0f, yawRad = 0f, pitchRad = 0f, rollRad = 0f, scaleW = 1.05f, scaleL = 1.05f)

        // Draw customized player car centered on pedestal
        val spec = GameCatalog.vehicleById(selectedVehicleId)
        val assets = getVehicleAssets(spec, selectedPaintId, selectedRimId, selectedRacingStripe, selectedAeroStage)
        drawVehicle3D(
            shader = shader,
            assets = assets,
            spec = spec,
            x = 0f, y = 0.02f, z = 0f,
            yawRad = 0f, pitchRad = 0f, rollRad = 0f,
            wheelSpinRad = 0f, steerRad = 0.18f,
            wheelCompression = null,
            headlightsOn = true,
            brakeLightsOn = false,
            damage = 0f,
            alpha = 1f
        )
    }

    private fun renderMenuAttractScene(shader: LitShaderProgram, dt: Float, stageOverride: Int?) {
        audioSynth.updateParameters(
            rpm = 950f, maxRpm = 7800f, throttle = 0f, speedKmh = 0f, slipRatio = 0f,
            basePitchHz = 60f, bodyStyle = GameCatalog.vehicleById(selectedVehicleId).bodyStyle,
            raining = false, inTunnel = false, active = false,
            muted = !gameSettings.soundEnabled, masterVolume = gameSettings.masterVolume
        )

        simulation.stepAttractMode(dt)
        val s = if (stageOverride != null) {
            val baseS = stageOverride.coerceIn(0, 5) * 4000f + 220f
            baseS + (simulation.attractS % 3200f)
        } else {
            simulation.attractS
        }
        val sample = MountainRoute.sampleAt(s)
        val pos = MountainRoute.roadToWorld(s, 1.5f, 0.02f)

        val aspect = viewportW.toFloat() / viewportH.toFloat()
        val fovDeg = 56f
        Matrix.perspectiveM(projMatrix, 0, fovDeg, aspect, 0.3f, 820f)

        val orbitAngle = sample.heading + sin(worldClockSec * 0.22f) * 0.48f
        val eyeX = pos[0] - sin(orbitAngle) * 9.5f
        val eyeY = pos[1] + 3.4f
        val eyeZ = pos[2] - cos(orbitAngle) * 9.5f
        val targetX = pos[0] + sin(sample.heading) * 6.0f
        val targetY = pos[1] + 1.1f
        val targetZ = pos[2] + cos(sample.heading) * 6.0f

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, targetY, targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        applySkyAndEnvironmentUniforms(
            shader = shader,
            eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            tgtX = targetX, tgtY = targetY, tgtZ = targetZ,
            fovDeg = fovDeg, aspect = aspect,
            inTunnel = sample.isTunnel,
            carPos = pos, carYaw = sample.heading,
            headlightsOn = true, brakeLightsOn = false,
            filter = PhotoFilter.NATURAL
        )

        val chunks = chunkStreamer.getActiveChunks(
            centerS = s,
            chunksBehind = 1,
            chunksAhead = 6,
            sceneryDensity = 0.85f,
            maxNewChunksPerFrame = if (surfaceFramesRendered < 5) 2 else 3
        )
        val wetRoad = gameSettings.weather == WeatherType.RAIN
        drawWorldChunks(shader, chunks, wetRoad = wetRoad)

        drawContactShadow(shader, pos[0], pos[1], pos[2], sample.heading, sample.grade, sample.banking)

        val spec = GameCatalog.vehicleById(selectedVehicleId)
        val assets = getVehicleAssets(spec, selectedPaintId, selectedRimId, selectedRacingStripe, selectedAeroStage)
        drawVehicle3D(
            shader = shader,
            assets = assets,
            spec = spec,
            x = pos[0], y = pos[1], z = pos[2],
            yawRad = sample.heading, pitchRad = sample.grade, rollRad = sample.banking,
            wheelSpinRad = simulation.attractWheelSpin, steerRad = (sample.curvature * 12f).coerceIn(-0.35f, 0.35f),
            wheelCompression = null,
            headlightsOn = true,
            brakeLightsOn = false,
            damage = 0f,
            alpha = 1f
        )
    }

    private fun renderDrivingScene(shader: LitShaderProgram, dt: Float) {
        simulation.settings = gameSettings
        haptics.enabled = gameSettings.hapticsEnabled

        // Clear skidmarks & particles whenever a fresh driving session starts
        if (simulation.sessionVersion != lastRenderedSessionVersion) {
            lastRenderedSessionVersion = simulation.sessionVersion
            effectsEngine.clear()
            camInitialized = false
        }

        val input = controlInput
        val feedback = simulation.stepDriving(dt, input) { bestTime, ghost ->
            onTimeTrialRecord(bestTime, ghost)
        }

        val p = simulation.player
        val roadSample = MountainRoute.sampleAt(p.s)
        val headlightsOn = simulation.isHeadlightsActive()
        val isRaining = gameSettings.weather == WeatherType.RAIN

        // Trigger synchronized Audio, Haptics & 3D Sparks
        feedback.countdownBeepStage?.let { stage ->
            val isGo = stage == -1
            audioSynth.triggerCountdownTone(isGo)
            haptics.pulseCountdown(isGo)
        }
        if (feedback.gearShifted) {
            audioSynth.triggerGearShiftPop()
            haptics.pulseGearShift()
        }
        if (feedback.onCurb) {
            haptics.pulseCurbRumble(feedback.speedNorm)
        }
        if (feedback.collisionIntensity > 0.14f) {
            audioSynth.triggerCollision(feedback.collisionIntensity)
            haptics.pulseCollision(feedback.collisionIntensity)
            effectsEngine.emitCollisionSparks(
                x = p.worldX, y = p.worldY, z = p.worldZ,
                yawRad = p.worldYawRad,
                intensity = feedback.collisionIntensity,
                budgetScale = adaptiveParticleBudget
            )
        }

        // Update 3D tire skidmarks, drift smoke, rain spray & damaged hood smoke
        if (!simulation.isPaused && !simulation.isPhotoMode) {
            effectsEngine.update(
                dt = dt,
                carX = p.worldX, carY = p.worldY, carZ = p.worldZ,
                carYawRad = p.worldYawRad,
                speedMs = p.forwardSpeedMs,
                halfTrack = p.spec.trackWidthM * 0.50f,
                halfWheelbase = p.spec.wheelbaseM * 0.48f,
                slipRatio = p.slipRatio,
                handbrakeActive = p.handbrakeActive,
                absActive = p.absActive,
                damage = p.damage,
                isRaining = isRaining,
                budgetScale = adaptiveParticleBudget
            )
        }

        // Feed live telemetry to procedural audio synthesizer
        audioSynth.updateParameters(
            rpm = p.rpm,
            maxRpm = p.spec.maxRpm,
            throttle = if (p.cruiseControlActive) 0.45f else input.throttle,
            speedKmh = abs(p.forwardSpeedMs) * 3.6f,
            slipRatio = p.slipRatio,
            basePitchHz = p.spec.basePitchHz,
            bodyStyle = p.spec.bodyStyle,
            raining = isRaining,
            inTunnel = roadSample.isTunnel,
            active = !simulation.isPaused && !simulation.isPhotoMode && currentScreen == AppScreen.DRIVING,
            muted = !gameSettings.soundEnabled,
            masterVolume = gameSettings.masterVolume
        )

        // Emit throttled telemetry snapshot (~20 Hz) to ViewModel
        telemetryEmitTimer += dt
        if (telemetryEmitTimer >= 0.05f) {
            telemetryEmitTimer = 0f
            onTelemetryUpdate(simulation.buildTelemetry(measuredFps))
        }

        // Camera projection & view setup
        val speedNorm = (abs(p.forwardSpeedMs) / 72f).coerceIn(0f, 1f)
        val baseFov = when {
            simulation.isPhotoMode -> 52f
            simulation.cameraMode == CameraMode.WIDE_CHASE -> 66f + speedNorm * 8f
            simulation.cameraMode == CameraMode.BUMPER -> 64f + speedNorm * 10f
            simulation.cameraMode == CameraMode.COCKPIT -> 62f + speedNorm * 5f
            else -> 58f + speedNorm * 9f
        }
        val aspect = viewportW.toFloat() / viewportH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, baseFov, aspect, 0.18f, 920f)

        val lookYaw = p.worldYawRad + input.lookOffset * 1.15f
        val fwdX = sin(lookYaw)
        val fwdZ = cos(lookYaw)
        val rightX = cos(p.worldYawRad)
        val rightZ = -sin(p.worldYawRad)

        var eyeX: Float; var eyeY: Float; var eyeZ: Float
        var tgtX: Float; var tgtY: Float; var tgtZ: Float

        if (simulation.isPhotoMode) {
            val ps = photoState
            val oy = p.worldYawRad + Math.toRadians(ps.orbitYawDeg.toDouble()).toFloat()
            val op = Math.toRadians(ps.orbitPitchDeg.coerceIn(3f, 55f).toDouble()).toFloat()
            eyeX = p.worldX - sin(oy) * cos(op) * ps.distanceMeters
            eyeY = p.worldY + 0.9f + sin(op) * ps.distanceMeters
            eyeZ = p.worldZ - cos(oy) * cos(op) * ps.distanceMeters
            tgtX = p.worldX; tgtY = p.worldY + 0.85f; tgtZ = p.worldZ
        } else {
            when (simulation.cameraMode) {
                CameraMode.CHASE -> {
                    val targetCamX = p.worldX - fwdX * 6.4f
                    val targetCamY = p.worldY + 2.35f - p.worldPitchRad * 1.8f
                    val targetCamZ = p.worldZ - fwdZ * 6.4f
                    smoothCam(targetCamX, targetCamY, targetCamZ, dt)
                    eyeX = camX; eyeY = camY; eyeZ = camZ
                    tgtX = p.worldX + fwdX * 14f
                    tgtY = p.worldY + 1.15f + p.worldPitchRad * 6f
                    tgtZ = p.worldZ + fwdZ * 14f
                }
                CameraMode.WIDE_CHASE -> {
                    val targetCamX = p.worldX - fwdX * 9.2f
                    val targetCamY = p.worldY + 3.45f
                    val targetCamZ = p.worldZ - fwdZ * 9.2f
                    smoothCam(targetCamX, targetCamY, targetCamZ, dt)
                    eyeX = camX; eyeY = camY; eyeZ = camZ
                    tgtX = p.worldX + fwdX * 18f
                    tgtY = p.worldY + 1.25f + p.worldPitchRad * 8f
                    tgtZ = p.worldZ + fwdZ * 18f
                }
                CameraMode.HOOD -> {
                    eyeX = p.worldX + fwdX * 0.45f
                    eyeY = p.worldY + 1.24f
                    eyeZ = p.worldZ + fwdZ * 0.45f
                    tgtX = eyeX + fwdX * 26f
                    tgtY = eyeY - 0.15f + p.worldPitchRad * 20f
                    tgtZ = eyeZ + fwdZ * 26f
                }
                CameraMode.BUMPER -> {
                    eyeX = p.worldX + fwdX * 2.15f
                    eyeY = p.worldY + 0.68f
                    eyeZ = p.worldZ + fwdZ * 2.15f
                    tgtX = eyeX + fwdX * 28f
                    tgtY = eyeY + p.worldPitchRad * 22f
                    tgtZ = eyeZ + fwdZ * 28f
                }
                CameraMode.COCKPIT -> {
                    // Driver seat offset (left-hand drive: +rightX/+rightZ is screen-left in OpenGL)
                    eyeX = p.worldX + fwdX * 0.06f + rightX * 0.34f
                    eyeY = p.worldY + 1.13f
                    eyeZ = p.worldZ + fwdZ * 0.06f + rightZ * 0.34f
                    tgtX = eyeX + fwdX * 26f
                    tgtY = eyeY - 0.12f + p.worldPitchRad * 20f
                    tgtZ = eyeZ + fwdZ * 26f
                }
            }
        }

        Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, tgtX, tgtY, tgtZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val filter = if (simulation.isPhotoMode) photoState.filter else PhotoFilter.NATURAL
        val camBasis = applySkyAndEnvironmentUniforms(
            shader = shader,
            eyeX = eyeX, eyeY = eyeY, eyeZ = eyeZ,
            tgtX = tgtX, tgtY = tgtY, tgtZ = tgtZ,
            fovDeg = baseFov, aspect = aspect,
            inTunnel = roadSample.isTunnel,
            carPos = floatArrayOf(p.worldX, p.worldY, p.worldZ),
            carYaw = p.worldYawRad,
            headlightsOn = headlightsOn,
            brakeLightsOn = p.brakingLightsOn,
            filter = filter
        )

        // Stream and draw active 80m chunks around player
        val quality = gameSettings.graphicsQuality
        val chunksAhead = (quality.drawChunksAhead - adaptiveChunkPenalty).coerceAtLeast(4)
        val chunks = chunkStreamer.getActiveChunks(
            centerS = p.s,
            chunksBehind = quality.drawChunksBehind,
            chunksAhead = chunksAhead,
            sceneryDensity = quality.sceneryDensity,
            maxNewChunksPerFrame = if (surfaceFramesRendered < 5) 2 else 3
        )
        drawWorldChunks(shader, chunks, wetRoad = isRaining)

        // Draw AI competitors, Free Drive traffic, and Time Trial translucent Ghost (with contact shadows)
        val opponents = simulation.snapshotOpponents()
        for (opp in opponents) {
            if (!opp.isGhost) {
                drawContactShadow(shader, opp.worldX, opp.worldY, opp.worldZ, opp.yawRad, opp.pitchRad, opp.rollRad)
            }
            drawOpponent(shader, opp, headlightsOn)
        }

        // Draw Player Vehicle + Contact Shadow + Wet Road Mirror Reflection
        val playerAssets = getVehicleAssets(p.spec, selectedPaintId, selectedRimId, selectedRacingStripe, selectedAeroStage)
        if (!simulation.isPhotoMode && simulation.cameraMode == CameraMode.COCKPIT) {
            drawCockpitInterior(shader, playerAssets, p)
        } else if (simulation.isPhotoMode || simulation.cameraMode != CameraMode.BUMPER) {
            // Subtle glossy mirrored silhouette underneath car on wet rainy tarmac
            if (isRaining && adaptiveAllowWetMirror && !roadSample.isTunnel) {
                drawWetMirrorCarReflection(shader, playerAssets, p)
            }
            drawContactShadow(shader, p.worldX, p.worldY, p.worldZ, p.worldYawRad, p.worldPitchRad, p.worldRollRad)
            drawVehicle3D(
                shader = shader,
                assets = playerAssets,
                spec = p.spec,
                x = p.worldX, y = p.worldY, z = p.worldZ,
                yawRad = p.worldYawRad, pitchRad = p.worldPitchRad, rollRad = p.worldRollRad,
                wheelSpinRad = p.wheelSpinRad, steerRad = p.steerAngleRad,
                wheelCompression = p.wheelCompression,
                headlightsOn = headlightsOn,
                brakeLightsOn = p.brakingLightsOn,
                damage = p.damage,
                alpha = 1f
            )
        }

        // Draw 3D Tire Skidmarks, Drift Smoke, Sparks & Damaged Hood Smoke
        effectsEngine.draw(
            shader = shader,
            vpMatrix = vpMatrix,
            identityModel = identityMatrix,
            camRightX = camBasis[3], camRightY = camBasis[4], camRightZ = camBasis[5],
            camUpX = camBasis[6], camUpY = camBasis[7], camUpZ = camBasis[8]
        )

        // Draw 3D rain streaks around camera when raining
        if (isRaining && !roadSample.isTunnel) {
            drawRainOverlay(shader, eyeX, eyeY, eyeZ, p.worldYawRad)
        }
    }

    private fun smoothCam(tx: Float, ty: Float, tz: Float, dt: Float) {
        if (!camInitialized) {
            camX = tx; camY = ty; camZ = tz
            camInitialized = true
            return
        }
        val k = (11f * dt).coerceIn(0.08f, 1f)
        camX += (tx - camX) * k
        camY += (ty - camY) * k
        camZ += (tz - camZ) * k
    }

    /**
     * Renders the procedural Atmospheric Sky Dome (gradient, sun/moon, stars, drifting clouds)
     * and sets all shared lighting, fog, and wet reflection uniforms on the LitShaderProgram.
     * Returns camera basis array [fwdX, fwdY, fwdZ, rightX, rightY, rightZ, upX, upY, upZ].
     */
    private fun applySkyAndEnvironmentUniforms(
        shader: LitShaderProgram,
        eyeX: Float, eyeY: Float, eyeZ: Float,
        tgtX: Float, tgtY: Float, tgtZ: Float,
        fovDeg: Float, aspect: Float,
        inTunnel: Boolean,
        carPos: FloatArray,
        carYaw: Float,
        headlightsOn: Boolean,
        brakeLightsOn: Boolean,
        filter: PhotoFilter
    ): FloatArray {
        var (zenR, zenG, zenB) = when (gameSettings.timeOfDay) {
            TimeOfDay.MORNING -> Triple(0.24f, 0.52f, 0.86f)
            TimeOfDay.MIDDAY -> Triple(0.14f, 0.44f, 0.88f)
            TimeOfDay.SUNSET -> Triple(0.20f, 0.24f, 0.52f)
            TimeOfDay.DUSK_NIGHT -> Triple(0.02f, 0.04f, 0.11f)
        }
        var (horR, horG, horB) = when (gameSettings.timeOfDay) {
            TimeOfDay.MORNING -> Triple(0.76f, 0.86f, 0.96f)
            TimeOfDay.MIDDAY -> Triple(0.62f, 0.82f, 0.98f)
            TimeOfDay.SUNSET -> Triple(0.96f, 0.52f, 0.28f)
            TimeOfDay.DUSK_NIGHT -> Triple(0.09f, 0.13f, 0.24f)
        }
        var (sunR, sunG, sunB) = when (gameSettings.timeOfDay) {
            TimeOfDay.MORNING -> Triple(1.00f, 0.94f, 0.84f)
            TimeOfDay.MIDDAY -> Triple(1.00f, 0.99f, 0.94f)
            TimeOfDay.SUNSET -> Triple(1.08f, 0.64f, 0.34f)
            TimeOfDay.DUSK_NIGHT -> Triple(0.32f, 0.40f, 0.64f)
        }
        val (sunDx, sunDy, sunDz) = when (gameSettings.timeOfDay) {
            TimeOfDay.MORNING -> Triple(0.62f, 0.44f, 0.64f)
            TimeOfDay.MIDDAY -> Triple(0.28f, 0.88f, 0.38f)
            TimeOfDay.SUNSET -> Triple(-0.68f, 0.22f, 0.70f)
            TimeOfDay.DUSK_NIGHT -> Triple(-0.24f, 0.52f, 0.82f)
        }
        lastSunDx = sunDx; lastSunDy = sunDy; lastSunDz = sunDz

        val nightAmount = if (gameSettings.timeOfDay == TimeOfDay.DUSK_NIGHT) 0.92f else 0f
        var cloudDensity = when (gameSettings.weather) {
            WeatherType.CLEAR -> 0.38f
            WeatherType.MIST -> 0.72f
            WeatherType.RAIN -> 0.94f
        }
        var fogDensity = when (gameSettings.weather) {
            WeatherType.CLEAR -> 0.00135f
            WeatherType.MIST -> 0.0044f
            WeatherType.RAIN -> 0.0032f
        }
        val wetness = when {
            inTunnel -> 0.12f
            gameSettings.weather == WeatherType.RAIN -> 1.0f
            gameSettings.weather == WeatherType.MIST -> 0.35f
            else -> 0.0f
        }

        if (gameSettings.weather == WeatherType.RAIN) {
            zenR *= 0.48f; zenG *= 0.54f; zenB *= 0.64f
            horR *= 0.55f; horG *= 0.60f; horB *= 0.68f
            sunR *= 0.58f; sunG *= 0.62f; sunB *= 0.72f
        } else if (gameSettings.weather == WeatherType.MIST) {
            zenR = zenR * 0.55f + 0.32f; zenG = zenG * 0.55f + 0.35f; zenB = zenB * 0.55f + 0.38f
            horR = horR * 0.45f + 0.42f; horG = horG * 0.45f + 0.44f; horB = horB * 0.45f + 0.47f
        }

        if (inTunnel) {
            zenR = 0.04f; zenG = 0.04f; zenB = 0.05f
            horR = 0.05f; horG = 0.05f; horB = 0.06f
            sunR = 0.35f; sunG = 0.28f; sunB = 0.18f
            fogDensity = 0.0060f
            cloudDensity = 0f
        }

        val (tintR, tintG, tintB) = when (filter) {
            PhotoFilter.NATURAL -> Triple(1f, 1f, 1f)
            PhotoFilter.ALPINE_COOL -> Triple(0.90f, 0.98f, 1.12f)
            PhotoFilter.GOLDEN_FILM -> Triple(1.12f, 1.00f, 0.84f)
            PhotoFilter.MONOCHROME -> Triple(0.86f, 0.86f, 0.86f)
        }

        // Compute exact camera basis vectors for Sky Dome + Billboard particles
        var fx = tgtX - eyeX; var fy = tgtY - eyeY; var fz = tgtZ - eyeZ
        val fLen = sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-4f)
        fx /= fLen; fy /= fLen; fz /= fLen

        // right = normalize(f x worldUp(0,1,0)) = (-fz, 0, fx)
        var rx = -fz; var ry = 0f; var rz = fx
        val rLen = sqrt(rx * rx + rz * rz).coerceAtLeast(1e-4f)
        rx /= rLen; rz /= rLen

        // up = right x forward
        val ux = ry * fz - rz * fy
        val uy = rz * fx - rx * fz
        val uz = rx * fy - ry * fx

        GLES20.glClearColor(horR * tintR, horG * tintG, horB * tintB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // Draw Atmospheric Sky Dome (gradient + sun/moon + clouds) when outside tunnels
        val sky = skyShader
        if (sky != null && !inTunnel) {
            GLES20.glUseProgram(sky.programId)
            GLES20.glUniform3f(sky.uCamForward, fx, fy, fz)
            GLES20.glUniform3f(sky.uCamRight, rx, ry, rz)
            GLES20.glUniform3f(sky.uCamUp, ux, uy, uz)
            GLES20.glUniform1f(sky.uTanHalfFov, tan(Math.toRadians((fovDeg * 0.5f).toDouble())).toFloat())
            GLES20.glUniform1f(sky.uAspect, aspect)
            GLES20.glUniform3f(sky.uSunDir, sunDx, sunDy, sunDz)
            GLES20.glUniform3f(sky.uZenithColor, zenR, zenG, zenB)
            GLES20.glUniform3f(sky.uHorizonColor, horR, horG, horB)
            GLES20.glUniform3f(sky.uSunColor, sunR, sunG, sunB)
            GLES20.glUniform1f(sky.uCloudDensity, cloudDensity)
            GLES20.glUniform1f(sky.uTime, worldClockSec)
            GLES20.glUniform1f(sky.uNightAmount, nightAmount)
            GLES20.glUniform3f(sky.uTintColor, tintR, tintG, tintB)
            sky.drawQuad()
        }

        // Bind primary LitShaderProgram and upload frame lighting + reflection uniforms
        shader.use()
        GLES20.glUniform3f(shader.uLightDir, sunDx, sunDy, sunDz)
        GLES20.glUniform3f(shader.uLightColor, sunR, sunG, sunB)
        GLES20.glUniform3f(
            shader.uSkyAmbient,
            (horR * 0.44f + zenR * 0.34f + 0.10f).coerceAtMost(0.88f),
            (horG * 0.44f + zenG * 0.34f + 0.11f).coerceAtMost(0.88f),
            (horB * 0.44f + zenB * 0.38f + 0.13f).coerceAtMost(0.92f)
        )
        GLES20.glUniform3f(shader.uGroundAmbient, 0.20f, 0.21f, 0.24f)
        GLES20.glUniform3f(shader.uCameraPos, eyeX, eyeY, eyeZ)
        GLES20.glUniform3f(shader.uFogColor, horR, horG, horB)
        GLES20.glUniform1f(shader.uFogDensity, fogDensity)
        GLES20.glUniform3f(shader.uTintColor, tintR, tintG, tintB)
        GLES20.glUniform1f(shader.uWetness, wetness)
        GLES20.glUniform3f(shader.uZenithColor, zenR, zenG, zenB)
        GLES20.glUniform3f(shader.uHorizonColor, horR, horG, horB)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)
        GLES20.glUniform1f(shader.uSurfaceMode, 0f)

        val fwdX = sin(carYaw)
        val fwdZ = cos(carYaw)
        GLES20.glUniform3f(shader.uCarPos, carPos[0], carPos[1], carPos[2])
        GLES20.glUniform3f(shader.uCarForward, fwdX, 0f, fwdZ)
        GLES20.glUniform1f(shader.uBrakeGlow, if (brakeLightsOn) 1.0f else 0.18f)

        val hlIntensity = if (headlightsOn) {
            if (inTunnel || gameSettings.timeOfDay == TimeOfDay.DUSK_NIGHT) 1.0f else 0.35f
        } else 0f
        GLES20.glUniform3f(shader.uHeadlightPos, carPos[0] + fwdX * 2.1f, carPos[1] + 0.72f, carPos[2] + fwdZ * 2.1f)
        GLES20.glUniform3f(shader.uHeadlightDir, fwdX, -0.06f, fwdZ)
        GLES20.glUniform1f(shader.uHeadlightIntensity, hlIntensity)

        return floatArrayOf(fx, fy, fz, rx, ry, rz, ux, uy, uz)
    }

    private fun drawWorldChunks(shader: LitShaderProgram, chunks: List<WorldChunk>, wetRoad: Boolean) {
        Matrix.setIdentityM(modelMatrix, 0)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)

        // Pass 1: Textured Asphalt Road Surface (with procedural grain & wet puddle reflections)
        GLES20.glUniform1f(shader.uSurfaceMode, 1f)
        val roadSpec = if (wetRoad) 0.78f else 0.16f
        val roadShine = if (wetRoad) 64f else 18f
        for (chunk in chunks) {
            applyModelAndDraw(shader, chunk.roadSurfaceMesh, specStrength = roadSpec, shininess = roadShine, alpha = 1f, emissive = 0f)
        }

        // Pass 2: Mountain Terrain, Cliffs, Trees, Bridges, Tunnels & Guardrails
        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        val envSpec = if (wetRoad) 0.22f else 0.08f
        for (chunk in chunks) {
            applyModelAndDraw(shader, chunk.terrainAndSceneryMesh, specStrength = envSpec, shininess = 14f, alpha = 1f, emissive = 0f)
        }

        // Pass 3: Emissive Tunnel Lamps, Bridge Lanterns & Lighthouse Beacon
        for (chunk in chunks) {
            val lights = chunk.emissiveLightsMesh ?: continue
            applyModelAndDraw(shader, lights, specStrength = 0f, shininess = 8f, alpha = 1f, emissive = 0.95f)
        }
    }

    private fun drawContactShadow(
        shader: LitShaderProgram,
        x: Float, y: Float, z: Float,
        yawRad: Float, pitchRad: Float, rollRad: Float,
        scaleW: Float = 1f, scaleL: Float = 1f
    ) {
        val mesh = contactShadowMesh ?: return
        // Offset shadow slightly opposite the directional sun for grounded depth
        val sunOffsetX = -lastSunDx * 0.42f
        val sunOffsetZ = -lastSunDz * 0.42f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x + sunOffsetX, y + 0.032f, z + sunOffsetZ)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(pitchRad.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(rollRad.toDouble()).toFloat(), 0f, 0f, 1f)
        if (scaleW != 1f || scaleL != 1f) {
            Matrix.scaleM(modelMatrix, 0, scaleW, 1f, scaleL)
        }
        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)
        GLES20.glDepthMask(false)
        applyModelAndDraw(shader, mesh, specStrength = 0f, shininess = 4f, alpha = 0.62f, emissive = 0f)
        GLES20.glDepthMask(true)
    }

    private fun drawWetMirrorCarReflection(
        shader: LitShaderProgram,
        assets: VehicleRenderAssets,
        p: com.example.physics.VehiclePhysics
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, p.worldX, p.worldY + 0.01f, p.worldZ)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(p.worldYawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(p.worldPitchRad.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(p.worldRollRad.toDouble()).toFloat(), 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, 1.0f, -0.35f, 1.0f)

        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)
        GLES20.glDepthMask(false)
        applyModelAndDraw(shader, assets.bodyMesh, specStrength = 0.25f, shininess = 18f, alpha = 0.18f, emissive = 0.10f)
        applyModelAndDraw(shader, assets.brakeLightMesh, specStrength = 0f, shininess = 8f, alpha = if (p.brakingLightsOn) 0.42f else 0.18f, emissive = 0.85f)
        GLES20.glDepthMask(true)
    }

    private fun drawOpponent(shader: LitShaderProgram, opp: OpponentSnapshot, worldHeadlights: Boolean) {
        val spec = GameCatalog.vehicleById(opp.vehicleId)
        val rimId = if (opp.isGhost) "silver_alloy" else spec.defaultRimId
        val paintId = if (opp.isGhost) "passo_cobalt" else opp.paintId
        val assets = getVehicleAssets(spec, paintId, rimId)
        drawVehicle3D(
            shader = shader,
            assets = assets,
            spec = spec,
            x = opp.worldX, y = opp.worldY, z = opp.worldZ,
            yawRad = opp.yawRad, pitchRad = opp.pitchRad, rollRad = opp.rollRad,
            wheelSpinRad = opp.wheelSpinRad, steerRad = opp.steerRad,
            wheelCompression = null,
            headlightsOn = worldHeadlights && !opp.isGhost,
            brakeLightsOn = opp.braking && !opp.isGhost,
            damage = 0f,
            alpha = if (opp.isGhost) 0.44f else 1f
        )
    }

    private fun drawVehicle3D(
        shader: LitShaderProgram,
        assets: VehicleRenderAssets,
        spec: VehicleSpec,
        x: Float, y: Float, z: Float,
        yawRad: Float, pitchRad: Float, rollRad: Float,
        wheelSpinRad: Float, steerRad: Float,
        wheelCompression: FloatArray?,
        headlightsOn: Boolean,
        brakeLightsOn: Boolean,
        damage: Float,
        alpha: Float
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(pitchRad.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(rollRad.toDouble()).toFloat(), 0f, 0f, 1f)

        // Metallic painted bodywork with clearcoat reflection + progressive visible scuff damage
        GLES20.glUniform1f(shader.uSurfaceMode, 2f)
        GLES20.glUniform1f(shader.uDamageLevel, damage)
        applyModelAndDraw(shader, assets.bodyMesh, specStrength = 0.88f, shininess = 58f, alpha = alpha, emissive = if (alpha < 0.8f) 0.35f else 0f)

        // Carbon trim & tinted glass
        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)
        applyModelAndDraw(shader, assets.glassAndTrimMesh, specStrength = 0.60f, shininess = 40f, alpha = alpha, emissive = 0f)

        // Visible Cracked Glass & Dented/Scorched Chassis Overlays when damaged
        if (damage >= 0.30f && alpha > 0.8f) {
            val crackAlpha = ((damage - 0.25f) * 1.45f).coerceIn(0.35f, 0.92f)
            applyModelAndDraw(shader, assets.crackedGlassMesh, specStrength = 0.9f, shininess = 64f, alpha = crackAlpha, emissive = 0.25f)
        }
        if (damage >= 0.35f && alpha > 0.8f) {
            val dentAlpha = ((damage - 0.30f) * 1.45f).coerceIn(0.38f, 0.94f)
            applyModelAndDraw(shader, assets.damageOverlayMesh, specStrength = 0.15f, shininess = 10f, alpha = dentAlpha, emissive = 0f)
        }

        // Headlights & dynamic brake lights (subtle electrical flicker when heavily damaged >= 72%)
        val lightFlicker = if (damage >= 0.72f && sin((worldClockSec * 23f).toDouble()) > 0.72) 0.35f else 1.0f
        applyModelAndDraw(shader, assets.headlightMesh, specStrength = 0.2f, shininess = 16f, alpha = alpha, emissive = (if (headlightsOn) 1.0f else 0.18f) * lightFlicker)
        applyModelAndDraw(shader, assets.brakeLightMesh, specStrength = 0.2f, shininess = 16f, alpha = alpha, emissive = (if (brakeLightsOn) 1.15f else 0.22f) * lightFlicker)

        // 4 Independent rotating, steering & suspension-animated 3D wheels
        val halfTrack = spec.trackWidthM * 0.52f
        val halfBase = spec.wheelbaseM * 0.50f
        val wheelOffsets = arrayOf(
            floatArrayOf(-halfTrack, 0.34f, halfBase),
            floatArrayOf(halfTrack, 0.34f, halfBase),
            floatArrayOf(-halfTrack, 0.34f, -halfBase),
            floatArrayOf(halfTrack, 0.34f, -halfBase)
        )

        val savedModel = modelMatrix.copyOf()
        for (idx in 0 until 4) {
            val wo = wheelOffsets[idx]
            val comp = wheelCompression?.get(idx) ?: 0f
            System.arraycopy(savedModel, 0, wheelMatrix, 0, 16)
            Matrix.translateM(wheelMatrix, 0, wo[0], wo[1] + comp, wo[2])
            if (idx < 2) {
                Matrix.rotateM(wheelMatrix, 0, Math.toDegrees(steerRad.toDouble()).toFloat(), 0f, 1f, 0f)
            }
            Matrix.rotateM(wheelMatrix, 0, Math.toDegrees(wheelSpinRad.toDouble()).toFloat(), 1f, 0f, 0f)

            System.arraycopy(wheelMatrix, 0, modelMatrix, 0, 16)
            applyModelAndDraw(shader, assets.wheelMesh, specStrength = 0.45f, shininess = 30f, alpha = alpha, emissive = 0f)
        }
    }

    private fun drawCockpitInterior(
        shader: LitShaderProgram,
        assets: VehicleRenderAssets,
        p: com.example.physics.VehiclePhysics
    ) {
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, p.worldX, p.worldY, p.worldZ)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(p.worldYawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(p.worldPitchRad.toDouble()).toFloat(), 1f, 0f, 0f)
        Matrix.rotateM(modelMatrix, 0, -Math.toDegrees(p.worldRollRad.toDouble()).toFloat(), 0f, 0f, 1f)

        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        GLES20.glUniform1f(shader.uDamageLevel, p.damage)
        applyModelAndDraw(shader, assets.cockpitDashMesh, specStrength = 0.35f, shininess = 24f, alpha = 1f, emissive = 0.06f)

        // Visible 3D windshield crack lines from inside the cockpit when damaged
        if (p.damage >= 0.30f) {
            val crackAlpha = ((p.damage - 0.25f) * 1.4f).coerceIn(0.32f, 0.85f)
            applyModelAndDraw(shader, assets.cockpitCracksMesh, specStrength = 0.9f, shininess = 48f, alpha = crackAlpha, emissive = 0.30f)
        }

        // Animated 3D steering wheel in front of driver
        Matrix.translateM(modelMatrix, 0, 0.34f, 0.88f, 0.56f)
        Matrix.rotateM(modelMatrix, 0, -18f, 1f, 0f, 0f)
        val wheelTurnDeg = Math.toDegrees((p.steerAngleRad * 3.1f).toDouble()).toFloat()
        Matrix.rotateM(modelMatrix, 0, -wheelTurnDeg, 0f, 0f, 1f)
        applyModelAndDraw(shader, assets.steeringWheelMesh, specStrength = 0.30f, shininess = 20f, alpha = 1f, emissive = 0.08f)
    }

    private fun drawRainOverlay(shader: LitShaderProgram, eyeX: Float, eyeY: Float, eyeZ: Float, yawRad: Float) {
        val mesh = rainDropsMesh ?: return
        val dropShift = (worldClockSec * 18f) % 6f
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, eyeX, eyeY + 3f - dropShift, eyeZ)
        Matrix.rotateM(modelMatrix, 0, Math.toDegrees(yawRad.toDouble()).toFloat(), 0f, 1f, 0f)
        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)
        applyModelAndDraw(shader, mesh, specStrength = 0f, shininess = 4f, alpha = 0.42f, emissive = 0.75f)
    }

    private fun applyModelAndDraw(
        shader: LitShaderProgram,
        mesh: MeshData?,
        specStrength: Float,
        shininess: Float,
        alpha: Float,
        emissive: Float
    ) {
        if (mesh == null) return
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uModelMatrix, 1, false, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrix, 1, false, mvpMatrix, 0)
        GLES20.glUniform1f(shader.uSpecStrength, specStrength)
        GLES20.glUniform1f(shader.uShininess, shininess)
        GLES20.glUniform1f(shader.uAlphaMult, alpha)
        GLES20.glUniform1f(shader.uEmissiveBoost, emissive)
        mesh.draw(shader)
    }

    private fun getVehicleAssets(
        spec: VehicleSpec,
        paintId: String,
        rimId: String,
        racingStripe: Boolean = false,
        aeroStage: Int = 0
    ): VehicleRenderAssets {
        val key = "${spec.id}_${paintId}_${rimId}_${racingStripe}_${aeroStage}"
        return vehicleMeshCache.getOrPut(key) {
            VehicleMeshFactory.buildVehicle(
                style = spec.bodyStyle,
                paint = GameCatalog.paintById(paintId),
                rim = GameCatalog.rimById(rimId),
                racingStripe = racingStripe,
                aeroStage = aeroStage
            )
        }
    }

    private fun buildContactShadowMesh(): MeshData {
        // Soft multi-ring feathered dark shadow oval under each vehicle
        val b = MeshBuilder(160)
        val segs = 16
        val innerRx = 0.92f; val innerRz = 2.15f
        val outerRx = 1.42f; val outerRz = 2.68f
        for (i in 0 until segs) {
            val a0 = i * (2f * PI.toFloat() / segs)
            val a1 = (i + 1) * (2f * PI.toFloat() / segs)
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)

            // Dark inner core
            b.addVertex(0f, 0f, 0f, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.90f)
            b.addVertex(c0 * innerRx, 0f, s0 * innerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.72f)
            b.addVertex(c1 * innerRx, 0f, s1 * innerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.72f)

            // Soft outer penumbra fading to alpha = 0
            b.addVertex(c0 * innerRx, 0f, s0 * innerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.72f)
            b.addVertex(c0 * outerRx, 0f, s0 * outerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.0f)
            b.addVertex(c1 * outerRx, 0f, s1 * outerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.0f)

            b.addVertex(c0 * innerRx, 0f, s0 * innerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.72f)
            b.addVertex(c1 * outerRx, 0f, s1 * outerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.0f)
            b.addVertex(c1 * innerRx, 0f, s1 * innerRz, 0f, 1f, 0f, 0.02f, 0.02f, 0.03f, 0.72f)
        }
        return b.build()
    }

    private fun buildGaragePedestal(): MeshData {
        val b = MeshBuilder(512)
        b.addBox(0f, -0.35f, 0f, 34f, 0.30f, 34f, 0.08f, 0.10f, 0.14f)
        b.addCylinderY(0f, -0.20f, 0f, 3.65f, 3.55f, 0.20f, 32, 0.15f, 0.18f, 0.24f)
        b.addCylinderY(0f, -0.02f, 0f, 3.58f, 3.58f, 0.035f, 32, 0.96f, 0.32f, 0.12f)
        return b.build()
    }

    private fun buildRainStreaksMesh(): MeshData {
        val b = MeshBuilder(400)
        for (i in 0 until 65) {
            val a = ((i * 53) % 360) * (PI.toFloat() / 180f)
            val dist = 2.6f + ((i * 19) % 100) / 10f
            val x = sin(a) * dist
            val z = cos(a) * dist + 4.5f
            val y = ((i * 31) % 60) / 10f - 2f
            b.addBox(x, y, z, 0.018f, 0.65f, 0.018f, 0.78f, 0.86f, 0.96f, 0.7f)
        }
        return b.build()
    }
}
