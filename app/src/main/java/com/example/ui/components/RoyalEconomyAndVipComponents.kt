package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.core.billing.BillingUiState
import com.example.core.billing.RoyalVipPaymentConfig
import com.example.core.billing.VipPlanOption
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

/**
 * Custom metallic gold Royal Coin emblem featuring a royal diamond center (no "$" symbol).
 */
@Composable
fun RoyalCoinIcon(
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    Canvas(
        modifier = modifier.let { base ->
            if (contentDescription != null) {
                base.semantics { this.contentDescription = contentDescription }
            } else {
                base
            }
        }
    ) {
        val radius = size.minDimension / 2f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFFF2A6), RoyalGold, RoyalGoldRich),
                center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                radius = radius * 1.35f
            ),
            radius = radius,
            center = center
        )
        drawCircle(
            color = RoyalGoldDeep,
            radius = radius - (radius * 0.08f),
            center = center,
            style = Stroke(width = (radius * 0.16f).coerceAtLeast(1f))
        )
        drawCircle(
            color = RoyalGoldDeep.copy(alpha = 0.45f),
            radius = radius * 0.66f,
            center = center,
            style = Stroke(width = (radius * 0.09f).coerceAtLeast(0.8f))
        )
        val gemRadius = radius * 0.34f
        val diamond = Path().apply {
            moveTo(center.x, center.y - gemRadius)
            lineTo(center.x + gemRadius * 0.78f, center.y)
            lineTo(center.x, center.y + gemRadius)
            lineTo(center.x - gemRadius * 0.78f, center.y)
            close()
        }
        drawPath(path = diamond, color = RoyalGoldDeep)
    }
}

/**
 * Compact metallic gold Royal Coins balance badge displayed across Home,
 * Daily Puzzles, Learn Chess, and the Themes Store.
 */
@Composable
fun RoyalCoinsBadge(
    coins: Int,
    modifier: Modifier = Modifier,
    testTag: String = "royal_coins_badge",
    onClick: (() -> Unit)? = null
) {
    val content: @Composable () -> Unit = {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RoyalCoinIcon(
                contentDescription = "Royal Coins",
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = "$coins",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = RoyalInk,
                maxLines = 1,
                softWrap = false
            )
        }
    }

    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = RoyalGold.copy(alpha = 0.24f),
            border = BorderStroke(1.2.dp, RoyalGoldRich),
            modifier = modifier.testTag(testTag)
        ) {
            content()
        }
    } else {
        Surface(
            shape = CircleShape,
            color = RoyalGold.copy(alpha = 0.24f),
            border = BorderStroke(1.2.dp, RoyalGoldRich),
            modifier = modifier.testTag(testTag)
        ) {
            content()
        }
    }
}

/**
 * Exclusive Royal VIP Crown badge displayed on Profile, Home, and Global Leaderboard.
 */
@Composable
fun VipCrownBadge(
    label: String = "VIP",
    modifier: Modifier = Modifier,
    testTag: String = "vip_crown_badge"
) {
    Surface(
        shape = CircleShape,
        border = BorderStroke(1.dp, Color(0xFFFFE58F)),
        shadowElevation = 2.dp,
        modifier = modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .background(Brush.horizontalGradient(listOf(RoyalGold, RoyalGoldRich)))
                .padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.WorkspacePremium,
                contentDescription = "Royal VIP Crown",
                tint = RoyalInk,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                color = RoyalInk,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Confirmation dialog for permanently unlocking a Tier 2 Board Theme or Piece Style with Royal Coins.
 */
@Composable
fun CoinThemeUnlockDialog(
    itemName: String,
    itemCategory: String,
    coinPrice: Int,
    currentCoins: Int,
    onConfirmUnlock: () -> Unit,
    onDismiss: () -> Unit
) {
    val canAfford = currentCoins >= coinPrice
    val shortfall = (coinPrice - currentCoins).coerceAtLeast(0)

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            RoyalCoinIcon(modifier = Modifier.size(34.dp))
        },
        title = {
            Text(
                text = if (canAfford) "Unlock $itemName?" else "Need $shortfall More Royal Coins",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (canAfford) {
                        "Spend $coinPrice Royal Coins to permanently unlock this $itemCategory and equip it immediately."
                    } else {
                        "$itemName requires $coinPrice Royal Coins. You currently have $currentCoins Coins.\n\nSolve Daily Puzzles (+25 Coins, or +50 with VIP) and complete Learn Chess lessons (+50 Coins) to earn Royal Coins for free!"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                RoyalCoinsBadge(coins = currentCoins)
            }
        },
        confirmButton = {
            if (canAfford) {
                Button(
                    onClick = onConfirmUnlock,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RoyalGold,
                        contentColor = RoyalInk
                    ),
                    modifier = Modifier.testTag("confirm_coin_unlock_button")
                ) {
                    Text(
                        text = "Unlock ($coinPrice Coins)",
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("coin_shortfall_ok_button")
                ) {
                    Text("Got It")
                }
            }
        },
        dismissButton = {
            if (canAfford) {
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}

/**
 * Material 3 ModalBottomSheet for upgrading to the "Royal VIP Pass" via PKR plans,
 * EasyPaisa / NBP Bank Transfer with one-tap Copy buttons, WhatsApp payment proof,
 * and instant Cloud Firestore VIP status refresh.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoyalVipPassSheet(
    isVipActive: Boolean,
    activeVipProductId: String,
    displayName: String,
    email: String,
    userUid: String,
    isRefreshingVip: Boolean,
    vipRefreshMessage: String?,
    billingState: BillingUiState,
    onRefreshVipStatus: () -> Unit,
    onToggleDebugVipPreview: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val extended = RoyalChessThemeTokens.extendedColors
    var selectedProductId by rememberSaveable(activeVipProductId) {
        mutableStateOf(
            activeVipProductId.ifBlank { BillingUiState.PRODUCT_ROYAL_VIP_YEARLY }
        )
    }
    var localActionFeedback by remember { mutableStateOf<String?>(null) }

    fun copyDetail(label: String, value: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        localActionFeedback = "Copied $label: $value"
        Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
    }

    fun openWhatsAppProof() {
        val url = RoyalVipPaymentConfig.buildWhatsAppProofUrl(
            displayName = displayName,
            email = email,
            userUid = userUid,
            selectedProductId = selectedProductId
        )
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val message = RoyalVipPaymentConfig.buildWhatsAppProofMessage(
                displayName = displayName,
                email = email,
                userUid = userUid,
                selectedProductId = selectedProductId
            )
            clipboard?.setPrimaryClip(ClipData.newPlainText("VIP Payment Proof", message))
            localActionFeedback = "Could not open WhatsApp automatically. Details copied — please message ${RoyalVipPaymentConfig.WHATSAPP_DISPLAY_NUMBER} on WhatsApp."
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("royal_vip_pass_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Luxury Royal VIP Header Banner
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                border = BorderStroke(1.5.dp, RoyalGold),
                shadowElevation = 6.dp
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(RoyalBlueMidnight, RoyalBlueDeep, RoyalBlue)
                            )
                        )
                        .padding(18.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .minimumInteractiveComponentSize()
                            .testTag("vip_sheet_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close Royal VIP Pass",
                            tint = PureWhite
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(listOf(Color(0xFFFFF1A8), RoyalGold, RoyalGoldRich))),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WorkspacePremium,
                                contentDescription = null,
                                tint = RoyalInk,
                                modifier = Modifier.size(30.dp)
                            )
                        }

                        if (isVipActive) {
                            VipCrownBadge(label = "ROYAL VIP ACTIVE")
                        } else {
                            StatusPill(text = "ULTRA-LUXURY MEMBERSHIP", tone = PillTone.GOLD)
                        }

                        Text(
                            text = "Royal VIP Pass",
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = PureWhite
                        )
                        Text(
                            text = "Elevate every match with 24K luxury sets, zero ads, VIP leaderboard prestige, and double puzzle rewards.",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.86f),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // 4 Core VIP Perks
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, extended.cardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VipPerkRow(
                        icon = Icons.Rounded.Palette,
                        title = "All Ultra-Luxury VIP Boards & Pieces",
                        subtitle = "Imperial 24K Gold & Marble, Emerald & Diamond Palace, Royal Crown 24K Gold & Crystal Sapphire"
                    )
                    VipPerkRow(
                        icon = Icons.Rounded.Block,
                        title = "100% Ad-Free Gameplay",
                        subtitle = "Instantly removes all banner ads and post-match interstitials everywhere"
                    )
                    VipPerkRow(
                        icon = Icons.Rounded.WorkspacePremium,
                        title = "Exclusive VIP Crown Badge",
                        subtitle = "Stand out with a golden VIP Crown on your Profile & Global Leaderboard"
                    )
                    VipPerkRow(
                        icon = Icons.Rounded.AutoAwesome,
                        title = "2x Royal Coins on Daily Puzzles",
                        subtitle = "Earn +50 Royal Coins (instead of +25) on every newly solved Daily Puzzle"
                    )
                }
            }

            // Monthly / Yearly PKR VIP Plan Selection
            Text(
                text = "Select Your VIP Plan (PKR)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                billingState.plans.forEach { plan ->
                    VipPlanCard(
                        plan = plan,
                        selected = selectedProductId == plan.productId,
                        isActivePlan = isVipActive && activeVipProductId == plan.productId,
                        onSelect = { selectedProductId = plan.productId }
                    )
                }
            }

            // Manual EasyPaisa & NBP Bank Transfer Section
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.4.dp, RoyalGold.copy(alpha = 0.75f)),
                shadowElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("vip_manual_payment_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "Pay via EasyPaisa or Bank Transfer",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Selected: ${RoyalVipPaymentConfig.formatSelectedPlanLabel(selectedProductId)}. Transfer the plan amount to either account below, then tap Send Payment Screenshot on WhatsApp.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // EasyPaisa Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RoyalSuccessContainer.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, RoyalSuccess.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = RoyalSuccess,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "EasyPaisa",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = RoyalSuccess
                                )
                            }
                            PaymentCopyDetailRow(
                                label = "Account Title",
                                value = RoyalVipPaymentConfig.EASYPAISA_ACCOUNT_TITLE,
                                testTag = "vip_copy_easypaisa_title",
                                onCopy = { copyDetail("EasyPaisa Account Title", RoyalVipPaymentConfig.EASYPAISA_ACCOUNT_TITLE) }
                            )
                            PaymentCopyDetailRow(
                                label = "Mobile Number",
                                value = RoyalVipPaymentConfig.EASYPAISA_MOBILE_NUMBER,
                                testTag = "vip_copy_easypaisa_number",
                                onCopy = { copyDetail("EasyPaisa Mobile Number", RoyalVipPaymentConfig.EASYPAISA_MOBILE_NUMBER) }
                            )
                        }
                    }

                    // NBP Bank Transfer Card
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                        border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.25f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccountBalance,
                                    contentDescription = null,
                                    tint = RoyalBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Bank Transfer",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = RoyalBlue
                                )
                            }
                            PaymentCopyDetailRow(
                                label = "Bank Name",
                                value = RoyalVipPaymentConfig.BANK_NAME,
                                testTag = "vip_copy_bank_name",
                                onCopy = { copyDetail("Bank Name", RoyalVipPaymentConfig.BANK_NAME) }
                            )
                            PaymentCopyDetailRow(
                                label = "Account Title",
                                value = RoyalVipPaymentConfig.BANK_ACCOUNT_TITLE,
                                testTag = "vip_copy_bank_title",
                                onCopy = { copyDetail("Bank Account Title", RoyalVipPaymentConfig.BANK_ACCOUNT_TITLE) }
                            )
                            PaymentCopyDetailRow(
                                label = "IBAN",
                                value = RoyalVipPaymentConfig.BANK_IBAN,
                                testTag = "vip_copy_bank_iban",
                                onCopy = { copyDetail("Bank IBAN", RoyalVipPaymentConfig.BANK_IBAN) }
                            )
                        }
                    }

                    // WhatsApp Verification Number Row
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, extended.cardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PaymentCopyDetailRow(
                                label = "WhatsApp Payment Verification",
                                value = RoyalVipPaymentConfig.WHATSAPP_DISPLAY_NUMBER,
                                testTag = "vip_copy_whatsapp_number",
                                onCopy = { copyDetail("WhatsApp Verification Number", RoyalVipPaymentConfig.WHATSAPP_DISPLAY_NUMBER) }
                            )
                        }
                    }
                }
            }

            val bannerText = vipRefreshMessage ?: localActionFeedback ?: billingState.statusMessage
            if (!bannerText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isVipActive) RoyalSuccessContainer else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = bannerText,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (isVipActive) RoyalSuccess else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }

            // Prominent WhatsApp Payment Proof Button
            Button(
                onClick = ::openWhatsAppProof,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("vip_send_whatsapp_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = RoyalGold,
                    contentColor = RoyalInk
                )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Send Payment Screenshot on WhatsApp",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold)
                )
            }

            // Refresh VIP Status Button (Re-fetches Cloud Firestore profile immediately)
            OutlinedButton(
                onClick = onRefreshVipStatus,
                enabled = !isRefreshingVip,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("vip_refresh_status_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (isRefreshingVip) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Refreshing VIP Status...",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Refresh VIP Status",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }

            // Safe Debug-only Preview Switch so local testers can preview VIP perks in debug builds
            if (billingState.canUseDebugPreview) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, extended.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text(
                                text = "Debug VIP Preview Toggle",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Debug-only switch to preview VIP themes, VIP badge, ad-free mode & 2x coins locally.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isVipActive,
                            onCheckedChange = onToggleDebugVipPreview,
                            modifier = Modifier.testTag("vip_debug_preview_switch"),
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = RoyalInk,
                                checkedTrackColor = RoyalGold
                            )
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Activation Info: Your WhatsApp message to ${RoyalVipPaymentConfig.WHATSAPP_DISPLAY_NUMBER} automatically includes your Display Name, Email, Account UID (${userUid.ifBlank { "Guest" }}), and selected VIP plan. Once your payment is verified, your Royal VIP Pass activates via Cloud Firestore — tap Refresh VIP Status to unlock perks immediately.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PaymentCopyDetailRow(
    label: String,
    value: String,
    testTag: String,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        OutlinedButton(
            onClick = onCopy,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .testTag(testTag)
        ) {
            Icon(
                imageVector = Icons.Rounded.ContentCopy,
                contentDescription = "Copy $label",
                modifier = Modifier.size(14.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Copy",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
            )
        }
    }
}

@Composable
private fun VipPerkRow(
    icon: ImageVector,
    title: String,
    subtitle: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(RoyalGold.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = RoyalGoldDeep,
                modifier = Modifier.size(19.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun VipPlanCard(
    plan: VipPlanOption,
    selected: Boolean,
    isActivePlan: Boolean,
    onSelect: () -> Unit
) {
    val extended = RoyalChessThemeTokens.extendedColors
    Surface(
        onClick = onSelect,
        shape = MaterialTheme.shapes.large,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) RoyalGold else extended.cardBorder
        ),
        shadowElevation = if (selected) 3.dp else 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vip_plan_${plan.productId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = plan.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isActivePlan) {
                        StatusPill(text = "ACTIVE", tone = PillTone.ROYAL)
                    } else if (!plan.badgeText.isNullOrBlank()) {
                        StatusPill(text = plan.badgeText, tone = PillTone.GOLD)
                    }
                }
                Text(
                    text = plan.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = plan.formattedPrice,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = RoyalBlue
                    )
                    Text(
                        text = plan.periodLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected plan",
                        tint = RoyalBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
