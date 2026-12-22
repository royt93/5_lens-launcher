package com.mckimquyen.util

import androidx.preference.PreferenceManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.lang.reflect.Modifier

/**
 * A damaged preferences file (interrupted write, restore tool, manual edit) can leave a value of the wrong type under any key.
 * Most reads run in onCreate or onDraw, so one throwing getter would crash the app on every launch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class UtilSettingsWrongTypeTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val rawPrefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private enum class Variant(val store: (android.content.SharedPreferences.Editor, String) -> Unit) {
        TEXT({ editor, key -> editor.putString(key, "not-a-number") }),
        INT({ editor, key -> editor.putInt(key, 7) }),
        LONG({ editor, key -> editor.putLong(key, 7L) }),
        FLOAT({ editor, key -> editor.putFloat(key, 7f) }),
        FLAG({ editor, key -> editor.putBoolean(key, true) }),
        TEXT_SET({ editor, key -> editor.putStringSet(key, setOf("a")) })
    }

    private fun allKeys(): List<String> = UtilSettings::class.java.declaredFields
        .filter { Modifier.isStatic(it.modifiers) && it.name.startsWith("KEY_") && it.type == String::class.java }
        .map { it.apply { isAccessible = true }.get(null) as String }
        .distinct()

    private fun readers(): List<Method> = UtilSettings::class.java.declaredMethods.filter { method ->
        Modifier.isPublic(method.modifiers) && !Modifier.isStatic(method.modifiers) && !method.isSynthetic &&
            READER_PREFIXES.any { method.name.startsWith(it) } &&
            (method.parameterCount == 0 || (method.parameterCount == 1 && method.parameterTypes[0] == String::class.java))
    }

    private fun fill(variant: Variant, keys: List<String>) {
        val editor = rawPrefs.edit().clear()
        keys.forEach { key ->
            variant.store(editor, key)
            variant.store(editor, "${key}_$LENS")
        }
        check(editor.commit())
    }

    private fun invoke(settings: UtilSettings, method: Method, argument: String?): Any? = try {
        if (method.parameterCount == 0) method.invoke(settings) else method.invoke(settings, argument)
    } catch (wrapped: InvocationTargetException) {
        throw wrapped.targetException
    }

    private fun arguments(method: Method, keys: List<String>): List<String?> = when {
        method.parameterCount == 0 -> listOf(null)
        method.name in NAME_GETTERS -> keys
        else -> listOf(null, LENS)
    }

    @Test
    fun `the harness really stores a value of the wrong type`() {
        rawPrefs.edit().clear().putString(UtilSettings.KEY_NIGHT_MODE, "x").commit()
        val failure = runCatching { rawPrefs.getInt(UtilSettings.KEY_NIGHT_MODE, 0) }.exceptionOrNull()
        assertTrue("positive control: a String under an Int read must throw", failure is ClassCastException)
    }

    @Test
    fun `no reader throws for any key holding any wrong type`() {
        val keys = allKeys()
        val readers = readers()
        assertTrue("positive control: found ${keys.size} keys", keys.size > MIN_KEYS)
        assertTrue("positive control: found ${readers.size} readers", readers.size > MIN_READERS)
        val failures = mutableListOf<String>()
        Variant.entries.forEach { variant ->
            fill(variant, keys)
            val settings = UtilSettings(context)
            readers.forEach { method ->
                arguments(method, keys).forEach { argument ->
                    runCatching { invoke(settings, method, argument) }.exceptionOrNull()
                        ?.takeUnless { argument == null && it is NullPointerException }
                        ?.let { failures.add("${method.name}($argument) with $variant: ${it.javaClass.simpleName}") }
                }
            }
        }
        if (failures.isNotEmpty()) {
            fail("${failures.size} reads threw; first ones:\n" + failures.distinct().take(MAX_REPORTED).joinToString("\n"))
        }
    }

    @Test
    fun `a wrong typed value reads the same as a missing key`() {
        val keys = allKeys()
        val mismatches = mutableListOf<String>()
        listOf("getBoolean" to Variant.TEXT, "getString" to Variant.INT, "getFloat" to Variant.TEXT, "getLong" to Variant.TEXT).forEach { (name, variant) ->
            val method = UtilSettings::class.java.declaredMethods.first { it.name == name && it.parameterCount == 1 }
            keys.forEach { key ->
                rawPrefs.edit().clear().commit()
                // A key the constructor seeds with another type has no meaningful "missing" baseline for this reader.
                val expected = runCatching { invoke(UtilSettings(context), method, key) }.getOrNull() ?: return@forEach
                fill(variant, listOf(key))
                val actual = runCatching { invoke(UtilSettings(context), method, key) }.getOrElse { "threw ${it.javaClass.simpleName}" }
                if (expected != actual) mismatches.add("$name($key) with $variant: expected $expected but was $actual")
            }
        }
        assertEquals(emptyList<String>(), mismatches.take(MAX_REPORTED))
    }

    private companion object {
        const val LENS = "work"
        const val MIN_KEYS = 40
        const val MIN_READERS = 15
        const val MAX_REPORTED = 25
        val READER_PREFIXES = listOf("get", "is", "has", "should", "highlight", "background", "stored", "icon")
        val NAME_GETTERS = setOf("getBoolean", "getString", "getFloat", "getLong")
    }
}
