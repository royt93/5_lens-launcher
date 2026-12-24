package com.mckimquyen.ui.settings

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PorterDuff
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.graphics.toColorInt
import androidx.core.view.isVisible
import com.mckimquyen.R
import com.roy.sdkadbmob.AdManager
import java.lang.ref.WeakReference

/** Seam over [AdManager] so consent/banner flow can be tested without the real SDK. */
interface AdGateway {
    fun requestConsent(activity: Activity, onResolved: () -> Unit)
    fun startSplash(activity: Activity, onDone: () -> Unit)
    fun loadInterstitial(activity: Activity)
    fun isVip(): Boolean
    fun loadBanner(activity: Activity, container: ViewGroup, label: TextView): View?
}

object SdkAdGateway : AdGateway {
    override fun requestConsent(activity: Activity, onResolved: () -> Unit) {
        AdManager.requestConsentInfoUpdate(activity, false) { onResolved() }
    }

    override fun startSplash(activity: Activity, onDone: () -> Unit) {
        AdManager.initSplashScreen(activity) { onDone(); kotlin.Unit }
    }

    override fun loadInterstitial(activity: Activity) = AdManager.loadInterstitial(activity)

    override fun isVip(): Boolean = AdManager.isVIPMember() || AdManager.isVipByKeyActive()

    override fun loadBanner(activity: Activity, container: ViewGroup, label: TextView): View? =
        AdManager.loadBanner(activity, container, label, AdManager.getAdaptiveBannerSize(activity), true)
}

/**
 * Visual styling data for the Toolbar VIP badge.
 */
data class VipBadgeVisualState(
    val isVipActive: Boolean,
    val textResId: Int,
    val textColorInt: Int,
    val backgroundColorInt: Int,
    val iconColorInt: Int
)

/**
 * ARCH-001: Encapsulates VIP badge styling/animation and Ad lifecycle delegation.
 */
class SettingsAdVipDelegate(private val ads: AdGateway = SdkAdGateway) {

    private var vipBadgeAnimator: ObjectAnimator? = null
    var bannerView: View? = null
        private set
    var isConsentResolved: Boolean = false
        internal set

    private val handler = Handler(Looper.getMainLooper())
    private var consentTimeout: Runnable? = null
    private var destroyed = false
    private var consentAsked = false

    companion object {
        const val TIMEOUT_CONSENT_FALLBACK_MS = 8_000L
        const val VIP_GOLD_COLOR_HEX = "#FFD60A"
        const val VIP_DARK_TEXT_HEX = "#1C1C1E"
        const val VIP_INACTIVE_NIGHT_BG_HEX = "#2C2C2E"
        const val VIP_INACTIVE_NIGHT_TEXT_HEX = "#E5E5EA"
        const val VIP_INACTIVE_DAY_BG_HEX = "#E5E5EA"
        const val VIP_INACTIVE_DAY_TEXT_HEX = "#3A3A3C"

        /**
         * Pure function to determine VIP badge visual styling.
         */
        @JvmStatic
        fun computeBadgeState(isVip: Boolean, isNightMode: Boolean): VipBadgeVisualState {
            return if (isVip) {
                VipBadgeVisualState(
                    isVipActive = true,
                    textResId = R.string.vip_badge_active,
                    textColorInt = VIP_DARK_TEXT_HEX.toColorInt(),
                    backgroundColorInt = VIP_GOLD_COLOR_HEX.toColorInt(),
                    iconColorInt = VIP_DARK_TEXT_HEX.toColorInt()
                )
            } else {
                val bg = if (isNightMode) VIP_INACTIVE_NIGHT_BG_HEX.toColorInt() else VIP_INACTIVE_DAY_BG_HEX.toColorInt()
                val text = if (isNightMode) VIP_INACTIVE_NIGHT_TEXT_HEX.toColorInt() else VIP_INACTIVE_DAY_TEXT_HEX.toColorInt()
                VipBadgeVisualState(
                    isVipActive = false,
                    textResId = R.string.vip_badge_get,
                    textColorInt = text,
                    backgroundColorInt = bg,
                    iconColorInt = text
                )
            }
        }

        @JvmStatic
        fun shouldShowBanner(isVip: Boolean, consentResolved: Boolean): Boolean {
            return !isVip && consentResolved
        }

        @JvmStatic
        fun isNetworkConnected(context: Context): Boolean {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            @Suppress("DEPRECATION")
            val activeNetwork = cm.activeNetworkInfo
            @Suppress("DEPRECATION")
            return activeNetwork != null && activeNetwork.isConnected
        }
    }

    /**
     * Binds and styles the toolbar VIP badge chip.
     */
    fun bindVipBadge(badgeView: View?, isVip: Boolean, isNightMode: Boolean, onClick: () -> Unit) {
        if (badgeView == null) return
        badgeView.setOnClickListener { onClick() }

        val state = computeBadgeState(isVip, isNightMode)
        val tv = badgeView.findViewById<TextView>(R.id.tvVipBadgeStatus)
        val iv = badgeView.findViewById<ImageView>(R.id.ivVipBadgeIcon)

        tv?.setText(state.textResId)
        tv?.setTextColor(state.textColorInt)
        badgeView.backgroundTintList = ColorStateList.valueOf(state.backgroundColorInt)
        iv?.setColorFilter(state.iconColorInt, PorterDuff.Mode.SRC_IN)

        badgeView.visibility = View.VISIBLE
        startVipBadgeAnimation(badgeView)
    }

    fun startVipBadgeAnimation(view: View?) {
        stopVipBadgeAnimation()
        if (view == null) return
        vipBadgeAnimator = ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0.9f, 1.0f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0.9f, 1.0f)
        ).apply {
            duration = 1200
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            start()
        }
    }

    fun stopVipBadgeAnimation() {
        vipBadgeAnimator?.cancel()
        vipBadgeAnimator = null
    }

    /**
     * Banner lifecycle is owned by the SDK (autoManageLifecycle = true), so this class never
     * forwards resume/pause/destroy to it - doing both double-manages the banner.
     */
    fun onResume(
        activity: Activity,
        bannerContainer: ViewGroup?,
        tvLabelAd: TextView?,
        isVip: Boolean
    ) {
        if (destroyed) return
        if (isVip) {
            destroyBanner()
            bannerContainer?.visibility = View.GONE
            tvLabelAd?.visibility = View.GONE
        } else if (isConsentResolved) {
            bannerContainer?.visibility = View.VISIBLE
            tvLabelAd?.visibility = View.VISIBLE
            if ((bannerView == null || bannerView?.parent == null) && bannerContainer != null && tvLabelAd != null) {
                bannerView = ads.loadBanner(activity, bannerContainer, tvLabelAd)
            }
        }
    }

    fun onPause() {
        stopVipBadgeAnimation()
    }

    fun destroyBanner() {
        (bannerView?.parent as? ViewGroup)?.removeView(bannerView)
        bannerView = null
    }

    fun onDestroy() {
        destroyed = true
        consentTimeout?.let { handler.removeCallbacks(it) }
        consentTimeout = null
        destroyBanner()
        stopVipBadgeAnimation()
    }

    /**
     * Requests ad consent or falls back safely when offline or timed out. The timeout only dismisses
     * the overlay: it never marks consent resolved, because nobody has decided anything.
     */
    fun checkShowAd(
        activity: Activity,
        flAdOpenApp: ViewGroup?,
        bannerContainer: ViewGroup?,
        tvLabelAd: TextView?,
        isNetworkAvailable: Boolean,
        consentFlowEnabled: Boolean = true,
        showSplash: Boolean = true
    ) {
        val activityRef = WeakReference(activity)
        val overlayRef = WeakReference(flAdOpenApp)
        val containerRef = WeakReference(bannerContainer)
        val labelRef = WeakReference(tvLabelAd)

        consentTimeout?.let { handler.removeCallbacks(it) }
        val timeout = Runnable {
            val a = activityRef.get() ?: return@Runnable
            if (destroyed || a.isFinishing || a.isDestroyed) return@Runnable
            overlayRef.get()?.takeIf { it.isVisible }?.visibility = View.GONE
        }
        consentTimeout = timeout
        handler.postDelayed(timeout, TIMEOUT_CONSENT_FALLBACK_MS)

        if (!consentFlowEnabled) {
            flAdOpenApp?.visibility = View.GONE
            isConsentResolved = true
            ads.loadInterstitial(activity)
            return
        }

        if (!isNetworkAvailable) {
            flAdOpenApp?.visibility = View.GONE
            isConsentResolved = true
            ads.loadInterstitial(activity)
        }

        // Sent even while offline: the SDK retries consent when the network returns, but only after a request that failed.
        runConsentFlow(activity, flAdOpenApp, bannerContainer, tvLabelAd, showSplash)
    }

    private fun runConsentFlow(
        activity: Activity,
        flAdOpenApp: ViewGroup?,
        bannerContainer: ViewGroup?,
        tvLabelAd: TextView?,
        showSplash: Boolean
    ) {
        if (consentAsked) return
        consentAsked = true
        val activityRef = WeakReference(activity)
        val overlayRef = WeakReference(flAdOpenApp)
        val containerRef = WeakReference(bannerContainer)
        val labelRef = WeakReference(tvLabelAd)
        ads.requestConsent(activity) {
            val a = activityRef.get() ?: return@requestConsent
            if (destroyed || a.isFinishing || a.isDestroyed) return@requestConsent
            val onSplashDone = {
                val live = activityRef.get()
                if (live != null && !destroyed && !live.isFinishing && !live.isDestroyed) {
                    overlayRef.get()?.visibility = View.GONE
                    isConsentResolved = true
                    ads.loadInterstitial(live)

                    val container = containerRef.get()
                    val label = labelRef.get()
                    if (!ads.isVip()) {
                        if (bannerView == null && container != null && label != null) {
                            bannerView = ads.loadBanner(live, container, label)
                        }
                    } else {
                        container?.visibility = View.GONE
                        label?.visibility = View.GONE
                    }
                }
            }
            // A recreate (theme, language, rotation) is not a launch, and a VIP user gets no ads: no splash flow.
            if (showSplash && !ads.isVip()) ads.startSplash(a, onSplashDone) else onSplashDone()
        }
    }
}
