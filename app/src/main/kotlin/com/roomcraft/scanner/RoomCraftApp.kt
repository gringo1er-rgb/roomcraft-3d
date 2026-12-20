package com.roomcraft.scanner

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.roomcraft.scanner.ar.ArScannerScreen
import com.roomcraft.scanner.data.RoomRepository
import com.roomcraft.scanner.ui.home.HomeScreen
import com.roomcraft.scanner.ui.workspace.RoomWorkspaceScreen
import com.roomcraft.scanner.ui.workspace.WorkspaceMode

private sealed interface AppRoute {
    data object Home : AppRoute
    data object ArScanner : AppRoute
    data class Workspace(val roomId: String, val initialMode: WorkspaceMode = WorkspaceMode.VIEW_3D) : AppRoute
}

@Composable
fun RoomCraftApp() {
    val context = LocalContext.current
    val repository = remember(context) { RoomRepository(context.applicationContext) }
    val rooms by repository.rooms.collectAsState()
    var route by remember { mutableStateOf<AppRoute>(AppRoute.Home) }

    when (val current = route) {
        AppRoute.Home -> {
            HomeScreen(
                rooms = rooms,
                onStartArScan = { route = AppRoute.ArScanner },
                onCreateRectRoom = { name, w, d, h ->
                    val created = repository.createRectangularRoom(name, w, d, h)
                    route = AppRoute.Workspace(created.id, WorkspaceMode.PLAN_2D)
                },
                onCreateLRoom = { name ->
                    val created = repository.createLShapedRoom(name)
                    route = AppRoute.Workspace(created.id, WorkspaceMode.PLAN_2D)
                },
                onOpenRoom = { id ->
                    route = AppRoute.Workspace(id, WorkspaceMode.VIEW_3D)
                },
                onDuplicateRoom = { room -> repository.duplicateRoom(room) },
                onDeleteRoom = { id -> repository.deleteRoom(id) }
            )
        }

        AppRoute.ArScanner -> {
            ArScannerScreen(
                onClose = { route = AppRoute.Home },
                onRoomScanned = { scanned ->
                    val saved = repository.saveRoom(scanned)
                    route = AppRoute.Workspace(saved.id, WorkspaceMode.PLAN_2D)
                }
            )
        }

        is AppRoute.Workspace -> {
            val room = rooms.firstOrNull { it.id == current.roomId }
            if (room == null) {
                route = AppRoute.Home
            } else {
                RoomWorkspaceScreen(
                    room = room,
                    initialMode = current.initialMode,
                    onRoomChange = { updated -> repository.saveRoom(updated) },
                    onBack = { route = AppRoute.Home }
                )
            }
        }
    }
}
