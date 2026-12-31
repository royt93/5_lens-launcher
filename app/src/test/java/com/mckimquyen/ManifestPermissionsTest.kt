package com.mckimquyen

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

class ManifestPermissionsTest {
    private val permissions: Map<String, Element> by lazy {
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val nodes = factory.newDocumentBuilder().parse(File("src/main/AndroidManifest.xml")).getElementsByTagName("uses-permission")
        (0 until nodes.length).map { nodes.item(it) as Element }.associateBy { it.getAttributeNS(ANDROID, "name").substringAfterLast('.') }
    }

    @Test
    fun `the camera permission is not requested`() {
        assertTrue("CAMERA" !in permissions)
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
