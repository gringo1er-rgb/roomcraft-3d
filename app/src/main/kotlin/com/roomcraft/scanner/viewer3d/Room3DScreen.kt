package com.roomcraft.scanner.viewer3d

import android.opengl.GLSurfaceView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowLeft
import androidx.compose.material.icons.filled.ArrowRight
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.roomcraft.scanner.editor2d.FurnitureCatalogDialog
import com.roomcraft.scanner.model.DecorPalettes
import com.roomcraft.scanner.model.FloorMaterial
import com.roomcraft.scanner.model.FurnitureItem
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import kotlin.math.hypot
import kotlin.math.roundToInt

private enum class DecorTab(val label: String) {
    WALLS("Murs"),
    FLOOR("Sol"),
    FURNITURE("Meubles")
}

@Composable
fun Room3DScreen(
    room: RoomProject,
    onRoomChange: (RoomProject) -> Unit
) {
    val renderer = remember { Room3DRenderer() }
    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    var cameraMode by remember { mutableStateOf(Camera3DMode.ORBIT_DOLLHOUSE) }
    var wallCutaway by remember { mutableStateOf(true) }
    var showCeiling by remember { mutableStateOf(false) }

    var activeDecorTab by remember { mutableStateOf(DecorTab.WALLS) }
    var selectedWallTarget by remember { mutableIntStateOf(-1) } // -1 = all walls
    var selectedFurnitureId by remember(room.id) { mutableStateOf<String?>(null) }
    var showFurnitureCatalog by remember { mutableStateOf(false) }

    LaunchedEffect(room, selectedFurnitureId) {
        renderer.setRoom(room, selectedFurnitureId)
    }
    LaunchedEffect(cameraMode) {
        renderer.cameraMode = cameraMode
        if (cameraMode == Camera3DMode.ORBIT_DOLLHOUSE) {
            renderer.setWalkJoystick(0f, 0f)
        }
    }
    LaunchedEffect(wallCutaway) { renderer.wallCutawayEnabled = wallCutaway }
    LaunchedEffect(showCeiling) { renderer.showCeiling = showCeiling }

    DisposableEffect(Unit) {
        onDispose { glViewRef?.onPause() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // 3D Viewport
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(cameraMode) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        if (zoom != 1f) {
                            renderer.zoomOrbit(zoom)
                        }
                        if (pan != Offset.Zero) {
                            renderer.rotateCamera(pan.x, pan.y)
                        }
                    }
                }
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    GLSurfaceView(ctx).apply {
                        setEGLContextClientVersion(3)
                        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                        setRenderer(renderer)
                        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                        glViewRef = this
                    }
                }
            )

            // Top Camera Controls Bar
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xCC1A1D22)
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        CameraModeChip(
                            label = "Orbite",
                            icon = Icons.Default.ViewInAr,
                            selected = cameraMode == Camera3DMode.ORBIT_DOLLHOUSE,
                            onClick = { cameraMode = Camera3DMode.ORBIT_DOLLHOUSE }
                        )
                        CameraModeChip(
                            label = "Visite",
                            icon = Icons.AutoMirrored.Filled.DirectionsWalk,
                            selected = cameraMode == Camera3DMode.FIRST_PERSON_WALK,
                            onClick = { cameraMode = Camera3DMode.FIRST_PERSON_WALK }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (cameraMode == Camera3DMode.ORBIT_DOLLHOUSE) {
                        Surface(
                            onClick = { wallCutaway = !wallCutaway },
                            shape = RoundedCornerShape(20.dp),
                            color = if (wallCutaway) MaterialTheme.colorScheme.primary else Color(0xCC1A1D22)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                Text("Coupe", color = Color.White, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Surface(
                        onClick = { renderer.resetCamera() },
                        shape = CircleShape,
                        color = Color(0xCC1A1D22)
                    ) {
                        Icon(
                            Icons.Default.CenterFocusStrong,
                            contentDescription = "Recentrer caméra",
                            tint = Color.White,
                            modifier = Modifier.padding(8.dp).size(18.dp)
                        )
                    }
                }
            }

            // Walk mode virtual joystick + tip
            if (cameraMode == Camera3DMode.FIRST_PERSON_WALK) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(14.dp),
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xAA16181D)
                ) {
                    Text(
                        "Glissez pour regarder • Joystick pour marcher",
                        color = Color.White,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                VirtualWalkJoystick(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(18.dp),
                    onMove = { x, y -> renderer.setWalkJoystick(x, y) }
                )
            }
        }

        // Bottom Real-Time Decoration Panel
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                TabRow(selectedTabIndex = activeDecorTab.ordinal) {
                    Tab(
                        selected = activeDecorTab == DecorTab.WALLS,
                        onClick = { activeDecorTab = DecorTab.WALLS },
                        text = { Text("Peintures") },
                        icon = { Icon(Icons.Default.FormatPaint, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = activeDecorTab == DecorTab.FLOOR,
                        onClick = { activeDecorTab = DecorTab.FLOOR },
                        text = { Text("Sols") },
                        icon = { Icon(Icons.Default.GridView, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                    Tab(
                        selected = activeDecorTab == DecorTab.FURNITURE,
                        onClick = { activeDecorTab = DecorTab.FURNITURE },
                        text = { Text("Meubles (${room.furniture.size})") },
                        icon = { Icon(Icons.Default.Chair, contentDescription = null, modifier = Modifier.size(18.dp)) }
                    )
                }

                when (activeDecorTab) {
                    DecorTab.WALLS -> WallPaintDecorPanel(
                        room = room,
                        selectedWallTarget = selectedWallTarget,
                        onSelectWallTarget = { selectedWallTarget = it },
                        onRoomChange = onRoomChange
                    )

                    DecorTab.FLOOR -> FloorMaterialDecorPanel(
                        room = room,
                        onRoomChange = onRoomChange
                    )

                    DecorTab.FURNITURE -> Furniture3DDecorPanel(
                        room = room,
                        selectedFurnitureId = selectedFurnitureId,
                        onSelectFurniture = { selectedFurnitureId = it },
                        onAddClick = { showFurnitureCatalog = true },
                        onRoomChange = onRoomChange
                    )
                }
            }
        }
    }

    if (showFurnitureCatalog) {
        FurnitureCatalogDialog(
            onDismiss = { showFurnitureCatalog = false },
            onPick = { type ->
                val bounds = RoomGeometry.bounds(room.corners)
                val item = FurnitureItem(type = type, x = bounds.centerX, y = bounds.centerY)
                onRoomChange(room.copy(furniture = room.furniture + item))
                selectedFurnitureId = item.id
                showFurnitureCatalog = false
            }
        )
    }
}

@Composable
private fun CameraModeChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
            Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun VirtualWalkJoystick(
    modifier: Modifier = Modifier,
    onMove: (Float, Float) -> Unit
) {
    val maxRadius = 46f
    var knobOffset by remember { mutableStateOf(Offset.Zero) }

    Box(
        modifier = modifier
            .size(110.dp)
            .clip(CircleShape)
            .background(Color(0x6616181D))
            .border(2.dp, Color(0xAAFFFFFF), CircleShape)
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onMove(0f, 0f)
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        val next = knobOffset + dragAmount
                        val dist = hypot(next.x, next.y)
                        val clamped = if (dist > maxRadius) {
                            Offset(next.x / dist * maxRadius, next.y / dist * maxRadius)
                        } else {
                            next
                        }
                        knobOffset = clamped
                        onMove(clamped.x / maxRadius, -clamped.y / maxRadius)
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0xEEB85D3B))
                .border(2.dp, Color.White, CircleShape)
        )
    }
}

@Composable
private fun WallPaintDecorPanel(
    room: RoomProject,
    selectedWallTarget: Int,
    onSelectWallTarget: (Int) -> Unit,
    onRoomChange: (RoomProject) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedWallTarget == -1,
                onClick = { onSelectWallTarget(-1) },
                label = { Text("Tous les murs") }
            )
            room.corners.indices.forEach { idx ->
                FilterChip(
                    selected = selectedWallTarget == idx,
                    onClick = { onSelectWallTarget(idx) },
                    label = { Text("Mur ${idx + 1}") }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(DecorPalettes.wallPaints) { preset ->
                val currentColor = if (selectedWallTarget == -1) {
                    room.defaultWallColorHex
                } else {
                    room.wallColor(selectedWallTarget)
                }
                val isSelected = currentColor == preset.colorHex
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable {
                        if (selectedWallTarget == -1) {
                            onRoomChange(room.copy(defaultWallColorHex = preset.colorHex, wallColorOverrides = emptyMap()))
                        } else {
                            val map = room.wallColorOverrides.toMutableMap()
                            map[selectedWallTarget] = preset.colorHex
                            onRoomChange(room.copy(wallColorOverrides = map))
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(preset.colorHex))
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color(0xFFC8C2B8),
                                shape = CircleShape
                            )
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(preset.nameFr, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun FloorMaterialDecorPanel(
    room: RoomProject,
    onRoomChange: (RoomProject) -> Unit
) {
    LazyRow(
        modifier = Modifier.fillMaxWidth().padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(FloorMaterial.entries) { mat ->
            val selected = room.floorMaterial == mat
            Surface(
                onClick = { onRoomChange(room.copy(floorMaterial = mat)) },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.border(
                    width = if (selected) 2.dp else 0.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(14.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(mat.baseColorHex))
                            .border(1.dp, Color(mat.accentColorHex), RoundedCornerShape(8.dp))
                    )
                    Text(mat.labelFr, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun Furniture3DDecorPanel(
    room: RoomProject,
    selectedFurnitureId: String?,
    onSelectFurniture: (String?) -> Unit,
    onAddClick: () -> Unit,
    onRoomChange: (RoomProject) -> Unit
) {
    val selectedItem = room.furniture.firstOrNull { it.id == selectedFurnitureId }

    Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onAddClick,
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ajouter", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(room.furniture, key = { it.id }) { item ->
                    FilterChip(
                        selected = item.id == selectedFurnitureId,
                        onClick = { onSelectFurniture(if (item.id == selectedFurnitureId) null else item.id) },
                        label = { Text(item.label) }
                    )
                }
            }
        }

        if (selectedItem != null) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Quick N/S/E/W nudge controls in 3D
                Row(verticalAlignment = Alignment.CenterVertically) {
                    fun move(dx: Float, dy: Float) {
                        onRoomChange(
                            room.copy(
                                furniture = room.furniture.map {
                                    if (it.id == selectedItem.id) it.copy(x = it.x + dx, y = it.y + dy) else it
                                }
                            )
                        )
                    }
                    IconButton(onClick = { move(-0.20f, 0f) }) { Icon(Icons.Default.ArrowLeft, "Gauche") }
                    IconButton(onClick = { move(0f, 0.20f) }) { Icon(Icons.Default.ArrowUpward, "Haut") }
                    IconButton(onClick = { move(0f, -0.20f) }) { Icon(Icons.Default.ArrowDownward, "Bas") }
                    IconButton(onClick = { move(0.20f, 0f) }) { Icon(Icons.Default.ArrowRight, "Droite") }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            onRoomChange(
                                room.copy(
                                    furniture = room.furniture.map {
                                        if (it.id == selectedItem.id) it.copy(rotationDeg = (it.rotationDeg + 45f) % 360f) else it
                                    }
                                )
                            )
                        }
                    ) { Icon(Icons.Default.RotateRight, "Pivoter 45°") }

                    IconButton(
                        onClick = {
                            onRoomChange(room.copy(furniture = room.furniture.filterNot { it.id == selectedItem.id }))
                            onSelectFurniture(null)
                        }
                    ) { Icon(Icons.Default.Delete, "Supprimer") }
                }
            }

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DecorPalettes.furnitureColors) { hex ->
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(hex))
                            .border(
                                width = if (selectedItem.colorHex == hex) 3.dp else 1.dp,
                                color = if (selectedItem.colorHex == hex) MaterialTheme.colorScheme.primary else Color.LightGray,
                                shape = CircleShape
                            )
                            .clickable {
                                onRoomChange(
                                    room.copy(
                                        furniture = room.furniture.map {
                                            if (it.id == selectedItem.id) it.copy(colorHex = hex) else it
                                        }
                                    )
                                )
                            }
                    )
                }
            }
        }
    }
}
