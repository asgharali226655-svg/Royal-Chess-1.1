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
                subtitle = "Best Value • Save 40%",
                formattedPrice = "$29.99",
                periodLabel = "/ year",
                badgeText = "MOST POPULAR",
                isStoreBacked = false
            ),
            VipPlanOption(
                productId = PRODUCT_ROYAL_VIP_MONTHLY,
                title = "Royal VIP Monthly",
                subtitle = "Flexible monthly subscription",
                formattedPrice = "$3.99",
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
            else -> {
                Log.w(TAG, "Purchase flow failed: code=${billingResult.responseCode} msg=${billingResult.debugMessage}")
                _state.update {
                    it.copy(
                        isPurchaseInProgress = false,
                        statusMessage = "Google Play Billing returned: ${billingResult.debugMessage.ifBlank { "Unavailable right now" }}"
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
        if (billingClient.isReady) {
            scope.launch {
                queryCatalog()
                queryActiveSubscriptions(userTriggeredRestore = false)
            }
            return
        }

        _state.update { it.copy(isQueryingStore = true) }
        try {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        _state.update { it.copy(isBillingConnected = true, isQueryingStore = false) }
                        scope.launch {
                            queryCatalog()
                            queryActiveSubscriptions(userTriggeredRestore = false)
                        }
                    } else {
                        Log.w(TAG, "Billing setup unavailable: ${billingResult.debugMessage}")
                        _state.update {
                            it.copy(
                                isBillingConnected = false,
                                isQueryingStore = false
                            )
                        }
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _state.update { it.copy(isBillingConnected = false, isQueryingStore = false) }
                }
            })
        } catch (t: Throwable) {
            Log.w(TAG, "BillingClient startConnection failed: ${t.message}")
            _state.update { it.copy(isBillingConnected = false, isQueryingStore = false) }
        }
    }

    fun launchSubscriptionPurchase(activity: Activity?, productId: String) {
        if (activity == null || activity.isFinishing || activity.isDestroyed) {
            _state.update { it.copy(statusMessage = "Unable to open Google Play Billing right now.") }
            return
        }

        val details = cachedProductDetails[productId]
        val offerToken = details?.subscriptionOfferDetails?.firstOrNull()?.offerToken

        if (!billingClient.isReady || details == null || offerToken.isNullOrBlank()) {
            _state.update {
                it.copy(
                    statusMessage = "Google Play product '$productId' is not configured on this track yet. Configure '$productId' in Play Console (or use the Test VIP Preview switch below in debug builds)."
                )
            }
            if (!billingClient.isReady) {
                connectAndSync()
            }
            return
        }

        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .setOfferToken(offerToken)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .build()

        _state.update { it.copy(isPurchaseInProgress = true, statusMessage = null) }
        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _state.update {
                it.copy(
                    isPurchaseInProgress = false,
                    statusMessage = "Could not launch Google Play checkout (${result.debugMessage})."
                )
            }
        }
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            _state.update {
                it.copy(statusMessage = "Connecting to Google Play to check active subscriptions...")
            }
            connectAndSync()
            return
        }
        scope.launch {
            queryActiveSubscriptions(userTriggeredRestore = true)
        }
    }

    fun clearStatusMessage() {
        _state.update { it.copy(statusMessage = null) }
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
        if (result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) return

        val detailsList = result.productDetailsList.orEmpty()
        if (detailsList.isEmpty()) return

        cachedProductDetails = detailsList.associateBy { it.productId }

        val updatedPlans = SUBSCRIPTION_PRODUCT_IDS.mapNotNull { id ->
            val fallback = BillingUiState.defaultFallbackPlans().firstOrNull { it.productId == id }
            val storeDetails = cachedProductDetails[id]
            val pricingPhase = storeDetails?.subscriptionOfferDetails
                ?.firstOrNull()
                ?.pricingPhases
                ?.pricingPhaseList
                ?.firstOrNull()

            if (storeDetails != null && pricingPhase != null && fallback != null) {
                fallback.copy(
                    formattedPrice = pricingPhase.formattedPrice,
                    isStoreBacked = true
                )
            } else {
                fallback
            }
        }

        if (updatedPlans.isNotEmpty()) {
            _state.update { it.copy(plans = updatedPlans) }
        }
    }

    private suspend fun queryActiveSubscriptions(userTriggeredRestore: Boolean) {
        if (!billingClient.isReady) return
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()

        val result = runCatching { billingClient.queryPurchasesAsync(params) }.getOrNull()
        if (result == null || result.billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
            if (userTriggeredRestore) {
                _state.update { it.copy(statusMessage = "Unable to query Google Play purchases right now.") }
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
        } else {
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
    }

    fun release() {
        runCatching {
            if (billingClient.isReady) {
                billingClient.endConnection()
            }
        }
    }
}
