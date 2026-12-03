package com.example.monetization

import android.app.Activity
import android.content.Context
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
import com.example.analytics.GameTelemetryManager
import com.example.data.ShopProducts
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class BillingConnectionState {
    CONNECTING,
    CONNECTED,
    UNAVAILABLE
}

data class BillingUiState(
    val connectionState: BillingConnectionState = BillingConnectionState.CONNECTING,
    val formattedPrices: Map<String, String> = emptyMap(),
    val statusMessage: String? = null
)

/**
 * Production Google Play Billing Library 7.x manager for VIP Balls, VIP Worlds, and All-Access Bundle.
 * Handles real Play Store connection, localized ProductDetails queries, BillingFlow launches,
 * purchase acknowledgment, and entitlement restoration.
 */
class PlayBillingManager(
    context: Context,
    private val telemetry: GameTelemetryManager,
    private val onEntitlementsUnlocked: (productIds: Set<String>, bonusGems: Int) -> Unit
) : PurchasesUpdatedListener {

    private val _billingState = MutableStateFlow(BillingUiState())
    val billingState: StateFlow<BillingUiState> = _billingState.asStateFlow()

    private val productDetailsMap = HashMap<String, ProductDetails>()
    private var reconnectAttempts = 0

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryCatalogAndPurchases()
            return
        }
        _billingState.update { it.copy(connectionState = BillingConnectionState.CONNECTING) }
        try {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(billingResult: BillingResult) {
                    if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                        reconnectAttempts = 0
                        _billingState.update {
                            it.copy(
                                connectionState = BillingConnectionState.CONNECTED,
                                statusMessage = null
                            )
                        }
                        telemetry.logEvent("billing_connected")
                        queryCatalogAndPurchases()
                    } else {
                        _billingState.update {
                            it.copy(
                                connectionState = BillingConnectionState.UNAVAILABLE,
                                statusMessage = "متجر Google Play غير متاح (${billingResult.responseCode})"
                            )
                        }
                        telemetry.recordError(
                            tag = "PlayBilling",
                            message = "Setup failed: code=${billingResult.responseCode}, msg=${billingResult.debugMessage}"
                        )
                    }
                }

                override fun onBillingServiceDisconnected() {
                    _billingState.update { it.copy(connectionState = BillingConnectionState.UNAVAILABLE) }
                    if (reconnectAttempts < 3) {
                        reconnectAttempts++
                        startConnection()
                    }
                }
            })
        } catch (e: Exception) {
            _billingState.update { it.copy(connectionState = BillingConnectionState.UNAVAILABLE) }
            telemetry.recordError("PlayBilling", "Failed to start BillingClient", e)
        }
    }

    fun queryCatalogAndPurchases() {
        if (!billingClient.isReady) {
            startConnection()
            return
        }

        val productList = ShopProducts.allPlayBillingProductIds.map { sku ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(sku)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val priceMap = HashMap<String, String>()
                detailsList.forEach { detail ->
                    productDetailsMap[detail.productId] = detail
                    val price = detail.oneTimePurchaseOfferDetails?.formattedPrice
                    if (!price.isNullOrBlank()) {
                        priceMap[detail.productId] = price
                    }
                }
                _billingState.update { it.copy(formattedPrices = priceMap) }
                telemetry.logEvent("billing_catalog_loaded", mapOf("count" to detailsList.size))
            } else {
                telemetry.recordError(
                    "PlayBilling",
                    "QueryProductDetails failed: code=${result.responseCode}"
                )
            }
        }

        restorePurchases(userInitiated = false)
    }

    fun restorePurchases(userInitiated: Boolean = true) {
        if (!billingClient.isReady) {
            if (userInitiated) {
                _billingState.update {
                    it.copy(statusMessage = "تعذر الاتصال بـ Google Play لاستعادة المشتريات")
                }
            }
            return
        }

        val queryParams = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(queryParams) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                var restoredCount = 0
                purchases.forEach { purchase ->
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        handleVerifiedPurchase(purchase, isRestore = true)
                        restoredCount++
                    }
                }
                if (userInitiated) {
                    _billingState.update {
                        it.copy(
                            statusMessage = if (restoredCount > 0) {
                                "تمت استعادة $restoredCount من مشترياتك بنجاح!"
                            } else {
                                "لا توجد مشتريات VIP سابقة على هذا الحساب"
                            }
                        )
                    }
                }
                telemetry.logEvent("billing_restore", mapOf("restored" to restoredCount))
            } else if (userInitiated) {
                _billingState.update {
                    it.copy(statusMessage = "فشلت استعادة المشتريات (${result.responseCode})")
                }
            }
        }
    }

    fun launchPurchase(activity: Activity, productId: String) {
        telemetry.logEvent("billing_purchase_attempt", mapOf("product_id" to productId))

        if (!billingClient.isReady) {
            _billingState.update {
                it.copy(statusMessage = "متجر Google Play غير متصل على هذا الجهاز حالياً")
            }
            startConnection()
            return
        }

        val details = productDetailsMap[productId]
        if (details == null) {
            _billingState.update {
                it.copy(
                    statusMessage = "المنتج ($productId) غير منشور بعد في Google Play Console لهذا التطبيق"
                )
            }
            telemetry.recordError("PlayBilling", "Missing ProductDetails for $productId")
            return
        }

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            )
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _billingState.update {
                it.copy(statusMessage = "تعذر فتح نافذة الدفع (${result.responseCode})")
            }
            telemetry.recordError(
                "PlayBilling",
                "launchBillingFlow error: code=${result.responseCode}, msg=${result.debugMessage}"
            )
        }
    }

    fun clearStatusMessage() {
        _billingState.update { it.copy(statusMessage = null) }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { purchase ->
                    when (purchase.purchaseState) {
                        Purchase.PurchaseState.PURCHASED -> handleVerifiedPurchase(purchase, isRestore = false)
                        Purchase.PurchaseState.PENDING -> {
                            _billingState.update {
                                it.copy(statusMessage = "عملية الشراء قيد المعالجة في Google Play...")
                            }
                            telemetry.logEvent("billing_purchase_pending")
                        }
                        else -> Unit
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _billingState.update { it.copy(statusMessage = "تم إلغاء عملية الشراء") }
                telemetry.logEvent("billing_purchase_canceled")
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                restorePurchases(userInitiated = true)
            }
            else -> {
                _billingState.update {
                    it.copy(statusMessage = "حدث خطأ أثناء الشراء (${billingResult.responseCode})")
                }
                telemetry.recordError(
                    "PlayBilling",
                    "Purchase update failed: code=${billingResult.responseCode}, msg=${billingResult.debugMessage}"
                )
            }
        }
    }

    private fun handleVerifiedPurchase(purchase: Purchase, isRestore: Boolean) {
        val unlocked = HashSet<String>()
        var bonusGems = 0

        purchase.products.forEach { productId ->
            if (productId == ShopProducts.VIP_BUNDLE_ALL_ACCESS) {
                unlocked.addAll(ShopProducts.allVipEntitlementIds)
                if (!isRestore) bonusGems += 1000
            } else {
                unlocked.add(productId)
            }
        }

        if (!purchase.isAcknowledged) {
            val ackParams = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(ackParams) { ackResult ->
                if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    onEntitlementsUnlocked(unlocked, bonusGems)
                    _billingState.update {
                        it.copy(statusMessage = "تم فتح عنصر VIP بنجاح! استمتع باللعب ✨")
                    }
                    telemetry.logEvent(
                        "billing_purchase_success",
                        mapOf("items" to unlocked.joinToString(","))
                    )
                } else {
                    telemetry.recordError(
                        "PlayBilling",
                        "Acknowledge failed: code=${ackResult.responseCode}"
                    )
                }
            }
        } else {
            onEntitlementsUnlocked(unlocked, 0)
        }
    }

    fun release() {
        try {
            billingClient.endConnection()
        } catch (_: Exception) {
            // Ignore cleanup error
        }
    }
}
