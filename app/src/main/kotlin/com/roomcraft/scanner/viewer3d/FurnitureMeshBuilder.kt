package com.roomcraft.scanner.viewer3d

import com.roomcraft.scanner.model.FurnitureItem
import com.roomcraft.scanner.model.FurnitureType
import kotlin.math.cos
import kotlin.math.sin

/**
 * Interleaved vertex accumulator: [x, y, z, nx, ny, nz, u, v, r, g, b] (11 floats per vertex).
 */
class MeshBuffer {
    private val data = ArrayList<Float>(1024)

    val vertexCount: Int get() = data.size / 11

    fun toFloatArray(): FloatArray {
        val out = FloatArray(data.size)
        for (i in data.indices) out[i] = data[i]
        return out
    }

    fun addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        u: Float, v: Float,
        r: Float, g: Float, b: Float
    ) {
        data.add(x); data.add(y); data.add(z)
        data.add(nx); data.add(ny); data.add(nz)
        data.add(u); data.add(v)
        data.add(r); data.add(g); data.add(b)
    }

    fun addQuad(
        x0: Float, y0: Float, z0: Float, u0: Float, v0: Float,
        x1: Float, y1: Float, z1: Float, u1: Float, v1: Float,
        x2: Float, y2: Float, z2: Float, u2: Float, v2: Float,
        x3: Float, y3: Float, z3: Float, u3: Float, v3: Float,
        nx: Float, ny: Float, nz: Float,
        r: Float, g: Float, b: Float
    ) {
        addVertex(x0, y0, z0, nx, ny, nz, u0, v0, r, g, b)
        addVertex(x1, y1, z1, nx, ny, nz, u1, v1, r, g, b)
        addVertex(x2, y2, z2, nx, ny, nz, u2, v2, r, g, b)
        addVertex(x0, y0, z0, nx, ny, nz, u0, v0, r, g, b)
        addVertex(x2, y2, z2, nx, ny, nz, u2, v2, r, g, b)
        addVertex(x3, y3, z3, nx, ny, nz, u3, v3, r, g, b)
    }

    /**
     * Adds an oriented 3D box positioned in local space of an item at (worldX, worldZ) rotated by [rotDeg].
     * World coordinates: X = room.x, Y = vertical up, Z = -room.y.
     */
    fun addOrientedBox(
        worldX: Float,
        worldZ: Float,
        rotDeg: Float,
        localCenterX: Float,
        localCenterY: Float,
        localCenterZ: Float,
        sizeX: Float,
        sizeY: Float,
        sizeZ: Float,
        colorHex: Long
    ) {
        val r = ((colorHex shr 16) and 0xFF) / 255f
        val g = ((colorHex shr 8) and 0xFF) / 255f
        val b = (colorHex and 0xFF) / 255f

        val rad = Math.toRadians(rotDeg.toDouble())
        val cosR = cos(rad).toFloat()
        val sinR = sin(rad).toFloat()

        fun tx(lx: Float, lz: Float): Float = worldX + lx * cosR + lz * sinR
        fun tz(lx: Float, lz: Float): Float = worldZ - lx * sinR + lz * cosR
        fun nx(lnx: Float, lnz: Float): Float = lnx * cosR + lnz * sinR
        fun nz(lnx: Float, lnz: Float): Float = -lnx * sinR + lnz * cosR

        val x0 = localCenterX - sizeX * 0.5f
        val x1 = localCenterX + sizeX * 0.5f
        val y0 = localCenterY - sizeY * 0.5f
        val y1 = localCenterY + sizeY * 0.5f
        val z0 = localCenterZ - sizeZ * 0.5f
        val z1 = localCenterZ + sizeZ * 0.5f

        // Top (+Y)
        addQuad(
            tx(x0, z1), y1, tz(x0, z1), 0f, 0f,
            tx(x1, z1), y1, tz(x1, z1), 1f, 0f,
            tx(x1, z0), y1, tz(x1, z0), 1f, 1f,
            tx(x0, z0), y1, tz(x0, z0), 0f, 1f,
            0f, 1f, 0f, r, g, b
        )
        // Bottom (-Y)
        addQuad(
            tx(x0, z0), y0, tz(x0, z0), 0f, 0f,
            tx(x1, z0), y0, tz(x1, z0), 1f, 0f,
            tx(x1, z1), y0, tz(x1, z1), 1f, 1f,
            tx(x0, z1), y0, tz(x0, z1), 0f, 1f,
            0f, -1f, 0f, r * 0.7f, g * 0.7f, b * 0.7f
        )
        // Front (+Z)
        addQuad(
            tx(x0, z1), y0, tz(x0, z1), 0f, 0f,
            tx(x1, z1), y0, tz(x1, z1), 1f, 0f,
            tx(x1, z1), y1, tz(x1, z1), 1f, 1f,
            tx(x0, z1), y1, tz(x0, z1), 0f, 1f,
            nx(0f, 1f), 0f, nz(0f, 1f), r, g, b
        )
        // Back (-Z)
        addQuad(
            tx(x1, z0), y0, tz(x1, z0), 0f, 0f,
            tx(x0, z0), y0, tz(x0, z0), 1f, 0f,
            tx(x0, z0), y1, tz(x0, z0), 1f, 1f,
            tx(x1, z0), y1, tz(x1, z0), 0f, 1f,
            nx(0f, -1f), 0f, nz(0f, -1f), r, g, b
        )
        // Right (+X)
        addQuad(
            tx(x1, z1), y0, tz(x1, z1), 0f, 0f,
            tx(x1, z0), y0, tz(x1, z0), 1f, 0f,
            tx(x1, z0), y1, tz(x1, z0), 1f, 1f,
            tx(x1, z1), y1, tz(x1, z1), 0f, 1f,
            nx(1f, 0f), 0f, nz(1f, 0f), r, g, b
        )
        // Left (-X)
        addQuad(
            tx(x0, z0), y0, tz(x0, z0), 0f, 0f,
            tx(x0, z1), y0, tz(x0, z1), 1f, 0f,
            tx(x0, z1), y1, tz(x0, z1), 1f, 1f,
            tx(x0, z0), y1, tz(x0, z0), 0f, 1f,
            nx(-1f, 0f), 0f, nz(-1f, 0f), r, g, b
        )
    }
}

/**
 * Builds recognizable shaded 3D architectural furniture geometry for every FurnitureType.
 */
object FurnitureMeshBuilder {

    fun appendFurniture(buf: MeshBuffer, item: FurnitureItem, isSelected: Boolean) {
        val wx = item.x
        val wz = -item.y
        val rot = item.rotationDeg
        val w = item.width
        val d = item.depth
        val h = item.height
        val main = if (isSelected) tintSelected(item.colorHex) else item.colorHex
        val wood = 0xFF7B5438L
        val darkMetal = 0xFF34383DL
        val lightFabric = 0xFFF4F1EAL

        fun box(lx: Float, ly: Float, lz: Float, sx: Float, sy: Float, sz: Float, col: Long) {
            buf.addOrientedBox(wx, wz, rot, lx, ly, lz, sx, sy, sz, col)
        }

        when (item.type) {
            FurnitureType.SOFA_3, FurnitureType.ARMCHAIR -> {
                val legH = 0.12f
                val seatH = 0.28f
                val armW = 0.14f
                val backD = 0.18f
                // 4 wooden feet
                for (sx in floatArrayOf(-w * 0.44f, w * 0.44f)) {
                    for (sz in floatArrayOf(-d * 0.42f, d * 0.42f)) {
                        box(sx, legH * 0.5f, sz, 0.06f, legH, 0.06f, wood)
                    }
                }
                // Seat base
                box(0f, legH + seatH * 0.5f, 0.04f, w - armW * 2f, seatH, d - 0.08f, main)
                // Backrest (at -Z)
                box(0f, legH + (h - legH) * 0.5f, -d * 0.5f + backD * 0.5f, w, h - legH, backD, darken(main, 0.90f))
                // Left & right armrests
                val armH = h * 0.68f - legH
                box(-w * 0.5f + armW * 0.5f, legH + armH * 0.5f, 0f, armW, armH, d, darken(main, 0.92f))
                box(w * 0.5f - armW * 0.5f, legH + armH * 0.5f, 0f, armW, armH, d, darken(main, 0.92f))
                // Accent throw pillow
                box(-w * 0.25f, legH + seatH + 0.12f, -d * 0.18f, 0.28f, 0.24f, 0.10f, lightFabric)
            }

            FurnitureType.DOUBLE_BED -> {
                val frameH = 0.28f
                val mattressH = 0.22f
                // Base frame
                box(0f, frameH * 0.5f, 0f, w, frameH, d, wood)
                // Headboard (-Z)
                box(0f, h * 0.5f, -d * 0.5f + 0.06f, w, h, 0.12f, darken(wood, 0.85f))
                // Crisp mattress
                box(0f, frameH + mattressH * 0.5f, 0.04f, w - 0.08f, mattressH, d - 0.14f, lightFabric)
                // Duvet cover over lower 2/3 of bed
                box(0f, frameH + mattressH + 0.02f, d * 0.14f, w - 0.06f, 0.06f, d * 0.62f, main)
                // Two pillows
                box(-w * 0.24f, frameH + mattressH + 0.06f, -d * 0.30f, w * 0.38f, 0.12f, 0.36f, 0xFFFFFFFF)
                box(w * 0.24f, frameH + mattressH + 0.06f, -d * 0.30f, w * 0.38f, 0.12f, 0.36f, 0xFFFFFFFF)
            }

            FurnitureType.COFFEE_TABLE, FurnitureType.DINING_TABLE, FurnitureType.DESK -> {
                val topThick = 0.05f
                val legH = h - topThick
                // Tabletop
                box(0f, h - topThick * 0.5f, 0f, w, topThick, d, main)
                // 4 legs
                val legThick = if (item.type == FurnitureType.COFFEE_TABLE) 0.045f else 0.06f
                for (sx in floatArrayOf(-w * 0.45f, w * 0.45f)) {
                    for (sz in floatArrayOf(-d * 0.42f, d * 0.42f)) {
                        box(sx, legH * 0.5f, sz, legThick, legH, legThick, darken(main, 0.8f))
                    }
                }
            }

            FurnitureType.CHAIR -> {
                val seatY = h * 0.52f
                // Seat
                box(0f, seatY, 0f, w, 0.05f, d, main)
                // Backrest
                box(0f, seatY + (h - seatY) * 0.5f, -d * 0.44f, w, h - seatY, 0.05f, darken(main, 0.9f))
                // 4 legs
                for (sx in floatArrayOf(-w * 0.42f, w * 0.42f)) {
                    for (sz in floatArrayOf(-d * 0.42f, d * 0.42f)) {
                        box(sx, seatY * 0.5f, sz, 0.04f, seatY, 0.04f, darkMetal)
                    }
                }
            }

            FurnitureType.BOOKSHELF -> {
                val side = 0.04f
                box(-w * 0.5f + side * 0.5f, h * 0.5f, 0f, side, h, d, main)
                box(w * 0.5f - side * 0.5f, h * 0.5f, 0f, side, h, d, main)
                box(0f, h * 0.5f, -d * 0.5f + 0.02f, w, h, 0.04f, darken(main, 0.85f))
                val shelves = 5
                for (i in 0..shelves) {
                    val sy = (i.toFloat() / shelves) * (h - 0.06f) + 0.03f
                    box(0f, sy, 0f, w - side * 2f, 0.035f, d, main)
                }
            }

            FurnitureType.KITCHEN_COUNTER, FurnitureType.KITCHEN_ISLAND -> {
                val topThick = 0.05f
                box(0f, (h - topThick) * 0.5f, 0f, w, h - topThick, d - 0.04f, main)
                // Stone countertop
                box(0f, h - topThick * 0.5f, 0f, w + 0.02f, topThick, d + 0.02f, 0xFFEAE8E3)
            }

            FurnitureType.TV_STAND, FurnitureType.DRESSER, FurnitureType.NIGHTSTAND, FurnitureType.WARDROBE -> {
                val plinth = 0.08f
                box(0f, plinth * 0.5f, 0f, w * 0.92f, plinth, d * 0.90f, darkMetal)
                box(0f, plinth + (h - plinth) * 0.5f, 0f, w, h - plinth, d, main)
                // Subtle top surface accent
                box(0f, h + 0.01f, 0f, w + 0.01f, 0.02f, d + 0.01f, darken(main, 0.88f))
                if (item.type == FurnitureType.TV_STAND) {
                    // Sleek flat-screen TV on top of TV stand
                    val tvW = w * 0.76f
                    val tvH = 0.68f
                    box(0f, h + 0.08f, -d * 0.08f, 0.24f, 0.14f, 0.12f, darkMetal)
                    box(0f, h + 0.14f + tvH * 0.5f, -d * 0.08f, tvW, tvH, 0.04f, 0xFF1A1D21)
                }
            }

            FurnitureType.RUG -> {
                box(0f, 0.012f, 0f, w, 0.02f, d, main)
                box(0f, 0.014f, 0f, w * 0.90f, 0.022f, d * 0.88f, darken(main, 1.07f))
            }

            FurnitureType.FLOOR_LAMP -> {
                // Base
                box(0f, 0.02f, 0f, w * 0.75f, 0.04f, d * 0.75f, darkMetal)
                // Stem
                box(0f, h * 0.45f, 0f, 0.04f, h * 0.84f, 0.04f, darkMetal)
                // Warm shade
                box(0f, h - 0.18f, 0f, w, 0.34f, d, main)
            }

            FurnitureType.PLANT -> {
                // Terracotta pot
                val potH = h * 0.32f
                box(0f, potH * 0.5f, 0f, w * 0.68f, potH, d * 0.68f, 0xFFC56E4B)
                // Stem
                box(0f, potH + h * 0.2f, 0f, 0.07f, h * 0.4f, 0.07f, 0xFF5D4632)
                // Layered foliage
                box(0f, potH + h * 0.36f, 0f, w * 0.95f, h * 0.34f, d * 0.95f, main)
                box(0.05f, potH + h * 0.54f, -0.04f, w * 0.72f, h * 0.28f, d * 0.72f, darken(main, 1.15f))
            }
        }
    }

    private fun darken(hex: Long, factor: Float): Long {
        val r = (((hex shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((hex shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((hex and 0xFF) * factor).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }

    private fun tintSelected(hex: Long): Long {
        val r = ((((hex shr 16) and 0xFF) * 0.65f) + 235 * 0.35f).toInt().coerceIn(0, 255)
        val g = ((((hex shr 8) and 0xFF) * 0.65f) + 115 * 0.35f).toInt().coerceIn(0, 255)
        val b = (((hex and 0xFF) * 0.65f) + 75 * 0.35f).toInt().coerceIn(0, 255)
        return (0xFFL shl 24) or (r.toLong() shl 16) or (g.toLong() shl 8) or b.toLong()
    }
}
