package com.example.graphics

import com.example.world.MountainRoute
import com.example.world.RoadSample
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

data class WorldChunk(
    val chunkIndex: Int,
    val roadSurfaceMesh: MeshData,
    val terrainAndSceneryMesh: MeshData,
    val emissiveLightsMesh: MeshData?
)

/**
 * 80-metre landscape streaming chunk engine for the continuous 24 km mountain route.
 * Streams nearby chunks ahead of the camera and safely evicts distant chunks behind,
 * preserving exact boundary vertices so all 6 stages connect with zero seams or loading screens.
 */
class WorldChunkStreamer {
    private val activeChunks = HashMap<Int, WorldChunk>()
    private var cachedSceneryDensity: Float = -1f

    fun clear() {
        activeChunks.clear()
    }

    fun getActiveChunks(
        centerS: Float,
        chunksBehind: Int,
        chunksAhead: Int,
        sceneryDensity: Float,
        maxNewChunksPerFrame: Int = 2
    ): List<WorldChunk> {
        if (abs(sceneryDensity - cachedSceneryDensity) > 0.05f) {
            activeChunks.clear()
            cachedSceneryDensity = sceneryDensity
        }

        val currentChunk = (centerS / MountainRoute.CHUNK_LENGTH_M).toInt()
            .coerceIn(0, MountainRoute.TOTAL_CHUNKS - 1)
        val minChunk = (currentChunk - chunksBehind).coerceAtLeast(0)
        val maxChunk = (currentChunk + chunksAhead).coerceAtMost(MountainRoute.TOTAL_CHUNKS - 1)

        // Unload distant chunks
        val toRemove = activeChunks.keys.filter { it < minChunk || it > maxChunk }
        for (k in toRemove) {
            activeChunks.remove(k)
        }

        // Prioritize building the chunk under the car and immediately ahead first,
        // capping new chunk builds per frame so GL frames never block SurfaceSyncGroup!
        var builtThisFrame = 0
        val buildOrder = (minChunk..maxChunk).sortedBy { idx ->
            when {
                idx == currentChunk -> 0
                idx > currentChunk -> (idx - currentChunk) * 2 - 1
                else -> (currentChunk - idx) * 2
            }
        }
        for (idx in buildOrder) {
            if (!activeChunks.containsKey(idx) && builtThisFrame < maxNewChunksPerFrame) {
                activeChunks[idx] = buildChunk(idx, sceneryDensity)
                builtThisFrame++
            }
        }

        val result = ArrayList<WorldChunk>(maxChunk - minChunk + 1)
        for (idx in minChunk..maxChunk) {
            activeChunks[idx]?.let { result.add(it) }
        }
        return result
    }

    private fun buildChunk(chunkIndex: Int, sceneryDensity: Float): WorldChunk {
        val startS = chunkIndex * MountainRoute.CHUNK_LENGTH_M
        val endS = (startS + MountainRoute.CHUNK_LENGTH_M).coerceAtMost(MountainRoute.TOTAL_LENGTH_M)
        val segments = 8 // 10-metre road mesh steps per 80m chunk
        val step = (endS - startS) / segments

        val roadMesh = MeshBuilder(512)
        val mesh = MeshBuilder(2600)
        val lights = MeshBuilder(192)
        var hasLights = false

        val samples = Array(segments + 1) { i ->
            MountainRoute.sampleAt(startS + i * step)
        }

        for (i in 0 until segments) {
            val a = samples[i]
            val b = samples[i + 1]
            val stage = a.stageIndex

            // Right vectors
            val arx = cos(a.heading); val arz = -sin(a.heading)
            val brx = cos(b.heading); val brz = -sin(b.heading)

            fun pt(s: RoadSample, rx: Float, rz: Float, lat: Float, dy: Float): FloatArray {
                return floatArrayOf(
                    s.x + rx * lat,
                    s.y + sin(s.banking) * lat + dy,
                    s.z + rz * lat
                )
            }

            // 1. Main asphalt road surface (drawn with procedural asphalt texture & wet puddle reflections)
            val asphaltShade = if (a.isTunnel) 0.14f else if (stage == 2) 0.22f else 0.19f
            val aL = pt(a, arx, arz, -a.halfWidth, 0f)
            val aR = pt(a, arx, arz, a.halfWidth, 0f)
            val bL = pt(b, brx, brz, -b.halfWidth, 0f)
            val bR = pt(b, brx, brz, b.halfWidth, 0f)
            roadMesh.addQuad(
                aL[0], aL[1], aL[2],
                bL[0], bL[1], bL[2],
                bR[0], bR[1], bR[2],
                aR[0], aR[1], aR[2],
                asphaltShade, asphaltShade * 1.02f, asphaltShade * 1.08f
            )

            // 2. Crisp white road edge lines
            val edgeW = 0.22f
            for (side in floatArrayOf(-1f, 1f)) {
                val inner = side * (a.halfWidth - 0.35f)
                val outer = inner + side * edgeW
                val innerB = side * (b.halfWidth - 0.35f)
                val outerB = innerB + side * edgeW
                val p0 = pt(a, arx, arz, if (side < 0) outer else inner, 0.025f)
                val p1 = pt(b, brx, brz, if (side < 0) outerB else innerB, 0.025f)
                val p2 = pt(b, brx, brz, if (side < 0) innerB else outerB, 0.025f)
                val p3 = pt(a, arx, arz, if (side < 0) inner else outer, 0.025f)
                roadMesh.addQuad(p0[0], p0[1], p0[2], p1[0], p1[1], p1[2], p2[0], p2[1], p2[2], p3[0], p3[1], p3[2], 0.90f, 0.92f, 0.94f)
            }

            // 3. Dashed center lane divider (yellow in mountain tunnels, crisp white outdoors)
            if (i % 2 == 0) {
                val c0 = pt(a, arx, arz, -0.10f, 0.03f)
                val c1 = pt(b, brx, brz, -0.10f, 0.03f)
                val c2 = pt(b, brx, brz, 0.10f, 0.03f)
                val c3 = pt(a, arx, arz, 0.10f, 0.03f)
                if (a.isTunnel) {
                    roadMesh.addQuad(c0[0], c0[1], c0[2], c1[0], c1[1], c1[2], c2[0], c2[1], c2[2], c3[0], c3[1], c3[2], 0.98f, 0.78f, 0.18f)
                } else {
                    roadMesh.addQuad(c0[0], c0[1], c0[2], c1[0], c1[1], c1[2], c2[0], c2[1], c2[2], c3[0], c3[1], c3[2], 0.92f, 0.92f, 0.90f)
                }
            }

            // 4. Red/white apex curbs on sharp curves + gravel/cobble shoulders
            val sharpCurve = abs(a.curvature) > 0.0068f
            val shoulderW = 1.65f
            for (side in floatArrayOf(-1f, 1f)) {
                val sInA = side * a.halfWidth
                val sOutA = side * (a.halfWidth + shoulderW)
                val sInB = side * b.halfWidth
                val sOutB = side * (b.halfWidth + shoulderW)
                val p0 = pt(a, arx, arz, if (side < 0) sOutA else sInA, -0.02f)
                val p1 = pt(b, brx, brz, if (side < 0) sOutB else sInB, -0.02f)
                val p2 = pt(b, brx, brz, if (side < 0) sInB else sOutB, 0.01f)
                val p3 = pt(a, arx, arz, if (side < 0) sInA else sOutA, 0.01f)
                val (sr, sg, sb) = when {
                    sharpCurve && (i % 2 == 0) -> Triple(0.86f, 0.18f, 0.16f)
                    sharpCurve -> Triple(0.92f, 0.92f, 0.92f)
                    stage == 2 -> Triple(0.45f, 0.42f, 0.38f) // Village stone shoulder
                    else -> Triple(0.32f, 0.34f, 0.32f)
                }
                roadMesh.addQuad(p0[0], p0[1], p0[2], p1[0], p1[1], p1[2], p2[0], p2[1], p2[2], p3[0], p3[1], p3[2], sr, sg, sb)
            }

            // 5. Steel / Stone Guardrails along road edges
            for (side in floatArrayOf(-1f, 1f)) {
                val railLatA = side * (a.halfWidth + if (a.isBridge || a.isTunnel) 0.25f else 1.45f)
                val railLatB = side * (b.halfWidth + if (b.isBridge || b.isTunnel) 0.25f else 1.45f)
                val railH = if (a.isBridge) 1.05f else 0.72f
                val g0 = pt(a, arx, arz, railLatA, 0.12f)
                val g1 = pt(b, brx, brz, railLatB, 0.12f)
                val g2 = pt(b, brx, brz, railLatB, railH)
                val g3 = pt(a, arx, arz, railLatA, railH)
                val (gr, gg, gb) = if (a.isBridge || stage == 2) {
                    Triple(0.62f, 0.60f, 0.56f) // Stone bridge parapet
                } else {
                    Triple(0.72f, 0.76f, 0.80f) // Metallic alpine guardrail
                }
                if (side > 0) {
                    mesh.addQuad(g0[0], g0[1], g0[2], g1[0], g1[1], g1[2], g2[0], g2[1], g2[2], g3[0], g3[1], g3[2], gr, gg, gb)
                } else {
                    mesh.addQuad(g1[0], g1[1], g1[2], g0[0], g0[1], g0[2], g3[0], g3[1], g3[2], g2[0], g2[1], g2[2], gr, gg, gb)
                }
            }

            // 6. Mountain Tunnel Arch + Overhead Sodium Lights OR Bridge Piers OR Sculpted Terrain
            if (a.isTunnel) {
                addTunnelSegment(mesh, lights, a, b, arx, arz, brx, brz, i % 2 == 0)
                if (i % 2 == 0) hasLights = true
            } else if (a.isBridge) {
                addBridgeUndersideAndPiers(mesh, a, b, arx, arz, brx, brz, i % 3 == 0)
            } else {
                addTerrainSkirts(mesh, a, b, arx, arz, brx, brz, stage)
            }
        }

        // 7. Roadside Scenery & Stage Landmarks (deterministic pseudo-random placement per chunk)
        addChunkScenery(mesh, lights, chunkIndex, samples, sceneryDensity) {
            hasLights = true
        }

        // 8. Special Route Landmarks: Starting Grid Gantry (0 km) & Lighthouse Finish (24 km)
        if (chunkIndex == 0) {
            addGantry(mesh, lights, MountainRoute.sampleAt(28f), isFinish = false)
            hasLights = true
        } else if (chunkIndex == MountainRoute.TOTAL_CHUNKS - 1) {
            addGantry(mesh, lights, MountainRoute.sampleAt(MountainRoute.TOTAL_LENGTH_M - 16f), isFinish = true)
            addLighthouseLandmark(mesh, lights, MountainRoute.sampleAt(MountainRoute.TOTAL_LENGTH_M - 36f))
            hasLights = true
        }

        return WorldChunk(
            chunkIndex = chunkIndex,
            roadSurfaceMesh = roadMesh.build(),
            terrainAndSceneryMesh = mesh.build(),
            emissiveLightsMesh = if (hasLights) lights.build() else null
        )
    }

    private fun addTunnelSegment(
        mesh: MeshBuilder,
        lights: MeshBuilder,
        a: RoadSample,
        b: RoadSample,
        arx: Float, arz: Float,
        brx: Float, brz: Float,
        addLightStrip: Boolean
    ) {
        val archSteps = 6
        val wallHalfW = a.halfWidth + 0.55f
        val wallHalfWB = b.halfWidth + 0.55f
        val ceilingH = 6.2f

        for (k in 0 until archSteps) {
            val t0 = k.toFloat() / archSteps
            val t1 = (k + 1).toFloat() / archSteps
            val ang0 = Math.PI.toFloat() * t0
            val ang1 = Math.PI.toFloat() * t1

            val lat0A = -cos(ang0) * wallHalfW
            val h0A = sin(ang0) * ceilingH
            val lat1A = -cos(ang1) * wallHalfW
            val h1A = sin(ang1) * ceilingH

            val lat0B = -cos(ang0) * wallHalfWB
            val h0B = sin(ang0) * ceilingH
            val lat1B = -cos(ang1) * wallHalfWB
            val h1B = sin(ang1) * ceilingH

            val x0A = a.x + arx * lat0A; val y0A = a.y + h0A; val z0A = a.z + arz * lat0A
            val x1A = a.x + arx * lat1A; val y1A = a.y + h1A; val z1A = a.z + arz * lat1A
            val x0B = b.x + brx * lat0B; val y0B = b.y + h0B; val z0B = b.z + brz * lat0B
            val x1B = b.x + brx * lat1B; val y1B = b.y + h1B; val z1B = b.z + brz * lat1B

            val rock = 0.16f + 0.04f * (k % 2)
            // Inner face visible from inside tunnel
            mesh.addQuad(x0A, y0A, z0A, x1A, y1A, z1A, x1B, y1B, z1B, x0B, y0B, z0B, rock, rock * 0.98f, rock * 0.96f)
            // Outer rock mountain cap over tunnel
            mesh.addQuad(x0A, y0A + 3.5f, z0A, x0B, y0B + 3.5f, z0B, x1B, y1B + 3.5f, z1B, x1A, y1A + 3.5f, z1A, 0.28f, 0.30f, 0.32f)
        }

        if (addLightStrip) {
            val lx0 = a.x; val ly0 = a.y + ceilingH - 0.35f; val lz0 = a.z
            val lx1 = b.x; val ly1 = b.y + ceilingH - 0.35f; val lz1 = b.z
            lights.addQuad(
                lx0 - arx * 0.5f, ly0, lz0 - arz * 0.5f,
                lx0 + arx * 0.5f, ly0, lz0 + arz * 0.5f,
                lx1 + brx * 0.5f, ly1, lz1 + brz * 0.5f,
                lx1 - brx * 0.5f, ly1, lz1 - brz * 0.5f,
                1.0f, 0.78f, 0.35f
            )
        }
    }

    private fun addBridgeUndersideAndPiers(
        mesh: MeshBuilder,
        a: RoadSample,
        b: RoadSample,
        arx: Float, arz: Float,
        brx: Float, brz: Float,
        addPier: Boolean
    ) {
        val deckW = a.halfWidth + 0.45f
        val deckWB = b.halfWidth + 0.45f
        // Side concrete girders
        for (side in floatArrayOf(-1f, 1f)) {
            val x0 = a.x + arx * side * deckW; val z0 = a.z + arz * side * deckW
            val x1 = b.x + brx * side * deckWB; val z1 = b.z + brz * side * deckWB
            mesh.addQuad(
                x0, a.y - 1.6f, z0,
                x1, b.y - 1.6f, z1,
                x1, b.y + 0.1f, z1,
                x0, a.y + 0.1f, z0,
                0.56f, 0.56f, 0.54f
            )
        }
        if (addPier) {
            mesh.addCylinderY(a.x, a.y - 24f, a.z, 1.5f, 1.2f, 23.5f, 6, 0.50f, 0.50f, 0.48f)
        }
        // Water plane below the bridge
        val wy = a.y - 14f
        val waterW = 75f
        mesh.addQuad(
            a.x - arx * waterW, wy, a.z - arz * waterW,
            b.x - brx * waterW, wy, b.z - brz * waterW,
            b.x + brx * waterW, wy, b.z + brz * waterW,
            a.x + arx * waterW, wy, a.z + arz * waterW,
            0.09f, 0.36f, 0.56f
        )
    }

    private fun addTerrainSkirts(
        mesh: MeshBuilder,
        a: RoadSample,
        b: RoadSample,
        arx: Float, arz: Float,
        brx: Float, brz: Float,
        stage: Int
    ) {
        // Stage-tuned ground & mountain color palettes
        val (leftR, leftG, leftB) = when (stage) {
            0 -> Triple(0.24f, 0.44f, 0.25f) // Alpine meadow
            1 -> Triple(0.16f, 0.34f, 0.17f) // Deep pine forest floor
            2 -> Triple(0.32f, 0.44f, 0.24f) // Village green hillside
            3 -> Triple(0.34f, 0.35f, 0.37f) // Alpine granite canyon
            4 -> Triple(0.42f, 0.40f, 0.39f) // High altitude rock ridge
            else -> Triple(0.56f, 0.46f, 0.34f) // Warm coastal sandstone cliff
        }
        val (peakR, peakG, peakB) = when (stage) {
            0 -> Triple(0.84f, 0.88f, 0.94f) // Snow-capped alpine peaks
            1 -> Triple(0.22f, 0.36f, 0.25f) // Forested mountain walls
            2 -> Triple(0.40f, 0.48f, 0.36f) // Rolling terraced hills
            3 -> Triple(0.38f, 0.40f, 0.44f) // Sheer gray cliffs
            4 -> Triple(0.76f, 0.79f, 0.84f) // Snow-dusted Eagle peak
            else -> Triple(0.46f, 0.40f, 0.33f) // Coastal bluff
        }

        // Left side terrain: Alpine Lake (Stage 0) or Sunset Coast Ocean (Stage 5) drops down to shimmering water!
        val leftInnerA = a.halfWidth + 1.6f
        val leftInnerB = b.halfWidth + 1.6f
        val leftDrop = when (stage) {
            0 -> -8.5f
            4 -> -26f
            5 -> -22f
            else -> 7.5f + 4.0f * sin(a.s * 0.018f)
        }
        val leftDropB = when (stage) {
            0 -> -8.5f
            4 -> -26f
            5 -> -22f
            else -> 7.5f + 4.0f * sin(b.s * 0.018f)
        }

        mesh.addQuad(
            a.x - arx * 38f, a.y + leftDrop, a.z - arz * 38f,
            b.x - brx * 38f, b.y + leftDropB, b.z - brz * 38f,
            b.x - brx * leftInnerB, b.y - 0.1f, b.z - brz * leftInnerB,
            a.x - arx * leftInnerA, a.y - 0.1f, a.z - arz * leftInnerA,
            leftR, leftG, leftB
        )

        // Lake (Stage 0) or Ocean (Stage 5) wide reflective water surface on the left
        if (stage == 0 || stage == 5) {
            val waterY = a.y + (if (stage == 0) -7.2f else -19.5f)
            val waterYB = b.y + (if (stage == 0) -7.2f else -19.5f)
            val (wr, wg, wb) = if (stage == 0) Triple(0.08f, 0.46f, 0.62f) else Triple(0.06f, 0.30f, 0.56f)
            mesh.addQuad(
                a.x - arx * 210f, waterY, a.z - arz * 210f,
                b.x - brx * 210f, waterYB, b.z - brz * 210f,
                b.x - brx * 24f, waterYB, b.z - brz * 24f,
                a.x - arx * 24f, waterY, a.z - arz * 24f,
                wr, wg, wb
            )
        } else {
            // Left outer rising mountain ridge
            val hA = 26f + 16f * abs(sin(a.s * 0.011f))
            val hB = 26f + 16f * abs(sin(b.s * 0.011f))
            mesh.addQuad(
                a.x - arx * 115f, a.y + hA, a.z - arz * 115f,
                b.x - brx * 115f, b.y + hB, b.z - brz * 115f,
                b.x - brx * 38f, b.y + leftDropB, b.z - brz * 38f,
                a.x - arx * 38f, a.y + leftDrop, a.z - arz * 38f,
                peakR, peakG, peakB
            )
        }

        // Right side terrain: dramatic ascending alpine cliffs & snow peaks
        val rightInnerA = a.halfWidth + 1.6f
        val rightInnerB = b.halfWidth + 1.6f
        val midRiseA = 11f + 5f * cos(a.s * 0.016f)
        val midRiseB = 11f + 5f * cos(b.s * 0.016f)

        mesh.addQuad(
            a.x + arx * rightInnerA, a.y - 0.1f, a.z + arz * rightInnerA,
            b.x + brx * rightInnerB, b.y - 0.1f, b.z + brz * rightInnerB,
            b.x + brx * 38f, b.y + midRiseB, b.z + brz * 38f,
            a.x + arx * 38f, a.y + midRiseA, a.z + arz * 38f,
            leftR * 0.92f, leftG * 0.92f, leftB * 0.92f
        )

        val peakRiseA = 46f + 24f * abs(sin(a.s * 0.009f + 1.1f))
        val peakRiseB = 46f + 24f * abs(sin(b.s * 0.009f + 1.1f))
        mesh.addQuad(
            a.x + arx * 38f, a.y + midRiseA, a.z + arz * 38f,
            b.x + brx * 38f, b.y + midRiseB, b.z + brz * 38f,
            b.x + brx * 135f, b.y + peakRiseB, b.z + brz * 135f,
            a.x + arx * 135f, a.y + peakRiseA, a.z + arz * 135f,
            peakR, peakG, peakB
        )
    }

    private fun addChunkScenery(
        mesh: MeshBuilder,
        lights: MeshBuilder,
        chunkIndex: Int,
        samples: Array<RoadSample>,
        sceneryDensity: Float,
        markHasLights: () -> Unit
    ) {
        val midSample = samples[samples.size / 2]
        if (midSample.isTunnel || midSample.isBridge) return
        val stage = midSample.stageIndex

        // Distance marker sign every 500m (roughly every 6 chunks)
        if (chunkIndex > 0 && chunkIndex % 6 == 0) {
            val s0 = samples[0]
            val rx = cos(s0.heading); val rz = -sin(s0.heading)
            val px = s0.x + rx * (s0.halfWidth + 2.2f)
            val pz = s0.z + rz * (s0.halfWidth + 2.2f)
            mesh.addBox(px, s0.y + 1.1f, pz, 0.14f, 2.2f, 0.14f, 0.72f, 0.74f, 0.78f)
            mesh.addRotatedBox(px, s0.y + 1.7f, pz, 1.1f, 0.55f, 0.12f, s0.heading, 0.12f, 0.45f, 0.85f)
        }

        val itemCount = (when (stage) {
            1 -> 14 // Dense Forest Valley
            0 -> 9  // Alpine Lake pines
            2 -> 8  // Riverside Village chalets + trees
            3 -> 6  // Rocky canyon boulders
            4 -> 5  // Eagle Mountain pylons / observatory
            else -> 7 // Coastal villas & cypresses
        } * sceneryDensity).toInt().coerceAtLeast(2)

        for (k in 0 until itemCount) {
            val sample = samples[k % (samples.size - 1)]
            if (sample.isTunnel || sample.isBridge) continue
            val hash = ((chunkIndex * 73 + k * 37) and 0xFF) / 255f
            val rx = cos(sample.heading)
            val rz = -sin(sample.heading)

            // Side selection (avoid placing trees into the lake/ocean on stages 0 & 5)
            val side = if ((stage == 0 || stage == 5) && hash < 0.78f) 1f else if (k % 2 == 0) 1f else -1f
            val distOut = sample.halfWidth + 4.5f + hash * 19f
            val wx = sample.x + rx * side * distOut
            val wz = sample.z + rz * side * distOut
            val wy = sample.y + (if (side > 0) (distOut - sample.halfWidth) * 0.25f else -0.8f)

            when (stage) {
                0, 1 -> {
                    // Multi-tier Alpine evergreen pine tree
                    val scale = 0.85f + hash * 0.75f
                    addPineTree(mesh, wx, wy, wz, scale)
                }
                2 -> {
                    if (k % 2 == 0) {
                        // Riverside Village traditional chalet with terracotta roof & glowing window
                        addVillageChalet(mesh, lights, wx, wy, wz, sample.heading, 0.85f + hash * 0.45f)
                        markHasLights()
                    } else {
                        addPineTree(mesh, wx, wy, wz, 0.8f + hash * 0.5f)
                    }
                }
                3 -> {
                    // Alpine canyon rock formation
                    val size = 2.6f + hash * 4.5f
                    mesh.addCone(wx, wy - 1f, wz, size, size * 1.4f, 5, 0.36f, 0.38f, 0.42f)
                }
                4 -> {
                    if (k == 0 && chunkIndex % 2 == 0) {
                        // Eagle Mountain Cable Car Pylon
                        mesh.addBox(wx, wy + 7f, wz, 1.1f, 14f, 1.1f, 0.58f, 0.62f, 0.68f)
                        mesh.addRotatedBox(wx, wy + 13.4f, wz, 6.2f, 0.6f, 0.6f, sample.heading, 0.88f, 0.28f, 0.16f)
                    } else {
                        mesh.addCone(wx, wy - 1f, wz, 3.2f, 5.2f, 5, 0.52f, 0.54f, 0.58f)
                    }
                }
                else -> {
                    if (k % 3 == 0 && side > 0) {
                        // Coastal whitewashed villa
                        addVillageChalet(mesh, lights, wx, wy, wz, sample.heading, 0.9f, coastal = true)
                        markHasLights()
                    } else {
                        // Slender Mediterranean cypress
                        mesh.addCylinderY(wx, wy, wz, 0.25f, 0.18f, 1.6f, 5, 0.34f, 0.24f, 0.16f)
                        mesh.addCone(wx, wy + 1.4f, wz, 1.2f, 6.8f, 6, 0.14f, 0.34f, 0.20f)
                    }
                }
            }
        }

        // Eagle Mountain Summit Observatory landmark around 18.2 km (chunk 227)
        if (chunkIndex == 227) {
            val s0 = samples[4]
            val rx = cos(s0.heading); val rz = -sin(s0.heading)
            val ox = s0.x + rx * 28f
            val oz = s0.z + rz * 28f
            val oy = s0.y + 6f
            mesh.addCylinderY(ox, oy, oz, 8.5f, 8.5f, 7.5f, 10, 0.86f, 0.88f, 0.92f)
            mesh.addCone(ox, oy + 7.5f, oz, 8.8f, 6.5f, 10, 0.92f, 0.94f, 0.98f)
        }
    }

    private fun addPineTree(mesh: MeshBuilder, x: Float, y: Float, z: Float, scale: Float) {
        mesh.addCylinderY(x, y, z, 0.32f * scale, 0.22f * scale, 2.2f * scale, 5, 0.34f, 0.23f, 0.14f)
        mesh.addCone(x, y + 1.8f * scale, z, 2.5f * scale, 4.2f * scale, 6, 0.11f, 0.31f, 0.16f)
        mesh.addCone(x, y + 4.3f * scale, z, 1.9f * scale, 3.8f * scale, 6, 0.14f, 0.37f, 0.19f)
        mesh.addCone(x, y + 6.6f * scale, z, 1.2f * scale, 3.0f * scale, 6, 0.18f, 0.42f, 0.23f)
    }

    private fun addVillageChalet(
        mesh: MeshBuilder,
        lights: MeshBuilder,
        x: Float, y: Float, z: Float,
        yawRad: Float,
        scale: Float,
        coastal: Boolean = false
    ) {
        val w = 6.2f * scale
        val h = 4.6f * scale
        val d = 5.4f * scale
        val (wr, wg, wb) = if (coastal) Triple(0.92f, 0.90f, 0.86f) else Triple(0.84f, 0.78f, 0.68f)
        val (rr, rg, rb) = if (coastal) Triple(0.76f, 0.32f, 0.20f) else Triple(0.58f, 0.24f, 0.18f)
        mesh.addRotatedBox(x, y, z, w, h, d, yawRad, wr, wg, wb)
        // Roof
        mesh.addCone(x, y + h, z, w * 0.74f, 2.8f * scale, 4, rr, rg, rb)
        // Warm glowing cottage window facing road
        lights.addRotatedBox(x, y + h * 0.45f, z, w * 0.38f, h * 0.22f, d + 0.12f, yawRad, 1.0f, 0.82f, 0.45f)
    }

    private fun addGantry(
        mesh: MeshBuilder,
        lights: MeshBuilder,
        sample: RoadSample,
        isFinish: Boolean
    ) {
        val rx = cos(sample.heading)
        val rz = -sin(sample.heading)
        val span = sample.halfWidth + 1.4f
        val lx = sample.x - rx * span; val lz = sample.z - rz * span
        val rxp = sample.x + rx * span; val rzp = sample.z + rz * span

        // Left & right steel towers
        mesh.addBox(lx, sample.y + 3.8f, lz, 0.8f, 7.6f, 0.8f, 0.22f, 0.26f, 0.32f)
        mesh.addBox(rxp, sample.y + 3.8f, rzp, 0.8f, 7.6f, 0.8f, 0.22f, 0.26f, 0.32f)
        // Overhead MindSparQ motorsport banner truss
        val (br, bg, bb) = if (isFinish) Triple(0.96f, 0.96f, 0.96f) else Triple(1.0f, 0.30f, 0.10f)
        mesh.addRotatedBox(sample.x, sample.y + 6.4f, sample.z, span * 2.15f, 1.35f, 0.9f, sample.heading, 0.10f, 0.13f, 0.19f)
        lights.addRotatedBox(sample.x, sample.y + 6.6f, sample.z, span * 1.95f, 0.55f, 1.02f, sample.heading, br, bg, bb)
    }

    private fun addLighthouseLandmark(
        mesh: MeshBuilder,
        lights: MeshBuilder,
        sample: RoadSample
    ) {
        val rx = cos(sample.heading)
        val rz = -sin(sample.heading)
        val x = sample.x + rx * (sample.halfWidth + 14f)
        val z = sample.z + rz * (sample.halfWidth + 14f)
        val y = sample.y - 1f
        // Iconic red-and-white striped coastal finish lighthouse
        mesh.addCylinderY(x, y, z, 3.6f, 3.2f, 6f, 10, 0.94f, 0.94f, 0.96f)
        mesh.addCylinderY(x, y + 6f, z, 3.2f, 2.8f, 6f, 10, 0.88f, 0.18f, 0.14f)
        mesh.addCylinderY(x, y + 12f, z, 2.8f, 2.4f, 6f, 10, 0.94f, 0.94f, 0.96f)
        mesh.addCylinderY(x, y + 18f, z, 2.4f, 2.1f, 5f, 10, 0.88f, 0.18f, 0.14f)
        // Lantern room glowing beacon
        lights.addCylinderY(x, y + 23f, z, 2.0f, 2.0f, 3.2f, 10, 1.0f, 0.92f, 0.58f)
        mesh.addCone(x, y + 26.2f, z, 2.5f, 3.0f, 10, 0.18f, 0.22f, 0.28f)
    }
}
