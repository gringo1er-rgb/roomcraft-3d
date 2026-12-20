package com.roomcraft.scanner.ar

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.opengl.GLSurfaceView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoorFront
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Window
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject

@Composable
fun ArScannerScreen(
    onClose: () -> Unit,
    onRoomScanned: (RoomProject) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    if (!hasCameraPermission) {
        Surface(modifier = Modifier.fillMaxSize(), color = Color(0xFF121417)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Autorisation caméra requise",
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "RoomCraft 3D utilise la caméra et ARCore sur votre Pixel 9 Pro pour détecter le sol, les murs et mesurer votre pièce.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color(0xFFBDC3C7)
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                    Text("Autoriser la caméra")
                }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = onClose) {
                    Text("Retour", color = Color.White)
                }
            }
        }
        return
    }

    if (activity == null) return

    var hudState by remember { mutableStateOf(ArScannerHudState()) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var showCeilingDialog by remember { mutableStateOf(false) }
    var roomNameInput by remember { mutableStateOf("Pièce scannée") }
    var toastFeedback by remember { mutableStateOf<String?>(null) }

    val controller = remember(activity) {
        ArRoomScannerController(activity) { state ->
            activity.runOnUiThread { hudState = state }
        }
    }

    var glViewRef by remember { mutableStateOf<GLSurfaceView?>(null) }

    DisposableEffect(lifecycleOwner, glViewRef) {
        val observer = LifecycleEventObserver { _, event ->
            val glView = glViewRef ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> controller.onResume(glView)
                Lifecycle.Event.ON_PAUSE -> controller.onPause(glView)
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            glViewRef?.let { controller.onPause(it) }
            controller.onDestroy()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                GLSurfaceView(ctx).apply {
                    preserveEGLContextOnPause = true
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                    setRenderer(controller)
                    renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                    glViewRef = this
                    controller.onResume(this)
                }
            }
        )

        // Error overlay if ARCore is unsupported (e.g. emulator)
        if (hudState.errorMessage != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
                shape = RoundedCornerShape(20.dp),
                color = Color(0xEE1C1F24)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Scanner AR indisponible",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        hudState.errorMessage ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFFD0D4DA)
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = onClose) {
                        Text("Retour aux projets")
                    }
                }
            }
        } else {
            // Center Aiming Crosshair & Live Distance Pill
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (hudState.liveSegmentMeters != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xCC111317)
                    ) {
                        Text(
                            text = RoomGeometry.formatMeters(hudState.liveSegmentMeters!!),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .border(
                            width = 2.5.dp,
                            color = when {
                                hudState.nearClosingCorner -> Color(0xFF3EF087)
                                hudState.reticleLocked -> Color(0xFF39E69B)
                                else -> Color(0xFFFFC145)
                            },
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                    )
                }
            }

            // Top HUD Bar
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(onClick = onClose) {
                        Icon(Icons.Default.Close, contentDescription = "Fermer")
                    }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xBB15181C)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(if (hudState.reticleLocked) Color(0xFF39E69B) else Color(0xFFFFC145))
                            )
                            Text(
                                text = if (hudState.depthApiActive) "ARCore + Depth API" else "ARCore Guidé",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }

                    Surface(
                        onClick = { controller.toggleSnapOrthogonal() },
                        shape = RoundedCornerShape(20.dp),
                        color = if (hudState.snapOrthogonal) Color(0xDDB85D3B) else Color(0xBB15181C)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Default.Grid4x4,
                                contentDescription = "Snap 90°",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                "90°",
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Guided prompt + live metrics banner
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xBB14171C)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Text(
                            text = hudState.statusMessage,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Coins : ${hudState.cornerCount}",
                                color = Color(0xFFD5D9DF),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                "Surface : ${RoomGeometry.formatArea(hudState.liveAreaSqMeters)}",
                                color = Color(0xFF7BEAB2),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "Hauteur : ${RoomGeometry.formatMeters(hudState.ceilingHeightMeters)}",
                                color = Color(0xFFD5D9DF),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        if (toastFeedback != null) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                toastFeedback!!,
                                color = Color(0xFFFFD180),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }

            // Bottom Control Dock
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Quick architectural action row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                ) {
                    FilledTonalButton(
                        onClick = {
                            val ok = controller.addOpeningOnLastWall(OpeningType.DOOR)
                            toastFeedback = if (ok) "Porte ajoutée sur le dernier mur" else "Placez au moins 2 coins avant d'ajouter une porte"
                        },
                        enabled = hudState.cornerCount >= 2
                    ) {
                        Icon(Icons.Default.DoorFront, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Porte")
                    }

                    FilledTonalButton(
                        onClick = {
                            val ok = controller.addOpeningOnLastWall(OpeningType.WINDOW)
                            toastFeedback = if (ok) "Fenêtre ajoutée sur le dernier mur" else "Placez au moins 2 coins avant d'ajouter une fenêtre"
                        },
                        enabled = hudState.cornerCount >= 2
                    ) {
                        Icon(Icons.Default.Window, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fenêtre")
                    }

                    FilledTonalButton(
                        onClick = { showCeilingDialog = true }
                    ) {
                        Icon(Icons.Default.Height, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Plafond")
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Main scan buttons row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            controller.undoLastCorner()
                            toastFeedback = null
                        },
                        enabled = hudState.cornerCount > 0,
                        modifier = Modifier.size(52.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Annuler dernier coin")
                    }

                    Button(
                        onClick = {
                            toastFeedback = null
                            val closed = controller.placeCorner()
                            if (closed) {
                                showSaveDialog = true
                            }
                        },
                        enabled = hudState.reticleLocked,
                        modifier = Modifier.height(58.dp),
                        shape = RoundedCornerShape(30.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (hudState.nearClosingCorner) Color(0xFF28A766) else MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Icon(
                            if (hudState.nearClosingCorner) Icons.Default.Check else Icons.Default.AddLocationAlt,
                            contentDescription = null
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (hudState.nearClosingCorner) "Fermer la pièce" else "Placer coin",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }

                    Button(
                        onClick = { showSaveDialog = true },
                        enabled = hudState.cornerCount >= 3,
                        modifier = Modifier.height(52.dp),
                        shape = RoundedCornerShape(26.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2F4858))
                    ) {
                        Icon(Icons.Default.Check, contentDescription = "Terminer")
                        Spacer(Modifier.width(4.dp))
                        Text("Finir")
                    }
                }
            }
        }
    }

    if (showCeilingDialog) {
        var tempHeight by remember { mutableFloatStateOf(hudState.ceilingHeightMeters) }
        AlertDialog(
            onDismissRequest = { showCeilingDialog = false },
            title = { Text("Hauteur sous plafond") },
            text = {
                Column {
                    Text(
                        "Hauteur actuelle : ${RoomGeometry.formatMeters(tempHeight)}",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    Slider(
                        value = tempHeight,
                        onValueChange = { tempHeight = (Math.round(it * 20f) / 20f) },
                        valueRange = 2.0f..4.2f
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val measured = controller.captureCeilingHeightFromAim()
                            if (measured != null) {
                                tempHeight = measured
                                toastFeedback = "Hauteur mesurée par visée : ${RoomGeometry.formatMeters(measured)}"
                            } else {
                                toastFeedback = "Visez le plafond avec la caméra puis réessayez"
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Mesurer depuis la visée AR")
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    controller.setCeilingHeight(tempHeight)
                    showCeilingDialog = false
                }) {
                    Text("Appliquer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCeilingDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Enregistrer la pièce scannée") },
            text = {
                Column {
                    Text(
                        "${hudState.cornerCount} coins • ${RoomGeometry.formatArea(hudState.liveAreaSqMeters)} • Hauteur ${RoomGeometry.formatMeters(hudState.ceilingHeightMeters)}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = roomNameInput,
                        onValueChange = { roomNameInput = it },
                        label = { Text("Nom de la pièce") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val built = controller.buildScannedRoom(roomNameInput)
                    showSaveDialog = false
                    if (built != null) {
                        onRoomScanned(built)
                    }
                }) {
                    Text("Ouvrir en 2D & 3D")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) {
                    Text("Continuer le scan")
                }
            }
        )
    }
}
