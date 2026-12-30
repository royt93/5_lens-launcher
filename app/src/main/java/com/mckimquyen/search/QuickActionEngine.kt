package com.mckimquyen.search

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.AlarmClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.mckimquyen.util.UtilSettings
import java.util.Locale

/**
 * SEARCH-002: pure, deterministic quick actions surfaced above normal app search results -
 * calculator, offline unit conversion, timer quick-set, battery %, and system Settings
 * deep-links. Tried in that fixed priority order; the first match wins. Malformed/ambiguous
 * input returns null, which callers must treat as "fall through to normal app search" - this
 * engine never throws.
 */
sealed class QuickAction {
    /** A value to display (and offer to copy) - calculator result, converted unit, battery %. */
    data class Info(val label: String, val value: String) : QuickAction()

    /** A value that launches an Intent when tapped - timer quick-set, Settings deep-link. */
    data class Action(val label: String, val intent: Intent) : QuickAction()

    /** SEARCH-004: bật/tắt đèn pin - side effect (CameraManager.setTorchMode), not an Intent, so
     *  ActHome owns the tap behavior directly instead of this engine building an Intent for it. */
    data class FlashlightToggle(val label: String) : QuickAction()

    /** SEARCH-004: wifi SSID needs ACCESS_FINE_LOCATION not yet granted - tapping requests it
     *  (ActHome owns the request flow); once granted, resolve() returns [Info] with the real
     *  SSID instead. */
    data class WifiSsidPermissionRequest(val label: String) : QuickAction()

    /** SEARCH-007: Do Not Disturb special access (NotificationManager.isNotificationPolicyAccessGranted())
     *  not yet granted - tapping opens Settings' access screen (ActHome owns the request flow).
     *  [previouslyRequested] only changes the row's copy ("tap to allow" vs "still denied, tap to
     *  allow") - it never hides the row, unlike [WifiSsidPermissionRequest]'s runtime-permission
     *  decline memory, since there is no OS popup here to avoid re-nagging with. */
    data class DndAccessRequest(val label: String, val previouslyRequested: Boolean) : QuickAction()

    /** SEARCH-007: access already granted - tapping toggles Do Not Disturb on/off. [isOn] reflects
     *  the real current NotificationManager.getCurrentInterruptionFilter() state, not a cached guess. */
    data class DndToggle(val label: String, val isOn: Boolean) : QuickAction()
}

object QuickActionEngine {
    private const val SMALL_VALUE = 0.01
    private const val SIGNIFICANT_DIGITS = 4


    @JvmStatic
    fun resolve(context: Context, query: CharSequence?): QuickAction? {
        val raw = query?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return null
        // UI-012: each quick-action type can be individually disabled in Settings.
        val settings = UtilSettings(context)
        fun enabled(key: String) = settings.getBoolean(key)
        return (if (enabled(UtilSettings.KEY_QUICK_ACTION_CALCULATOR)) resolveCalculator(raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_UNIT)) resolveUnitConversion(raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_TIMER)) resolveTimer(raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_BATTERY)) resolveBattery(context, raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_FLASHLIGHT)) resolveFlashlightToggle(context, raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_WIFI_SSID)) resolveWifiSsid(context, raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_DND)) resolveDnd(context, raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_SCAN)) resolveScan(context, raw) else null)
            ?: (if (enabled(UtilSettings.KEY_QUICK_ACTION_SETTINGS)) resolveSettingsShortcut(raw) else null)
    }

    // ==================================================================== Calculator

    private val CALCULATOR_ALLOWED_CHARS = Regex("^[0-9+\\-*/().\\s]+$")

    // A bare number (optionally negative) is not an "expression" - e.g. searching for an app
    // literally named "5" shouldn't be hijacked into showing a calculator result for "5".
    private const val MAX_NESTING = 64

    private val CALCULATOR_BARE_NUMBER = Regex("^\\s*-?[0-9]+(?:\\.[0-9]+)?\\s*$")

    internal fun resolveCalculator(raw: String): QuickAction.Info? {
        val trimmed = raw.trim()
        if (!CALCULATOR_ALLOWED_CHARS.matches(trimmed)) return null
        if (CALCULATOR_BARE_NUMBER.matches(trimmed)) return null
        val result = try {
            ExpressionEvaluator(trimmed).evaluate()
        } catch (e: ArithmeticException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        return QuickAction.Info(trimmed, formatNumber(result))
    }

    private val LONG_MIN_AS_DOUBLE = Long.MIN_VALUE.toDouble()
    private val LONG_LIMIT_AS_DOUBLE = Long.MAX_VALUE.toDouble()

    private fun formatNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return "?"
        return if (value >= LONG_MIN_AS_DOUBLE && value < LONG_LIMIT_AS_DOUBLE && value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else if (value != 0.0 && kotlin.math.abs(value) < SMALL_VALUE) {
            // Four decimals would show 0, or round 0.00006 up to 0.0001.
            java.math.BigDecimal(value).round(java.math.MathContext(SIGNIFICANT_DIGITS)).stripTrailingZeros().toPlainString()
        } else {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        }
    }

    /** Tiny recursive-descent evaluator for +,-,*,/ and parentheses. No dependency needed. */
    private class ExpressionEvaluator(private val text: String) {
        private var pos = 0
        private var depth = 0

        fun evaluate(): Double {
            val value = parseExpression()
            skipWhitespace()
            if (pos != text.length) throw IllegalArgumentException("trailing input at $pos")
            return value
        }

        private fun parseExpression(): Double {
            var value = parseTerm()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '+' -> { pos++; value += parseTerm() }
                    '-' -> { pos++; value -= parseTerm() }
                    else -> return value
                }
            }
        }

        private fun parseTerm(): Double {
            var value = parseFactor()
            while (true) {
                skipWhitespace()
                when (peek()) {
                    '*' -> { pos++; value *= parseFactor() }
                    '/' -> {
                        pos++
                        val divisor = parseFactor()
                        if (divisor == 0.0) throw ArithmeticException("division by zero")
                        value /= divisor
                    }
                    else -> return value
                }
            }
        }

        private fun parseFactor(): Double {
            skipWhitespace()
            if (peek() == '-') {
                pos++
                return -nested { parseFactor() }
            }
            if (peek() == '(') {
                pos++
                val value = nested { parseExpression() }
                skipWhitespace()
                if (peek() != ')') throw IllegalArgumentException("expected ')' at $pos")
                pos++
                return value
            }
            val start = pos
            while (pos < text.length && (text[pos].isDigit() || text[pos] == '.')) pos++
            if (start == pos) throw IllegalArgumentException("expected number at $pos")
            return text.substring(start, pos).toDouble()
        }

        private inline fun <T> nested(block: () -> T): T {
            if (++depth > MAX_NESTING) throw IllegalArgumentException("nesting too deep at $pos")
            try {
                return block()
            } finally {
                depth--
            }
        }

        private fun skipWhitespace() {
            while (pos < text.length && text[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = if (pos < text.length) text[pos] else null
    }

    // ==================================================================== Unit conversion

    private val UNIT_CONVERSION_PATTERN = Regex(
        "^(-?[0-9]+(?:\\.[0-9]+)?)\\s*([a-zA-ZÀ-ỹ°]+)\\s+(?:to|sang|->|=>)\\s+([a-zA-ZÀ-ỹ°]+)$",
        RegexOption.IGNORE_CASE
    )

    private val LENGTH_TO_METERS = mapOf(
        "mm" to 0.001, "cm" to 0.01, "m" to 1.0, "km" to 1000.0,
        "in" to 0.0254, "ft" to 0.3048, "yd" to 0.9144, "mi" to 1609.344
    )
    private val WEIGHT_TO_GRAMS = mapOf(
        "mg" to 0.001, "g" to 1.0, "kg" to 1000.0, "lb" to 453.592, "oz" to 28.3495
    )
    private val TEMPERATURE_UNITS = setOf("c", "celsius", "f", "fahrenheit", "k", "kelvin")

    internal fun resolveUnitConversion(raw: String): QuickAction.Info? {
        val match = UNIT_CONVERSION_PATTERN.matchEntire(raw.trim()) ?: return null
        val amount = match.groupValues[1].toDoubleOrNull() ?: return null
        val fromUnit = AppSearchEngine.normalize(match.groupValues[2]).replace(" ", "").replace("°", "")
        val toUnit = AppSearchEngine.normalize(match.groupValues[3]).replace(" ", "").replace("°", "")

        val result = when {
            fromUnit in TEMPERATURE_UNITS || toUnit in TEMPERATURE_UNITS ->
                convertTemperature(amount, fromUnit, toUnit)
            LENGTH_TO_METERS.containsKey(fromUnit) || LENGTH_TO_METERS.containsKey(toUnit) ->
                convertUsing(LENGTH_TO_METERS, amount, fromUnit, toUnit)
            WEIGHT_TO_GRAMS.containsKey(fromUnit) || WEIGHT_TO_GRAMS.containsKey(toUnit) ->
                convertUsing(WEIGHT_TO_GRAMS, amount, fromUnit, toUnit)
            else -> null
        } ?: return null

        return QuickAction.Info(raw.trim(), "${formatNumber(result)} ${match.groupValues[3].trim()}")
    }

    private fun convertUsing(table: Map<String, Double>, amount: Double, from: String, to: String): Double? {
        val fromFactor = table[from] ?: return null
        val toFactor = table[to] ?: return null
        return amount * fromFactor / toFactor
    }

    private fun convertTemperature(amount: Double, from: String, to: String): Double? {
        val celsius = when (from) {
            "c", "celsius" -> amount
            "f", "fahrenheit" -> (amount - 32.0) * 5.0 / 9.0
            "k", "kelvin" -> amount - 273.15
            else -> return null
        }
        return when (to) {
            "c", "celsius" -> celsius
            "f", "fahrenheit" -> celsius * 9.0 / 5.0 + 32.0
            "k", "kelvin" -> celsius + 273.15
            else -> null
        }
    }

    // ==================================================================== Timer quick-set

    private val TIMER_PATTERN = Regex(
        "\\s*(?:hẹn giờ|hen gio|đặt hẹn giờ|dat hen gio|timer|set timer(?:\\s+for)?)\\s+([0-9]+)\\s*(phút|phut|minutes?|mins?|m|giờ|gio|hours?|hrs?|h|giây|giay|seconds?|secs?|s)?\\s*",
        RegexOption.IGNORE_CASE
    )
    private const val SECONDS_PER_MINUTE = 60
    private const val SECONDS_PER_HOUR = 3600
    // AlarmClock.EXTRA_LENGTH accepts 1..86400 seconds
    private const val MAX_TIMER_SECONDS = 86_400L

    internal fun resolveTimer(raw: String): QuickAction.Action? {
        val match = TIMER_PATTERN.matchEntire(raw) ?: return null
        val amount = match.groupValues[1].toIntOrNull() ?: return null
        if (amount <= 0) return null
        val unit = AppSearchEngine.normalize(match.groupValues[2])
        val seconds = when {
            unit.startsWith("gia") || unit.startsWith("giâ") || unit.startsWith("second") || unit.startsWith("sec") || unit == "s" -> amount.toLong()
            unit.startsWith("gi") || unit.startsWith("hour") || unit == "h" || unit.startsWith("hr") -> amount.toLong() * SECONDS_PER_HOUR
            else -> amount.toLong() * SECONDS_PER_MINUTE
        }
        if (seconds > MAX_TIMER_SECONDS) return null
        val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
            putExtra(AlarmClock.EXTRA_LENGTH, seconds.toInt())
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
        }
        return QuickAction.Action(raw.trim(), intent)
    }

    // ==================================================================== Battery %

    private val BATTERY_KEYWORDS = setOf(
        "pin", "battery", "pin dien thoai", "battery level", "phan tram pin",
        "battery percentage", "muc pin", "pin may"
    )

    internal fun resolveBattery(context: Context, raw: String): QuickAction.Info? {
        val normalized = AppSearchEngine.normalize(raw)
        if (normalized !in BATTERY_KEYWORDS) return null
        val batteryStatus = context.applicationContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        ) ?: return null
        val level = batteryStatus.getIntExtra("level", -1)
        val scale = batteryStatus.getIntExtra("scale", -1)
        if (level < 0 || scale <= 0) return null
        val percent = (level * 100 / scale.toFloat()).toInt()
        return QuickAction.Info(raw.trim(), "$percent%")
    }

    // ==================================================================== Settings shortcuts

    // Owner-reviewable table; some Settings.ACTION_* constants get deprecated across API levels,
    // so this deserves an occasional look when bumping compileSdk/targetSdk.
    // UI-016: expanded from 16 to ~45 keywords after the owner asked for "Spotlight-like search
    // everything" - true dynamic indexing of Settings' own preference screens is NOT possible for
    // a third-party app (no public API for it; that's why every third-party launcher, Nova/
    // Lawnchair included, ships a hardcoded keyword table like this one instead of a real index).
    // This is that same approach, just covering many more of the settings screens people
    // actually search for. InlinedApi suppressed: these are just string constants (safe to
    // reference on any API level) - a device too old to have the matching Settings screen just
    // won't resolve the Intent, already handled by the ActivityNotFoundException catch at the
    // call site in ActHome, same as every other keyword in this table.
    @SuppressLint("InlinedApi")
    private val SETTINGS_KEYWORDS: Map<String, String> = mapOf(
        "wifi" to Settings.ACTION_WIFI_SETTINGS,
        "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS,
        "am luong" to Settings.ACTION_SOUND_SETTINGS,
        "volume" to Settings.ACTION_SOUND_SETTINGS,
        "sound" to Settings.ACTION_SOUND_SETTINGS,
        "hien thi" to Settings.ACTION_DISPLAY_SETTINGS,
        "display" to Settings.ACTION_DISPLAY_SETTINGS,
        "do sang" to Settings.ACTION_DISPLAY_SETTINGS,
        "brightness" to Settings.ACTION_DISPLAY_SETTINGS,
        "ngon ngu" to Settings.ACTION_LOCALE_SETTINGS,
        "language" to Settings.ACTION_LOCALE_SETTINGS,
        "vi tri" to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
        "location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS,
        "ngay gio" to Settings.ACTION_DATE_SETTINGS,
        "date time" to Settings.ACTION_DATE_SETTINGS,
        "mang" to Settings.ACTION_WIRELESS_SETTINGS,
        "network" to Settings.ACTION_WIRELESS_SETTINGS,
        "bao mat" to Settings.ACTION_SECURITY_SETTINGS,
        "security" to Settings.ACTION_SECURITY_SETTINGS,
        "bo nho" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
        "storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
        "tiet kiem pin" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
        "battery saver" to Settings.ACTION_BATTERY_SAVER_SETTINGS,
        "thong bao" to Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS,
        "notification" to Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS,
        "notifications" to Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS,
        "tro nang" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
        "accessibility" to Settings.ACTION_ACCESSIBILITY_SETTINGS,
        "che do may bay" to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
        "airplane mode" to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
        "nfc" to Settings.ACTION_NFC_SETTINGS,
        "vpn" to Settings.ACTION_VPN_SETTINGS,
        "quan ly ung dung" to Settings.ACTION_APPLICATION_SETTINGS,
        "app manager" to Settings.ACTION_APPLICATION_SETTINGS,
        "nha phat trien" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
        "developer options" to Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS,
        "dong bo" to Settings.ACTION_SYNC_SETTINGS,
        "sync" to Settings.ACTION_SYNC_SETTINGS,
        "tai khoan" to Settings.ACTION_SYNC_SETTINGS,
        "accounts" to Settings.ACTION_SYNC_SETTINGS,
        "print" to Settings.ACTION_PRINT_SETTINGS,
        "ban phim" to Settings.ACTION_INPUT_METHOD_SETTINGS,
        "keyboard" to Settings.ACTION_INPUT_METHOD_SETTINGS,
        "thong tin may" to Settings.ACTION_DEVICE_INFO_SETTINGS,
        "about phone" to Settings.ACTION_DEVICE_INFO_SETTINGS,
        "cap nhat he thong" to Settings.ACTION_SYSTEM_UPDATE_SETTINGS,
        "system update" to Settings.ACTION_SYSTEM_UPDATE_SETTINGS
    )

    internal fun resolveSettingsShortcut(raw: String): QuickAction.Action? {
        val normalized = AppSearchEngine.normalize(raw)
        val action = SETTINGS_KEYWORDS[normalized] ?: return null
        return QuickAction.Action(raw.trim(), Intent(action))
    }

    // ==================================================================== Flashlight toggle

    private val FLASHLIGHT_KEYWORDS = setOf(
        "den pin", "flashlight", "flash light", "torch", "bat den pin", "tat den pin"
    )

    /**
     * SEARCH-004: unlike every other resolver here, this one has a permission gate with memory -
     * if [UtilSettings.KEY_FLASHLIGHT_PERMISSION_REQUESTED] is already true and CAMERA still
     * isn't granted, the owner said no once already, so this silently stops offering the action
     * (falls through to normal search) instead of nagging on every matching keystroke.
     */
    internal fun resolveFlashlightToggle(context: Context, raw: String): QuickAction.FlashlightToggle? {
        if (AppSearchEngine.normalize(raw) !in FLASHLIGHT_KEYWORDS) return null
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val alreadyAsked = PermissionAskedFlags.isAsked(context, UtilSettings.KEY_FLASHLIGHT_PERMISSION_REQUESTED)
        if (!granted && alreadyAsked) return null
        return QuickAction.FlashlightToggle(raw.trim())
    }

    // ==================================================================== Wifi SSID

    private val WIFI_SSID_KEYWORDS = setOf(
        "wifi ssid", "ten wifi", "wifi name", "current wifi", "mang wifi hien tai", "ten mang wifi"
    )

    /**
     * SEARCH-004: WifiInfo.getSSID() only returns the real network name (not "<unknown ssid>")
     * once the app also holds ACCESS_FINE_LOCATION - a deliberate Android privacy restriction,
     * not a bug. Same permission-gate-with-memory pattern as [resolveFlashlightToggle].
     */
    internal fun resolveWifiSsid(context: Context, raw: String): QuickAction? {
        if (AppSearchEngine.normalize(raw) !in WIFI_SSID_KEYWORDS) return null
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) {
            val alreadyAsked = PermissionAskedFlags.isAsked(context, UtilSettings.KEY_WIFI_SSID_PERMISSION_REQUESTED)
            return if (alreadyAsked) null else QuickAction.WifiSsidPermissionRequest(raw.trim())
        }
        val wifiManager = context.applicationContext
            .getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        val ssid = wifiManager.connectionInfo?.ssid?.trim('"')
        if (ssid.isNullOrEmpty() || ssid == "<unknown ssid>") return null
        return QuickAction.Info(raw.trim(), ssid)
    }

    // ==================================================================== Focus / Do Not Disturb

    private val DND_KEYWORDS = setOf(
        "dnd", "focus", "do not disturb", "khong lam phien", "tap trung", "che do tap trung"
    )

    /**
     * SEARCH-007: DND special access has no runtime-permission dialog - it's always a manual
     * Settings screen hop (ActHome.openDndAccessSettings()), so unlike [resolveFlashlightToggle]/
     * [resolveWifiSsid] there is no "already asked, stop nagging" hide - the row always tells the
     * user how to grant it, just with different copy depending on whether they've been sent there
     * before (see [QuickAction.DndAccessRequest]).
     */
    internal fun resolveDnd(context: Context, raw: String): QuickAction? {
        if (AppSearchEngine.normalize(raw) !in DND_KEYWORDS) return null
        val notificationManager = context.applicationContext
            .getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return null
        if (!notificationManager.isNotificationPolicyAccessGranted) {
            val previouslyRequested = PermissionAskedFlags.isAsked(context, UtilSettings.KEY_DND_PERMISSION_REQUESTED)
            return QuickAction.DndAccessRequest(raw.trim(), previouslyRequested)
        }
        val isOn = notificationManager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
        return QuickAction.DndToggle(raw.trim(), isOn)
    }

    // ==================================================================== QR/barcode scan

    private val SCAN_KEYWORDS = setOf(
        "scan", "qr", "barcode", "quet qr", "ma qr", "quet ma qr", "quet ma vach", "ma vach",
        "quet ma"
    )

    /**
     * SEARCH-008: same delegate-to-installed-app principle as SEARCH-006's web search fallback -
     * no ML Kit/ZXing dependency bundled here. `com.google.zxing.client.android.SCAN` is the
     * de-facto standard implicit action most third-party scanner apps register (ZXing's own
     * Barcode Scanner and its many compatible forks/clones); if nothing resolves it, falls back
     * to a Play Store search instead of silently no-op'ing. Reuses the plain [QuickAction.Action]
     * type - no new QuickAction subtype or ActHome UI wiring needed, this is exactly the same
     * shape as [resolveSettingsShortcut].
     */
    internal fun resolveScan(context: Context, raw: String): QuickAction.Action? {
        if (AppSearchEngine.normalize(raw) !in SCAN_KEYWORDS) return null
        val scanIntent = Intent("com.google.zxing.client.android.SCAN")
        val resolves = scanIntent.resolveActivity(context.packageManager) != null
        val intent = if (resolves) {
            scanIntent
        } else {
            Intent(Intent.ACTION_VIEW, "market://search?q=${Uri.encode("QR scanner")}&c=apps".toUri())
        }
        return QuickAction.Action(raw.trim(), intent)
    }
}
