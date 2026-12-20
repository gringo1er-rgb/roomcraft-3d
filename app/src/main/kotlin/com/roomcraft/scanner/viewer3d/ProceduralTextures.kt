package com.roomcraft.scanner.viewer3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30
import android.opengl.GLUtils
import com.roomcraft.scanner.model.FloorMaterial
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates crisp repeating procedural textures for floors in OpenGL ES 3.0.
 */
object ProceduralTextures {

    fun createFloorTexture(material: FloorMaterial): Int {
        val size = 256
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val base = material.baseColorHex.toInt() or (0xFF shl 24)
        val accent = material.accentColorHex.toInt() or (0xFF shl 24)

        canvas.drawColor(base)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rng = Random(material.ordinal * 997 + 13)

        when (material) {
            FloorMaterial.OAK_PARQUET, FloorMaterial.WALNUT_PARQUET -> {
                val plankH = 32
                val plankW = 128
                for (row in 0 until (size / plankH)) {
                    val y = row * plankH
                    val xOff = if (row % 2 == 0) 0 else plankW / 2
                    for (col in -1..2) {
                        val x = col * plankW + xOff
                        val shade = rng.nextInt(-14, 15)
                        paint.style = Paint.Style.FILL
                        paint.color = shiftColor(base, shade)
                        canvas.drawRect(x.toFloat(), y.toFloat(), (x + plankW).toFloat(), (y + plankH).toFloat(), paint)

                        // Subtle wood grain lines
                        paint.color = shiftColor(accent, rng.nextInt(-6, 6))
                        paint.alpha = 55
                        paint.strokeWidth = 1.4f
                        for (g in 4 until plankH step 6) {
                            val gy = y + g.toFloat()
                            canvas.drawLine(x.toFloat(), gy, (x + plankW).toFloat(), gy + sin(g.toDouble()).toFloat(), paint)
                        }

                        // Plank seam
                        paint.alpha = 170
                        paint.color = shiftColor(accent, -28)
                        paint.style = Paint.Style.STROKE
                        paint.strokeWidth = 1.5f
                        canvas.drawRect(x.toFloat(), y.toFloat(), (x + plankW).toFloat(), (y + plankH).toFloat(), paint)
                    }
                }
            }

            FloorMaterial.LIGHT_TILE, FloorMaterial.TERRACOTTA -> {
                val tile = 64
                for (ty in 0 until size step tile) {
                    for (tx in 0 until size step tile) {
                        paint.style = Paint.Style.FILL
                        paint.color = shiftColor(base, rng.nextInt(-8, 9))
                        canvas.drawRect(tx.toFloat(), ty.toFloat(), (tx + tile).toFloat(), (ty + tile).toFloat(), paint)

                        paint.style = Paint.Style.STROKE
                        paint.color = shiftColor(accent, -16)
                        paint.strokeWidth = 3f
                        canvas.drawRect(tx.toFloat(), ty.toFloat(), (tx + tile).toFloat(), (ty + tile).toFloat(), paint)
                    }
                }
            }

            FloorMaterial.CONCRETE -> {
                for (i in 0 until 900) {
                    paint.style = Paint.Style.FILL
                    paint.color = shiftColor(base, rng.nextInt(-18, 18))
                    paint.alpha = 40
                    val rx = rng.nextFloat() * size
                    val ry = rng.nextFloat() * size
                    val rad = rng.nextFloat() * 14f + 2f
                    canvas.drawCircle(rx, ry, rad, paint)
                }
            }

            FloorMaterial.CARPET_BEIGE -> {
                paint.strokeWidth = 1f
                for (y in 0 until size step 4) {
                    paint.color = shiftColor(base, if (y % 8 == 0) 6 else -6)
                    canvas.drawLine(0f, y.toFloat(), size.toFloat(), y.toFloat(), paint)
                }
                for (x in 0 until size step 4) {
                    paint.color = shiftColor(accent, rng.nextInt(-8, 8))
                    paint.alpha = 50
                    canvas.drawLine(x.toFloat(), 0f, x.toFloat(), size.toFloat(), paint)
                }
            }
        }

        val texIds = IntArray(1)
        GLES30.glGenTextures(1, texIds, 0)
        val texId = texIds[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        bmp.recycle()
        return texId
    }

    private fun shiftColor(argb: Int, delta: Int): Int {
        val r = (Color.red(argb) + delta).coerceIn(0, 255)
        val g = (Color.green(argb) + delta).coerceIn(0, 255)
        val b = (Color.blue(argb) + delta).coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }
}
