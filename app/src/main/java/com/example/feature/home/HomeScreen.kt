package com.example.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.ads.AdConfig
import com.example.core.ads.RoyalBannerAdSlot
import com.example.core.chess.puzzles.PuzzleCatalog
import com.example.data.preferences.UserPreferences
import com.example.ui.components.PillTone
import com.example.ui.components.RoyalChessWordmark
import com.example.ui.components.RoyalCoinsBadge
import com.example.ui.components.RoyalFeatureGridCard
import com.example.ui.components.RoyalKnightEmblem
import com.example.ui.components.RoyalPlayerAvatar
import com.example.ui.components.RoyalWideActionCard
import com.example.ui.components.StatusPill
import com.example.ui.components.VipCrownBadge
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.RoyalBlueDeep
import com.example.ui.theme.RoyalBlueMidnight
import com.example.ui.theme.RoyalChessThemeTokens
import com.example.ui.theme.RoyalGold
import com.example.ui.theme.RoyalInk
import com.example.ui.theme.SkyBlue

@Composable
fun HomeScreen(
    preferences: UserPreferences,
    onPlayOnlineClick: () -> Unit,
    onPlayWithFriendClick: () -> Unit,
    onPlayOfflineClick: () -> Unit,
    onThemesClick: () -> Unit,
    onLeaderboardClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = RoyalChessThemeTokens.extendedColors
    val scrollState = rememberScrollState()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("home_screen")
    ) {
        val isWide = maxWidth >= 600.dp

        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .statusBarsPadding()
                    .padding(horizontal = if (isWide) 28.dp else 18.dp)
                    .padding(top = 14.dp, bottom = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 980.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    RoyalHomeHeader(
                        preferences = preferences,
                        onCoinsClick = onThemesClick,
                        onProfileClick = onProfileClick,
                        onSettingsClick = onSettingsClick
                    )

                    RoyalHeroCard(
                        preferences = preferences,
                        isWide = isWide,
                        onPlayOfflineClick = onPlayOfflineClick,
                        onPlayOnlineClick = onPlayOnlineClick
                    )

                    // Quick Live Stats Strip
                    HomeQuickStatsStrip(preferences = preferences)

                    // Play with Friend (6-Character Room Code & Sharesheet)
                    RoyalWideActionCard(
                        title = "Play with Friend",
                        subtitle = "Create a 6-character Room Code, share via WhatsApp/Messages & talk live",
                        icon = Icons.Rounded.GroupAdd,
                        badgeText = "ROOM CODE",
                        badgeTone = PillTone.GOLD,
                        iconTint = extended.onGoldContainer,
                        iconBackground = extended.goldContainer,
                        testTag = "home_card_play_with_friend",
                        onClick = onPlayWithFriendClick
                    )

                    // Clean 2-Column Quick-Access Row: Themes Store & Leaderboard
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        RoyalFeatureGridCard(
                            title = "Themes",
                            subtitle = "${preferences.boardTheme.label} • Luxury boards & sets",
                            icon = Icons.Rounded.Palette,
                            badgeText = if (preferences.isVipActive) "VIP" else "STORE",
                            badgeTone = PillTone.GOLD,
                            accentColor = extended.onGoldContainer,
                            iconContainerColor = extended.goldContainer,
                            testTag = "home_card_themes",
                            onClick = onThemesClick,
                            modifier = Modifier.weight(1f)
                        )

                        RoyalFeatureGridCard(
                            title = stringResource(R.string.nav_leaderboard),
                            subtitle = "${preferences.localElo} ELO • ${preferences.rankTitle}",
                            icon = Icons.Rounded.EmojiEvents,
                            badgeText = "RANK",
                            badgeTone = PillTone.ROYAL,
                            accentColor = MaterialTheme.colorScheme.primary,
                            iconContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            testTag = "home_card_leaderboard",
                            onClick = onLeaderboardClick,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Dedicated bottom Banner Ad slot cleanly separated above NavigationBar (hidden until ad loads or when VIP active)
            if (!preferences.isVipActive) {
                RoyalBannerAdSlot(
                    adUnitId = AdConfig.BANNER_HOME_AD_UNIT_ID,
                    testTag = "home_banner_ad",
                    isVipAdFree = preferences.isVipActive,
                    outerPadding = PaddingValues(
                        horizontal = if (isWide) 28.dp else 16.dp,
                        vertical = 6.dp
                    ),
                    modifier = Modifier.widthIn(max = 980.dp)
                )
            }
        }
    }
}

@Composable
private fun RoyalHomeHeader(
    preferences: UserPreferences,
    onCoinsClick: () -> Unit,
    onProfileClick: () -> Unit,
    onSettingsClick: () -> Unit
) {
    val extended = RoyalChessThemeTokens.extendedColors

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            RoyalKnightEmblem(
                size = 40.dp,
                shape = RoundedCornerShape(12.dp),
                borderWidth = 1.5.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                RoyalChessWordmark(compact = true)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "${preferences.displayName} • ${preferences.localElo} ELO",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (preferences.isVipActive) {
                        VipCrownBadge(label = "VIP", testTag = "home_vip_badge")
                    } else if (preferences.isGuest) {
                        StatusPill(text = "GUEST", tone = PillTone.GOLD)
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RoyalCoinsBadge(
                coins = preferences.royalCoins,
                testTag = "home_royal_coins_badge",
                onClick = onCoinsClick
            )

            Surface(
                onClick = onProfileClick,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("home_header_profile_button")
            ) {
                Box(
                    modifier = Modifier.padding(2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    RoyalPlayerAvatar(
                        avatarUrl = preferences.avatarUrl,
                        displayName = preferences.displayName,
                        size = 40.dp,
                        borderWidth = 1.5.dp
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, extended.cardBorder),
                shadowElevation = 1.dp
            ) {
                IconButton(
                    onClick = onSettingsClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("home_header_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.cd_open_settings),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun RoyalHeroCard(
    preferences: UserPreferences,
    isWide: Boolean,
    onPlayOfflineClick: () -> Unit,
    onPlayOnlineClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("home_hero_card"),
        shape = MaterialTheme.shapes.extraLarge,
        shadowElevation = 10.dp,
        border = BorderStroke(1.2.dp, RoyalGold.copy(alpha = 0.45f)),
        color = RoyalBlue
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isWide) 244.dp else 260.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_royal_chess_hero),
                contentDescription = stringResource(R.string.cd_hero_chessboard),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            0.0f to RoyalBlueMidnight.copy(alpha = 0.94f),
                            0.58f to RoyalBlueDeep.copy(alpha = 0.84f),
                            1.0f to RoyalBlue.copy(alpha = 0.28f)
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.fillMaxWidth(if (isWide) 0.65f else 0.86f)) {
                    Surface(
                        shape = CircleShape,
                        color = RoyalGold.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, RoyalGold.copy(alpha = 0.65f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = RoyalGold,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "FULL CHESS ENGINE • ${preferences.aiDifficulty.label.uppercase()} AI",
                                style = MaterialTheme.typography.labelSmall,
                                color = RoyalGold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = stringResource(R.string.home_hero_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = PureWhite
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Challenge Royal AI, compete online worldwide, or earn Royal Coins solving daily tactics.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.86f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Button(
                        onClick = onPlayOfflineClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hero_play_offline_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RoyalGold,
                            contentColor = RoyalInk
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SmartToy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.nav_play_offline),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onPlayOnlineClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("hero_play_online_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = PureWhite,
                            contentColor = RoyalBlue
                        ),
                        border = BorderStroke(1.5.dp, SkyBlue),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.nav_play_online),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeQuickStatsStrip(preferences: UserPreferences) {
    val extended = RoyalChessThemeTokens.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        QuickStatTile(
            value = "${preferences.localElo}",
            label = "Local ELO",
            modifier = Modifier.weight(1f),
            borderColor = extended.cardBorder
        )
        QuickStatTile(
            value = "${preferences.gamesPlayed}",
            label = "Matches",
            modifier = Modifier.weight(1f),
            borderColor = extended.cardBorder
        )
        QuickStatTile(
            value = "${preferences.solvedPuzzleIds.size}/${PuzzleCatalog.puzzles.size}",
            label = "Puzzles",
            modifier = Modifier.weight(1f),
            borderColor = extended.cardBorder
        )
    }
}

@Composable
private fun QuickStatTile(
    value: String,
    label: String,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
