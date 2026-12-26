package com.floating.clock

import android.app.Activity
import android.content.Context
import android.util.Log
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
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class BillingUiEvent {
    data object PurchaseSuccess : BillingUiEvent()
    data object RestoredSuccess : BillingUiEvent()
    data object NoPurchasesFound : BillingUiEvent()
    data object UserCancelled : BillingUiEvent()
    data object ProductUnavailable : BillingUiEvent()
    data object BillingUnavailable : BillingUiEvent()
    data class Error(val message: String) : BillingUiEvent()
}

/**
 * Singleton Google Play Billing manager for the one-time "remove_ads_lifetime" product.
 * Stores entitlement locally for instant ad-free startup and reconciles with Google Play
 * whenever BillingClient connects.
 */
class BillingManager private constructor(context: Context) : PurchasesUpdatedListener {

    companion object {
        private const val TAG = "BillingManager"
        private const val PREFS_NAME = "floating_clock_prefs"
        private const val KEY_IS_AD_FREE = "pref_is_ad_free"
        const val PRODUCT_REMOVE_ADS = "remove_ads_lifetime"

        @Volatile
        private var instance: BillingManager? = null

        fun getInstance(context: Context): BillingManager {
            return instance ?: synchronized(this) {
                instance ?: BillingManager(context.applicationContext).also { instance = it }
            }
        }
    }

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _isAdFree = MutableStateFlow(prefs.getBoolean(KEY_IS_AD_FREE, false))
    val isAdFree: StateFlow<Boolean> = _isAdFree.asStateFlow()

    private val _formattedPrice = MutableStateFlow<String?>(null)
    val formattedPrice: StateFlow<String?> = _formattedPrice.asStateFlow()

    private val _isConnecting = MutableStateFlow(false)
    val isConnecting: StateFlow<Boolean> = _isConnecting.asStateFlow()

    private val _isPurchasing = MutableStateFlow(false)
    val isPurchasing: StateFlow<Boolean> = _isPurchasing.asStateFlow()

    private val _isProductReady = MutableStateFlow(false)
    val isProductReady: StateFlow<Boolean> = _isProductReady.asStateFlow()

    private val _diagnosticStatus = MutableStateFlow<String?>("Init...")
    val diagnosticStatus: StateFlow<String?> = _diagnosticStatus.asStateFlow()

    private val _events = MutableSharedFlow<BillingUiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<BillingUiEvent> = _events.asSharedFlow()

    private var productDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .enableAutoServiceReconnection()
        .build()

    fun startConnection(onConnected: (() -> Unit)? = null) {
        if (billingClient.isReady) {
            queryProductDetails()
            queryExistingPurchases(userInitiated = false)
            onConnected?.invoke()
            return
        }
        if (_isConnecting.value) return
        _isConnecting.value = true
        _diagnosticStatus.value = "Connecting to Play Billing..."

        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                _isConnecting.value = false
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    Log.d(TAG, "BillingClient connected")
                    _diagnosticStatus.value = "Connected, querying $PRODUCT_REMOVE_ADS..."
                    queryProductDetails()
                    queryExistingPurchases(userInitiated = false)
                    onConnected?.invoke()
                } else {
                    Log.w(TAG, "Billing setup failed: ${billingResult.responseCode} ${billingResult.debugMessage}")
                    _isProductReady.value = false
                    _diagnosticStatus.value = "Setup failed: code=${billingResult.responseCode} (${billingResult.debugMessage})"
                }
            }

            override fun onBillingServiceDisconnected() {
                _isConnecting.value = false
                _diagnosticStatus.value = "Billing service disconnected"
                Log.w(TAG, "BillingClient disconnected")
            }
        })
    }

    fun queryProductDetails() {
        if (!billingClient.isReady) {
            _diagnosticStatus.value = "BillingClient not ready"
            return
        }
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_REMOVE_ADS)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(productList)
            .build()

        billingClient.queryProductDetailsAsync(params) { result, productDetailsResult ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val detailsList = productDetailsResult.productDetailsList
                val match = detailsList.firstOrNull { it.productId == PRODUCT_REMOVE_ADS }
                val offer = match?.let { resolveOneTimeOffer(it) }
                productDetails = match
                _formattedPrice.value = offer?.formattedPrice
                _isProductReady.value = match != null && offer != null
                _diagnosticStatus.value = when {
                    match == null -> "Query OK: 0 products returned for '$PRODUCT_REMOVE_ADS' (list=${detailsList.size})"
                    offer == null -> "Query OK: product found, but no oneTimeOffer / list=${match.oneTimePurchaseOfferDetailsList?.size ?: 0}"
                    else -> null
                }
                Log.d(
                    TAG,
                    "Product details loaded: match=${match != null}, offer=${offer != null}, price=${_formattedPrice.value}, hasToken=${!offer?.offerToken.isNullOrBlank()}"
                )
            } else {
                _isProductReady.value = false
                _diagnosticStatus.value = "Query failed: code=${result.responseCode} (${result.debugMessage})"
                Log.w(TAG, "queryProductDetails failed: ${result.responseCode} ${result.debugMessage}")
            }
        }
    }

    private fun resolveOneTimeOffer(details: ProductDetails): ProductDetails.OneTimePurchaseOfferDetails? {
        return details.oneTimePurchaseOfferDetails
            ?: details.oneTimePurchaseOfferDetailsList?.firstOrNull()
    }

    fun launchRemoveAdsPurchase(activity: Activity) {
        if (_isAdFree.value) {
            _events.tryEmit(BillingUiEvent.RestoredSuccess)
            return
        }
        if (!billingClient.isReady) {
            _events.tryEmit(BillingUiEvent.BillingUnavailable)
            startConnection()
            return
        }
        val details = productDetails
        if (details == null) {
            _events.tryEmit(BillingUiEvent.ProductUnavailable)
            queryProductDetails()
            return
        }
        val offerDetails = resolveOneTimeOffer(details)
        if (offerDetails == null) {
            _events.tryEmit(BillingUiEvent.ProductUnavailable)
            return
        }

        _isPurchasing.value = true
        val productParamsBuilder = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
        offerDetails.offerToken?.takeIf { it.isNotBlank() }?.let { token ->
            productParamsBuilder.setOfferToken(token)
        }
        val productDetailsParamsList = listOf(productParamsBuilder.build())
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(productDetailsParamsList)
            .build()

        val result = billingClient.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _isPurchasing.value = false
            _events.tryEmit(BillingUiEvent.Error(result.debugMessage.ifBlank { "Error ${result.responseCode}" }))
        }
    }

    fun restorePurchases(userInitiated: Boolean = true) {
        if (!billingClient.isReady) {
            if (userInitiated) {
                startConnection {
                    queryExistingPurchases(userInitiated = true)
                }
            } else {
                startConnection()
            }
            return
        }
        queryExistingPurchases(userInitiated = userInitiated)
    }

    private fun queryExistingPurchases(userInitiated: Boolean) {
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        billingClient.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                Log.w(TAG, "queryPurchases failed: ${billingResult.responseCode} ${billingResult.debugMessage}")
                if (userInitiated) {
                    _events.tryEmit(BillingUiEvent.Error(billingResult.debugMessage.ifBlank { "Error ${billingResult.responseCode}" }))
                }
                return@queryPurchasesAsync
            }

            val ownedPurchase = purchases.firstOrNull { purchase ->
                purchase.products.contains(PRODUCT_REMOVE_ADS) &&
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED
            }

            if (ownedPurchase != null) {
                acknowledgeIfNeeded(ownedPurchase)
                setAdFreeState(true)
                if (userInitiated) {
                    _events.tryEmit(BillingUiEvent.RestoredSuccess)
                }
            } else {
                // Only clear cached state if Google Play responded cleanly with no owned item
                setAdFreeState(false)
                if (userInitiated) {
                    _events.tryEmit(BillingUiEvent.NoPurchasesFound)
                }
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        _isPurchasing.value = false
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val purchased = purchases?.firstOrNull { purchase ->
                    purchase.products.contains(PRODUCT_REMOVE_ADS) &&
                        purchase.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                if (purchased != null) {
                    acknowledgeIfNeeded(purchased)
                    setAdFreeState(true)
                    _events.tryEmit(BillingUiEvent.PurchaseSuccess)
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _events.tryEmit(BillingUiEvent.UserCancelled)
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                setAdFreeState(true)
                _events.tryEmit(BillingUiEvent.RestoredSuccess)
            }
            BillingClient.BillingResponseCode.BILLING_UNAVAILABLE,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE -> {
                _events.tryEmit(BillingUiEvent.BillingUnavailable)
            }
            else -> {
                _events.tryEmit(
                    BillingUiEvent.Error(
                        billingResult.debugMessage.ifBlank { "Error ${billingResult.responseCode}" }
                    )
                )
            }
        }
    }

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        if (purchase.isAcknowledged) return
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(params) { result ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                Log.d(TAG, "Purchase acknowledged successfully")
            } else {
                Log.w(TAG, "Failed to acknowledge purchase: ${result.responseCode} ${result.debugMessage}")
            }
        }
    }

    private fun setAdFreeState(adFree: Boolean) {
        if (_isAdFree.value != adFree) {
            _isAdFree.value = adFree
        }
        prefs.edit().putBoolean(KEY_IS_AD_FREE, adFree).apply()
    }
}
