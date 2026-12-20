package com.roomcraft.scanner.model

import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Point2D(
    val x: Float,
    val y: Float
)

@Serializable
enum class OpeningType {
    DOOR,
    WINDOW,
    ARCHWAY
}

@Serializable
data class WallOpening(
    val id: String = UUID.randomUUID().toString(),
    val wallIndex: Int,
    val type: OpeningType,
    /** Distance from wall start corner to center of opening, in meters */
    val offsetMeters: Float,
    /** Width of opening in meters */
    val widthMeters: Float,
    /** Height of opening in meters */
    val heightMeters: Float,
    /** Height from floor to bottom of opening (0f for doors, ~0.95f for windows) */
    val sillHeightMeters: Float = 0f
)

@Serializable
enum class FloorMaterial(
    val labelFr: String,
    val baseColorHex: Long,
    val accentColorHex: Long
) {
    OAK_PARQUET("Parquet chêne clair", 0xFFD4A76A, 0xFFB8884B),
    WALNUT_PARQUET("Parquet noyer", 0xFF7B5438, 0xFF5D3E28),
    LIGHT_TILE("Carrelage gris clair", 0xFFDADCD9, 0xFFB8BCB7),
    CONCRETE("Béton ciré", 0xFFA5A8AA, 0xFF8C9092),
    TERRACOTTA("Tomette terre cuite", 0xFFC56E4B, 0xFFA45334),
    CARPET_BEIGE("Moquette beige", 0xFFD8CEBE, 0xFFC5B9A6)
}

@Serializable
enum class FurnitureCategory(val labelFr: String) {
    LIVING("Salon"),
    BEDROOM("Chambre"),
    DINING("Repas & Bureau"),
    KITCHEN("Cuisine"),
    DECOR("Déco")
}

@Serializable
enum class FurnitureType(
    val labelFr: String,
    val category: FurnitureCategory,
    val defaultWidth: Float,
    val defaultDepth: Float,
    val defaultHeight: Float,
    val defaultColorHex: Long
) {
    SOFA_3("Canapé 3 places", FurnitureCategory.LIVING, 2.10f, 0.90f, 0.82f, 0xFF5D737E),
    ARMCHAIR("Fauteuil", FurnitureCategory.LIVING, 0.85f, 0.85f, 0.80f, 0xFFC97B63),
    COFFEE_TABLE("Table basse", FurnitureCategory.LIVING, 1.15f, 0.65f, 0.42f, 0xFFB08456),
    TV_STAND("Meuble TV", FurnitureCategory.LIVING, 1.60f, 0.45f, 0.52f, 0xFF4F4A45),
    BOOKSHELF("Bibliothèque", FurnitureCategory.LIVING, 1.00f, 0.35f, 2.00f, 0xFF9C764D),
    DOUBLE_BED("Lit double", FurnitureCategory.BEDROOM, 1.65f, 2.05f, 0.95f, 0xFFE6DFD3),
    NIGHTSTAND("Table de chevet", FurnitureCategory.BEDROOM, 0.48f, 0.42f, 0.52f, 0xFFB88D5E),
    WARDROBE("Armoire", FurnitureCategory.BEDROOM, 1.50f, 0.60f, 2.15f, 0xFFEFECE6),
    DRESSER("Commode", FurnitureCategory.BEDROOM, 1.05f, 0.48f, 0.85f, 0xFFDCC9B0),
    DINING_TABLE("Table à manger", FurnitureCategory.DINING, 1.70f, 0.95f, 0.76f, 0xFFA6784C),
    CHAIR("Chaise", FurnitureCategory.DINING, 0.48f, 0.50f, 0.84f, 0xFF6B5344),
    DESK("Bureau", FurnitureCategory.DINING, 1.35f, 0.68f, 0.75f, 0xFFC29B6B),
    KITCHEN_COUNTER("Plan de travail", FurnitureCategory.KITCHEN, 2.20f, 0.65f, 0.90f, 0xFFE4E0D8),
    KITCHEN_ISLAND("Îlot central", FurnitureCategory.KITCHEN, 1.50f, 0.85f, 0.92f, 0xFF42525E),
    RUG("Tapis", FurnitureCategory.DECOR, 2.20f, 1.55f, 0.02f, 0xFFD9C5B2),
    FLOOR_LAMP("Lampadaire", FurnitureCategory.DECOR, 0.40f, 0.40f, 1.68f, 0xFFF2D388),
    PLANT("Plante verte", FurnitureCategory.DECOR, 0.48f, 0.48f, 1.25f, 0xFF4D8055)
}

@Serializable
data class FurnitureItem(
    val id: String = UUID.randomUUID().toString(),
    val type: FurnitureType,
    val label: String = type.labelFr,
    val x: Float,
    val y: Float,
    val rotationDeg: Float = 0f,
    val width: Float = type.defaultWidth,
    val depth: Float = type.defaultDepth,
    val height: Float = type.defaultHeight,
    val colorHex: Long = type.defaultColorHex
)

data class WallPaintPreset(
    val nameFr: String,
    val colorHex: Long
)

object DecorPalettes {
    val wallPaints = listOf(
        WallPaintPreset("Blanc craie", 0xFFF5F3EE),
        WallPaintPreset("Lin doux", 0xFFEAE3D5),
        WallPaintPreset("Sable chaud", 0xFFDCCAB2),
        WallPaintPreset("Vert sauge", 0xFFB8C7B6),
        WallPaintPreset("Eucalyptus", 0xFF8CA396),
        WallPaintPreset("Terracotta", 0xFFC9785D),
        WallPaintPreset("Ocre miel", 0xFFD8A866),
        WallPaintPreset("Bleu brume", 0xFFAABCCB),
        WallPaintPreset("Bleu nuit", 0xFF33475B),
        WallPaintPreset("Gris galet", 0xFFC6C9C8),
        WallPaintPreset("Anthracite", 0xFF484E54),
        WallPaintPreset("Rose poudré", 0xFFDFC1BC)
    )

    val furnitureColors = listOf(
        0xFF5D737E, // Ardoise
        0xFFC97B63, // Terracotta
        0xFF4D6B59, // Sapin
        0xFF33475B, // Bleu nuit
        0xFFE6DFD3, // Écru
        0xFFD9C5B2, // Sable
        0xFFA6784C, // Chêne
        0xFF6B4C35, // Noyer
        0xFF484E54, // Charbon
        0xFFD8A866, // Moutarde
        0xFFC29591, // Vieux rose
        0xFFF2F0EC  // Blanc mat
    )
}

@Serializable
data class RoomProject(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
    /** Room floor corners in meters, ordered around the perimeter */
    val corners: List<Point2D>,
    /** Ceiling height in meters */
    val ceilingHeightMeters: Float = 2.50f,
    /** Default wall paint ARGB hex */
    val defaultWallColorHex: Long = 0xFFF5F3EE,
    /** Optional per-wall paint overrides (key = wall index) */
    val wallColorOverrides: Map<Int, Long> = emptyMap(),
    val floorMaterial: FloorMaterial = FloorMaterial.OAK_PARQUET,
    val ceilingColorHex: Long = 0xFFFAF9F6,
    val openings: List<WallOpening> = emptyList(),
    val furniture: List<FurnitureItem> = emptyList(),
    val scannedWithAr: Boolean = false
) {
    fun wallColor(wallIndex: Int): Long = wallColorOverrides[wallIndex] ?: defaultWallColorHex
}
