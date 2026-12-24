package com.mckimquyen.testing

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** TEST-011: kept apart from DeviceStateGuardTest, whose class cannot load on API < 33 (LocaleManager in a lambda). */
@RunWith(AndroidJUnit4::class)
class DeviceStateGuardRoomRowsTest {
    init { com.mckimquyen.model.AppDatabase.init(InstrumentationRegistry.getInstrumentation().targetContext) }

    private fun underGuard(body: () -> Unit) {
        DeviceStateGuard().apply(object : org.junit.runners.model.Statement() {
            override fun evaluate() = body()
        }, org.junit.runner.Description.createTestDescription(javaClass, "x")).evaluate()
    }

    /** TEST-011: a lens and a default-lens app row inserted by a test (and never deleted by it) must not survive. */
    @Test
    fun lensAndAppRowsAddedByATestAreRemoved_andPreExistingRowsAreKept() {
        val db = com.mckimquyen.model.AppDatabase.getInstance()
        val lensId = "t011-added-lens"
        val addedIdentifier = "t011.added-T011"
        val keptIdentifier = "t011.kept-T011"
        try {
            kotlinx.coroutines.runBlocking {
                db.appPersistentDao().insert(com.mckimquyen.model.AppPersistent(
                    packageName = "t011.kept", name = "T011", identifier = keptIdentifier))
            }
            underGuard {
                kotlinx.coroutines.runBlocking {
                    db.lensWorkspaceDao().insertOrUpdate(com.mckimquyen.model.LensWorkspace(lensId, "T011", 9))
                    db.appPersistentDao().insert(com.mckimquyen.model.AppPersistent(
                        packageName = "t011.added", name = "T011", identifier = addedIdentifier))
                }
            }
            kotlinx.coroutines.runBlocking {
                assertEquals("added lens must be removed", null, db.lensWorkspaceDao().findById(lensId))
                assertEquals("added default-lens app row must be removed", null, db.appPersistentDao().findByIdentifier(addedIdentifier))
                assertTrue("a row that existed before the test must stay", db.appPersistentDao().findByIdentifier(keptIdentifier) != null)
            }
        } finally {
            kotlinx.coroutines.runBlocking {
                db.appPersistentDao().deleteByIdentifiers(listOf(addedIdentifier, keptIdentifier))
                db.lensWorkspaceDao().findById(lensId)?.let { db.lensWorkspaceDao().delete(it) }
            }
        }
    }
}
