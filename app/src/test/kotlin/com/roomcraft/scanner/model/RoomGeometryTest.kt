package com.roomcraft.scanner.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomGeometryTest {

    @Test
    fun rectangularRoomAreaAndPerimeter() {
        val corners = listOf(
            Point2D(0f, 0f),
            Point2D(4f, 0f),
            Point2D(4f, 3f),
            Point2D(0f, 3f)
        )
        assertEquals(12.0f, RoomGeometry.areaSqMeters(corners), 0.001f)
        assertEquals(14.0f, RoomGeometry.perimeterMeters(corners), 0.001f)
    }

    @Test
    fun lShapedRoomAreaAndEarClippingTriangulation() {
        val lRoom = listOf(
            Point2D(0f, 0f),
            Point2D(5f, 0f),
            Point2D(5f, 2f),
            Point2D(2f, 2f),
            Point2D(2f, 4f),
            Point2D(0f, 4f)
        )
        // Area = 5*2 + 2*2 = 14 m²
        assertEquals(14.0f, RoomGeometry.areaSqMeters(lRoom), 0.001f)

        val triangles = RoomGeometry.triangulate(lRoom)
        // Simple polygon with 6 vertices always decomposes into 4 triangles (12 indices)
        assertEquals(12, triangles.size)
        // Sum of triangle areas must equal polygon area
        var triAreaSum = 0f
        for (i in triangles.indices step 3) {
            val a = lRoom[triangles[i]]
            val b = lRoom[triangles[i + 1]]
            val c = lRoom[triangles[i + 2]]
            triAreaSum += RoomGeometry.areaSqMeters(listOf(a, b, c))
        }
        assertEquals(14.0f, triAreaSum, 0.001f)
    }

    @Test
    fun orthogonalSnapLocksNearRightAngle() {
        val corners = listOf(Point2D(0f, 0f), Point2D(4f, 0f))
        // Candidate slightly off 90° (around 86°)
        val candidate = Point2D(4.2f, 3.0f)
        val snapped = RoomGeometry.snapOrthogonal(corners, candidate, toleranceDeg = 14f)
        assertEquals(4.0f, snapped.x, 0.01f)
        assertTrue(snapped.y > 2.9f)
    }

    @Test
    fun resizeWallUpdatesLengthAccurately() {
        val corners = listOf(
            Point2D(0f, 0f),
            Point2D(4f, 0f),
            Point2D(4f, 3f),
            Point2D(0f, 3f)
        )
        val resized = RoomGeometry.resizeWall(corners, wallIndex = 0, newLengthMeters = 5.5f)
        assertEquals(5.5f, RoomGeometry.distance(resized[0], resized[1]), 0.001f)
        assertEquals(16.5f, RoomGeometry.areaSqMeters(resized), 0.001f)
    }
}
