package com.mckimquyen.feature.vip

import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.CountDownTimer
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.lifecycle.Lifecycle
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.core.view.updateLayoutParams
import androidx.core.view.isVisible
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.mckimquyen.R
import com.mckimquyen.adt.AppRowFontScalePolicy
import com.mckimquyen.databinding.ActVipManagementBinding
import com.mckimquyen.ext.AD_ACTION_CLICK_INTERVAL_MS
import com.mckimquyen.ext.InFlightGate
import com.mckimquyen.ext.SafeClickListener
import com.mckimquyen.ext.isGone
import com.mckimquyen.ui.ActBase
import com.roy.sdkadbmob.AdManager
import com.roy.sdkadbmob.AppPreferences
import java.text.DateFormat
import java.util.Date
import java.util.Locale

// Extends ActBase (not AppCompatActivity) so it gets the app-wide night-mode preference, Keep Screen On flag,
// locale override and font-scale clamp like every other screen.
internal fun formatVipDate(epochMs: Long, locale: Locale = Locale.getDefault()): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, locale).format(Date(epochMs))

class ActVipManagement : ActBase() {

    // lateinit is safe here: binding is inflated first thing in onCreate (line below the super call), before any other
    // lifecycle callback or listener that could read it can run.
    private lateinit var binding: ActVipManagementBinding

    private var openDialog: androidx.appcompat.app.AlertDialog? = null
    private var countDownTimer: CountDownTimer? = null
    private var pulseAnimator: ObjectAnimator? = null
    private var shimmerAnimator: ObjectAnimator? = null
    private var countUpAnimator: ValueAnimator? = null
    private var confettiAnimator: ObjectAnimator? = null
    private var entryAnimator: ValueAnimator? = null // BUG-10: store for cancellation

    // lateinit is safe here: vipPrefs is assigned in onCreate right after setContentView, and every reader (the click handlers and the
    // redeem/revoke paths) is registered or called after that assignment.
    private lateinit var vipPrefs: VipPrefs
    private var lastMinute: Int? = null
    private val rewardedGate = InFlightGate()

    private companion object {
        const val REWARDED_VIP_DAYS = 3
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActVipManagementBinding.inflate(layoutInflater)
        com.mckimquyen.util.UIUtils.setupEdgeToEdge1(window)
        setContentView(binding.root)
        com.mckimquyen.util.UIUtils.setupEdgeToEdge2(binding.rootLayout, true, true, includeIme = true)
        if (AppRowFontScalePolicy.shouldCollapseRowActions(resources.configuration.fontScale)) stackRedeemRow()
        com.mckimquyen.util.UIUtils.applyPrimaryBarContrast(window, binding.rootLayout, binding.toolbar)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        vipPrefs = VipPrefs(this)

        setupListeners()
        bindUi()
        playSlideInAnimation()
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }

    override fun onResume() {
        super.onResume()
        startAnimators()
        bindUi()
    }

    override fun onPause() {
        super.onPause()
        pauseAnimators()
    }

    private fun setupListeners() {
        binding.edtVipKey.addTextChangedListener(object : android.text.TextWatcher {
            private var lastState = false
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val isEnabledNow = !s.isNullOrBlank()
                if (isEnabledNow != lastState) {
                    lastState = isEnabledNow
                    binding.btnActivateVipKey.isEnabled = isEnabledNow
                    animateEnableButton(binding.btnActivateVipKey, isEnabledNow)
                }
            }
            override fun afterTextChanged(s: android.text.Editable?) {}
        })

        binding.btnActivateVipKey.setOnClickListener {
            val rawKey = binding.edtVipKey.text?.toString()?.trim() ?: ""
            if (rawKey.isEmpty()) return@setOnClickListener
            val normalizedKey = rawKey.uppercase() // BUG-4: normalize to uppercase before SDK call
            val days = VipKeys.lookupDays(normalizedKey)
            if (days != null) {
                val success = AdManager.activateVipByKey(this, normalizedKey, days)
                if (success) {
                    showMaterialDialog(
                        getString(R.string.vip_success_title),
                        resources.getQuantityString(R.plurals.vip_activation_success_message, days, days),
                        R.drawable.ic_star_24dp
                    )
                    binding.edtVipKey.text?.clear()
                    binding.edtVipKey.clearFocus()
                    val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                    imm.hideSoftInputFromWindow(binding.edtVipKey.windowToken, 0)
                    handleVipSuccess(days)
                } else {
                    showMaterialDialog(
                        R.string.vip_failed_title,
                        R.string.vip_activation_failed_message
                    )
                }
            } else {
                showMaterialDialog(
                    getString(R.string.vip_error_title),
                    getString(R.string.vip_invalid_key_message)
                )
            }
        }

        binding.btnWatchAdVip.setOnClickListener(SafeClickListener(AD_ACTION_CLICK_INTERVAL_MS) {
            if (AdManager.isVIPMember()) { // VIP can turn on while this screen is open, so the button may be stale
                bindUi()
                return@SafeClickListener
            }
            if (!isNetworkAvailable()) { // BUG-7: fail fast when offline
                Toast.makeText(this, getString(R.string.no_internet), Toast.LENGTH_SHORT).show()
                return@SafeClickListener
            }
            if (!rewardedGate.tryAcquire()) return@SafeClickListener
            AdManager.showRewarded(this) { earned ->
                rewardedGate.release()
                when (rewardedOutcome(earned, screenAlive = !isGone())) {
                    RewardedOutcome.GRANT_AND_SHOW -> grantRewardedVip(screenAlive = true)
                    RewardedOutcome.GRANT_SILENTLY -> grantRewardedVip(screenAlive = false)
                    RewardedOutcome.SHOW_FAILURE -> showMaterialDialog(R.string.vip_reward_none_title, R.string.vip_ad_reward_failed_message)
                    RewardedOutcome.IGNORE -> Unit
                }
            }
        })

        binding.btnRevokeVip.setOnClickListener {
            show(MaterialAlertDialogBuilder(this, R.style.MaterialYouDialogTheme) // BUG-9: theme overlay provides colorSurface
                .setTitle(R.string.vip_revoke_all_confirm_title)
                .setMessage(R.string.vip_revoke_all_confirm_message)
                .setPositiveButton(R.string.confirm) { _, _ ->
                    AdManager.clearVipByKey()
                    // If the device is marked VIP via GAID, we also try to remove it for thoroughness
                    AdManager.deleteVIPMember(listOf(AdManager.getCurrentDeviceGAID()))
                    vipPrefs.clearGrantedAtMs()
                    vipPrefs.clearVipDays()
                    bindUi()
                }
                .setNegativeButton(R.string.cancel, null))
        }

        binding.tvPrivacyPolicy.setOnClickListener {
            if (!com.mckimquyen.ui.settings.SettingsIntentHelper.startSafely(this, Intent(Intent.ACTION_VIEW, AdKeys.PRIVACY_POLICY_URL.toUri()))) {
                Toast.makeText(this, R.string.error_app_not_found, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun grantRewardedVip(screenAlive: Boolean) {
        if (AdManager.grantVipDays(applicationContext, REWARDED_VIP_DAYS)) {
            if (screenAlive) {
                showMaterialDialog(
                    getString(R.string.vip_success_title),
                    resources.getQuantityString(R.plurals.vip_activation_success_message, REWARDED_VIP_DAYS, REWARDED_VIP_DAYS),
                    R.drawable.ic_star_24dp
                )
            }
            handleVipSuccess(REWARDED_VIP_DAYS, screenAlive)
        } else if (screenAlive) {
            showMaterialDialog(R.string.vip_reward_none_title, R.string.vip_ad_reward_failed_message)
        }
    }

    private fun handleVipSuccess(days: Int, screenAlive: Boolean = true) {
        vipPrefs.saveGrantedAtMs(System.currentTimeMillis())
        vipPrefs.saveVipDays(days)
        vipPrefs.markUserRedeemed()
        if (!screenAlive) return
        bindUi()
        playConfetti()
    }

    private fun bindUi() {
        // SDK truth: VIP active if GAID in whitelist OR VIP by key is active
        val isActive = AdManager.isVIPMember()
        
        binding.btnRevokeVip.isEnabled = isActive

        if (isActive) {
            binding.tvStatusBadge.text = getString(R.string.vip_badge_premium_member)
            binding.tvStatusBadge.setBackgroundTintList(android.content.res.ColorStateList.valueOf("#20000000".toColorInt()))
            binding.tvStatusBadge.setTextColor("#1C1C1E".toColorInt())

            binding.btnWatchAdVip.isEnabled = false
            binding.btnWatchAdVip.text = getString(R.string.vip_ad_disabled_active)
            binding.btnWatchAdVip.alpha = 0.5f

            binding.tvStatusTitle.text = getString(R.string.vip_active)
            binding.layoutStatusHeaderBg.setBackgroundResource(R.drawable.bg_vip_status_header_active)
            binding.imgCrown.setColorFilter("#1C1C1E".toColorInt(), android.graphics.PorterDuff.Mode.SRC_IN)
            binding.tvStatusTitle.setTextColor("#1C1C1E".toColorInt())
            binding.tvStatusSubtitle.text = getString(R.string.vip_active_thank_you)
            binding.tvStatusSubtitle.setTextColor("#3A3A3C".toColorInt())
            binding.tvStatusSubtitle.isVisible = true
            binding.layoutActiveVipInfo.isVisible = true
            
            val expiryMs = AdManager.getVipByKeyExpiry()
            
            if (AdManager.isVipByKeyActive()) {
                val formattedExpiry = formatVipDate(expiryMs)
                binding.tvStatusSubtitle.text = getString(R.string.vip_until, formattedExpiry)
                binding.tvExpiryDate.text = getString(R.string.vip_expires_at, formattedExpiry)
                binding.tvExpiryDate.isVisible = true
                binding.progressVip.isVisible = true
                binding.tvCountdown.isVisible = true
            } else {
                // VIP by GAID (Lifetime or unspecified)
                binding.tvStatusSubtitle.text = getString(R.string.vip_lifetime_device)
                binding.tvExpiryDate.isVisible = false
                binding.progressVip.isVisible = false
                binding.tvCountdown.isVisible = false
            }
            
            val grantedAtMs = vipPrefs.getGrantedAtMs()
            if (grantedAtMs > 0) {
                binding.tvActivationDate.text = getString(R.string.vip_activated_at, formatVipDate(grantedAtMs))
                binding.tvActivationDate.isVisible = true
            } else {
                binding.tvActivationDate.isVisible = false
            }
            
            val isGrace = AppPreferences.getInstance(this).isAddVIPMemberFirstInitSuccess() && !vipPrefs.userRedeemedAtLeastOnce()
            if (isGrace) { // BUG-8: show grace label during active grace period
                binding.tvActiveVipLabel.text = getString(R.string.vip_entry_first_install)
            } else {
                val days = vipPrefs.getVipDays()
                if (days > 0) {
                    binding.tvActiveVipLabel.text = resources.getQuantityString(R.plurals.vip_entry_redeemed, days, days)
                } else {
                    binding.tvActiveVipLabel.text = getString(R.string.vip_active)
                }
            }
            
            if (AdManager.isVipByKeyActive()) {
                startCountdownTimer(expiryMs, grantedAtMs)
            } else {
                countDownTimer?.cancel()
                countDownTimer = null
            }
        } else {
            binding.tvStatusBadge.text = getString(R.string.vip_badge_free_member)
            binding.tvStatusBadge.setBackgroundTintList(android.content.res.ColorStateList.valueOf("#15FFFFFF".toColorInt()))
            binding.tvStatusBadge.setTextColor("#FFFFFF".toColorInt())

            binding.btnWatchAdVip.isEnabled = true
            binding.btnWatchAdVip.text = getString(R.string.vip_watch_ad_3d)
            binding.btnWatchAdVip.alpha = 1.0f

            binding.tvStatusTitle.text = getString(R.string.vip_free_user)
            binding.layoutStatusHeaderBg.setBackgroundResource(R.drawable.bg_vip_status_header_free)
            binding.imgCrown.setColorFilter("#ECEFF1".toColorInt(), android.graphics.PorterDuff.Mode.SRC_IN)
            binding.tvStatusTitle.setTextColor("#FFFFFF".toColorInt())
            binding.tvStatusSubtitle.setTextColor("#B0BEC5".toColorInt())
            binding.tvStatusSubtitle.isVisible = false
            binding.layoutActiveVipInfo.isVisible = false
            countDownTimer?.cancel()
            countDownTimer = null
        }
    }

    private fun showMaterialDialog(titleId: Int, messageId: Int, iconRes: Int? = null) {
        showMaterialDialog(getString(titleId), getString(messageId), iconRes)
    }

    private fun showMaterialDialog(title: String, message: String, iconRes: Int? = null) {
        if (isFinishing) return
        val builder = MaterialAlertDialogBuilder(this, R.style.MaterialYouDialogTheme) // BUG-9: theme overlay provides colorSurface
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(R.string.vip_dialog_ok, null)
        
        if (iconRes != null) {
            builder.setIcon(iconRes)
        }
        show(builder)
    }

    private fun animateEnableButton(button: android.widget.Button, enabled: Boolean) {
        button.animate().cancel()
        if (enabled) {
            button.animate()
                .scaleX(1.08f)
                .scaleY(1.08f)
                .setDuration(150)
                .withEndAction {
                    button.animate()
                        .scaleX(1.0f)
                        .scaleY(1.0f)
                        .setDuration(100)
                        .start()
                }
                .start()
        } else {
            button.animate()
                .scaleX(1.0f)
                .scaleY(1.0f)
                .setDuration(150)
                .start()
        }
    }

    private fun computeElapsedProgress(grantedAtMs: Long, expiresAtMs: Long, nowMs: Long): Int {
        val safeGranted = if (grantedAtMs <= 0) (expiresAtMs - 3L * 24 * 60 * 60 * 1000) else grantedAtMs
        val total = expiresAtMs - safeGranted
        if (total <= 0L) return 100
        val elapsed = nowMs - safeGranted
        return ((elapsed.toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
    }

    // The countdown runs on the local clock but the SDK owns the entitlement: keep the dates while it still says active.
    internal fun onVipCountdownFinished() {
        if (!AdManager.isVipByKeyActive()) {
            vipPrefs.clearGrantedAtMs()
            vipPrefs.clearVipDays()
            // The SDK caches isVIPMember() and does not drop the cache on expiry; clearing the expired key does.
            AdManager.clearVipByKey()
        }
        bindUi()
    }

    private fun startCountdownTimer(expiryMs: Long, grantedAtMs: Long) {
        countDownTimer?.cancel()
        val remainingMs = expiryMs - System.currentTimeMillis()
        if (remainingMs <= 0) {
            binding.tvCountdown.text = getString(R.string.vip_remaining, 0, 0, 0, 0)
            binding.progressVip.progress = 100
            return
        }

        countDownTimer = object : CountDownTimer(remainingMs, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                if (isFinishing) return
                
                val nowMs = System.currentTimeMillis()
                // minSdk is 25, so SDK_INT is always >= N (API 24) — the animated overload is always available.
                binding.progressVip.setProgress(computeElapsedProgress(grantedAtMs, expiryMs, nowMs), true)

                val seconds = (millisUntilFinished / 1000) % 60
                val minutes = (millisUntilFinished / (1000 * 60)) % 60
                val hours = (millisUntilFinished / (1000 * 60 * 60)) % 24
                val days = millisUntilFinished / (1000 * 60 * 60 * 24)

                binding.tvCountdown.text = getString(R.string.vip_remaining, days, hours, minutes, seconds)

                val currentMinute = minutes.toInt()
                if (lastMinute != currentMinute) {
                    // local val: lastMinute is a mutable class property, so Kotlin won't smart-cast
                    // it across the null check above — capture it instead of force-unwrapping.
                    val previousMinute = lastMinute
                    if (previousMinute != null) {
                        playCountUpAnimation(previousMinute, currentMinute)
                    }
                    lastMinute = currentMinute
                }
            }

            override fun onFinish() {
                if (!isFinishing) onVipCountdownFinished()
            }
        }.start()
    }

    private fun playSlideInAnimation() {
        val s1 = binding.section1
        val s2 = binding.section2
        val s3 = binding.section3

        s1.alpha = 0f
        s1.translationY = 200f
        s2.alpha = 0f
        s2.translationY = 200f
        s3.alpha = 0f
        s3.translationY = 200f

        entryAnimator = ValueAnimator.ofFloat(0f, 1f).apply { // BUG-10: store in field for cancellation
            duration = 1100L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                val fraction = anim.animatedValue as Float
                val f1 = ((fraction - 0.0f) / 0.4f).coerceIn(0f, 1f)
                s1.alpha = f1
                s1.translationY = (1f - f1) * 200f

                val f2 = ((fraction - 0.3f) / 0.4f).coerceIn(0f, 1f)
                s2.alpha = f2
                s2.translationY = (1f - f2) * 200f

                val f3 = ((fraction - 0.6f) / 0.4f).coerceIn(0f, 1f)
                s3.alpha = f3
                s3.translationY = (1f - f3) * 200f
            }
        }
        entryAnimator?.start()
    }

    private fun startAnimators() {
        // Re-entering from the confetti end listener must not leave the previous infinite animators running.
        pauseAnimators()
        pulseAnimator = ObjectAnimator.ofPropertyValuesHolder(
            binding.btnWatchAdVip,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.05f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.05f)
        ).apply {
            duration = 1600L
            repeatMode = ObjectAnimator.REVERSE
            repeatCount = ObjectAnimator.INFINITE
            start()
        }

        val scaleX = PropertyValuesHolder.ofFloat(View.SCALE_X, 1.0f, 1.15f)
        val scaleY = PropertyValuesHolder.ofFloat(View.SCALE_Y, 1.0f, 1.15f)
        val rotation = PropertyValuesHolder.ofFloat(View.ROTATION, -8f, 8f)
        val translationY = PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, -8f, 8f)
        shimmerAnimator = ObjectAnimator.ofPropertyValuesHolder(binding.imgCrown, scaleX, scaleY, rotation, translationY).apply {
            duration = 2000L
            repeatMode = ValueAnimator.REVERSE
            repeatCount = ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            start()
        }
    }

    private fun pauseAnimators() {
        pulseAnimator?.cancel()
        shimmerAnimator?.cancel()
    }

    private fun playCountUpAnimation(from: Int, to: Int) {
        countUpAnimator?.cancel()
        countUpAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 400L
            addUpdateListener { anim ->
                val fraction = anim.animatedFraction
                val scale = 1.0f + if (fraction < 0.5f) fraction * 0.2f else (1f - fraction) * 0.2f
                binding.tvCountdown.scaleX = scale
                binding.tvCountdown.scaleY = scale
            }
            start()
        }
    }

    private fun playConfetti() {
        shimmerAnimator?.cancel()
        confettiAnimator?.cancel()
        confettiAnimator = ObjectAnimator.ofPropertyValuesHolder(
            binding.imgCrown,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 0f, 1.2f, 1.0f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 0f, 1.2f, 1.0f),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0f, 1f)
        ).apply {
            duration = 1000L
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // onResume restarts them, so a paused screen must not.
                    if (!isFinishing && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                        startAnimators()
                    }
                }
            })
            start()
        }
        
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            binding.root.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
        } else {
            val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                vibrator?.vibrate(android.os.VibrationEffect.createOneShot(50, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(50)
            }
        }
    }

    private fun show(builder: MaterialAlertDialogBuilder) {
        openDialog?.dismiss()
        openDialog = builder.show()
    }

    override fun onDestroy() {
        // A recreate (font size, dark mode) must not leave a dialog window behind.
        openDialog?.dismiss()
        openDialog = null
        countDownTimer?.cancel()
        countDownTimer = null
        pulseAnimator?.cancel()
        pulseAnimator = null
        shimmerAnimator?.cancel()
        shimmerAnimator = null
        entryAnimator?.cancel() // BUG-10: cancel slide-in animator
        entryAnimator = null
        countUpAnimator?.cancel()
        countUpAnimator = null
        // cancel() fires onAnimationEnd, whose listener would restart the endless animators on this dying screen.
        confettiAnimator?.removeAllListeners()
        confettiAnimator?.cancel()
        confettiAnimator = null
        super.onDestroy()
    }

    /** At large font the hint and the Activate button no longer fit side by side, so the button drops below the field. */
    private fun stackRedeemRow() {
        binding.redeemRow.orientation = LinearLayout.VERTICAL
        binding.edtVipKey.updateLayoutParams<LinearLayout.LayoutParams> {
            width = ViewGroup.LayoutParams.MATCH_PARENT
            height = ViewGroup.LayoutParams.WRAP_CONTENT
            weight = 0f
        }
        binding.btnActivateVipKey.updateLayoutParams<LinearLayout.LayoutParams> {
            width = ViewGroup.LayoutParams.MATCH_PARENT
        }
    }

    private fun isNetworkAvailable(): Boolean {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        @Suppress("DEPRECATION")
        val activeNetwork = cm.activeNetworkInfo
        @Suppress("DEPRECATION")
        return activeNetwork?.isConnected == true
    }
}
