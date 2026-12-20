package com.roomcraft.scanner.editor2d

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.Point2D
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin

sealed interface PlanSelection {
    data object None : PlanSelection
    data class Wall(val index: Int) : PlanSelection
    data class Corner(val index: Int) : PlanSelection
    data class Furniture(val id: String) : PlanSelection
}

@Composable
fun FloorPlanCanvas(
    room: RoomProject,
    selection: PlanSelection,
    resetViewSignal: Int,
    onSelect: (PlanSelection) -> Unit,
    onMoveCorner: (Int, Point2D) -> Unit,
    onMoveFurniture: (String, Point2D) -> Unit,
    modifier: Modifier = Modifier
) {
    var zoom by remember(room.id, resetViewSignal) { mutableFloatStateOf(1f) }
    var pan by remember(room.id, resetViewSignal) { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(Size(1f, 1f)) }

    val latestRoom by rememberUpdatedState(room)
    val latestSelection by rememberUpdatedState(selection)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val latestOnMoveCorner by rememberUpdatedState(onMoveCorner)
    val latestOnMoveFurniture by rememberUpdatedState(onMoveFurniture)

    fun computeTransform(): Triple<Float, Float, Float> {
        val bounds = RoomGeometry.bounds(latestRoom.corners)
        val baseScale = min(
            (canvasSize.width * 0.68f) / bounds.width,
            (canvasSize.height * 0.62f) / bounds.depth
        ).coerceIn(25f, 320f)
        val pxPerMeter = baseScale * zoom
        val originX = canvasSize.width * 0.5f + pan.x - bounds.centerX * pxPerMeter
        val originY = canvasSize.height * 0.5f + pan.y + bounds.centerY * pxPerMeter
        return Triple(pxPerMeter, originX, originY)
    }

    fun screenToWorld(pt: Offset): Point2D {
        val (scale, ox, oy) = computeTransform()
        return Point2D((pt.x - ox) / scale, (oy - pt.y) / scale)
    }

    var draggingTarget by remember { mutableStateOf<PlanSelection>(PlanSelection.None) }

    val dimTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1D1B18")
            textSize = 31f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val furnitureLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#232A32")
            textSize = 25f
            textAlign = Paint.Align.CENTER
        }
    }
    val areaWatermarkPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#60B85D3B")
            textSize = 46f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF6F3EC))
            .pointerInput(room.id) {
                detectTransformGestures { _, panChange, zoomChange, _ ->
                    if (draggingTarget == PlanSelection.None) {
                        zoom = (zoom * zoomChange).coerceIn(0.45f, 4.0f)
                        pan += panChange
                    }
                }
            }
            .pointerInput(room.id) {
                detectTapGestures { offset ->
                    val world = screenToWorld(offset)
                    val (scale, _, _) = computeTransform()
                    val hitRadiusMeters = 28f / scale

                    // 1. Check furniture first
                    val hitFurn = latestRoom.furniture.lastOrNull { item ->
                        val dx = world.x - item.x
                        val dy = world.y - item.y
                        val rad = -Math.toRadians(item.rotationDeg.toDouble())
                        val lx = (dx * cos(rad) - dy * sin(rad)).toFloat()
                        val ly = (dx * sin(rad) + dy * cos(rad)).toFloat()
                        kotlin.math.abs(lx) <= item.width * 0.5f + 0.08f &&
                            kotlin.math.abs(ly) <= item.depth * 0.5f + 0.08f
                    }
                    if (hitFurn != null) {
                        latestOnSelect(PlanSelection.Furniture(hitFurn.id))
                        return@detectTapGestures
                    }

                    // 2. Check corners
                    val hitCorner = latestRoom.corners.indexOfFirst {
                        RoomGeometry.distance(world, it) <= hitRadiusMeters
                    }
                    if (hitCorner >= 0) {
                        latestOnSelect(PlanSelection.Corner(hitCorner))
                        return@detectTapGestures
                    }

                    // 3. Check walls
                    val walls = RoomGeometry.wallSegments(latestRoom.corners)
                    val hitWall = walls.minByOrNull { w ->
                        RoomGeometry.distanceToSegment(world, w.start, w.end).first
                    }
                    if (hitWall != null &&
                        RoomGeometry.distanceToSegment(world, hitWall.start, hitWall.end).first <= hitRadiusMeters
                    ) {
                        latestOnSelect(PlanSelection.Wall(hitWall.index))
                        return@detectTapGestures
                    }

                    latestOnSelect(PlanSelection.None)
                }
            }
            .pointerInput(room.id) {
                detectDragGestures(
                    onDragStart = { startOffset ->
                        val world = screenToWorld(startOffset)
                        val (scale, _, _) = computeTransform()
                        val hitRadius = 32f / scale

                        // Allow dragging selected furniture or any furniture directly touched
                        val furn = latestRoom.furniture.lastOrNull { item ->
                            hypot(world.x - item.x, world.y - item.y) <=
                                maxOf(item.width, item.depth) * 0.55f
                        }
                        if (furn != null) {
                            draggingTarget = PlanSelection.Furniture(furn.id)
                            latestOnSelect(draggingTarget)
                            return@detectDragGestures
                        }

                        val cornerIdx = latestRoom.corners.indexOfFirst {
                            RoomGeometry.distance(world, it) <= hitRadius
                        }
                        if (cornerIdx >= 0) {
                            draggingTarget = PlanSelection.Corner(cornerIdx)
                            latestOnSelect(draggingTarget)
                            return@detectDragGestures
                        }

                        draggingTarget = PlanSelection.None
                    },
                    onDragEnd = { draggingTarget = PlanSelection.None },
                    onDragCancel = { draggingTarget = PlanSelection.None },
                    onDrag = { change, dragAmount ->
                        val (scale, _, _) = computeTransform()
                        when (val target = draggingTarget) {
                            is PlanSelection.Furniture -> {
                                change.consume()
                                val current = latestRoom.furniture.firstOrNull { it.id == target.id }
                                if (current != null) {
                                    val nx = current.x + dragAmount.x / scale
                                    val ny = current.y - dragAmount.y / scale
                                    latestOnMoveFurniture(target.id, Point2D(nx, ny))
                                }
                            }
                            is PlanSelection.Corner -> {
                                change.consume()
                                val world = screenToWorld(change.position)
                                // Snap to 5 cm grid for clean architectural plans
                                val snapped = Point2D(
                                    round(world.x * 20f) / 20f,
                                    round(world.y * 20f) / 20f
                                )
                                latestOnMoveCorner(target.index, snapped)
                            }
                            else -> {
                                pan += dragAmount
                            }
                        }
                    }
                )
            }
    ) {
        canvasSize = size
        val (scale, originX, originY) = computeTransform()

        fun toScreen(p: Point2D) = Offset(originX + p.x * scale, originY - p.y * scale)

        // 1. Metric grid (0.5m minor, 1.0m major)
        val leftWorld = -originX / scale
        val rightWorld = (size.width - originX) / scale
        val bottomWorld = (originY - size.height) / scale
        val topWorld = originY / scale

        val startGx = floor(leftWorld * 2f).toInt()
        val endGx = floor(rightWorld * 2f).toInt() + 1
        for (gx in startGx..endGx) {
            val sx = originX + (gx * 0.5f) * scale
            val isMajor = gx % 2 == 0
            drawLine(
                color = if (isMajor) Color(0xFFDCD6C9) else Color(0xFFEAE5DB),
                start = Offset(sx, 0f),
                end = Offset(sx, size.height),
                strokeWidth = if (isMajor) 2f else 1f
            )
        }
        val startGy = floor(bottomWorld * 2f).toInt()
        val endGy = floor(topWorld * 2f).toInt() + 1
        for (gy in startGy..endGy) {
            val sy = originY - (gy * 0.5f) * scale
            val isMajor = gy % 2 == 0
            drawLine(
                color = if (isMajor) Color(0xFFDCD6C9) else Color(0xFFEAE5DB),
                start = Offset(0f, sy),
                end = Offset(size.width, sy),
                strokeWidth = if (isMajor) 2f else 1f
            )
        }

        if (room.corners.size < 3) return@Canvas

        // 2. Floor polygon fill
        val floorPath = Path().apply {
            room.corners.forEachIndexed { idx, p ->
                val s = toScreen(p)
                if (idx == 0) moveTo(s.x, s.y) else lineTo(s.x, s.y)
            }
            close()
        }
        drawPath(
            path = floorPath,
            color = Color(room.floorMaterial.baseColorHex).copy(alpha = 0.28f)
        )

        // Center area watermark
        val bounds = RoomGeometry.bounds(room.corners)
        val centerScreen = toScreen(Point2D(bounds.centerX, bounds.centerY))
        drawIntoCanvas { c ->
            c.nativeCanvas.drawText(
                RoomGeometry.formatArea(RoomGeometry.areaSqMeters(room.corners)),
                centerScreen.x,
                centerScreen.y,
                areaWatermarkPaint
            )
        }

        // 3. Furniture footprints
        for (item in room.furniture) {
            val isSelected = (selection as? PlanSelection.Furniture)?.id == item.id
            val center = toScreen(Point2D(item.x, item.y))
            val wPx = item.width * scale
            val dPx = item.depth * scale
            val baseColor = Color(item.colorHex)

            rotate(degrees = -item.rotationDeg, pivot = center) {
                val topLeft = Offset(center.x - wPx * 0.5f, center.y - dPx * 0.5f)
                drawRoundRect(
                    color = baseColor.copy(alpha = if (isSelected) 0.60f else 0.36f),
                    topLeft = topLeft,
                    size = Size(wPx, dPx),
                    cornerRadius = CornerRadius(8f, 8f)
                )
                drawRoundRect(
                    color = if (isSelected) Color(0xFFB85D3B) else Color(0xFF333D47),
                    topLeft = topLeft,
                    size = Size(wPx, dPx),
                    cornerRadius = CornerRadius(8f, 8f),
                    style = Stroke(width = if (isSelected) 5f else 2.5f)
                )
                // Front direction tick (facing -Y in local furniture coordinates => bottom edge on screen)
                drawLine(
                    color = if (isSelected) Color(0xFFB85D3B) else Color(0xFF333D47),
                    start = Offset(center.x - wPx * 0.2f, center.y + dPx * 0.5f - 6f),
                    end = Offset(center.x + wPx * 0.2f, center.y + dPx * 0.5f - 6f),
                    strokeWidth = 3f
                )
            }

            if (wPx > 42f) {
                drawIntoCanvas { c ->
                    c.nativeCanvas.drawText(
                        item.label.take(14),
                        center.x,
                        center.y + 9f,
                        furnitureLabelPaint
                    )
                }
            }
        }

        // 4. Walls, interior paint indicators, openings, and exterior dimensions
        val walls = RoomGeometry.wallSegments(room.corners)
        for (wall in walls) {
            val s1 = toScreen(wall.start)
            val s2 = toScreen(wall.end)
            val isSelectedWall = (selection as? PlanSelection.Wall)?.index == wall.index

            // Subtle paint color indicator along interior side of wall
            val inOff = Offset(wall.inwardNormal.x * 9f, -wall.inwardNormal.y * 9f)
            drawLine(
                color = Color(room.wallColor(wall.index)),
                start = s1 + inOff,
                end = s2 + inOff,
                strokeWidth = 7f,
                cap = StrokeCap.Butt
            )

            // Main architectural wall line
            drawLine(
                color = if (isSelectedWall) Color(0xFFB85D3B) else Color(0xFF1E252D),
                start = s1,
                end = s2,
                strokeWidth = if (isSelectedWall) 15f else 11f,
                cap = StrokeCap.Square
            )

            // Openings on this wall
            val ux = (wall.end.x - wall.start.x) / wall.lengthMeters
            val uy = (wall.end.y - wall.start.y) / wall.lengthMeters
            room.openings.filter { it.wallIndex == wall.index }.forEach { op ->
                val d0 = (op.offsetMeters - op.widthMeters * 0.5f).coerceIn(0f, wall.lengthMeters)
                val d1 = (op.offsetMeters + op.widthMeters * 0.5f).coerceIn(0f, wall.lengthMeters)
                val p1 = toScreen(Point2D(wall.start.x + ux * d0, wall.start.y + uy * d0))
                val p2 = toScreen(Point2D(wall.start.x + ux * d1, wall.start.y + uy * d1))

                // Clear wall gap
                drawLine(color = Color(0xFFF6F3EC), start = p1, end = p2, strokeWidth = 14f)

                when (op.type) {
                    OpeningType.WINDOW -> {
                        drawLine(color = Color(0xFF2E86C1), start = p1, end = p2, strokeWidth = 7f)
                        drawLine(color = Color(0xFFD6EAF8), start = p1, end = p2, strokeWidth = 2.5f)
                    }
                    OpeningType.DOOR -> {
                        val leafLen = op.widthMeters * scale
                        val inVec = Offset(wall.inwardNormal.x, -wall.inwardNormal.y)
                        val leafEnd = p1 + inVec * leafLen
                        drawLine(color = Color(0xFFB85D3B), start = p1, end = leafEnd, strokeWidth = 4f)

                        val startAng = Math.toDegrees(atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())).toFloat()
                        val endAng = Math.toDegrees(atan2(inVec.y.toDouble(), inVec.x.toDouble())).toFloat()
                        var sweep = endAng - startAng
                        while (sweep > 180f) sweep -= 360f
                        while (sweep < -180f) sweep += 360f
                        drawArc(
                            color = Color(0xFFB85D3B),
                            startAngle = startAng,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = Offset(p1.x - leafLen, p1.y - leafLen),
                            size = Size(leafLen * 2f, leafLen * 2f),
                            style = Stroke(
                                width = 2.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                            )
                        )
                    }
                    OpeningType.ARCHWAY -> {
                        drawLine(
                            color = Color(0xFF6B7280),
                            start = p1,
                            end = p2,
                            strokeWidth = 3f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        )
                    }
                }
            }

            // Dimension label outside wall
            val mid = Offset((s1.x + s2.x) * 0.5f, (s1.y + s2.y) * 0.5f)
            val outVec = Offset(-wall.inwardNormal.x, wall.inwardNormal.y)
            val labelPos = mid + outVec * 36f
            val pillSize = Size(124f, 40f)
            drawRoundRect(
                color = if (isSelectedWall) Color(0xFFB85D3B) else Color(0xEEFFFFFF),
                topLeft = Offset(labelPos.x - pillSize.width * 0.5f, labelPos.y - pillSize.height * 0.5f),
                size = pillSize,
                cornerRadius = CornerRadius(14f, 14f)
            )
            drawRoundRect(
                color = if (isSelectedWall) Color(0xFFB85D3B) else Color(0xFFD5CFC3),
                topLeft = Offset(labelPos.x - pillSize.width * 0.5f, labelPos.y - pillSize.height * 0.5f),
                size = pillSize,
                cornerRadius = CornerRadius(14f, 14f),
                style = Stroke(width = 2f)
            )
            dimTextPaint.color = if (isSelectedWall) android.graphics.Color.WHITE else android.graphics.Color.parseColor("#1D1B18")
            drawIntoCanvas { c ->
                c.nativeCanvas.drawText(
                    RoomGeometry.formatMeters(wall.lengthMeters),
                    labelPos.x,
                    labelPos.y + 11f,
                    dimTextPaint
                )
            }
        }

        // 5. Draggable corner handles
        room.corners.forEachIndexed { idx, corner ->
            val pos = toScreen(corner)
            val isSelectedCorner = (selection as? PlanSelection.Corner)?.index == idx
            drawCircle(
                color = if (isSelectedCorner) Color(0xFFB85D3B) else Color.White,
                radius = if (isSelectedCorner) 15f else 10f,
                center = pos
            )
            drawCircle(
                color = if (isSelectedCorner) Color.White else Color(0xFF1E252D),
                radius = if (isSelectedCorner) 15f else 10f,
                center = pos,
                style = Stroke(width = 3.5f)
            )
        }
    }
}
