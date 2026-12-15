package com.example.data

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.model.SubscriptionPlan

/** Gemini backend tier. Flip to true after enabling billing on the Gemini/Firebase project. */
object AiBackendConfig {
    const val GEMINI_PAID_TIER = false
}

/**
 * Google Play Billing for subscriptions. The active plan is derived ONLY from Play purchases,
 * never set directly by the UI. Play Console product IDs must match [productIdFor].
 */
class BillingManager(
    context: Context,
    private val onPlanResolved: (SubscriptionPlan) -> Unit
) {
    companion object {
        fun productIdFor(plan: SubscriptionPlan): String? = when (plan) {
            SubscriptionPlan.FREE -> null
            else -> "dune_${plan.name.lowercase()}_monthly"
        }
        private fun planFor(productId: String): SubscriptionPlan? =
            SubscriptionPlan.entries.firstOrNull { productIdFor(it) == productId }
    }

    private val client: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty())
        }
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .build()

    fun connect() {
        if (client.isReady) { refresh(); return }
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
            }
            override fun onBillingServiceDisconnected() = Unit
        })
    }

    /** Re-reads active subscriptions; no active purchase => FREE. */
    fun refresh() {
        if (!client.isReady) return
        client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        ) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases, resetIfNone = true)
        }
    }

    private fun handle(purchases: List<Purchase>, resetIfNone: Boolean = false) {
        val active = purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        active.filterNot { it.isAcknowledged }.forEach { p ->
            client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
            ) { }
        }
        val best = active.flatMap { it.products }.mapNotNull(::planFor).maxByOrNull { it.ordinal }
        when {
            best != null -> onPlanResolved(best)
            resetIfNone -> onPlanResolved(SubscriptionPlan.FREE)
        }
    }

    /** Returns false if the product is unavailable (not configured in Play Console / not connected). */
    fun launchPurchase(activity: Activity, plan: SubscriptionPlan, onUnavailable: () -> Unit) {
        val productId = productIdFor(plan) ?: return
        if (!client.isReady) { onUnavailable(); connect(); return }
        val params = QueryProductDetailsParams.newBuilder().setProductList(
            listOf(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(productId)
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
            )
        ).build()
        client.queryProductDetailsAsync(params) { result, details ->
            val product = details.firstOrNull()
            val offer = product?.subscriptionOfferDetails?.firstOrNull()
            if (result.responseCode != BillingClient.BillingResponseCode.OK || product == null || offer == null) {
                activity.runOnUiThread(onUnavailable); return@queryProductDetailsAsync
            }
            val flow = BillingFlowParams.newBuilder().setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(product)
                        .setOfferToken(offer.offerToken)
                        .build()
                )
            ).build()
            activity.runOnUiThread { client.launchBillingFlow(activity, flow) }
        }
    }
}
