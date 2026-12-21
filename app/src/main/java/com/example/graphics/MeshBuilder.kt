package com.example.graphics

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable interleaved vertex buffer (pos3 + normal3 + color4 = 10 floats per vertex).
 */
class MeshData(
    val buffer: FloatBuffer,
    val vertexCount: Int
) {
    fun draw(shader: LitShaderProgram) {
        if (vertexCount <= 0) return
        val stride = FLOATS_PER_VERTEX * 4

        buffer.position(0)
        GLES20.glEnableVertexAttribArray(shader.aPosition)
        GLES20.glVertexAttribPointer(shader.aPosition, 3, GLES20.GL_FLOAT, false, stride, buffer)

        buffer.position(3)
        GLES20.glEnableVertexAttribArray(shader.aNormal)
        GLES20.glVertexAttribPointer(shader.aNormal, 3, GLES20.GL_FLOAT, false, stride, buffer)

        buffer.position(6)
        GLES20.glEnableVertexAttribArray(shader.aColor)
        GLES20.glVertexAttribPointer(shader.aColor, 4, GLES20.GL_FLOAT, false, stride, buffer)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, vertexCount)
    }

    companion object {
        const val FLOATS_PER_VERTEX = 10
    }
}

/**
 * Fast procedural 3D geometry builder for roads, mountain terrain, vehicles, trees, buildings, and tunnels.
 */
class MeshBuilder(initialVertexCapacity: Int = 1024) {
    private var data = FloatArray(initialVertexCapacity * MeshData.FLOATS_PER_VERTEX)
    private var floatCount = 0

    fun vertexCount(): Int = floatCount / MeshData.FLOATS_PER_VERTEX

    private fun ensureCapacity(extraFloats: Int) {
        val needed = floatCount + extraFloats
        if (needed > data.size) {
            var newSize = data.size * 2
            while (newSize < needed) newSize *= 2
            data = data.copyOf(newSize)
        }
    }

    fun addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        ensureCapacity(10)
        val i = floatCount
        data[i] = x
        data[i + 1] = y
        data[i + 2] = z
        data[i + 3] = nx
        data[i + 4] = ny
        data[i + 5] = nz
        data[i + 6] = r
        data[i + 7] = g
        data[i + 8] = b
        data[i + 9] = a
        floatCount += 10
    }

    fun addTriangle(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        val ux = x1 - x0
        val uy = y1 - y0
        val uz = z1 - z0
        val vx = x2 - x0
        val vy = y2 - y0
        val vz = z2 - z0
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val len = sqrt(nx * nx + ny * ny + nz * nz)
        if (len > 1e-5f) {
            nx /= len; ny /= len; nz /= len
        } else {
            nx = 0f; ny = 1f; nz = 0f
        }
        addVertex(x0, y0, z0, nx, ny, nz, r, g, b, a)
        addVertex(x1, y1, z1, nx, ny, nz, r, g, b, a)
        addVertex(x2, y2, z2, nx, ny, nz, r, g, b, a)
    }

    /**
     * Adds a double-triangle quad (p0 -> p1 -> p2 -> p3 CCW looking from front normal).
     */
    fun addQuad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        addTriangle(x0, y0, z0, x1, y1, z1, x2, y2, z2, r, g, b, a)
        addTriangle(x0, y0, z0, x2, y2, z2, x3, y3, z3, r, g, b, a)
    }

    /**
     * Adds an axis-aligned 3D box centered at (cx, cy, cz) with size (sx, sy, sz).
     */
    fun addBox(
        cx: Float, cy: Float, cz: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        val hx = sx * 0.5f
        val hy = sy * 0.5f
        val hz = sz * 0.5f
        val x0 = cx - hx; val x1 = cx + hx
        val y0 = cy - hy; val y1 = cy + hy
        val z0 = cz - hz; val z1 = cz + hz

        // Top (+Y)
        addQuad(x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a)
        // Bottom (-Y)
        addQuad(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.72f, g * 0.72f, b * 0.72f, a)
        // Front (+Z)
        addQuad(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.94f, g * 0.94f, b * 0.94f, a)
        // Back (-Z)
        addQuad(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r * 0.88f, g * 0.88f, b * 0.88f, a)
        // Right (+X)
        addQuad(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r * 0.90f, g * 0.90f, b * 0.90f, a)
        // Left (-X)
        addQuad(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.90f, g * 0.90f, b * 0.90f, a)
    }

    /**
     * Adds a tapered frustum box (ideal for sculpted car hoods, windshields, cockpits, and roofs).
     */
    fun addTaperedBox(
        cx: Float, bottomY: Float, topY: Float, cz: Float,
        bottomW: Float, bottomL: Float,
        topW: Float, topL: Float,
        topShiftZ: Float = 0f,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        val bx0 = cx - bottomW * 0.5f; val bx1 = cx + bottomW * 0.5f
        val bz0 = cz - bottomL * 0.5f; val bz1 = cz + bottomL * 0.5f
        val tx0 = cx - topW * 0.5f; val tx1 = cx + topW * 0.5f
        val tz0 = cz + topShiftZ - topL * 0.5f; val tz1 = cz + topShiftZ + topL * 0.5f

        // Top
        addQuad(tx0, topY, tz0, tx0, topY, tz1, tx1, topY, tz1, tx1, topY, tz0, r, g, b, a)
        // Front (+Z)
        addQuad(bx0, bottomY, bz1, bx1, bottomY, bz1, tx1, topY, tz1, tx0, topY, tz1, r * 0.95f, g * 0.95f, b * 0.95f, a)
        // Back (-Z)
        addQuad(bx1, bottomY, bz0, bx0, bottomY, bz0, tx0, topY, tz0, tx1, topY, tz0, r * 0.88f, g * 0.88f, b * 0.88f, a)
        // Right (+X)
        addQuad(bx1, bottomY, bz1, bx1, bottomY, bz0, tx1, topY, tz0, tx1, topY, tz1, r * 0.92f, g * 0.92f, b * 0.92f, a)
        // Left (-X)
        addQuad(bx0, bottomY, bz0, bx0, bottomY, bz1, tx0, topY, tz1, tx0, topY, tz0, r * 0.92f, g * 0.92f, b * 0.92f, a)
    }

    /**
     * Adds an upright cone (pine trees, rocky mountain spires).
     */
    fun addCone(
        cx: Float, baseY: Float, cz: Float,
        radius: Float, height: Float,
        segments: Int,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        val step = (2.0 * PI / segments).toFloat()
        val tipY = baseY + height
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val x0 = cx + cos(a0) * radius
            val z0 = cz + sin(a0) * radius
            val x1 = cx + cos(a1) * radius
            val z1 = cz + sin(a1) * radius
            val shade = 0.86f + 0.14f * cos(a0)
            addTriangle(x1, baseY, z1, x0, baseY, z0, cx, tipY, cz, r * shade, g * shade, b * shade, a)
        }
    }

    /**
     * Adds a vertical cylinder (tree trunks, lighthouses, bridge piers, cable pylons).
     */
    fun addCylinderY(
        cx: Float, baseY: Float, cz: Float,
        bottomRadius: Float, topRadius: Float,
        height: Float, segments: Int,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        val step = (2.0 * PI / segments).toFloat()
        val topY = baseY + height
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            addQuad(
                cx + c1 * bottomRadius, baseY, cz + s1 * bottomRadius,
                cx + c0 * bottomRadius, baseY, cz + s0 * bottomRadius,
                cx + c0 * topRadius, topY, cz + s0 * topRadius,
                cx + c1 * topRadius, topY, cz + s1 * topRadius,
                r, g, b, a
            )
        }
    }

    /**
     * Adds a wheel cylinder oriented along the X axle (used for rotating vehicle wheels + rims).
     */
    fun addCylinderX(
        cx: Float, cy: Float, cz: Float,
        radius: Float, width: Float, segments: Int,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        val hx = width * 0.5f
        val x0 = cx - hx
        val x1 = cx + hx
        val step = (2.0 * PI / segments).toFloat()
        for (i in 0 until segments) {
            val a0 = i * step
            val a1 = (i + 1) * step
            val y0 = cy + cos(a0) * radius
            val z0 = cz + sin(a0) * radius
            val y1 = cy + cos(a1) * radius
            val z1 = cz + sin(a1) * radius
            // Tread
            addQuad(x0, y0, z0, x0, y1, z1, x1, y1, z1, x1, y0, z0, r, g, b, a)
            // Outer & inner caps
            addTriangle(x1, cy, cz, x1, y0, z0, x1, y1, z1, r * 0.9f, g * 0.9f, b * 0.9f, a)
            addTriangle(x0, cy, cz, x0, y1, z1, x0, y0, z0, r * 0.85f, g * 0.85f, b * 0.85f, a)
        }
    }

    /**
     * Adds a yaw-rotated rectangular building or obstacle in world space.
     */
    fun addRotatedBox(
        cx: Float, bottomY: Float, cz: Float,
        width: Float, height: Float, depth: Float,
        yawRad: Float,
        r: Float, g: Float, b: Float, a: Float = 1f
    ) {
        val c = cos(yawRad)
        val s = sin(yawRad)
        val hw = width * 0.5f
        val hd = depth * 0.5f
        val y0 = bottomY
        val y1 = bottomY + height

        fun wx(lx: Float, lz: Float) = cx + lx * c + lz * s
        fun wz(lx: Float, lz: Float) = cz - lx * s + lz * c

        val p00x = wx(-hw, -hd); val p00z = wz(-hw, -hd)
        val p10x = wx(hw, -hd); val p10z = wz(hw, -hd)
        val p11x = wx(hw, hd); val p11z = wz(hw, hd)
        val p01x = wx(-hw, hd); val p01z = wz(-hw, hd)

        // Top
        addQuad(p00x, y1, p00z, p01x, y1, p01z, p11x, y1, p11z, p10x, y1, p10z, r * 1.03f, g * 1.03f, b * 1.03f, a)
        // 4 sides
        addQuad(p01x, y0, p01z, p11x, y0, p11z, p11x, y1, p11z, p01x, y1, p01z, r * 0.94f, g * 0.94f, b * 0.94f, a)
        addQuad(p10x, y0, p10z, p00x, y0, p00z, p00x, y1, p00z, p10x, y1, p10z, r * 0.88f, g * 0.88f, b * 0.88f, a)
        addQuad(p11x, y0, p11z, p10x, y0, p10z, p10x, y1, p10z, p11x, y1, p11z, r * 0.90f, g * 0.90f, b * 0.90f, a)
        addQuad(p00x, y0, p00z, p01x, y0, p01z, p01x, y1, p01z, p00x, y1, p00z, r * 0.90f, g * 0.90f, b * 0.90f, a)
    }

    fun build(): MeshData {
        val bb = ByteBuffer.allocateDirect(floatCount * 4).order(ByteOrder.nativeOrder())
        val fb = bb.asFloatBuffer()
        fb.put(data, 0, floatCount)
        fb.position(0)
        return MeshData(fb, vertexCount())
    }
}
