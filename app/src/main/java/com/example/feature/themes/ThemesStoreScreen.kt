package com.example.feature.themes

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ads.UnityAdsManager
import com.example.core.chess.model.BoardState
import com.example.core.chess.model.BoardTheme
import com.example.core.chess.model.ChessPiece
import com.example.core.chess.model.PieceColor
import com.example.core.chess.model.PieceStyle
import com.example.core.chess.model.PieceType
import com.example.core.chess.model.Square
import com.example.core.chess.model.ThemeTier
import com.example.data.preferences.UserPreferences
import com.example.ui.components.ChessBoardView
import com.example.ui.components.ChessPieceVector
import com.example.ui.components.CoinThemeUnlockDialog
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalCoinIcon
import com.example.ui.components.RoyalCoinsBadge
import com.example.ui.components.RoyalSectionHeader
import com.example.ui.components.RoyalSubScreenTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.VipCrownBadge
import com.example.ui.components.boardThemeColors
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalBlueMidnight
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalGoldDeep
import com.example.ui.theme.RoyalGoldRich
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.RoyalSuccess
import com.example.ui.theme.RoyalSuccessContainer

private sealed interface PendingUnlockTarget {
    data class Board(val theme: BoardTheme) : PendingUnlockTarget
    data class Pieces(val style: PieceStyle) : PendingUnlockTarget
}

/**
 * 3-Tier Luxury Board & Piece Themes Store:
 * - Tier 1: Free Starter (Tournament Green & Classic Staunton)
 * - Tier 2: Unlock with Royal Coins (Royal Blue, Classic Walnut, Carved Wood, Modern Neo)
 * - Tier 3: Royal VIP Exclusive (Imperial 24K Gold & Marble, Emerald & Diamond Palace,
 *   Royal Crown 24K Gold, Crystal & Sapphire)
 */
@Composable
fun ThemesStoreScreen(
    preferences: UserPreferences,
    onSelectOrUnlockBoardTheme: (BoardTheme) -> Unit,
    onSelectOrUnlockPieceStyle: (PieceStyle) -> Unit,
    onWatchRewardedAdCoins: (Int) -> Unit = {},
    onOpenVipPass: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val hostActivity = remember(context) { context.findThemesHostActivity() }
    val unityAdsState by UnityAdsManager.state.collectAsStateWithLifecycle()
    val extended = RoyalChessThemeTokens.extendedColors
    val scrollState = rememberScrollState()
    val showcaseBoard = remember { buildStoreShowcaseBoard() }

    // Allow users to live-preview any theme (including locked Tier 2/3 luxury sets) on the top board
    var previewBoardTheme by remember(preferences.boardTheme) { mutableStateOf(preferences.boardTheme) }
    var previewPieceStyle by remember(preferences.pieceStyle) { mutableStateOf(preferences.pieceStyle) }
    var pendingUnlockTarget by remember { mutableStateOf<PendingUnlockTarget?>(null) }
    var storeBannerMessage by remember { mutableStateOf<String?>(null) }

    fun handleBoardClick(theme: BoardTheme) {
        previewBoardTheme = theme
        storeBannerMessage = null
        if (preferences.isBoardThemeUnlocked(theme)) {
            onSelectOrUnlockBoardTheme(theme)
        } else {
            when (theme.tier) {
                ThemeTier.ROYAL_COINS -> pendingUnlockTarget = PendingUnlockTarget.Board(theme)
                ThemeTier.VIP_EXCLUSIVE -> onOpenVipPass()
                ThemeTier.FREE -> onSelectOrUnlockBoardTheme(theme)
            }
        }
    }

    fun handlePieceClick(style: PieceStyle) {
        previewPieceStyle = style
        storeBannerMessage = null
        if (preferences.isPieceStyleUnlocked(style)) {
            onSelectOrUnlockPieceStyle(style)
        } else {
            when (style.tier) {
                ThemeTier.ROYAL_COINS -> pendingUnlockTarget = PendingUnlockTarget.Pieces(style)
                ThemeTier.VIP_EXCLUSIVE -> onOpenVipPass()
                ThemeTier.FREE -> onSelectOrUnlockPieceStyle(style)
            }
        }
    }

    Scaffold(
        modifier = modifier.testTag("themes_store_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            RoyalSubScreenTopBar(
                title = "Themes Store",
                subtitle = "Boards & Chess Sets",
                onNavigateBack = onNavigateBack,
                centerTitle = false,
                actions = {
                    Row(
                        modifier = Modifier.padding(end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (preferences.isVipActive) {
                            VipCrownBadge(label = "VIP")
                        }
                        RoyalCoinsBadge(
                            coins = preferences.royalCoins,
                            testTag = "themes_store_coins_badge"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(scrollState)
                .padding(horizontal = 18.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 820.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Live Showcase Preview Card
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.2.dp, extended.cardBorder),
                    shadowElevation = 4.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Live Board & Piece Preview",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "${previewBoardTheme.label} • ${previewPieceStyle.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val previewUnlocked = preferences.isBoardThemeUnlocked(previewBoardTheme) &&
                                preferences.isPieceStyleUnlocked(previewPieceStyle)
                            StatusPill(
                                text = if (previewUnlocked) "EQUIPPED" else "PREVIEW",
                                tone = if (previewUnlocked) PillTone.ROYAL else PillTone.GOLD
                            )
                        }

                        ChessBoardView(
                            boardState = showcaseBoard,
                            boardTheme = previewBoardTheme,
                            pieceStyle = previewPieceStyle,
                            showCoordinates = preferences.showCoordinates,
                            lastMoveFrom = Square(4, 1),
                            lastMoveTo = Square(4, 3),
                            interactive = false,
                            modifier = Modifier.widthIn(max = 276.dp)
                        )
                    }
                }

                if (!storeBannerMessage.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalSuccessContainer,
                        border = BorderStroke(1.dp, RoyalSuccess)
                    ) {
                        Text(
                            text = storeBannerMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = RoyalSuccess,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                // Royal VIP Pass Promo Banner
                RoyalVipStorePromoBanner(
                    isVipActive = preferences.isVipActive,
                    onOpenVipPass = onOpenVipPass
                )

                // TIER 1 — FREE STARTER
                RoyalSectionHeader(
                    title = "Tier 1 • Free Starter",
                    trailingLabel = "Unlocked"
                )
                val freeBoards = BoardTheme.entries.filter { it.tier == ThemeTier.FREE }
                freeBoards.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { theme ->
                            StoreBoardCard(
                                theme = theme,
                                isEquipped = preferences.boardTheme == theme,
                                isUnlocked = true,
                                onClick = { handleBoardClick(theme) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                val freePieces = PieceStyle.entries.filter { it.tier == ThemeTier.FREE }
                freePieces.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { style ->
                            StorePieceCard(
                                style = style,
                                previewBoardTheme = previewBoardTheme,
                                isEquipped = preferences.pieceStyle == style,
                                isUnlocked = true,
                                onClick = { handlePieceClick(style) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // TIER 2 — UNLOCK WITH ROYAL COINS
                RoyalSectionHeader(
                    title = "Tier 2 • Royal Coins Collection",
                    trailingLabel = "Permanent Unlock"
                )
                Text(
                    text = "Earn Royal Coins by solving Daily Puzzles (+25 Coins), completing Learn Chess lessons (+50 Coins), or watching a rewarded video (+25 Coins).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Unity Ads Rewarded Video Card (+25 Royal Coins on completion)
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = extended.goldContainer,
                    border = BorderStroke(1.2.dp, RoyalGoldRich),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("themes_store_watch_ad_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RoyalGold.copy(alpha = 0.28f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayCircle,
                                contentDescription = null,
                                tint = RoyalGoldDeep,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Watch Ad for +25 Royal Coins",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = RoyalInk
                            )
                            Text(
                                text = unityAdsState.rewardedStatusMessage
                                    ?: "Coins are credited to your Firebase balance once the video finishes.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RoyalInk.copy(alpha = 0.78f)
                            )
                        }
                        Button(
                            onClick = {
                                if (unityAdsState.canRetryRewarded) {
                                    UnityAdsManager.retryRewardedCoinsAd(
                                        activity = hostActivity,
                                        onRewardEarned = { amount ->
                                            onWatchRewardedAdCoins(amount)
                                            storeBannerMessage = "+$amount Royal Coins credited to your balance!"
                                        },
                                        onStatusMessage = { msg ->
                                            storeBannerMessage = msg
                                        }
                                    )
                                } else {
                                    UnityAdsManager.showRewardedCoinsAd(
                                        activity = hostActivity,
                                        onRewardEarned = { amount ->
                                            onWatchRewardedAdCoins(amount)
                                            storeBannerMessage = "+$amount Royal Coins credited to your balance!"
                                        },
                                        onStatusMessage = { msg ->
                                            storeBannerMessage = msg
                                        }
                                    )
                                }
                            },
                            enabled = !unityAdsState.isShowingAd && !unityAdsState.isLoadingRewarded,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoyalBlue,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("themes_store_watch_ad_button")
                        ) {
                            Text(
                                text = when {
                                    unityAdsState.isShowingAd || unityAdsState.isLoadingRewarded -> "Loading..."
                                    unityAdsState.canRetryRewarded -> "Retry"
                                    else -> "+25 Coins"
                                },
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                    }
                }

                val coinBoards = BoardTheme.entries.filter { it.tier == ThemeTier.ROYAL_COINS }
                coinBoards.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { theme ->
                            StoreBoardCard(
                                theme = theme,
                                isEquipped = preferences.boardTheme == theme,
                                isUnlocked = preferences.isBoardThemeUnlocked(theme),
                                onClick = { handleBoardClick(theme) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                val coinPieces = PieceStyle.entries.filter { it.tier == ThemeTier.ROYAL_COINS }
                coinPieces.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { style ->
                            StorePieceCard(
                                style = style,
                                previewBoardTheme = previewBoardTheme,
                                isEquipped = preferences.pieceStyle == style,
                                isUnlocked = preferences.isPieceStyleUnlocked(style),
                                onClick = { handlePieceClick(style) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                // TIER 3 — ROYAL VIP EXCLUSIVE (ULTRA-LUXURY)
                RoyalSectionHeader(
                    title = "Tier 3 • Royal VIP Exclusive",
                    trailingLabel = "Ultra-Luxury"
                )

                val vipBoards = BoardTheme.entries.filter { it.tier == ThemeTier.VIP_EXCLUSIVE }
                vipBoards.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { theme ->
                            StoreBoardCard(
                                theme = theme,
                                isEquipped = preferences.boardTheme == theme,
                                isUnlocked = preferences.isBoardThemeUnlocked(theme),
                                onClick = { handleBoardClick(theme) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                val vipPieces = PieceStyle.entries.filter { it.tier == ThemeTier.VIP_EXCLUSIVE }
                vipPieces.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { style ->
                            StorePieceCard(
                                style = style,
                                previewBoardTheme = previewBoardTheme,
                                isEquipped = preferences.pieceStyle == style,
                                isUnlocked = preferences.isPieceStyleUnlocked(style),
                                onClick = { handlePieceClick(style) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }

    when (val target = pendingUnlockTarget) {
        is PendingUnlockTarget.Board -> {
            CoinThemeUnlockDialog(
                itemName = target.theme.label,
                itemCategory = "Board Theme",
                coinPrice = target.theme.coinPrice,
                currentCoins = preferences.royalCoins,
                onConfirmUnlock = {
                    onSelectOrUnlockBoardTheme(target.theme)
                    storeBannerMessage = "${target.theme.label} unlocked permanently & equipped!"
                    pendingUnlockTarget = null
                },
                onDismiss = { pendingUnlockTarget = null }
            )
        }
        is PendingUnlockTarget.Pieces -> {
            CoinThemeUnlockDialog(
                itemName = target.style.label,
                itemCategory = "Piece Design",
                coinPrice = target.style.coinPrice,
                currentCoins = preferences.royalCoins,
                onConfirmUnlock = {
                    onSelectOrUnlockPieceStyle(target.style)
                    storeBannerMessage = "${target.style.label} unlocked permanently & equipped!"
                    pendingUnlockTarget = null
                },
                onDismiss = { pendingUnlockTarget = null }
            )
        }
        null -> Unit
    }
}

@Composable
private fun RoyalVipStorePromoBanner(
    isVipActive: Boolean,
    onOpenVipPass: () -> Unit
) {
    Surface(
        onClick = onOpenVipPass,
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.4.dp, RoyalGold),
        shadowElevation = 5.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("themes_store_vip_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.horizontalGradient(listOf(RoyalBlueMidnight, RoyalBlueDeep, RoyalBlue)))
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(RoyalGold.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.WorkspacePremium,
                    contentDescription = null,
                    tint = RoyalGold,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isVipActive) "Royal VIP Pass Active" else "Unlock Royal VIP Pass",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                    color = PureWhite
                )
                Text(
                    text = if (isVipActive) {
                        "All Ultra-Luxury VIP sets unlocked • 100% Ad-Free • 2x Daily Puzzle Coins"
                    } else {
                        "24K Gold & Emerald Palace sets, 100% Ad-Free, VIP Crown & 2x Puzzle Coins"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = PureWhite.copy(alpha = 0.85f)
                )
            }
            Button(
                onClick = onOpenVipPass,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalGold,
                    contentColor = RoyalInk
                ),
                modifier = Modifier.height(38.dp)
            ) {
                Text(
                    text = if (isVipActive) "VIP" else "Upgrade",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold)
                )
            }
        }
    }
}

@Composable
private fun StoreBoardCard(
    theme: BoardTheme,
    isEquipped: Boolean,
    isUnlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val (light, dark) = boardThemeColors(theme)
    val isVipTier = theme.tier == ThemeTier.VIP_EXCLUSIVE

    Card(
        onClick = onClick,
        modifier = modifier.testTag("store_board_${theme.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = when {
                isEquipped -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                isVipTier -> MaterialTheme.colorScheme.surface
                else -> MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isEquipped) 2.dp else if (isVipTier) 1.3.dp else 1.dp,
            color = when {
                isEquipped -> RoyalGold
                isVipTier -> RoyalGoldRich.copy(alpha = 0.7f)
                else -> extended.cardBorder
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isEquipped || isVipTier) 3.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    Row(modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.weight(1f).fillMaxSize().background(light))
                        Box(modifier = Modifier.weight(1f).fillMaxSize().background(dark))
                    }
                    Row(modifier = Modifier.weight(1f)) {
                        Box(modifier = Modifier.weight(1f).fillMaxSize().background(dark))
                        Box(modifier = Modifier.weight(1f).fillMaxSize().background(light))
                    }
                }
                StoreItemStatusBadge(
                    tier = theme.tier,
                    coinPrice = theme.coinPrice,
                    isEquipped = isEquipped,
                    isUnlocked = isUnlocked
                )
            }

            Column {
                Text(
                    text = theme.label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isEquipped) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Board • ${theme.subtitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StorePieceCard(
    style: PieceStyle,
    previewBoardTheme: BoardTheme,
    isEquipped: Boolean,
    isUnlocked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val (lightSq, darkSq) = boardThemeColors(previewBoardTheme)
    val isVipTier = style.tier == ThemeTier.VIP_EXCLUSIVE

    Card(
        onClick = onClick,
        modifier = modifier.testTag("store_piece_${style.id}"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (isEquipped) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (isEquipped) 2.dp else if (isVipTier) 1.3.dp else 1.dp,
            color = when {
                isEquipped -> RoyalGold
                isVipTier -> RoyalGoldRich.copy(alpha = 0.7f)
                else -> extended.cardBorder
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isEquipped || isVipTier) 3.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Row(modifier = Modifier.size(width = 68.dp, height = 38.dp)) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(darkSq),
                            contentAlignment = Alignment.Center
                        ) {
                            ChessPieceVector(
                                type = PieceType.KNIGHT,
                                color = PieceColor.WHITE,
                                pieceStyle = style,
                                modifier = Modifier.fillMaxSize(0.84f)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(lightSq),
                            contentAlignment = Alignment.Center
                        ) {
                            ChessPieceVector(
                                type = PieceType.KING,
                                color = PieceColor.BLACK,
                                pieceStyle = style,
                                modifier = Modifier.fillMaxSize(0.84f)
                            )
                        }
                    }
                }

                StoreItemStatusBadge(
                    tier = style.tier,
                    coinPrice = style.coinPrice,
                    isEquipped = isEquipped,
                    isUnlocked = isUnlocked
                )
            }

            Column {
                Text(
                    text = style.label,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isEquipped) RoyalBlue else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Pieces • ${style.subtitle}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun StoreItemStatusBadge(
    tier: ThemeTier,
    coinPrice: Int,
    isEquipped: Boolean,
    isUnlocked: Boolean
) {
    when {
        isEquipped -> {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Equipped",
                tint = RoyalBlue,
                modifier = Modifier.size(22.dp)
            )
        }
        isUnlocked -> {
            StatusPill(text = "OWNED", tone = PillTone.SKY)
        }
        tier == ThemeTier.ROYAL_COINS -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = RoyalGold.copy(alpha = 0.22f),
                border = BorderStroke(1.dp, RoyalGoldRich)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    RoyalCoinIcon(
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = "$coinPrice",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = RoyalInk
                    )
                }
            }
        }
        else -> {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = RoyalBlueMidnight,
                border = BorderStroke(1.dp, RoyalGold)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "VIP Exclusive",
                        tint = RoyalGold,
                        modifier = Modifier.size(12.dp)
                    )
                    Text(
                        text = "VIP",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = RoyalGold
                    )
                }
            }
        }
    }
}

private fun buildStoreShowcaseBoard(): BoardState {
    val initial = BoardState.initial().pieces.toMutableMap()
    initial.remove(Square(4, 1))
    initial[Square(4, 3)] = ChessPiece(PieceType.PAWN, PieceColor.WHITE)
    initial.remove(Square(4, 6))
    initial[Square(4, 4)] = ChessPiece(PieceType.PAWN, PieceColor.BLACK)
    initial.remove(Square(6, 0))
    initial[Square(5, 2)] = ChessPiece(PieceType.KNIGHT, PieceColor.WHITE)
    initial.remove(Square(1, 7))
    initial[Square(2, 5)] = ChessPiece(PieceType.KNIGHT, PieceColor.BLACK)
    return BoardState(initial)
}

private tailrec fun Context.findThemesHostActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findThemesHostActivity()
    else -> null
}
