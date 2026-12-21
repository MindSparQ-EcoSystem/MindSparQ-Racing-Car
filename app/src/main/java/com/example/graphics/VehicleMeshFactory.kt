package com.example.graphics

import com.example.model.PaintFinish
import com.example.model.RimFinish
import com.example.model.VehicleBodyStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

data class VehicleRenderAssets(
    val bodyMesh: MeshData,
    val glassAndTrimMesh: MeshData,
    val headlightMesh: MeshData,
    val brakeLightMesh: MeshData,
    val wheelMesh: MeshData,
    val cockpitDashMesh: MeshData,
    val steeringWheelMesh: MeshData,
    val crackedGlassMesh: MeshData,
    val damageOverlayMesh: MeshData,
    val cockpitCracksMesh: MeshData
)

/**
 * Generates high-craft multi-part 3D meshes for the three original MindSparQ sports cars,
 * complete with sculpted fenders, aerodynamic splitters/wings, independent 3D wheels with
 * spokes, headlights, glowing brake lights, and a 3D animated cockpit interior.
 */
object VehicleMeshFactory {

    fun buildVehicle(
        style: VehicleBodyStyle,
        paint: PaintFinish,
        rim: RimFinish,
        racingStripe: Boolean = false,
        aeroStage: Int = 0
    ): VehicleRenderAssets {
        val body = MeshBuilder(1024)
        val trim = MeshBuilder(768)
        val headlights = MeshBuilder(128)
        val brakeLights = MeshBuilder(128)

        val pr = paint.r
        val pg = paint.g
        val pb = paint.b

        when (style) {
            VehicleBodyStyle.COUPE_S6 -> {
                // MindSparQ S6: Balanced modern alpine sports coupe
                body.addBox(0f, 0.56f, 0.05f, 1.88f, 0.44f, 4.42f, pr, pg, pb)
                // Sculpted hood taper
                body.addTaperedBox(0f, 0.72f, 0.88f, 1.28f, 1.84f, 1.85f, 1.56f, 1.35f, -0.18f, pr, pg, pb)
                // Rear deck & muscular haunches
                body.addTaperedBox(0f, 0.74f, 0.94f, -1.45f, 1.90f, 1.35f, 1.62f, 1.05f, 0.08f, pr, pg, pb)
                // Roofline
                body.addTaperedBox(0f, 1.24f, 1.34f, -0.22f, 1.30f, 1.62f, 1.18f, 1.32f, -0.05f, pr * 0.96f, pg * 0.96f, pb * 0.96f)
                // Side skirts & front splitter (carbon fiber)
                trim.addBox(0f, 0.28f, 0.05f, 1.92f, 0.12f, 4.46f, 0.10f, 0.11f, 0.14f)
                trim.addBox(0f, 0.27f, 2.28f, 1.88f, 0.08f, 0.24f, 0.12f, 0.13f, 0.16f)
                // Rear carbon lip spoiler + diffuser
                trim.addBox(0f, 0.98f, -2.06f, 1.54f, 0.07f, 0.22f, 0.10f, 0.11f, 0.14f)
                trim.addBox(0f, 0.34f, -2.18f, 1.50f, 0.20f, 0.14f, 0.09f, 0.10f, 0.12f)
                // Front grille & side vents
                trim.addBox(0f, 0.48f, 2.27f, 1.18f, 0.24f, 0.06f, 0.06f, 0.07f, 0.09f)
                // Tinted glass greenhouse
                trim.addTaperedBox(0f, 0.84f, 1.26f, -0.16f, 1.62f, 2.28f, 1.28f, 1.56f, -0.08f, 0.10f, 0.15f, 0.22f, 0.92f)
                // Side mirrors
                body.addBox(-0.98f, 0.92f, 0.42f, 0.20f, 0.11f, 0.16f, pr, pg, pb)
                body.addBox(0.98f, 0.92f, 0.42f, 0.20f, 0.11f, 0.16f, pr, pg, pb)
                // Headlights & Tail light bar
                headlights.addBox(-0.66f, 0.68f, 2.26f, 0.36f, 0.11f, 0.08f, 1.0f, 0.98f, 0.88f)
                headlights.addBox(0.66f, 0.68f, 2.26f, 0.36f, 0.11f, 0.08f, 1.0f, 0.98f, 0.88f)
                brakeLights.addBox(-0.64f, 0.72f, -2.18f, 0.44f, 0.10f, 0.08f, 1.0f, 0.12f, 0.10f)
                brakeLights.addBox(0.64f, 0.72f, -2.18f, 0.44f, 0.10f, 0.08f, 1.0f, 0.12f, 0.10f)
                brakeLights.addBox(0f, 0.72f, -2.18f, 0.76f, 0.05f, 0.06f, 0.95f, 0.08f, 0.08f)
            }

            VehicleBodyStyle.SUPERCAR_V10 -> {
                // MindSparQ V10: Low-slung wide mid-engine hypercar with GT wing & aero tunnels
                body.addBox(0f, 0.48f, 0.02f, 2.02f, 0.38f, 4.54f, pr, pg, pb)
                // Razor-low front wedge nose
                body.addTaperedBox(0f, 0.56f, 0.78f, 1.38f, 1.98f, 1.75f, 1.62f, 1.15f, -0.26f, pr, pg, pb)
                // Wide rear mid-engine fenders
                body.addTaperedBox(0f, 0.62f, 0.88f, -1.25f, 2.04f, 1.95f, 1.78f, 1.55f, 0.10f, pr, pg, pb)
                // Carbon roof scoop & low canopy
                trim.addTaperedBox(0f, 0.76f, 1.16f, 0.05f, 1.66f, 2.15f, 1.22f, 1.30f, -0.10f, 0.09f, 0.13f, 0.19f, 0.92f)
                body.addTaperedBox(0f, 1.14f, 1.22f, -0.05f, 1.24f, 1.32f, 1.12f, 1.10f, 0f, pr * 0.95f, pg * 0.95f, pb * 0.95f)
                // Louvered dark engine deck cover
                trim.addTaperedBox(0f, 0.86f, 0.94f, -1.22f, 1.12f, 1.35f, 0.96f, 1.15f, 0.06f, 0.08f, 0.09f, 0.11f)
                // Aggressive aero splitter, side intakes & highswan GT rear wing
                trim.addBox(0f, 0.24f, 0.04f, 2.06f, 0.10f, 4.62f, 0.08f, 0.09f, 0.11f)
                trim.addBox(-0.98f, 0.56f, -0.52f, 0.16f, 0.30f, 0.95f, 0.07f, 0.08f, 0.10f)
                trim.addBox(0.98f, 0.56f, -0.52f, 0.16f, 0.30f, 0.95f, 0.07f, 0.08f, 0.10f)
                // GT Wing struts & airfoil
                trim.addBox(-0.56f, 1.00f, -2.02f, 0.07f, 0.34f, 0.22f, 0.10f, 0.11f, 0.14f)
                trim.addBox(0.56f, 1.00f, -2.02f, 0.07f, 0.34f, 0.22f, 0.10f, 0.11f, 0.14f)
                trim.addBox(0f, 1.18f, -2.06f, 1.96f, 0.07f, 0.34f, 0.11f, 0.12f, 0.15f)
                body.addBox(-0.98f, 1.14f, -2.06f, 0.06f, 0.24f, 0.38f, pr, pg, pb)
                body.addBox(0.98f, 1.14f, -2.06f, 0.06f, 0.24f, 0.38f, pr, pg, pb)
                // Diffuser & quad exhausts
                trim.addBox(0f, 0.32f, -2.26f, 1.72f, 0.22f, 0.16f, 0.08f, 0.09f, 0.11f)
                // Sharp LED DRLs & dual wide tail blades
                headlights.addBox(-0.74f, 0.62f, 2.28f, 0.40f, 0.09f, 0.10f, 1.0f, 0.99f, 0.92f)
                headlights.addBox(0.74f, 0.62f, 2.28f, 0.40f, 0.09f, 0.10f, 1.0f, 0.99f, 0.92f)
                brakeLights.addBox(-0.70f, 0.68f, -2.27f, 0.52f, 0.09f, 0.08f, 1.0f, 0.10f, 0.08f)
                brakeLights.addBox(0.70f, 0.68f, -2.27f, 0.52f, 0.09f, 0.08f, 1.0f, 0.10f, 0.08f)
            }

            VehicleBodyStyle.CLASSIC_GT -> {
                // MindSparQ Classic: Lightweight vintage alpine GT with long sculpted bonnet
                body.addBox(0f, 0.56f, 0.0f, 1.74f, 0.42f, 4.18f, pr, pg, pb)
                // Long classic bonnet
                body.addTaperedBox(0f, 0.72f, 0.88f, 1.08f, 1.70f, 1.98f, 1.44f, 1.65f, -0.10f, pr, pg, pb)
                // Sloping fastback rear
                body.addTaperedBox(0f, 0.74f, 0.92f, -1.32f, 1.72f, 1.35f, 1.38f, 0.95f, 0.16f, pr, pg, pb)
                // Retro tall glasshouse
                trim.addTaperedBox(0f, 0.86f, 1.30f, -0.32f, 1.48f, 1.96f, 1.18f, 1.36f, -0.05f, 0.12f, 0.18f, 0.25f, 0.90f)
                body.addTaperedBox(0f, 1.28f, 1.36f, -0.35f, 1.20f, 1.38f, 1.10f, 1.16f, 0f, pr * 0.96f, pg * 0.96f, pb * 0.96f)
                // Chrome bumpers & classic trim strips
                trim.addBox(0f, 0.42f, 2.13f, 1.68f, 0.11f, 0.14f, 0.84f, 0.87f, 0.90f)
                trim.addBox(0f, 0.44f, -2.12f, 1.66f, 0.11f, 0.14f, 0.84f, 0.87f, 0.90f)
                trim.addBox(0f, 0.28f, 0.0f, 1.76f, 0.10f, 4.08f, 0.13f, 0.14f, 0.16f)
                // Classic round-feel dual headlamps & vintage rear lamps
                headlights.addBox(-0.62f, 0.68f, 2.11f, 0.24f, 0.20f, 0.08f, 1.0f, 0.94f, 0.76f)
                headlights.addBox(0.62f, 0.68f, 2.11f, 0.24f, 0.20f, 0.08f, 1.0f, 0.94f, 0.76f)
                brakeLights.addBox(-0.60f, 0.68f, -2.11f, 0.30f, 0.14f, 0.08f, 1.0f, 0.14f, 0.10f)
                brakeLights.addBox(0.60f, 0.68f, -2.11f, 0.30f, 0.14f, 0.08f, 1.0f, 0.14f, 0.10f)
            }
        }

        // Optional Motorsport Twin Racing Stripes Livery
        if (racingStripe) {
            val isLightPaint = paint.id == "glacier_pearl" || paint.id == "sunburst_ochre"
            val sr = if (isLightPaint) 0.10f else 0.96f
            val sg = if (isLightPaint) 0.12f else 0.96f
            val sb = if (isLightPaint) 0.16f else 0.98f
            val hoodY = if (style == VehicleBodyStyle.SUPERCAR_V10) 0.80f else 0.89f
            val roofY = if (style == VehicleBodyStyle.SUPERCAR_V10) 1.23f else 1.36f
            for (sx in floatArrayOf(-0.20f, 0.20f)) {
                body.addBox(sx, hoodY, 1.25f, 0.16f, 0.03f, 1.48f, sr, sg, sb)
                body.addBox(sx, roofY, -0.22f, 0.16f, 0.03f, 1.18f, sr, sg, sb)
                body.addBox(sx, 0.95f, -1.55f, 0.16f, 0.03f, 0.90f, sr, sg, sb)
            }
        }

        // Visible Aero & Carbon Weight Kit upgrade (Stage 2+ adds track GT wing & front aero canards)
        if (aeroStage >= 2) {
            // Extended front carbon splitter blade
            trim.addBox(0f, 0.25f, 2.34f, 1.98f, 0.06f, 0.28f, 0.08f, 0.09f, 0.12f)
            if (style != VehicleBodyStyle.SUPERCAR_V10) {
                // High-downforce carbon GT rear wing for S6 & Classic
                trim.addBox(-0.54f, 1.08f, -2.02f, 0.06f, 0.32f, 0.20f, 0.09f, 0.10f, 0.13f)
                trim.addBox(0.54f, 1.08f, -2.02f, 0.06f, 0.32f, 0.20f, 0.09f, 0.10f, 0.13f)
                trim.addBox(0f, 1.25f, -2.05f, 1.84f, 0.06f, 0.30f, 0.10f, 0.11f, 0.14f)
                body.addBox(-0.92f, 1.22f, -2.05f, 0.05f, 0.20f, 0.34f, pr, pg, pb)
                body.addBox(0.92f, 1.22f, -2.05f, 0.05f, 0.20f, 0.34f, pr, pg, pb)
            } else {
                // Extra carbon roof air-scoop & side dive planes on V10
                trim.addBox(0f, 1.26f, -0.35f, 0.36f, 0.10f, 0.65f, 0.08f, 0.09f, 0.11f)
            }
        }

        // Build independent 3D Wheel + Alloy Rim + 5-spoke accent (makes spinning clearly visible!)
        val wheelBuilder = MeshBuilder(512)
        wheelBuilder.addCylinderX(0f, 0f, 0f, 0.34f, 0.27f, 14, 0.11f, 0.12f, 0.14f)
        wheelBuilder.addCylinderX(0f, 0f, 0f, 0.23f, 0.285f, 12, rim.r, rim.g, rim.b)
        // Center hub & 5 spokes
        wheelBuilder.addCylinderX(0f, 0f, 0f, 0.07f, 0.30f, 8, 0.15f, 0.16f, 0.20f)
        for (k in 0 until 5) {
            val ang = k * (2f * PI.toFloat() / 5f)
            val cy = cos(ang) * 0.13f
            val cz = sin(ang) * 0.13f
            wheelBuilder.addBox(0f, cy, cz, 0.295f, 0.045f, 0.045f, rim.r * 0.65f, rim.g * 0.65f, rim.b * 0.65f)
        }

        // Build 3D Cockpit interior (dash + instrument hood + A-pillars)
        val dashBuilder = MeshBuilder(256)
        // Main dark Alcantara dashboard shelf
        dashBuilder.addBox(0f, 0.78f, 0.88f, 1.54f, 0.24f, 0.56f, 0.10f, 0.11f, 0.14f)
        // Instrument cluster cowl in front of driver (left-hand drive X = +0.34 in car +Z forward coords)
        dashBuilder.addBox(0.34f, 0.94f, 0.82f, 0.44f, 0.12f, 0.28f, 0.14f, 0.15f, 0.19f)
        // Glowing digital cluster backing strip
        dashBuilder.addBox(0.34f, 0.91f, 0.72f, 0.36f, 0.07f, 0.04f, 0.16f, 0.68f, 0.95f)
        // A-pillars framing the windshield
        dashBuilder.addBox(0.74f, 1.12f, 0.66f, 0.07f, 0.56f, 0.09f, 0.11f, 0.12f, 0.15f)
        dashBuilder.addBox(-0.74f, 1.12f, 0.66f, 0.07f, 0.56f, 0.09f, 0.11f, 0.12f, 0.15f)
        // Hood glimpse painted in user's chosen paint color!
        dashBuilder.addTaperedBox(0f, 0.74f, 0.84f, 1.56f, 1.62f, 1.18f, 1.44f, 0.92f, -0.10f, pr, pg, pb)

        // Build animated 3D Motorsport Steering Wheel (centered at origin so renderer rotates it around Z)
        val swBuilder = MeshBuilder(256)
        val rimSegments = 16
        val wheelRad = 0.175f
        for (i in 0 until rimSegments) {
            val a0 = i * (2f * PI.toFloat() / rimSegments)
            val a1 = (i + 1) * (2f * PI.toFloat() / rimSegments)
            val midA = 0.5f * (a0 + a1)
            val cx = sin(midA) * wheelRad
            val cy = cos(midA) * wheelRad
            val isTopCenter = i == 0 || i == rimSegments - 1
            val rr = if (isTopCenter) 1.0f else 0.16f
            val gg = if (isTopCenter) 0.30f else 0.17f
            val bb = if (isTopCenter) 0.10f else 0.21f
            swBuilder.addBox(cx, cy, 0f, 0.055f, 0.055f, 0.036f, rr, gg, bb)
        }
        // Center hub & 3 motorsport spokes
        swBuilder.addBox(0f, 0f, 0f, 0.10f, 0.09f, 0.045f, 0.12f, 0.13f, 0.16f)
        swBuilder.addBox(0f, -0.08f, 0f, 0.042f, 0.15f, 0.028f, 0.62f, 0.65f, 0.70f)
        swBuilder.addBox(-0.085f, 0.01f, 0f, 0.15f, 0.038f, 0.028f, 0.62f, 0.65f, 0.70f)
        swBuilder.addBox(0.085f, 0.01f, 0f, 0.15f, 0.038f, 0.028f, 0.62f, 0.65f, 0.70f)

        // Build visible 3D cracked windshield / rear glass spiderweb fractures flush along sloped glass planes
        val crackedBuilder = MeshBuilder(256)
        val glassDims = when (style) {
            VehicleBodyStyle.SUPERCAR_V10 -> floatArrayOf(0.76f, 1.16f, 1.13f, 0.60f, -1.03f, -0.70f)
            VehicleBodyStyle.CLASSIC_GT -> floatArrayOf(0.86f, 1.32f, 0.86f, 0.44f, -1.30f, -1.00f)
            VehicleBodyStyle.COUPE_S6 -> floatArrayOf(0.84f, 1.26f, 0.98f, 0.54f, -1.30f, -1.02f)
        }
        val gBotY = glassDims[0]
        val gTopY = glassDims[1]
        val fBotZ = glassDims[2]
        val fTopZ = glassDims[3]
        val rBotZ = glassDims[4]
        val rTopZ = glassDims[5]
        fun addSlopedGlassCrack(
            botZ: Float, topZ: Float, zOutBias: Float,
            x0: Float, u0: Float, x1: Float, u1: Float, halfW: Float = 0.008f
        ) {
            val y0 = gBotY + (gTopY - gBotY) * u0
            val z0 = botZ + (topZ - botZ) * u0 + zOutBias
            val y1 = gBotY + (gTopY - gBotY) * u1
            val z1 = botZ + (topZ - botZ) * u1 + zOutBias
            val dx = x1 - x0
            val dy = y1 - y0
            val len = kotlin.math.sqrt(dx * dx + dy * dy).coerceAtLeast(0.01f)
            val px = (-dy / len) * halfW
            val py = (dx / len) * halfW
            crackedBuilder.addQuad(
                x0 - px, y0 - py, z0,
                x0 + px, y0 + py, z0,
                x1 + px, y1 + py, z1,
                x1 - px, y1 - py, z1,
                0.90f, 0.96f, 1.0f, 0.78f
            )
        }
        // Front windshield spiderweb radiating from passenger-side impact point
        val fx = -0.24f; val fu = 0.48f
        addSlopedGlassCrack(fBotZ, fTopZ, 0.014f, fx, fu, fx + 0.36f, 0.78f)
        addSlopedGlassCrack(fBotZ, fTopZ, 0.014f, fx, fu, fx - 0.28f, 0.72f)
        addSlopedGlassCrack(fBotZ, fTopZ, 0.014f, fx, fu, fx + 0.44f, 0.30f)
        addSlopedGlassCrack(fBotZ, fTopZ, 0.014f, fx, fu, fx - 0.22f, 0.20f)
        addSlopedGlassCrack(fBotZ, fTopZ, 0.014f, fx + 0.14f, 0.62f, fx + 0.48f, 0.56f, 0.006f)

        // Subtle rear window hairline diagonal fracture flush on rear sloped glass
        val rx = 0.26f; val ru = 0.52f
        addSlopedGlassCrack(rBotZ, rTopZ, -0.014f, rx, ru, rx - 0.34f, 0.78f, 0.006f)
        addSlopedGlassCrack(rBotZ, rTopZ, -0.014f, rx, ru, rx + 0.22f, 0.30f, 0.006f)
        addSlopedGlassCrack(rBotZ, rTopZ, -0.014f, rx, ru, rx - 0.26f, 0.28f, 0.005f)

        // Build visible 3D exterior chassis dent/scorch crease overlay (shown progressively when damage >= 35%)
        val damageBuilder = MeshBuilder(320)
        val hoodH = if (style == VehicleBodyStyle.SUPERCAR_V10) 0.76f else 0.86f
        val rearZ = if (style == VehicleBodyStyle.SUPERCAR_V10) -2.26f else -2.18f
        val halfBodyW = if (style == VehicleBodyStyle.SUPERCAR_V10) 1.02f else 0.95f
        // Crumpled hood crease & scorched engine vent
        damageBuilder.addBox(0.24f, hoodH + 0.02f, 1.48f, 0.58f, 0.03f, 0.44f, 0.11f, 0.11f, 0.13f, 0.82f)
        damageBuilder.addBox(-0.32f, hoodH + 0.02f, 1.70f, 0.48f, 0.025f, 0.32f, 0.22f, 0.23f, 0.26f, 0.78f)
        // Bent front bumper corner & scraped side flank streaks
        damageBuilder.addBox(-0.48f, 0.38f, 2.28f, 0.74f, 0.13f, 0.10f, 0.14f, 0.14f, 0.16f, 0.88f)
        damageBuilder.addBox(halfBodyW, 0.54f, 0.48f, 0.04f, 0.16f, 1.15f, 0.18f, 0.19f, 0.22f, 0.80f)
        damageBuilder.addBox(-halfBodyW, 0.52f, -0.58f, 0.04f, 0.15f, 1.05f, 0.18f, 0.19f, 0.22f, 0.80f)
        // Rear bumper corner dent & trunk-lid scrape clearly visible from Chase Camera
        damageBuilder.addBox(0.56f, 0.46f, rearZ - 0.02f, 0.64f, 0.15f, 0.07f, 0.13f, 0.13f, 0.16f, 0.88f)
        damageBuilder.addBox(-0.44f, 0.62f, rearZ - 0.01f, 0.46f, 0.07f, 0.05f, 0.26f, 0.27f, 0.30f, 0.78f)
        damageBuilder.addBox(0.32f, 0.94f, -1.68f, 0.54f, 0.025f, 0.38f, 0.15f, 0.16f, 0.19f, 0.74f)

        // Build Cockpit-view windshield spiderweb crack lines (in front of driver at X=+0.34)
        val cockpitCracks = MeshBuilder(128)
        cockpitCracks.addBox(0.46f, 1.24f, 0.70f, 0.34f, 0.008f, 0.008f, 0.92f, 0.96f, 1.0f, 0.78f)
        cockpitCracks.addBox(0.54f, 1.18f, 0.70f, 0.008f, 0.26f, 0.008f, 0.92f, 0.96f, 1.0f, 0.78f)
        cockpitCracks.addBox(0.10f, 1.28f, 0.70f, 0.24f, 0.007f, 0.008f, 0.88f, 0.94f, 1.0f, 0.65f)
        cockpitCracks.addBox(-0.32f, 1.20f, 0.70f, 0.36f, 0.008f, 0.008f, 0.92f, 0.96f, 1.0f, 0.75f)
        cockpitCracks.addBox(-0.24f, 1.14f, 0.70f, 0.008f, 0.28f, 0.008f, 0.92f, 0.96f, 1.0f, 0.75f)

        return VehicleRenderAssets(
            bodyMesh = body.build(),
            glassAndTrimMesh = trim.build(),
            headlightMesh = headlights.build(),
            brakeLightMesh = brakeLights.build(),
            wheelMesh = wheelBuilder.build(),
            cockpitDashMesh = dashBuilder.build(),
            steeringWheelMesh = swBuilder.build(),
            crackedGlassMesh = crackedBuilder.build(),
            damageOverlayMesh = damageBuilder.build(),
            cockpitCracksMesh = cockpitCracks.build()
        )
    }
}
