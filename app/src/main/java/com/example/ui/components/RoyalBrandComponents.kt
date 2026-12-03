package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CinzelFontFamily
import com.example.ui.theme.RoyalChessThemeTokens

/**
 * Branded crowned white chess knight emblem framed in royal blue and brushed gold.
 */
@Composable
fun RoyalKnightEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    shape: Shape = RoundedCornerShape(14.dp),
    borderWidth: Dp = 1.5.dp,
    elevated: Boolean = true
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val goldRing = Brush.linearGradient(
        colors = listOf(extended.gold, extended.skyBlue, extended.goldRich)
    )

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (elevated) {
                    Modifier.shadow(
                        elevation = 8.dp,
                        shape = shape,
                        ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                        spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                    )
                } else {
                    Modifier
                }
            )
            .clip(shape)
            .border(width = borderWidth, brush = goldRing, shape = shape),
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_royal_knight),
            contentDescription = stringResource(R.string.cd_royal_knight_logo),
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop
        )
    }
}

@Composable
fun RoyalChessWordmark(
    modifier: Modifier = Modifier,
    onDarkBackground: Boolean = false,
    showTagline: Boolean = false,
    compact: Boolean = false
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val primaryTextColor = if (onDarkBackground) Color.White else MaterialTheme.colorScheme.primary
    val accentColor = if (onDarkBackground) extended.gold else extended.goldRich
    val titleStyle = if (compact) {
        MaterialTheme.typography.titleMedium.copy(
            fontFamily = CinzelFontFamily,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            letterSpacing = 0.8.sp
        )
    } else {
        MaterialTheme.typography.titleLarge.copy(
            fontFamily = CinzelFontFamily,
            letterSpacing = 1.8.sp
        )
    }

    val wordmarkText = buildAnnotatedString {
        withStyle(SpanStyle(color = primaryTextColor, fontWeight = FontWeight.Bold)) {
            append("ROYAL ")
        }
        withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.SemiBold)) {
            append("CHESS")
        }
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = wordmarkText,
            style = titleStyle,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
        if (showTagline) {
            Text(
                text = stringResource(R.string.brand_tagline),
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                color = if (onDarkBackground) {
                    Color.White.copy(alpha = 0.78f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

enum class PillTone {
    GOLD,
    SKY,
    ROYAL,
    NEUTRAL
}

@Composable
fun StatusPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: PillTone = PillTone.ROYAL
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val (bg, fg, border) = when (tone) {
        PillTone.GOLD -> Triple(
            extended.goldContainer,
            extended.onGoldContainer,
            extended.gold.copy(alpha = 0.6f)
        )
        PillTone.SKY -> Triple(
            extended.skyBlueContainer,
            extended.onSkyBlueContainer,
            extended.skyBlue.copy(alpha = 0.5f)
        )
        PillTone.ROYAL -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
        )
        PillTone.NEUTRAL -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            MaterialTheme.colorScheme.outline
        )
    }

    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SubtleCheckerAccentStrip(
    modifier: Modifier = Modifier,
    activeColor: Color = MaterialTheme.colorScheme.primary
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(6) { index ->
            Box(
                modifier = Modifier
                    .size(width = if (index % 2 == 0) 10.dp else 6.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(
                        if (index % 2 == 0) activeColor else activeColor.copy(alpha = 0.25f)
                    )
            )
        }
    }
}
