package com.example.core.chess.model

import androidx.compose.runtime.Immutable

enum class PieceColor {
    WHITE,
    BLACK
}

enum class PieceType(
    val displayName: String,
    val pointValue: String,
    val whiteGlyph: String,
    val blackGlyph: String,
    val movementRule: String,
    val tacticalTip: String
) {
    KING(
        displayName = "King",
        pointValue = "Vital",
        whiteGlyph = "♔",
        blackGlyph = "♚",
        movementRule = "Moves one square in any direction — horizontally, vertically, or diagonally.",
        tacticalTip = "Keep the King shielded behind castled pawns in the opening and middlegame, then activate it in the endgame."
    ),
    QUEEN(
        displayName = "Queen",
        pointValue = "9 pts",
        whiteGlyph = "♕",
        blackGlyph = "♛",
        movementRule = "Combines the power of Rook and Bishop: glides any unobstructed distance horizontally, vertically, or diagonally.",
        tacticalTip = "Avoid bringing the Queen out too early where minor pieces can chase it and gain tempo."
    ),
    ROOK(
        displayName = "Rook",
        pointValue = "5 pts",
        whiteGlyph = "♖",
        blackGlyph = "♜",
        movementRule = "Moves any number of unobstructed squares along ranks (rows) or files (columns).",
        tacticalTip = "Connect your Rooks on the back rank and place them on open or half-open files."
    ),
    BISHOP(
        displayName = "Bishop",
        pointValue = "3 pts",
        whiteGlyph = "♗",
        blackGlyph = "♝",
        movementRule = "Travels any number of unobstructed squares along diagonals of its starting color.",
        tacticalTip = "The Bishop pair excels in open positions with long, clear diagonals across both wings."
    ),
    KNIGHT(
        displayName = "Knight",
        pointValue = "3 pts",
        whiteGlyph = "♘",
        blackGlyph = "♞",
        movementRule = "Leaps in an L-shape (two squares in one direction, then one square perpendicular) and can jump over pieces.",
        tacticalTip = "Centralized Knights control up to eight squares and thrive on protected outposts."
    ),
    PAWN(
        displayName = "Pawn",
        pointValue = "1 pt",
        whiteGlyph = "♙",
        blackGlyph = "♟",
        movementRule = "Advances one square forward (or two on its first move) and captures one square diagonally forward.",
        tacticalTip = "Pawns define the structure of the game — control the center and guard against weak isolated pawns."
    )
}

@Immutable
data class ChessPiece(
    val type: PieceType,
    val color: PieceColor
) {
    val glyph: String
        get() = if (color == PieceColor.WHITE) type.whiteGlyph else type.blackGlyph

    val fullName: String
        get() = "${if (color == PieceColor.WHITE) "White" else "Black"} ${type.displayName}"
}

/**
 * Represents a square on an 8x8 chessboard.
 * file: 0..7 corresponds to 'a'..'h'
 * rank: 0..7 corresponds to '1'..'8'
 */
@Immutable
data class Square(
    val file: Int,
    val rank: Int
) {
    init {
        require(file in 0..7) { "File must be in 0..7, was $file" }
        require(rank in 0..7) { "Rank must be in 0..7, was $rank" }
    }

    val algebraic: String
        get() = "${'a' + file}${rank + 1}"

    val isLightSquare: Boolean
        get() = (file + rank) % 2 == 1
}

enum class ThemeTier(val label: String) {
    FREE("Free Starter"),
    ROYAL_COINS("Royal Coins"),
    VIP_EXCLUSIVE("Royal VIP")
}

enum class BoardTheme(
    val id: String,
    val label: String,
    val subtitle: String,
    val tier: ThemeTier,
    val coinPrice: Int = 0
) {
    TOURNAMENT_GREEN(
        id = "tournament_green",
        label = "Tournament Green",
        subtitle = "Emerald & Warm Cream",
        tier = ThemeTier.FREE,
        coinPrice = 0
    ),
    CLASSIC_WOOD(
        id = "classic_wood",
        label = "Classic Wood",
        subtitle = "Golden Oak & Chestnut",
        tier = ThemeTier.FREE,
        coinPrice = 0
    ),
    MIDNIGHT_DARK(
        id = "midnight_dark",
        label = "Midnight Dark",
        subtitle = "Moonlight Slate & Obsidian",
        tier = ThemeTier.FREE,
        coinPrice = 0
    ),
    ARCTIC_SLATE(
        id = "arctic_slate",
        label = "Arctic Slate",
        subtitle = "Glacier Ice & Nordic Slate",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 75
    ),
    ROYAL_BLUE(
        id = "royal_blue",
        label = "Royal Blue",
        subtitle = "Royal Sapphire & Ice",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 100
    ),
    SUNSET_AMBER(
        id = "sunset_amber",
        label = "Sunset Amber",
        subtitle = "Warm Sand & Terracotta",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 100
    ),
    ROYAL_BLUE_GOLD(
        id = "royal_blue_gold",
        label = "Royal Blue & Gold",
        subtitle = "Ivory & Gilded Sapphire",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 125
    ),
    CLASSIC_WALNUT(
        id = "classic_walnut",
        label = "Classic Walnut",
        subtitle = "Dark Walnut & Maple",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 150
    ),
    EMERALD_MARBLE(
        id = "emerald_marble",
        label = "Emerald Marble",
        subtitle = "Alabaster Vein & Forest Jade",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 150
    ),
    IMPERIAL_GOLD_MARBLE(
        id = "imperial_gold_marble",
        label = "Imperial 24K Gold & Marble",
        subtitle = "Gold-Veined Marble & Onyx",
        tier = ThemeTier.VIP_EXCLUSIVE,
        coinPrice = 0
    ),
    EMERALD_DIAMOND_PALACE(
        id = "emerald_diamond_palace",
        label = "Emerald & Diamond Palace",
        subtitle = "Luminous Emerald & Crystal Ivory",
        tier = ThemeTier.VIP_EXCLUSIVE,
        coinPrice = 0
    );

    companion object {
        fun fromId(id: String?): BoardTheme = when (id) {
            TOURNAMENT_GREEN.id -> TOURNAMENT_GREEN
            CLASSIC_WOOD.id -> CLASSIC_WOOD
            MIDNIGHT_DARK.id -> MIDNIGHT_DARK
            ARCTIC_SLATE.id -> ARCTIC_SLATE
            ROYAL_BLUE.id, "royal_classic", "sapphire_ice" -> ROYAL_BLUE
            SUNSET_AMBER.id -> SUNSET_AMBER
            ROYAL_BLUE_GOLD.id -> ROYAL_BLUE_GOLD
            CLASSIC_WALNUT.id -> CLASSIC_WALNUT
            EMERALD_MARBLE.id -> EMERALD_MARBLE
            IMPERIAL_GOLD_MARBLE.id, "marble_gold" -> IMPERIAL_GOLD_MARBLE
            EMERALD_DIAMOND_PALACE.id -> EMERALD_DIAMOND_PALACE
            else -> TOURNAMENT_GREEN
        }
    }
}

enum class PieceStyle(
    val id: String,
    val label: String,
    val subtitle: String,
    val tier: ThemeTier,
    val coinPrice: Int = 0
) {
    CLASSIC_STAUNTON(
        id = "classic_staunton",
        label = "Classic Staunton",
        subtitle = "Bold tournament silhouettes",
        tier = ThemeTier.FREE,
        coinPrice = 0
    ),
    CARVED_WOOD(
        id = "carved_wood",
        label = "Carved Wood",
        subtitle = "Warm ivory vs. mahogany",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 120
    ),
    MODERN_NEO(
        id = "modern_neo",
        label = "Modern Neo",
        subtitle = "Crisp geometric pieces",
        tier = ThemeTier.ROYAL_COINS,
        coinPrice = 180
    ),
    ROYAL_CROWN_GOLD(
        id = "royal_gold_obsidian",
        label = "Royal Crown 24K Gold",
        subtitle = "24K metallic gold vs. obsidian",
        tier = ThemeTier.VIP_EXCLUSIVE,
        coinPrice = 0
    ),
    CRYSTAL_SAPPHIRE(
        id = "crystal_sapphire",
        label = "Crystal & Sapphire",
        subtitle = "Luminous sapphire vs. pearl",
        tier = ThemeTier.VIP_EXCLUSIVE,
        coinPrice = 0
    );

    companion object {
        fun fromId(id: String?): PieceStyle = when (id) {
            CLASSIC_STAUNTON.id -> CLASSIC_STAUNTON
            CARVED_WOOD.id -> CARVED_WOOD
            MODERN_NEO.id -> MODERN_NEO
            ROYAL_CROWN_GOLD.id, "royal_crown_gold" -> ROYAL_CROWN_GOLD
            CRYSTAL_SAPPHIRE.id -> CRYSTAL_SAPPHIRE
            else -> CLASSIC_STAUNTON
        }
    }
}

enum class TimeControl(
    val id: String,
    val category: String,
    val label: String,
    val minutes: Int,
    val incrementSeconds: Int
) {
    BULLET_1_0("bullet_1_0", "Bullet", "1 + 0", 1, 0),
    BLITZ_3_2("blitz_3_2", "Blitz", "3 + 2", 3, 2),
    BLITZ_5_0("blitz_5_0", "Blitz", "5 + 0", 5, 0),
    RAPID_10_0("rapid_10_0", "Rapid", "10 + 0", 10, 0),
    CLASSICAL_30_0("classical_30_0", "Classical", "30 + 0", 30, 0);

    companion object {
        fun fromId(id: String?): TimeControl = entries.find { it.id == id } ?: RAPID_10_0
    }
}

enum class OfflineOpponentMode(
    val id: String,
    val label: String,
    val description: String
) {
    ENGINE("engine", "vs Engine", "Practice against local difficulty tiers"),
    PASS_AND_PLAY("pass_and_play", "Pass & Play", "Two players sharing one device");

    companion object {
        fun fromId(id: String?): OfflineOpponentMode = entries.find { it.id == id } ?: ENGINE
    }
}

enum class PreferredSide(
    val id: String,
    val label: String
) {
    WHITE("white", "White"),
    RANDOM("random", "Random"),
    BLACK("black", "Black");

    companion object {
        fun fromId(id: String?): PreferredSide = entries.find { it.id == id } ?: WHITE
    }
}

@Immutable
data class BoardState(
    val pieces: Map<Square, ChessPiece>
) {
    fun pieceAt(square: Square): ChessPiece? = pieces[square]

    companion object {
        fun initial(): BoardState {
            val map = buildMap {
                val backRank = listOf(
                    PieceType.ROOK,
                    PieceType.KNIGHT,
                    PieceType.BISHOP,
                    PieceType.QUEEN,
                    PieceType.KING,
                    PieceType.BISHOP,
                    PieceType.KNIGHT,
                    PieceType.ROOK
                )
                for (file in 0..7) {
                    put(Square(file, 0), ChessPiece(backRank[file], PieceColor.WHITE))
                    put(Square(file, 1), ChessPiece(PieceType.PAWN, PieceColor.WHITE))
                    put(Square(file, 6), ChessPiece(PieceType.PAWN, PieceColor.BLACK))
                    put(Square(file, 7), ChessPiece(backRank[file], PieceColor.BLACK))
                }
            }
            return BoardState(map)
        }

        /**
         * Classic educational back-rank tactical showcase diagram for Stage 1 board preview.
         */
        fun sampleBackRankPosition(): BoardState {
            val map = mapOf(
                Square(6, 7) to ChessPiece(PieceType.KING, PieceColor.BLACK),   // g8
                Square(5, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // f7
                Square(6, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // g7
                Square(7, 6) to ChessPiece(PieceType.PAWN, PieceColor.BLACK),   // h7
                Square(0, 4) to ChessPiece(PieceType.ROOK, PieceColor.BLACK),   // a5
                Square(3, 0) to ChessPiece(PieceType.ROOK, PieceColor.WHITE),   // d1
                Square(6, 0) to ChessPiece(PieceType.KING, PieceColor.WHITE),   // g1
                Square(5, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),   // f2
                Square(6, 1) to ChessPiece(PieceType.PAWN, PieceColor.WHITE),   // g2
                Square(7, 2) to ChessPiece(PieceType.PAWN, PieceColor.WHITE)    // h3
            )
            return BoardState(map)
        }

        fun singlePieceStudy(pieceType: PieceType, origin: Square): BoardState {
            return BoardState(mapOf(origin to ChessPiece(pieceType, PieceColor.WHITE)))
        }
    }
}

/**
 * Pure geometric movement reach calculator for an unobstructed board.
 * Serves the interactive Learn Chess board in Stage 1 and establishes clean board geometry
 * primitives for Stage 2 full move generation.
 */
object ChessGeometry {
    fun reachableSquaresOnEmptyBoard(pieceType: PieceType, origin: Square): Set<Square> {
        val targets = mutableSetOf<Square>()

        fun addRay(df: Int, dr: Int) {
            var f = origin.file + df
            var r = origin.rank + dr
            while (f in 0..7 && r in 0..7) {
                targets.add(Square(f, r))
                f += df
                r += dr
            }
        }

        when (pieceType) {
            PieceType.KING -> {
                for (df in -1..1) {
                    for (dr in -1..1) {
                        if (df == 0 && dr == 0) continue
                        val f = origin.file + df
                        val r = origin.rank + dr
                        if (f in 0..7 && r in 0..7) targets.add(Square(f, r))
                    }
                }
            }
            PieceType.QUEEN -> {
                listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1, 1 to 1, 1 to -1, -1 to 1, -1 to -1)
                    .forEach { (df, dr) -> addRay(df, dr) }
            }
            PieceType.ROOK -> {
                listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1)
                    .forEach { (df, dr) -> addRay(df, dr) }
            }
            PieceType.BISHOP -> {
                listOf(1 to 1, 1 to -1, -1 to 1, -1 to -1)
                    .forEach { (df, dr) -> addRay(df, dr) }
            }
            PieceType.KNIGHT -> {
                listOf(
                    2 to 1, 2 to -1, -2 to 1, -2 to -1,
                    1 to 2, 1 to -2, -1 to 2, -1 to -2
                ).forEach { (df, dr) ->
                    val f = origin.file + df
                    val r = origin.rank + dr
                    if (f in 0..7 && r in 0..7) targets.add(Square(f, r))
                }
            }
            PieceType.PAWN -> {
                if (origin.rank < 7) {
                    targets.add(Square(origin.file, origin.rank + 1))
                    if (origin.rank == 1) {
                        targets.add(Square(origin.file, origin.rank + 2))
                    }
                }
            }
        }
        return targets
    }
}
