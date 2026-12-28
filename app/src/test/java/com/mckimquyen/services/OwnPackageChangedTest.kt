package com.mckimquyen.services

import android.content.Intent
import android.net.Uri
import androidx.arch.core.executor.testing.InstantTaskExecutorRule
import androidx.lifecycle.Observer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class OwnPackageChangedTest {
    @get:Rule
    val instantTaskExecutorRule = InstantTaskExecutorRule()

    private var rescans = 0
    private val counter = Observer<Any?> { rescans++ }
    private val context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        AppEventManager.appsUpdated.observeForever(counter)
        rescans = 0
    }

    @After
    fun tearDown() {
        AppEventManager.appsUpdated.removeObserver(counter)
    }

    private fun send(action: String, packageName: String) {
        BroadcastReceivers.AppsUpdatedReceiver().onReceive(context, Intent(action, Uri.parse("package:$packageName")))
    }

    @Test
    fun anotherAppsComponentChangeRescans() {
        send(Intent.ACTION_PACKAGE_CHANGED, "com.example.other")
        assertEquals("positive control: a foreign change rescans", 1, rescans)
    }

    @Test
    fun ourOwnComponentToggleDoesNotRescan() {
        send(Intent.ACTION_PACKAGE_CHANGED, context.packageName)
        assertEquals(0, rescans)
    }

    @Test
    fun ourOwnReplaceStillRescans() {
        send(Intent.ACTION_PACKAGE_REPLACED, context.packageName)
        assertEquals(1, rescans)
    }
}
