package com.roomcraft.scanner.editor2d

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.roomcraft.scanner.data.RoomExporter
import com.roomcraft.scanner.model.DecorPalettes
import com.roomcraft.scanner.model.FurnitureCategory
import com.roomcraft.scanner.model.FurnitureItem
import com.roomcraft.scanner.model.FurnitureType
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.Point2D
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import com.roomcraft.scanner.model.WallOpening
import java.util.UUID

@Composable
fun FloorPlanScreen(
    room: RoomProject,
    onRoomChange: (RoomProject) -> Unit
) {
    val context = LocalContext.current
    var selection by remember(room.id) { mutableStateOf<PlanSelection>(PlanSelection.None) }
    var resetViewSignal by remember { mutableIntStateOf(0) }
    var showFurniturePicker by remember { mutableStateOf(false) }
    var showCeilingDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    val area = RoomGeometry.areaSqMeters(room.corners)
    val perim = RoomGeometry.perimeterMeters(room.corners)
    val paintArea = RoomGeometry.netWallAreaSqMeters(room)

    Column(modifier = Modifier.fillMaxSize()) {
        // Architectural Metrics Strip
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MetricPill("Sol", RoomGeometry.formatArea(area))
                MetricPill("Périmètre", RoomGeometry.formatMeters(perim))
                MetricPill("Murs", RoomGeometry.formatArea(paintArea))
                MetricPill("Hauteur", RoomGeometry.formatMeters(room.ceilingHeightMeters))
            }
        }

        // Main 2D Canvas
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            FloorPlanCanvas(
                room = room,
                selection = selection,
                resetViewSignal = resetViewSignal,
                onSelect = { selection = it },
                onMoveCorner = { idx, newPt ->
                    if (idx in room.corners.indices) {
                        val updated = room.corners.toMutableList()
                        updated[idx] = newPt
                        onRoomChange(room.copy(corners = updated))
                    }
                },
                onMoveFurniture = { id, newPt ->
                    onRoomChange(
                        room.copy(
                            furniture = room.furniture.map {
                                if (it.id == id) it.copy(x = newPt.x, y = newPt.y) else it
                            }
                        )
                    )
                }
            )

            // Floating top-right helper buttons
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { resetViewSignal++ },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                    shadowElevation = 3.dp
                ) {
                    Icon(
                        Icons.Default.CenterFocusStrong,
                        contentDescription = "Recentrer",
                        modifier = Modifier.padding(10.dp).size(20.dp)
                    )
                }
                Surface(
                    onClick = { showExportDialog = true },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 3.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.Share,
                            contentDescription = "Exporter",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text("Exporter", color = Color.White, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        // Contextual Bottom Inspector
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp
        ) {
            when (val sel = selection) {
                PlanSelection.None -> {
                    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(
                            "Touchez un mur, un coin ou un meuble pour le modifier ou le déplacer.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { showFurniturePicker = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Chair, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("+ Meuble")
                            }
                            FilledTonalButton(
                                onClick = { showCeilingDialog = true },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Height, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Hauteur")
                            }
                        }
                    }
                }

                is PlanSelection.Wall -> {
                    WallInspectorPanel(
                        room = room,
                        wallIndex = sel.index,
                        onRoomChange = onRoomChange,
                        onClose = { selection = PlanSelection.None }
                    )
                }

                is PlanSelection.Corner -> {
                    CornerInspectorPanel(
                        room = room,
                        cornerIndex = sel.index,
                        onRoomChange = {
                            onRoomChange(it)
                            if (sel.index >= it.corners.size) selection = PlanSelection.None
                        },
                        onClose = { selection = PlanSelection.None }
                    )
                }

                is PlanSelection.Furniture -> {
                    val item = room.furniture.firstOrNull { it.id == sel.id }
                    if (item != null) {
                        FurnitureInspectorPanel(
                            item = item,
                            onUpdate = { updated ->
                                onRoomChange(
                                    room.copy(
                                        furniture = room.furniture.map { if (it.id == updated.id) updated else it }
                                    )
                                )
                            },
                            onDuplicate = {
                                val copy = item.copy(
                                    id = UUID.randomUUID().toString(),
                                    x = item.x + 0.35f,
                                    y = item.y - 0.35f
                                )
                                onRoomChange(room.copy(furniture = room.furniture + copy))
                                selection = PlanSelection.Furniture(copy.id)
                            },
                            onDelete = {
                                onRoomChange(room.copy(furniture = room.furniture.filterNot { it.id == item.id }))
                                selection = PlanSelection.None
                            }
                        )
                    } else {
                        selection = PlanSelection.None
                    }
                }
            }
        }
    }

    if (showFurniturePicker) {
        FurnitureCatalogDialog(
            onDismiss = { showFurniturePicker = false },
            onPick = { type ->
                val bounds = RoomGeometry.bounds(room.corners)
                val newItem = FurnitureItem(
                    type = type,
                    x = bounds.centerX,
                    y = bounds.centerY
                )
                onRoomChange(room.copy(furniture = room.furniture + newItem))
                selection = PlanSelection.Furniture(newItem.id)
                showFurniturePicker = false
            }
        )
    }

    if (showCeilingDialog) {
        var h by remember { mutableFloatStateOf(room.ceilingHeightMeters) }
        AlertDialog(
            onDismissRequest = { showCeilingDialog = false },
            title = { Text("Hauteur sous plafond") },
            text = {
                Column {
                    Text(RoomGeometry.formatMeters(h), style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(8.dp))
                    Slider(
                        value = h,
                        onValueChange = { h = Math.round(it * 20f) / 20f },
                        valueRange = 2.0f..4.2f
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRoomChange(room.copy(ceilingHeightMeters = h))
                    showCeilingDialog = false
                }) { Text("Valider") }
            },
            dismissButton = {
                TextButton(onClick = { showCeilingDialog = false }) { Text("Annuler") }
            }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Exporter le plan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Choisissez le format d'export à enregistrer ou partager depuis votre Pixel :",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Button(
                        onClick = {
                            val file = RoomExporter.exportPdf(context, room)
                            showExportDialog = false
                            RoomExporter.shareExport(context, file, "application/pdf")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Plan 2D coté (PDF A4)")
                    }
                    FilledTonalButton(
                        onClick = {
                            val file = RoomExporter.exportSvg(context, room)
                            showExportDialog = false
                            RoomExporter.shareExport(context, file, "image/svg+xml")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Plan vectoriel (SVG)")
                    }
                    OutlinedButton(
                        onClick = {
                            val file = RoomExporter.exportObj(context, room)
                            showExportDialog = false
                            RoomExporter.shareExport(context, file, "text/plain")
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Modèle 3D (Wavefront .OBJ)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Fermer") }
            }
        )
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun WallInspectorPanel(
    room: RoomProject,
    wallIndex: Int,
    onRoomChange: (RoomProject) -> Unit,
    onClose: () -> Unit
) {
    val walls = RoomGeometry.wallSegments(room.corners)
    val wall = walls.getOrNull(wallIndex) ?: return
    val wallOpenings = room.openings.filter { it.wallIndex == wallIndex }
    var showExactLengthDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Mur ${wallIndex + 1} • ${RoomGeometry.formatMeters(wall.lengthMeters)}",
                style = MaterialTheme.typography.titleMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { showExactLengthDialog = true }) {
                    Text("Cote exacte")
                }
                TextButton(onClick = onClose) { Text("OK") }
            }
        }

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = {
                    val op = WallOpening(
                        wallIndex = wallIndex,
                        type = OpeningType.DOOR,
                        offsetMeters = wall.lengthMeters * 0.5f,
                        widthMeters = minOf(0.85f, wall.lengthMeters * 0.6f),
                        heightMeters = minOf(2.05f, room.ceilingHeightMeters - 0.15f),
                        sillHeightMeters = 0f
                    )
                    onRoomChange(room.copy(openings = room.openings + op))
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.DoorFront, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("+ Porte")
            }
            FilledTonalButton(
                onClick = {
                    val op = WallOpening(
                        wallIndex = wallIndex,
                        type = OpeningType.WINDOW,
                        offsetMeters = wall.lengthMeters * 0.5f,
                        widthMeters = minOf(1.30f, wall.lengthMeters * 0.6f),
                        heightMeters = minOf(1.30f, room.ceilingHeightMeters - 1.0f),
                        sillHeightMeters = 0.90f
                    )
                    onRoomChange(room.copy(openings = room.openings + op))
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Window, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("+ Fenêtre")
            }
            if (wallOpenings.isNotEmpty()) {
                IconButton(
                    onClick = {
                        val lastId = wallOpenings.last().id
                        onRoomChange(room.copy(openings = room.openings.filterNot { it.id == lastId }))
                    }
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Supprimer ouverture")
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Text("Peinture de ce mur :", style = MaterialTheme.typography.labelMedium)
        Spacer(Modifier.height(6.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(DecorPalettes.wallPaints) { preset ->
                val selected = room.wallColor(wallIndex) == preset.colorHex
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(preset.colorHex))
                        .border(
                            width = if (selected) 3.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else Color(0xFFCCCCCC),
                            shape = CircleShape
                        )
                        .clickable {
                            val newMap = room.wallColorOverrides.toMutableMap()
                            newMap[wallIndex] = preset.colorHex
                            onRoomChange(room.copy(wallColorOverrides = newMap))
                        }
                )
            }
        }
    }

    if (showExactLengthDialog) {
        var textVal by remember {
            mutableStateOf(String.format(java.util.Locale.US, "%.2f", wall.lengthMeters))
        }
        AlertDialog(
            onDismissRequest = { showExactLengthDialog = false },
            title = { Text("Longueur exacte du mur ${wallIndex + 1}") },
            text = {
                OutlinedTextField(
                    value = textVal,
                    onValueChange = { textVal = it },
                    label = { Text("Longueur en mètres (ex: 4.25)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = textVal.replace(',', '.').toFloatOrNull()
                    if (parsed != null && parsed in 0.4f..30f) {
                        val resized = RoomGeometry.resizeWall(room.corners, wallIndex, parsed)
                        onRoomChange(room.copy(corners = resized))
                    }
                    showExactLengthDialog = false
                }) { Text("Appliquer") }
            },
            dismissButton = {
                TextButton(onClick = { showExactLengthDialog = false }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun CornerInspectorPanel(
    room: RoomProject,
    cornerIndex: Int,
    onRoomChange: (RoomProject) -> Unit,
    onClose: () -> Unit
) {
    val corner = room.corners.getOrNull(cornerIndex) ?: return
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Coin ${cornerIndex + 1} (glisser sur le plan pour déplacer)",
                style = MaterialTheme.typography.titleMedium
            )
            TextButton(onClick = onClose) { Text("OK") }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = {
                    val next = room.corners[(cornerIndex + 1) % room.corners.size]
                    val mid = Point2D((corner.x + next.x) * 0.5f, (corner.y + next.y) * 0.5f)
                    val list = room.corners.toMutableList()
                    list.add(cornerIndex + 1, mid)
                    onRoomChange(room.copy(corners = list))
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Scinder mur")
            }
            OutlinedButton(
                onClick = {
                    if (room.corners.size > 3) {
                        val list = room.corners.toMutableList()
                        list.removeAt(cornerIndex)
                        onRoomChange(room.copy(corners = list))
                    }
                },
                enabled = room.corners.size > 3,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Supprimer coin")
            }
        }
    }
}

@Composable
private fun FurnitureInspectorPanel(
    item: FurnitureItem,
    onUpdate: (FurnitureItem) -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(item.label, style = MaterialTheme.typography.titleMedium)
                Text(
                    "${(item.width * 100).toInt()} × ${(item.depth * 100).toInt()} cm • ${item.rotationDeg.toInt()}°",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row {
                IconButton(onClick = { onUpdate(item.copy(rotationDeg = (item.rotationDeg + 15f) % 360f)) }) {
                    Icon(Icons.Default.RotateRight, contentDescription = "Pivoter +15°")
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Dupliquer")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = "Supprimer")
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = { onUpdate(item.copy(rotationDeg = (item.rotationDeg + 90f) % 360f)) }
            ) { Text("Pivoter 90°") }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(DecorPalettes.furnitureColors) { hex ->
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (item.colorHex == hex) 3.dp else 1.dp,
                                color = if (item.colorHex == hex) MaterialTheme.colorScheme.primary else Color.LightGray,
                                shape = CircleShape
                            )
                            .clickable { onUpdate(item.copy(colorHex = hex)) }
                    )
                }
            }
        }
    }
}

@Composable
fun FurnitureCatalogDialog(
    onDismiss: () -> Unit,
    onPick: (FurnitureType) -> Unit
) {
    var selectedCategory by remember { mutableStateOf(FurnitureCategory.LIVING) }
    val filtered = FurnitureType.entries.filter { it.category == selectedCategory }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catalogue de meubles 3D") },
        text = {
            Column {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FurnitureCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.labelFr) }
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    filtered.forEach { type ->
                        Card(
                            onClick = { onPick(type) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(Color(type.defaultColorHex))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(type.labelFr, style = MaterialTheme.typography.titleMedium)
                                }
                                Text(
                                    "${(type.defaultWidth * 100).toInt()}×${(type.defaultDepth * 100).toInt()} cm",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}
