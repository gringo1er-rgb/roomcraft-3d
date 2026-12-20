package com.roomcraft.scanner.model

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class WallSegment(
    val index: Int,
    val start: Point2D,
    val end: Point2D,
    val lengthMeters: Float,
    /** Unit inward normal pointing into the room */
    val inwardNormal: Point2D
)

data class RoomBounds(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float
) {
    val width: Float get() = max(0.01f, maxX - minX)
    val depth: Float get() = max(0.01f, maxY - minY)
    val centerX: Float get() = (minX + maxX) * 0.5f
    val centerY: Float get() = (minY + maxY) * 0.5f
}

object RoomGeometry {

    fun distance(a: Point2D, b: Point2D): Float = hypot(b.x - a.x, b.y - a.y)

    /** Signed area via shoelace formula; positive => CCW in standard X-right, Y-up coordinates */
    fun signedArea(corners: List<Point2D>): Float {
        if (corners.size < 3) return 0f
        var sum = 0f
        for (i in corners.indices) {
            val a = corners[i]
            val b = corners[(i + 1) % corners.size]
            sum += (a.x * b.y) - (b.x * a.y)
        }
        return sum * 0.5f
    }

    fun areaSqMeters(corners: List<Point2D>): Float = abs(signedArea(corners))

    fun perimeterMeters(corners: List<Point2D>): Float {
        if (corners.size < 2) return 0f
        var p = 0f
        for (i in corners.indices) {
            val a = corners[i]
            val b = corners[(i + 1) % corners.size]
            p += distance(a, b)
        }
        return p
    }

    /** Total paintable wall surface minus openings (m²) */
    fun netWallAreaSqMeters(room: RoomProject): Float {
        val gross = perimeterMeters(room.corners) * room.ceilingHeightMeters
        val openingsArea = room.openings.sumOf { (it.widthMeters * it.heightMeters).toDouble() }.toFloat()
        return max(0f, gross - openingsArea)
    }

    /** Ensure polygon corners are CCW so inward normals are always consistent */
    fun normalizeCcw(corners: List<Point2D>): List<Point2D> {
        if (corners.size < 3) return corners
        return if (signedArea(corners) < 0f) corners.reversed() else corners
    }

    /** Translate corners so the room centroid sits near (0, 0) */
    fun centerPolygon(corners: List<Point2D>): List<Point2D> {
        if (corners.isEmpty()) return corners
        val bounds = bounds(corners)
        val cx = bounds.centerX
        val cy = bounds.centerY
        return corners.map { Point2D(it.x - cx, it.y - cy) }
    }

    fun bounds(corners: List<Point2D>): RoomBounds {
        if (corners.isEmpty()) return RoomBounds(-2f, 2f, -2f, 2f)
        var minX = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        for (p in corners) {
            minX = min(minX, p.x)
            maxX = max(maxX, p.x)
            minY = min(minY, p.y)
            maxY = max(maxY, p.y)
        }
        return RoomBounds(minX, maxX, minY, maxY)
    }

    fun wallSegments(corners: List<Point2D>): List<WallSegment> {
        if (corners.size < 2) return emptyList()
        val isCcw = signedArea(corners) >= 0f
        return corners.indices.map { i ->
            val a = corners[i]
            val b = corners[(i + 1) % corners.size]
            val dx = b.x - a.x
            val dy = b.y - a.y
            val len = max(0.001f, hypot(dx, dy))
            // For CCW polygon in (x right, y up), left normal (-dy, dx) points inward
            val nx = if (isCcw) -dy / len else dy / len
            val ny = if (isCcw) dx / len else -dx / len
            WallSegment(
                index = i,
                start = a,
                end = b,
                lengthMeters = len,
                inwardNormal = Point2D(nx, ny)
            )
        }
    }

    /**
     * Snap candidate corner orthogonally to the previous wall direction if within [toleranceDeg].
     * Makes AR room scanning yield crisp 90° architectural corners even with slight hand tremor.
     */
    fun snapOrthogonal(
        corners: List<Point2D>,
        candidate: Point2D,
        toleranceDeg: Float = 14f
    ): Point2D {
        if (corners.size < 2) return candidate
        val prev = corners.last()
        val prevPrev = corners[corners.size - 2]

        val refAngle = atan2((prev.y - prevPrev.y).toDouble(), (prev.x - prevPrev.x).toDouble())
        val candDx = candidate.x - prev.x
        val candDy = candidate.y - prev.y
        val dist = hypot(candDx, candDy)
        if (dist < 0.05f) return candidate

        val candAngle = atan2(candDy.toDouble(), candDx.toDouble())
        var delta = (candAngle - refAngle)
        while (delta > PI) delta -= 2 * PI
        while (delta < -PI) delta += 2 * PI

        val tolRad = Math.toRadians(toleranceDeg.toDouble())
        val targets = doubleArrayOf(0.0, PI / 2.0, -PI / 2.0, PI, -PI)
        var bestTarget: Double? = null
        var bestErr = Double.POSITIVE_INFINITY
        for (t in targets) {
            val err = abs(delta - t)
            if (err < tolRad && err < bestErr) {
                bestErr = err
                bestTarget = t
            }
        }
        return if (bestTarget != null) {
            val snappedAngle = refAngle + bestTarget
            Point2D(
                x = prev.x + (cos(snappedAngle) * dist).toFloat(),
                y = prev.y + (sin(snappedAngle) * dist).toFloat()
            )
        } else {
            candidate
        }
    }

    /**
     * Adjusts wall [wallIndex] length to [newLengthMeters] by moving its end corner along the wall vector.
     */
    fun resizeWall(corners: List<Point2D>, wallIndex: Int, newLengthMeters: Float): List<Point2D> {
        if (corners.size < 3 || wallIndex !in corners.indices) return corners
        val clamped = newLengthMeters.coerceIn(0.40f, 30.0f)
        val start = corners[wallIndex]
        val endIdx = (wallIndex + 1) % corners.size
        val end = corners[endIdx]
        val dx = end.x - start.x
        val dy = end.y - start.y
        val oldLen = hypot(dx, dy)
        if (oldLen < 0.001f) return corners
        val ux = dx / oldLen
        val uy = dy / oldLen
        val deltaX = ux * (clamped - oldLen)
        val deltaY = uy * (clamped - oldLen)

        val updated = corners.toMutableList()
        if (corners.size == 4) {
            // For rectangular rooms, keep opposite wall parallel by shifting both endpoints of the parallel edge
            val nextIdx = (endIdx + 1) % 4
            updated[endIdx] = Point2D(end.x + deltaX, end.y + deltaY)
            val next = corners[nextIdx]
            updated[nextIdx] = Point2D(next.x + deltaX, next.y + deltaY)
        } else {
            updated[endIdx] = Point2D(end.x + deltaX, end.y + deltaY)
        }
        return updated
    }

    /**
     * Point-in-polygon ray casting test.
     */
    fun isPointInside(point: Point2D, polygon: List<Point2D>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val pi = polygon[i]
            val pj = polygon[j]
            val intersect = ((pi.y > point.y) != (pj.y > point.y)) &&
                (point.x < (pj.x - pi.x) * (point.y - pi.y) / ((pj.y - pi.y) + 1e-7f) + pi.x)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    /** Distance from point P to segment AB, plus projection t in [0, 1] */
    fun distanceToSegment(p: Point2D, a: Point2D, b: Point2D): Pair<Float, Float> {
        val abx = b.x - a.x
        val aby = b.y - a.y
        val lenSq = abx * abx + aby * aby
        if (lenSq < 1e-6f) return distance(p, a) to 0f
        val t = (((p.x - a.x) * abx + (p.y - a.y) * aby) / lenSq).coerceIn(0f, 1f)
        val proj = Point2D(a.x + abx * t, a.y + aby * t)
        return distance(p, proj) to t
    }

    /**
     * Ear-clipping triangulation for arbitrary simple polygons (including L-shaped / concave rooms).
     * Returns triangle vertex indices into [ccwCorners].
     */
    fun triangulate(corners: List<Point2D>): List<Int> {
        if (corners.size < 3) return emptyList()
        if (corners.size == 3) return listOf(0, 1, 2)

        val indices = corners.indices.toMutableList()
        val isCcw = signedArea(corners) >= 0f
        if (!isCcw) indices.reverse()

        val result = mutableListOf<Int>()
        var guard = 0
        val maxIterations = corners.size * corners.size + 10

        while (indices.size > 3 && guard++ < maxIterations) {
            var earFound = false
            for (i in indices.indices) {
                val prevIdx = indices[(i - 1 + indices.size) % indices.size]
                val currIdx = indices[i]
                val nextIdx = indices[(i + 1) % indices.size]

                val a = corners[prevIdx]
                val b = corners[currIdx]
                val c = corners[nextIdx]

                if (cross(a, b, c) <= 1e-5f) continue // reflex or collinear

                var containsAny = false
                for (otherIdx in indices) {
                    if (otherIdx == prevIdx || otherIdx == currIdx || otherIdx == nextIdx) continue
                    if (pointInTriangle(corners[otherIdx], a, b, c)) {
                        containsAny = true
                        break
                    }
                }
                if (!containsAny) {
                    result.add(prevIdx)
                    result.add(currIdx)
                    result.add(nextIdx)
                    indices.removeAt(i)
                    earFound = true
                    break
                }
            }
            if (!earFound) break
        }
        if (indices.size == 3) {
            result.add(indices[0])
            result.add(indices[1])
            result.add(indices[2])
        }
        return result
    }

    private fun cross(a: Point2D, b: Point2D, c: Point2D): Float {
        return (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
    }

    private fun pointInTriangle(p: Point2D, a: Point2D, b: Point2D, c: Point2D): Boolean {
        val c1 = cross(a, b, p)
        val c2 = cross(b, c, p)
        val c3 = cross(c, a, p)
        return c1 >= -1e-5f && c2 >= -1e-5f && c3 >= -1e-5f
    }

    fun formatMeters(meters: Float): String {
        val cm = (meters * 100f).roundToInt()
        return if (cm >= 100) {
            String.format(java.util.Locale.FRANCE, "%.2f m", meters)
        } else {
            "$cm cm"
        }
    }

    fun formatArea(sqMeters: Float): String {
        return String.format(java.util.Locale.FRANCE, "%.1f m²", sqMeters)
    }
}
