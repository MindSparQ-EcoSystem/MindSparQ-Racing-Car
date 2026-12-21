package com.example.graphics

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Zero-GC pooled 3D Visual Effects engine for MindSparQ Racing:
 * - Persistent 3D Tire Skidmarks stamped onto asphalt during drift, handbrake, or hard ABS braking
 * - Soft radial-feathered volumetric Tire Drift Smoke & Rain Water Spray billowing behind rear wheels
 * - Incandescent Collision Sparks bursting outward with gravity on guardrail/car impacts
 * - Realistic wispy Dark Engine Hood Smoke when vehicle damage exceeds 38%
 *
 * Uses radial-feathered 10-segment circular disc fans (center alpha -> 0.0 at rim) so smoke puffs
 * have silky circular volumetric edges with zero blocky quad artifacts, rendered in a single
 * batched draw call with pre-allocated native FloatBuffers for locked 60 FPS performance.
 */
class EffectsEngine {

    private companion object {
        const val MAX_SKIDS = 160
        const val MAX_PARTICLES = 120
        const val FLOATS_PER_VERTEX = 10
        const val VERTS_PER_QUAD = 6
        const val PUFF_SEGMENTS = 10
        const val VERTS_PER_PUFF = PUFF_SEGMENTS * 3
        const val VERTS_PER_SPARK = 12
    }

    // Precomputed unit circle table for zero-trig-per-vertex circular radial smoke puffs
    private val ringCos = FloatArray(PUFF_SEGMENTS + 1) { i ->
        cos(i * (2.0 * PI / PUFF_SEGMENTS)).toFloat()
    }
    private val ringSin = FloatArray(PUFF_SEGMENTS + 1) { i ->
        sin(i * (2.0 * PI / PUFF_SEGMENTS)).toFloat()
    }

    // Ring buffer for 3D tire skidmark quads
    private val skidX0 = FloatArray(MAX_SKIDS)
    private val skidY0 = FloatArray(MAX_SKIDS)
    private val skidZ0 = FloatArray(MAX_SKIDS)
    private val skidX1 = FloatArray(MAX_SKIDS)
    private val skidY1 = FloatArray(MAX_SKIDS)
    private val skidZ1 = FloatArray(MAX_SKIDS)
    private val skidRx = FloatArray(MAX_SKIDS)
    private val skidRz = FloatArray(MAX_SKIDS)
    private val skidAlpha = FloatArray(MAX_SKIDS)
    private val skidAge = FloatArray(MAX_SKIDS)
    private var skidHead = 0
    private var skidCount = 0

    // Previous rear wheel positions to connect continuous skid ribbons
    private var hasPrevRear = false
    private var prevRLx = 0f; private var prevRLy = 0f; private var prevRLz = 0f
    private var prevRRx = 0f; private var prevRRy = 0f; private var prevRRz = 0f

    // Pooled particle arrays
    private val pActive = BooleanArray(MAX_PARTICLES)
    private val pX = FloatArray(MAX_PARTICLES)
    private val pY = FloatArray(MAX_PARTICLES)
    private val pZ = FloatArray(MAX_PARTICLES)
    private val pVx = FloatArray(MAX_PARTICLES)
    private val pVy = FloatArray(MAX_PARTICLES)
    private val pVz = FloatArray(MAX_PARTICLES)
    private val pSize = FloatArray(MAX_PARTICLES)
    private val pGrow = FloatArray(MAX_PARTICLES)
    private val pLife = FloatArray(MAX_PARTICLES)
    private val pMaxLife = FloatArray(MAX_PARTICLES)
    private val pR = FloatArray(MAX_PARTICLES)
    private val pG = FloatArray(MAX_PARTICLES)
    private val pB = FloatArray(MAX_PARTICLES)
    private val pA = FloatArray(MAX_PARTICLES)
    private val pGravity = FloatArray(MAX_PARTICLES)
    private val pEmissive = BooleanArray(MAX_PARTICLES)
    private var particleCursor = 0

    // Timers for emission cadence
    private var smokeTimer = 0f
    private var hoodSmokeTimer = 0f
    private val rng = Random(1337)

    // Pre-allocated native vertex buffers (zero GC per frame)
    private val skidFloatScratch = FloatArray(MAX_SKIDS * VERTS_PER_QUAD * FLOATS_PER_VERTEX)
    private val skidBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(skidFloatScratch.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val particleFloatScratch = FloatArray(MAX_PARTICLES * VERTS_PER_PUFF * FLOATS_PER_VERTEX)
    private val particleBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(particleFloatScratch.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    private val sparkFloatScratch = FloatArray(MAX_PARTICLES * VERTS_PER_SPARK * FLOATS_PER_VERTEX)
    private val sparkBuffer: FloatBuffer = ByteBuffer
        .allocateDirect(sparkFloatScratch.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()

    fun clear() {
        skidHead = 0
        skidCount = 0
        hasPrevRear = false
        pActive.fill(false)
        smokeTimer = 0f
        hoodSmokeTimer = 0f
    }

    fun emitCollisionSparks(x: Float, y: Float, z: Float, yawRad: Float, intensity: Float, budgetScale: Float) {
        val count = ((12 + intensity * 20f) * budgetScale.coerceIn(0.35f, 1f)).toInt().coerceIn(6, 30)
        val fwdX = sin(yawRad)
        val fwdZ = cos(yawRad)
        for (i in 0 until count) {
            val spreadX = rng.nextFloat() * 10f - 5f
            val spreadZ = rng.nextFloat() * 10f - 5f
            val vy = 2.0f + rng.nextFloat() * 5.8f * (0.6f + intensity)
            val hotWhite = rng.nextFloat() > 0.62f
            spawnParticle(
                x = x + (rng.nextFloat() - 0.5f) * 1.3f,
                y = y + 0.45f + rng.nextFloat() * 0.35f,
                z = z + (rng.nextFloat() - 0.5f) * 1.3f,
                vx = spreadX - fwdX * (2f + rng.nextFloat() * 4f),
                vy = vy,
                vz = spreadZ - fwdZ * (2f + rng.nextFloat() * 4f),
                size = 0.08f + rng.nextFloat() * 0.07f,
                grow = -0.04f,
                life = 0.25f + rng.nextFloat() * 0.35f,
                r = 1.0f,
                g = if (hotWhite) 0.95f else 0.58f + rng.nextFloat() * 0.28f,
                b = if (hotWhite) 0.76f else 0.14f,
                a = 0.98f,
                gravity = -16.5f,
                emissive = true
            )
        }
    }

    fun update(
        dt: Float,
        carX: Float,
        carY: Float,
        carZ: Float,
        carYawRad: Float,
        speedMs: Float,
        halfTrack: Float,
        halfWheelbase: Float,
        slipRatio: Float,
        handbrakeActive: Boolean,
        absActive: Boolean,
        damage: Float,
        isRaining: Boolean,
        budgetScale: Float
    ) {
        val clampedDt = dt.coerceIn(0.001f, 0.05f)
        val fwdX = sin(carYawRad)
        val fwdZ = cos(carYawRad)
        val rightX = cos(carYawRad)
        val rightZ = -sin(carYawRad)

        // Rear wheel ground contact points
        val rlX = carX - fwdX * halfWheelbase + rightX * halfTrack
        val rlY = carY + 0.042f
        val rlZ = carZ - fwdZ * halfWheelbase + rightZ * halfTrack

        val rrX = carX - fwdX * halfWheelbase - rightX * halfTrack
        val rrY = carY + 0.042f
        val rrZ = carZ - fwdZ * halfWheelbase - rightZ * halfTrack

        val absSpeed = kotlin.math.abs(speedMs)
        val leavingSkids = absSpeed > 5.0f && (slipRatio > 0.24f || handbrakeActive || (absActive && absSpeed > 12f))

        if (leavingSkids && hasPrevRear) {
            val dx = rlX - prevRLx
            val dz = rlZ - prevRLz
            val segLenSq = dx * dx + dz * dz
            if (segLenSq > 0.25f && segLenSq < 36f) {
                val intensity = ((slipRatio * 0.85f) + if (handbrakeActive) 0.45f else 0.18f).coerceIn(0.28f, 0.82f)
                val alpha = if (isRaining) intensity * 0.48f else intensity
                pushSkid(prevRLx, prevRLy, prevRLz, rlX, rlY, rlZ, rightX, rightZ, alpha)
                pushSkid(prevRRx, prevRRy, prevRRz, rrX, rrY, rrZ, rightX, rightZ, alpha)
                prevRLx = rlX; prevRLy = rlY; prevRLz = rlZ
                prevRRx = rrX; prevRRy = rrY; prevRRz = rrZ
            } else if (segLenSq >= 36f) {
                prevRLx = rlX; prevRLy = rlY; prevRLz = rlZ
                prevRRx = rrX; prevRRy = rrY; prevRRz = rrZ
            }
        } else {
            prevRLx = rlX; prevRLy = rlY; prevRLz = rlZ
            prevRRx = rrX; prevRRy = rrY; prevRRz = rrZ
            hasPrevRear = leavingSkids
        }

        // Age existing skidmarks gently
        for (i in 0 until skidCount) {
            skidAge[i] += clampedDt
        }

        // Soft Volumetric Tire Drift Smoke or High-Speed Rain Spray
        val scale = budgetScale.coerceIn(0.35f, 1f)
        smokeTimer += clampedDt
        val smokeInterval = if (leavingSkids) 0.042f / scale else 0.072f / scale
        if (smokeTimer >= smokeInterval) {
            if (leavingSkids && absSpeed > 6.5f) {
                smokeTimer = 0f
                val density = if (handbrakeActive) 0.56f else (slipRatio * 0.58f).coerceIn(0.26f, 0.56f)
                val baseGrey = if (isRaining) 0.86f else 0.90f
                for (side in 0..1) {
                    val wx = if (side == 0) rlX else rrX
                    val wz = if (side == 0) rlZ else rrZ
                    spawnParticle(
                        x = wx + (rng.nextFloat() - 0.5f) * 0.22f,
                        y = carY + 0.16f,
                        z = wz + (rng.nextFloat() - 0.5f) * 0.22f,
                        vx = -fwdX * (absSpeed * 0.16f) + (rng.nextFloat() - 0.5f) * 1.1f,
                        vy = 0.65f + rng.nextFloat() * 0.65f,
                        vz = -fwdZ * (absSpeed * 0.16f) + (rng.nextFloat() - 0.5f) * 1.1f,
                        size = 0.28f + rng.nextFloat() * 0.18f,
                        grow = 0.95f,
                        life = 0.58f + rng.nextFloat() * 0.36f,
                        r = baseGrey,
                        g = baseGrey,
                        b = if (isRaining) 0.95f else baseGrey * 0.98f,
                        a = density,
                        gravity = 0.25f,
                        emissive = false
                    )
                }
            } else if (isRaining && absSpeed > 18f) {
                smokeTimer = 0f
                for (side in 0..1) {
                    val wx = if (side == 0) rlX else rrX
                    val wz = if (side == 0) rlZ else rrZ
                    spawnParticle(
                        x = wx,
                        y = carY + 0.18f,
                        z = wz,
                        vx = -fwdX * (absSpeed * 0.26f) + (rng.nextFloat() - 0.5f) * 0.7f,
                        vy = 0.75f + rng.nextFloat() * 0.65f,
                        vz = -fwdZ * (absSpeed * 0.26f) + (rng.nextFloat() - 0.5f) * 0.7f,
                        size = 0.24f + rng.nextFloat() * 0.14f,
                        grow = 0.75f,
                        life = 0.32f + rng.nextFloat() * 0.20f,
                        r = 0.78f,
                        g = 0.86f,
                        b = 0.94f,
                        a = 0.26f,
                        gravity = -1.6f,
                        emissive = false
                    )
                }
            }
        }

        // Wispy Soft Damaged Engine Hood Smoke when damage >= 38%
        if (damage >= 0.38f) {
            hoodSmokeTimer += clampedDt
            val hoodInterval = (0.135f - (damage - 0.38f) * 0.065f).coerceIn(0.068f, 0.135f) / scale
            if (hoodSmokeTimer >= hoodInterval) {
                hoodSmokeTimer = 0f
                val dark = (0.34f - (damage - 0.38f) * 0.20f).coerceIn(0.14f, 0.34f)
                val sideJitter = (rng.nextFloat() - 0.5f) * 0.55f
                val hoodX = carX + fwdX * 1.48f + rightX * sideJitter
                val hoodZ = carZ + fwdZ * 1.48f + rightZ * sideJitter
                spawnParticle(
                    x = hoodX,
                    y = carY + 0.88f,
                    z = hoodZ,
                    vx = -fwdX * (absSpeed * 0.18f + 0.5f) + (rng.nextFloat() - 0.5f) * 0.65f,
                    vy = 0.95f + rng.nextFloat() * 0.55f,
                    vz = -fwdZ * (absSpeed * 0.18f + 0.5f) + (rng.nextFloat() - 0.5f) * 0.65f,
                    size = 0.16f + damage * 0.10f,
                    grow = 0.44f,
                    life = 0.52f + rng.nextFloat() * 0.32f,
                    r = dark,
                    g = dark * 1.02f,
                    b = dark * 1.08f,
                    a = (0.26f + damage * 0.22f).coerceAtMost(0.46f),
                    gravity = 0.22f,
                    emissive = false
                )
            }
        }

        // Step active particles
        for (i in 0 until MAX_PARTICLES) {
            if (!pActive[i]) continue
            pLife[i] += clampedDt
            if (pLife[i] >= pMaxLife[i]) {
                pActive[i] = false
                continue
            }
            pVy[i] += pGravity[i] * clampedDt
            pX[i] += pVx[i] * clampedDt
            pY[i] += pVy[i] * clampedDt
            pZ[i] += pVz[i] * clampedDt
            pSize[i] = (pSize[i] + pGrow[i] * clampedDt).coerceAtLeast(0.03f)
        }
    }

    fun draw(
        shader: LitShaderProgram,
        vpMatrix: FloatArray,
        identityModel: FloatArray,
        camRightX: Float, camRightY: Float, camRightZ: Float,
        camUpX: Float, camUpY: Float, camUpZ: Float
    ) {
        GLES20.glUniformMatrix4fv(shader.uModelMatrix, 1, false, identityModel, 0)
        GLES20.glUniformMatrix4fv(shader.uMvpMatrix, 1, false, vpMatrix, 0)
        GLES20.glUniform1f(shader.uSurfaceMode, 0f)
        GLES20.glUniform1f(shader.uDamageLevel, 0f)
        GLES20.glUniform1f(shader.uSpecStrength, 0.02f)
        GLES20.glUniform1f(shader.uShininess, 8f)
        GLES20.glUniform1f(shader.uAlphaMult, 1f)

        // 1. Draw Tire Skidmarks
        if (skidCount > 0) {
            var ptr = 0
            val halfW = 0.16f
            for (i in 0 until skidCount) {
                val ageFade = (1f - skidAge[i] / 22f).coerceIn(0f, 1f)
                val a = skidAlpha[i] * ageFade
                if (a <= 0.02f) continue

                val rx = skidRx[i] * halfW
                val rz = skidRz[i] * halfW

                val ax = skidX0[i] - rx; val ay = skidY0[i]; val az = skidZ0[i] - rz
                val bx = skidX0[i] + rx; val by = skidY0[i]; val bz = skidZ0[i] + rz
                val cx = skidX1[i] + rx; val cy = skidY1[i]; val cz = skidZ1[i] + rz
                val dx = skidX1[i] - rx; val dy = skidY1[i]; val dz = skidZ1[i] - rz

                ptr = putVert(skidFloatScratch, ptr, ax, ay, az, 0f, 1f, 0f, 0.05f, 0.05f, 0.06f, a)
                ptr = putVert(skidFloatScratch, ptr, dx, dy, dz, 0f, 1f, 0f, 0.05f, 0.05f, 0.06f, a)
                ptr = putVert(skidFloatScratch, ptr, cx, cy, cz, 0f, 1f, 0f, 0.05f, 0.05f, 0.06f, a)

                ptr = putVert(skidFloatScratch, ptr, ax, ay, az, 0f, 1f, 0f, 0.05f, 0.05f, 0.06f, a)
                ptr = putVert(skidFloatScratch, ptr, cx, cy, cz, 0f, 1f, 0f, 0.05f, 0.05f, 0.06f, a)
                ptr = putVert(skidFloatScratch, ptr, bx, by, bz, 0f, 1f, 0f, 0.05f, 0.05f, 0.06f, a)
            }
            if (ptr > 0) {
                GLES20.glDepthMask(false)
                GLES20.glUniform1f(shader.uEmissiveBoost, 0f)
                drawDynamicBuffer(shader, skidBuffer, skidFloatScratch, ptr)
                GLES20.glDepthMask(true)
            }
        }

        // 2. Draw Soft Radial Circular Smoke Puffs & Incandescent Diamond Sparks
        var smokePtr = 0
        var sparkPtr = 0
        for (i in 0 until MAX_PARTICLES) {
            if (!pActive[i]) continue
            val t = (pLife[i] / pMaxLife[i]).coerceIn(0f, 1f)
            // Smooth fade-in on spawn (first 15%) and gentle quadratic fade-out
            val fadeIn = (t / 0.15f).coerceAtMost(1f)
            val fadeOut = (1f - t) * (1f - t * 0.35f)
            val alpha = pA[i] * fadeIn * fadeOut
            if (alpha <= 0.012f) continue

            val s = pSize[i]
            val rx = camRightX * s; val ry = camRightY * s; val rz = camRightZ * s
            val ux = camUpX * s; val uy = camUpY * s; val uz = camUpZ * s

            val cx = pX[i]; val cy = pY[i]; val cz = pZ[i]
            val r = pR[i]; val g = pG[i]; val b = pB[i]

            if (pEmissive[i]) {
                sparkPtr = putSoftDiamond(
                    sparkFloatScratch, sparkPtr,
                    cx, cy, cz,
                    rx * 0.65f, ry * 0.65f, rz * 0.65f,
                    ux * 1.5f, uy * 1.5f, uz * 1.5f,
                    r, g, b, alpha
                )
            } else {
                smokePtr = putRadialSoftPuff(
                    particleFloatScratch, smokePtr,
                    cx, cy, cz,
                    rx, ry, rz,
                    ux, uy, uz,
                    r, g, b, alpha
                )
            }
        }

        if (smokePtr > 0 || sparkPtr > 0) {
            GLES20.glDepthMask(false)
            if (smokePtr > 0) {
                GLES20.glUniform1f(shader.uEmissiveBoost, 0.12f)
                drawDynamicBuffer(shader, particleBuffer, particleFloatScratch, smokePtr)
            }
            if (sparkPtr > 0) {
                GLES20.glUniform1f(shader.uEmissiveBoost, 1.40f)
                drawDynamicBuffer(shader, sparkBuffer, sparkFloatScratch, sparkPtr)
            }
            GLES20.glDepthMask(true)
        }
    }

    private fun pushSkid(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        rx: Float, rz: Float, alpha: Float
    ) {
        val idx = skidHead
        skidX0[idx] = x0; skidY0[idx] = y0; skidZ0[idx] = z0
        skidX1[idx] = x1; skidY1[idx] = y1; skidZ1[idx] = z1
        skidRx[idx] = rx; skidRz[idx] = rz
        skidAlpha[idx] = alpha
        skidAge[idx] = 0f
        skidHead = (skidHead + 1) % MAX_SKIDS
        if (skidCount < MAX_SKIDS) skidCount++
    }

    private fun spawnParticle(
        x: Float, y: Float, z: Float,
        vx: Float, vy: Float, vz: Float,
        size: Float, grow: Float, life: Float,
        r: Float, g: Float, b: Float, a: Float,
        gravity: Float, emissive: Boolean
    ) {
        val idx = particleCursor
        particleCursor = (particleCursor + 1) % MAX_PARTICLES
        pActive[idx] = true
        pX[idx] = x; pY[idx] = y; pZ[idx] = z
        pVx[idx] = vx; pVy[idx] = vy; pVz[idx] = vz
        pSize[idx] = size
        pGrow[idx] = grow
        pLife[idx] = 0f
        pMaxLife[idx] = life
        pR[idx] = r; pG[idx] = g; pB[idx] = b; pA[idx] = a
        pGravity[idx] = gravity
        pEmissive[idx] = emissive
    }

    /**
     * Emits a circular 10-segment feathered radial disc where the center has full [alpha]
     * and the outer circular rim smoothly interpolates to 0.0 alpha — producing soft,
     * volumetric clouds with zero rectangular edges.
     */
    private fun putRadialSoftPuff(
        dst: FloatArray, startPtr: Int,
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        ux: Float, uy: Float, uz: Float,
        r: Float, g: Float, b: Float, alpha: Float
    ): Int {
        var p = startPtr
        for (seg in 0 until PUFF_SEGMENTS) {
            val c0 = ringCos[seg]; val s0 = ringSin[seg]
            val c1 = ringCos[seg + 1]; val s1 = ringSin[seg + 1]

            val x0 = cx + rx * c0 + ux * s0
            val y0 = cy + ry * c0 + uy * s0
            val z0 = cz + rz * c0 + uz * s0

            val x1 = cx + rx * c1 + ux * s1
            val y1 = cy + ry * c1 + uy * s1
            val z1 = cz + rz * c1 + uz * s1

            p = putVert(dst, p, cx, cy, cz, 0f, 1f, 0f, r, g, b, alpha)
            p = putVert(dst, p, x0, y0, z0, 0f, 1f, 0f, r, g, b, 0f)
            p = putVert(dst, p, x1, y1, z1, 0f, 1f, 0f, r, g, b, 0f)
        }
        return p
    }

    /**
     * Emits a 4-triangle radial-feathered incandescent diamond spark streak (bright core -> 0 alpha tips).
     */
    private fun putSoftDiamond(
        dst: FloatArray, startPtr: Int,
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        ux: Float, uy: Float, uz: Float,
        r: Float, g: Float, b: Float, alpha: Float
    ): Int {
        var p = startPtr
        val px0 = cx + rx; val py0 = cy + ry; val pz0 = cz + rz
        val px1 = cx + ux; val py1 = cy + uy; val pz1 = cz + uz
        val px2 = cx - rx; val py2 = cy - ry; val pz2 = cz - rz
        val px3 = cx - ux; val py3 = cy - uy; val pz3 = cz - uz

        p = putVert(dst, p, cx, cy, cz, 0f, 1f, 0f, r, g, b, alpha)
        p = putVert(dst, p, px0, py0, pz0, 0f, 1f, 0f, r, g, b, 0f)
        p = putVert(dst, p, px1, py1, pz1, 0f, 1f, 0f, r, g, b, 0f)

        p = putVert(dst, p, cx, cy, cz, 0f, 1f, 0f, r, g, b, alpha)
        p = putVert(dst, p, px1, py1, pz1, 0f, 1f, 0f, r, g, b, 0f)
        p = putVert(dst, p, px2, py2, pz2, 0f, 1f, 0f, r, g, b, 0f)

        p = putVert(dst, p, cx, cy, cz, 0f, 1f, 0f, r, g, b, alpha)
        p = putVert(dst, p, px2, py2, pz2, 0f, 1f, 0f, r, g, b, 0f)
        p = putVert(dst, p, px3, py3, pz3, 0f, 1f, 0f, r, g, b, 0f)

        p = putVert(dst, p, cx, cy, cz, 0f, 1f, 0f, r, g, b, alpha)
        p = putVert(dst, p, px3, py3, pz3, 0f, 1f, 0f, r, g, b, 0f)
        p = putVert(dst, p, px0, py0, pz0, 0f, 1f, 0f, r, g, b, 0f)
        return p
    }

    private fun putVert(
        dst: FloatArray, ptr: Int,
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float, a: Float
    ): Int {
        dst[ptr] = x; dst[ptr + 1] = y; dst[ptr + 2] = z
        dst[ptr + 3] = nx; dst[ptr + 4] = ny; dst[ptr + 5] = nz
        dst[ptr + 6] = r; dst[ptr + 7] = g; dst[ptr + 8] = b; dst[ptr + 9] = a
        return ptr + FLOATS_PER_VERTEX
    }

    private fun drawDynamicBuffer(shader: LitShaderProgram, fb: FloatBuffer, data: FloatArray, floatCount: Int) {
        val vertCount = floatCount / FLOATS_PER_VERTEX
        if (vertCount <= 0) return
        fb.clear()
        fb.put(data, 0, floatCount)
        val stride = FLOATS_PER_VERTEX * 4

        fb.position(0)
        GLES20.glEnableVertexAttribArray(shader.aPosition)
        GLES20.glVertexAttribPointer(shader.aPosition, 3, GLES20.GL_FLOAT, false, stride, fb)

        fb.position(3)
        GLES20.glEnableVertexAttribArray(shader.aNormal)
        GLES20.glVertexAttribPointer(shader.aNormal, 3, GLES20.GL_FLOAT, false, stride, fb)

        fb.position(6)
        GLES20.glEnableVertexAttribArray(shader.aColor)
        GLES20.glVertexAttribPointer(shader.aColor, 4, GLES20.GL_FLOAT, false, stride, fb)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertCount)
    }
}
