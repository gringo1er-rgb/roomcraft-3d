package com.roomcraft.scanner.ar

import android.opengl.GLES30
import android.opengl.Matrix
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.Point2D
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.WallOpening
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Draws live 3D scanning guides in AR world space:
 * - Floor reticle ring
 * - Placed corner vertical posts
 * - Wall perimeter lines and translucent wall/floor surfaces
 * - Preview segment from last corner to live reticle
 */
class ArOverlayRenderer {

    private var program = 0
    private var aPos = 0
    private var uMvp = 0
    private var uColor = 0
    private val vpMatrix = FloatArray(16)

    fun createOnGlThread() {
        val vs = """
            #version 300 es
            uniform mat4 uMvp;
            in vec3 aPos;
            void main() {
                gl_Position = uMvp * vec4(aPos, 1.0);
                gl_PointSize = 18.0;
            }
        """.trimIndent()

        val fs = """
            #version 300 es
            precision mediump float;
            uniform vec4 uColor;
            out vec4 fragColor;
            void main() {
                fragColor = uColor;
            }
        """.trimIndent()

        program = ArCoreBackgroundRenderer.compileProgram(vs, fs)
        aPos = GLES30.glGetAttribLocation(program, "aPos")
        uMvp = GLES30.glGetUniformLocation(program, "uMvp")
        uColor = GLES30.glGetUniformLocation(program, "uColor")
    }

    fun draw(
        viewMatrix: FloatArray,
        projMatrix: FloatArray,
        floorY: Float,
        ceilingHeight: Float,
        cornersWorld: List<Point2D>,
        openings: List<WallOpening>,
        reticleWorld: Point2D?,
        reticleLocked: Boolean,
        nearClosing: Boolean
    ) {
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        GLES30.glUseProgram(program)
        GLES30.glUniformMatrix4fv(uMvp, 1, false, vpMatrix, 0)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        // 1. Translucent floor polygon fill when >= 3 corners exist
        if (cornersWorld.size >= 3) {
            val triIndices = RoomGeometry.triangulate(cornersWorld)
            if (triIndices.isNotEmpty()) {
                val floorVerts = FloatArray(triIndices.size * 3)
                for (i in triIndices.indices) {
                    val p = cornersWorld[triIndices[i]]
                    floorVerts[i * 3] = p.x
                    floorVerts[i * 3 + 1] = floorY + 0.005f
                    floorVerts[i * 3 + 2] = p.y
                }
                drawPrimitives(floorVerts, GLES30.GL_TRIANGLES, 0.25f, 0.72f, 0.56f, 0.24f)
            }
        }

        // 2. Translucent wall planes + crisp base & top outlines
        if (cornersWorld.size >= 2) {
            val wallVerts = ArrayList<Float>()
            val lineVerts = ArrayList<Float>()
            for (i in 0 until cornersWorld.size - 1) {
                val a = cornersWorld[i]
                val b = cornersWorld[i + 1]
                appendWallQuad(wallVerts, a, b, floorY, floorY + ceilingHeight)
                appendWallOutline(lineVerts, a, b, floorY, floorY + ceilingHeight)
            }
            if (wallVerts.isNotEmpty()) {
                drawPrimitives(wallVerts.toFloatArray(), GLES30.GL_TRIANGLES, 0.85f, 0.45f, 0.28f, 0.16f)
            }
            if (lineVerts.isNotEmpty()) {
                GLES30.glLineWidth(6f)
                drawPrimitives(lineVerts.toFloatArray(), GLES30.GL_LINES, 1.0f, 0.58f, 0.36f, 0.95f)
            }
        }

        // 3. Corner vertical posts + floor discs
        for (i in cornersWorld.indices) {
            val c = cornersWorld[i]
            val post = floatArrayOf(c.x, floorY, c.y, c.x, floorY + ceilingHeight, c.y)
            GLES30.glLineWidth(8f)
            val isFirstAndClosing = (i == 0 && nearClosing)
            if (isFirstAndClosing) {
                drawPrimitives(post, GLES30.GL_LINES, 0.2f, 0.95f, 0.45f, 1.0f)
                drawRing(c.x, floorY + 0.01f, c.y, 0.14f, 0.2f, 0.95f, 0.45f, 1.0f)
            } else {
                drawPrimitives(post, GLES30.GL_LINES, 1.0f, 0.85f, 0.35f, 0.95f)
                drawRing(c.x, floorY + 0.01f, c.y, 0.08f, 1.0f, 0.85f, 0.35f, 1.0f)
            }
        }

        // 4. Marked openings (doors/windows)
        for (op in openings) {
            if (op.wallIndex + 1 >= cornersWorld.size) continue
            val a = cornersWorld[op.wallIndex]
            val b = cornersWorld[op.wallIndex + 1]
            val len = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(0.01f)
            val ux = (b.x - a.x) / len
            val uz = (b.y - a.y) / len
            val startD = (op.offsetMeters - op.widthMeters * 0.5f).coerceIn(0f, len)
            val endD = (op.offsetMeters + op.widthMeters * 0.5f).coerceIn(0f, len)
            val p1 = Point2D(a.x + ux * startD, a.y + uz * startD)
            val p2 = Point2D(a.x + ux * endD, a.y + uz * endD)
            val y0 = floorY + op.sillHeightMeters
            val y1 = floorY + op.sillHeightMeters + op.heightMeters
            val outline = ArrayList<Float>()
            appendWallOutline(outline, p1, p2, y0, y1)
            GLES30.glLineWidth(7f)
            if (op.type == OpeningType.DOOR) {
                drawPrimitives(outline.toFloatArray(), GLES30.GL_LINES, 0.25f, 0.88f, 0.95f, 1.0f)
            } else {
                drawPrimitives(outline.toFloatArray(), GLES30.GL_LINES, 0.45f, 0.72f, 1.0f, 1.0f)
            }
        }

        // 5. Live preview line from last corner to reticle + reticle ring
        if (reticleWorld != null) {
            if (cornersWorld.isNotEmpty()) {
                val last = cornersWorld.last()
                val preview = floatArrayOf(
                    last.x, floorY + 0.015f, last.y,
                    reticleWorld.x, floorY + 0.015f, reticleWorld.y
                )
                GLES30.glLineWidth(6f)
                if (nearClosing) {
                    drawPrimitives(preview, GLES30.GL_LINES, 0.25f, 0.95f, 0.5f, 0.95f)
                } else {
                    drawPrimitives(preview, GLES30.GL_LINES, 1.0f, 1.0f, 1.0f, 0.9f)
                }
            }
            if (reticleLocked) {
                drawRing(reticleWorld.x, floorY + 0.012f, reticleWorld.y, 0.11f, 0.22f, 0.92f, 0.58f, 0.95f)
                drawRing(reticleWorld.x, floorY + 0.012f, reticleWorld.y, 0.025f, 1f, 1f, 1f, 1f)
            } else {
                drawRing(reticleWorld.x, floorY + 0.012f, reticleWorld.y, 0.11f, 1f, 0.76f, 0.25f, 0.85f)
            }
        }

        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun appendWallQuad(out: MutableList<Float>, a: Point2D, b: Point2D, y0: Float, y1: Float) {
        out.addAll(
            listOf(
                a.x, y0, a.y, b.x, y0, b.y, b.x, y1, b.y,
                a.x, y0, a.y, b.x, y1, b.y, a.x, y1, a.y
            )
        )
    }

    private fun appendWallOutline(out: MutableList<Float>, a: Point2D, b: Point2D, y0: Float, y1: Float) {
        out.addAll(
            listOf(
                a.x, y0, a.y, b.x, y0, b.y,
                a.x, y1, a.y, b.x, y1, b.y,
                a.x, y0, a.y, a.x, y1, a.y,
                b.x, y0, b.y, b.x, y1, b.y
            )
        )
    }

    private fun drawRing(cx: Float, y: Float, cz: Float, radius: Float, r: Float, g: Float, b: Float, a: Float) {
        val segments = 28
        val verts = FloatArray(segments * 3)
        for (i in 0 until segments) {
            val angle = (2.0 * Math.PI * i / segments)
            verts[i * 3] = cx + (cos(angle) * radius).toFloat()
            verts[i * 3 + 1] = y
            verts[i * 3 + 2] = cz + (sin(angle) * radius).toFloat()
        }
        GLES30.glLineWidth(6f)
        drawPrimitives(verts, GLES30.GL_LINE_LOOP, r, g, b, a)
    }

    private fun drawPrimitives(verts: FloatArray, mode: Int, r: Float, g: Float, b: Float, a: Float) {
        val buf = ByteBuffer.allocateDirect(verts.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(verts)
                position(0)
            }
        GLES30.glUniform4f(uColor, r, g, b, a)
        GLES30.glEnableVertexAttribArray(aPos)
        GLES30.glVertexAttribPointer(aPos, 3, GLES30.GL_FLOAT, false, 0, buf)
        GLES30.glDrawArrays(mode, 0, verts.size / 3)
        GLES30.glDisableVertexAttribArray(aPos)
    }
}
