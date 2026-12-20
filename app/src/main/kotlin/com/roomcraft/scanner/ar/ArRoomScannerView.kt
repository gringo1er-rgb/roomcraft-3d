package com.roomcraft.scanner.ar

import android.app.Activity
import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.view.Surface
import android.view.WindowManager
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.Point2D
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import com.roomcraft.scanner.model.WallOpening
import java.util.concurrent.CopyOnWriteArrayList
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.hypot

data class ArScannerHudState(
    val trackingReady: Boolean = false,
    val depthApiActive: Boolean = false,
    val reticleLocked: Boolean = false,
    val nearClosingCorner: Boolean = false,
    val cornerCount: Int = 0,
    val liveSegmentMeters: Float? = null,
    val liveAreaSqMeters: Float = 0f,
    val ceilingHeightMeters: Float = 2.50f,
    val snapOrthogonal: Boolean = true,
    val openingsCount: Int = 0,
    val statusMessage: String = "Visez le sol et bougez lentement le Pixel pour calibrer",
    val errorMessage: String? = null
)

class ArRoomScannerController(
    private val activity: Activity,
    private val onHudUpdate: (ArScannerHudState) -> Unit
) : GLSurfaceView.Renderer {

    private var session: Session? = null
    private var installRequested = false
    private var viewportWidth = 1
    private var viewportHeight = 1
    private var viewportChanged = false

    private val backgroundRenderer = ArCoreBackgroundRenderer()
    private val overlayRenderer = ArOverlayRenderer()

    private val viewMatrix = FloatArray(16)
    private val projMatrix = FloatArray(16)

    private val cornersWorld = CopyOnWriteArrayList<Point2D>()
    private val openings = CopyOnWriteArrayList<WallOpening>()

    @Volatile private var floorY: Float? = null
    @Volatile private var ceilingHeightMeters: Float = 2.50f
    @Volatile private var snapOrthogonal: Boolean = true
    @Volatile private var currentReticleWorld: Point2D? = null
    @Volatile private var currentReticleY: Float? = null
    @Volatile private var depthApiActive: Boolean = false
    @Volatile private var lastCameraY: Float = 0f
    @Volatile private var lastCameraPitchUp: Float = 0f

    private var lastHudDispatchMs = 0L

    fun onResume(glSurfaceView: GLSurfaceView) {
        try {
            if (session == null) {
                val availability = ArCoreApk.getInstance().requestInstall(activity, !installRequested)
                if (availability == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installRequested = true
                    return
                }
                val newSession = Session(activity)
                val config = Config(newSession).apply {
                    planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    focusMode = Config.FocusMode.AUTO
                    updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    lightEstimationMode = Config.LightEstimationMode.ENVIRONMENTAL_HDR
                    if (newSession.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) {
                        depthMode = Config.DepthMode.AUTOMATIC
                        depthApiActive = true
                    } else {
                        depthMode = Config.DepthMode.DISABLED
                        depthApiActive = false
                    }
                }
                newSession.configure(config)
                session = newSession
            }
            session?.resume()
            glSurfaceView.onResume()
        } catch (e: Exception) {
            onHudUpdate(
                ArScannerHudState(
                    errorMessage = "ARCore indisponible sur cet appareil : ${e.localizedMessage ?: e.javaClass.simpleName}"
                )
            )
        }
    }

    fun onPause(glSurfaceView: GLSurfaceView) {
        glSurfaceView.onPause()
        runCatching { session?.pause() }
    }

    fun onDestroy() {
        runCatching { session?.close() }
        session = null
    }

    fun toggleSnapOrthogonal() {
        snapOrthogonal = !snapOrthogonal
        dispatchHud(trackingReady = true, reticleLocked = currentReticleWorld != null)
    }

    fun setCeilingHeight(heightMeters: Float) {
        ceilingHeightMeters = heightMeters.coerceIn(1.9f, 5.0f)
        dispatchHud(trackingReady = true, reticleLocked = currentReticleWorld != null)
    }

    /**
     * Captures ceiling height from current camera hit-test (depth / ceiling plane) or pitch estimate.
     */
    fun captureCeilingHeightFromAim(): Float? {
        val fy = floorY ?: return null
        val aimY = currentReticleY
        if (aimY != null && (aimY - fy) in 1.9f..4.8f) {
            ceilingHeightMeters = aimY - fy
            dispatchHud(trackingReady = true, reticleLocked = true)
            return ceilingHeightMeters
        }
        return null
    }

    /**
     * Places the current reticle point as a new room corner.
     * Returns true if the user tapped near Corner 0 to close the room automatically.
     */
    fun placeCorner(): Boolean {
        val reticle = currentReticleWorld ?: return false
        if (floorY == null) {
            floorY = currentReticleY ?: (lastCameraY - 1.4f)
        }
        if (cornersWorld.size >= 3 && RoomGeometry.distance(reticle, cornersWorld.first()) < 0.35f) {
            return true
        }
        if (cornersWorld.isNotEmpty() && RoomGeometry.distance(reticle, cornersWorld.last()) < 0.15f) {
            return false
        }
        cornersWorld.add(reticle)
        dispatchHud(trackingReady = true, reticleLocked = true)
        return false
    }

    fun undoLastCorner() {
        if (cornersWorld.isNotEmpty()) {
            val removedWallIdx = cornersWorld.size - 2
            cornersWorld.removeAt(cornersWorld.lastIndex)
            openings.removeAll { it.wallIndex >= removedWallIdx }
            if (cornersWorld.isEmpty()) {
                floorY = null
            }
            dispatchHud(trackingReady = true, reticleLocked = currentReticleWorld != null)
        }
    }

    /**
     * Adds a door or window centered on the most recently completed wall (or projected from reticle).
     */
    fun addOpeningOnLastWall(type: OpeningType): Boolean {
        if (cornersWorld.size < 2) return false
        val wallIdx = cornersWorld.size - 2
        val a = cornersWorld[wallIdx]
        val b = cornersWorld[wallIdx + 1]
        val wallLen = RoomGeometry.distance(a, b)
        if (wallLen < 0.7f) return false

        val reticle = currentReticleWorld
        val offset = if (reticle != null) {
            val (_, t) = RoomGeometry.distanceToSegment(reticle, a, b)
            (t * wallLen).coerceIn(0.55f, (wallLen - 0.55f).coerceAtLeast(0.55f))
        } else {
            wallLen * 0.5f
        }

        val opening = when (type) {
            OpeningType.DOOR -> WallOpening(
                wallIndex = wallIdx,
                type = OpeningType.DOOR,
                offsetMeters = offset,
                widthMeters = minOf(0.88f, wallLen * 0.6f),
                heightMeters = minOf(2.05f, ceilingHeightMeters - 0.15f),
                sillHeightMeters = 0f
            )
            OpeningType.WINDOW -> WallOpening(
                wallIndex = wallIdx,
                type = OpeningType.WINDOW,
                offsetMeters = offset,
                widthMeters = minOf(1.30f, wallLen * 0.6f),
                heightMeters = minOf(1.30f, ceilingHeightMeters - 1.0f),
                sillHeightMeters = 0.90f
            )
            OpeningType.ARCHWAY -> WallOpening(
                wallIndex = wallIdx,
                type = OpeningType.ARCHWAY,
                offsetMeters = offset,
                widthMeters = minOf(1.20f, wallLen * 0.6f),
                heightMeters = minOf(2.15f, ceilingHeightMeters - 0.15f),
                sillHeightMeters = 0f
            )
        }
        openings.add(opening)
        dispatchHud(trackingReady = true, reticleLocked = currentReticleWorld != null)
        return true
    }

    fun buildScannedRoom(name: String): RoomProject? {
        if (cornersWorld.size < 3) return null
        val rawCorners = cornersWorld.toList()
        val centered = RoomGeometry.centerPolygon(rawCorners)
        val wasClockwise = RoomGeometry.signedArea(centered) < 0f
        val normalizedCorners = if (wasClockwise) centered.reversed() else centered
        val n = normalizedCorners.size

        // Remap wall indices if polygon winding was reversed
        val remappedOpenings = openings.mapNotNull { op ->
            if (op.wallIndex !in 0 until n) return@mapNotNull null
            if (!wasClockwise) {
                op
            } else {
                // Reversed wall i maps to new wall index (n - 2 - i) mod n and flips offset along wall
                val a = rawCorners[op.wallIndex]
                val b = rawCorners[(op.wallIndex + 1) % n]
                val len = RoomGeometry.distance(a, b)
                val newIdx = ((n - 2 - op.wallIndex) % n + n) % n
                op.copy(
                    wallIndex = newIdx,
                    offsetMeters = (len - op.offsetMeters).coerceIn(0.3f, len - 0.3f)
                )
            }
        }

        return RoomProject(
            name = name.ifBlank { "Pièce scannée" },
            corners = normalizedCorners,
            ceilingHeightMeters = ceilingHeightMeters,
            openings = remappedOpenings,
            scannedWithAr = true
        )
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES30.glClearColor(0.08f, 0.08f, 0.09f, 1.0f)
        backgroundRenderer.createOnGlThread()
        overlayRenderer.createOnGlThread()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        GLES30.glViewport(0, 0, width, height)
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        viewportChanged = true
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        val activeSession = session ?: return

        if (viewportChanged) {
            val rotation = getDisplayRotation()
            activeSession.setDisplayGeometry(rotation, viewportWidth, viewportHeight)
            viewportChanged = false
        }

        try {
            activeSession.setCameraTextureName(backgroundRenderer.textureId)
            val frame = activeSession.update()
            backgroundRenderer.draw(frame)

            val camera = frame.camera
            if (camera.trackingState != TrackingState.TRACKING) {
                maybeDispatchHud(trackingReady = false, reticleLocked = false)
                return
            }

            camera.getViewMatrix(viewMatrix, 0)
            camera.getProjectionMatrix(projMatrix, 0, 0.1f, 30.0f)
            lastCameraY = camera.pose.ty()

            val hit = findBestFloorOrDepthHit(frame)
            val locked = hit != null
            if (hit != null) {
                val rawPt = Point2D(hit.first, hit.third)
                val snappedPt = if (snapOrthogonal && cornersWorld.size >= 2) {
                    RoomGeometry.snapOrthogonal(cornersWorld, rawPt)
                } else {
                    rawPt
                }
                currentReticleWorld = snappedPt
                currentReticleY = hit.second
            } else {
                currentReticleWorld = null
            }

            val fy = floorY ?: currentReticleY ?: (lastCameraY - 1.4f)
            val nearClosing = currentReticleWorld?.let { ret ->
                cornersWorld.size >= 3 && RoomGeometry.distance(ret, cornersWorld.first()) < 0.35f
            } ?: false

            overlayRenderer.draw(
                viewMatrix = viewMatrix,
                projMatrix = projMatrix,
                floorY = fy,
                ceilingHeight = ceilingHeightMeters,
                cornersWorld = cornersWorld,
                openings = openings,
                reticleWorld = currentReticleWorld,
                reticleLocked = locked,
                nearClosing = nearClosing
            )

            maybeDispatchHud(trackingReady = true, reticleLocked = locked)
        } catch (_: Throwable) {
            // Transient camera / session frame exception during pause transitions
        }
    }

    /**
     * Returns (worldX, worldY, worldZ) for the screen center crosshair.
     * Priority:
     * 1. Horizontal upward-facing ARCore Plane
     * 2. ARCore DepthPoint (Pixel 9 Pro Depth API)
     * 3. Ray-plane intersection with locked floorY once corner 1 is anchored
     * 4. Feature Point hit fallback
     */
    private fun findBestFloorOrDepthHit(frame: Frame): Triple<Float, Float, Float>? {
        val cx = viewportWidth * 0.5f
        val cy = viewportHeight * 0.5f
        val hits = frame.hitTest(cx, cy)

        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is Plane &&
                trackable.type == Plane.Type.HORIZONTAL_UPWARD_FACING &&
                trackable.isPoseInPolygon(hit.hitPose)
            ) {
                val p = hit.hitPose
                return Triple(p.tx(), floorY ?: p.ty(), p.tz())
            }
        }

        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is DepthPoint) {
                val p = hit.hitPose
                return Triple(p.tx(), p.ty(), p.tz())
            }
        }

        // If floorY is already locked by corner 1, intersect center camera ray with y = floorY
        val lockedY = floorY
        if (lockedY != null) {
            val camPose = frame.camera.pose
            val origin = floatArrayOf(camPose.tx(), camPose.ty(), camPose.tz())
            val zAxis = camPose.zAxis // backward in OpenGL
            val dirX = -zAxis[0]
            val dirY = -zAxis[1]
            val dirZ = -zAxis[2]
            if (dirY < -0.08f) {
                val t = (lockedY - origin[1]) / dirY
                if (t in 0.25f..12.0f) {
                    return Triple(origin[0] + dirX * t, lockedY, origin[2] + dirZ * t)
                }
            }
        }

        for (hit in hits) {
            val trackable = hit.trackable
            if (trackable is Point && trackable.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL) {
                val p = hit.hitPose
                return Triple(p.tx(), floorY ?: p.ty(), p.tz())
            }
        }
        return null
    }

    private fun maybeDispatchHud(trackingReady: Boolean, reticleLocked: Boolean) {
        val now = System.currentTimeMillis()
        if (now - lastHudDispatchMs < 90L) return
        lastHudDispatchMs = now
        dispatchHud(trackingReady, reticleLocked)
    }

    private fun dispatchHud(trackingReady: Boolean, reticleLocked: Boolean) {
        val ret = currentReticleWorld
        val count = cornersWorld.size
        val liveSeg = if (ret != null && count > 0) RoomGeometry.distance(cornersWorld.last(), ret) else null
        val nearClosing = ret != null && count >= 3 && RoomGeometry.distance(ret, cornersWorld.first()) < 0.35f
        val area = if (count >= 3) RoomGeometry.areaSqMeters(cornersWorld) else 0f

        val status = when {
            !trackingReady -> "Bougez doucement le Pixel pour initialiser le suivi 3D…"
            !reticleLocked -> "Visez le sol au pied d'un mur pour verrouiller la cible"
            count == 0 -> "Visez le 1er coin au sol puis appuyez sur « Placer coin »"
            nearClosing -> "Boucle détectée ! Appuyez sur « Fermer la pièce »"
            count < 3 -> "Visez le coin suivant (${count + 1}) le long de la plinthe"
            else -> "Placez un autre coin ou fermez la pièce (${RoomGeometry.formatArea(area)})"
        }

        onHudUpdate(
            ArScannerHudState(
                trackingReady = trackingReady,
                depthApiActive = depthApiActive,
                reticleLocked = reticleLocked,
                nearClosingCorner = nearClosing,
                cornerCount = count,
                liveSegmentMeters = liveSeg,
                liveAreaSqMeters = area,
                ceilingHeightMeters = ceilingHeightMeters,
                snapOrthogonal = snapOrthogonal,
                openingsCount = openings.size,
                statusMessage = status
            )
        )
    }

    @Suppress("DEPRECATION")
    private fun getDisplayRotation(): Int {
        val wm = activity.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return activity.display?.rotation ?: wm.defaultDisplay?.rotation ?: Surface.ROTATION_0
    }
}
