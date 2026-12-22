package com.mckimquyen.util

import android.content.SharedPreferences

// A restored or damaged file can hold another type under a key; the typed getters then throw ClassCastException.
fun SharedPreferences.safeGetBoolean(key: String, default: Boolean): Boolean =
    runCatching { getBoolean(key, default) }.getOrDefault(default)

fun SharedPreferences.safeGetInt(key: String, default: Int): Int =
    runCatching { getInt(key, default) }.getOrDefault(default)

fun SharedPreferences.safeGetLong(key: String, default: Long): Long =
    runCatching { getLong(key, default) }.getOrDefault(default)

fun SharedPreferences.safeGetString(key: String, default: String?): String? =
    runCatching { getString(key, default) }.getOrDefault(default)
