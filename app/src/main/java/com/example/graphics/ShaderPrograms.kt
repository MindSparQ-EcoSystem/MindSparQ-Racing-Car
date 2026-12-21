package com.example.graphics

import android.opengl.GLES20
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/**
 * Full-screen procedural atmospheric Sky Dome shader (OpenGL ES 2.0):
 * - Smooth vertical alpine sky gradient (zenith -> mid-sky -> luminous horizon haze)
 * - Glowing solar disc with Mie scattering halo (or alpine moon & starfield at dusk/night)
 * - Drifting layered procedural alpine clouds lit by the sun
 */
class SkyShaderProgram {
    val programId: Int
    val aNdcPos: Int

    val uCamForward: Int
    val uCamRight: Int
    val uCamUp: Int
    val uTanHalfFov: Int
    val uAspect: Int
    val uSunDir: Int
    val uZenithColor: Int
    val uHorizonColor: Int
    val uSunColor: Int
    val uCloudDensity: Int
    val uTime: Int
    val uNightAmount: Int
    val uTintColor: Int

    private val quadBuffer: FloatBuffer

    init {
        val vs = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vs)
        GLES20.glAttachShader(programId, fs)
        GLES20.glLinkProgram(programId)
        val status = IntArray(1)
        GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            Log.e("SkyShaderProgram", "Link error: ${GLES20.glGetProgramInfoLog(programId)}")
        }
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)

        aNdcPos = GLES20.glGetAttribLocation(programId, "aNdcPos")
        uCamForward = GLES20.glGetUniformLocation(programId, "uCamForward")
        uCamRight = GLES20.glGetUniformLocation(programId, "uCamRight")
        uCamUp = GLES20.glGetUniformLocation(programId, "uCamUp")
        uTanHalfFov = GLES20.glGetUniformLocation(programId, "uTanHalfFov")
        uAspect = GLES20.glGetUniformLocation(programId, "uAspect")
        uSunDir = GLES20.glGetUniformLocation(programId, "uSunDir")
        uZenithColor = GLES20.glGetUniformLocation(programId, "uZenithColor")
        uHorizonColor = GLES20.glGetUniformLocation(programId, "uHorizonColor")
        uSunColor = GLES20.glGetUniformLocation(programId, "uSunColor")
        uCloudDensity = GLES20.glGetUniformLocation(programId, "uCloudDensity")
        uTime = GLES20.glGetUniformLocation(programId, "uTime")
        uNightAmount = GLES20.glGetUniformLocation(programId, "uNightAmount")
        uTintColor = GLES20.glGetUniformLocation(programId, "uTintColor")

        val verts = floatArrayOf(
            -1f, -1f,
            1f, -1f,
            1f, 1f,
            -1f, -1f,
            1f, 1f,
            -1f, 1f
        )
        quadBuffer = ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(verts)
                position(0)
            }
    }

    fun drawQuad() {
        GLES20.glDepthMask(false)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        quadBuffer.position(0)
        GLES20.glEnableVertexAttribArray(aNdcPos)
        GLES20.glVertexAttribPointer(aNdcPos, 2, GLES20.GL_FLOAT, false, 8, quadBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(true)
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e("SkyShaderProgram", "Compile error: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            attribute vec2 aNdcPos;
            varying vec2 vNdc;
            void main() {
                vNdc = aNdcPos;
                gl_Position = vec4(aNdcPos, 0.999, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;

            uniform vec3 uCamForward;
            uniform vec3 uCamRight;
            uniform vec3 uCamUp;
            uniform float uTanHalfFov;
            uniform float uAspect;
            uniform vec3 uSunDir;
            uniform vec3 uZenithColor;
            uniform vec3 uHorizonColor;
            uniform vec3 uSunColor;
            uniform float uCloudDensity;
            uniform float uTime;
            uniform float uNightAmount;
            uniform vec3 uTintColor;

            varying vec2 vNdc;

            float waveNoise(vec2 p) {
                float a = sin(p.x * 1.15 + sin(p.y * 0.92)) * 0.5 + 0.5;
                float b = sin(p.x * 2.42 - p.y * 1.85 + 1.3) * 0.5 + 0.5;
                return a * 0.62 + b * 0.38;
            }

            void main() {
                vec3 ray = normalize(
                    uCamForward
                    + uCamRight * (vNdc.x * uAspect * uTanHalfFov)
                    + uCamUp * (vNdc.y * uTanHalfFov)
                );

                // Fast early-out for pixels below horizon (occluded by road/terrain)
                if (ray.y < -0.06) {
                    gl_FragColor = vec4(uHorizonColor * uTintColor, 1.0);
                    return;
                }

                float elev = clamp(ray.y, 0.0, 1.0);
                float skyGrad = pow(clamp(elev * 1.28, 0.0, 1.0), 0.60);
                vec3 sky = mix(uHorizonColor, uZenithColor, skyGrad);

                // Warm low-horizon atmospheric scatter band
                float horizonGlow = exp(-elev * 8.5);
                sky += uSunColor * horizonGlow * (0.20 * (1.0 - uNightAmount * 0.7));

                // Sun / Moon disc & Mie halo
                vec3 sunD = normalize(uSunDir);
                float sunDot = max(dot(ray, sunD), 0.0);
                float sunHalo = pow(sunDot, 10.0) * 0.38 + pow(sunDot, 48.0) * 0.52;
                float sunDisc = smoothstep(0.9962, 0.9988, sunDot) * 1.45;
                sky += uSunColor * (sunHalo + sunDisc) * (1.0 - uCloudDensity * 0.42);

                // Subtle alpine stars at dusk/night
                if (uNightAmount > 0.35 && elev > 0.08) {
                    vec2 starUv = floor(ray.xz / (elev + 0.25) * 42.0);
                    float h = fract(sin(dot(starUv, vec2(12.9898, 78.233))) * 43758.5453);
                    float star = smoothstep(0.986, 0.999, h) * smoothstep(0.08, 0.35, elev) * uNightAmount;
                    sky += vec3(0.85, 0.92, 1.0) * star * 0.85;
                }

                // Layered drifting alpine clouds above horizon
                if (elev > 0.02 && uCloudDensity > 0.02) {
                    vec2 cloudUv = ray.xz / (elev + 0.16);
                    vec2 drift = vec2(uTime * 0.022, uTime * 0.011);
                    float n1 = waveNoise(cloudUv * 0.58 + drift);
                    float n2 = waveNoise(cloudUv * 1.22 - drift * 0.6 + vec2(3.1, 1.7));
                    float cloudRaw = n1 * 0.65 + n2 * 0.35;
                    float thresh = mix(0.66, 0.42, clamp(uCloudDensity, 0.0, 1.0));
                    float cloudMask = smoothstep(thresh, thresh + 0.25, cloudRaw) * smoothstep(0.02, 0.16, elev);

                    vec3 cloudDark = mix(uHorizonColor * 0.72, uZenithColor * 0.68, 0.35);
                    vec3 cloudBright = mix(vec3(0.96, 0.97, 0.99), uSunColor * 1.15, 0.42 + pow(sunDot, 4.0) * 0.45);
                    vec3 cloudCol = mix(cloudDark, cloudBright, clamp(n2 * 0.85 + pow(sunDot, 3.0) * 0.35, 0.0, 1.0));
                    sky = mix(sky, cloudCol, cloudMask * (0.65 + uCloudDensity * 0.25));
                }

                gl_FragColor = vec4(sky * uTintColor, 1.0);
            }
        """
    }
}

/**
 * Upgraded GLSL ES 2.0 lit surface shader with:
 * - Procedural world-space asphalt aggregate grain & tire-wear tracks (uSurfaceMode == 1)
 * - Wet road mirror puddles with Fresnel sky reflection & real-time car tail/headlight reflections
 * - Organic terrain micro-detail (uSurfaceMode == 0)
 * - Metallic clearcoat + progressive visible chassis damage scuffing/soot (uSurfaceMode == 2)
 * - Real-time headlight spotlight projection & exponential atmospheric fog
 */
class LitShaderProgram {
    val programId: Int

    val uMvpMatrix: Int
    val uModelMatrix: Int
    val uLightDir: Int
    val uLightColor: Int
    val uSkyAmbient: Int
    val uGroundAmbient: Int
    val uCameraPos: Int
    val uFogColor: Int
    val uFogDensity: Int
    val uSpecStrength: Int
    val uShininess: Int
    val uAlphaMult: Int
    val uEmissiveBoost: Int
    val uHeadlightPos: Int
    val uHeadlightDir: Int
    val uHeadlightIntensity: Int
    val uTintColor: Int
    val uSurfaceMode: Int
    val uWetness: Int
    val uZenithColor: Int
    val uHorizonColor: Int
    val uDamageLevel: Int
    val uCarPos: Int
    val uCarForward: Int
    val uBrakeGlow: Int

    val aPosition: Int
    val aNormal: Int
    val aColor: Int

    init {
        val vertexShader = compileShader(GLES20.GL_VERTEX_SHADER, VERTEX_SHADER)
        val fragmentShader = compileShader(GLES20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER)
        programId = GLES20.glCreateProgram()
        GLES20.glAttachShader(programId, vertexShader)
        GLES20.glAttachShader(programId, fragmentShader)
        GLES20.glLinkProgram(programId)

        val linkStatus = IntArray(1)
        GLES20.glGetProgramiv(programId, GLES20.GL_LINK_STATUS, linkStatus, 0)
        if (linkStatus[0] == 0) {
            Log.e("LitShaderProgram", "Link error: ${GLES20.glGetProgramInfoLog(programId)}")
        }

        GLES20.glDeleteShader(vertexShader)
        GLES20.glDeleteShader(fragmentShader)

        uMvpMatrix = GLES20.glGetUniformLocation(programId, "uMvpMatrix")
        uModelMatrix = GLES20.glGetUniformLocation(programId, "uModelMatrix")
        uLightDir = GLES20.glGetUniformLocation(programId, "uLightDir")
        uLightColor = GLES20.glGetUniformLocation(programId, "uLightColor")
        uSkyAmbient = GLES20.glGetUniformLocation(programId, "uSkyAmbient")
        uGroundAmbient = GLES20.glGetUniformLocation(programId, "uGroundAmbient")
        uCameraPos = GLES20.glGetUniformLocation(programId, "uCameraPos")
        uFogColor = GLES20.glGetUniformLocation(programId, "uFogColor")
        uFogDensity = GLES20.glGetUniformLocation(programId, "uFogDensity")
        uSpecStrength = GLES20.glGetUniformLocation(programId, "uSpecStrength")
        uShininess = GLES20.glGetUniformLocation(programId, "uShininess")
        uAlphaMult = GLES20.glGetUniformLocation(programId, "uAlphaMult")
        uEmissiveBoost = GLES20.glGetUniformLocation(programId, "uEmissiveBoost")
        uHeadlightPos = GLES20.glGetUniformLocation(programId, "uHeadlightPos")
        uHeadlightDir = GLES20.glGetUniformLocation(programId, "uHeadlightDir")
        uHeadlightIntensity = GLES20.glGetUniformLocation(programId, "uHeadlightIntensity")
        uTintColor = GLES20.glGetUniformLocation(programId, "uTintColor")
        uSurfaceMode = GLES20.glGetUniformLocation(programId, "uSurfaceMode")
        uWetness = GLES20.glGetUniformLocation(programId, "uWetness")
        uZenithColor = GLES20.glGetUniformLocation(programId, "uZenithColor")
        uHorizonColor = GLES20.glGetUniformLocation(programId, "uHorizonColor")
        uDamageLevel = GLES20.glGetUniformLocation(programId, "uDamageLevel")
        uCarPos = GLES20.glGetUniformLocation(programId, "uCarPos")
        uCarForward = GLES20.glGetUniformLocation(programId, "uCarForward")
        uBrakeGlow = GLES20.glGetUniformLocation(programId, "uBrakeGlow")

        aPosition = GLES20.glGetAttribLocation(programId, "aPosition")
        aNormal = GLES20.glGetAttribLocation(programId, "aNormal")
        aColor = GLES20.glGetAttribLocation(programId, "aColor")
    }

    fun use() {
        GLES20.glUseProgram(programId)
    }

    fun release() {
        GLES20.glDeleteProgram(programId)
    }

    private fun compileShader(type: Int, code: String): Int {
        val shader = GLES20.glCreateShader(type)
        GLES20.glShaderSource(shader, code)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.e("LitShaderProgram", "Compile error: ${GLES20.glGetShaderInfoLog(shader)}")
        }
        return shader
    }

    companion object {
        private const val VERTEX_SHADER = """
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;

            attribute vec3 aPosition;
            attribute vec3 aNormal;
            attribute vec4 aColor;

            varying vec3 vWorldPos;
            varying vec3 vLocalPos;
            varying vec3 vWorldNormal;
            varying vec4 vColor;

            void main() {
                vLocalPos = aPosition;
                vec4 worldPos = uModelMatrix * vec4(aPosition, 1.0);
                vWorldPos = worldPos.xyz;
                vWorldNormal = normalize((uModelMatrix * vec4(aNormal, 0.0)).xyz);
                vColor = aColor;
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;

            uniform vec3 uLightDir;
            uniform vec3 uLightColor;
            uniform vec3 uSkyAmbient;
            uniform vec3 uGroundAmbient;
            uniform vec3 uCameraPos;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform float uSpecStrength;
            uniform float uShininess;
            uniform float uAlphaMult;
            uniform float uEmissiveBoost;
            uniform vec3 uHeadlightPos;
            uniform vec3 uHeadlightDir;
            uniform float uHeadlightIntensity;
            uniform vec3 uTintColor;
            uniform float uSurfaceMode;
            uniform float uWetness;
            uniform vec3 uZenithColor;
            uniform vec3 uHorizonColor;
            uniform float uDamageLevel;
            uniform vec3 uCarPos;
            uniform vec3 uCarForward;
            uniform float uBrakeGlow;

            varying vec3 vWorldPos;
            varying vec3 vLocalPos;
            varying vec3 vWorldNormal;
            varying vec4 vColor;

            float hash21(vec2 p) {
                p = fract(p * vec2(123.34, 456.21));
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }

            void main() {
                vec3 N = normalize(vWorldNormal);
                vec3 L = normalize(uLightDir);
                vec3 V = normalize(uCameraPos - vWorldPos);
                float dist = length(uCameraPos - vWorldPos);

                vec3 baseColor = vColor.rgb * uTintColor;
                float specMult = uSpecStrength;
                float shine = uShininess;
                vec3 envReflect = vec3(0.0);

                // Mode 1: Procedural Textured Asphalt + Standing Water Wet Reflections
                if (uSurfaceMode > 0.5 && uSurfaceMode < 1.5) {
                    float grainA = hash21(floor(vWorldPos.xz * 7.5));
                    float grainB = sin(vWorldPos.x * 3.1 + vWorldPos.z * 2.7) * 0.5 + 0.5;
                    float macroPatch = sin(vWorldPos.x * 0.28) * cos(vWorldPos.z * 0.22) * 0.5 + 0.5;
                    float nearFade = clamp(1.0 - dist / 140.0, 0.0, 1.0);
                    float tarmacMod = mix(1.0, 0.85 + grainA * 0.24 + grainB * 0.06, nearFade * 0.85);
                    baseColor *= tarmacMod * (0.94 + macroPatch * 0.12);

                    if (uWetness > 0.02) {
                        float puddleWave = sin(vWorldPos.x * 0.32 + sin(vWorldPos.z * 0.19)) * 0.5 + 0.5;
                        float puddle = smoothstep(0.32, 0.72, puddleWave) * uWetness;
                        baseColor *= (1.0 - puddle * 0.30);
                        specMult = mix(specMult, 1.25, puddle);
                        shine = mix(shine, 88.0, puddle);

                        // Sky-mirror Fresnel reflection on wet puddles
                        vec3 R = reflect(-V, N);
                        vec3 reflSky = mix(uHorizonColor, uZenithColor, clamp(R.y * 1.4, 0.0, 1.0));
                        float fres = pow(1.0 - max(dot(N, V), 0.0), 2.4);
                        envReflect += reflSky * fres * (0.28 + puddle * 0.62);

                        // Real-time red taillight & warm headlight reflections on wet tarmac around player car
                        vec3 dCar = vWorldPos - uCarPos;
                        float carDistSq = dot(dCar.xz, dCar.xz);
                        if (carDistSq < 196.0) {
                            float along = dot(dCar.xz, uCarForward.xz);
                            float across = abs(dCar.x * uCarForward.z - dCar.z * uCarForward.x);
                            // Red taillight mirror streak behind car
                            if (along < -1.2 && along > -13.0 && across < 1.9) {
                                float streak = exp(-across * 1.35) * exp(-abs(along + 2.2) * 0.28);
                                envReflect += vec3(1.0, 0.14, 0.10) * streak * (0.45 + uBrakeGlow * 0.85) * (0.4 + puddle * 0.7);
                            }
                            // Warm headlight sheen ahead of car
                            if (along > 1.5 && along < 14.0 && across < 2.2) {
                                float hlStreak = exp(-across * 1.1) * exp(-(along - 1.5) * 0.22);
                                envReflect += vec3(1.0, 0.94, 0.78) * hlStreak * 0.35 * (0.4 + puddle * 0.6);
                            }
                        }
                    }
                } else if (uSurfaceMode > 1.5) {
                    // Mode 2: Metallic Automotive Clearcoat + Progressive Visible Chassis Damage
                    vec3 R = reflect(-V, N);
                    vec3 reflSky = mix(uHorizonColor, uZenithColor, clamp(R.y * 1.3 + 0.1, 0.0, 1.0));
                    float carFres = pow(1.0 - max(dot(N, V), 0.0), 2.6);
                    envReflect += reflSky * carFres * 0.36;

                    if (uDamageLevel > 0.18) {
                        float scuffPattern = hash21(floor(vLocalPos.xz * 14.0 + vLocalPos.y * 9.0));
                        float frontZone = smoothstep(0.6, 2.2, abs(vLocalPos.z)) + smoothstep(0.55, 0.95, abs(vLocalPos.x)) * 0.75;
                        float scuffMask = clamp((frontZone * uDamageLevel - 0.18) * (0.65 + scuffPattern * 0.8), 0.0, 0.82);
                        // Mix bare scratched metal & dark impact soot
                        vec3 scuffColor = mix(vec3(0.11, 0.11, 0.12), vec3(0.48, 0.50, 0.54), step(0.62, scuffPattern));
                        baseColor = mix(baseColor, scuffColor, scuffMask);
                        specMult *= (1.0 - scuffMask * 0.55);
                    }
                } else {
                    // Mode 0: Subtle organic rock / grass terrain variation
                    float terrainTex = sin(vWorldPos.x * 0.42 + vWorldPos.z * 0.38) * 0.045
                                     + sin(vWorldPos.x * 1.35 - vWorldPos.z * 1.12) * 0.025;
                    baseColor *= (1.0 + terrainTex);
                }

                // Hemisphere ambient + sun diffuse
                float hemi = clamp(N.y * 0.5 + 0.5, 0.0, 1.0);
                vec3 ambient = mix(uGroundAmbient, uSkyAmbient, hemi);
                float diff = max(dot(N, L), 0.0);

                // Blinn-Phong specular with Fresnel clearcoat
                vec3 H = normalize(L + V);
                float specAngle = max(dot(N, H), 0.0);
                float spec = pow(specAngle, shine) * specMult;
                float fresnel = pow(1.0 - max(dot(N, V), 0.0), 3.0) * specMult * 0.25;

                // Headlight cone illumination for dusk/night & tunnels
                vec3 headlightContrib = vec3(0.0);
                if (uHeadlightIntensity > 0.01) {
                    vec3 toFrag = vWorldPos - uHeadlightPos;
                    float hlDist = length(toFrag);
                    if (hlDist < 95.0 && hlDist > 0.5) {
                        vec3 fragDir = toFrag / hlDist;
                        float cone = smoothstep(0.74, 0.96, dot(fragDir, normalize(uHeadlightDir)));
                        float atten = 1.0 / (1.0 + 0.0018 * hlDist * hlDist);
                        headlightContrib = vec3(1.0, 0.95, 0.82) * cone * atten * uHeadlightIntensity * 1.65;
                    }
                }

                vec3 lit = baseColor * (ambient + uLightColor * diff + headlightContrib)
                         + uLightColor * (spec + fresnel)
                         + envReflect
                         + baseColor * uEmissiveBoost;

                // Exponential atmospheric depth fog
                float fogFactor = clamp(exp(-pow(dist * uFogDensity, 1.45)), 0.0, 1.0);
                vec3 finalRgb = mix(uFogColor, lit, fogFactor);

                gl_FragColor = vec4(finalRgb, vColor.a * uAlphaMult);
            }
        """
    }
}
