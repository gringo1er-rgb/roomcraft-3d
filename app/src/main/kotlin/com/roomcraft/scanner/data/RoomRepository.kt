package com.roomcraft.scanner.data

import android.content.Context
import com.roomcraft.scanner.model.FloorMaterial
import com.roomcraft.scanner.model.FurnitureItem
import com.roomcraft.scanner.model.FurnitureType
import com.roomcraft.scanner.model.OpeningType
import com.roomcraft.scanner.model.Point2D
import com.roomcraft.scanner.model.RoomGeometry
import com.roomcraft.scanner.model.RoomProject
import com.roomcraft.scanner.model.WallOpening
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.util.UUID

class RoomRepository(context: Context) {

    private val roomsDir = File(context.filesDir, "rooms").apply { mkdirs() }
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _rooms = MutableStateFlow<List<RoomProject>>(emptyList())
    val rooms: StateFlow<List<RoomProject>> = _rooms.asStateFlow()

    init {
        loadAll()
        if (_rooms.value.isEmpty()) {
            seedDemoRooms()
        }
    }

    fun loadAll() {
        val files = roomsDir.listFiles { f -> f.extension == "json" } ?: emptyArray()
        val loaded = files.mapNotNull { file ->
            runCatching { json.decodeFromString<RoomProject>(file.readText()) }.getOrNull()
        }.sortedByDescending { it.updatedAtMillis }
        _rooms.value = loaded
    }

    fun getRoom(id: String): RoomProject? = _rooms.value.firstOrNull { it.id == id }

    fun saveRoom(room: RoomProject): RoomProject {
        val stamped = room.copy(
            corners = RoomGeometry.normalizeCcw(room.corners),
            updatedAtMillis = System.currentTimeMillis()
        )
        val file = File(roomsDir, "${stamped.id}.json")
        file.writeText(json.encodeToString(stamped))
        val current = _rooms.value.filterNot { it.id == stamped.id }
        _rooms.value = (listOf(stamped) + current).sortedByDescending { it.updatedAtMillis }
        return stamped
    }

    fun deleteRoom(id: String) {
        File(roomsDir, "$id.json").delete()
        _rooms.value = _rooms.value.filterNot { it.id == id }
    }

    fun duplicateRoom(room: RoomProject): RoomProject {
        val copy = room.copy(
            id = UUID.randomUUID().toString(),
            name = "${room.name} (copie)",
            createdAtMillis = System.currentTimeMillis(),
            updatedAtMillis = System.currentTimeMillis()
        )
        return saveRoom(copy)
    }

    fun createRectangularRoom(name: String, width: Float, depth: Float, ceilingHeight: Float): RoomProject {
        val hw = width * 0.5f
        val hd = depth * 0.5f
        val corners = listOf(
            Point2D(-hw, -hd),
            Point2D(hw, -hd),
            Point2D(hw, hd),
            Point2D(-hw, hd)
        )
        val room = RoomProject(
            name = name,
            corners = corners,
            ceilingHeightMeters = ceilingHeight,
            openings = listOf(
                WallOpening(
                    wallIndex = 0,
                    type = OpeningType.DOOR,
                    offsetMeters = (width * 0.28f).coerceIn(0.6f, width - 0.6f),
                    widthMeters = 0.85f,
                    heightMeters = 2.05f,
                    sillHeightMeters = 0f
                ),
                WallOpening(
                    wallIndex = 2,
                    type = OpeningType.WINDOW,
                    offsetMeters = width * 0.5f,
                    widthMeters = (width * 0.35f).coerceIn(0.9f, 2.0f),
                    heightMeters = 1.30f,
                    sillHeightMeters = 0.90f
                )
            )
        )
        return saveRoom(room)
    }

    fun createLShapedRoom(name: String, ceilingHeight: Float = 2.55f): RoomProject {
        val corners = RoomGeometry.centerPolygon(
            listOf(
                Point2D(0f, 0f),
                Point2D(5.4f, 0f),
                Point2D(5.4f, 2.8f),
                Point2D(3.1f, 2.8f),
                Point2D(3.1f, 4.8f),
                Point2D(0f, 4.8f)
            )
        )
        val room = RoomProject(
            name = name,
            corners = corners,
            ceilingHeightMeters = ceilingHeight,
            floorMaterial = FloorMaterial.OAK_PARQUET,
            defaultWallColorHex = 0xFFF5F3EE,
            wallColorOverrides = mapOf(5 to 0xFFB8C7B6),
            openings = listOf(
                WallOpening(
                    wallIndex = 0,
                    type = OpeningType.DOOR,
                    offsetMeters = 1.1f,
                    widthMeters = 0.90f,
                    heightMeters = 2.08f,
                    sillHeightMeters = 0f
                ),
                WallOpening(
                    wallIndex = 1,
                    type = OpeningType.WINDOW,
                    offsetMeters = 1.4f,
                    widthMeters = 1.40f,
                    heightMeters = 1.35f,
                    sillHeightMeters = 0.90f
                ),
                WallOpening(
                    wallIndex = 4,
                    type = OpeningType.WINDOW,
                    offsetMeters = 1.55f,
                    widthMeters = 1.50f,
                    heightMeters = 1.35f,
                    sillHeightMeters = 0.90f
                )
            )
        )
        return saveRoom(room)
    }

    private fun seedDemoRooms() {
        val livingCorners = RoomGeometry.centerPolygon(
            listOf(
                Point2D(0f, 0f),
                Point2D(5.6f, 0f),
                Point2D(5.6f, 3.0f),
                Point2D(3.5f, 3.0f),
                Point2D(3.5f, 4.9f),
                Point2D(0f, 4.9f)
            )
        )
        // Offset helper matching centerPolygon
        val livingBounds = RoomGeometry.bounds(
            listOf(
                Point2D(0f, 0f), Point2D(5.6f, 0f), Point2D(5.6f, 3.0f),
                Point2D(3.5f, 3.0f), Point2D(3.5f, 4.9f), Point2D(0f, 4.9f)
            )
        )
        fun lx(v: Float) = v - livingBounds.centerX
        fun ly(v: Float) = v - livingBounds.centerY

        saveRoom(
            RoomProject(
                name = "Salon Haussmannien (Démo)",
                corners = livingCorners,
                ceilingHeightMeters = 2.75f,
                defaultWallColorHex = 0xFFF5F3EE,
                wallColorOverrides = mapOf(5 to 0xFFB8C7B6),
                floorMaterial = FloorMaterial.OAK_PARQUET,
                openings = listOf(
                    WallOpening(wallIndex = 0, type = OpeningType.DOOR, offsetMeters = 1.05f, widthMeters = 0.90f, heightMeters = 2.10f, sillHeightMeters = 0f),
                    WallOpening(wallIndex = 1, type = OpeningType.WINDOW, offsetMeters = 1.50f, widthMeters = 1.45f, heightMeters = 1.60f, sillHeightMeters = 0.80f),
                    WallOpening(wallIndex = 4, type = OpeningType.WINDOW, offsetMeters = 1.75f, widthMeters = 1.65f, heightMeters = 1.60f, sillHeightMeters = 0.80f)
                ),
                furniture = listOf(
                    FurnitureItem(type = FurnitureType.RUG, x = lx(2.1f), y = ly(2.8f), rotationDeg = 0f),
                    FurnitureItem(type = FurnitureType.SOFA_3, x = lx(0.62f), y = ly(2.8f), rotationDeg = 90f, colorHex = 0xFF4D6B59),
                    FurnitureItem(type = FurnitureType.COFFEE_TABLE, x = lx(1.95f), y = ly(2.8f), rotationDeg = 90f),
                    FurnitureItem(type = FurnitureType.TV_STAND, x = lx(3.15f), y = ly(2.8f), rotationDeg = -90f),
                    FurnitureItem(type = FurnitureType.ARMCHAIR, x = lx(1.9f), y = ly(4.15f), rotationDeg = 160f, colorHex = 0xFFC97B63),
                    FurnitureItem(type = FurnitureType.DINING_TABLE, x = lx(4.35f), y = ly(1.45f), rotationDeg = 90f),
                    FurnitureItem(type = FurnitureType.PLANT, x = lx(0.45f), y = ly(4.45f)),
                    FurnitureItem(type = FurnitureType.FLOOR_LAMP, x = lx(0.45f), y = ly(1.35f))
                )
            )
        )

        saveRoom(
            RoomProject(
                name = "Chambre Cosy (Démo)",
                corners = listOf(
                    Point2D(-2.05f, -1.80f),
                    Point2D(2.05f, -1.80f),
                    Point2D(2.05f, 1.80f),
                    Point2D(-2.05f, 1.80f)
                ),
                ceilingHeightMeters = 2.50f,
                defaultWallColorHex = 0xFFEAE3D5,
                wallColorOverrides = mapOf(2 to 0xFF33475B),
                floorMaterial = FloorMaterial.WALNUT_PARQUET,
                openings = listOf(
                    WallOpening(wallIndex = 0, type = OpeningType.DOOR, offsetMeters = 0.90f, widthMeters = 0.83f, heightMeters = 2.04f, sillHeightMeters = 0f),
                    WallOpening(wallIndex = 1, type = OpeningType.WINDOW, offsetMeters = 1.80f, widthMeters = 1.35f, heightMeters = 1.35f, sillHeightMeters = 0.90f)
                ),
                furniture = listOf(
                    FurnitureItem(type = FurnitureType.DOUBLE_BED, x = 0.0f, y = 0.65f, rotationDeg = 180f, colorHex = 0xFFE6DFD3),
                    FurnitureItem(type = FurnitureType.NIGHTSTAND, x = -1.15f, y = 1.48f, rotationDeg = 180f),
                    FurnitureItem(type = FurnitureType.NIGHTSTAND, x = 1.15f, y = 1.48f, rotationDeg = 180f),
                    FurnitureItem(type = FurnitureType.WARDROBE, x = -1.68f, y = -0.35f, rotationDeg = 90f),
                    FurnitureItem(type = FurnitureType.RUG, x = 0.0f, y = -0.15f, width = 2.3f, depth = 1.4f, colorHex = 0xFFD9C5B2),
                    FurnitureItem(type = FurnitureType.PLANT, x = 1.65f, y = -1.35f)
                )
            )
        )
    }
}
