package com.example.world

import com.example.model.GameCatalog
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

data class RoadSample(
    val s: Float,
    val x: Float,
    val y: Float,
    val z: Float,
    val heading: Float,      // radians, 0 = +Z, +PI/2 = +X
    val grade: Float,        // dy / ds
    val curvature: Float,    // dHeading / ds (rad/m)
    val banking: Float,      // cross-slope radians
    val halfWidth: Float,    // asphalt half-width in meters
    val stageIndex: Int,
    val isTunnel: Boolean,
    val isBridge: Boolean
)

/**
 * Deterministic continuous 24,000-metre 3D mountain spline route divided into 6 connected stages.
 * Pre-sampled at 4-metre intervals for O(1) exact spatial queries, physics ground evaluation,
 * mini-map curve extraction, and seamless 80-metre streaming chunk generation.
 */
object MountainRoute {
    const val TOTAL_LENGTH_M = GameCatalog.TOTAL_ROUTE_LENGTH_M // 24,000 m
    const val SAMPLE_STEP_M = 4f
    const val CHUNK_LENGTH_M = 80f
    const val TOTAL_CHUNKS = (TOTAL_LENGTH_M / CHUNK_LENGTH_M).toInt() // 300 chunks

    private val sampleCount = (TOTAL_LENGTH_M / SAMPLE_STEP_M).toInt() + 1

    private val posX = FloatArray(sampleCount)
    private val posY = FloatArray(sampleCount)
    private val posZ = FloatArray(sampleCount)
    private val headingArr = FloatArray(sampleCount)
    private val gradeArr = FloatArray(sampleCount)
    private val curvatureArr = FloatArray(sampleCount)
    private val bankingArr = FloatArray(sampleCount)
    private val halfWidthArr = FloatArray(sampleCount)
    private val stageArr = IntArray(sampleCount)
    private val tunnelArr = BooleanArray(sampleCount)
    private val bridgeArr = BooleanArray(sampleCount)

    init {
        buildContinuousRoute()
    }

    private fun buildContinuousRoute() {
        var x = 0.0
        var y = 620.0 // Start beside Alpine Lake at 620m altitude
        var z = 0.0
        var heading = 0.0

        for (i in 0 until sampleCount) {
            val s = i * SAMPLE_STEP_M
            val stage = (s / 4000f).toInt().coerceIn(0, 5)
            val kappa = computeCurvature(s, stage)
            val grade = computeGrade(s, stage)
            val isTunnel = checkTunnel(s)
            val isBridge = checkBridge(s) && !isTunnel
            val halfW = computeHalfWidth(s, stage, isTunnel, isBridge)
            val bank = (-kappa * 5.2f).coerceIn(-0.11f, 0.11f)

            posX[i] = x.toFloat()
            posY[i] = y.toFloat()
            posZ[i] = z.toFloat()
            headingArr[i] = heading.toFloat()
            gradeArr[i] = grade
            curvatureArr[i] = kappa
            bankingArr[i] = bank
            halfWidthArr[i] = halfW
            stageArr[i] = stage
            tunnelArr[i] = isTunnel
            bridgeArr[i] = isBridge

            // Advance along tangent using midpoint integration for smooth continuity
            val nextHeading = heading + kappa * SAMPLE_STEP_M
            val midHeading = 0.5 * (heading + nextHeading)
            val horizStep = SAMPLE_STEP_M / sqrt(1.0 + grade * grade)
            x += sin(midHeading) * horizStep
            z += cos(midHeading) * horizStep
            y += grade * horizStep
            heading = nextHeading
        }
    }

    /**
     * Smoothly varying curvature profile tailored to each of the 6 stages.
     * Kept bounded so the route winds dramatically through alpine passes while always progressing forward.
     */
    private fun computeCurvature(s: Float, stage: Int): Float {
        // Straight starting grid for first 140m and clean lighthouse finish straight for last 220m
        val startFade = ((s - 80f) / 100f).coerceIn(0f, 1f)
        val endFade = ((TOTAL_LENGTH_M - 120f - s) / 140f).coerceIn(0f, 1f)
        val envelope = startFade * endFade

        // Base flowing waves keeping general corridor direction bounded
        val macroWave = 0.0022 * sin(s * 0.00145) + 0.0015 * cos(s * 0.0031)

        val stageFeature = when (stage) {
            0 -> { // Stage 01: Alpine Lake — fast flowing lakeside sweepers
                0.0038 * sin(s * 0.0085) + 0.0020 * sin(s * 0.017)
            }
            1 -> { // Stage 02: Forest Valley — rhythmic S-bends and blind apexes
                0.0052 * sin(s * 0.0115) + 0.0035 * cos(s * 0.0235)
            }
            2 -> { // Stage 03: Riverside Village — technical chicanes & tighter bends
                0.0062 * sin(s * 0.014) - 0.0032 * sin(s * 0.029)
            }
            3 -> { // Stage 04: Mountain Tunnel — long tunnel curves + dramatic canyon switchbacks
                if (checkTunnel(s)) {
                    0.0020 * sin(s * 0.009)
                } else {
                    0.0085 * sin(s * 0.016) + 0.0042 * cos(s * 0.031)
                }
            }
            4 -> { // Stage 05: Eagle Mountain — steep alpine hairpins & summit ridge curves
                0.0096 * sin(s * 0.0135) + 0.0052 * sin(s * 0.027)
            }
            else -> { // Stage 06: Sunset Coast — exhilarating coastal cliff sweepers
                0.0056 * sin(s * 0.0095) + 0.0028 * cos(s * 0.019)
            }
        }

        // Prevent road from ever looping back on itself by softly restoring toward general +Z corridor
        return ((macroWave + stageFeature) * envelope).toFloat().coerceIn(-0.0155f, 0.0155f)
    }

    /**
     * Smooth elevation grade profile:
     * Stage 1 (620m) -> Stage 2 climb -> Stage 3 valley dip -> Stage 4 climb -> Stage 5 Eagle Summit (~1120m) -> Stage 6 coastal descent to ~35m ocean cliff!
     */
    private fun computeGrade(s: Float, stage: Int): Float {
        if (s < 100f || s > TOTAL_LENGTH_M - 160f) return 0f
        val baseGrade = when (stage) {
            0 -> 0.010f + 0.018f * sin(s * 0.0045).toFloat()
            1 -> 0.034f + 0.022f * sin(s * 0.006).toFloat()
            2 -> -0.015f + 0.016f * cos(s * 0.007).toFloat()
            3 -> 0.042f + 0.018f * sin(s * 0.005).toFloat()
            4 -> {
                // Climb to Eagle Mountain peak around 18.2 km, then crest downward
                val summitProgress = (s - 16000f) / 4000f
                if (summitProgress < 0.55f) {
                    0.052f + 0.020f * sin(s * 0.008).toFloat()
                } else {
                    -0.058f + 0.018f * sin(s * 0.009).toFloat()
                }
            }
            else -> {
                // Exciting panoramic descent from Eagle cliffs down to coastal lighthouse
                -0.068f + 0.020f * sin(s * 0.0065).toFloat()
            }
        }
        return baseGrade.coerceIn(-0.085f, 0.082f)
    }

    private fun checkTunnel(s: Float): Boolean {
        // Stage 04 — Mountain Tunnel features 3 signature rock-cut illuminated tunnels,
        // plus one short scenic portal in Eagle Mountain
        return (s in 12320f..12960f) ||
            (s in 13520f..14320f) ||
            (s in 14880f..15600f) ||
            (s in 17360f..17760f)
    }

    private fun checkBridge(s: Float): Boolean {
        return (s in 1440f..1680f) ||      // Stage 1: Alpine Lake scenic bridge
            (s in 5920f..6160f) ||          // Stage 2: Forest Valley gorge bridge
            (s in 9840f..10160f) ||         // Stage 3: Riverside Village stone bridge
            (s in 13120f..13360f) ||        // Stage 4: Mountain canyon viaduct
            (s in 21760f..22080f)           // Stage 6: Coastal cliff viaduct
    }

    private fun computeHalfWidth(s: Float, stage: Int, isTunnel: Boolean, isBridge: Boolean): Float {
        if (s < 200f || s > TOTAL_LENGTH_M - 200f) return 6.2f // Wide start grid & finish straight
        if (isTunnel) return 5.2f
        if (isBridge) return 5.3f
        return when (stage) {
            2 -> 4.9f // Narrower authentic Riverside Village road
            3, 4 -> 5.2f
            else -> 5.6f
        }
    }

    fun sampleAt(sInput: Float): RoadSample {
        val clampedS = sInput.coerceIn(0f, TOTAL_LENGTH_M)
        val exactIndex = clampedS / SAMPLE_STEP_M
        val i0 = floor(exactIndex).toInt().coerceIn(0, sampleCount - 2)
        val i1 = i0 + 1
        val t = (exactIndex - i0).coerceIn(0f, 1f)

        val x = lerp(posX[i0], posX[i1], t)
        val y = lerp(posY[i0], posY[i1], t)
        val z = lerp(posZ[i0], posZ[i1], t)
        val h = lerp(headingArr[i0], headingArr[i1], t)
        val g = lerp(gradeArr[i0], gradeArr[i1], t)
        val k = lerp(curvatureArr[i0], curvatureArr[i1], t)
        val b = lerp(bankingArr[i0], bankingArr[i1], t)
        val hw = lerp(halfWidthArr[i0], halfWidthArr[i1], t)
        val nearest = if (t < 0.5f) i0 else i1

        return RoadSample(
            s = clampedS,
            x = x,
            y = y,
            z = z,
            heading = h,
            grade = g,
            curvature = k,
            banking = b,
            halfWidth = hw,
            stageIndex = stageArr[nearest],
            isTunnel = tunnelArr[nearest],
            isBridge = bridgeArr[nearest]
        )
    }

    /**
     * Converts road-relative coordinates (s along spline, lateralOffset right-positive from center)
     * into exact 3D world space coordinates including road banking elevation.
     */
    fun roadToWorld(s: Float, lateralOffset: Float, heightOffset: Float = 0f): FloatArray {
        val sample = sampleAt(s)
        // Right vector perpendicular to heading in XZ plane
        val rightX = cos(sample.heading)
        val rightZ = -sin(sample.heading)
        val wx = sample.x + rightX * lateralOffset
        val wz = sample.z + rightZ * lateralOffset
        val wy = sample.y + sin(sample.banking) * lateralOffset + heightOffset
        return floatArrayOf(wx, wy, wz)
    }

    /**
     * Returns look-ahead maximum curvature over [s, s + lookAheadM] for AI braking and corner cues.
     */
    fun maxAbsCurvatureAhead(s: Float, lookAheadM: Float): Float {
        var maxK = 0f
        var probe = s
        val end = (s + lookAheadM).coerceAtMost(TOTAL_LENGTH_M)
        while (probe <= end) {
            val idx = (probe / SAMPLE_STEP_M).toInt().coerceIn(0, sampleCount - 1)
            val ak = kotlin.math.abs(curvatureArr[idx])
            if (ak > maxK) maxK = ak
            probe += 12f
        }
        return maxK
    }

    /**
     * Extracts normalized 2D route points around the player for the live HUD mini-map,
     * rotated so the player's current travel direction points upward (-Y on screen).
     */
    fun extractMiniMapPoints(
        centerS: Float,
        behindM: Float = 140f,
        aheadM: Float = 760f,
        stepM: Float = 24f
    ): List<Pair<Float, Float>> {
        val origin = sampleAt(centerS)
        val cosH = cos(origin.heading)
        val sinH = sin(origin.heading)
        val pts = ArrayList<Pair<Float, Float>>(40)
        var probe = (centerS - behindM).coerceAtLeast(0f)
        val end = (centerS + aheadM).coerceAtMost(TOTAL_LENGTH_M)
        while (probe <= end) {
            val smp = sampleAt(probe)
            val dx = smp.x - origin.x
            val dz = smp.z - origin.z
            // Local screen-right (+X on canvas) and forward (+Z) relative to origin heading
            val localRight = -(dx * cosH - dz * sinH)
            val localForward = dx * sinH + dz * cosH
            pts.add(localRight to localForward)
            probe += stepM
        }
        return pts
    }

    fun projectPointToMiniMap(centerS: Float, targetS: Float, targetLat: Float): Pair<Float, Float> {
        val origin = sampleAt(centerS)
        val world = roadToWorld(targetS, targetLat)
        val dx = world[0] - origin.x
        val dz = world[2] - origin.z
        val cosH = cos(origin.heading)
        val sinH = sin(origin.heading)
        val localRight = -(dx * cosH - dz * sinH)
        val localForward = dx * sinH + dz * cosH
        return localRight to localForward
    }

    fun normalizeAngle(rad: Float): Float {
        var a = rad
        val twoPi = (2.0 * PI).toFloat()
        while (a > PI) a -= twoPi
        while (a < -PI) a += twoPi
        return a
    }

    fun roadYawPitch(s: Float): Pair<Float, Float> {
        val sample = sampleAt(s)
        val pitch = atan2(sample.grade.toDouble(), 1.0).toFloat()
        return sample.heading to pitch
    }

    data class StageProfileSummary(
        val elevationNormalized: List<Float>,
        val minAltitudeM: Int,
        val maxAltitudeM: Int,
        val sharpCornerCount: Int,
        val hasTunnels: Boolean,
        val hasBridges: Boolean
    )

    fun extractStageProfile(startS: Float, endS: Float, points: Int = 36): StageProfileSummary {
        val clampedStart = startS.coerceIn(0f, TOTAL_LENGTH_M)
        val clampedEnd = endS.coerceIn(clampedStart + 40f, TOTAL_LENGTH_M)
        val step = (clampedEnd - clampedStart) / (points - 1).coerceAtLeast(1)
        val rawAlts = FloatArray(points)
        var minAlt = Float.MAX_VALUE
        var maxAlt = Float.MIN_VALUE
        for (i in 0 until points) {
            val smp = sampleAt(clampedStart + i * step)
            rawAlts[i] = smp.y
            if (smp.y < minAlt) minAlt = smp.y
            if (smp.y > maxAlt) maxAlt = smp.y
        }
        val span = (maxAlt - minAlt).coerceAtLeast(15f)
        val normalized = rawAlts.map { ((it - minAlt) / span).coerceIn(0.05f, 0.95f) }

        var sharpCorners = 0
        var inCorner = false
        var hasTunnels = false
        var hasBridges = false
        var p = clampedStart
        while (p <= clampedEnd) {
            val smp = sampleAt(p)
            if (smp.isTunnel) hasTunnels = true
            if (smp.isBridge) hasBridges = true
            val sharp = kotlin.math.abs(smp.curvature) > 0.0072f
            if (sharp && !inCorner) {
                sharpCorners++
                inCorner = true
            } else if (!sharp) {
                inCorner = false
            }
            p += 24f
        }

        return StageProfileSummary(
            elevationNormalized = normalized,
            minAltitudeM = minAlt.toInt(),
            maxAltitudeM = maxAlt.toInt(),
            sharpCornerCount = sharpCorners,
            hasTunnels = hasTunnels,
            hasBridges = hasBridges
        )
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t
}
