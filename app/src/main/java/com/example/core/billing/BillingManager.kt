package com.example.core.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.runtime.Immutable
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.example.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object RoyalVipPaymentConfig {
    const val EASYPAISA_ACCOUNT_TITLE = "Asghar Ali"
    const val EASYPAISA_MOBILE_NUMBER = "03430974092"

    const val BANK_NAME = "National Bank of Pakistan (NBP)"
    const val BANK_ACCOUNT_TITLE = "Asghar Ali"
    const val BANK_IBAN = "PK59NBPA1327004517611244"

    const val WHATSAPP_NUMBER_INTL = "923434213950"
    const val WHATSAPP_DISPLAY_NUMBER = "+92 343 4213950"

    const val PLAN_MONTHLY_LABEL = "Royal VIP Monthly - PKR 499"
    const val PLAN_YEARLY_LABEL = "Royal VIP Yearly - PKR 2,999"

    fun formatSelectedPlanLabel(productId: String): String {
        return when (productId) {
            BillingUiState.PRODUCT_ROYAL_VIP_MONTHLY -> PLAN_MONTHLY_LABEL
            else -> PLAN_YEARLY_LABEL
        }
    }

    fun buildWhatsAppProofMessage(
        displayName: String,
        email: String,
        userUid: String,
        selectedProductId: String
    ): String {
        val cleanName = displayName.trim().ifBlank { "Royal Player" }
        val cleanEmail = email.trim().ifBlank { "Not signed in (Guest)" }
        val cleanUid = userUid.trim().ifBlank { "Unavailable" }
        val planLabel = formatSelectedPlanLabel(selectedProductId)

        return buildString {
            appendLine("Assalam-o-Alaikum,")
            appendLine("I am sharing my Royal Chess VIP payment screenshot for verification:")
            appendLine()
            appendLine("Display Name: $cleanName")
            appendLine("Email: $cleanEmail")
            appendLine("Account UID: $cleanUid")
            appendLine("Selected VIP Plan: $planLabel")
            appendLine()
            append("Please activate Royal VIP Pass on my account. Thank you!")
        }
    }

    fun buildWhatsAppProofUrl(
        displayName: String,
        email: String,
        userUid: String,
        selectedProductId: String
    ): String {
        val message = buildWhatsAppProofMessage(
            displayName = displayName,
            email = email,
            userUid = userUid,
            selectedProductId = selectedProductId
        )
        val encoded = URLEncoder.encode(message, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        return "https://wa.me/$WHATSAPP_NUMBER_INTL?text=$encoded"
    }
}

@Immutable
data class VipPlanOption(
    val productId: String,
    val title: String,
    val subtitle: String,
    val formattedPrice: String,
    val periodLabel: String,
    val badgeText: String?,
    val isStoreBacked: Boolean
)

@Immutable
data class BillingUiState(
    val isBillingConnected: Boolean = false,
    val isQueryingStore: Boolean = false,
    val isPurchaseInProgress: Boolean = false,
    val isVipEntitledFromStore: Boolean = false,
    val activeProductId: String = "",
    val plans: List<VipPlanOption> = defaultFallbackPlans(),
    val statusMessage: String? = null,
    val canUseDebugPreview: Boolean = BuildConfig.DEBUG
) {
    companion object {
        const val PRODUCT_ROYAL_VIP_MONTHLY = "royal_vip_monthly"
        const val PRODUCT_ROYAL_VIP_YEARLY = "royal_vip_yearly"

        fun defaultFallbackPlans(): List<VipPlanOption> = listOf(
            VipPlanOption(
                productId = PRODUCT_ROYAL_VIP_YEARLY,
                title = "Royal VIP Yearly",
                subtitle = "Best Value • Save 50% (PKR 250/mo)",
                formattedPrice = "PKR 2,999",
                periodLabel = "/ year",
                badgeText = "BEST VALUE",
                isStoreBacked = false
            ),
            VipPlanOption(
                productId = PRODUCT_ROYAL_VIP_MONTHLY,
                title = "Royal VIP Monthly",
                subtitle = "Flexible monthly pass",
                formattedPrice = "PKR 499",
                periodLabel = "/ month",
                badgeText = null,
                isStoreBacked = false
            )
        )
    }
}

/**
 * Official Google Play Billing Library (billing-ktx) manager for the "Royal VIP Pass"
 * subscription (`royal_vip_monthly` and `royal_vip_yearly`), including purchase acknowledgement,
 * active subscription verification, Restore Purchases, and safe debug preview fallback when
 * Play Console subscription SKUs are not yet published.
 */
class BillingManager(
    context: Context,
    private val onVipEntitlementChanged: (isActive: Boolean, productId: String) -> Unit
) {
    companion object {
        private const val TAG = "RoyalChessBilling"
        private const val BILLING_SYNC_TIMEOUT_MS = 6_000L
        private val SUBSCRIPTION_PRODUCT_IDS = listOf(
            BillingUiState.PRODUCT_ROYAL_VIP_YEARLY,
            BillingUiState.PRODUCT_ROYAL_VIP_MONTHLY
        )
    }

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(BillingUiState())
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    private var cachedProductDetails: Map<String, ProductDetails> = emptyMap()
    private var pendingConnection: kotlinx.coroutines.CompletableDeferred<Boolean>? = null

    private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                _state.update { it.copy(isPurchaseInProgress = false) }
                if (!purchases.isNullOrEmpty()) {
                    scope.launch { processPurchases(purchases, userTriggeredRestore = false) }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _state.update {
                    it.copy(
                        isPurchaseInProgress = false,
                        statusMessage = "Purchase canceled."
                    )
                }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                _state.update { it.copy(isPurchaseInProgress = false) }
                restorePurchases()
            }
            BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> {
                _state.update {
                    it.copy(
                        isPurchaseInProgress = false,
                        statusMessage = "This Royal VIP plan is currently pending Google Play Store activation. Please try again later."
                    )
                }
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingClient.BillingResponseCode.NETWORK_ERROR -> {
                _state.update {
                    it.copy(
                        isPurchaseInProgress = false,
                        statusMessage = "Google Play Billing is unavailable right now. Check your internet connection and Google Play sign-in, then try again."
                    )
                }
            }
            else -> {
                Log.w(TAG, "Purchase flow failed: code=${billingResult.responseCode} msg=${billingResult.debugMessage}")
                _state.update {
                    it.copy(
                        isPurchaseInProgress = false,
                        statusMessage = friendlyBillingError(billingResult)
                    )
                }
            }
        }
    }

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(purchasesUpdatedListener)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    fun connectAndSync() {
        scope.launch {
            _state.update { it.copy(isQueryingStore = true) }
            try {
                val connected = ensureConnectedSuspending()
                if (connected) {
                    queryCatalog()
                    queryActiveSubscriptions(userTriggeredRestore = false)
                }
            } finally {
                _state.update { it.copy(isQueryingStore = false) }
            }
        }
    }

    fun launchSubscriptionPurchase(activity: Activity?, productId: String) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            _state.update { it.copy(statusMessage = "Unable to open Google Play Billing right now.") }
            return
        }
        if (productId !in SUBSCRIPTION_PRODUCT_IDS) {
            _state.update { it.copy(statusMessage = "Selected Royal VIP plan is invalid.") }
            return
        }
        if (_state.value.isPurchaseInProgress) return

        scope.launch {
            _state.update {
                it.copy(
                    isPurchaseInProgress = true,
                    statusMessage = null
                )
            }

            try {
                var details = cachedProductDetails[productId]
                var offerToken = selectOfferToken(details)

                if (!billingClient.isReady || details == null || offerToken.isNullOrBlank()) {
                    _state.update { it.copy(isQueryingStore = true) }
                    try {
                        val connected = kotlinx.coroutines.withTimeoutOrNull(BILLING_SYNC_TIMEOUT_MS) {
                            val ready = ensureConnectedSuspending()
                            if (ready) {
                                queryCatalog()
                            }
                            ready
                        } ?: false

                        if (!connected) {
                            _state.update {
                                it.copy(
                                    isPurchaseInProgress = false,
                                    statusMessage = unavailableProductMessage(productId, networkLikely = true)
                                )
                            }
                            return@launch
                        }

                        details = cachedProductDetails[productId]
                        offerToken = selectOfferToken(details)
                    } finally {
                        _state.update { it.copy(isQueryingStore = false) }
                    }
                }

                if (details == null || offerToken.isNullOrBlank()) {
                    _state.update {
                        it.copy(
                            isPurchaseInProgress = false,
                            statusMessage = unavailableProductMessage(productId, networkLikely = false)
                        )
                    }
                    return@launch
                }

                if (activity.isFinishing || activity.isDestroyed) {
                    _state.update {
                        it.copy(
                            isPurchaseInProgress = false,
                            statusMessage = "Unable to open Google Play Billing right now."
                        )
                    }
                    return@launch
                }

                val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
                    .setProductDetails(details)
                    .setOfferToken(offerToken)
                    .build()

                val flowParams = BillingFlowParams.newBuilder()
                    .setProductDetailsParamsList(listOf(productParams))
                    .build()

                val launchResult = runCatching {
                    billingClient.launchBillingFlow(activity, flowParams)
                }.getOrElse { err ->
                    Log.w(TAG, "launchBillingFlow threw: ${err.message}")
                    _state.update {
                        it.copy(
                            isPurchaseInProgress = false,
                            statusMessage = "Could not launch Google Play checkout right now. Please try again."
                        )
                    }
                    return@launch
                }

                if (launchResult.responseCode != BillingClient.BillingResponseCode.OK) {
                    _state.update {
                        it.copy(
                            isPurchaseInProgress = false,
                            statusMessage = friendlyBillingError(launchResult)
                        )
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Unexpected VIP purchase failure: ${t.message}")
                _state.update {
                    it.copy(
                        isPurchaseInProgress = false,
                        isQueryingStore = false,
                        statusMessage = "Unable to start Google Play subscription right now. Please try again."
                    )
                }
            }
        }
    }

    fun restorePurchases() {
        if (_state.value.isQueryingStore) return
        scope.launch {
            _state.update {
                it.copy(
                    isQueryingStore = true,
                    statusMessage = "Checking Google Play for active Royal VIP subscriptions..."
                )
            }
            try {
                val connected = kotlinx.coroutines.withTimeoutOrNull(BILLING_SYNC_TIMEOUT_MS) {
                    val ready = ensureConnectedSuspending()
                    if (ready) {
                        queryCatalog()
                        queryActiveSubscriptions(userTriggeredRestore = true)
                    }
                    ready
                } ?: false

                if (!connected) {
                    _state.update {
                        it.copy(
                            statusMessage = "Unable to connect to Google Play right now. Please check your internet and Google Play Store sign-in."
                        )
                    }
                }
            } finally {
                _state.update { it.copy(isQueryingStore = false) }
            }
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
    }

    private suspend fun ensureConnectedSuspending(): Boolean {
        if (billingClient.isReady) {
            _state.update { it.copy(isBillingConnected = true) }
            return true
        }

        pendingConnection?.let { existing ->
            return runCatching { existing.await() }.getOrDefault(false)
        }

        val deferred = kotlinx.coroutines.CompletableDeferred<Boolean>()
        pendingConnection = deferred

        val started = runCatching {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    val ok = billingResult.responseCode == BillingClient.BillingResponseCode.OK
                    if (!ok) {
                        Log.w(TAG, "Billing setup unavailable: ${billingResult.debugMessage}")
                    }
                    _state.update { it.copy(isBillingConnected = ok) }
                    pendingConnection = null
                    if (!deferred.isCompleted) deferred.complete(ok)
                }

                override fun onBillingServiceDisconnected() {
                    _state.update { it.copy(isBillingConnected = false) }
                    pendingConnection = null
                    if (!deferred.isCompleted) deferred.complete(false)
                }
            })
        }

        if (started.isFailure) {
            Log.w(TAG, "BillingClient startConnection failed: ${started.exceptionOrNull()?.message}")
            pendingConnection = null
            _state.update { it.copy(isBillingConnected = false) }
            if (!deferred.isCompleted) deferred.complete(false)
            return false
        }

        return kotlinx.coroutines.withTimeoutOrNull(BILLING_SYNC_TIMEOUT_MS) {
            deferred.await()
        } ?: run {
            pendingConnection = null
            _state.update { it.copy(isBillingConnected = false) }
            false
        }
    }

    private suspend fun queryCatalog() {
        if (!billingClient.isReady) return
        val productList = SUBSCRIPTION_PRODUCT_IDS.map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        val result = runCatching { billingClient.queryProductDetails(params) }.getOrNull() ?: return
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.w(TAG, "queryProductDetails code=${result.billingResult.responseCode} msg=${result.billingResult.debugMessage}")
            return
        }

        val detailsList = result.productDetailsList.orEmpty()
        if (detailsList.isEmpty()) return

        cachedProductDetails = detailsList.associateBy { it.productId }

        // Preserve PKR VIP plan pricing (PKR 499 / month and PKR 2,999 / year) for EasyPaisa / Bank Transfer.
        _state.update { it.copy(plans = BillingUiState.defaultFallbackPlans()) }
    }

    private suspend fun queryActiveSubscriptions(userTriggeredRestore: Boolean) {
        if (!billingClient.isReady) return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        val result = runCatching { billingClient.queryPurchasesAsync(params) }.getOrNull()
        if (result == null || result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            if (userTriggeredRestore) {
                _state.update { it.copy(statusMessage = "Unable to query Google Play purchases right now. Please try again.") }
            }
            return
        }

        processPurchases(result.purchasesList, userTriggeredRestore = userTriggeredRestore)
    }

    private suspend fun processPurchases(
        purchases: List<Purchase>,
        userTriggeredRestore: Boolean
    ) {
        val activeVipPurchase = purchases.firstOrNull { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PURCHASED &&
                purchase.products.any { it in SUBSCRIPTION_PRODUCT_IDS }
        }

        if (activeVipPurchase != null) {
            if (!activeVipPurchase.isAcknowledged) {
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(activeVipPurchase.purchaseToken)
                    .build()
                runCatching { billingClient.acknowledgePurchase(ackParams) }
                    .onFailure { Log.w(TAG, "acknowledgePurchase failed: ${it.message}") }
            }
            val productId = activeVipPurchase.products.firstOrNull { it in SUBSCRIPTION_PRODUCT_IDS }
                ?: BillingUiState.PRODUCT_ROYAL_VIP_MONTHLY
            _state.update {
                it.copy(
                    isVipEntitledFromStore = true,
                    activeProductId = productId,
                    statusMessage = if (userTriggeredRestore) {
                        "Royal VIP Pass restored! All VIP perks are active."
                    } else {
                        "Royal VIP Pass is active! Enjoy ad-free play & ultra-luxury themes."
                    }
                )
            }
            onVipEntitlementChanged(true, productId)
            return
        }

        val pendingVipPurchase = purchases.firstOrNull { purchase ->
            purchase.purchaseState == Purchase.PurchaseState.PENDING &&
                purchase.products.any { it in SUBSCRIPTION_PRODUCT_IDS }
        }

        if (pendingVipPurchase != null) {
            val productId = pendingVipPurchase.products.firstOrNull { it in SUBSCRIPTION_PRODUCT_IDS }
                ?: BillingUiState.PRODUCT_ROYAL_VIP_MONTHLY
            _state.update {
                it.copy(
                    isVipEntitledFromStore = false,
                    activeProductId = productId,
                    statusMessage = "Your Royal VIP purchase is pending confirmation in Google Play. Perks will unlock automatically once payment completes."
                )
            }
            return
        }

        _state.update {
            it.copy(
                isVipEntitledFromStore = false,
                activeProductId = "",
                statusMessage = if (userTriggeredRestore) {
                    "No active Royal VIP subscription found on this Google Play account."
                } else {
                    it.statusMessage
                }
            )
        }
        if (userTriggeredRestore) {
            onVipEntitlementChanged(false, "")
        }
    }

    private fun selectOfferToken(details: ProductDetails?): String? {
        return details?.subscriptionOfferDetails
            ?.firstOrNull { !it.offerToken.isNullOrBlank() }
            ?.offerToken
    }

    private fun unavailableProductMessage(productId: String, networkLikely: Boolean): String {
        return "Pay via EasyPaisa or NBP Bank Transfer below (${RoyalVipPaymentConfig.formatSelectedPlanLabel(productId)}), then send your payment screenshot on WhatsApp for fast activation."
    }

    private fun friendlyBillingError(result: BillingResult): String {
        return when (result.responseCode) {
            BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            BillingClient.BillingResponseCode.NETWORK_ERROR,
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE -> {
                "Google Play Billing is unavailable right now. Please check your internet connection and Google Play account."
            }
            BillingClient.BillingResponseCode.ITEM_UNAVAILABLE -> {
                "This subscription plan is currently unavailable or pending Play Console activation."
            }
            else -> {
                val detail = result.debugMessage.takeIf { it.isNotBlank() }
                if (detail != null) {
                    "Google Play Billing could not complete the request: $detail"
                } else {
                    "Google Play Billing could not complete the request. Please try again."
                }
            }
        }
    }

    fun release() {
        pendingConnection?.let { deferred ->
            if (!deferred.isCompleted) deferred.complete(false)
        }
        pendingConnection = null
        runCatching {
            if (billingClient.isReady) {
                billingClient.endConnection()
            }
        }
    }
}
