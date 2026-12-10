package app.learnvault

import android.app.Activity
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import org.json.JSONObject

/**
 * Google Play subscriptions. Create these three subscriptions in Play Console > Monetize > Subscriptions, with exactly these product ids
 * (each with one base plan and its price): lv_weekly, lv_monthly, lv_yearly, lv_pro.
 * Flow: buy -> Play confirms -> the server checks the purchase with Google (/account/verify-purchase) and sets the plan -> we acknowledge -> the page is told.
 * Nothing is unlocked on the phone's word alone.
 */
class Billing(private val act: Activity, private val store: Store, private val toPage: (String) -> Unit, private val toast: (String) -> Unit) {
    companion object {
        val IDS = mapOf("week" to "lv_weekly", "month" to "lv_monthly", "year" to "lv_yearly", "pro" to "lv_pro")
        fun planOf(productId: String): String = IDS.entries.firstOrNull { it.value == productId }?.key ?: "free"
    }

    private var client: BillingClient? = null
    private val listener = PurchasesUpdatedListener { r, list ->
        when (r.responseCode) {
            BillingClient.BillingResponseCode.OK -> list?.forEach { handle(it) }
            BillingClient.BillingResponseCode.USER_CANCELED -> { }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> { toast("You already have this plan. Checking it again..."); restore(true) }
            else -> toast("Purchase did not go through")
        }
    }

    private fun ready(then: (BillingClient) -> Unit) {
        val c = client
        if (c != null && c.isReady) { then(c); return }
        val nc = BillingClient.newBuilder(act).setListener(listener)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()).build()
        client = nc
        nc.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(r: BillingResult) { if (r.responseCode == BillingClient.BillingResponseCode.OK) then(nc) else toast("Google Play is not available") }
            override fun onBillingServiceDisconnected() { client = null }
        })
    }

    /** Opens the Play purchase sheet for the plan ("week", "month", "year" or "pro"). */
    fun buy(plan: String) {
        val id = IDS[plan] ?: return
        // Do not take money from someone the server cannot link the purchase to.
        if (store.session.isBlank()) { toast("Please sign in first, then buy the plan"); return }
        ready { c ->
            val q = QueryProductDetailsParams.newBuilder().setProductList(listOf(
                QueryProductDetailsParams.Product.newBuilder().setProductId(id).setProductType(BillingClient.ProductType.SUBS).build())).build()
            c.queryProductDetailsAsync(q) { r, d ->
                val pd = d.firstOrNull()
                val offer = pd?.subscriptionOfferDetails?.firstOrNull()
                if (r.responseCode != BillingClient.BillingResponseCode.OK || pd == null || offer == null) { toast("This plan is not available yet"); return@queryProductDetailsAsync }
                val pb = BillingFlowParams.newBuilder().setProductDetailsParamsList(listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd).setOfferToken(offer.offerToken).build()))
                if (store.uid.isNotBlank()) pb.setObfuscatedAccountId(store.uid)   // ties the purchase to this account on Google's side too
                val p = pb.build()
                act.runOnUiThread { c.launchBillingFlow(act, p) }
            }
        }
    }

    /** Asks Play what the user already owns (after reinstall, new phone, or at app start) and re-checks it with the server. */
    fun restore(quiet: Boolean = false) {
        ready { c ->
            c.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()) { r, list ->
                // A failed query returns an empty list. That must never be read as "owns nothing", or a paying user is dropped to free.
                if (r.responseCode != BillingClient.BillingResponseCode.OK) { if (!quiet) toast("Could not reach Google Play. Try again."); return@queryPurchasesAsync }
                val active = list.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                if (active.isEmpty()) { if (!quiet) toast("No purchases to restore"); serverFree(); return@queryPurchasesAsync }
                active.forEach { handle(it) }
            }
        }
    }

    private val inFlight = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun handle(p: Purchase) {
        if (p.purchaseState != Purchase.PurchaseState.PURCHASED) { if (p.purchaseState == Purchase.PurchaseState.PENDING) toast("Payment is pending"); return }
        val pid = p.products.firstOrNull() ?: return
        if (!inFlight.add(p.purchaseToken)) return   // the same purchase can arrive twice (buy + restore); check it once
        Thread {
          try {
            val body = JSONObject().put("productId", pid).put("token", p.purchaseToken).toString()
            val (code, text) = Account.call(store.session, "POST", "/account/verify-purchase", body)
            if (code in 200..299) {
                try {
                    val c = client
                    if (!p.isAcknowledged && c != null) c.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { }
                } catch (e: Throwable) { }
                val plan = try { JSONObject(text).optString("plan", planOf(pid)) } catch (e: Throwable) { planOf(pid) }
                toPage("window.lvPurchased&&lvPurchased(" + JSONObject.quote(plan) + ",true)")
            } else if (code == 0) toast("No internet to confirm the purchase. It will be checked next time you open the app.")
            else if (code == 401) toast("Please sign in again, then tap Restore purchases")
            else if (code == 409) toast("This purchase belongs to another LearnVault account")
            else if (code == 402) toast("Google says this subscription is not active")
            else toast("Could not confirm the purchase (" + code + "). It will be checked again next time you open the app.")
          } finally { inFlight.remove(p.purchaseToken) }
        }.start()
    }

    private fun serverFree() {
        Thread {
            val (code, text) = Account.call(store.session, "POST", "/account/verify-purchase", JSONObject().put("none", true).toString())
            if (code in 200..299) {
                // the server keeps a plan that is still paid up even if this phone saw nothing; follow what the server says
                val plan = try { JSONObject(text).optString("plan", "free") } catch (e: Throwable) { "free" }
                if (plan == "free") toPage("window.lvPurchased&&lvPurchased('free',false)")
                else toPage("window.lvPurchased&&lvPurchased(" + JSONObject.quote(plan) + ",true)")
            }
        }.start()
    }

    fun close() { try { client?.endConnection() } catch (e: Throwable) { }; client = null }
}
