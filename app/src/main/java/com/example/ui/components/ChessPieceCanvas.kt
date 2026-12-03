package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PieceType

private data class PiecePalette(
    val fillTop: Color,
    val fillBottom: Color,
    val outline: Color,
    val detailAccent: Color,
    val specular: Color,
    val shadowColor: Color,
    val strokeScale: Float
)

private fun resolvePiecePalette(color: PieceColor, style: PieceStyle): PiecePalette {
    val isWhite = color == PieceColor.WHITE
    return when (style) {
        PieceStyle.CLASSIC_STAUNTON -> if (isWhite) {
            PiecePalette(
                fillTop = Color(0xFFFFFFFF),
                fillBottom = Color(0xFFE4E9F1),
                outline = Color(0xFF101828),
                detailAccent = Color(0xFF1E293B),
                specular = Color(0xFFFFFFFF),
                shadowColor = Color(0x52000000),
                strokeScale = 0.044f
            )
        } else {
            PiecePalette(
                fillTop = Color(0xFF283040),
                fillBottom = Color(0xFF0C1018),
                outline = Color(0xFF04060A),
                detailAccent = Color(0xFFE8EEF7),
                specular = Color(0x55FFFFFF),
                shadowColor = Color(0x58000000),
                strokeScale = 0.044f
            )
        }

        PieceStyle.ROYAL_CROWN_GOLD -> if (isWhite) {
            PiecePalette(
                fillTop = Color(0xFFFFF5B8),
                fillBottom = Color(0xFFD29308),
                outline = Color(0xFF3E2600),
                detailAccent = Color(0xFF5A3700),
                specular = Color(0xE6FFFDE6),
                shadowColor = Color(0x5C000000),
                strokeScale = 0.047f
            )
        } else {
            PiecePalette(
                fillTop = Color(0xFF283044),
                fillBottom = Color(0xFF0B0F1A),
                outline = Color(0xFF03050A),
                detailAccent = Color(0xFFFFD659),
                specular = Color(0x80F5C542),
                shadowColor = Color(0x64000000),
                strokeScale = 0.047f
            )
        }

        PieceStyle.CRYSTAL_SAPPHIRE -> if (isWhite) {
            PiecePalette(
                fillTop = Color(0xFFFFFFFF),
                fillBottom = Color(0xFFDCEBFF),
                outline = Color(0xFF0A3274),
                detailAccent = Color(0xFF1D6CE0),
                specular = Color(0xF0FFFFFF),
                shadowColor = Color(0x50091E42),
                strokeScale = 0.046f
            )
        } else {
            PiecePalette(
                fillTop = Color(0xFF2176FF),
                fillBottom = Color(0xFF082D78),
                outline = Color(0xFF031438),
                detailAccent = Color(0xFFD4ECFF),
                specular = Color(0x88BEE3FF),
                shadowColor = Color(0x5E020C24),
                strokeScale = 0.046f
            )
        }

        PieceStyle.CARVED_WOOD -> if (isWhite) {
            PiecePalette(
                fillTop = Color(0xFFFFF8E6),
                fillBottom = Color(0xFFD9BC8C),
                outline = Color(0xFF3E220F),
                detailAccent = Color(0xFF6B3F1F),
                specular = Color(0xCCFFFDF5),
                shadowColor = Color(0x55000000),
                strokeScale = 0.045f
            )
        } else {
            PiecePalette(
                fillTop = Color(0xFF6F2F1C),
                fillBottom = Color(0xFF35130A),
                outline = Color(0xFF170703),
                detailAccent = Color(0xFFEBC99E),
                specular = Color(0x55F3CFA2),
                shadowColor = Color(0x5E000000),
                strokeScale = 0.045f
            )
        }

        PieceStyle.MODERN_NEO -> if (isWhite) {
            PiecePalette(
                fillTop = Color(0xFFFFFFFF),
                fillBottom = Color(0xFFF1F5F9),
                outline = Color(0xFF0F172A),
                detailAccent = Color(0xFF0F172A),
                specular = Color(0xFFFFFFFF),
                shadowColor = Color(0x4D000000),
                strokeScale = 0.052f
            )
        } else {
            PiecePalette(
                fillTop = Color(0xFF1E293B),
                fillBottom = Color(0xFF0F172A),
                outline = Color(0xFF020617),
                detailAccent = Color(0xFFF8FAFC),
                specular = Color(0x44FFFFFF),
                shadowColor = Color(0x58000000),
                strokeScale = 0.052f
            )
        }
    }
}

/**
 * Renders 100% solid, opaque, high-contrast vector chess pieces with bold outlines
 * and subtle grounded drop shadows across all 5 selectable PieceStyle designs.
 */
@Composable
fun ChessPieceVector(
    piece: ChessPiece,
    pieceStyle: PieceStyle,
    modifier: Modifier = Modifier
) {
    ChessPieceVector(
        type = piece.type,
        color = piece.color,
        pieceStyle = pieceStyle,
        modifier = modifier
    )
}

@Composable
fun ChessPieceVector(
    type: PieceType,
    color: PieceColor,
    pieceStyle: PieceStyle,
    modifier: Modifier = Modifier
) {
    val palette = resolvePiecePalette(color, pieceStyle)
    val isModernNeo = pieceStyle == PieceStyle.MODERN_NEO

    Canvas(modifier = modifier) {
        val s = size.minDimension
        val offsetX = (size.width - s) / 2f
        val offsetY = (size.height - s) / 2f

        translate(left = offsetX, top = offsetY) {
            val fillBrush = Brush.verticalGradient(
                colors = listOf(palette.fillTop, palette.fillBottom),
                startY = s * 0.08f,
                endY = s * 0.92f
            )
            val outlineStroke = Stroke(
                width = (s * palette.strokeScale).coerceAtLeast(1.8f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
            val detailStroke = Stroke(
                width = (s * (palette.strokeScale * 0.65f)).coerceAtLeast(1.3f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )

            // Grounded contact shadow ellipse under the piece pedestal
            drawOval(
                color = palette.shadowColor,
                topLeft = Offset(s * 0.16f, s * 0.84f),
                size = Size(s * 0.68f, s * 0.11f)
            )

            if (isModernNeo) {
                drawModernNeoPiece(type, s, fillBrush, palette, outlineStroke, detailStroke)
            } else {
                drawStauntonPiece(type, s, fillBrush, palette, outlineStroke, detailStroke)
            }
        }
    }
}

private fun DrawScope.drawPathWithShadowAndOutline(
    path: Path,
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke
) {
    translate(left = s * 0.024f, top = s * 0.036f) {
        drawPath(path = path, color = palette.shadowColor, style = Fill)
    }
    drawPath(path = path, brush = fillBrush, style = Fill)
    drawPath(path = path, color = palette.outline, style = outlineStroke)
}

private fun DrawScope.drawStauntonPiece(
    type: PieceType,
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    when (type) {
        PieceType.PAWN -> drawStauntonPawn(s, fillBrush, palette, outlineStroke, detailStroke)
        PieceType.ROOK -> drawStauntonRook(s, fillBrush, palette, outlineStroke, detailStroke)
        PieceType.KNIGHT -> drawStauntonKnight(s, fillBrush, palette, outlineStroke, detailStroke)
        PieceType.BISHOP -> drawStauntonBishop(s, fillBrush, palette, outlineStroke, detailStroke)
        PieceType.QUEEN -> drawStauntonQueen(s, fillBrush, palette, outlineStroke, detailStroke)
        PieceType.KING -> drawStauntonKing(s, fillBrush, palette, outlineStroke, detailStroke)
    }
}

private fun DrawScope.drawStauntonPawn(
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    val body = Path().apply {
        moveTo(s * 0.22f, s * 0.88f)
        lineTo(s * 0.78f, s * 0.88f)
        lineTo(s * 0.78f, s * 0.80f)
        quadraticTo(s * 0.70f, s * 0.74f, s * 0.64f, s * 0.68f)
        quadraticTo(s * 0.59f, s * 0.56f, s * 0.57f, s * 0.45f)
        lineTo(s * 0.63f, s * 0.42f)
        lineTo(s * 0.61f, s * 0.37f)
        lineTo(s * 0.39f, s * 0.37f)
        lineTo(s * 0.37f, s * 0.42f)
        lineTo(s * 0.43f, s * 0.45f)
        quadraticTo(s * 0.41f, s * 0.56f, s * 0.36f, s * 0.68f)
        quadraticTo(s * 0.30f, s * 0.74f, s * 0.22f, s * 0.80f)
        close()
    }
    drawPathWithShadowAndOutline(body, s, fillBrush, palette, outlineStroke)

    val headCenter = Offset(s * 0.50f, s * 0.27f)
    val headRadius = s * 0.145f
    drawCircle(
        color = palette.shadowColor,
        radius = headRadius,
        center = headCenter + Offset(s * 0.022f, s * 0.032f)
    )
    drawCircle(brush = fillBrush, radius = headRadius, center = headCenter)
    drawCircle(color = palette.outline, radius = headRadius, center = headCenter, style = outlineStroke)

    // Crisp collar & pedestal accent lines
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.37f, s * 0.43f),
        end = Offset(s * 0.63f, s * 0.43f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.28f, s * 0.80f),
        end = Offset(s * 0.72f, s * 0.80f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawStauntonRook(
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    val rook = Path().apply {
        moveTo(s * 0.18f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.78f)
        lineTo(s * 0.73f, s * 0.72f)
        lineTo(s * 0.69f, s * 0.37f)
        lineTo(s * 0.77f, s * 0.30f)
        lineTo(s * 0.77f, s * 0.14f)
        lineTo(s * 0.65f, s * 0.14f)
        lineTo(s * 0.65f, s * 0.22f)
        lineTo(s * 0.56f, s * 0.22f)
        lineTo(s * 0.56f, s * 0.14f)
        lineTo(s * 0.44f, s * 0.14f)
        lineTo(s * 0.44f, s * 0.22f)
        lineTo(s * 0.35f, s * 0.22f)
        lineTo(s * 0.35f, s * 0.14f)
        lineTo(s * 0.23f, s * 0.14f)
        lineTo(s * 0.23f, s * 0.30f)
        lineTo(s * 0.31f, s * 0.37f)
        lineTo(s * 0.27f, s * 0.72f)
        lineTo(s * 0.18f, s * 0.78f)
        close()
    }
    drawPathWithShadowAndOutline(rook, s, fillBrush, palette, outlineStroke)

    // Battlement band, collar & pedestal grooves
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.28f, s * 0.32f),
        end = Offset(s * 0.72f, s * 0.32f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.33f, s * 0.39f),
        end = Offset(s * 0.67f, s * 0.39f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.25f, s * 0.77f),
        end = Offset(s * 0.75f, s * 0.77f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawStauntonKnight(
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    val knight = Path().apply {
        moveTo(s * 0.18f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.78f)
        lineTo(s * 0.74f, s * 0.72f)
        // Curved powerful mane along right side
        cubicTo(s * 0.81f, s * 0.52f, s * 0.76f, s * 0.24f, s * 0.54f, s * 0.16f)
        // Pointed ear
        lineTo(s * 0.45f, s * 0.09f)
        lineTo(s * 0.40f, s * 0.18f)
        // Forehead to muzzle
        cubicTo(s * 0.30f, s * 0.23f, s * 0.22f, s * 0.34f, s * 0.17f, s * 0.47f)
        // Jawline & nostrils
        quadraticTo(s * 0.22f, s * 0.54f, s * 0.31f, s * 0.51f)
        quadraticTo(s * 0.37f, s * 0.48f, s * 0.43f, s * 0.44f)
        // Chest curving down to pedestal
        cubicTo(s * 0.36f, s * 0.54f, s * 0.28f, s * 0.63f, s * 0.26f, s * 0.72f)
        lineTo(s * 0.18f, s * 0.78f)
        close()
    }
    drawPathWithShadowAndOutline(knight, s, fillBrush, palette, outlineStroke)

    // Crisp Eye + Nostril + Mane curve + Base line
    drawCircle(
        color = palette.detailAccent,
        radius = s * 0.032f,
        center = Offset(s * 0.36f, s * 0.29f)
    )
    drawCircle(
        color = palette.detailAccent,
        radius = s * 0.020f,
        center = Offset(s * 0.23f, s * 0.46f)
    )
    val maneCurve = Path().apply {
        moveTo(s * 0.55f, s * 0.25f)
        cubicTo(s * 0.67f, s * 0.34f, s * 0.68f, s * 0.52f, s * 0.62f, s * 0.68f)
    }
    drawPath(path = maneCurve, color = palette.detailAccent, style = detailStroke)
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.24f, s * 0.78f),
        end = Offset(s * 0.76f, s * 0.78f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawStauntonBishop(
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    val body = Path().apply {
        moveTo(s * 0.19f, s * 0.88f)
        lineTo(s * 0.81f, s * 0.88f)
        lineTo(s * 0.81f, s * 0.80f)
        quadraticTo(s * 0.70f, s * 0.74f, s * 0.63f, s * 0.66f)
        lineTo(s * 0.61f, s * 0.58f)
        // Mitre dome right side
        cubicTo(s * 0.73f, s * 0.48f, s * 0.71f, s * 0.28f, s * 0.50f, s * 0.19f)
        // Mitre dome left side
        cubicTo(s * 0.29f, s * 0.28f, s * 0.27f, s * 0.48f, s * 0.39f, s * 0.58f)
        lineTo(s * 0.37f, s * 0.66f)
        quadraticTo(s * 0.30f, s * 0.74f, s * 0.19f, s * 0.80f)
        close()
    }
    drawPathWithShadowAndOutline(body, s, fillBrush, palette, outlineStroke)

    // Top finial orb
    val finialCenter = Offset(s * 0.50f, s * 0.135f)
    val finialRadius = s * 0.062f
    drawCircle(
        color = palette.shadowColor,
        radius = finialRadius,
        center = finialCenter + Offset(s * 0.018f, s * 0.025f)
    )
    drawCircle(brush = fillBrush, radius = finialRadius, center = finialCenter)
    drawCircle(color = palette.outline, radius = finialRadius, center = finialCenter, style = outlineStroke)

    // Classic Bishop mitre slash + cross accent + collar + pedestal line
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.44f, s * 0.37f),
        end = Offset(s * 0.58f, s * 0.27f),
        strokeWidth = detailStroke.width * 1.15f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.37f, s * 0.60f),
        end = Offset(s * 0.63f, s * 0.60f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.26f, s * 0.79f),
        end = Offset(s * 0.74f, s * 0.79f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawStauntonQueen(
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    val crown = Path().apply {
        moveTo(s * 0.18f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.78f)
        lineTo(s * 0.74f, s * 0.70f)
        lineTo(s * 0.84f, s * 0.28f)
        lineTo(s * 0.68f, s * 0.50f)
        lineTo(s * 0.66f, s * 0.20f)
        lineTo(s * 0.55f, s * 0.47f)
        lineTo(s * 0.50f, s * 0.17f)
        lineTo(s * 0.45f, s * 0.47f)
        lineTo(s * 0.34f, s * 0.20f)
        lineTo(s * 0.32f, s * 0.50f)
        lineTo(s * 0.16f, s * 0.28f)
        lineTo(s * 0.26f, s * 0.70f)
        lineTo(s * 0.18f, s * 0.78f)
        close()
    }
    drawPathWithShadowAndOutline(crown, s, fillBrush, palette, outlineStroke)

    // 5 Royal Crown Pearls
    val pearls = listOf(
        Offset(s * 0.15f, s * 0.26f),
        Offset(s * 0.33f, s * 0.18f),
        Offset(s * 0.50f, s * 0.14f),
        Offset(s * 0.67f, s * 0.18f),
        Offset(s * 0.85f, s * 0.26f)
    )
    val pearlR = s * 0.048f
    pearls.forEach { center ->
        drawCircle(brush = fillBrush, radius = pearlR, center = center)
        drawCircle(color = palette.outline, radius = pearlR, center = center, style = detailStroke)
    }

    // Crown diadem band & pedestal groove
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.28f, s * 0.68f),
        end = Offset(s * 0.72f, s * 0.68f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.24f, s * 0.78f),
        end = Offset(s * 0.76f, s * 0.78f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.drawStauntonKing(
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    // Royal Cross Finial
    val cross = Path().apply {
        moveTo(s * 0.455f, s * 0.07f)
        lineTo(s * 0.545f, s * 0.07f)
        lineTo(s * 0.545f, s * 0.145f)
        lineTo(s * 0.62f, s * 0.145f)
        lineTo(s * 0.62f, s * 0.225f)
        lineTo(s * 0.545f, s * 0.225f)
        lineTo(s * 0.545f, s * 0.30f)
        lineTo(s * 0.455f, s * 0.30f)
        lineTo(s * 0.455f, s * 0.225f)
        lineTo(s * 0.38f, s * 0.225f)
        lineTo(s * 0.38f, s * 0.145f)
        lineTo(s * 0.455f, s * 0.145f)
        close()
    }
    drawPathWithShadowAndOutline(cross, s, fillBrush, palette, outlineStroke)

    // Imperial King Crown Body
    val body = Path().apply {
        moveTo(s * 0.18f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.88f)
        lineTo(s * 0.82f, s * 0.78f)
        lineTo(s * 0.74f, s * 0.70f)
        cubicTo(s * 0.87f, s * 0.55f, s * 0.84f, s * 0.31f, s * 0.65f, s * 0.30f)
        quadraticTo(s * 0.56f, s * 0.30f, s * 0.50f, s * 0.38f)
        quadraticTo(s * 0.44f, s * 0.30f, s * 0.35f, s * 0.30f)
        cubicTo(s * 0.16f, s * 0.31f, s * 0.13f, s * 0.55f, s * 0.26f, s * 0.70f)
        lineTo(s * 0.18f, s * 0.78f)
        close()
    }
    drawPathWithShadowAndOutline(body, s, fillBrush, palette, outlineStroke)

    // Center imperial ridge + crown collar + pedestal accent
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.50f, s * 0.39f),
        end = Offset(s * 0.50f, s * 0.64f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.28f, s * 0.68f),
        end = Offset(s * 0.72f, s * 0.68f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = palette.detailAccent,
        start = Offset(s * 0.24f, s * 0.78f),
        end = Offset(s * 0.76f, s * 0.78f),
        strokeWidth = detailStroke.width,
        cap = StrokeCap.Round
    )
}

/**
 * Modern Neo style: Clean, ultra-bold geometric tournament silhouettes with crisp modern lines.
 */
private fun DrawScope.drawModernNeoPiece(
    type: PieceType,
    s: Float,
    fillBrush: Brush,
    palette: PiecePalette,
    outlineStroke: Stroke,
    detailStroke: Stroke
) {
    when (type) {
        PieceType.PAWN -> {
            val base = Path().apply {
                moveTo(s * 0.24f, s * 0.87f)
                lineTo(s * 0.76f, s * 0.87f)
                lineTo(s * 0.61f, s * 0.44f)
                lineTo(s * 0.39f, s * 0.44f)
                close()
            }
            drawPathWithShadowAndOutline(base, s, fillBrush, palette, outlineStroke)
            val headCenter = Offset(s * 0.50f, s * 0.29f)
            val r = s * 0.155f
            drawCircle(color = palette.shadowColor, radius = r, center = headCenter + Offset(s * 0.02f, s * 0.03f))
            drawCircle(brush = fillBrush, radius = r, center = headCenter)
            drawCircle(color = palette.outline, radius = r, center = headCenter, style = outlineStroke)
        }

        PieceType.ROOK -> {
            val path = Path().apply {
                moveTo(s * 0.20f, s * 0.87f)
                lineTo(s * 0.80f, s * 0.87f)
                lineTo(s * 0.74f, s * 0.74f)
                lineTo(s * 0.71f, s * 0.34f)
                lineTo(s * 0.78f, s * 0.34f)
                lineTo(s * 0.78f, s * 0.14f)
                lineTo(s * 0.64f, s * 0.14f)
                lineTo(s * 0.64f, s * 0.24f)
                lineTo(s * 0.56f, s * 0.24f)
                lineTo(s * 0.56f, s * 0.14f)
                lineTo(s * 0.44f, s * 0.14f)
                lineTo(s * 0.44f, s * 0.24f)
                lineTo(s * 0.36f, s * 0.24f)
                lineTo(s * 0.36f, s * 0.14f)
                lineTo(s * 0.22f, s * 0.14f)
                lineTo(s * 0.22f, s * 0.34f)
                lineTo(s * 0.29f, s * 0.34f)
                lineTo(s * 0.26f, s * 0.74f)
                close()
            }
            drawPathWithShadowAndOutline(path, s, fillBrush, palette, outlineStroke)
            drawLine(
                color = palette.detailAccent,
                start = Offset(s * 0.32f, s * 0.74f),
                end = Offset(s * 0.68f, s * 0.74f),
                strokeWidth = detailStroke.width,
                cap = StrokeCap.Round
            )
        }

        PieceType.KNIGHT -> {
            // Bold angular geometric horse silhouette
            val path = Path().apply {
                moveTo(s * 0.20f, s * 0.87f)
                lineTo(s * 0.80f, s * 0.87f)
                lineTo(s * 0.76f, s * 0.34f)
                lineTo(s * 0.55f, s * 0.12f)
                lineTo(s * 0.44f, s * 0.20f)
                lineTo(s * 0.18f, s * 0.42f)
                lineTo(s * 0.25f, s * 0.54f)
                lineTo(s * 0.46f, s * 0.46f)
                lineTo(s * 0.25f, s * 0.72f)
                close()
            }
            drawPathWithShadowAndOutline(path, s, fillBrush, palette, outlineStroke)
            drawCircle(
                color = palette.detailAccent,
                radius = s * 0.036f,
                center = Offset(s * 0.40f, s * 0.32f)
            )
        }

        PieceType.BISHOP -> {
            val path = Path().apply {
                moveTo(s * 0.22f, s * 0.87f)
                lineTo(s * 0.78f, s * 0.87f)
                lineTo(s * 0.64f, s * 0.60f)
                lineTo(s * 0.70f, s * 0.40f)
                lineTo(s * 0.50f, s * 0.15f)
                lineTo(s * 0.30f, s * 0.40f)
                lineTo(s * 0.36f, s * 0.60f)
                close()
            }
            drawPathWithShadowAndOutline(path, s, fillBrush, palette, outlineStroke)
            drawLine(
                color = palette.detailAccent,
                start = Offset(s * 0.43f, s * 0.42f),
                end = Offset(s * 0.59f, s * 0.30f),
                strokeWidth = detailStroke.width * 1.2f,
                cap = StrokeCap.Round
            )
            drawRoundRect(
                color = palette.detailAccent,
                topLeft = Offset(s * 0.32f, s * 0.73f),
                size = Size(s * 0.36f, s * 0.055f),
                cornerRadius = CornerRadius(s * 0.02f)
            )
        }

        PieceType.QUEEN -> {
            val path = Path().apply {
                moveTo(s * 0.20f, s * 0.87f)
                lineTo(s * 0.80f, s * 0.87f)
                lineTo(s * 0.84f, s * 0.24f)
                lineTo(s * 0.64f, s * 0.48f)
                lineTo(s * 0.50f, s * 0.14f)
                lineTo(s * 0.36f, s * 0.48f)
                lineTo(s * 0.16f, s * 0.24f)
                close()
            }
            drawPathWithShadowAndOutline(path, s, fillBrush, palette, outlineStroke)
            drawCircle(color = palette.detailAccent, radius = s * 0.042f, center = Offset(s * 0.50f, s * 0.65f))
            drawLine(
                color = palette.detailAccent,
                start = Offset(s * 0.28f, s * 0.76f),
                end = Offset(s * 0.72f, s * 0.76f),
                strokeWidth = detailStroke.width,
                cap = StrokeCap.Round
            )
        }

        PieceType.KING -> {
            val path = Path().apply {
                moveTo(s * 0.20f, s * 0.87f)
                lineTo(s * 0.80f, s * 0.87f)
                lineTo(s * 0.82f, s * 0.40f)
                lineTo(s * 0.64f, s * 0.32f)
                lineTo(s * 0.50f, s * 0.42f)
                lineTo(s * 0.36f, s * 0.32f)
                lineTo(s * 0.18f, s * 0.40f)
                close()
            }
            drawPathWithShadowAndOutline(path, s, fillBrush, palette, outlineStroke)
            // Bold geometric cross top
            val crossPath = Path().apply {
                addRect(Rect(s * 0.455f, s * 0.08f, s * 0.545f, s * 0.34f))
                addRect(Rect(s * 0.37f, s * 0.155f, s * 0.63f, s * 0.245f))
            }
            drawPathWithShadowAndOutline(crossPath, s, fillBrush, palette, outlineStroke)
            drawLine(
                color = palette.detailAccent,
                start = Offset(s * 0.29f, s * 0.75f),
                end = Offset(s * 0.71f, s * 0.75f),
                strokeWidth = detailStroke.width,
                cap = StrokeCap.Round
            )
        }
    }
}
