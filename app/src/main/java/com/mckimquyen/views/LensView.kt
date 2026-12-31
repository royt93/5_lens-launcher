package com.mckimquyen.views

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.*
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.Vibrator
import android.os.VibrationEffect
import android.util.AttributeSet
import android.view.ContextThemeWrapper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.Animation
import android.view.animation.Transformation
import android.widget.FrameLayout
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.appcompat.widget.PopupMenu
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import com.mckimquyen.R
import com.mckimquyen.enums.BackgroundMode
import com.mckimquyen.enums.DrawType
import com.mckimquyen.gesture.EdgeSwipeDirection
import com.mckimquyen.gesture.EdgeSwipePolicy
import com.mckimquyen.model.App
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.EdgeSwipeMode
import com.mckimquyen.model.LensWorkspace
import com.mckimquyen.model.PinnedZone
import com.mckimquyen.search.AppShortcutsProvider
import com.mckimquyen.search.QuickShortcut
import com.mckimquyen.services.BroadcastReceivers
import com.mckimquyen.util.HapticIntensity
import com.mckimquyen.util.FocusLockTapPolicy
import com.mckimquyen.util.LensOverscrollPhysics
import com.mckimquyen.util.LensPhysicsPolicy
import com.mckimquyen.util.LensProfile
import com.mckimquyen.util.RingGestureTracker
import com.mckimquyen.util.RingRotation
import com.mckimquyen.util.SmartFocusArranger
import com.mckimquyen.util.UtilApp
import com.mckimquyen.util.UtilCalculator
import com.mckimquyen.util.LensAppScope
import com.mckimquyen.util.LensAppScopeEditor
import com.mckimquyen.util.LensMoveApplier
import com.mckimquyen.util.TiltParallax
import com.mckimquyen.util.UtilSettings
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * FISH-009: Listener notified when the user performs a live pinch gesture to adjust curvature.
 * [finished] is false during active pinch drag and true once fingers lift / gesture completes.
 */
fun interface OnCurvatureAdjustedListener {
    fun onCurvatureAdjusted(curvature: Float, finished: Boolean)
}

/**
 * FISH-008 Phase 3: long-press on empty grid space - the standard launcher gesture for "configure
 * this home screen". Before this, that branch of the long-press did nothing at all, which made the
 * lens management menu unreachable on any single-lens install: its only other entry point is a
 * long-press on the page-dots indicator, and Phase 2 deliberately hides that indicator while one
 * lens exists (zero clutter), so no user could ever create their second lens.
 */
fun interface OnEmptySpaceLongPressListener {
    /** [x]/[y] are the pressed point in this view's own coordinates. */
    fun onEmptySpaceLongPress(x: Float, y: Float)
}

/** FISH-016: fired once when the user pulls down from the top slice of the lens. */
fun interface OnSearchSwipeDownListener {
    fun onSearchSwipeDown()
}

/** FISH-038: told after a successful move so the host can offer Undo; LensView is not an Activity. */
fun interface OnAppMovedToLensListener {
    fun onAppMoved(targetLensName: String, undo: () -> Boolean)
}

/** FISH-038b: what a lens drag carries; the drop target moves [app] out of [sourceLensId] through [sourceView]. */
class LensDragPayload(val sourceView: LensView, val app: App, val sourceLensId: String)

/**
 * FISH-038b: tells the host a drag began (to show the drop strip); the strip hides itself on drag end.
 * The host must hand this very [payload] to the strip: the system delivers it as the drag's local
 * state and the strip only accepts that exact object.
 */
interface OnAppDragStartListener {
    /** Must attach drop targets before `startDragAndDrop` dispatches ACTION_DRAG_STARTED. */
    fun onDragStarted(payload: LensDragPayload)
    fun onDragCancelled()
}

/** FISH-025: fired once when a horizontal swipe from a configured screen edge is accepted. */
fun interface OnEdgeSwipeListener {
    fun onEdgeSwipe(direction: EdgeSwipeDirection)
}

/**
 * FISH-009: Deterministic multi-touch gesture state machine for LensView.
 * Precedence: In-progress single-pointer pan is protected from stray second pointers.
 * Initial multi-touch transitions into PINCHING. When one finger lifts, enters PINCH_RELEASE
 * to suppress accidental app launch until all fingers leave the screen.
 */
enum class LensGestureState {
    IDLE,
    PANNING,
    PINCHING,
    PINCH_RELEASE
}

data class VisualFocusCenter(val x: Float, val y: Float)

class LensView : View {

    companion object {
        /** FISH-031: share of a chip's radius left as padding around its shortcut icon. */
        private const val CHIP_ICON_INSET_FRACTION = 0.3f
        private const val FOCUS_LOCK_WARP_MULTIPLIER = 1f

        /** FISH-038: every lens except the one being viewed. */
        internal fun moveTargets(lenses: List<LensWorkspace>, currentLensId: String): List<LensWorkspace> =
            lenses.filter { it.id != currentLensId }

        // PERF-001: documented frame-time budgets used to judge the real-device drag benchmark
        // (adb shell dumpsys gfxinfo framestats) against 60/90/120 Hz displays.
        const val FRAME_BUDGET_60HZ_MS = 16.6f
        const val FRAME_BUDGET_90HZ_MS = 11.1f
        const val FRAME_BUDGET_120HZ_MS = 8.3f
        const val LARGE_APP_LIST_BENCHMARK_SIZE = 300

        // UI-022: pure gesture-disambiguation predicates, extracted so the exact logic
        // `onTouchEvent` runs is also directly unit-testable without a Context/Robolectric
        // (same pattern as AppAdapter's `lockIconResFor`/`AppAdapterSelectionStateTest`).

        @androidx.annotation.VisibleForTesting
        internal fun resolveVisualFocusCenter(
            touchActive: Boolean,
            touchX: Float,
            touchY: Float,
            focusPinned: Boolean,
            focusX: Float,
            focusY: Float
        ): VisualFocusCenter? = when {
            touchActive -> VisualFocusCenter(touchX, touchY)
            focusPinned -> VisualFocusCenter(focusX, focusY)
            else -> null
        }

        /** Has the touch moved far enough from its down-point to count as a real pan? */

        @androidx.annotation.VisibleForTesting
        internal fun exceedsTouchSlop(dx: Float, dy: Float, touchSlop: Float): Boolean =
            sqrt(dx.toDouble().pow(2.0) + dy.toDouble().pow(2.0)) > touchSlop

        /**
         * FISH-008 Phase 2: is this move clearly a horizontal page-swipe rather than a lens pan?
         *
         * ViewPager2 and LensView both want every ACTION_MOVE, so one of them has to yield before
         * the other confirms. A lens pan is a free 2D drag, so anything with real vertical travel
         * belongs to the lens; only a near-horizontal drag is handed to the pager. The 2:1 ratio is
         * a deliberate bias toward the lens (the primary, always-present interaction) - the pager
         * only wins when the intent is unambiguous.
         *
         * ponytail: fixed 2:1 ratio, tuned on real hardware (TECNO KJ7). Revisit only if a device
         * with a very different touch-slop profile reports mis-detection; do not "improve" it with
         * velocity tracking without that evidence.
         */
        @androidx.annotation.VisibleForTesting
        internal fun isHorizontalSwipeIntent(dx: Float, dy: Float, touchSlop: Float): Boolean =
            abs(dx) > touchSlop && abs(dx) > abs(dy) * HORIZONTAL_SWIPE_DOMINANCE_RATIO

        /** How much more horizontal than vertical a move must be to count as a page swipe. */
        private const val HORIZONTAL_SWIPE_DOMINANCE_RATIO = 2.0f

        // FISH-016: iOS-style pull-down search. Only the top slice of the lens is claimed, so
        // one-finger fisheye pan everywhere else is untouched.
        private const val SEARCH_SWIPE_ACTIVATION_ZONE_RATIO = 0.20f
        private const val SEARCH_SWIPE_DISTANCE_MULTIPLIER = 4f
        private const val SEARCH_SWIPE_VERTICAL_DOMINANCE_RATIO = 2f
        private const val MAX_ELASTIC_OVERSCROLL_DP = 28f
        private const val NANOS_PER_MILLI = 1_000_000f

        /** Did the touch land in the top slice of the view that is reserved for pull-down search? */
        @androidx.annotation.VisibleForTesting
        internal fun isInSearchSwipeActivationZone(downY: Float, viewHeight: Int): Boolean =
            viewHeight > 0 && downY >= 0f && downY <= viewHeight * SEARCH_SWIPE_ACTIVATION_ZONE_RATIO

        /** Has a top-zone touch travelled far enough, down and straight enough, to open search? */
        @androidx.annotation.VisibleForTesting
        internal fun shouldOpenSearchSwipe(
            startedInActivationZone: Boolean,
            dx: Float,
            dy: Float,
            touchSlop: Float,
            alreadyTriggered: Boolean,
        ): Boolean =
            startedInActivationZone &&
                !alreadyTriggered &&
                dy >= touchSlop * SEARCH_SWIPE_DISTANCE_MULTIPLIER &&
                dy >= abs(dx) * SEARCH_SWIPE_VERTICAL_DOMINANCE_RATIO


        /**
         * Should the pending long-press Runnable actually act when it fires? False whenever
         * the touch already turned into a pan (`moving`), was released/cancelled before the
         * timeout (`armed` false), or never landed on an icon (`selectIndex < 0`) - a real
         * state check, not just "the timer elapsed".
         */
        @androidx.annotation.VisibleForTesting
        internal fun shouldTriggerLongPress(armed: Boolean, moving: Boolean, selectIndex: Int): Boolean =
            armed && !moving && selectIndex >= 0

        /**
         * FISH-008 Phase 3: the same press, but landing on empty space instead of an icon. Shares
         * every guard with [shouldTriggerLongPress] (still a real press, still not a pan) and is
         * exactly its complement on `selectIndex`, so the two can never both fire for one touch.
         */
        @androidx.annotation.VisibleForTesting
        internal fun shouldTriggerEmptySpaceLongPress(armed: Boolean, moving: Boolean, selectIndex: Int): Boolean =
            armed && !moving && selectIndex < 0

        /**
         * UI-024: pure gating decision, shared by every badge-rendering/announcing surface
         * (this view's own `drawAppIcon` and [LensAccessibilityHelper]'s TalkBack label) so they
         * can never drift out of sync on what counts as "has a visible badge".
         */
        internal fun shouldDrawNotificationBadge(showBadgesSetting: Boolean, notificationCount: Int): Boolean =
            showBadgesSetting && notificationCount > 0

        /** Clean the Lens: one gate for "badges on" shared by the draw path and TalkBack. */
        internal fun shouldShowNotificationBadges(badgesSetting: Boolean, cleanMode: Boolean): Boolean =
            badgesSetting && !cleanMode

        /** Clean the Lens: hover label is suppressed regardless of its own toggle. */
        internal fun shouldDrawAppNameLabel(showNameSetting: Boolean, cleanMode: Boolean, moving: Boolean): Boolean =
            showNameSetting && !cleanMode && moving

        /**
         * FISH-021: Smart Focus only rearranges a lens the user has not frozen, and only once the
         * grid has been measured. A frozen lens keeps its frozen positions whatever its toggle says.
         */
        internal fun shouldArrangeBySmartFocus(enabled: Boolean, frozen: Boolean, cols: Int, rows: Int): Boolean =
            enabled && !frozen && cols > 0 && rows > 0

        /** FISH-021: "Remove from this lens" only makes sense where the lens holds a chosen subset. */
        internal fun shouldOfferRemoveFromLens(scope: LensAppScope?): Boolean =
            scope == LensAppScope.SELECTED

        /** Clean the Lens: the NEW tag counts as chrome and is suppressed too. */
        internal fun shouldDrawNewAppTag(showTagSetting: Boolean, cleanMode: Boolean): Boolean =
            showTagSetting && !cleanMode

        /** FISH-024: Focus accent halo gate. Suppressed when disabled or when Clean Mode is on. */
        @JvmStatic
        fun shouldDrawFocusHalo(enabled: Boolean, cleanMode: Boolean): Boolean =
            enabled && !cleanMode

        // FISH-009: Pure state-machine transition and calculation functions

        /**
         * Determines next gesture state when a pointer goes down.
         * Precedence: If already PANNING, stay PANNING (stray second pointer does not fight pan).
         * If IDLE or PINCH_RELEASE and pointerCount >= 2, enter PINCHING.
         */
        @androidx.annotation.VisibleForTesting
        internal fun resolvePointerDown(currentState: LensGestureState, pointerCount: Int): LensGestureState {
            if (currentState == LensGestureState.PANNING) {
                return LensGestureState.PANNING
            }
            if (pointerCount >= 2) {
                return LensGestureState.PINCHING
            }
            return currentState
        }

        /**
         * Determines next gesture state when a pointer lifts.
         * If PINCHING and fingers remain, enter PINCH_RELEASE to prevent accidental pan or launch.
         * When all fingers lift, return to IDLE.
         */
        @androidx.annotation.VisibleForTesting
        internal fun resolvePointerUp(currentState: LensGestureState, remainingPointerCount: Int): LensGestureState {
            if (remainingPointerCount <= 0) {
                return LensGestureState.IDLE
            }
            if (currentState == LensGestureState.PINCHING) {
                return LensGestureState.PINCH_RELEASE
            }
            return currentState
        }

        /**
         * Pure function to scale and clamp live curvature during a pinch gesture.
         * Clamped to [min, max] (defaults to [0.5f, 5.0f]).
         */
        private const val CURVATURE_STEP = 1.25f

        @androidx.annotation.VisibleForTesting
        internal fun calculatePinchDistortion(
            current: Float,
            scaleFactor: Float,
            min: Float = UtilSettings.MIN_DISTORTION_FACTOR,
            max: Float = 5.0f
        ): Float {
            if (scaleFactor.isNaN() || scaleFactor <= 0f) return current
            return (current * scaleFactor).coerceIn(min, max)
        }

    }
    private var mPaintIcons: Paint? = null
    private var mPaintCircles: Paint? = null
    private var mPaintTouchSelection: Paint? = null
    private var mPaintText: Paint? = null
    private var mPaintNewAppTag: Paint? = null
    private var mPaintBadgeBackground: Paint? = null
    private var mPaintBadgeText: Paint? = null
    private var mPaintFocusHalo: Paint? = null

    /** Test hook only - counts frames in which the FISH-024 focus halo was actually drawn. */
    @androidx.annotation.VisibleForTesting
    var focusHaloDrawCallCount: Int = 0
        private set

    /** Test hook only - mirrors LensGridCache.recomputeCount's production-counter convention. */
    @androidx.annotation.VisibleForTesting
    var badgeDrawCallCount: Int = 0
        private set

    private var mActivePointerId = 0
    private var mFirstFingerLifted = false
    private var mTouchX = -Float.MAX_VALUE
    private var mTouchY = -Float.MAX_VALUE
    private var mInsideRect = false

    // FISH-029: pinned visual centre is independent from touch/hit-test coordinates.
    private var mFocusLockPinned = false
    private var mFocusLockX = 0f
    private var mFocusLockY = 0f
    private var mFirstEmptyTap: com.mckimquyen.util.EmptyTapSample? = null
    private var mCurrentTapEligible = false
    private var mCurrentTapSecond = false

    @VisibleForTesting
    internal fun isFocusPinnedForTest(): Boolean = mFocusLockPinned

    @VisibleForTesting
    internal fun pinnedFocusForTest(): Pair<Float, Float>? =
        if (mFocusLockPinned) mFocusLockX to mFocusLockY else null

    @VisibleForTesting
    internal fun clearFocusLock() {
        mFocusLockPinned = false
        mFocusLockX = 0f
        mFocusLockY = 0f
        mFirstEmptyTap = null
        mCurrentTapEligible = false
        mCurrentTapSecond = false
        invalidate()
    }

    /** FISH-029: Home pause hook (Java caller in ActHome); same reset as detach. */
    fun clearFocusLockForPause() = clearFocusLock()

    @VisibleForTesting
    internal fun toggleFocusLockAtForTest(x: Float, y: Float): Boolean = toggleFocusLockAt(x, y)

    @VisibleForTesting
    internal fun toggleFocusLockAt(x: Float, y: Float): Boolean {
        if (!isAttachedToWindow || width <= 0 || height <= 0 || !x.isFinite() || !y.isFinite() ||
            x < 0f || y < 0f || x >= width || y >= height
        ) return false
        if (mFocusLockPinned) {
            clearFocusLock()
        } else {
            mFocusLockPinned = true
            mFocusLockX = x
            mFocusLockY = y
            // A pin has no lens animation, so the peaking flag is sampled here as well.
            focusPeakingEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_FOCUS_PEAKING)
                ?: UtilSettings.DEFAULT_FOCUS_PEAKING
            invalidate()
        }
        announceForAccessibility(context.getString(
            if (mFocusLockPinned) R.string.lens_focus_locked else R.string.lens_focus_unlocked
        ))
        return true
    }

    // FISH-035: rotate the pinned focus ring to cycle the order inside each pinned/favorite group.
    private enum class RingPhase { IDLE, WAITING, ROTATING, PAN_DECIDED, ABORTED }

    private class RingPending(
        val token: Long,
        val baseSource: ArrayList<App>?,
        val baseApps: ArrayList<App>?,
        val preview: ArrayList<App>,
        val announce: Boolean
    )

    var onRingRotatedListener: OnRingRotatedListener? = null
    private var mRingPhase = RingPhase.IDLE
    private val mRingTracker = RingGestureTracker(resources.displayMetrics.density)
    private var mRingBaseApps: ArrayList<App>? = null
    private var mRingAppliedSteps = 0
    private var mRingPending: RingPending? = null
    private var mRingNextToken = 0L

    @VisibleForTesting internal fun isRingRotatingForTest(): Boolean = mRingPhase == RingPhase.ROTATING
    @VisibleForTesting internal fun ringPendingTokenForTest(): Long? = mRingPending?.token

    private fun ringGroupKey(app: App) = RingRotation.groupKeyOf(app.pinnedZone.rank, app.isFavorite)

    private fun sameOrder(a: List<App>, b: List<App>) =
        a.size == b.size && a.indices.all { a[it].identifier == b[it].identifier }

    private fun canStartRing(pointerCount: Int) =
        mFocusLockPinned && pointerCount == 1 && mRingPending == null && (mApps?.size ?: 0) >= 2

    /** Restores the pre-gesture list if a preview is on screen, then forgets the gesture. Safe at any time. */
    private fun cancelRingRotation() {
        if (mRingPhase == RingPhase.ROTATING) mRingBaseApps?.let { mApps = ArrayList(it) }
        mRingPhase = RingPhase.IDLE
        mRingBaseApps = null
        mRingAppliedSteps = 0
        mRingTracker.reset()
        mAccessibilityHelper?.invalidateRoot()
        invalidate()
    }

    /** Home pause hook (Java caller in ActHome); a write already in flight is left to resolve. */
    fun cancelRingRotationForPause() = cancelRingRotation()

    /** Newer data replaced the list the preview was built from: forget the gesture and the pending commit. */
    private fun dropRing() {
        mRingPending = null
        mRingPhase = if (mRingPhase == RingPhase.ROTATING) RingPhase.ABORTED else RingPhase.IDLE
        mRingBaseApps = null
        mRingAppliedSteps = 0
        mRingTracker.reset()
    }

    /** Public (not internal) because ActHome, a Java class, calls it; test-only. */
    @VisibleForTesting
    fun startRingPreviewForTest(steps: Int) {
        beginRingPreview()
        val base = mRingBaseApps ?: return
        mRingAppliedSteps = steps
        mApps = ArrayList(RingRotation.rotateByGroup(base, steps, ::ringGroupKey))
    }

    private fun beginRingPreview() {
        mRingBaseApps = ArrayList(mApps.orEmpty())
        mRingAppliedSteps = 0
        mRingPhase = RingPhase.ROTATING
        mLongPressArmed = false
        mLongPressHandler.removeCallbacks(mLongPressRunnable)
        mFirstEmptyTap = null
        mCurrentTapEligible = false
        mCurrentTapSecond = false
        resetFocusRing()
        parent?.requestDisallowInterceptTouchEvent(true)
        mTouchX = -Float.MAX_VALUE
        mTouchY = -Float.MAX_VALUE
        mSelectIndex = -1
        mRectToSelect = null
        if (mMoving) {
            mMoving = false
            startAnimation(LensAnimation(false))
        }
    }

    private fun updateRingPreview() {
        val base = mRingBaseApps ?: return
        val steps = RingRotation.wholeSteps(mRingTracker.sweepRadians)
        if (steps == mRingAppliedSteps) return
        mRingAppliedSteps = steps
        mApps = ArrayList(RingRotation.rotateByGroup(base, steps, ::ringGroupKey))
        mAccessibilityHelper?.invalidateRoot()
        invalidate()
    }

    /** Hands a finished preview to the host, or restores the base when nothing changed or nobody can confirm. */
    private fun finishRingRotation() {
        val base = mRingBaseApps
        val preview = mApps
        val listener = onRingRotatedListener
        mRingPhase = RingPhase.IDLE
        mRingBaseApps = null
        mRingAppliedSteps = 0
        mRingTracker.reset()
        if (base == null || preview == null || listener == null || sameOrder(base, preview)) {
            if (base != null) mApps = base
            mAccessibilityHelper?.invalidateRoot()
            invalidate()
            return
        }
        submitRingRequest(base, preview, announce = false, listener = listener)
    }

    private fun submitRingRequest(
        base: ArrayList<App>, preview: ArrayList<App>, announce: Boolean, listener: OnRingRotatedListener
    ) {
        val token = ++mRingNextToken
        mRingPending = RingPending(token, mSourceApps?.let(::ArrayList), base, preview, announce)
        listener.onRingRotated(RingRotationRequest(token, lensId, ArrayList(preview)))
    }

    /**
     * The host's answer for [token]. `true`: the order is stored, so it becomes this view's source order and Smart Focus
     * (already frozen by the host) keeps it. `false`: the write failed or lost a race, so the pre-gesture list comes back.
     * Unknown or stale tokens are ignored.
     */
    fun resolveRingCommit(token: Long, committed: Boolean) {
        val pending = mRingPending ?: return
        if (pending.token != token) return
        mRingPending = null
        if (committed) {
            mSourceApps = ArrayList(pending.preview)
            applySmartFocusArrangement(force = true)
            if (pending.announce) announceForAccessibility(context.getString(
                R.string.lens_rotate_announcement, pending.preview.firstOrNull()?.label?.toString().orEmpty()
            ))
        } else {
            mSourceApps = pending.baseSource
            mApps = pending.baseApps
            mAccessibilityHelper?.invalidateRoot()
            invalidate()
        }
    }

    /** TalkBack/host entry: one step (or [steps]) without a gesture. Returns false when nothing would change. */
    internal fun rotateAndCommit(steps: Int): Boolean {
        val listener = onRingRotatedListener ?: return false
        val current = mApps ?: return false
        if (current.size < 2 || mRingPending != null || mRingPhase == RingPhase.ROTATING) return false
        val rotated = ArrayList(RingRotation.rotateByGroup(current, steps, ::ringGroupKey))
        if (sameOrder(current, rotated)) return false
        val base = ArrayList(current)
        mApps = rotated
        mAccessibilityHelper?.invalidateRoot()
        invalidate()
        submitRingRequest(base, rotated, announce = true, listener = listener)
        return true
    }

    // FISH-033: virtual lens centre drift while idle. Deliberately separate from mTouchX/mTouchY: those drive
    // hit-testing, depth of field, hover haptics and the touch ring, none of which tilt may ever trigger.
    private var mTiltX = 0f
    private var mTiltY = 0f
    private var mTiltActive = false
    private var mShowNotificationBadgesThisFrame = false
    private var mRectToSelect: RectF? = RectF(0f, 0f, 0f, 0f)
    private var mMustVibrate = true

    // FISH-017: test seam only. Called with the exact constant right before the haptic is
    // performed. Nulled on detach so the view never keeps a test lambda (and its captures) alive.
    @VisibleForTesting
    internal var onHapticPerformed: ((Int) -> Unit)? = null

    // FISH-020: injectable Vibrator provider for testing; defaults to system service.
    @VisibleForTesting
    internal var vibratorProvider: (() -> Vibrator?)? = null

    private var mSelectIndex = 0
    private var mSourceApps: ArrayList<App>? = null
    private var mApps: ArrayList<App>? = null
    internal val appsForTest: List<App>? get() = mApps

    /** FISH-021: the order actually drawn (after any Smart Focus arrangement). */
    val displayedApps: List<App> get() = mApps.orEmpty()

    private var mSmartFocusApplied = false
    internal val smartFocusAppliedForTest: Boolean get() = mSmartFocusApplied
    private var mSmartFocusCols = -1
    private var mSmartFocusRows = -1
    private var mPackageManager: PackageManager? = null
    private var mAnimationMultiplier = 0.0f
    private var mAnimationHiding = false
    private var mTouchSlop = 0f
    private var mMoving = false
    /** Set by ACTION_CANCEL, cleared by the next ACTION_DOWN: the wind-down animation of a cancelled gesture must not open an app. */
    private var mLaunchSuppressed = false

    // FISH-008 Phase 3: Lens-scoped configuration
    var lensId: String = LensWorkspace.DEFAULT_LENS_ID
        set(value) {
            if (field != value) {
                field = value
                liveDistortionFactor = null
                dropRing()
                mSmartFocusCols = -1
                mSmartFocusRows = -1
                applySmartFocusArrangement(force = true)
                invalidate()
            }
        }

    // FISH-009: Live pinch-to-adjust curvature state and detector
    var gestureState: LensGestureState = LensGestureState.IDLE
        internal set
    var liveDistortionFactor: Float? = null
        internal set
    var onCurvatureAdjustedListener: OnCurvatureAdjustedListener? = null
    private var mScaleGestureDetector: ScaleGestureDetector? = null
    private var mPinchReported = false
    private var mPaintHud: Paint? = null
    private var mPaintHudBackground: Paint? = null
    private val mHudRect = RectF()

    fun commitLiveDistortionFactor() {
        val factor = liveDistortionFactor ?: return
        mUtilSettings?.saveDistortionFactor(lensId, factor)
        mUtilSettings?.clearPendingDistortionFactor(lensId)
        liveDistortionFactor = null
        invalidate()
    }

    fun resetLiveDistortionFactor() {
        if (liveDistortionFactor != null) {
            liveDistortionFactor = null
            invalidate()
        }
        mUtilSettings?.clearPendingDistortionFactor(lensId)
    }

    /** FISH-012: restores a pinch adjustment that was persisted to the pending key but never
     *  resolved (Save/dismiss) before the process died - called by ActHome.bindLensView on every
     *  page bind when UtilSettings.getPendingDistortionFactor(lensId) is non-null. Does not touch
     *  the pending key itself; commitLiveDistortionFactor()/resetLiveDistortionFactor() clear it
     *  the normal way once the user answers again. */
    fun restoreLiveDistortionFactor(value: Float) {
        liveDistortionFactor = value
        invalidate()
    }

    /** FISH-012: persists the just-finished pinch value to the pending key *before* notifying the
     *  listener (which triggers ActHome's confirmation Snackbar) - so a process kill between
     *  gesture-end and the user answering that Snackbar doesn't lose the adjustment silently.
     *  Both call sites below (onScaleEnd, ACTION_UP) previously duplicated this same
     *  mPinchReported-guarded block; centralizing it here also closes that duplication.
     *  Visible for testing: driving a real ScaleGestureDetector span change via synthetic
     *  MotionEvents is impractical/flaky, so LensViewPinchIntegrationTest calls this directly -
     *  same seam shape as setLensStateForTest below. */
    @androidx.annotation.VisibleForTesting
    internal fun reportPinchFinished(finalDistortion: Float) {
        if (mPinchReported) return
        mPinchReported = true
        mUtilSettings?.savePendingDistortionFactor(lensId, finalDistortion)
        onCurvatureAdjustedListener?.onCurvatureAdjusted(finalDistortion, true)
    }

    // UI-022: long-press-and-hold quick actions (info/pin/uninstall). Explicit state guards
    // (mLongPressArmed/mMoving/mSelectIndex), not a bare timer alone: the posted Runnable only
    // acts if the touch never crossed the pan threshold and still sits over an icon by the time
    // it fires, and is cancelled outright the instant a real pan starts (ACTION_MOVE past
    // mTouchSlop) or the touch ends/cancels - so an in-progress pan can never be mistaken for a
    // long-press and a long-press can never fight the existing pan/launch gesture.
    private var mLongPressArmed = false
    private var mLongPressTriggered = false

    // FISH-038b: with 2+ lenses a hold on an icon does not open the menu at the timeout. It stays
    // "pending": moving past touch slop turns it into a system drag, releasing in place opens the menu.
    private var mHoldIndex = -1
    private var mHideLaunchApp: App? = null
    private var mPressed = false
    private var mDragStarted = false

    // FISH-031: shortcut ring shown around a held icon. Loaded off the main thread; the generation
    // counter lets release/cancel/detach/new-touch invalidate an in-flight load so it can never raise
    // a ring late.
    private var mFocusRingShortcuts: List<QuickShortcut> = emptyList()
    private var mFocusRingSlots: List<FocusChipSlot> = emptyList()
    private var mActiveFocusChipIndex = -1
    private var mFocusRingActive = false
    private var mFocusRingGeneration = 0
    private var mFocusRingExecutor: java.util.concurrent.ExecutorService? = null
    private var mFocusRingHeldRect: RectF? = null
    private val mScratchChipRect = RectF()
    private var mPaintFocusChip: Paint? = null
    private var mPaintFocusChipStroke: Paint? = null

    /** Test seams: the shortcut source and the launcher; null in production. */
    internal var shortcutProviderForTest: ((Context, String) -> List<QuickShortcut>)? = null
    internal var shortcutLauncherForTest: ((Context, QuickShortcut, Rect?) -> Boolean)? = null
    /** Test seam: observes a lift-to-open launch (package, activity name) instead of starting the activity; null in production. */
    internal var appLauncherForTest: ((String, String) -> Unit)? = null

    /** True while the owner's callbacks are set; [onDetachedFromWindow] clears them and only the owner's bind sets them again. */
    fun hasOwnerCallbacks(): Boolean = onSearchSwipeDownListener != null && onEdgeSwipeListener != null && onEmptySpaceLongPressListener != null

    internal fun isFocusRingActiveForTest(): Boolean = mFocusRingActive
    internal fun activeFocusChipIndexForTest(): Int = mActiveFocusChipIndex
    internal fun focusRingSlotsForTest(): List<FocusChipSlot> = mFocusRingSlots

    /** FISH-038b: told when a drag begins so the host can show the drop strip. Null means no strip. */
    var onAppDragStartListener: OnAppDragStartListener? = null

    /** Test seam: the one place `startDragAndDrop` is called, so tests can observe or refuse a drag. */
    @androidx.annotation.VisibleForTesting
    internal var dragStarter: (LensView, ClipData, View.DragShadowBuilder, Any) -> Boolean =
        { view, clip, shadow, payload -> view.startDragAndDrop(clip, shadow, payload, 0) }

    /** Test seam: opens the app menu for an index; defaults to the real quick-actions menu. */
    @androidx.annotation.VisibleForTesting
    internal var appOptionsOpener: ((Int) -> Boolean)? = null

    // UI-025: LensView draws every icon on one canvas, so there is no child view to anchor a
    // popup to. A transient 1x1 invisible View is placed in the parent FrameLayout at the pressed
    // icon's resting cell and removed again on dismiss/detach. It uses the BASE rect (the cell the
    // icon returns to), not the live magnified rect, so it does not depend on animation state.
    private var mQuickActionsAnchor: View? = null
    private var mQuickActionsMenu: PopupMenu? = null
    private var mMoveTargetDialog: androidx.appcompat.app.AlertDialog? = null
    private var mIsDetachingFromWindow = false

    @androidx.annotation.VisibleForTesting
    internal val quickActionsAnchorForTest: View? get() = mQuickActionsAnchor

    @androidx.annotation.VisibleForTesting
    internal val quickActionsMenuForTest: PopupMenu? get() = mQuickActionsMenu

    /** Returns the new anchor, or null when this view has no FrameLayout parent or icon bounds. */
    private fun attachQuickActionsAnchor(index: Int): View? {
        removeQuickActionsAnchor()
        val frame = parent as? FrameLayout ?: return null
        val bounds = Rect()
        if (!getAppBounds(index, bounds)) return null
        return PointAnchor.attach(
            frame,
            left + bounds.centerX(),
            top + bounds.bottom,
            FrameLayout.LayoutParams(PointAnchor.SIZE_PX, PointAnchor.SIZE_PX)
        ).also { mQuickActionsAnchor = it }
    }

    private fun removeQuickActionsAnchor() {
        val anchor = mQuickActionsAnchor ?: return
        mQuickActionsAnchor = null
        PointAnchor.remove(anchor, deferUntilParentFinishes = mIsDetachingFromWindow)
    }
    private val mLongPressHandler = Handler(Looper.getMainLooper())
    private val mLongPressRunnable = Runnable {
        if (shouldTriggerLongPress(mLongPressArmed, mMoving, mSelectIndex)) {
            mFirstEmptyTap = null
            mCurrentTapEligible = false
            mLongPressTriggered = true
            if (mGestureReduceMotion != true) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
            // FISH-031: the hold index is always recorded; the shortcut load decides whether a ring
            // is raised or (single lens) the menu opens at once as before.
            mHoldIndex = mSelectIndex
            beginFocusRingLoad(mSelectIndex)
        } else if (onEmptySpaceLongPressListener != null
            && shouldTriggerEmptySpaceLongPress(mLongPressArmed, mMoving, mSelectIndex)
        ) {
            mFirstEmptyTap = null
            mCurrentTapEligible = false
            mLongPressTriggered = true
            if (mGestureReduceMotion != true) {
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
            onEmptySpaceLongPressListener?.onEmptySpaceLongPress(mTouchDownX, mTouchDownY)
        }
    }

    /** See [OnEmptySpaceLongPressListener]. Null (the default) keeps the pre-Phase-3 no-op. */
    var onEmptySpaceLongPressListener: OnEmptySpaceLongPressListener? = null

    // FISH-016: pull-down search. Classified from the fixed ACTION_DOWN point (not the moving
    // mTouchX/Y, which tracks the finger), and deliberately never reads Clean mode, so the
    // gesture cannot behave differently between modes.
    var onSearchSwipeDownListener: OnSearchSwipeDownListener? = null
    /** FISH-025: edge-swipe listener invoked when a side edge gesture triggers lens switching. */
    var onEdgeSwipeListener: OnEdgeSwipeListener? = null

    /** FISH-038: see [OnAppMovedToLensListener]. Null (the default) means no Undo is offered. */
    var onAppMovedToLensListener: OnAppMovedToLensListener? = null

    /** FISH-038: "Move to lens" only makes sense while at least one other lens exists. Set by the host. */
    private var mHasOtherLenses = false

    fun setHasOtherLenses(hasOtherLenses: Boolean) {
        mHasOtherLenses = hasOtherLenses
    }
    private var mTouchDownX = 0f
    private var mTouchDownY = 0f
    // PERF-005: lấy mẫu reduced-motion ở ACTION_DOWN, không đọc lại mỗi MotionEvent.
    private var mGestureReduceMotion: Boolean? = null
    private var mSearchSwipeStartedInActivationZone = false
    private var mSearchSwipeTriggered = false
    private var mEdgeSwipeTriggered = false

    private fun resetSearchSwipeState() {
        mSearchSwipeStartedInActivationZone = false
        mSearchSwipeTriggered = false
        mEdgeSwipeTriggered = false
    }
    private var mUtilSettings: UtilSettings? = null
    // UI-019: system-bar avoidance is now owned by ActHome.applyHomeColumnInsets (margins on this
    // view's own layout params), not here - this used to also carve out systemBars/displayCutout
    // internally via its own OnApplyWindowInsetsListener, double-reserving the same space and
    // firing invalidate() on every insets dispatch (visible top/bottom gaps and flicker).
    private val mInsets = Rect(0, 0, 0, 0)

    // PERF-002: de-dupes concurrent reload requests for the same evicted icon - onDraw runs
    // every frame, so without this the same cache miss would spawn a new coroutine per frame.
    private val mIconReloadsInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    // An app whose icon cannot be loaded would otherwise start a new IO decode on every frame of a pan;
    // setApps clears this so the next list refresh gets one more attempt.
    private val mIconReloadsFailed = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    internal var iconReloadAttemptsForTest = 0
    internal val iconReloadFailuresForTest get() = mIconReloadsFailed.size

    // PERF-001: grid geometry and each cell's base rect are cached in LensGridCache (unit-tested
    // on its own in LensGridCacheTest) since they don't depend on touch position; mScratchRect is
    // reused for the per-cell fisheye shift/scale math so that no longer allocates a RectF per
    // cell per frame either.
    private val mGridCache = LensGridCache()
    private val mScratchRect = RectF()
    private val mScratchIconSourceRect = Rect()

    // FISH-007: depth-of-field. The user toggle (UtilSettings.KEY_DEPTH_OF_FIELD, off by default)
    // and reduced-motion are sampled once per lens show/hide (LensAnimation), never per frame.
    // The @VisibleForTesting fields expose the last frame's decision to tests.
    private var mReduceMotion = false
    private val mDofLayers: DepthOfFieldLayers? =
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            DepthOfFieldLayers(resources.displayMetrics.density)
        } else {
            null
        }
    @androidx.annotation.VisibleForTesting
    internal var depthOfFieldEnabled = UtilSettings.DEFAULT_DEPTH_OF_FIELD
    /** FISH-034: sampled once per lens show/hide in LensAnimation, never per frame. */
    @androidx.annotation.VisibleForTesting
    internal var lensVignetteEnabled = UtilSettings.DEFAULT_LENS_VIGNETTE

    /** FISH-039: sampled in LensAnimation.init (live touch) and in toggleFocusLockAt (a pin has no animation). */
    @androidx.annotation.VisibleForTesting
    internal var focusPeakingEnabled = UtilSettings.DEFAULT_FOCUS_PEAKING

    /** FISH-040: sampled once per lens show in LensAnimation.init (live touch only), never per frame. */
    @androidx.annotation.VisibleForTesting
    internal var chromaticAberrationEnabled = UtilSettings.DEFAULT_CHROMATIC_ABERRATION
    private var mPaintChromaRed: Paint? = null
    private var mPaintChromaBlue: Paint? = null
    private val mChromaTop = ChromaticAberration.TopFarthest(ChromaticAberration.MAX_ICONS)
    private val mChromaRects = Array(ChromaticAberration.MAX_ICONS) { RectF() }
    private val mChromaDistances = FloatArray(ChromaticAberration.MAX_ICONS)
    private val mChromaAlphas = IntArray(ChromaticAberration.MAX_ICONS)
    private val mChromaDirection = FloatArray(2)
    private val mScratchChromaRect = RectF()
    private var mChromaOffsetPx = 0f
    private var mChromaDrawn = 0
    private var mChromaLastAlpha = 0
    private val mChromaDrawnIndices = IntArray(ChromaticAberration.MAX_ICONS)

    /** FISH-042 rev2: sharp-cluster size tracker, allocated once, resized outside the draw loop, reset per gesture. */
    private val mClusterTracker = SharpCluster.Tracker(0)
    private var mBoundaryHapticFired = false

    /** FISH-041: sampled once per lens show in LensAnimation.init (live touch only), never per frame. */
    @androidx.annotation.VisibleForTesting
    internal var lensInertiaEnabled = UtilSettings.DEFAULT_LENS_INERTIA
    private var mVisualX = -Float.MAX_VALUE
    private var mVisualY = -Float.MAX_VALUE
    private var mInertiaLastFrameNanos = 0L
    private var mInertiaActive = false
    private var mInertiaTestPanning: Boolean? = null
    private val mSelectRect = RectF()
    private var mOpticX = -Float.MAX_VALUE
    private var mOpticY = -Float.MAX_VALUE

    /** FISH-044: focus snap-to-icon. Sampled once per lens show in LensAnimation.init (live touch only). */
    @androidx.annotation.VisibleForTesting
    internal var focusSnapEnabled = UtilSettings.DEFAULT_FOCUS_SNAP
    private val mSnapTracker = FocusSnap.Tracker()
    private val mSnapPull = FloatArray(2)
    private var mSnapTestPanning: Boolean? = null
    private var mSnapTestSpeedDpPerS: Float? = null

    /** FISH-048: a dot on recently opened apps while dragging is opt-in. */
    @androidx.annotation.VisibleForTesting
    internal var recentDotsEnabled = UtilSettings.DEFAULT_RECENT_DOTS
    private var mPaintRecentDot: Paint? = null
    private var mRecentDotCells = BooleanArray(0)
    private var mRecentDotsDrawn = 0
    @androidx.annotation.VisibleForTesting
    internal val recentDotsDrawnForTest: Int get() = mRecentDotsDrawn

    /** FISH-047: faint labels for the icons beside the selected one are opt-in. */
    @androidx.annotation.VisibleForTesting
    internal var neighbourLabelsEnabled = UtilSettings.DEFAULT_NEIGHBOUR_LABELS
    private val mNeighbourScratch = IntArray(NeighbourLabels.MAX_NEIGHBOURS)
    private var mNeighbourLabelsDrawn = 0
    @androidx.annotation.VisibleForTesting
    internal val neighbourLabelsDrawnForTest: Int get() = mNeighbourLabelsDrawn

    /** FISH-046: hover magnify is opt-in. */
    @androidx.annotation.VisibleForTesting
    internal var hoverMagnifyEnabled = UtilSettings.DEFAULT_FOCUS_MAGNIFY
    private val mHoverMagnifyTracker = HoverMagnify.Tracker()
    private val mMagnifyRect = RectF()
    private val mHaloRectForTest = RectF()
    @androidx.annotation.VisibleForTesting
    internal fun haloRectForTest(): RectF = RectF(mHaloRectForTest)
    private var mHoverMagnifyTestPanning: Boolean? = null
    private var mHoverMagnifyTestIndex: Int? = null
    private var mHoverMagnifyTestSpeed: Float? = null
    private var mHoverMagnifyTestNow: Long? = null
    private var mHoverMagnifyNow: Long = 0L
    private var mHoverMagnifyScaleForTest = FloatArray(0)
    private var mMagnifiedIconDrawn = 0
    @androidx.annotation.VisibleForTesting
    internal val magnifiedIconDrawnForTest: Int get() = mMagnifiedIconDrawn
    @androidx.annotation.VisibleForTesting
    internal fun hoverMagnifyScaleForTest(index: Int): Float = mHoverMagnifyScaleForTest.getOrElse(index) { 1f }

    @androidx.annotation.VisibleForTesting
    internal fun setHoverMagnifyStateForTest(enabled: Boolean, panning: Boolean, selectedIndex: Int, speedDpPerS: Float, nowMs: Long) {
        hoverMagnifyEnabled = enabled
        mHoverMagnifyTestPanning = panning
        mHoverMagnifyTestIndex = selectedIndex
        mHoverMagnifyTestSpeed = speedDpPerS
        mHoverMagnifyTestNow = nowMs
    }

    /** Icons fringed in the last frame. */
    @androidx.annotation.VisibleForTesting
    internal val chromaIconsForTest: Int get() = mChromaDrawn

    /** Cell indices fringed in the last frame (a copy, [chromaIconsForTest] long). */
    @androidx.annotation.VisibleForTesting
    internal val chromaIndicesForTest: IntArray get() = mChromaDrawnIndices.copyOf(mChromaDrawn)

    /** Largest offset (px) used in the last frame; 0 when no icon was fringed. */
    @androidx.annotation.VisibleForTesting
    internal val chromaOffsetPxForTest: Float get() = if (mChromaDrawn > 0) mChromaOffsetPx else 0f

    /** Alpha of the fringes in the last frame; 0 when none. */
    @androidx.annotation.VisibleForTesting
    internal val chromaAlphaForTest: Int get() = if (mChromaDrawn > 0) mChromaLastAlpha else 0
    private var mPaintFocusPeaking: Paint? = null
    private var mFocusPeakingPaddingPx = 0f
    private var mFocusPeakingRings = 0
    private var mFocusPeakingAlpha = 0
    private var mFocusPeakingRinged = BooleanArray(0)

    /** Rings drawn in the last frame. */
    @androidx.annotation.VisibleForTesting
    internal val focusPeakingRingsForTest: Int get() = mFocusPeakingRings

    /** Alpha the rings used in the last frame; 0 when none were drawn. */
    @androidx.annotation.VisibleForTesting
    internal val focusPeakingAlphaForTest: Int get() = mFocusPeakingAlpha

    /** One slot per cell: true when that cell was outlined in the last frame. */
    @androidx.annotation.VisibleForTesting
    internal val focusPeakingRingedForTest: BooleanArray get() = mFocusPeakingRinged

    @androidx.annotation.VisibleForTesting
    internal fun focusPeakingStrokePxForTest(): Float = mPaintFocusPeaking?.strokeWidth ?: 0f
    @androidx.annotation.VisibleForTesting
    internal var dofLastMode = DepthOfField.Mode.OFF
    @androidx.annotation.VisibleForTesting
    internal var dofLastTransition = 0f
    @androidx.annotation.VisibleForTesting
    internal val dofBandCounts = IntArray(DepthOfField.BLUR_BAND_COUNT + 1)

    /**
     * FISH-033: offset (px) of the idle lens centre from the grid centre; main thread. Ignored while a finger
     * is down, so the finger always wins. Cleared on detach and export by [resetTouchState].
     */
    fun setTiltOffset(x: Float, y: Float) {
        if (!x.isFinite() || !y.isFinite()) return
        mTiltX = x
        mTiltY = y
        mTiltActive = true
        invalidate()
    }

    fun clearTiltOffset() {
        if (!mTiltActive) return
        mTiltActive = false
        mTiltX = 0f
        mTiltY = 0f
        invalidate()
    }

    /** Puts the lens in a given drag state without driving the (unattached-view-unfriendly) Animation. */
    @androidx.annotation.VisibleForTesting
    internal fun setLensStateForTest(touchX: Float, touchY: Float, animationMultiplier: Float, reduceMotion: Boolean) {
        mTouchX = touchX
        mTouchY = touchY
        mAnimationMultiplier = animationMultiplier
        mReduceMotion = reduceMotion
    }

    /** FISH-041: puts the inertia state in a given shape (setting, pan flag, lagged centre) without driving the Animation. */
    @androidx.annotation.VisibleForTesting
    internal fun setInertiaStateForTest(enabled: Boolean, panning: Boolean, visualX: Float, visualY: Float) {
        lensInertiaEnabled = enabled
        mInertiaTestPanning = panning
        mVisualX = visualX
        mVisualY = visualY
        mInertiaLastFrameNanos = 0L
        mInertiaActive = enabled && panning
    }

    @androidx.annotation.VisibleForTesting
    internal val boundaryHapticFiredForTest: Boolean get() = mBoundaryHapticFired

    /** FISH-042 rev2: number of icons in the sharp cluster as of the last frame. */
    @androidx.annotation.VisibleForTesting
    internal val sharpClusterSizeForTest: Int get() = mClusterTracker.count

    @androidx.annotation.VisibleForTesting
    internal fun visualCentreForTest(): Pair<Float, Float> = Pair(mVisualX, mVisualY)

    /** FISH-044: the centre the optical effects used in the last frame (finger, lagged, or snapped). */
    @androidx.annotation.VisibleForTesting
    internal fun opticalCentreForTest(): Pair<Float, Float> = Pair(mOpticX, mOpticY)

    @androidx.annotation.VisibleForTesting
    internal fun baseRectsForTest(): Array<RectF> = Array(mGridCache.baseRects.size) { RectF(mGridCache.baseRects[it]) }

    /** FISH-044: forces the setting, the pan flag and the finger speed without driving real events. */
    @androidx.annotation.VisibleForTesting
    internal fun setSnapStateForTest(enabled: Boolean, panning: Boolean, speedDpPerS: Float) {
        focusSnapEnabled = enabled
        mSnapTestPanning = panning
        mSnapTestSpeedDpPerS = speedDpPerS
    }

    /** FISH-EXPORT: called by PolaroidExportHelper.exportAsync right before it draws this view
     *  into an offscreen bitmap, so a live touch/pinch never bakes distortion or the pinch HUD
     *  (drawPinchHud, gated on gestureState) into the exported snapshot. Deliberately narrower
     *  than setLensStateForTest above (that one also drives animation/reduceMotion state for a
     *  different testing purpose this export path has no reason to touch). */
    internal fun resetToIdleForExport() {
        resetTouchState()
    }

    /** BUG-019: a ViewPager2 page detach must not leave stale touch/selection/gesture state behind
     *  for the next attach of this SAME instance (pager recycles rather than recreating views) —
     *  otherwise a re-attached page can redraw mid-gesture or with a stale selected cell highlighted. */
    private fun resetTouchState() {
        cancelRingRotation()
        clearFocusLock()
        mTouchX = -Float.MAX_VALUE
        mTouchY = -Float.MAX_VALUE
        mTiltActive = false
        mTiltX = 0f
        mTiltY = 0f
        resetLensInertia()
        clearRecentDotCells()
        mClusterTracker.reset()
        resetFocusSnap()
        gestureState = LensGestureState.IDLE
        mSelectIndex = -1
        mRectToSelect = null
        mMoving = false
        mLongPressArmed = false
        mMustVibrate = true
        mGestureReduceMotion = null
    }

    @androidx.annotation.VisibleForTesting
    internal val selectedIndexForTest: Int get() = mSelectIndex

    @androidx.annotation.VisibleForTesting
    internal fun selectedRectForTest(): RectF? = mRectToSelect?.let { RectF(it) }

    @androidx.annotation.VisibleForTesting
    internal fun touchCoordinatesForTest(): Pair<Float, Float> = Pair(mTouchX, mTouchY)

    private var mDrawType: DrawType? = null

    /** FISH-027: last frame's warped icon rects, for tests only. Reused across frames, no per-frame allocation. */
    private var mDrawnRectsForTest: Array<RectF> = emptyArray()

    @androidx.annotation.VisibleForTesting
    internal fun drawnRectsForTest(): List<RectF> = mDrawnRectsForTest.map { RectF(it) }
    fun setDrawType(drawType: DrawType?) {
        mDrawType = drawType
        invalidate()
    }

    constructor(context: Context?) : super(context) {
        init()
    }

    constructor(context: Context?, attrs: AttributeSet?) : super(context, attrs) {
        init()
    }

    constructor(context: Context?, attrs: AttributeSet?, defStyle: Int) : super(
        context, attrs, defStyle
    ) {
        init()
    }

    // A11Y-001: Virtual view accessibility helper for TalkBack and D-pad/keyboard navigation
    private var mAccessibilityHelper: LensAccessibilityHelper? = null

    @androidx.annotation.VisibleForTesting
    internal fun getAccessibilityHelper(): LensAccessibilityHelper? = mAccessibilityHelper

    fun setApps(apps: ArrayList<App>?) {
        dropRing()
        // A hold is an index into the old list; keep it and a drag or menu would act on whatever app now sits there.
        mHoldIndex = -1
        mIconReloadsFailed.clear()
        resetFocusRing()
        mSourceApps = apps?.let(::ArrayList)
        applySmartFocusArrangement(force = true)
    }

    fun refreshSmartFocus() {
        if (mRingPhase == RingPhase.ROTATING) return
        applySmartFocusArrangement(force = true)
    }

    private fun applySmartFocusArrangement(force: Boolean = false) {
        if (!force && (mRingPhase == RingPhase.ROTATING || mRingPending != null)) return
        val source = mSourceApps ?: arrayListOf()
        val grid = mGridCache.grid
        val cols = grid?.itemCountHorizontal ?: -1
        val rows = grid?.itemCountVertical ?: -1
        if (!force && cols == mSmartFocusCols && rows == mSmartFocusRows) return

        mSmartFocusCols = cols
        mSmartFocusRows = rows
        val enabled = mUtilSettings?.isSmartFocusBias(lensId)
            ?: UtilSettings.DEFAULT_SMART_FOCUS_BIAS
        val frozen = mUtilSettings?.isLensFrozen(lensId) == true
        mSmartFocusApplied = shouldArrangeBySmartFocus(enabled, frozen, cols, rows)
        mApps = if (mSmartFocusApplied) {
            SmartFocusArranger.arrange(source, cols, rows, smartFocusEnabled = true)
        } else {
            ArrayList(source)
        }
        mAccessibilityHelper?.invalidateRoot()
        invalidate()
    }

    fun setPackageManager(packageManager: PackageManager?) {
        mPackageManager = packageManager
    }

    /** Index of the app whose resting cell contains the point, or -1 for empty space. */
    private fun iconIndexAt(x: Float, y: Float): Int {
        val rects = mGridCache.baseRects
        val count = minOf(rects.size, mApps?.size ?: 0)
        for (i in 0 until count) if (rects[i].contains(x, y)) return i
        return -1
    }

    fun getAppBounds(index: Int, outRect: Rect): Boolean {
        val baseRects = mGridCache.baseRects
        if (index in baseRects.indices) {
            val r = baseRects[index]
            outRect.set(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
            return true
        }
        return false
    }

    fun launchAppAtIndex(index: Int) {
        val list = mApps ?: return
        if (index in list.indices && mPackageManager != null) {
            val app = list[index]
            val bounds = Rect()
            getAppBounds(index, bounds)
            UtilApp.launchComponent(
                context,
                app.packageName.toString(),
                app.label.toString(),
                app.name.toString(),
                this,
                bounds,
                app.userId
            )
        }
    }

    /**
     * UI-022: shared quick-actions entry point for BOTH the touch long-press gesture and the
     * accessibility (TalkBack) long-click path (`LensAccessibilityHelper.onAppLongClicked`) -
     * one path, so a non-gesture accessible route always reaches the exact same actions a
     * touch long-press does (this project's A11Y-001 standard).
     */
    fun showAppOptionsAtIndex(index: Int): Boolean {
        appOptionsOpener?.let { return it(index) }
        val list = mApps ?: return false
        if (index !in list.indices) return false
        return showQuickActionsMenu(list[index], index)
    }

    /**
     * UI-022: reuses the exact same menu resource, intents and organization persistence
     * `SearchResultAdapter`'s row long-press already established (SEARCH-003) - no new intent
     * construction or pin logic duplicated a third time. The whole construct-inflate-show
     * sequence is one try/catch, not just `.show()`: a stray long-press firing while this
     * view's context can't resolve the popup's theme (e.g. mid-detach, or - found live while
     * testing this very story - a non-Activity context with no Material3 theme applied) must
     * degrade to "no menu appears" rather than crash the app.
     *
     * UI-025: anchored at the pressed icon's cell via [attachQuickActionsAnchor]; falls back to
     * `this` + [Gravity.CENTER] when no anchor can be made (unattached view, non-FrameLayout parent).
     */
    private fun showQuickActionsMenu(app: App, index: Int): Boolean {
        return try {
            // A previous menu's dismiss listener removes the previous anchor; dismiss it first so
            // that listener can never remove the anchor created for this press.
            mQuickActionsMenu?.dismiss()
            val anchor = attachQuickActionsAnchor(index)
            val wrapper = ContextThemeWrapper(context, R.style.PopupMenuTheme)
            val popupMenu = PopupMenu(
                wrapper,
                anchor ?: this,
                if (anchor != null) Gravity.NO_GRAVITY else Gravity.CENTER
            )
            popupMenu.inflate(R.menu.menu_search_result)
            popupMenu.menu.findItem(R.id.menuItemUnpin).isVisible = app.pinnedZone != PinnedZone.NONE
            UtilApp.hidePackageActionsForOtherUsers(popupMenu.menu, app)
            popupMenu.menu.findItem(R.id.menuItemHideFromLens).isVisible = true
            popupMenu.menu.findItem(R.id.menuItemMoveToLens).isVisible = mHasOtherLenses
            popupMenu.menu.findItem(R.id.menuItemRemoveFromLens).isVisible =
                shouldOfferRemoveFromLens(mUtilSettings?.getLensAppScope(lensId))
            popupMenu.setForceShowIcon(true)
            popupMenu.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.menuItemElementAppInfo -> {
                        startQuickActionIntent(UtilApp.appInfoIntent(app.packageName.toString()))
                        true
                    }
                    R.id.menuItemElementUninstall -> {
                        startQuickActionIntent(UtilApp.uninstallIntent(app.packageName.toString()))
                        true
                    }
                    R.id.menuItemPinStart -> {
                        pinQuickAction(app, PinnedZone.START)
                        true
                    }
                    R.id.menuItemPinEnd -> {
                        pinQuickAction(app, PinnedZone.END)
                        true
                    }
                    R.id.menuItemUnpin -> {
                        pinQuickAction(app, PinnedZone.NONE)
                        true
                    }
                    R.id.menuItemRemoveFromLens -> {
                        removeFromLens(app)
                        true
                    }
                    R.id.menuItemHideFromLens -> {
                        hideFromLens(app)
                        true
                    }
                    R.id.menuItemMoveToLens -> {
                        chooseMoveTarget(app)
                        true
                    }
                    else -> false
                }
            }
            popupMenu.setOnDismissListener {
                if (mQuickActionsMenu === popupMenu) {
                    removeQuickActionsAnchor()
                    mQuickActionsMenu = null
                }
            }
            mQuickActionsMenu = popupMenu
            popupMenu.show()
            true
        } catch (_: Exception) {
            removeQuickActionsAnchor()
            mQuickActionsMenu = null
            false
        }
    }

    private fun startQuickActionIntent(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, R.string.error_app_not_found, Toast.LENGTH_SHORT).show()
        }
    }

    /** FISH-021: only reachable on a SELECTED lens, so no "all apps" set is needed to subtract from. */
    private fun removeFromLens(app: App) {
        val settings = mUtilSettings ?: return
        LensAppScopeEditor(settings).remove(lensId, setOf(LensAppScope.identifierOf(app)), emptySet())
    }

    /** FISH-038: asks which lens to move [app] to; the current lens is never offered. */
    private fun chooseMoveTarget(app: App) {
        LensWorkspace.loadAll { lenses ->
            val targets = moveTargets(lenses, lensId)
            if (targets.isEmpty() || !isAttachedToWindow) return@loadAll
            mMoveTargetDialog?.dismiss()
            mMoveTargetDialog = com.mckimquyen.ui.dialog.LensDialogs.singleChoice(
                context, R.string.move_to_lens_title, targets.map { it.name },
                { which -> moveAppToLens(app, targets[which].id, targets[which].name) }, null
            ).also { it.show() }
        }
    }

    /**
     * FISH-031: asks for the held app's shortcuts off the main thread. The result is applied only if
     * this load is still the current one (no release/cancel/detach/new touch since). With no ring the
     * old behaviour stands: a single lens opens the app menu now; with other lenses the menu opens on
     * release.
     */
    private fun beginFocusRingLoad(index: Int) {
        val app = mApps?.getOrNull(index)
        if (app == null) {
            if (LensDragPolicy.shouldOpenMenuOnTimeout(mHasOtherLenses)) showAppOptionsAtIndex(index)
            return
        }
        val packageName = app.packageName.toString()
        val generation = ++mFocusRingGeneration
        val executor = mFocusRingExecutor
            ?: java.util.concurrent.Executors.newSingleThreadExecutor().also { mFocusRingExecutor = it }
        executor.execute {
            // The shortcut query and startShortcut name the package for the personal user only; a work row has no ring.
            val shortcuts = if (!UtilApp.canUsePackageActions(app)) {
                emptyList()
            } else try {
                shortcutProviderForTest?.invoke(context, packageName)
                    ?: AppShortcutsProvider.shortcutsFor(context, packageName)
            } catch (e: Exception) {
                emptyList()
            }
            // Handler, not View.post: a view that is not attached yet only queues View.post until attach, so
            // the pre-FISH-031 "menu right after the hold" would never fire there. A real detach is guarded by
            // the generation (resetFocusRing runs on detach) and mIsDetachingFromWindow.
            mLongPressHandler.post {
                if (generation != mFocusRingGeneration || !mLongPressTriggered || mIsDetachingFromWindow) return@post
                val clean = mUtilSettings?.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE) == true
                if (FocusRingPolicy.shouldShowRing(clean, shortcuts.size)) {
                    raiseFocusRing(index, shortcuts)
                } else if (LensDragPolicy.shouldOpenMenuOnTimeout(mHasOtherLenses)) {
                    showAppOptionsAtIndex(index)
                }
            }
        }
    }

    private fun raiseFocusRing(index: Int, shortcuts: List<QuickShortcut>) {
        val held = mGridCache.baseRects.getOrNull(index) ?: return
        val reduce = mGestureReduceMotion == true
        val scale = if (FocusRingPolicy.shouldSuppressExtraScale(reduce)) 1f else FocusRingLayout.EXTRA_MAGNIFICATION
        // The held icon is drawn where the lens put it; fall back to its base cell if the lens is idle.
        val source = mRectToSelect?.takeIf { it.width() > 0f } ?: held
        val half = source.width() / 2f * scale
        mFocusRingHeldRect = RectF(source.centerX() - half, source.centerY() - half, source.centerX() + half, source.centerY() + half)
        mFocusRingShortcuts = shortcuts
        mFocusRingSlots = FocusRingLayout.computeSlots(
            source.centerX(), source.centerY(), half, shortcuts.size,
            resources.getDimension(R.dimen.focus_ring_chip_radius),
            resources.getDimension(R.dimen.focus_ring_gap),
            width.toFloat(), height.toFloat()
        )
        mActiveFocusChipIndex = -1
        mFocusRingActive = true
        invalidate()
    }

    private fun runFocusRingShortcut(shortcut: QuickShortcut, rect: RectF?) {
        val bounds = rect?.let { Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) }
        val started = shortcutLauncherForTest?.invoke(context, shortcut, bounds)
            ?: AppShortcutsProvider.startShortcut(context, shortcut, bounds)
        if (!started) Toast.makeText(context, R.string.error_app_not_found, Toast.LENGTH_SHORT).show()
    }

    /** Drops the ring and invalidates any in-flight load. Safe to call at any time. */
    private fun resetFocusRing() {
        mFocusRingGeneration++
        mFocusRingActive = false
        mFocusRingShortcuts = emptyList()
        mFocusRingSlots = emptyList()
        mActiveFocusChipIndex = -1
        mFocusRingHeldRect = null
    }

    private fun drawFocusRing(canvas: Canvas) {
        if (!mFocusRingActive) return
        val chipPaint = mPaintFocusChip ?: Paint(Paint.ANTI_ALIAS_FLAG).also { mPaintFocusChip = it }
        val strokePaint = mPaintFocusChipStroke ?: Paint(Paint.ANTI_ALIAS_FLAG).also {
            it.style = Paint.Style.STROKE
            it.strokeWidth = resources.getDimension(R.dimen.focus_ring_chip_stroke)
            mPaintFocusChipStroke = it
        }
        strokePaint.color = mUtilSettings?.highlightColorInt() ?: Color.WHITE
        mFocusRingHeldRect?.let { held ->
            canvas.drawCircle(held.centerX(), held.centerY(), held.width() / 2f + resources.getDimension(R.dimen.padding_focus_halo), strokePaint)
        }
        for (slot in mFocusRingSlots) {
            val active = slot.index == mActiveFocusChipIndex
            chipPaint.color = ContextCompat.getColor(
                context, if (active) R.color.focus_ring_chip_bg_active else R.color.focus_ring_chip_bg
            )
            mScratchChipRect.set(slot.rect)
            val r = mScratchChipRect.width() / 2f
            canvas.drawCircle(mScratchChipRect.centerX(), mScratchChipRect.centerY(), r, chipPaint)
            canvas.drawCircle(mScratchChipRect.centerX(), mScratchChipRect.centerY(), r, strokePaint)
            val icon = mFocusRingShortcuts.getOrNull(slot.index)?.icon
            if (icon != null) {
                val inset = (r * CHIP_ICON_INSET_FRACTION).toInt()
                icon.setBounds(
                    (mScratchChipRect.left).toInt() + inset, (mScratchChipRect.top).toInt() + inset,
                    (mScratchChipRect.right).toInt() - inset, (mScratchChipRect.bottom).toInt() - inset
                )
                icon.draw(canvas)
            }
        }
    }

    /**
     * FISH-038b: a held icon that moved past touch slop becomes a system drag. The system then owns
     * the touch stream, so the pager, pan, pinch and edge-swipe cannot compete with it. If the system
     * refuses, the hold falls back to the menu so it never silently does nothing.
     */
    private fun maybeStartDrag(dx: Float, dy: Float) {
        val index = mHoldIndex
        val list = mApps ?: return
        if (mDragStarted || index !in list.indices) return
        if (!LensDragPolicy.shouldStartDrag(true, mHasOtherLenses, exceedsTouchSlop(dx, dy, mTouchSlop))) return
        // FISH-031: a finger on a chip is choosing it, not dragging the app away.
        if (!FocusRingPolicy.shouldAllowDragStart(mHasOtherLenses, mActiveFocusChipIndex, true)) return
        val app = list[index]
        val payload = LensDragPayload(this, app, lensId)
        val clip = ClipData.newPlainText(app.label, LensAppScope.identifierOf(app))
        // Drop targets must exist before the system dispatches ACTION_DRAG_STARTED.
        onAppDragStartListener?.onDragStarted(payload)
        val started = dragStarter(this, clip, DragShadowBuilder(this, index), payload)
        if (started) {
            mDragStarted = true
        } else {
            onAppDragStartListener?.onDragCancelled()
            mHoldIndex = -1
            showAppOptionsAtIndex(index)
        }
    }

    /** Draws the held icon's cached bitmap under the finger; nothing if the icon is not cached yet. */
    private class DragShadowBuilder(view: LensView, private val index: Int) : View.DragShadowBuilder(view) {
        private val bitmap: Bitmap? = view.mApps?.getOrNull(index)?.let {
            com.mckimquyen.app.RAppsSingleton.instance.getAppIcon(it.iconCacheKey)?.takeIf { b -> !b.isRecycled }
        }
        private val size = view.mGridCache.baseRects.getOrNull(index)?.let { it.width().toInt() } ?: 0

        override fun onProvideShadowMetrics(outShadowSize: Point, outShadowTouchPoint: Point) {
            val edge = size.coerceAtLeast(MIN_SHADOW_PX)
            outShadowSize.set(edge, edge)
            outShadowTouchPoint.set(edge / 2, edge / 2)
        }

        override fun onDrawShadow(canvas: Canvas) {
            val icon = bitmap ?: return
            val edge = size.coerceAtLeast(MIN_SHADOW_PX)
            canvas.drawBitmap(icon, null, Rect(0, 0, edge, edge), null)
        }

        private companion object {
            const val MIN_SHADOW_PX = 96
        }
    }

    /** FISH-038b: the drop target calls this on the source view; same write and Undo as the menu path. */
    fun moveAppToLensFromDrop(app: App, targetLensId: String, targetName: String) =
        moveAppToLens(app, targetLensId, targetName)

    private fun moveAppToLens(app: App, targetLensId: String, targetName: String) {
        val settings = mUtilSettings ?: return
        val applier = LensMoveApplier(settings)
        val result = applier.move(LensAppScope.identifierOf(app), lensId, targetLensId) ?: return
        onAppMovedToLensListener?.onAppMoved(targetName) { applier.undo(result) }
    }

    @androidx.annotation.VisibleForTesting
    internal fun moveAppToLensForTest(app: App, targetLensId: String, targetName: String) =
        moveAppToLens(app, targetLensId, targetName)

    @androidx.annotation.VisibleForTesting
    internal fun moveTargetsForTest(lenses: List<LensWorkspace>) = moveTargets(lenses, lensId)

    private fun hideFromLens(app: App) {
        val settings = mUtilSettings ?: return
        settings.saveLensHiddenAppIds(lensId, settings.getLensHiddenAppIds(lensId) + LensAppScope.identifierOf(app))
        com.mckimquyen.services.AppEventManager.notifyLensScopeChanged(lensId)
    }

    private fun pinQuickAction(app: App, zone: PinnedZone) {
        AppPersistent.setOrganization(
            app.packageName.toString(),
            app.name.toString(),
            app.isFavorite,
            app.folderName,
            zone,
            app.lensId,
            app.userId
        )
        context.sendBroadcast(Intent(context, BroadcastReceivers.AppsEditedReceiver::class.java))
        Toast.makeText(context, R.string.organization_saved, Toast.LENGTH_SHORT).show()
    }

    override fun dispatchHoverEvent(event: MotionEvent): Boolean {
        if (mAccessibilityHelper?.dispatchHoverEvent(event) == true) {
            return true
        }
        return super.dispatchHoverEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (mAccessibilityHelper?.dispatchKeyEvent(event) == true) {
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        mAccessibilityHelper?.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
    }

    /**
     * FEAT-004: Recalculate grid geometry and accessibility bounds on view resize
     * (e.g. orientation rotation, multi-window split-screen, foldable folding/unfolding).
     */
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw || h != oldh) {
            mGridCache.clear()
            // A new width lays the grid out again (rotation, fold, split screen), so the pinned point is another place, possibly off screen.
            if (mFocusLockPinned && (w != oldw || mFocusLockY >= h)) clearFocusLock()
            mAccessibilityHelper?.invalidateRoot()
            invalidate()
        }
    }

    /** A11Y-003: one pinch-equivalent step; ends like a finished pinch so the Save/dismiss confirmation still follows. */
    private fun adjustCurvatureStep(increase: Boolean): Boolean {
        val current = liveDistortionFactor
            ?: mUtilSettings?.getDistortionFactor(lensId)
            ?: UtilSettings.DEFAULT_DISTORTION_FACTOR
        val next = calculatePinchDistortion(current, if (increase) CURVATURE_STEP else 1f / CURVATURE_STEP)
        if (next == current) return false
        liveDistortionFactor = next
        invalidate()
        mPinchReported = false
        reportPinchFinished(next)
        return true
    }

    private fun installAccessibilityHelper() {
        mAccessibilityHelper = LensAccessibilityHelper(
            host = this,
            appProvider = { mApps },
            rectProvider = { index, outRect -> getAppBounds(index, outRect) },
            onAppClicked = { index -> launchAppAtIndex(index) },
            onAppLongClicked = { index -> showAppOptionsAtIndex(index) },
            onAppHidden = { index -> mApps?.getOrNull(index)?.let(::hideFromLens) },
            onAppMoveRequested = { index -> mApps?.getOrNull(index)?.let(::chooseMoveTarget) },
            moveAvailableProvider = { mHasOtherLenses },
            focusLockPinnedProvider = { mFocusLockPinned },
            onFocusLockToggle = { toggleFocusLockAt(width / 2f, height / 2f) },
            // FISH-035: same confirmed-commit path as the gesture; needs no pin.
            onRotateOrder = { steps -> rotateAndCommit(steps) },
            // A11Y-003: the same listeners the touch gestures use, so a screen reader reaches identical behaviour.
            onOpenSearch = { onSearchSwipeDownListener?.let { it.onSearchSwipeDown(); true } == true },
            onSwitchLens = { forward ->
                onEdgeSwipeListener?.let {
                    it.onEdgeSwipe(if (forward) EdgeSwipeDirection.NEXT else EdgeSwipeDirection.PREVIOUS)
                    true
                } == true
            },
            onAdjustCurvature = { increase -> adjustCurvatureStep(increase) },
            onOpenLensMenu = {
                onEmptySpaceLongPressListener?.let { it.onEmptySpaceLongPress(width / 2f, height / 2f); true } == true
            },
            // UI-024: TalkBack must honor the same toggle the visual badge paths do.
            showBadgesSettingProvider = {
                mUtilSettings?.let {
                    shouldShowNotificationBadges(
                        it.getBoolean(UtilSettings.KEY_SHOW_NOTIFICATION_BADGES),
                        it.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE)
                    )
                } == true
            }
        )
        ViewCompat.setAccessibilityDelegate(this, mAccessibilityHelper)
    }

    /**
     * A ViewPager2 page is a RecyclerView item: swiping away detaches it and swiping back attaches
     * the SAME instance again, without running the constructor. [onDetachedFromWindow] frees this
     * view's references, so they have to be rebuilt here or the page comes back blank (onDraw finds
     * its settings null) and TalkBack loses its virtual nodes. Only what detach nulled is rebuilt,
     * so a first attach (everything still set by [init]) is untouched.
     */
    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (mUtilSettings == null) {
            mUtilSettings = UtilSettings(context)
        }
        if (mAccessibilityHelper == null) {
            installAccessibilityHelper()
        }
        // Detach nulls this too and only ActHome.bindLensView sets it; without it a re-attached
        // page draws but a tap on an icon launches nothing.
        if (mPackageManager == null) {
            mPackageManager = context.packageManager
        }
        // Detach also nulls the displayed list; rebuild it from the surviving source so the page
        // does not stay blank until the pager happens to call setApps again.
        if (mApps == null && mSourceApps != null) {
            applySmartFocusArrangement(force = true)
        }
        // The grid cache was cleared on detach; the next draw recomputes it from the settings above.
        invalidate()
    }

    private fun init() {
        mApps = ArrayList()
        mDrawType = DrawType.APPS
        setBackgroundColor(ContextCompat.getColor(context, R.color.colorTransparent))
        mUtilSettings = UtilSettings(context)
        setupPaints()
        mTouchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

        installAccessibilityHelper()
        isFocusable = true

        // FISH-009: Live pinch gesture detector for real-time curvature adjustment
        mScaleGestureDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                if (gestureState != LensGestureState.PINCHING) return false
                val factor = detector.scaleFactor
                if (factor.isNaN() || factor <= 0f) return false
                val current = liveDistortionFactor
                    ?: mUtilSettings?.getDistortionFactor(lensId)
                    ?: UtilSettings.DEFAULT_DISTORTION_FACTOR
                val newDistortion = calculatePinchDistortion(current, factor)
                liveDistortionFactor = newDistortion
                onCurvatureAdjustedListener?.onCurvatureAdjusted(newDistortion, false)
                invalidate()
                return true
            }

            override fun onScaleEnd(detector: ScaleGestureDetector) {
                liveDistortionFactor?.let(::reportPinchFinished)
            }
        })
    }

    private fun setupPaints() {
        mPaintIcons = Paint()
        mPaintIcons?.apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            isFilterBitmap = true
            isDither = true
        }

        mPaintCircles = Paint()
        mPaintCircles?.apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = ContextCompat.getColor(context, R.color.colorCircles)
        }

        mPaintTouchSelection = Paint()
        mPaintTouchSelection?.apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            mUtilSettings?.let {
                color = it.highlightColorInt()
            }
            strokeWidth = resources.getDimension(R.dimen.stroke_width_touch_selection)
        }

        mPaintFocusHalo = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = resources.getDimension(R.dimen.stroke_width_focus_halo)
            mUtilSettings?.let {
                color = it.highlightColorInt()
            }
        }

        mPaintFocusPeaking = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.STROKE
            strokeWidth = FocusPeaking.STROKE_DP * resources.displayMetrics.density
            mUtilSettings?.let { color = it.highlightColorInt() }
        }
        mFocusPeakingPaddingPx = resources.getDimension(R.dimen.padding_focus_halo)

        // FISH-040: one colour channel each, added onto the canvas; built once, only alpha changes per frame.
        mPaintChromaRed = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            colorFilter = android.graphics.ColorMatrixColorFilter(
                floatArrayOf(
                    1f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
        }
        mPaintChromaBlue = Paint().apply {
            isAntiAlias = true
            isFilterBitmap = true
            colorFilter = android.graphics.ColorMatrixColorFilter(
                floatArrayOf(
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 0f, 0f, 0f,
                    0f, 0f, 1f, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD)
        }

        mPaintText = Paint()
        mPaintText?.apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = ContextCompat.getColor(context, R.color.colorWhite)
            textSize = resources.getDimension(R.dimen.text_size_lens)
            textAlign = Paint.Align.CENTER
        }

        mPaintRecentDot = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            mUtilSettings?.let { color = it.highlightColorInt() }
        }

        mPaintNewAppTag = Paint()
        mPaintNewAppTag?.apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            mUtilSettings?.let {
                color = it.highlightColorInt()
            }
            isDither = true
            setShadowLayer(
                resources.getDimension(R.dimen.shadow_text),
                resources.getDimension(R.dimen.shadow_text),
                resources.getDimension(R.dimen.shadow_text),
                ContextCompat.getColor(context, R.color.colorShadow)
            )
        }

        mPaintBadgeBackground = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = ContextCompat.getColor(context, R.color.colorPrimary)
        }

        mPaintBadgeText = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = resources.getDimension(R.dimen.text_size_notification_badge)
            typeface = Typeface.DEFAULT_BOLD
        }

        mPaintHudBackground = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = Color.argb(200, 30, 30, 30)
        }

        mPaintHud = Paint().apply {
            isAntiAlias = true
            style = Paint.Style.FILL
            color = Color.WHITE
            textSize = resources.displayMetrics.scaledDensity * 16f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (mDrawType == DrawType.APPS) {
            mUtilSettings?.let { us ->
                if (us.backgroundMode == BackgroundMode.COLOR) {
                    canvas.drawColor(us.backgroundColorInt())
                }
                mPaintNewAppTag?.color =
                    us.highlightColorInt()
                mApps?.let {
                    drawGrid(canvas, it.size)
                }
                if (us.getBoolean(UtilSettings.KEY_SHOW_TOUCH_SELECTION)) {
                    drawTouchSelection(canvas)
                }
                if (gestureState == LensGestureState.PINCHING || gestureState == LensGestureState.PINCH_RELEASE) {
                    drawPinchHud(canvas)
                }
            }
        } else if (mDrawType == DrawType.CIRCLES) {
            val mNumberOfCircles = 100
            mTouchX = (width / 2).toFloat()
            mTouchY = (height / 2).toFloat()
            drawGrid(canvas, mNumberOfCircles)
        }
    }

    private fun drawPinchHud(canvas: Canvas) {
        val distortion = liveDistortionFactor ?: return
        val text = String.format(Locale.US, "%.1fx", distortion)
        val textWidth = mPaintHud?.measureText(text) ?: return
        val pillWidth = textWidth + 48f
        val pillHeight = 72f
        val cx = width / 2f
        val top = (mInsets.top + 32f).coerceAtLeast(32f)
        mHudRect.set(cx - pillWidth / 2f, top, cx + pillWidth / 2f, top + pillHeight)
        mPaintHudBackground?.let { canvas.drawRoundRect(mHudRect, 36f, 36f, it) }
        mPaintHud?.let {
            val fontMetrics = it.fontMetrics
            val baseline = mHudRect.centerY() - (fontMetrics.ascent + fontMetrics.descent) / 2f
            canvas.drawText(text, cx, baseline, it)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (mDrawType != DrawType.APPS) return super.onTouchEvent(event)

        val reduceMotion = if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            LensPhysicsPolicy.shouldReduceLensMotion(context).also { mGestureReduceMotion = it }
        } else {
            mGestureReduceMotion ?: false
        }
        try {
            return handleAppTouch(event, reduceMotion)
        } finally {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                mGestureReduceMotion = null
            }
        }
    }

    private fun handleAppTouch(event: MotionEvent, reduceMotion: Boolean): Boolean {
        if (!reduceMotion && mScaleGestureDetector != null) {
            mScaleGestureDetector?.onTouchEvent(event)
        }

        return when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                mPinchReported = false
                refreshRecentDotCells()
                // FISH-008 Phase 2: claim the gesture up front so a ViewPager2 ancestor cannot page
                // away on its own slop before this view has seen enough movement to classify it;
                // ACTION_MOVE releases the claim as soon as the drag reads as a horizontal swipe.
                parent?.requestDisallowInterceptTouchEvent(true)
                gestureState = LensGestureState.IDLE
                mActivePointerId = event.getPointerId(0)
                mFirstFingerLifted = false
                mTouchX = event.x.coerceAtLeast(0.0f)
                mTouchY = event.y.coerceAtLeast(0.0f)
                mTouchDownX = event.x
                mTouchDownY = event.y
                mSnapTracker.reset()
                mHoverMagnifyTracker.reset()
                mSearchSwipeStartedInActivationZone = isInSearchSwipeActivationZone(event.y, height)
                mSearchSwipeTriggered = false
                mEdgeSwipeTriggered = false
                mSelectIndex = -1
                mPressed = true
                mMoving = false
                mLaunchSuppressed = false
                mLongPressTriggered = false
                mHoldIndex = -1
                mDragStarted = false
                resetFocusRing()
                if (mRingPhase == RingPhase.ROTATING) cancelRingRotation()   // a lost UP must not leave a preview behind
                mRingPhase = RingPhase.IDLE
                mRingTracker.reset()
                if (canStartRing(event.pointerCount)) {
                    mRingTracker.begin(mFocusLockX, mFocusLockY, event.x, event.y, event.eventTime)
                    mRingPhase = if (mRingTracker.decision == RingRotation.Decision.PAN) RingPhase.PAN_DECIDED else RingPhase.WAITING
                }
                mCurrentTapEligible = FocusLockTapPolicy.acceptsEmptyTap(
                    armed = true,
                    moving = false,
                    longPressTriggered = false,
                    pointerCount = event.pointerCount,
                    // mSelectIndex is only refreshed by drawGrid, so a tap that lands before the next frame
                    // would see a stale -1; hit-test the resting cells directly instead.
                    selectedIndex = iconIndexAt(event.x, event.y),
                    x = event.x,
                    y = event.y,
                    width = width,
                    height = height
                )
                val previousTap = mFirstEmptyTap
                val doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout().toLong()
                val doubleTapSlop = ViewConfiguration.get(context).scaledDoubleTapSlop.toFloat()
                mCurrentTapSecond = mCurrentTapEligible && FocusLockTapPolicy.isDoubleTap(
                    previousTap,
                    com.mckimquyen.util.EmptyTapSample(event.x, event.y, event.eventTime),
                    doubleTapTimeout,
                    doubleTapSlop
                )
                if (previousTap != null && !mCurrentTapSecond) mFirstEmptyTap = null
                mLongPressArmed = true
                mLongPressHandler.removeCallbacks(mLongPressRunnable)
                mLongPressHandler.postDelayed(
                    mLongPressRunnable,
                    ViewConfiguration.getLongPressTimeout().toLong()
                )
                invalidate()
                true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelRingRotation()
                mFirstEmptyTap = null
                mCurrentTapEligible = false
                mCurrentTapSecond = false
                // A second finger before the trigger means pinch; once search has triggered, the
                // release must still be ours, so a late second finger cannot launch an app.
                if (!mSearchSwipeTriggered) {
                    mSearchSwipeStartedInActivationZone = false
                }
                mFirstEmptyTap = null
                mCurrentTapEligible = false
                mCurrentTapSecond = false
                // Also with reduced motion, where the pinch changes nothing: otherwise the first finger pans on and opens an app when lifted.
                val nextState = resolvePointerDown(gestureState, event.pointerCount)
                if (nextState == LensGestureState.PINCHING) {
                    gestureState = LensGestureState.PINCHING
                    // FISH-008 Phase 2: a confirmed pinch must never be interrupted by a
                    // ViewPager2 ancestor paging to the next lens.
                    parent?.requestDisallowInterceptTouchEvent(true)
                    mLongPressArmed = false
                    mLongPressHandler.removeCallbacks(mLongPressRunnable)
                    // FISH-031: a ring raised just before the second finger landed must not stay drawn
                    // (or runnable) through the pinch.
                    resetFocusRing()
                    mSelectIndex = -1
                    mRectToSelect = null
                    invalidate()
                    return true
                }
                true
            }

            MotionEvent.ACTION_MOVE -> {
                if (gestureState == LensGestureState.PINCHING || gestureState == LensGestureState.PINCH_RELEASE) {
                    return true
                }
                // The first finger lifted: its successor is now pointer 0, and following it would teleport the lens.
                // A flag, not an id lookup, because Android reuses the freed id for the next finger down.
                if (mFirstFingerLifted) return true
                if (mLongPressTriggered) {
                    mCurrentTapEligible = false
                    mCurrentTapSecond = false
                    if (mFocusRingActive) {
                        val chip = FocusRingLayout.chipAt(mFocusRingSlots, event.x, event.y)
                        if (chip != mActiveFocusChipIndex) {
                            mActiveFocusChipIndex = chip
                            invalidate()
                        }
                    }
                    maybeStartDrag(event.x - mTouchDownX, event.y - mTouchDownY)
                    return true
                }
                val searchDx = event.x - mTouchDownX
                val searchDy = event.y - mTouchDownY
                if (!mEdgeSwipeTriggered) {
                    val edgeMode = mUtilSettings?.getEdgeSwipeMode() ?: EdgeSwipeMode.BOTH
                    val edgeThresholdPx = 32f * resources.displayMetrics.density
                    val direction = EdgeSwipePolicy.resolveIntent(
                        downX = mTouchDownX,
                        downY = mTouchDownY,
                        currentX = event.x,
                        currentY = event.y,
                        viewWidth = width.toFloat(),
                        viewHeight = height.toFloat(),
                        edgeThresholdPx = edgeThresholdPx,
                        touchSlopPx = mTouchSlop,
                        mode = edgeMode,
                        isSearchActivationZone = mSearchSwipeStartedInActivationZone
                    )
                    if (direction != EdgeSwipeDirection.NONE) {
                        mFirstEmptyTap = null
                        mCurrentTapEligible = false
                        mCurrentTapSecond = false
                        mEdgeSwipeTriggered = true
                        if (mRingPhase == RingPhase.WAITING) { mRingPhase = RingPhase.IDLE; mRingTracker.reset() }
                        parent?.requestDisallowInterceptTouchEvent(true)
                        mLongPressArmed = false
                        mLongPressHandler.removeCallbacks(mLongPressRunnable)
                        mSelectIndex = -1
                        mRectToSelect = null
                        if (mMoving) {
                            startAnimation(LensAnimation(false))
                            mMoving = false
                        }
                        onEdgeSwipeListener?.onEdgeSwipe(direction)
                        return true
                    }
                }
                if (shouldOpenSearchSwipe(
                        mSearchSwipeStartedInActivationZone, searchDx, searchDy,
                        mTouchSlop, mSearchSwipeTriggered
                    )
                ) {
                    mFirstEmptyTap = null
                    mCurrentTapEligible = false
                    mCurrentTapSecond = false
                    mSearchSwipeTriggered = true
                    if (mRingPhase == RingPhase.WAITING) { mRingPhase = RingPhase.IDLE; mRingTracker.reset() }
                    mLongPressArmed = false
                    mLongPressHandler.removeCallbacks(mLongPressRunnable)
                    mSelectIndex = -1
                    mRectToSelect = null
                    // A drag that already became a pan must be wound down, or the lens stays magnified.
                    if (mMoving) {
                        startAnimation(LensAnimation(false))
                        mMoving = false
                    }
                    onSearchSwipeDownListener?.onSearchSwipeDown()
                    return true
                }
                if (searchDy <= 0f || abs(searchDx) >= searchDy) {
                    mSearchSwipeStartedInActivationZone = false
                }
                if (mRingPhase == RingPhase.ABORTED) return true
                if (mRingPhase == RingPhase.WAITING) {
                    when (mRingTracker.onMove(event.x, event.y, event.eventTime)) {
                        RingRotation.Decision.ROTATE -> { beginRingPreview(); updateRingPreview(); return true }
                        RingRotation.Decision.PAN -> mRingPhase = RingPhase.PAN_DECIDED   // old pan code below runs on this very event
                        RingRotation.Decision.UNDECIDED -> return true
                    }
                } else if (mRingPhase == RingPhase.ROTATING) {
                    mRingTracker.onMove(event.x, event.y, event.eventTime)
                    updateRingPreview()
                    return true
                }
                val dx = event.x - mTouchX
                val dy = event.y - mTouchY
                // FISH-008 Phase 2: before a pan is confirmed, an unambiguously horizontal drag is
                // a lens page-swipe - release the gesture so the ViewPager2 ancestor can take it.
                if (!mMoving && isHorizontalSwipeIntent(dx, dy, mTouchSlop)) {
                    mFirstEmptyTap = null
                    mCurrentTapEligible = false
                    mCurrentTapSecond = false
                    mLongPressArmed = false
                    mLongPressHandler.removeCallbacks(mLongPressRunnable)
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return false
                }
                if (!mMoving && exceedsTouchSlop(dx, dy, mTouchSlop)) {
                    mFirstEmptyTap = null
                    mCurrentTapEligible = false
                    mCurrentTapSecond = false
                    mMoving = true
                    // A swipe can end this pan without a release, and its hide animation must not open the previous release's app.
                    mHideLaunchApp = null
                    gestureState = LensGestureState.PANNING
                    // FISH-008 Phase 2: only claim the gesture once a pan is actually confirmed -
                    // until then a ViewPager2 ancestor is free to decide (via its own slop/
                    // direction check) that this is a page-swipe instead, exactly as it would for
                    // any other horizontally-scrolling child.
                    parent?.requestDisallowInterceptTouchEvent(true)
                    mLongPressArmed = false
                    mLongPressHandler.removeCallbacks(mLongPressRunnable)
                    val lensShowAnimation = LensAnimation(true)
                    startAnimation(lensShowAnimation)
                }
                if (!mMoving) {
                    return true
                }
                // FISH-044: raw finger samples (before the elastic overscroll mapping) give the speed.
                mSnapTracker.onMove(event.x, event.y, event.eventTime, resources.displayMetrics.density)
                val maxOverscrollPx = MAX_ELASTIC_OVERSCROLL_DP * resources.displayMetrics.density
                val elasticEnabled = LensOverscrollPhysics.isEnabled(
                    mUtilSettings?.getLensElasticOverscroll() ?: UtilSettings.DEFAULT_LENS_ELASTIC_OVERSCROLL,
                    reduceMotion
                )
                mTouchX = LensOverscrollPhysics.calculateEffectiveCoordinate(
                    event.x,
                    0f,
                    width.toFloat(),
                    maxOverscrollPx,
                    elasticEnabled
                )
                mTouchY = LensOverscrollPhysics.calculateEffectiveCoordinate(
                    event.y,
                    0f,
                    height.toFloat(),
                    maxOverscrollPx,
                    elasticEnabled
                )
                invalidate()
                true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (event.getPointerId(event.actionIndex) == mActivePointerId) mFirstFingerLifted = true
                gestureState = resolvePointerUp(gestureState, event.pointerCount - 1)
                true
            }

            MotionEvent.ACTION_UP -> {
                mPressed = false
                mLongPressArmed = false
                mLongPressHandler.removeCallbacks(mLongPressRunnable)
                clearRecentDotCells()
                mClusterTracker.reset()
                mSnapTracker.reset()
                mHoverMagnifyTracker.reset()
                val ringPhase = mRingPhase
                if (ringPhase == RingPhase.ROTATING || ringPhase == RingPhase.ABORTED) {
                    if (ringPhase == RingPhase.ROTATING) finishRingRotation() else { mRingPhase = RingPhase.IDLE; mRingTracker.reset() }
                    resetSearchSwipeState()
                    gestureState = LensGestureState.IDLE
                    mSelectIndex = -1
                    mRectToSelect = null
                    mTouchX = -Float.MAX_VALUE
                    mTouchY = -Float.MAX_VALUE
                    invalidate()
                    return true
                }
                mRingPhase = RingPhase.IDLE
                mRingTracker.reset()
                val searchTriggered = mSearchSwipeTriggered
                val edgeTriggered = mEdgeSwipeTriggered
                resetSearchSwipeState()
                if (searchTriggered || edgeTriggered) {
                    mFirstEmptyTap = null
                    mCurrentTapEligible = false
                    mCurrentTapSecond = false
                    gestureState = LensGestureState.IDLE
                    mSelectIndex = -1
                    mTouchX = -Float.MAX_VALUE
                    mTouchY = -Float.MAX_VALUE
                    if (mMoving) {
                        startAnimation(LensAnimation(false))
                        mMoving = false
                    }
                    invalidate()
                    return true
                }
                if (gestureState == LensGestureState.PINCHING || gestureState == LensGestureState.PINCH_RELEASE) {
                    gestureState = LensGestureState.IDLE
                    mSelectIndex = -1
                    mTouchX = -Float.MAX_VALUE
                    mTouchY = -Float.MAX_VALUE
                    // With reduced motion the pinch changes nothing, so a value still pending from before is not reported again.
                    if (!reduceMotion) liveDistortionFactor?.let(::reportPinchFinished)
                    invalidate()
                    return true
                }
                gestureState = LensGestureState.IDLE
                val tapEligible = mCurrentTapEligible && !mMoving && !mLongPressTriggered && mSelectIndex < 0
                val secondTap = mCurrentTapSecond
                mCurrentTapEligible = false
                mCurrentTapSecond = false
                if (tapEligible) {
                    if (secondTap) {
                        mFirstEmptyTap = null
                        toggleFocusLockAt(event.x, event.y)
                        if (!mMoving) {
                            mTouchX = -Float.MAX_VALUE
                            mTouchY = -Float.MAX_VALUE
                            mSelectIndex = -1
                            mRectToSelect = null
                        }
                    } else {
                        mFirstEmptyTap = com.mckimquyen.util.EmptyTapSample(event.x, event.y, event.eventTime)
                    }
                } else {
                    mFirstEmptyTap = null
                }
                if (mLongPressTriggered) {
                    mLongPressTriggered = false
                    val heldIndex = mHoldIndex
                    val ringWasActive = mFocusRingActive
                    val action = FocusRingPolicy.resolveRelease(ringWasActive, mActiveFocusChipIndex, mDragStarted)
                    val shortcut = (action as? FocusRingReleaseAction.RunShortcut)?.let { mFocusRingShortcuts.getOrNull(it.index) }
                    val slotRect = (action as? FocusRingReleaseAction.RunShortcut)?.let { mFocusRingSlots.getOrNull(it.index)?.rect }
                    // Old rule kept for a hold with no ring; with a ring, an off-chip release opens the menu on any lens count.
                    val openMenu = action == FocusRingReleaseAction.OpenAppMenu && heldIndex >= 0 &&
                        (ringWasActive || LensDragPolicy.shouldOpenMenuOnRelease(true, mDragStarted, mHasOtherLenses))
                    resetFocusRing()
                    mHoldIndex = -1
                    mDragStarted = false
                    if (shortcut != null) runFocusRingShortcut(shortcut, slotRect)
                    else if (openMenu) showAppOptionsAtIndex(heldIndex)
                    invalidate()
                    return true
                }
                performLaunchVibration()
                if (mMoving) {
                    mHideLaunchApp = mApps?.getOrNull(mSelectIndex)
                    val lensHideAnimation = LensAnimation(false)
                    startAnimation(lensHideAnimation)
                    mMoving = false
                } else {
                    launchApp()
                }
                true
            }

            MotionEvent.ACTION_CANCEL -> {
                mPressed = false
                cancelRingRotation()
                clearRecentDotCells()
                mClusterTracker.reset()
                mSnapTracker.reset()
                mHoverMagnifyTracker.reset()
                mFirstEmptyTap = null
                mCurrentTapEligible = false
                mCurrentTapSecond = false
                parent?.requestDisallowInterceptTouchEvent(false)
                mLongPressArmed = false
                mLongPressTriggered = false
                mHoldIndex = -1
                mDragStarted = false
                resetFocusRing()
                mLongPressHandler.removeCallbacks(mLongPressRunnable)
                resetSearchSwipeState()
                gestureState = LensGestureState.IDLE
                // A cancelled gesture must open nothing. The hide animation launches the selected app when it ends and the next
                // frame re-selects from the touch point that is still stored, so clearing the selection here is not enough.
                mLaunchSuppressed = true
                if (mMoving) {
                    val lensHideAnimation = LensAnimation(false)
                    startAnimation(lensHideAnimation)
                    mMoving = false
                } else {
                    mTouchX = -Float.MAX_VALUE
                    mTouchY = -Float.MAX_VALUE
                    invalidate()
                }
                true
            }

            else -> super.onTouchEvent(event)
        }
    }

    /** Keeps the halo colour in sync with the highlight setting and fades it with the lens animation. */
    private fun updateFocusHaloPaint(alpha: Int) {
        val paint = mPaintFocusHalo ?: return
        mUtilSettings?.let { us ->
            paint.color = us.highlightColorInt()
        }
        paint.alpha = alpha
    }

    private fun drawTouchSelection(canvas: Canvas) {
        mPaintTouchSelection?.let {
            canvas.drawCircle(
                mTouchX,
                mTouchY,
                resources.getDimension(R.dimen.radius_touch_selection),
                it
            )
        }
    }

    private fun drawGrid(canvas: Canvas, itemCount: Int) {
        val us = mUtilSettings ?: return
        val iconSizeDp = us.getIconSize(lensId)
        val distortionFactor = liveDistortionFactor ?: us.getDistortionFactor(lensId)
        // FISH-027: one profile read per frame, not per cell.
        val lensProfile = us.getLensProfile(lensId)
        // FISH-028: one hood read per frame as well.
        val lensHood = us.getLensHood(lensId)
        val scaleFactor = us.getFloat(UtilSettings.KEY_SCALE_FACTOR)
        // UI-024: one setting read per frame, not per cell - drawAppIcon() is called once per
        // visible icon inside the loop below, which runs continuously while dragging.
        mShowNotificationBadgesThisFrame = shouldShowNotificationBadges(
            us.getBoolean(UtilSettings.KEY_SHOW_NOTIFICATION_BADGES),
            us.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE)
        )

        val grid = mGridCache.getOrCompute(
            context,
            width - (mInsets.left + mInsets.right),
            height - (mInsets.top + mInsets.bottom),
            itemCount,
            iconSizeDp,
            mInsets
        )
        if (grid.itemCountHorizontal != mSmartFocusCols || grid.itemCountVertical != mSmartFocusRows) {
            applySmartFocusArrangement()
        }
        val baseRects = mGridCache.baseRects
        if (mDrawnRectsForTest.size != baseRects.size) mDrawnRectsForTest = Array(baseRects.size) { RectF() }
        mInsideRect = false
        var selectIndex = -1
        mRectToSelect = null
        val animationMultiplier: Float = if (mDrawType == DrawType.APPS) {
            mAnimationMultiplier
        } else {
            1.0f
        }
        // FISH-007: one mode/transition decision per frame; per-cell work below is arithmetic only.
        val dofTransition = DepthOfField.transition(animationMultiplier, mReduceMotion)
        val hasActiveTouch = mTouchX != -Float.MAX_VALUE && mTouchY != -Float.MAX_VALUE
        // FISH-033: an idle lens may be warped around a virtual centre; a real touch always wins.
        val focusCenter = resolveVisualFocusCenter(
            touchActive = hasActiveTouch,
            touchX = mTouchX,
            touchY = mTouchY,
            focusPinned = mFocusLockPinned && mDrawType == DrawType.APPS,
            focusX = mFocusLockX,
            focusY = mFocusLockY
        )
        val useTilt = focusCenter == null && mTiltActive && mDrawType == DrawType.APPS
        val lensCenterX = focusCenter?.x ?: if (useTilt) width / 2f + mTiltX else -Float.MAX_VALUE
        val lensCenterY = focusCenter?.y ?: if (useTilt) height / 2f + mTiltY else -Float.MAX_VALUE
        // FISH-041: the optical effects use a lagged centre while a real pan runs; everything else keeps the finger.
        val inertiaOn = LensInertia.shouldApply(
            lensInertiaEnabled && mDrawType == DrawType.APPS && hasActiveTouch && focusCenter != null,
            mInertiaTestPanning ?: (mMoving && gestureState == LensGestureState.PANNING), mReduceMotion
        )
        // FISH-044: a slow real pan pulls the optical target towards the nearest icon; selection never reads it.
        val snapOn = FocusSnap.shouldApply(
            focusSnapEnabled && mDrawType == DrawType.APPS && hasActiveTouch && focusCenter != null,
            mSnapTestPanning ?: (mMoving && gestureState == LensGestureState.PANNING), mReduceMotion
        )
        var snapDx = 0f
        var snapDy = 0f
        if (snapOn) {
            val gain = FocusSnap.gain(mSnapTestSpeedDpPerS ?: mSnapTracker.speedDpPerS(SystemClock.uptimeMillis()))
            val nearest = if (gain > 0f) FocusSnap.nearestApp(mTouchX, mTouchY, baseRects, itemCount) else -1
            if (nearest >= 0) {
                FocusSnap.pull(
                    mTouchX, mTouchY, baseRects[nearest].centerX(), baseRects[nearest].centerY(),
                    FocusSnap.MAX_PULL_DP * resources.displayMetrics.density, gain, mSnapPull
                )
                snapDx = mSnapPull[0]
                snapDy = mSnapPull[1]
            }
        }
        val targetCenterX = lensCenterX + snapDx
        val targetCenterY = lensCenterY + snapDy
        updateLensInertia(inertiaOn, targetCenterX, targetCenterY)
        val drawCenterX = if (inertiaOn) mVisualX else targetCenterX
        val drawCenterY = if (inertiaOn) mVisualY else targetCenterY
        val inertiaSplit = (inertiaOn || snapOn) && !LensInertia.sameCentre(drawCenterX, drawCenterY, lensCenterX, lensCenterY)
        // Optical effects (DoF/vignette distance, fringe direction) read this; it is the finger unless inertia lags
        // it or focus snap pulls it.
        mOpticX = if (inertiaOn) mVisualX else mTouchX + snapDx
        mOpticY = if (inertiaOn) mVisualY else mTouchY + snapDy
        val warpMultiplier = when {
            useTilt -> TiltParallax.ANIMATION_MULTIPLIER
            focusCenter != null && !hasActiveTouch && mFocusLockPinned -> FOCUS_LOCK_WARP_MULTIPLIER
            else -> animationMultiplier
        }
        val hasLensCenter = focusCenter != null || useTilt
        val dofMode = DepthOfField.renderMode(
            depthOfFieldEnabled,
            mDrawType == DrawType.APPS && hasActiveTouch && dofTransition > 0f,
            android.os.Build.VERSION.SDK_INT,
            canvas.isHardwareAccelerated
        )
        dofLastMode = dofMode
        dofLastTransition = dofTransition
        // FISH-034: same gate shape as depth-of-field; live touch only, so pinned focus/tilt never darken the rim.
        val vignetteOn = LensVignette.shouldApply(
            lensVignetteEnabled, mDrawType == DrawType.APPS && hasActiveTouch && dofTransition > 0f
        )
        // FISH-039: needs a visual focus centre (live touch or pin), so idle and tilt never outline; a pin has no
        // transition, so it is opaque, while a live touch follows the lens transition (snapping under reduced motion).
        val peakingOn = FocusPeaking.shouldApply(focusPeakingEnabled, focusCenter != null, mDrawType == DrawType.APPS)
        val peakingAlpha = if (peakingOn) FocusPeaking.alpha(pinnedOnly = !hasActiveTouch, transition = dofTransition) else 0
        val peakingDraw = peakingOn && peakingAlpha > 0
        if (peakingDraw) prepareFocusPeakingPaint(peakingAlpha)
        mFocusPeakingRings = 0
        mFocusPeakingAlpha = if (peakingDraw) peakingAlpha else 0
        if (mFocusPeakingRinged.size != baseRects.size) mFocusPeakingRinged = BooleanArray(baseRects.size)
        mFocusPeakingRinged.fill(false)
        // FISH-040: the vignette's live-touch gate exactly (no pin, tilt or idle); it reuses the per-cell focus distance.
        val chromaOn = ChromaticAberration.shouldApply(
            chromaticAberrationEnabled, mDrawType == DrawType.APPS && hasActiveTouch && dofTransition > 0f
        )
        prepareChromaticAberration()
        mBoundaryHapticFired = false
        // FISH-042 rev2: the cluster is only counted during a real pan with the hover switch on and motion allowed.
        val clusterOn = mDrawType == DrawType.APPS && hasActiveTouch && mMoving
            && mUtilSettings?.getBoolean(UtilSettings.KEY_VIBRATE_APP_HOVER) == true
            && !(mGestureReduceMotion ?: LensPhysicsPolicy.shouldReduceLensMotion(context))
        if (clusterOn) {
            mClusterTracker.resize(baseRects.size)
            mClusterTracker.beginFrame()
        } else {
            mClusterTracker.reset()
        }
        // FISH-046: needs the setting, a real pan and motion allowed; the finger-rest decision uses the FISH-044 speed tracker.
        val hoverMagnifyOn = HoverMagnify.shouldApply(
            hoverMagnifyEnabled && mDrawType == DrawType.APPS && hasActiveTouch,
            mHoverMagnifyTestPanning ?: (mMoving && gestureState == LensGestureState.PANNING), mReduceMotion
        )
        // FISH-048: a real drag, the switch on and not Clean the Lens; the cells themselves were resolved once on touch down.
        val recentDotsOn = RecentDots.shouldApply(
            recentDotsEnabled,
            mUtilSettings?.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE) == true,
            mMoving && hasActiveTouch,
            mDrawType == DrawType.APPS
        )
        mRecentDotsDrawn = 0
        val frameTimeMs = mHoverMagnifyTestNow ?: SystemClock.uptimeMillis()
        mMagnifiedIconDrawn = 0
        if (hoverMagnifyOn) {
            if (mHoverMagnifyScaleForTest.size != baseRects.size) mHoverMagnifyScaleForTest = FloatArray(baseRects.size)
        } else {
            mHoverMagnifyTracker.reset()
        }
        dofBandCounts.fill(0)
        val dofLayers = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && dofMode == DepthOfField.Mode.BLUR) mDofLayers else null
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            dofLayers?.begin(width, height)
        }
        for (currentIndex in baseRects.indices) {
            if (currentIndex >= grid.itemCount && mDrawType != DrawType.CIRCLES) continue
            val baseRect = baseRects[currentIndex]
            mScratchRect.set(baseRect)
            val rect = mScratchRect
            if (hasLensCenter) {
                calculateWarpedRect(
                    mScratchRect, baseRect, lensProfile, drawCenterX, drawCenterY, warpMultiplier,
                    scaleFactor, distortionFactor, lensHood
                )
                if (hasActiveTouch) {
                    // FISH-041: selection stays on the real finger centre; only the drawn rect lags.
                    val selectRect = if (inertiaSplit) {
                        calculateWarpedRect(
                            mSelectRect.also { it.set(baseRect) }, baseRect, lensProfile, lensCenterX, lensCenterY,
                            warpMultiplier, scaleFactor, distortionFactor, lensHood
                        )
                        mSelectRect
                    } else {
                        rect
                    }
                    if (UtilCalculator.isInsideRect(mTouchX, mTouchY, selectRect)) {
                        mInsideRect = true
                        selectIndex = currentIndex
                        mRectToSelect = RectF(rect)
                    }
                }
            }
            if (currentIndex < mDrawnRectsForTest.size) mDrawnRectsForTest[currentIndex].set(rect)
            if (mDrawType == DrawType.APPS) {
                // FISH-007: blur only picks the target canvas/alpha - rect and hit-test above are untouched.
                // FISH-034: the vignette only lowers paint alpha, taking the lower of it and the DoF fallback.
                val focusDistance = if (dofMode != DepthOfField.Mode.OFF || vignetteOn || chromaOn) DepthOfField.focusDistance(
                    mOpticX, mOpticY, baseRect.centerX(), baseRect.centerY(),
                    width.toFloat(), height.toFloat()
                ) else 0f
                val dofIntensity = if (dofMode == DepthOfField.Mode.OFF) 0f else DepthOfField.intensity(focusDistance, dofTransition)
                val dofBand = DepthOfField.band(dofIntensity)
                dofBandCounts[dofBand]++
                if (clusterOn) {
                    mClusterTracker.markCell(
                        currentIndex,
                        if (dofMode != DepthOfField.Mode.OFF || vignetteOn || chromaOn) focusDistance
                        else DepthOfField.focusDistance(mOpticX, mOpticY, baseRect.centerX(), baseRect.centerY(), width.toFloat(), height.toFloat())
                    )
                }
                var iconAlpha = DepthOfField.OPAQUE_ALPHA
                if (dofMode == DepthOfField.Mode.ALPHA || vignetteOn) {
                    val dofAlpha = if (dofMode == DepthOfField.Mode.ALPHA) DepthOfField.fallbackAlpha(dofIntensity) else DepthOfField.OPAQUE_ALPHA
                    val vignetteAlpha = if (vignetteOn) LensVignette.alpha(LensVignette.intensity(focusDistance, dofTransition)) else LensVignette.OPAQUE_ALPHA
                    iconAlpha = LensVignette.combine(dofAlpha, vignetteAlpha)
                    mPaintIcons?.alpha = iconAlpha
                }
                val iconCanvas = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                    dofLayers?.canvas(dofBand) ?: canvas
                } else {
                    canvas
                }
                var drawRect = rect
                if (hoverMagnifyOn) {
                    val scale = mHoverMagnifyTracker.scaleFor(currentIndex, frameTimeMs)
                    if (currentIndex < mHoverMagnifyScaleForTest.size) mHoverMagnifyScaleForTest[currentIndex] = scale
                    if (scale > 1f) {
                        mMagnifyRect.set(rect)
                        val grow = (scale - 1f) * rect.width() / 2f
                        mMagnifyRect.inset(-grow, -grow)
                        drawRect = mMagnifyRect
                        mMagnifiedIconDrawn++
                        if (currentIndex < mDrawnRectsForTest.size) mDrawnRectsForTest[currentIndex].set(mMagnifyRect)
                    }
                }
                drawAppIcon(iconCanvas, drawRect, currentIndex)
                if (recentDotsOn && currentIndex < mRecentDotCells.size && mRecentDotCells[currentIndex]) drawRecentDot(iconCanvas, drawRect)
                if (chromaOn && ChromaticAberration.isFringed(focusDistance, dofBand)) {
                    val slot = mChromaTop.offer(focusDistance, currentIndex)
                    if (slot >= 0) {
                        mChromaRects[slot].set(drawRect)
                        mChromaDistances[slot] = focusDistance
                        mChromaAlphas[slot] = iconAlpha
                    }
                }
                if (peakingDraw && focusCenter != null) {
                    val peakDistance = DepthOfField.focusDistance(
                        if (inertiaOn) mVisualX else focusCenter.x + snapDx, if (inertiaOn) mVisualY else focusCenter.y + snapDy,
                        baseRect.centerX(), baseRect.centerY(),
                        width.toFloat(), height.toFloat()
                    )
                    if (FocusPeaking.isSharp(peakDistance)) {
                        drawFocusPeakingRing(iconCanvas, drawRect)
                        mFocusPeakingRings++
                        if (currentIndex < mFocusPeakingRinged.size) mFocusPeakingRinged[currentIndex] = true
                    }
                }
            } else if (mDrawType == DrawType.CIRCLES) {
                drawCircle(canvas, rect)
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            dofLayers?.endAndDraw(canvas)
        }
        if (chromaOn) drawChromaticFringes(canvas, resources.displayMetrics.density, dofTransition)
        mPaintIcons?.alpha = DepthOfField.OPAQUE_ALPHA
        // FISH-042 rev2: one pulse when the sharp cluster changes size (before the hover haptic so it can suppress it).
        if (clusterOn) finishClusterFrame()
        mMustVibrate = if (selectIndex >= 0) {
            selectIndex != mSelectIndex
        } else {
            false
        }
        if (!mAnimationHiding) {
            mSelectIndex = selectIndex
        }
        if (hoverMagnifyOn) {
            mHoverMagnifyTracker.onFrame(
                mHoverMagnifyTestIndex ?: selectIndex,
                mHoverMagnifyTestSpeed ?: mSnapTracker.speedDpPerS(frameTimeMs),
                frameTimeMs
            )
        }
        if (mDrawType == DrawType.APPS) {
            performHoverVibration()
        }
        if (mRectToSelect != null && mDrawType == DrawType.APPS && mApps != null && mSelectIndex >= 0) {
            val labelRect = magnifiedRectOf(mRectToSelect, hoverMagnifyOn, frameTimeMs)
            drawFocusHalo(canvas, labelRect)
            drawAppName(canvas, labelRect)
        }
        drawFocusRing(canvas)
        // FISH-041: the lagged centre needs frames after the finger stops; one request per frame until it settles.
        if (inertiaOn && !LensInertia.isSettled(mVisualX, mVisualY, targetCenterX, targetCenterY)) postInvalidateOnAnimation()
        // FISH-044: a paused finger sends no events but its speed keeps falling, so the pull keeps growing.
        else if (snapOn && mSnapTestSpeedDpPerS == null && mSnapTracker.needsRedraw(SystemClock.uptimeMillis())) postInvalidateOnAnimation()
        // FISH-046: a resting finger sends no events, so the dwell and the ramp need frames of their own.
        else if (hoverMagnifyOn && mHoverMagnifyTestNow == null && mHoverMagnifyTracker.needsRedraw(selectIndex, frameTimeMs)) postInvalidateOnAnimation()
    }

    /**
     * FISH-041: one exponential step of the lagged centre towards the finger, or a snap onto it when inertia is off,
     * so the first inertia frame of a pan starts from the finger and a release leaves nothing behind. No allocation.
     */
    private fun updateLensInertia(on: Boolean, fingerX: Float, fingerY: Float) {
        if (!on) {
            mVisualX = fingerX
            mVisualY = fingerY
            mInertiaActive = false
            mInertiaLastFrameNanos = 0L
            return
        }
        val now = System.nanoTime()
        if (!mInertiaActive) {
            mVisualX = fingerX
            mVisualY = fingerY
            mInertiaActive = true
        } else if (mInertiaLastFrameNanos != 0L) {
            val dtMs = (now - mInertiaLastFrameNanos) / NANOS_PER_MILLI
            mVisualX = LensInertia.step(mVisualX, fingerX, dtMs)
            mVisualY = LensInertia.step(mVisualY, fingerY, dtMs)
        }
        mInertiaLastFrameNanos = now
    }

    /** FISH-046: the selected icon's rect with the hover scale applied, so halo and label follow the drawn icon. */
    private fun magnifiedRectOf(selected: RectF?, on: Boolean, nowMs: Long): RectF? {
        if (selected == null || !on) return selected
        val scale = mHoverMagnifyTracker.scaleFor(mSelectIndex, nowMs)
        if (scale <= 1f) return selected
        mMagnifyRect.set(selected)
        val grow = (scale - 1f) * selected.width() / 2f
        mMagnifyRect.inset(-grow, -grow)
        return mMagnifyRect
    }

    private fun resetFocusSnap() {
        mSnapTracker.reset()
        mHoverMagnifyTracker.reset()
        mHoverMagnifyTestPanning = null
        mHoverMagnifyTestIndex = null
        mHoverMagnifyTestSpeed = null
        mHoverMagnifyTestNow = null
        mSnapTestPanning = null
        mSnapTestSpeedDpPerS = null
    }

    private fun resetLensInertia() {
        mVisualX = -Float.MAX_VALUE
        mVisualY = -Float.MAX_VALUE
        mInertiaLastFrameNanos = 0L
        mInertiaActive = false
        mInertiaTestPanning = null
    }

    /** The per-cell warp: writes the rect of [baseRect] warped around the lens centre into [out]. No allocation. */
    private fun calculateWarpedRect(
        out: RectF,
        baseRect: RectF,
        lensProfile: LensProfile,
        centerX: Float,
        centerY: Float,
        warpMultiplier: Float,
        scaleFactor: Float,
        distortionFactor: Float,
        lensHood: Float
    ) {
        val shiftedCenterX = lensProfile.shiftX(centerX, baseRect.centerX(), width.toFloat(), warpMultiplier, distortionFactor, lensHood)
        val shiftedCenterY = lensProfile.shiftY(centerY, baseRect.centerY(), height.toFloat(), warpMultiplier, distortionFactor, lensHood)
        val scaledCenterX = lensProfile.scaleX(
            centerX, baseRect.centerX(), baseRect.width(), width.toFloat(), warpMultiplier, scaleFactor, distortionFactor, lensHood
        )
        val scaledCenterY = lensProfile.scaleY(
            centerY, baseRect.centerY(), baseRect.height(), height.toFloat(), warpMultiplier, scaleFactor, distortionFactor, lensHood
        )
        val newSize = LensProfile.sizeFor(lensProfile, scaledCenterX, shiftedCenterX, scaledCenterY, shiftedCenterY)
        if (distortionFactor > 0.0f && scaleFactor > 0.0f) {
            UtilCalculator.calculateRect(out, shiftedCenterX, shiftedCenterY, newSize)
        } else if (distortionFactor > 0.0f && scaleFactor == 0.0f) {
            UtilCalculator.calculateRect(out, shiftedCenterX, shiftedCenterY, baseRect.width())
        }
    }

    /** FISH-039: one frame's colour and alpha; the colour is the highlight onDraw already resolved this frame. */
    private fun prepareFocusPeakingPaint(alpha: Int) {
        val paint = mPaintFocusPeaking ?: return
        paint.color = mPaintNewAppTag?.color ?: paint.color
        paint.alpha = alpha
    }

    /** FISH-040: per-frame reset of the selector and the probes; allocates nothing. */
    private fun prepareChromaticAberration() {
        mChromaTop.reset()
        mChromaDrawn = 0
        mChromaOffsetPx = 0f
        mChromaLastAlpha = 0
    }

    /**
     * FISH-040: second pass after the icon loop. For each selected (farthest) icon draw a red-only copy shifted outward
     * from the touch and a blue-only copy shifted inward, both added onto the canvas. Uses only view-owned objects.
     */
    private fun drawChromaticFringes(canvas: Canvas, density: Float, transition: Float) {
        val red = mPaintChromaRed ?: return
        val blue = mPaintChromaBlue ?: return
        val list = mApps ?: return
        for (slot in 0 until mChromaTop.count) {
            val cell = mChromaTop.indexAt(slot)
            val app = list.getOrNull(cell) ?: continue
            val bitmap = com.mckimquyen.app.RAppsSingleton.instance.getAppIcon(app.iconCacheKey)
            if (bitmap == null || bitmap.isRecycled) continue
            val offset = ChromaticAberration.offsetPx(mChromaDistances[slot], transition, density)
            if (offset <= 0f) continue
            val rect = mChromaRects[slot]
            ChromaticAberration.direction(mOpticX, mOpticY, rect.centerX(), rect.centerY(), mChromaDirection)
            val dx = mChromaDirection[0] * offset
            val dy = mChromaDirection[1] * offset
            mScratchIconSourceRect.set(0, 0, bitmap.width, bitmap.height)
            red.alpha = mChromaAlphas[slot]
            mScratchChromaRect.set(rect)
            mScratchChromaRect.offset(dx, dy)
            canvas.drawBitmap(bitmap, mScratchIconSourceRect, mScratchChromaRect, red)
            blue.alpha = mChromaAlphas[slot]
            mScratchChromaRect.set(rect)
            mScratchChromaRect.offset(-dx, -dy)
            canvas.drawBitmap(bitmap, mScratchIconSourceRect, mScratchChromaRect, blue)
            if (offset > mChromaOffsetPx) mChromaOffsetPx = offset
            mChromaLastAlpha = mChromaAlphas[slot]
            if (mChromaDrawn < mChromaDrawnIndices.size) mChromaDrawnIndices[mChromaDrawn] = cell
            mChromaDrawn++
        }
    }

    /** FISH-039: bold outline around one sharp icon; reuses one Paint, no per-frame allocation. */
    private fun drawFocusPeakingRing(canvas: Canvas, rect: RectF) {
        val paint = mPaintFocusPeaking ?: return
        canvas.drawCircle(rect.centerX(), rect.centerY(), rect.width() / 2f + mFocusPeakingPaddingPx, paint)
    }

    /** FISH-024: thin accent ring around the magnified icon; reuses one Paint, no per-frame allocation. */
    private fun drawFocusHalo(canvas: Canvas, rect: RectF?) {
        val us = mUtilSettings ?: return
        if (!shouldDrawFocusHalo(
                us.getBoolean(UtilSettings.KEY_SHOW_FOCUS_HALO),
                us.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE)
            )
        ) return
        val r = rect ?: return
        val paint = mPaintFocusHalo ?: return
        mHaloRectForTest.set(r)
        focusHaloDrawCallCount++
        val radius = r.width() / 2f + resources.getDimension(R.dimen.padding_focus_halo)
        canvas.drawCircle(r.centerX(), r.centerY(), radius, paint)
    }

    private fun drawAppIcon(
        canvas: Canvas,
        rect: RectF,
        index: Int,
    ) {
        mApps?.let { list ->
            if (index < list.size) {
                val app = list[index]
                // Fetch icon from cache on-the-fly (Fix 5.1)
                // CORE-002: keyed by iconCacheKey, not packageName (see BitmapCache.buildKey)
                val appIcon = com.mckimquyen.app.RAppsSingleton.instance.getAppIcon(app.iconCacheKey)
                
                if (appIcon != null && !appIcon.isRecycled) {
                    mScratchIconSourceRect.set(0, 0, appIcon.width, appIcon.height)
                    canvas.drawBitmap(appIcon, mScratchIconSourceRect, rect, mPaintIcons)
                } else {
                    requestIconReload(app)
                }

                if (app.installDate >= System.currentTimeMillis() - UtilSettings.SHOW_NEW_APP_TAG_DURATION
                    && app.openCount == 0L
                ) {
                    drawNewAppTag(canvas, rect)
                }

                if (shouldDrawNotificationBadge(mShowNotificationBadgesThisFrame, app.notificationCount)) {
                    drawNotificationBadge(canvas, rect, app.notificationCount)
                }
            }
        }
    }

    /**
     * PERF-002: BitmapCache trims/clears entries under memory pressure with no other source
     * of truth for the bitmap (App.icon is nulled out after the initial load to avoid holding
     * it twice - see TaskSortApps), so a cache miss here must reload from PackageManager/the
     * active icon pack instead of leaving that grid cell permanently blank.
     */
    private fun requestIconReload(app: App) {
        val iconCacheKey = app.iconCacheKey
        if (iconCacheKey.isEmpty() || iconCacheKey in mIconReloadsFailed || !mIconReloadsInFlight.add(iconCacheKey)) return
        iconReloadAttemptsForTest++
        val application = context?.applicationContext as? android.app.Application ?: run {
            mIconReloadsInFlight.remove(iconCacheKey)
            return
        }
        com.mckimquyen.app.ApplicationScope.scope.launch {
            try {
                val icon = UtilApp.loadSingleAppIcon(
                    application, app.packageName.toString(), app.iconResId, app.name.toString(), app.userId
                )
                if (icon != null) {
                    com.mckimquyen.app.RAppsSingleton.instance.setAppIcon(iconCacheKey, icon)
                    invalidate()
                } else {
                    mIconReloadsFailed.add(iconCacheKey)
                }
            } catch (e: Exception) {
                mIconReloadsFailed.add(iconCacheKey)
                // A background icon reload must never crash the launcher; that grid cell just
                // stays blank until the next full app-list refresh, same as before PERF-002.
                android.util.Log.e("LensView", "Icon reload failed for $iconCacheKey", e)
            } finally {
                mIconReloadsInFlight.remove(iconCacheKey)
            }
        }
    }

    private fun drawCircle(
        canvas: Canvas,
        rect: RectF,
    ) {
        mPaintCircles?.let {
            canvas.drawCircle(rect.centerX(), rect.centerY(), rect.width() / 2.0f, it)
        }
    }

    private fun drawAppName(
        canvas: Canvas,
        rect: RectF?,
    ) {
        mNeighbourLabelsDrawn = 0
        mUtilSettings?.let { us ->
            if (shouldDrawAppNameLabel(
                    us.getBoolean(UtilSettings.KEY_SHOW_NAME_APP_HOVER),
                    us.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE),
                    mMoving
                )
            ) {
                mApps?.let { list ->
                    val app = list.getOrNull(mSelectIndex) ?: return
                    rect?.let { r ->
                        mPaintText?.let { p ->
                            val labelY = r.top - resources.getDimension(R.dimen.margin_lens_text)
                            canvas.drawText(app.label.toString(), r.centerX(), labelY, p)
                            if (NeighbourLabels.shouldApply(
                                    neighbourLabelsEnabled,
                                    us.getBoolean(UtilSettings.KEY_SHOW_NAME_APP_HOVER),
                                    us.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE),
                                    mMoving
                                )
                            ) {
                                val cols = mGridCache.grid?.itemCountHorizontal ?: 0
                                val n = NeighbourLabels.neighbours(mSelectIndex, cols, list.size, mNeighbourScratch)
                                val gapPx = NeighbourLabels.GAP_DP * resources.displayMetrics.density
                                val selectedWidth = p.measureText(app.label.toString())
                                val previousAlpha = p.alpha
                                p.alpha = NeighbourLabels.ALPHA
                                for (slot in 0 until n) {
                                    val cell = mNeighbourScratch[slot]
                                    val nb = mDrawnRectsForTest.getOrNull(cell) ?: continue
                                    val label = list.getOrNull(cell)?.label as? String ?: continue
                                    if (NeighbourLabels.fits(r.centerX(), nb.centerX(), selectedWidth, p.measureText(label), gapPx)) {
                                        canvas.drawText(label, nb.centerX(), nb.top - resources.getDimension(R.dimen.margin_lens_text), p)
                                        mNeighbourLabelsDrawn++
                                    }
                                }
                                p.alpha = previousAlpha
                            }
                        }
                    }
                }
            }
        }
    }

    /** FISH-048: a small dot on the icon's top-left corner, sized from the warped rect; reuses one Paint, allocates nothing. */
    private fun drawRecentDot(canvas: Canvas, rect: RectF) {
        val paint = mPaintRecentDot ?: return
        val radius = RecentDots.radiusPx(rect.width(), resources.displayMetrics.density)
        if (radius <= 0f) return
        canvas.drawCircle(rect.left + radius, rect.top + radius, radius, paint)
        mRecentDotsDrawn++
    }

    /** FISH-048: marks which cells hold one of the newest launches; done once per touch, never in the draw path. */
    private fun refreshRecentDotCells() {
        val list = mApps
        val us = mUtilSettings
        // Read the switch from settings here: this runs on ACTION_DOWN, before LensAnimation has sampled its cached copy for this gesture.
        if (list == null || us == null || !us.getBoolean(UtilSettings.KEY_RECENT_DOTS)) {
            clearRecentDotCells()
            return
        }
        val keys = com.mckimquyen.search.SearchHistoryStore(context).recentKeysSince(RecentDots.WINDOW_MS, RecentDots.MAX_DOTS)
        if (mRecentDotCells.size != list.size) mRecentDotCells = BooleanArray(list.size) else mRecentDotCells.fill(false)
        if (keys.isEmpty()) return
        for (i in list.indices) {
            if (com.mckimquyen.search.AppSearchEngine.componentKey(list[i]) in keys) mRecentDotCells[i] = true
        }
    }

    private fun clearRecentDotCells() {
        mRecentDotCells.fill(false)
        mRecentDotsDrawn = 0
    }

    private fun drawNewAppTag(
        canvas: Canvas,
        rect: RectF,
    ) {
        mUtilSettings?.let { us ->
            if (shouldDrawNewAppTag(
                    us.getBoolean(UtilSettings.KEY_SHOW_NEW_APP_TAG),
                    us.getBoolean(UtilSettings.KEY_CLEAN_LENS_MODE)
                )
            ) {
                mPaintNewAppTag?.let { p ->
                    canvas.drawCircle(
                        rect.centerX(),
                        rect.bottom + resources.getDimension(R.dimen.margin_new_app_tag),
                        resources.getDimension(R.dimen.radius_new_app_tag),
                        p
                    )
                }
            }
        }
    }

    private fun drawNotificationBadge(canvas: Canvas, rect: RectF, count: Int) {
        badgeDrawCallCount++
        val radius = resources.getDimension(R.dimen.radius_notification_badge)
        // Badge overlaps the icon's top-right corner instead of covering its center: half inside,
        // half outside, matching the Apps-tab TextView's negative-margin placement.
        val cx = rect.right
        val cy = rect.top
        mPaintBadgeBackground?.let { canvas.drawCircle(cx, cy, radius, it) }
        mPaintBadgeText?.let { p ->
            val label = com.mckimquyen.util.NotificationBadgeFormatter.format(count)
            canvas.drawText(label, cx, cy - (p.ascent() + p.descent()) / 2, p)
        }
    }

    private fun performIntensityHaptic() {
        val level = mUtilSettings?.getHapticIntensity() ?: HapticIntensity.DEFAULT

        // API 26+: use VibrationEffect for duration/amplitude control
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val vibrator = vibratorProvider?.invoke()
                ?: context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

            if (vibrator != null && vibrator.hasVibrator()) {
                try {
                    val effect = VibrationEffect.createOneShot(
                        level.duration,
                        level.amplitude
                    )
                    vibrator.vibrate(effect)
                    onHapticPerformed?.invoke(level.amplitude) // encode amplitude in seam for test verification
                } catch (e: Exception) {
                    // Gracefully handle any vibrator errors
                }
            }
        } else {
            // API 25: fallback to performHapticFeedback (acceptable baseline per FISH-017)
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onHapticPerformed?.invoke(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    /** FISH-042 rev2: end-of-frame decision; one LIGHT pulse when the sharp cluster changed size. No allocation. */
    private fun finishClusterFrame() {
        if (mClusterTracker.endFrame(android.os.SystemClock.uptimeMillis())) {
            performLightHaptic()
            mBoundaryHapticFired = true
        }
    }

    /** FISH-042: fixed LIGHT pulse, independent of the user's chosen haptic level. */
    private fun performLightHaptic() {
        val level = SharpCluster.pulseIntensity(mUtilSettings?.getHapticIntensity() ?: HapticIntensity.DEFAULT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val vibrator = vibratorProvider?.invoke()
                ?: context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (vibrator != null && vibrator.hasVibrator()) {
                try {
                    val effect = VibrationEffect.createOneShot(level.duration, level.amplitude)
                    vibrator.vibrate(effect)
                    onHapticPerformed?.invoke(level.amplitude)
                } catch (_: Exception) {}
            }
        } else {
            performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            onHapticPerformed?.invoke(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }

    private fun performHoverVibration() {
        if (mInsideRect) {
            if (mMustVibrate) {
                mUtilSettings?.let { us ->
                    if (us.getBoolean(UtilSettings.KEY_VIBRATE_APP_HOVER)
                        && !mAnimationHiding
                        && !(mGestureReduceMotion ?: LensPhysicsPolicy.shouldReduceLensMotion(context))
                    ) {
                        if (!mBoundaryHapticFired) performIntensityHaptic()
                    }
                }
                mMustVibrate = false
            }
        } else {
            mMustVibrate = true
        }
    }

    private fun performLaunchVibration() {
        if (mInsideRect) {
            if (mUtilSettings?.getBoolean(UtilSettings.KEY_VIBRATE_APP_LAUNCH) == true
                && mGestureReduceMotion != true
            ) {
                performIntensityHaptic()
            }
        }
    }

    private fun launchApp(app: App? = mApps?.getOrNull(mSelectIndex)) {
        if (mPackageManager == null || app == null) return
        val bounds = mRectToSelect?.let {
            Rect(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt())
        }
        appLauncherForTest?.let { it(app.packageName.toString(), app.name.toString()); return }
        UtilApp.launchComponent(
            context,
            app.packageName as String?,
            app.label.toString(),
            app.name as String?,
            this,
            bounds,
            app.userId
        )
    }

    private inner class LensAnimation(private val mShow: Boolean) : Animation() {
        init {
            interpolator = AccelerateDecelerateInterpolator()
            mReduceMotion = mGestureReduceMotion ?: LensPhysicsPolicy.shouldReduceLensMotion(context)
            depthOfFieldEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_DEPTH_OF_FIELD)
                ?: UtilSettings.DEFAULT_DEPTH_OF_FIELD
            lensVignetteEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_LENS_VIGNETTE)
                ?: UtilSettings.DEFAULT_LENS_VIGNETTE
            chromaticAberrationEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_CHROMATIC_ABERRATION)
                ?: UtilSettings.DEFAULT_CHROMATIC_ABERRATION
            lensInertiaEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_LENS_INERTIA)
                ?: UtilSettings.DEFAULT_LENS_INERTIA
            focusSnapEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_FOCUS_SNAP)
                ?: UtilSettings.DEFAULT_FOCUS_SNAP
            hoverMagnifyEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_FOCUS_MAGNIFY)
                ?: UtilSettings.DEFAULT_FOCUS_MAGNIFY
            neighbourLabelsEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_NEIGHBOUR_LABELS)
                ?: UtilSettings.DEFAULT_NEIGHBOUR_LABELS
            recentDotsEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_RECENT_DOTS)
                ?: UtilSettings.DEFAULT_RECENT_DOTS
            focusPeakingEnabled = mUtilSettings?.getBoolean(UtilSettings.KEY_FOCUS_PEAKING)
                ?: UtilSettings.DEFAULT_FOCUS_PEAKING
            mUtilSettings?.let {
                duration = if (mReduceMotion) {
                    0L
                } else {
                    it.getLong(UtilSettings.KEY_ANIMATION_TIME)
                }
            }
            setAnimationListener(object : AnimationListener {
                override fun onAnimationStart(animation: Animation) {
                    if (!mShow) {
                        mAnimationHiding = true
                        mPaintText?.clearShadowLayer()
                    } else {
                        mAnimationHiding = false
                    }
                }

                override fun onAnimationEnd(animation: Animation) {
                    if (!mShow) {
                        // A new touch can start during the hide animation and clears mSelectIndex, so launch the app
                        // that was selected at release and leave the new touch point alone.
                        if (!mLaunchSuppressed) launchApp(mHideLaunchApp)
                        if (!mPressed) {
                            mTouchX = -Float.MAX_VALUE
                            mTouchY = -Float.MAX_VALUE
                        }
                        mAnimationHiding = false
                    } else {
                        mPaintText?.setShadowLayer(
                            resources.getDimension(R.dimen.shadow_text),
                            resources.getDimension(R.dimen.shadow_text),
                            resources.getDimension(R.dimen.shadow_text),
                            ContextCompat.getColor(context, R.color.colorShadow)
                        )
                    }
                }

                override fun onAnimationRepeat(animation: Animation) {}
            })
        }

        override fun applyTransformation(interpolatedTime: Float, t: Transformation) {
            super.applyTransformation(interpolatedTime, t)
            if (mShow) {
                mAnimationMultiplier = interpolatedTime
                mUtilSettings?.let { us ->
                    mPaintTouchSelection?.color =
                        us.highlightColorInt()
                }
                mPaintTouchSelection?.alpha = (255.0f * interpolatedTime).toInt()
                updateFocusHaloPaint((255.0f * interpolatedTime).toInt())
                mPaintText?.alpha = (255.0f * interpolatedTime).toInt()
            } else {
                mAnimationMultiplier = 1.0f - interpolatedTime
                mUtilSettings?.let { us ->
                    mPaintTouchSelection?.color =
                        us.highlightColorInt()
                }
                mPaintTouchSelection?.alpha = (255.0f * (1.0f - interpolatedTime)).toInt()
                updateFocusHaloPaint((255.0f * (1.0f - interpolatedTime)).toInt())
                mPaintText?.alpha = (255.0f * (1.0f - interpolatedTime)).toInt()
            }
            postInvalidate()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        mIsDetachingFromWindow = true
        try {
            // UI-022: a pending long-press Runnable must never fire (and show a PopupMenu) after
            // this view is detached/destroyed.
            mLongPressHandler.removeCallbacks(mLongPressRunnable)
            resetFocusRing()
            mFocusRingExecutor?.shutdownNow()
            mFocusRingExecutor = null
            resetSearchSwipeState()
            // UI-025: an open icon menu is a window owned by this view; it and its anchor must not
            // outlive the view (rotation, page recycle, Activity destroy).
            mQuickActionsMenu?.dismiss()
            removeQuickActionsAnchor()
            mQuickActionsMenu = null
            mMoveTargetDialog?.dismiss()
            mMoveTargetDialog = null
            // Fix BUG-05: Cancel animation đang chạy để tránh AnimationListener callback
            // vào LensView (inner class giữ outer reference) sau khi view bị detach/destroy
            clearAnimation()
            // BUG-019: a stale touch/selection/gesture state must not survive into the next attach
            // of this SAME instance, and the accessibility delegate this view installed on itself
            // must not outlive it either.
            resetTouchState()
            // ViewCompat.setAccessibilityDelegate(this, null) does NOT clear it: AndroidX swaps a
            // previously-installed compat delegate for a neutral no-op one instead of a real null,
            // so hasAccessibilityDelegate() stays true. Call the framework setter directly.
            setAccessibilityDelegate(null)
            // Null toàn bộ references để GC thu hồi
            onHapticPerformed = null
            onEdgeSwipeListener = null
            vibratorProvider = null  // FISH-020: null the test seam
            onCurvatureAdjustedListener = null
            onEmptySpaceLongPressListener = null
            onSearchSwipeDownListener = null
            onAppMovedToLensListener = null
            onAppDragStartListener = null
            onRingRotatedListener = null
            mRingPending = null
            mFocusPeakingRings = 0
            mFocusPeakingAlpha = 0
            mChromaDrawn = 0
            mChromaTop.reset()
            mHoldIndex = -1
            mDragStarted = false
            mApps = null
            mUtilSettings = null
            mPackageManager = null
            mAccessibilityHelper = null
            // PERF-001: drop the cached grid/base-rects too, they're only valid for this view instance.
            mGridCache.clear()
            // FISH-007: free the blur layers' GPU display lists.
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                mDofLayers?.discard()
            }
        } finally {
            mIsDetachingFromWindow = false
        }
    }
}
