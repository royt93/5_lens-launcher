package com.mckimquyen.util

import android.content.ContentResolver
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.never
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class LayoutBackupIoWriteModeTest {
    private val uri = Uri.parse("content://example/backup.json")

    @Test
    fun exportOpensTheDestinationInTruncatingMode() {
        val resolver = mock(ContentResolver::class.java)
        val sink = ByteArrayOutputStream()
        `when`(resolver.openOutputStream(uri, "wt")).thenReturn(sink)

        LayoutBackupIo.writeJson(resolver, uri, "{\"a\":1}")

        verify(resolver).openOutputStream(uri, "wt")
        verify(resolver, never()).openOutputStream(uri)
        assertEquals("{\"a\":1}", sink.toString(Charsets.UTF_8.name()))
    }

    @Test
    fun exportFailsWhenTheDestinationCannotBeOpened() {
        val resolver = mock(ContentResolver::class.java)
        var failed = false
        try {
            LayoutBackupIo.writeJson(resolver, uri, "{}")
        } catch (_: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
    }
}
