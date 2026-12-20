package com.roomcraft.scanner.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import kotlin.math.min

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    rooms: List<RoomProject>,
    onStartArScan: () -> Unit,
    onCreateRectRoom: (name: String, width: Float, depth: Float, height: Float) -> Unit,
    onCreateLRoom: (name: String) -> Unit,
    onOpenRoom: (String) -> Unit,
    onDuplicateRoom: (RoomProject) -> Unit,
    onDeleteRoom: (String) -> Unit
) {
    var showManualCreateDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                title = {
                    Column {
                        Text("RoomCraft 3D", fontWeight = FontWeight.Bold)
                        Text(
                            "Scanner AR • Plans 2D • Décoration 3D",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                colors = TopAppBarDefaults.largeTopAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Scan Action Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary)
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.16f)
                            ) {
                                Icon(
                                    Icons.Default.ViewInAr,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.padding(10.dp).size(26.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Scanner une pièce",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White
                                )
                                Text(
                                    "ARCore + Depth API • Angles 90° assistés",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onStartArScan,
                                modifier = Modifier.weight(1.3f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Lancer scan AR")
                            }
                            FilledTonalButton(
                                onClick = { showManualCreateDialog = true },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Manuel")
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    "Mes pièces (${rooms.size})",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            items(rooms, key = { it.id }) { room ->
                RoomProjectCard(
                    room = room,
                    onClick = { onOpenRoom(room.id) },
                    onDuplicate = { onDuplicateRoom(room) },
                    onDelete = { onDeleteRoom(room.id) }
                )
            }
        }
    }

    if (showManualCreateDialog) {
        ManualRoomDialog(
            onDismiss = { showManualCreateDialog = false },
            onCreateRect = { name, w, d, h ->
                showManualCreateDialog = false
                onCreateRectRoom(name, w, d, h)
            },
            onCreateL = { name ->
                showManualCreateDialog = false
                onCreateLRoom(name)
            }
        )
    }
}

@Composable
private fun RoomProjectCard(
    room: RoomProject,
    onClick: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val area = RoomGeometry.areaSqMeters(room.corners)

    Card(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Live mini 2D floor plan thumbnail
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFF3EFE7))
            ) {
                MiniPlanPreview(room = room, modifier = Modifier.fillMaxSize().padding(8.dp))
            }

            Spacer(Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        room.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1
                    )
                    if (room.scannedWithAr) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer
                        ) {
                            Text(
                                "AR",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "${RoomGeometry.formatArea(area)} • H ${RoomGeometry.formatMeters(room.ceilingHeightMeters)} • ${room.furniture.size} meubles",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    room.floorMaterial.labelFr,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Column {
                IconButton(onClick = onDuplicate, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.ContentCopy,
                        contentDescription = "Dupliquer",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Supprimer",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniPlanPreview(room: RoomProject, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        if (room.corners.size < 3) return@Canvas
        val b = RoomGeometry.bounds(room.corners)
        val scale = min(size.width / b.width, size.height / b.depth) * 0.88f
        val ox = size.width * 0.5f - b.centerX * scale
        val oy = size.height * 0.5f + b.centerY * scale

        val path = Path().apply {
            room.corners.forEachIndexed { i, p ->
                val sx = ox + p.x * scale
                val sy = oy - p.y * scale
                if (i == 0) moveTo(sx, sy) else lineTo(sx, sy)
            }
            close()
        }
        drawPath(path, Color(room.floorMaterial.baseColorHex).copy(alpha = 0.45f))
        drawPath(path, Color(0xFF232C36), style = Stroke(width = 3.5f))

        for (item in room.furniture) {
            val fx = ox + item.x * scale
            val fy = oy - item.y * scale
            drawCircle(
                color = Color(item.colorHex).copy(alpha = 0.8f),
                radius = (min(item.width, item.depth) * scale * 0.35f).coerceAtLeast(3f),
                center = Offset(fx, fy)
            )
        }
    }
}

@Composable
private fun ManualRoomDialog(
    onDismiss: () -> Unit,
    onCreateRect: (String, Float, Float, Float) -> Unit,
    onCreateL: (String) -> Unit
) {
    var name by remember { mutableStateOf("Nouvelle pièce") }
    var widthStr by remember { mutableStateOf("4.50") }
    var depthStr by remember { mutableStateOf("3.80") }
    var heightStr by remember { mutableStateOf("2.50") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Créer une pièce manuellement") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la pièce") },
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = widthStr,
                        onValueChange = { widthStr = it },
                        label = { Text("Largeur (m)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = depthStr,
                        onValueChange = { depthStr = it },
                        label = { Text("Longueur (m)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = heightStr,
                    onValueChange = { heightStr = it },
                    label = { Text("Hauteur plafond (m)") },
                    singleLine = true
                )
                OutlinedButton(
                    onClick = { onCreateL(name.ifBlank { "Pièce en L" }) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Ou partir d'un gabarit en L (5,4 × 4,8 m)")
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val w = widthStr.replace(',', '.').toFloatOrNull()?.coerceIn(1.2f, 25f) ?: 4.5f
                val d = depthStr.replace(',', '.').toFloatOrNull()?.coerceIn(1.2f, 25f) ?: 3.8f
                val h = heightStr.replace(',', '.').toFloatOrNull()?.coerceIn(2.0f, 5.0f) ?: 2.5f
                onCreateRect(name.ifBlank { "Nouvelle pièce" }, w, d, h)
            }) {
                Text("Créer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}
