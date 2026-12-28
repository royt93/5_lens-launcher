package com.mckimquyen.views

import android.webkit.WebResourceRequest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class WebViewErrorPolicyTest {
    private fun request(mainFrame: Boolean) =
        mock(WebResourceRequest::class.java).also { `when`(it.isForMainFrame).thenReturn(mainFrame) }

    @Test
    fun aFailedMainFrameReplacesThePageWithTheErrorLayout() {
        assertTrue(shouldShowErrorLayout(request(mainFrame = true)))
    }

    @Test
    fun aFailedImageScriptOrFontKeepsThePageVisible() {
        assertFalse(shouldShowErrorLayout(request(mainFrame = false)))
    }

    @Test
    fun anUnknownRequestIsTreatedAsTheMainFrame() {
        assertTrue(shouldShowErrorLayout(null))
    }
}
