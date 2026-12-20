package com.roomcraft.scanner.viewer3d

import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import com.roomcraft.scanner.model.FloorMaterial
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.Point2D
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import com.roomcraft.scanner.model.WallSegment
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

enum class Camera3DMode {
    ORBIT_DOLLHOUSE,
    FIRST_PERSON_WALK
}

private class GlMesh(
    val buffer: FloatBuffer,
    val vertexCount: Int
)

private class WallRenderEntry(
    val wallIndex: Int,
    val inwardNormalX: Float,
    val inwardNormalZ: Float,
    val solidMesh: GlMesh,
    val glassMesh: GlMesh?
)

/**
 * Interactive OpenGL ES 3.0 architectural room renderer.
 * Supports:
 * - Orbit "Dollhouse" mode with smart front-wall cutaway
 * - First-person walk-through mode at eye level (1.65 m)
 * - Real 3D door/window wall cutouts + translucent window glass
 * - Procedural tiling floor textures & parametric 3D furniture
 */
class Room3DRenderer : GLSurfaceView.Renderer {

    private val shader = LitShaderProgram()
    private val floorTextures = mutableMapOf<FloorMaterial, Int>()

    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    @Volatile private var pendingRoom: RoomProject? = null
    @Volatile private var selectedFurnitureId: String? = null
    @Volatile private var geometryDirty = true

    @Volatile var cameraMode: Camera3DMode = Camera3DMode.ORBIT_DOLLHOUSE
    @Volatile var wallCutawayEnabled: Boolean = true
    @Volatile var showCeiling: Boolean = false

    // Orbit camera state
    @Volatile private var orbitYawDeg = 38f
    @Volatile private var orbitPitchDeg = 36f
    @Volatile private var orbitDistance = 7.5f
    @Volatile private var targetX = 0f
    @Volatile private var targetZ = 0f

    // First-person walk camera state
    @Volatile private var walkX = 0f
    @Volatile private var walkZ = 0f
    @Volatile private var walkYawDeg = 0f
    @Volatile private var walkPitchDeg = -4f
    @Volatile private var joystickX = 0f
    @Volatile private var joystickY = 0f

    private var lastFrameNanos = 0L

    // Cached compiled geometry
    private var activeRoom: RoomProject? = null
    private var floorMesh: GlMesh? = null
    private var ceilingMesh: GlMesh? = null
    private var wallEntries: List<WallRenderEntry> = emptyList()
    private var furnitureMesh: GlMesh? = null

    fun setRoom(room: RoomProject, selectedItemId: String?) {
        val isNewRoom = pendingRoom?.id != room.id
        pendingRoom = room
        selectedFurnitureId = selectedItemId
        if (isNewRoom) {
            val bounds = RoomGeometry.bounds(room.corners)
            targetX = bounds.centerX
            targetZ = -bounds.centerY
            walkX = bounds.centerX
            walkZ = -bounds.centerY
            orbitDistance = (max(bounds.width, bounds.depth) * 1.45f).coerceIn(4.5f, 14.0f)
        }
        geometryDirty = true
    }

    fun rotateCamera(dxPx: Float, dyPx: Float) {
        if (cameraMode == Camera3DMode.ORBIT_DOLLHOUSE) {
            orbitYawDeg = (orbitYawDeg - dxPx * 0.35f) % 360f
            orbitPitchDeg = (orbitPitchDeg + dyPx * 0.30f).coerceIn(10f, 84f)
        } else {
            walkYawDeg = (walkYawDeg - dxPx * 0.25f) % 360f
            walkPitchDeg = (walkPitchDeg - dyPx * 0.22f).coerceIn(-65f, 65f)
        }
    }

    fun zoomOrbit(scaleFactor: Float) {
        if (cameraMode == Camera3DMode.ORBIT_DOLLHOUSE) {
            orbitDistance = (orbitDistance / scaleFactor).coerceIn(2.6f, 20.0f)
        }
    }

    fun setWalkJoystick(x: Float, y: Float) {
        joystickX = x.coerceIn(-1f, 1f)
        joystickY = y.coerceIn(-1f, 1f)
    }

    fun resetCamera() {
        val room = activeRoom ?: pendingRoom ?: return
        val bounds = RoomGeometry.bounds(room.corners)
        targetX = bounds.centerX
        targetZ = -bounds.centerY
        walkX = bounds.centerX
        walkZ = -bounds.centerY
        orbitYawDeg = 38f
        orbitPitchDeg = 36f
        orbitDistance = (max(bounds.width, bounds.depth) * 1.45f).coerceIn(4.5f, 14.0f)
        walkYawDeg = 0f
        walkPitchDeg = -4f
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.93f, 0.91f, 0.87f, 1.0f)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)
        shader.create()
        floorTextures.clear()
        for (mat in FloorMaterial.entries) {
            floorTextures[mat] = ProceduralTextures.createFloorTexture(mat)
        }
        geometryDirty = true
        lastFrameNanos = System.nanoTime()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        val aspect = width.toFloat() / height.coerceAtLeast(1).toFloat()
        Matrix.perspectiveM(projMatrix, 0, 52f, aspect, 0.1f, 60f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val now = System.nanoTime()
        val dt = ((now - lastFrameNanos) / 1e9f).coerceIn(0.001f, 0.08f)
        lastFrameNanos = now

        if (geometryDirty) {
            val room = pendingRoom
            if (room != null) {
                rebuildRoomGeometry(room)
                activeRoom = room
            }
            geometryDirty = false
        }

        // Update walk position from joystick
        if (cameraMode == Camera3DMode.FIRST_PERSON_WALK && (joystickX != 0f || joystickY != 0f)) {
            val yawRad = Math.toRadians(walkYawDeg.toDouble())
            val forwardX = sin(yawRad).toFloat()
            val forwardZ = -cos(yawRad).toFloat()
            val rightX = cos(yawRad).toFloat()
            val rightZ = sin(yawRad).toFloat()
            val speed = 2.4f
            val nextX = walkX + (forwardX * joystickY + rightX * joystickX) * speed * dt
            val nextZ = walkZ + (forwardZ * joystickY + rightZ * joystickX) * speed * dt

            // Keep walker roughly within room bounds (+0.4m margin so doorways feel natural)
            val room = activeRoom
            if (room != null) {
                val b = RoomGeometry.bounds(room.corners)
                walkX = nextX.coerceIn(b.minX + 0.18f, b.maxX - 0.18f)
                walkZ = nextZ.coerceIn(-b.maxY + 0.18f, -b.minY - 0.18f)
            } else {
                walkX = nextX
                walkZ = nextZ
            }
        }

        // Background sky color
        if (cameraMode == Camera3DMode.FIRST_PERSON_WALK) {
            GLES30.glClearColor(0.84f, 0.90f, 0.96f, 1.0f)
        } else {
            GLES30.glClearColor(0.94f, 0.92f, 0.88f, 1.0f)
        }
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        val camPos = computeCameraMatrix()
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES30.glUseProgram(shader.programId)
        GLES30.glUniformMatrix4fv(shader.uMvp, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(shader.uModel, 1, false, modelMatrix, 0)
        GLES30.glUniform3f(shader.uLightDir, 0.45f, 0.85f, 0.35f)

        val room = activeRoom ?: return

        // 1. Floor (textured)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        floorMesh?.let { mesh ->
            val texId = floorTextures[room.floorMaterial] ?: 0
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            GLES30.glUniform1i(shader.uTexture, 0)
            GLES30.glUniform1i(shader.uUseTexture, 1)
            GLES30.glUniform1f(shader.uAlpha, 1.0f)
            drawMesh(mesh)
        }

        // 2. Ceiling (visible in Walk mode or if explicitly toggled on)
        if (showCeiling || cameraMode == Camera3DMode.FIRST_PERSON_WALK) {
            ceilingMesh?.let { mesh ->
                GLES30.glUniform1i(shader.uUseTexture, 0)
                GLES30.glUniform1f(shader.uAlpha, 1.0f)
                drawMesh(mesh)
            }
        }

        // 3. Walls (with smart dollhouse cutaway)
        GLES30.glUniform1i(shader.uUseTexture, 0)
        val camToCenterX = targetX - camPos[0]
        val camToCenterZ = targetZ - camPos[2]

        for (entry in wallEntries) {
            val dotWithCamDir = entry.inwardNormalX * camToCenterX + entry.inwardNormalZ * camToCenterZ
            val shouldCutaway = cameraMode == Camera3DMode.ORBIT_DOLLHOUSE &&
                wallCutawayEnabled &&
                dotWithCamDir > 0.25f

            if (!shouldCutaway) {
                GLES30.glUniform1f(shader.uAlpha, 1.0f)
                drawMesh(entry.solidMesh)
            }
        }

        // 4. Furniture
        furnitureMesh?.let { mesh ->
            GLES30.glUniform1i(shader.uUseTexture, 0)
            GLES30.glUniform1f(shader.uAlpha, 1.0f)
            drawMesh(mesh)
        }

        // 5. Window glass panes (alpha blended)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        for (entry in wallEntries) {
            val dotWithCamDir = entry.inwardNormalX * camToCenterX + entry.inwardNormalZ * camToCenterZ
            val shouldCutaway = cameraMode == Camera3DMode.ORBIT_DOLLHOUSE &&
                wallCutawayEnabled &&
                dotWithCamDir > 0.25f
            if (!shouldCutaway) {
                entry.glassMesh?.let { glass ->
                    GLES30.glUniform1f(shader.uAlpha, 0.34f)
                    drawMesh(glass)
                }
            }
        }
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun computeCameraMatrix(): FloatArray {
        if (cameraMode == Camera3DMode.ORBIT_DOLLHOUSE) {
            val yawRad = Math.toRadians(orbitYawDeg.toDouble())
            val pitchRad = Math.toRadians(orbitPitchDeg.toDouble())
            val horiz = (cos(pitchRad) * orbitDistance).toFloat()
            val eyeX = targetX + (sin(yawRad) * horiz).toFloat()
            val eyeY = 1.0f + (sin(pitchRad) * orbitDistance).toFloat()
            val eyeZ = targetZ + (cos(yawRad) * horiz).toFloat()
            Matrix.setLookAtM(viewMatrix, 0, eyeX, eyeY, eyeZ, targetX, 0.85f, targetZ, 0f, 1f, 0f)
            return floatArrayOf(eyeX, eyeY, eyeZ)
        } else {
            val eyeY = 1.65f
            val yawRad = Math.toRadians(walkYawDeg.toDouble())
            val pitchRad = Math.toRadians(walkPitchDeg.toDouble())
            val dirX = (sin(yawRad) * cos(pitchRad)).toFloat()
            val dirY = sin(pitchRad).toFloat()
            val dirZ = (-cos(yawRad) * cos(pitchRad)).toFloat()
            Matrix.setLookAtM(
                viewMatrix, 0,
                walkX, eyeY, walkZ,
                walkX + dirX, eyeY + dirY, walkZ + dirZ,
                0f, 1f, 0f
            )
            return floatArrayOf(walkX, eyeY, walkZ)
        }
    }

    private fun drawMesh(mesh: GlMesh) {
        if (mesh.vertexCount == 0) return
        val stride = 11 * 4
        val buf = mesh.buffer

        buf.position(0)
        GLES30.glEnableVertexAttribArray(shader.aPos)
        GLES30.glVertexAttribPointer(shader.aPos, 3, GLES30.GL_FLOAT, false, stride, buf)

        buf.position(3)
        GLES30.glEnableVertexAttribArray(shader.aNormal)
        GLES30.glVertexAttribPointer(shader.aNormal, 3, GLES30.GL_FLOAT, false, stride, buf)

        buf.position(6)
        GLES30.glEnableVertexAttribArray(shader.aUv)
        GLES30.glVertexAttribPointer(shader.aUv, 2, GLES30.GL_FLOAT, false, stride, buf)

        buf.position(8)
        GLES30.glEnableVertexAttribArray(shader.aColor)
        GLES30.glVertexAttribPointer(shader.aColor, 3, GLES30.GL_FLOAT, false, stride, buf)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, mesh.vertexCount)

        GLES30.glDisableVertexAttribArray(shader.aPos)
        GLES30.glDisableVertexAttribArray(shader.aNormal)
        GLES30.glDisableVertexAttribArray(shader.aUv)
        GLES30.glDisableVertexAttribArray(shader.aColor)
    }

    private fun rebuildRoomGeometry(room: RoomProject) {
        if (room.corners.size < 3) return

        // 1. Floor mesh (triangulated for arbitrary L-shaped / concave polygons)
        val tris = RoomGeometry.triangulate(room.corners)
        val floorBuf = MeshBuffer()
        val ceilBuf = MeshBuffer()
        val cR = ((room.ceilingColorHex shr 16) and 0xFF) / 255f
        val cG = ((room.ceilingColorHex shr 8) and 0xFF) / 255f
        val cB = (room.ceilingColorHex and 0xFF) / 255f

        for (i in tris.indices step 3) {
            val p0 = room.corners[tris[i]]
            val p1 = room.corners[tris[i + 1]]
            val p2 = room.corners[tris[i + 2]]

            floorBuf.addVertex(p0.x, 0f, -p0.y, 0f, 1f, 0f, p0.x * 0.7f, p0.y * 0.7f, 1f, 1f, 1f)
            floorBuf.addVertex(p1.x, 0f, -p1.y, 0f, 1f, 0f, p1.x * 0.7f, p1.y * 0.7f, 1f, 1f, 1f)
            floorBuf.addVertex(p2.x, 0f, -p2.y, 0f, 1f, 0f, p2.x * 0.7f, p2.y * 0.7f, 1f, 1f, 1f)

            ceilBuf.addVertex(p0.x, room.ceilingHeightMeters, -p0.y, 0f, -1f, 0f, 0f, 0f, cR, cG, cB)
            ceilBuf.addVertex(p2.x, room.ceilingHeightMeters, -p2.y, 0f, -1f, 0f, 0f, 0f, cR, cG, cB)
            ceilBuf.addVertex(p1.x, room.ceilingHeightMeters, -p1.y, 0f, -1f, 0f, 0f, 0f, cR, cG, cB)
        }
        floorMesh = toGlMesh(floorBuf)
        ceilingMesh = toGlMesh(ceilBuf)

        // 2. Walls with thickness (0.10m), baseboards, and real cutout openings
        val wallThick = 0.10f
        val walls = RoomGeometry.wallSegments(room.corners)
        wallEntries = walls.map { wall ->
            buildWallEntry(room, wall, wallThick)
        }

        // 3. Furniture
        val furnBuf = MeshBuffer()
        for (item in room.furniture) {
            FurnitureMeshBuilder.appendFurniture(furnBuf, item, item.id == selectedFurnitureId)
        }
        furnitureMesh = toGlMesh(furnBuf)
    }

    private fun buildWallEntry(room: RoomProject, wall: WallSegment, thickness: Float): WallRenderEntry {
        val solid = MeshBuffer()
        val glass = MeshBuffer()
        val h = room.ceilingHeightMeters
        val wallColor = room.wallColor(wall.index)
        val extColor = 0xFFD9D5CEL
        val baseboardColor = 0xFFF2F0ECL
        val frameColor = 0xFFEDE8DFL

        val ux = (wall.end.x - wall.start.x) / wall.lengthMeters
        val uy = (wall.end.y - wall.start.y) / wall.lengthMeters
        // Inward normal in GL world (X = x, Z = -y)
        val inNx = wall.inwardNormal.x
        val inNz = -wall.inwardNormal.y
        val outNx = -inNx
        val outNz = -inNz

        fun addWallPanel(d0: Float, d1: Float, y0: Float, y1: Float, interiorHex: Long) {
            if (d1 - d0 < 0.01f || y1 - y0 < 0.01f) return
            val ax = wall.start.x + ux * d0
            val az = -(wall.start.y + uy * d0)
            val bx = wall.start.x + ux * d1
            val bz = -(wall.start.y + uy * d1)

            val eax = ax + outNx * thickness
            val eaz = az + outNz * thickness
            val ebx = bx + outNx * thickness
            val ebz = bz + outNz * thickness

            val ir = ((interiorHex shr 16) and 0xFF) / 255f
            val ig = ((interiorHex shr 8) and 0xFF) / 255f
            val ib = (interiorHex and 0xFF) / 255f

            val er = ((extColor shr 16) and 0xFF) / 255f
            val eg = ((extColor shr 8) and 0xFF) / 255f
            val eb = (extColor and 0xFF) / 255f

            // Interior face
            solid.addQuad(
                ax, y0, az, 0f, 0f,
                bx, y0, bz, 1f, 0f,
                bx, y1, bz, 1f, 1f,
                ax, y1, az, 0f, 1f,
                inNx, 0f, inNz, ir, ig, ib
            )
            // Exterior face
            solid.addQuad(
                ebx, y0, ebz, 0f, 0f,
                eax, y0, eaz, 1f, 0f,
                eax, y1, eaz, 1f, 1f,
                ebx, y1, ebz, 0f, 1f,
                outNx, 0f, outNz, er, eg, eb
            )
            // Top cap
            solid.addQuad(
                ax, y1, az, 0f, 0f,
                bx, y1, bz, 1f, 0f,
                ebx, y1, ebz, 1f, 1f,
                eax, y1, eaz, 0f, 1f,
                0f, 1f, 0f, er * 0.95f, eg * 0.95f, eb * 0.95f
            )
            // Left & right jamb caps
            solid.addQuad(
                eax, y0, eaz, 0f, 0f,
                ax, y0, az, 1f, 0f,
                ax, y1, az, 1f, 1f,
                eax, y1, eaz, 0f, 1f,
                -ux, 0f, uy, er, eg, eb
            )
            solid.addQuad(
                bx, y0, bz, 0f, 0f,
                ebx, y0, ebz, 1f, 0f,
                ebx, y1, ebz, 1f, 1f,
                bx, y1, bz, 0f, 1f,
                ux, 0f, -uy, er, eg, eb
            )
        }

        val openings = room.openings
            .filter { it.wallIndex == wall.index }
            .sortedBy { it.offsetMeters }

        var cursor = 0f
        for (op in openings) {
            val opStart = (op.offsetMeters - op.widthMeters * 0.5f).coerceIn(cursor, wall.lengthMeters)
            val opEnd = (op.offsetMeters + op.widthMeters * 0.5f).coerceIn(opStart, wall.lengthMeters)

            // Full-height wall segment before this opening
            if (opStart - cursor > 0.01f) {
                addWallPanel(cursor, opStart, 0f, 0.10f, baseboardColor)
                addWallPanel(cursor, opStart, 0.10f, h, wallColor)
            }

            // Apron below window sill
            val sill = op.sillHeightMeters.coerceIn(0f, h - 0.2f)
            val topY = (sill + op.heightMeters).coerceIn(sill + 0.2f, h)
            if (sill > 0.02f) {
                addWallPanel(opStart, opEnd, 0f, min(0.10f, sill), baseboardColor)
                if (sill > 0.10f) {
                    addWallPanel(opStart, opEnd, 0.10f, sill, wallColor)
                }
            }
            // Lintel above opening
            if (h - topY > 0.02f) {
                addWallPanel(opStart, opEnd, topY, h, wallColor)
            }

            // Crisp frame around opening + window glass
            if (op.type == OpeningType.WINDOW) {
                val ax = wall.start.x + ux * opStart + outNx * (thickness * 0.5f)
                val az = -(wall.start.y + uy * opStart) + outNz * (thickness * 0.5f)
                val bx = wall.start.x + ux * opEnd + outNx * (thickness * 0.5f)
                val bz = -(wall.start.y + uy * opEnd) + outNz * (thickness * 0.5f)
                glass.addQuad(
                    ax, sill, az, 0f, 0f,
                    bx, sill, bz, 1f, 0f,
                    bx, topY, bz, 1f, 1f,
                    ax, topY, az, 0f, 1f,
                    inNx, 0f, inNz, 0.60f, 0.82f, 0.95f
                )
                // Window sill ledge
                addWallPanel(opStart, opEnd, sill, sill + 0.04f, frameColor)
            } else if (op.type == OpeningType.DOOR) {
                // Subtle door frame lintel trim
                addWallPanel(opStart, opEnd, topY - 0.04f, topY, frameColor)
            }

            cursor = opEnd
        }

        // Remaining wall after last opening
        if (wall.lengthMeters - cursor > 0.01f) {
            addWallPanel(cursor, wall.lengthMeters, 0f, 0.10f, baseboardColor)
            addWallPanel(cursor, wall.lengthMeters, 0.10f, h, wallColor)
        }

        return WallRenderEntry(
            wallIndex = wall.index,
            inwardNormalX = inNx,
            inwardNormalZ = inNz,
            solidMesh = toGlMesh(solid),
            glassMesh = if (glass.vertexCount > 0) toGlMesh(glass) else null
        )
    }

    private fun toGlMesh(buf: MeshBuffer): GlMesh {
        val arr = buf.toFloatArray()
        val fb = ByteBuffer.allocateDirect(arr.size * 4)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .apply {
                put(arr)
                position(0)
            }
        return GlMesh(fb, buf.vertexCount)
    }
}
