package com.mckimquyen.util

import android.net.Uri
import com.mckimquyen.model.AppDatabase
import com.mckimquyen.model.AppPersistent
import com.mckimquyen.model.LayoutBackupParseResult
import com.mckimquyen.model.LensWorkspace
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class LayoutBackupIoWorkspaceTest {
    private val context = RuntimeEnvironment.getApplication()
    private lateinit var db: AppDatabase

    private fun setDatabaseInstance(database: AppDatabase?) {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        field.set(null, database)
    }

    @Before
    fun setup() {
        setDatabaseInstance(null)
        context.getDatabasePath("app_persistent.db").delete()
        AppDatabase.init(context)
        db = AppDatabase.getInstance()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized && db.isOpen) db.close()
        setDatabaseInstance(null)
    }

    private fun row(pkg: String, lens: String) =
        AppPersistent(packageName = pkg, name = "$pkg.Main", identifier = "$pkg-$pkg.Main", lensId = lens)

    private fun exportedLensIds(json: String): List<String> {
        val lenses = JSONObject(json).getJSONArray("lenses")
        return (0 until lenses.length()).map { lenses.getJSONObject(it).getString("id") }
    }

    @Test
    fun `the exported snapshot lists every live lens with its own rows`() = runBlocking {
        db.lensWorkspaceDao().insertAll(listOf(LensWorkspace("default", "Home", 0, 1L), LensWorkspace("work", "Work", 1, 2L)))
        db.appPersistentDao().insertAll(listOf(row("com.a", "default"), row("com.b", "work")))

        val json = LayoutBackupIo.currentWorkspaceJson(context)

        assertEquals(listOf("default", "work"), exportedLensIds(json))
        val lenses = JSONObject(json).getJSONArray("lenses")
        assertEquals(1, lenses.getJSONObject(0).getJSONArray("entries").length())
        assertEquals(1, lenses.getJSONObject(1).getJSONArray("entries").length())
    }

    @Test
    fun `rows left behind by a deleted lens are not exported`() = runBlocking {
        db.lensWorkspaceDao().insertAll(listOf(LensWorkspace("default", "Home", 0, 1L)))
        db.appPersistentDao().insertAll(listOf(row("com.a", "default"), row("com.ghost", "deleted-lens")))

        val json = LayoutBackupIo.currentWorkspaceJson(context)

        assertEquals(listOf("default"), exportedLensIds(json))
        assertTrue("ghost row leaked: $json", !json.contains("com.ghost"))
    }

    @Test
    fun `an active lens id that no longer exists falls back to the default lens`() = runBlocking {
        db.lensWorkspaceDao().insertAll(listOf(LensWorkspace("default", "Home", 0, 1L)))
        UtilSettings(context).save(UtilSettings.KEY_ACTIVE_LENS_ID, "gone")

        val json = LayoutBackupIo.currentWorkspaceJson(context)

        assertEquals(LensWorkspace.DEFAULT_LENS_ID, JSONObject(json).getString("activeLensId"))
    }

    @Test
    fun `a valid active lens id is kept`() = runBlocking {
        db.lensWorkspaceDao().insertAll(listOf(LensWorkspace("default", "Home", 0, 1L), LensWorkspace("work", "Work", 1, 2L)))
        UtilSettings(context).save(UtilSettings.KEY_ACTIVE_LENS_ID, "work")

        assertEquals("work", JSONObject(LayoutBackupIo.currentWorkspaceJson(context)).getString("activeLensId"))
    }

    @Test
    fun `an object without a schema version is not a backup`() {
        assertEquals(LayoutBackupParseResult.Malformed, com.mckimquyen.model.LayoutBackup.parse("{}"))
    }

    private fun import(uri: Uri): LayoutBackupParseResult {
        val result = AtomicReference<LayoutBackupParseResult?>()
        LayoutBackupIo.importAsync(context, uri) { result.set(it) }
        repeat(200) {
            if (result.get() != null) return result.get()!!
            shadowOf(android.os.Looper.getMainLooper()).idle()
            Thread.sleep(25)
        }
        error("importAsync never called back")
    }

    @Test
    fun `importing a file that is not JSON is reported as malformed`() {
        val uri = Uri.parse("content://test/not-json")
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream("not json at all".toByteArray()))

        assertEquals(LayoutBackupParseResult.Malformed, import(uri))
    }

    @Test
    fun `importing from a uri that cannot be opened is reported as malformed`() {
        assertEquals(LayoutBackupParseResult.Malformed, import(Uri.parse("content://test/unregistered")))
    }

    @Test
    fun `importing a file larger than the cap is refused as malformed`() {
        val uri = Uri.parse("content://test/huge")
        val oversize = ByteArray(LayoutBackupIo.MAX_IMPORT_BYTES + 1) { '{'.code.toByte() }
        shadowOf(context.contentResolver).registerInputStream(uri, ByteArrayInputStream(oversize))

        assertEquals(LayoutBackupParseResult.Malformed, import(uri))
    }

    @Test
    fun `a backup exported from this database imports back as a success`() = runBlocking {
        db.lensWorkspaceDao().insertAll(listOf(LensWorkspace("default", "Home", 0, 1L)))
        db.appPersistentDao().insertAll(listOf(row("com.a", "default")))
        val uri = Uri.parse("content://test/roundtrip")
        shadowOf(context.contentResolver).registerInputStream(
            uri, ByteArrayInputStream(LayoutBackupIo.currentWorkspaceJson(context).toByteArray())
        )

        val result = import(uri)

        assertTrue("expected Success, got $result", result is LayoutBackupParseResult.Success)
    }
}
