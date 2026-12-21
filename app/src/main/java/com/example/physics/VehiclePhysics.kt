package com.example.physics

import com.example.model.ControlInput
import com.example.model.VehicleSpec
import com.example.world.MountainRoute
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin

data class CollisionEvent(
    val intensity: Float,
    val isCarImpact: Boolean
)

/**
 * Custom fixed-timestep (120 Hz) vehicle dynamics simulation.
 * Simulates engine torque curve, RPM, 6-speed gearbox + Reverse, ABS/TCS,
 * handbrake drift, lateral tire grip, weight transfer (pitch/roll),
 * 4-wheel suspension compression, elevation grade forces, and collision damage.
 */
class VehiclePhysics(
    var spec: VehicleSpec
) {
    // Road-frame primary kinematics
    var s: Float = 24f
    var lateralOffset: Float = 0f
    var headingOffset: Float = 0f // radians relative to road tangent

    // Local body-frame velocities (m/s)
    var forwardSpeedMs: Float = 0f
    var lateralSpeedMs: Float = 0f
    var yawRate: Float = 0f

    // Powertrain
    var rpm: Float = spec.idleRpm
    var gear: Int = 1 // -1 = Reverse, 1..6 = Forward gears
    private var shiftCooldown: Float = 0f

    // Chassis dynamics & visual animation state
    var steerAngleRad: Float = 0f
    var wheelSpinRad: Float = 0f
    var pitchRad: Float = 0f
    var rollRad: Float = 0f
    val wheelCompression = FloatArray(4) // FL, FR, RL, RR in meters

    // Driver assists & state flags
    var absActive: Boolean = false
    var tcsActive: Boolean = false
    var handbrakeActive: Boolean = false
    var brakingLightsOn: Boolean = false
    var cruiseControlActive: Boolean = false
    var cruiseTargetMs: Float = 0f
    var damage: Float = 0f // 0.0 (pristine) -> 1.0 (wrecked / immobilized)
    val isWrecked: Boolean
        get() = damage >= 0.999f
    var slipRatio: Float = 0f
    var topSpeedKmh: Float = 0f

    // Computed 3D world transform updated every step
    var worldX: Float = 0f
    var worldY: Float = 0f
    var worldZ: Float = 0f
    var worldYawRad: Float = 0f
    var worldPitchRad: Float = 0f
    var worldRollRad: Float = 0f

    // Accumulator for fixed 120 Hz physics, input smoothing & impact damage cooldowns
    private var accumulator: Float = 0f
    private var wallDamageCooldown: Float = 0f
    private var carDamageCooldown: Float = 0f
    private var smoothedSteerInput: Float = 0f
    private var smoothedThrottleInput: Float = 0f
    private var smoothedBrakeInput: Float = 0f

    companion object {
        const val FIXED_DT = 1f / 120f
        const val GRAVITY = 9.81f
    }

    init {
        resetAt(startS = 24f, startLateral = 0f)
    }

    fun resetAt(startS: Float, startLateral: Float = 0f, newSpec: VehicleSpec = spec) {
        spec = newSpec
        s = startS.coerceIn(0f, MountainRoute.TOTAL_LENGTH_M)
        lateralOffset = startLateral
        headingOffset = 0f
        forwardSpeedMs = 0f
        lateralSpeedMs = 0f
        yawRate = 0f
        rpm = spec.idleRpm
        gear = 1
        shiftCooldown = 0f
        steerAngleRad = 0f
        wheelSpinRad = 0f
        pitchRad = 0f
        rollRad = 0f
        wheelCompression.fill(0f)
        absActive = false
        tcsActive = false
        handbrakeActive = false
        brakingLightsOn = false
        cruiseControlActive = false
        cruiseTargetMs = 0f
        damage = 0f
        slipRatio = 0f
        topSpeedKmh = 0f
        accumulator = 0f
        wallDamageCooldown = 0f
        carDamageCooldown = 0f
        smoothedSteerInput = 0f
        smoothedThrottleInput = 0f
        smoothedBrakeInput = 0f
        syncWorldTransform()
    }

    fun repairAndRecover() {
        damage = 0f
        wallDamageCooldown = 0f
        carDamageCooldown = 0f
        smoothedSteerInput = 0f
        smoothedThrottleInput = 0f
        smoothedBrakeInput = 0f
        headingOffset = 0f
        lateralSpeedMs = 0f
        yawRate = 0f
        rpm = spec.idleRpm
        val road = MountainRoute.sampleAt(s)
        lateralOffset = lateralOffset.coerceIn(-road.halfWidth * 0.55f, road.halfWidth * 0.55f)
        if (forwardSpeedMs < 0f) forwardSpeedMs = 0f
        if (gear < 1) gear = 1
        syncWorldTransform()
    }

    fun toggleCruiseControl() {
        if (cruiseControlActive) {
            cruiseControlActive = false
        } else if (forwardSpeedMs > 5.5f && gear >= 1) {
            cruiseControlActive = true
            cruiseTargetMs = forwardSpeedMs.coerceIn(11f, 56f)
        }
    }

    fun shiftUp() {
        if (gear == -1) {
            gear = 1
        } else if (gear < 6) {
            gear++
        }
        shiftCooldown = 0.14f
    }

    fun shiftDown() {
        if (gear > 1) {
            gear--
        } else if (gear == 1 && forwardSpeedMs < 2.2f) {
            gear = -1
        }
        shiftCooldown = 0.14f
    }

    fun step(
        frameDt: Float,
        input: ControlInput,
        gripMultiplier: Float,
        manualTransmission: Boolean,
        absEnabled: Boolean,
        tcsEnabled: Boolean,
        steeringSensitivity: Float = 0.48f
    ): CollisionEvent? {
        val clampedDt = frameDt.coerceIn(0f, 0.05f)
        accumulator += clampedDt
        var strongestCollision: CollisionEvent? = null

        while (accumulator >= FIXED_DT) {
            val evt = stepFixed(
                dt = FIXED_DT,
                input = input,
                gripMultiplier = gripMultiplier,
                manualTransmission = manualTransmission,
                absEnabled = absEnabled,
                tcsEnabled = tcsEnabled,
                steeringSensitivity = steeringSensitivity
            )
            if (evt != null && (strongestCollision == null || evt.intensity > strongestCollision.intensity)) {
                strongestCollision = evt
            }
            accumulator -= FIXED_DT
        }
        return strongestCollision
    }

    private fun stepFixed(
        dt: Float,
        input: ControlInput,
        gripMultiplier: Float,
        manualTransmission: Boolean,
        absEnabled: Boolean,
        tcsEnabled: Boolean,
        steeringSensitivity: Float
    ): CollisionEvent? {
        val road = MountainRoute.sampleAt(s)
        if (shiftCooldown > 0f) shiftCooldown = max(0f, shiftCooldown - dt)
        if (wallDamageCooldown > 0f) wallDamageCooldown = max(0f, wallDamageCooldown - dt)
        if (carDamageCooldown > 0f) carDamageCooldown = max(0f, carDamageCooldown - dt)

        val wrecked = isWrecked
        val sens = steeringSensitivity.coerceIn(0.20f, 1.0f)

        // Cancel cruise control if driver brakes, pulls handbrake, or car is wrecked
        if (input.brake > 0.12f || input.handbrake || wrecked) {
            cruiseControlActive = false
        }

        // Smooth progressive pedal ramping so tapping Gas/Brake never snaps violently
        val rawThrottle = if (wrecked) 0f else input.throttle.coerceIn(0f, 1f)
        val rawBrake = if (wrecked) max(0.75f, input.brake.coerceIn(0f, 1f)) else input.brake.coerceIn(0f, 1f)
        val throttleRate = if (rawThrottle > smoothedThrottleInput) 5.5f else 8.0f
        val brakeRate = if (rawBrake > smoothedBrakeInput) 5.6f else 8.5f
        smoothedThrottleInput += (rawThrottle - smoothedThrottleInput) * (throttleRate * dt).coerceAtMost(1f)
        smoothedBrakeInput += (rawBrake - smoothedBrakeInput) * (brakeRate * dt).coerceAtMost(1f)

        var throttle = smoothedThrottleInput
        var brake = smoothedBrakeInput
        handbrakeActive = if (wrecked) true else input.handbrake

        if (!wrecked && cruiseControlActive && rawThrottle < 0.05f) {
            val err = cruiseTargetMs - forwardSpeedMs
            throttle = (err * 0.25f).coerceIn(0f, 0.72f)
        }

        // Automatic reverse handling when stopped and pressing brake (disabled when wrecked)
        if (!manualTransmission && !wrecked) {
            if (rawBrake > 0.25f && forwardSpeedMs <= 0.4f && rawThrottle < 0.05f) {
                gear = -1
                throttle = smoothedBrakeInput * 0.36f
                brake = 0f
            } else if (gear == -1 && rawThrottle > 0.15f) {
                gear = 1
            } else if (gear == -1 && rawBrake < 0.05f && abs(forwardSpeedMs) < 0.4f) {
                gear = 1
            }
        }

        brakingLightsOn = !wrecked && (brake > 0.08f || handbrakeActive || (gear == -1 && throttle > 0.1f))

        // Progressive, sensitivity-scaled steering (smooth gentle taps -> gradual build -> clean recentering)
        val rawSteer = if (wrecked) 0f else input.steer.coerceIn(-1f, 1f)
        val steerBuildRate = 1.6f + sens * 3.4f   // 2.3/s (Calm) .. 5.0/s (Sharp)
        val steerReturnRate = 4.6f + sens * 3.2f  // Crisp recenter when button released
        val steerFilterRate = if (abs(rawSteer) > abs(smoothedSteerInput) && sign(rawSteer) == sign(smoothedSteerInput)) {
            steerBuildRate
        } else if (abs(rawSteer) > 0.05f && sign(rawSteer) != sign(smoothedSteerInput)) {
            steerReturnRate * 1.15f
        } else {
            steerReturnRate
        }
        smoothedSteerInput += (rawSteer - smoothedSteerInput) * (steerFilterRate * dt).coerceAtMost(1f)
        if (abs(rawSteer) < 0.01f && abs(smoothedSteerInput) < 0.008f) smoothedSteerInput = 0f

        // Non-linear precision curve: small inputs give fine lane control, full hold reaches full turn
        val absSmooth = abs(smoothedSteerInput)
        val shapedSteer = sign(smoothedSteerInput) * (0.38f * absSmooth + 0.62f * absSmooth * absSmooth)

        // Speed-sensitive steering response (in OpenGL +Z forward / +Y up, negative yaw turns screen-right)
        val speedKmh = abs(forwardSpeedMs) * 3.6f
        val speedSteerScale = (1f / (1f + (speedKmh / 118f) * (speedKmh / 118f))).coerceIn(0.20f, 1f)
        val sensAngleScale = 0.62f + sens * 0.42f // 0.70x .. 1.04x max lock
        val damagePull = if (!wrecked && damage > 0.60f) (damage - 0.60f) * 0.016f else 0f
        val targetSteer = (-shapedSteer * spec.maxSteerRad * sensAngleScale * speedSteerScale) + damagePull
        val wheelSteerRate = 3.8f + sens * 3.6f
        steerAngleRad += (targetSteer - steerAngleRad) * (wheelSteerRate * dt).coerceAtMost(1f)

        // Gearbox & RPM simulation (engine stalls to 0 RPM when wrecked at 100% damage)
        val gearIndex = if (gear == -1) 0 else (gear + 1).coerceIn(2, spec.gearRatios.lastIndex)
        val gearRatio = spec.gearRatios[gearIndex]
        if (wrecked) {
            rpm += (0f - rpm) * (6f * dt).coerceAtMost(1f)
            if (rpm < 25f) rpm = 0f
            if (abs(forwardSpeedMs) < 0.35f) {
                forwardSpeedMs = 0f
                lateralSpeedMs = 0f
                yawRate = 0f
            }
        } else {
            val wheelAngularVel = forwardSpeedMs / spec.wheelRadiusM
            val coupledRpm = abs(wheelAngularVel * gearRatio * spec.finalDrive * (60f / (2f * PI.toFloat())))
            val freeRevTarget = spec.idleRpm + throttle * (spec.redlineRpm - spec.idleRpm) * 0.85f
            val targetRpm = max(spec.idleRpm, max(coupledRpm, if (abs(forwardSpeedMs) < 2.5f) freeRevTarget else coupledRpm))
            rpm += (targetRpm - rpm) * (14f * dt).coerceAtMost(1f)
            rpm = rpm.coerceIn(spec.idleRpm * 0.9f, spec.maxRpm)

            // Automatic shifting
            if (!manualTransmission && gear >= 1 && shiftCooldown <= 0f) {
                if (rpm >= spec.redlineRpm * 0.96f && gear < 6 && forwardSpeedMs > 6f) {
                    gear++
                    shiftCooldown = 0.24f
                } else if (rpm <= spec.idleRpm + (spec.redlineRpm - spec.idleRpm) * 0.31f && gear > 1) {
                    gear--
                    shiftCooldown = 0.26f
                }
            }
        }

        // Engine torque curve (zero drive torque when wrecked at 100% damage)
        val rpmNorm = ((rpm - spec.idleRpm) / (spec.maxRpm - spec.idleRpm)).coerceIn(0f, 1f)
        val torqueCurve = (0.58f + 0.52f * sin(rpmNorm * PI.toFloat() * 0.88f)).coerceIn(0.45f, 1.08f)
        val revLimiterCut = if (rpm >= spec.maxRpm * 0.985f) 0.15f else 1f
        val damagePowerLoss = if (wrecked) 0f else (1f - damage * 0.22f)
        val shiftCut = if (shiftCooldown > 0.12f) 0.35f else 1f
        val engineTorque = spec.maxTorqueNm * torqueCurve * throttle * revLimiterCut * damagePowerLoss * shiftCut

        // Surface grip & aerodynamic downforce
        val offRoadPenalty = if (abs(lateralOffset) > road.halfWidth) 0.68f else 1.0f
        val downforceN = spec.downforceFactor * forwardSpeedMs * forwardSpeedMs * 1.15f
        val normalForceN = spec.massKg * GRAVITY + downforceN
        val effectiveGrip = spec.tireGrip * gripMultiplier * offRoadPenalty * (1f - damage * 0.10f)
        val maxTireForceN = normalForceN * effectiveGrip

        // Drive force (reverse capped gently at -12 m/s)
        var driveForceN = if (wrecked) 0f else (engineTorque * gearRatio * spec.finalDrive * 0.92f) / spec.wheelRadiusM
        if (gear == -1 && forwardSpeedMs < -12f) driveForceN = 0f

        // TCS intervention when drive force exceeds available traction in low gears / rain
        tcsActive = false
        val tcsLimitN = maxTireForceN * (if (spec.drivetrain == "AWD") 0.95f else 0.78f)
        if (tcsEnabled && abs(driveForceN) > tcsLimitN && abs(forwardSpeedMs) > 1.5f) {
            driveForceN = sign(driveForceN) * tcsLimitN
            tcsActive = true
        }

        // Braking force + ABS
        absActive = false
        var brakeForceN = 0f
        if (brake > 0.01f && abs(forwardSpeedMs) > 0.15f) {
            val rawBrakeN = brake * spec.brakeStrength * spec.massKg * 12.6f
            val absLimitN = maxTireForceN * 0.94f
            if (absEnabled && rawBrakeN > absLimitN) {
                brakeForceN = -sign(forwardSpeedMs) * absLimitN
                absActive = true
            } else {
                brakeForceN = -sign(forwardSpeedMs) * rawBrakeN
            }
        }
        if (handbrakeActive && abs(forwardSpeedMs) > 0.2f) {
            brakeForceN += -sign(forwardSpeedMs) * spec.massKg * 6.8f
        }

        // Resistances: aerodynamic drag, rolling resistance, off-road gravel drag, road elevation grade
        val aeroDragN = -0.5f * 1.225f * spec.dragCoeff * 2.15f * forwardSpeedMs * abs(forwardSpeedMs)
        val rollingN = -sign(forwardSpeedMs) * spec.massKg * GRAVITY * (if (offRoadPenalty < 1f) 0.055f else 0.014f)
        val engineBrakeN = if (throttle < 0.03f && abs(forwardSpeedMs) > 1.0f) -sign(forwardSpeedMs) * 420f else 0f
        val gradeForceN = -spec.massKg * GRAVITY * road.grade

        val totalLongForceN = driveForceN + brakeForceN + aeroDragN + rollingN + engineBrakeN + gradeForceN
        val longAccel = totalLongForceN / spec.massKg
        forwardSpeedMs += longAccel * dt

        // Stop tiny creep when idle
        if (throttle < 0.02f && brake > 0.05f && abs(forwardSpeedMs) < 0.35f) {
            forwardSpeedMs = 0f
        }
        forwardSpeedMs = forwardSpeedMs.coerceIn(-22f, 94f) // Max ~338 km/h

        // Lateral dynamics (bicycle-model yaw + slip + handbrake drift)
        val absForward = abs(forwardSpeedMs)
        val targetYawRate = if (absForward > 0.5f) {
            val driftBoost = if (handbrakeActive) 1.42f else 1.0f
            (forwardSpeedMs / spec.wheelbaseM) * kotlin.math.tan(steerAngleRad.toDouble()).toFloat() * driftBoost
        } else {
            0f
        }
        val yawResponsiveness = (6.8f * effectiveGrip).coerceIn(3.5f, 11f)
        yawRate += (targetYawRate - yawRate) * (yawResponsiveness * dt).coerceAtMost(1f)

        // Centrifugal lateral acceleration & tire cornering restoring force
        val centrifugalAccel = forwardSpeedMs * yawRate
        val lateralGripScale = if (handbrakeActive) 0.42f else 1.0f
        val maxLatAccel = GRAVITY * effectiveGrip * lateralGripScale
        val slipAccel = if (abs(centrifugalAccel) > maxLatAccel) {
            sign(centrifugalAccel) * (abs(centrifugalAccel) - maxLatAccel) * 0.65f
        } else {
            0f
        }
        lateralSpeedMs += (slipAccel - lateralSpeedMs * (5.2f * effectiveGrip * lateralGripScale)) * dt
        lateralSpeedMs = lateralSpeedMs.coerceIn(-16f, 16f)

        // Compute slip ratio for audio screech & HUD telemetry
        slipRatio = (abs(lateralSpeedMs) / 7.5f + if (handbrakeActive && absForward > 6f) 0.65f else 0f)
            .coerceIn(0f, 1.2f)

        // Integrate vehicle pose along the curved 3D mountain spline
        val cosOff = cos(headingOffset)
        val sinOff = sin(headingOffset)
        val roadForwardVel = forwardSpeedMs * cosOff - lateralSpeedMs * sinOff
        val roadRightVel = forwardSpeedMs * sinOff + lateralSpeedMs * cosOff

        val denom = (1f - lateralOffset * road.curvature).coerceIn(0.45f, 1.85f)
        val ds = (roadForwardVel / denom) * dt
        s = (s + ds).coerceIn(0f, MountainRoute.TOTAL_LENGTH_M)
        lateralOffset += roadRightVel * dt

        // Yaw rate changes headingOffset, minus road spline's own turning rate (curvature * ds)
        val roadTurnDelta = road.curvature * ds
        headingOffset = MountainRoute.normalizeAngle(headingOffset + yawRate * dt - roadTurnDelta)
        // Gently prevent completely spinning backward into permanent wall-lock
        headingOffset = headingOffset.coerceIn(-1.25f, 1.25f)

        // Guardrail & tunnel wall collision check (with impact cooldown so scrapes don't stack 60x/sec)
        var collisionEvent: CollisionEvent? = null
        val wallLimit = road.halfWidth + if (road.isTunnel || road.isBridge) 0.15f else 1.15f
        if (abs(lateralOffset) > wallLimit) {
            val side = sign(lateralOffset)
            val impactSpeed = abs(roadRightVel) + abs(forwardSpeedMs) * 0.10f
            lateralOffset = side * wallLimit
            // Bounce back cleanly parallel to guardrail
            lateralSpeedMs = -side * min(3.2f, abs(lateralSpeedMs) * 0.45f + 0.8f)
            headingOffset *= 0.35f
            yawRate *= 0.25f
            forwardSpeedMs *= 0.86f

            if (impactSpeed > 5.5f && wallDamageCooldown <= 0f) {
                val intensity = ((impactSpeed - 5.5f) / 26f).coerceIn(0.14f, 1f)
                damage = (damage + intensity * 0.16f).coerceIn(0f, 1f)
                wallDamageCooldown = 0.65f
                collisionEvent = CollisionEvent(intensity = intensity, isCarImpact = false)
            } else if (abs(forwardSpeedMs) > 9f && wallDamageCooldown <= 0.35f) {
                // Light barrier rub emits sparks/rumble without totaling the car
                collisionEvent = CollisionEvent(intensity = 0.16f, isCarImpact = false)
            }
        }

        // Weight transfer (pitch under accel/brake, body roll under lateral G) & 4-wheel suspension
        val targetPitch = (-longAccel / 155f).coerceIn(-0.075f, 0.085f) / spec.suspensionStiffness
        val targetRoll = (centrifugalAccel / 135f).coerceIn(-0.095f, 0.095f) / spec.suspensionStiffness
        pitchRad += (targetPitch - pitchRad) * (10f * dt).coerceAtMost(1f)
        rollRad += (targetRoll - rollRad) * (10f * dt).coerceAtMost(1f)

        val roadRipple = sin(s * 0.65f) * 0.012f * (if (offRoadPenalty < 1f) 3.2f else 1f)
        wheelCompression[0] = (pitchRad * 0.6f - rollRad * 0.5f + roadRipple).coerceIn(-0.08f, 0.08f)
        wheelCompression[1] = (pitchRad * 0.6f + rollRad * 0.5f - roadRipple).coerceIn(-0.08f, 0.08f)
        wheelCompression[2] = (-pitchRad * 0.6f - rollRad * 0.5f - roadRipple).coerceIn(-0.08f, 0.08f)
        wheelCompression[3] = (-pitchRad * 0.6f + rollRad * 0.5f + roadRipple).coerceIn(-0.08f, 0.08f)

        // Wheel rotation & top speed tracking
        wheelSpinRad = (wheelSpinRad + (forwardSpeedMs / spec.wheelRadiusM) * dt) % (2f * PI.toFloat())
        val currentKmh = abs(forwardSpeedMs) * 3.6f
        if (currentKmh > topSpeedKmh) topSpeedKmh = currentKmh

        syncWorldTransform()
        return collisionEvent
    }

    fun applyCarImpact(deltaLat: Float, speedLossFactor: Float, intensity: Float) {
        lateralOffset += deltaLat
        forwardSpeedMs *= speedLossFactor.coerceIn(0.58f, 0.96f)
        if (carDamageCooldown <= 0f) {
            damage = (damage + intensity * 0.14f).coerceIn(0f, 1f)
            carDamageCooldown = 0.55f
        }
        syncWorldTransform()
    }

    fun syncWorldTransform() {
        val sample = MountainRoute.sampleAt(s)
        val world = MountainRoute.roadToWorld(s, lateralOffset, heightOffset = 0.02f)
        worldX = world[0]
        worldY = world[1]
        worldZ = world[2]
        worldYawRad = sample.heading + headingOffset
        worldPitchRad = atan2(sample.grade.toDouble(), 1.0).toFloat() + pitchRad
        worldRollRad = sample.banking + rollRad
    }
}
