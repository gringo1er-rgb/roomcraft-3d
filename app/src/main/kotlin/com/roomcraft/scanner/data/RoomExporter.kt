package com.roomcraft.scanner.data

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

object RoomExporter {

    private fun exportsDir(context: Context): File =
        File(context.cacheDir, "exports").apply { mkdirs() }

    private fun safeFileName(name: String): String =
        name.lowercase(Locale.FRANCE)
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "plan_piece" }

    fun shareExport(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Plan 2D/3D - ${file.nameWithoutExtension}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Exporter / Partager le plan")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    /**
     * Generates a clean A4 landscape architectural PDF with dimension lines, openings, furniture,
     * scale bar, and surface summary.
     */
    fun exportPdf(context: Context, room: RoomProject): File {
        val pdf = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        canvas.drawColor(Color.WHITE)

        // Outer architectural border
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B3440")
            style = Paint.Style.STROKE
            strokeWidth = 1.5f
        }
        canvas.drawRect(24f, 24f, pageWidth - 24f, pageHeight - 24f, borderPaint)

        // Sidebar cartouche on the right (width 210pt)
        val planRight = pageWidth - 234f
        canvas.drawLine(planRight, 24f, planRight, pageHeight - 24f, borderPaint)

        drawPdfTitleBlock(canvas, room, planRight + 14f, 44f, pageWidth - 36f)
        drawPdfPlan(canvas, room, RectF(52f, 52f, planRight - 28f, pageHeight - 62f))

        pdf.finishPage(page)

        val file = File(exportsDir(context), "${safeFileName(room.name)}_plan2d.pdf")
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()
        return file
    }

    private fun drawPdfTitleBlock(canvas: Canvas, room: RoomProject, left: Float, top: Float, right: Float) {
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1B18")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B85D3B")
            textSize = 10f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#5C6470")
            textSize = 9.5f
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1B18")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val divider = Paint().apply {
            color = Color.parseColor("#D8DDE3")
            strokeWidth = 1f
        }

        var y = top
        canvas.drawText("ROOMCRAFT 3D", left, y, subtitlePaint)
        y += 18f
        canvas.drawText(room.name.take(24), left, y, titlePaint)
        y += 14f
        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale.FRANCE).format(Date())
        canvas.drawText("Plan architectural 2D • $dateStr", left, y, labelPaint)
        y += 14f
        canvas.drawLine(left, y, right, y, divider)
        y += 18f

        val area = RoomGeometry.areaSqMeters(room.corners)
        val perim = RoomGeometry.perimeterMeters(room.corners)
        val wallArea = RoomGeometry.netWallAreaSqMeters(room)

        fun stat(label: String, value: String) {
            canvas.drawText(label, left, y, labelPaint)
            y += 13f
            canvas.drawText(value, left, y, valPaint)
            y += 18f
        }

        stat("Surface au sol", RoomGeometry.formatArea(area))
        stat("Périmètre", RoomGeometry.formatMeters(perim))
        stat("Hauteur sous plafond", RoomGeometry.formatMeters(room.ceilingHeightMeters))
        stat("Murs à peindre (net)", RoomGeometry.formatArea(wallArea))
        stat("Sol", room.floorMaterial.labelFr)

        canvas.drawLine(left, y - 4f, right, y - 4f, divider)
        y += 12f
        canvas.drawText("MOBILIER (${room.furniture.size})", left, y, subtitlePaint)
        y += 14f

        val itemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B3440")
            textSize = 8.5f
        }
        room.furniture.take(14).forEach { f ->
            val dims = "${(f.width * 100).toInt()}×${(f.depth * 100).toInt()} cm"
            canvas.drawText("• ${f.label.take(18)} ($dims)", left, y, itemPaint)
            y += 13f
        }
    }

    private fun drawPdfPlan(canvas: Canvas, room: RoomProject, rect: RectF) {
        if (room.corners.size < 3) return
        val bounds = RoomGeometry.bounds(room.corners)
        val scale = min(
            (rect.width() - 90f) / bounds.width,
            (rect.height() - 90f) / bounds.depth
        )
        val offsetX = rect.centerX() - bounds.centerX * scale
        val offsetY = rect.centerY() + bounds.centerY * scale

        fun toScreenX(mx: Float) = offsetX + mx * scale
        fun toScreenY(my: Float) = offsetY - my * scale

        // Subtle 0.5m grid
        val gridPaint = Paint().apply {
            color = Color.parseColor("#EEF1F4")
            strokeWidth = 0.7f
        }
        val minGx = kotlin.math.floor(bounds.minX.toDouble()).toInt() - 1
        val maxGx = kotlin.math.ceil(bounds.maxX.toDouble()).toInt() + 1
        val minGy = kotlin.math.floor(bounds.minY.toDouble()).toInt() - 1
        val maxGy = kotlin.math.ceil(bounds.maxY.toDouble()).toInt() + 1
        for (gx in minGx..maxGx) {
            val sx = toScreenX(gx.toFloat())
            if (sx in rect.left..rect.right) canvas.drawLine(sx, rect.top, sx, rect.bottom, gridPaint)
        }
        for (gy in minGy..maxGy) {
            val sy = toScreenY(gy.toFloat())
            if (sy in rect.top..rect.bottom) canvas.drawLine(rect.left, sy, rect.right, sy, gridPaint)
        }

        // Floor fill
        val floorPath = Path().apply {
            room.corners.forEachIndexed { idx, p ->
                if (idx == 0) moveTo(toScreenX(p.x), toScreenY(p.y))
                else lineTo(toScreenX(p.x), toScreenY(p.y))
            }
            close()
        }
        val floorFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FAF6F0")
            style = Paint.Style.FILL
        }
        canvas.drawPath(floorPath, floorFill)

        // Furniture footprints
        val furnFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
        }
        val furnStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#38424D")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val furnText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2B3440")
            textSize = 7.5f
            textAlign = Paint.Align.CENTER
        }
        for (item in room.furniture) {
            canvas.save()
            canvas.translate(toScreenX(item.x), toScreenY(item.y))
            canvas.rotate(-item.rotationDeg)
            val hw = item.width * 0.5f * scale
            val hd = item.depth * 0.5f * scale
            furnFill.color = Color.argb(
                70,
                ((item.colorHex shr 16) and 0xFF).toInt(),
                ((item.colorHex shr 8) and 0xFF).toInt(),
                (item.colorHex and 0xFF).toInt()
            )
            val box = RectF(-hw, -hd, hw, hd)
            canvas.drawRoundRect(box, 3f, 3f, furnFill)
            canvas.drawRoundRect(box, 3f, 3f, furnStroke)
            canvas.drawText(item.label.take(14), 0f, 3f, furnText)
            canvas.restore()
        }

        // Walls + openings + dimension lines
        val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D242C")
            style = Paint.Style.STROKE
            strokeWidth = 5f
            strokeCap = Paint.Cap.SQUARE
        }
        val doorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B85D3B")
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        }
        val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B85D3B")
            style = Paint.Style.STROKE
            strokeWidth = 1f
            pathEffect = DashPathEffect(floatArrayOf(4f, 4f), 0f)
        }
        val winPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#3B82B8")
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }
        val dimTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1B18")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val walls = RoomGeometry.wallSegments(room.corners)
        for (wall in walls) {
            val sx1 = toScreenX(wall.start.x)
            val sy1 = toScreenY(wall.start.y)
            val sx2 = toScreenX(wall.end.x)
            val sy2 = toScreenY(wall.end.y)
            canvas.drawLine(sx1, sy1, sx2, sy2, wallPaint)

            // Draw openings over wall
            val wallOpenings = room.openings.filter { it.wallIndex == wall.index }
            val ux = (wall.end.x - wall.start.x) / wall.lengthMeters
            val uy = (wall.end.y - wall.start.y) / wall.lengthMeters
            for (op in wallOpenings) {
                val d0 = (op.offsetMeters - op.widthMeters * 0.5f).coerceIn(0f, wall.lengthMeters)
                val d1 = (op.offsetMeters + op.widthMeters * 0.5f).coerceIn(0f, wall.lengthMeters)
                val ox1 = toScreenX(wall.start.x + ux * d0)
                val oy1 = toScreenY(wall.start.y + uy * d0)
                val ox2 = toScreenX(wall.start.x + ux * d1)
                val oy2 = toScreenY(wall.start.y + uy * d1)

                val erase = Paint().apply {
                    color = Color.WHITE
                    strokeWidth = 6.5f
                }
                canvas.drawLine(ox1, oy1, ox2, oy2, erase)

                if (op.type == OpeningType.WINDOW) {
                    canvas.drawLine(ox1, oy1, ox2, oy2, winPaint)
                } else if (op.type == OpeningType.DOOR) {
                    val leafLen = op.widthMeters * scale
                    val inX = wall.inwardNormal.x
                    val inY = -wall.inwardNormal.y // screen Y inverted
                    canvas.drawLine(ox1, oy1, ox1 + inX * leafLen, oy1 + inY * leafLen, doorPaint)
                    val startAngle = Math.toDegrees(atan2((oy2 - oy1).toDouble(), (ox2 - ox1).toDouble())).toFloat()
                    val endAngle = Math.toDegrees(atan2(inY.toDouble(), inX.toDouble())).toFloat()
                    var sweep = endAngle - startAngle
                    while (sweep > 180f) sweep -= 360f
                    while (sweep < -180f) sweep += 360f
                    canvas.drawArc(
                        RectF(ox1 - leafLen, oy1 - leafLen, ox1 + leafLen, oy1 + leafLen),
                        startAngle,
                        sweep,
                        false,
                        arcPaint
                    )
                }
            }

            // Dimension text offset outward from wall
            val midX = (sx1 + sx2) * 0.5f
            val midY = (sy1 + sy2) * 0.5f
            val outX = -wall.inwardNormal.x
            val outY = wall.inwardNormal.y // screen Y inverted so inwardNormal.y flips sign
            canvas.drawText(
                RoomGeometry.formatMeters(wall.lengthMeters),
                midX + outX * 18f,
                midY + outY * 18f + 3f,
                dimTextPaint
            )
        }

        // Scale bar at bottom-left of plan area
        val barX = rect.left
        val barY = rect.bottom + 20f
        val oneMeterPx = scale
        canvas.drawLine(barX, barY, barX + oneMeterPx, barY, wallPaint.apply { strokeWidth = 2f })
        canvas.drawLine(barX, barY - 4f, barX, barY + 4f, wallPaint)
        canvas.drawLine(barX + oneMeterPx, barY - 4f, barX + oneMeterPx, barY + 4f, wallPaint)
        canvas.drawText("1,00 m", barX + oneMeterPx * 0.5f, barY - 7f, dimTextPaint)
    }

    /**
     * Generates a clean scalable vector graphic (SVG) floor plan.
     */
    fun exportSvg(context: Context, room: RoomProject): File {
        val bounds = RoomGeometry.bounds(room.corners)
        val scale = 120f // 120px per meter
        val pad = 90f
        val width = (bounds.width * scale + pad * 2f).toInt().coerceAtLeast(400)
        val height = (bounds.depth * scale + pad * 2f).toInt().coerceAtLeast(400)

        fun sx(x: Float) = (x - bounds.minX) * scale + pad
        fun sy(y: Float) = (bounds.maxY - y) * scale + pad

        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<svg xmlns="http://www.w3.org/2000/svg" width="$width" height="$height" viewBox="0 0 $width $height">""")
        sb.appendLine("""  <rect width="100%" height="100%" fill="#FFFFFF"/>""")

        val pts = room.corners.joinToString(" ") {
            String.format(Locale.US, "%.1f,%.1f", sx(it.x), sy(it.y))
        }
        sb.appendLine("""  <polygon points="$pts" fill="#FAF6F0" stroke="#1D242C" stroke-width="6" stroke-linejoin="miter"/>""")

        // Furniture
        for (f in room.furniture) {
            val fx = sx(f.x)
            val fy = sy(f.y)
            val fw = f.width * scale
            val fd = f.depth * scale
            val hex = String.format("#%06X", f.colorHex and 0xFFFFFF)
            sb.appendLine(
                String.format(
                    Locale.US,
                    """  <g transform="translate(%.1f,%.1f) rotate(%.1f)">""",
                    fx, fy, -f.rotationDeg
                )
            )
            sb.appendLine(
                String.format(
                    Locale.US,
                    """    <rect x="%.1f" y="%.1f" width="%.1f" height="%.1f" rx="4" fill="%s" fill-opacity="0.32" stroke="#2F3B47" stroke-width="1.5"/>""",
                    -fw * 0.5f, -fd * 0.5f, fw, fd, hex
                )
            )
            sb.appendLine("""    <text x="0" y="4" font-family="sans-serif" font-size="11" fill="#1D1B18" text-anchor="middle">${escapeXml(f.label)}</text>""")
            sb.appendLine("""  </g>""")
        }

        // Openings & dimensions
        for (wall in RoomGeometry.wallSegments(room.corners)) {
            val ux = (wall.end.x - wall.start.x) / wall.lengthMeters
            val uy = (wall.end.y - wall.start.y) / wall.lengthMeters
            room.openings.filter { it.wallIndex == wall.index }.forEach { op ->
                val d0 = (op.offsetMeters - op.widthMeters * 0.5f).coerceIn(0f, wall.lengthMeters)
                val d1 = (op.offsetMeters + op.widthMeters * 0.5f).coerceIn(0f, wall.lengthMeters)
                val x1 = sx(wall.start.x + ux * d0)
                val y1 = sy(wall.start.y + uy * d0)
                val x2 = sx(wall.start.x + ux * d1)
                val y2 = sy(wall.start.y + uy * d1)
                val color = if (op.type == OpeningType.WINDOW) "#3B82B8" else "#B85D3B"
                sb.appendLine(
                    String.format(
                        Locale.US,
                        """  <line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="#FFFFFF" stroke-width="8"/>""",
                        x1, y1, x2, y2
                    )
                )
                sb.appendLine(
                    String.format(
                        Locale.US,
                        """  <line x1="%.1f" y1="%.1f" x2="%.1f" y2="%.1f" stroke="%s" stroke-width="3.5"/>""",
                        x1, y1, x2, y2, color
                    )
                )
            }
            val mx = sx((wall.start.x + wall.end.x) * 0.5f) - wall.inwardNormal.x * 24f
            val my = sy((wall.start.y + wall.end.y) * 0.5f) + wall.inwardNormal.y * 24f
            sb.appendLine(
                String.format(
                    Locale.US,
                    """  <text x="%.1f" y="%.1f" font-family="sans-serif" font-size="13" font-weight="bold" fill="#1D1B18" text-anchor="middle">%s</text>""",
                    mx, my, RoomGeometry.formatMeters(wall.lengthMeters)
                )
            )
        }

        val cx = sx(bounds.centerX)
        val cy = sy(bounds.centerY)
        sb.appendLine(
            String.format(
                Locale.US,
                """  <text x="%.1f" y="%.1f" font-family="sans-serif" font-size="16" font-weight="bold" fill="#B85D3B" text-anchor="middle">%s — %s</text>""",
                cx, cy, escapeXml(room.name), RoomGeometry.formatArea(RoomGeometry.areaSqMeters(room.corners))
            )
        )
        sb.appendLine("</svg>")

        val file = File(exportsDir(context), "${safeFileName(room.name)}_plan2d.svg")
        file.writeText(sb.toString())
        return file
    }

    /**
     * Exports the 3D room (floor, walls, and furniture) as a standard Wavefront .OBJ mesh.
     */
    fun exportObj(context: Context, room: RoomProject): File {
        val sb = StringBuilder()
        sb.appendLine("# RoomCraft 3D Export - ${room.name}")
        sb.appendLine("# Units: meters (Y up)")

        var vOffset = 1

        // 1. Floor
        sb.appendLine("o Floor")
        for (c in room.corners) {
            sb.appendLine(String.format(Locale.US, "v %.4f 0.0000 %.4f", c.x, -c.y))
        }
        val tris = RoomGeometry.triangulate(room.corners)
        for (i in tris.indices step 3) {
            sb.appendLine("f ${vOffset + tris[i]} ${vOffset + tris[i + 1]} ${vOffset + tris[i + 2]}")
        }
        vOffset += room.corners.size

        // 2. Walls (with height)
        sb.appendLine("o Walls")
        val h = room.ceilingHeightMeters
        for (wall in RoomGeometry.wallSegments(room.corners)) {
            val a = wall.start
            val b = wall.end
            sb.appendLine(String.format(Locale.US, "v %.4f 0.0000 %.4f", a.x, -a.y))
            sb.appendLine(String.format(Locale.US, "v %.4f 0.0000 %.4f", b.x, -b.y))
            sb.appendLine(String.format(Locale.US, "v %.4f %.4f %.4f", b.x, h, -b.y))
            sb.appendLine(String.format(Locale.US, "v %.4f %.4f %.4f", a.x, h, -a.y))
            sb.appendLine("f $vOffset ${vOffset + 1} ${vOffset + 2} ${vOffset + 3}")
            vOffset += 4
        }

        // 3. Furniture bounding volumes
        for (item in room.furniture) {
            sb.appendLine("o ${safeFileName(item.label)}")
            val rad = Math.toRadians(item.rotationDeg.toDouble())
            val cosR = cos(rad).toFloat()
            val sinR = sin(rad).toFloat()
            val hw = item.width * 0.5f
            val hd = item.depth * 0.5f
            val localCorners = arrayOf(
                -hw to -hd, hw to -hd, hw to hd, -hw to hd
            )
            for (yVal in floatArrayOf(0f, item.height)) {
                for ((lx, ly) in localCorners) {
                    val wx = item.x + lx * cosR - ly * sinR
                    val wy = item.y + lx * sinR + ly * cosR
                    sb.appendLine(String.format(Locale.US, "v %.4f %.4f %.4f", wx, yVal, -wy))
                }
            }
            val b0 = vOffset
            sb.appendLine("f $b0 ${b0 + 1} ${b0 + 2} ${b0 + 3}")
            sb.appendLine("f ${b0 + 4} ${b0 + 5} ${b0 + 6} ${b0 + 7}")
            sb.appendLine("f $b0 ${b0 + 1} ${b0 + 5} ${b0 + 4}")
            sb.appendLine("f ${b0 + 1} ${b0 + 2} ${b0 + 6} ${b0 + 5}")
            sb.appendLine("f ${b0 + 2} ${b0 + 3} ${b0 + 7} ${b0 + 6}")
            sb.appendLine("f ${b0 + 3} $b0 ${b0 + 4} ${b0 + 7}")
            vOffset += 8
        }

        val file = File(exportsDir(context), "${safeFileName(room.name)}_3d.obj")
        file.writeText(sb.toString())
        return file
    }

    private fun escapeXml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
