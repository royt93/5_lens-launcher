package com.mckimquyen.model

import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
class LensWorkspaceDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: LensWorkspaceDao
    private lateinit var apps: AppPersistentDao

    private fun setDatabaseInstance(database: AppDatabase?) {
        val field = AppDatabase::class.java.getDeclaredField("INSTANCE")
        field.isAccessible = true
        field.set(null, database)
    }

    @Before
    fun setup() {
        setDatabaseInstance(null)
        val context = RuntimeEnvironment.getApplication()
        context.getDatabasePath("app_persistent.db").delete()
        AppDatabase.init(context)
        db = AppDatabase.getInstance()
        dao = db.lensWorkspaceDao()
        apps = db.appPersistentDao()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized && db.isOpen) db.close()
        setDatabaseInstance(null)
    }

    @Test
    fun `duplicateLensLayout returns exactly the number of copied rows`() = runBlocking {
        val sourceId = "source"
        val targetId = "target"
        val sourceRows = (0 until 25).map { index ->
            AppPersistent(
                packageName = "pkg.$index",
                name = "Activity$index",
                identifier = "pkg.$index-Activity$index",
                lensId = sourceId
            )
        }
        apps.insertAll(sourceRows)

        assertEquals(25, apps.duplicateLensLayout(sourceId, targetId))
        assertEquals(sourceRows.map { it.identifier }.toSet(), apps.getAllForLens(targetId).map { it.identifier }.toSet())
        assertEquals(0, apps.duplicateLensLayout("empty", "empty-copy"))
    }

    @Test
    fun `createLensNow returns the created lens and exact copied app row count`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        apps.insertAll((0 until 25).map { index ->
            AppPersistent(
                packageName = "copied.$index",
                name = "Activity$index",
                identifier = "copied.$index-Activity$index",
                lensId = LensWorkspace.DEFAULT_LENS_ID
            )
        })

        val created = LensWorkspace.createLensNow("Copy", LensWorkspace.DEFAULT_LENS_ID)

        assertEquals("Copy", created.lens.name)
        assertEquals(25, created.copiedAppCount)
        assertEquals(25, apps.getAllForLens(created.lens.id).size)
    }

    @Test
    fun `createLensNow returns zero copied rows for an empty source layout`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())

        val created = LensWorkspace.createLensNow("Empty copy", LensWorkspace.DEFAULT_LENS_ID)

        assertEquals(0, created.copiedAppCount)
        assertEquals(0, apps.getAllForLens(created.lens.id).size)
    }

    @Test
    fun `createLensNow leaves no lens behind when copying the layout fails`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        apps.insertAll((0 until 3).map { index ->
            AppPersistent(
                packageName = "kept.$index",
                name = "Activity$index",
                identifier = "kept.$index-Activity$index",
                lensId = LensWorkspace.DEFAULT_LENS_ID
            )
        })
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_lens_copy BEFORE INSERT ON APP_PERSISTENT " +
                "WHEN NEW.LENS_ID != '${LensWorkspace.DEFAULT_LENS_ID}' " +
                "BEGIN SELECT RAISE(ABORT, 'copy failed'); END"
        )

        val failure = runCatching { LensWorkspace.createLensNow("Copy", LensWorkspace.DEFAULT_LENS_ID) }.exceptionOrNull()

        assertNotNull("positive control: the copy really failed", failure)
        assertEquals(
            "a lens whose layout copy failed must not stay behind",
            listOf(LensWorkspace.DEFAULT_LENS_ID),
            dao.getAll().map { it.id }
        )
        assertEquals("the source layout is untouched", 3, apps.getAllForLens(LensWorkspace.DEFAULT_LENS_ID).size)
    }

    @Test
    fun `insertIfAbsent seeds the default lens once and is a no-op afterwards`() = runBlocking {
        dao.insertIfAbsent(LensWorkspace.createDefault())
        dao.insertIfAbsent(LensWorkspace(LensWorkspace.DEFAULT_LENS_ID, "Renamed by mistake"))

        val all = dao.getAll()
        assertEquals(1, all.size)
        assertEquals(LensWorkspace.DEFAULT_LENS_NAME, all.single().name)
    }

    @Test
    fun `getAll orders by orderIndex then createdAt`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace(id = "c", name = "Third", orderIndex = 2, createdAt = 1L))
        dao.insertOrUpdate(LensWorkspace(id = "a", name = "First", orderIndex = 0, createdAt = 5L))
        dao.insertOrUpdate(LensWorkspace(id = "b", name = "Second", orderIndex = 1, createdAt = 3L))

        assertEquals(listOf("a", "b", "c"), dao.getAll().map { it.id })
    }

    @Test
    fun `rename updates only the targeted lens`() = runBlocking {
        val work = LensWorkspace(id = "work", name = "Work", orderIndex = 1)
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(work)

        dao.update(work.copy(name = "Focus"))

        assertEquals("Focus", dao.findById("work")?.name)
        assertEquals(LensWorkspace.DEFAULT_LENS_NAME, dao.findById(LensWorkspace.DEFAULT_LENS_ID)?.name)
    }

    @Test
    fun `deleteById removes only that lens`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace(id = "work", name = "Work", orderIndex = 1))

        assertEquals(true, dao.deleteLensIfMoreThanOne("work"))

        assertNull(dao.findById("work"))
        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID), dao.getAll().map { it.id })
    }

    @Test
    fun `deleteLensIfMoreThanOne refuses the default lens even when other lenses exist`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace(id = "work", name = "Work", orderIndex = 1))
        apps.insert(AppPersistent(packageName = "p", name = "n", identifier = "p-n", lensId = LensWorkspace.DEFAULT_LENS_ID))

        assertEquals(false, dao.deleteLensIfMoreThanOne(LensWorkspace.DEFAULT_LENS_ID))

        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID, "work"), dao.getAll().map { it.id })
        assertEquals("default lens layout rows must survive", 1, apps.getAllForLens(LensWorkspace.DEFAULT_LENS_ID).size)
    }

    @Test
    fun `creating a lens after deleting a middle one never reuses an orderIndex`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        val a = LensWorkspace.createLensNow("A", LensWorkspace.DEFAULT_LENS_ID).lens
        val b = LensWorkspace.createLensNow("B", LensWorkspace.DEFAULT_LENS_ID).lens
        assertEquals(listOf(0, 1, 2), dao.getAll().map { it.orderIndex })

        assertEquals(true, dao.deleteLensIfMoreThanOne(a.id))
        val c = LensWorkspace.createLensNow("C", LensWorkspace.DEFAULT_LENS_ID).lens

        val indices = dao.getAll().map { it.orderIndex }
        assertEquals("orderIndex must be unique: $indices", indices.toSet().size, indices.size)
        assertEquals("new lens goes last", c.id, dao.getAll().last().id)
        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID, b.id, c.id), dao.getAll().map { it.id })
    }

    @Test
    fun `export after create and delete churn parses back as a valid backup`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        val ids = (1..4).map { LensWorkspace.createLensNow("L$it", LensWorkspace.DEFAULT_LENS_ID).lens.id }
        dao.deleteLensIfMoreThanOne(ids[1])
        dao.deleteLensIfMoreThanOne(ids[0])
        LensWorkspace.createLensNow("Late", LensWorkspace.DEFAULT_LENS_ID)

        val lenses = dao.getAll()
        val backup = com.mckimquyen.util.LayoutBackupSnapshotFactory.create(
            lenses, apps.getAllRows(),
            lenses.map { com.mckimquyen.util.LensAppSettingsBackup(it.id, com.mckimquyen.util.LensAppScope.ALL, emptySet(), false) },
            1L
        )
        val parsed = LayoutBackup.parse(backup.toJson())

        assertEquals("churned workspace must export a file that imports", true, parsed is LayoutBackupParseResult.Success)
    }

    @Test
    fun `legacy duplicate orderIndex rows are normalized to a strict order`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace(id = "x", name = "X", orderIndex = 2, createdAt = 10L))
        dao.insertOrUpdate(LensWorkspace(id = "y", name = "Y", orderIndex = 2, createdAt = 20L))

        dao.normalizeOrderIndices()

        assertEquals(listOf(0, 1, 2), dao.getAll().map { it.orderIndex })
        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID, "x", "y"), dao.getAll().map { it.id })
    }

    @Test
    fun `normalizeOrderIndices leaves a healthy non-contiguous order untouched in relative order`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace(id = "p", name = "P", orderIndex = 5, createdAt = 1L, groupName = "G"))
        dao.insertOrUpdate(LensWorkspace(id = "q", name = "Q", orderIndex = 9, createdAt = 2L))

        dao.normalizeOrderIndices()

        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID, "p", "q"), dao.getAll().map { it.id })
        assertEquals(listOf(0, 1, 2), dao.getAll().map { it.orderIndex })
        assertEquals("other columns must survive the renumber", "G", dao.findById("p")?.groupName)
    }

    @Test
    fun `assignGroup updates selected lens labels without changing lens order`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace("work", "Work", orderIndex = 1, createdAt = 20L))
        dao.insertOrUpdate(LensWorkspace("travel", "Travel", orderIndex = 2, createdAt = 30L))
        val before = dao.getAll()

        dao.assignGroup(setOf("default", "travel"), "Personal")

        val after = dao.getAll()
        assertEquals(before.map { it.id }, after.map { it.id })
        assertEquals(before.map { it.orderIndex }, after.map { it.orderIndex })
        assertEquals("Personal", dao.findById("default")?.groupName)
        assertNull(dao.findById("work")?.groupName)
        assertEquals("Personal", dao.findById("travel")?.groupName)
    }

    @Test
    fun `assignGroup null removes group from selected lenses`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault().copy(groupName = "Work"))
        dao.insertOrUpdate(LensWorkspace("work", "Work", orderIndex = 1, groupName = "Work"))

        dao.assignGroup(setOf("work"), null)

        assertNull(dao.findById("work")?.groupName)
        assertEquals("Work", dao.findById(LensWorkspace.DEFAULT_LENS_ID)?.groupName)
    }

    @Test
    fun `assignGroup rejects missing lens atomically`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace("work", "Work", orderIndex = 1))
        val before = dao.getAll()

        try {
            dao.assignGroup(setOf("default", "missing"), "Work")
            fail("Expected missing lens to reject the bulk update")
        } catch (_: IllegalArgumentException) {
            assertEquals(before, dao.getAll())
        }
    }

    @Test
    fun `assignGroup rejects an empty selection and leaves rows untouched`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault().copy(groupName = "Work"))
        val before = dao.getAll()

        try {
            dao.assignGroup(emptySet(), "Other")
            fail("Expected empty selection to be rejected")
        } catch (_: IllegalArgumentException) {
            assertEquals(before, dao.getAll())
        }
    }

    @Test
    fun `assignGroup rejects a blank group name`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        val before = dao.getAll()

        try {
            dao.assignGroup(setOf(LensWorkspace.DEFAULT_LENS_ID), "   ")
            fail("Expected blank name to be rejected")
        } catch (_: IllegalArgumentException) {
            assertEquals(before, dao.getAll())
        }
    }

    @Test
    fun `createLens copies the source lens group so Add lens keeps the user's grouping`() {
        runBlocking {
            dao.insertOrUpdate(LensWorkspace.createDefault().copy(groupName = "Work"))
        }
        var delivered: Pair<List<LensWorkspace>, CreatedLens>? = null

        LensWorkspace.createLens("Copy", LensWorkspace.DEFAULT_LENS_ID) { lenses, created -> delivered = lenses to created }
        // Room work runs on Dispatchers.IO (real threads); pump the main looper until it posts back.
        val deadline = System.currentTimeMillis() + 5_000L
        while (delivered == null && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }
        val (lenses, created) = requireNotNull(delivered) { "createLens must finish" }

        val copy = lenses.single { it.name == "Copy" }
        assertEquals(copy.id, created.lens.id)
        assertEquals("Work", copy.groupName)
        assertEquals("Work", lenses.single { it.id == LensWorkspace.DEFAULT_LENS_ID }.groupName)
    }

    @Test
    fun `deleteLens refuses to remove the only remaining lens`() {
        runBlocking { dao.insertOrUpdate(LensWorkspace.createDefault()) }
        var delivered: List<LensWorkspace>? = null

        LensWorkspace.deleteLens(LensWorkspace.DEFAULT_LENS_ID) { delivered = it }
        val deadline = System.currentTimeMillis() + 5_000L
        while (delivered == null && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }

        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID), requireNotNull(delivered) { "deleteLens must finish" }.map { it.id })
        assertEquals(1, runBlocking { dao.getAll() }.size)
    }

    @Test
    fun `deleteLens removes a lens when another remains`() {
        runBlocking {
            dao.insertOrUpdate(LensWorkspace.createDefault())
            dao.insertOrUpdate(LensWorkspace("work", "Work", orderIndex = 1))
        }
        var delivered: List<LensWorkspace>? = null

        LensWorkspace.deleteLens("work") { delivered = it }
        val deadline = System.currentTimeMillis() + 5_000L
        while (delivered == null && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            Thread.sleep(20)
        }

        assertEquals(listOf(LensWorkspace.DEFAULT_LENS_ID), requireNotNull(delivered).map { it.id })
    }

    @Test
    fun `update keeps the group when a lens is renamed`() = runBlocking {
        val lens = LensWorkspace("work", "Work", orderIndex = 1, groupName = "Team")
        dao.insertOrUpdate(lens)

        dao.update(lens.copy(name = "Renamed"))

        assertEquals("Team", dao.findById("work")?.groupName)
        assertEquals("Renamed", dao.findById("work")?.name)
    }

    @Test
    fun `deleting the last lens of a group removes that group from the derived sections`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace("solo", "Solo", orderIndex = 1, groupName = "Lonely"))
        assertEquals(listOf(null, "Lonely"), com.mckimquyen.util.LensGroupPolicy.sections(dao.getAll()).map { it.groupName })

        assertEquals(true, dao.deleteLensIfMoreThanOne("solo"))

        assertEquals(listOf<String?>(null), com.mckimquyen.util.LensGroupPolicy.sections(dao.getAll()).map { it.groupName })
    }

    @Test
    fun `assignGroup rejects noncanonical group labels`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        val before = dao.getAll()

        try {
            dao.assignGroup(setOf(LensWorkspace.DEFAULT_LENS_ID), " Work ")
            fail("Expected noncanonical label to be rejected")
        } catch (_: IllegalArgumentException) {
            assertEquals(before, dao.getAll())
        }
    }

    @Test
    fun `replaceWorkspace restores lenses and rows while preserving non-layout data`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace("old-work", "Old work", 1, 11L))
        apps.insert(AppPersistent(packageName="com.keep", name="com.keep.Main", identifier="com.keep-com.keep.Main", openCount=9, paletteColor=123, notificationCount=4, orderNumber=8, lensId="default"))
        apps.insert(AppPersistent(packageName="com.keep", name="com.keep.Main", identifier="com.keep-com.keep.Main", openCount=9, paletteColor=123, notificationCount=4, orderNumber=3, lensId="old-work"))
        apps.insert(AppPersistent(packageName="com.stale", name="com.stale.Main", identifier="com.stale-com.stale.Main", openCount=5, paletteColor=77, notificationCount=2, isFavorite=true, lensId="old-work"))

        val backupLenses = listOf(
            LensWorkspace("default", "Home", 0, 101L),
            LensWorkspace("work", "Work", 1, 202L)
        )
        val backupRows = listOf(
            AppPersistent(packageName="com.keep", name="com.keep.Main", identifier="com.keep-com.keep.Main", orderNumber=2, appVisible=false, appOpened=false, isFavorite=true, folderName="Saved", pinnedZone="START", lensId="default"),
            AppPersistent(packageName="com.keep", name="com.keep.Main", identifier="com.keep-com.keep.Main", orderNumber=0, appVisible=true, isFavorite=false, lensId="work"),
            AppPersistent(packageName="com.gone", name="com.gone.Main", identifier="com.gone-com.gone.Main", orderNumber=1, lensId="work")
        )

        dao.replaceWorkspace(backupLenses, backupRows, installedIdentifiers = emptySet())

        assertEquals(listOf("default", "work"), dao.getAll().map { it.id })
        assertEquals(listOf("Home", "Work"), dao.getAll().map { it.name })
        val defaultRow = apps.findByIdentifier("default", "com.keep-com.keep.Main") ?: throw AssertionError("missing default row")
        val workRows = apps.getAllForLens("work").associateBy { it.identifier }
        val workKeep = workRows["com.keep-com.keep.Main"] ?: throw AssertionError("missing work row")
        assertEquals(2, defaultRow.orderNumber)
        assertEquals(false, defaultRow.appVisible)
        assertEquals(true, defaultRow.isFavorite)
        assertEquals("Saved", defaultRow.folderName)
        assertEquals(9L, defaultRow.openCount)
        assertEquals(123, defaultRow.paletteColor)
        assertEquals(4, defaultRow.notificationCount)
        assertEquals(0, workKeep.orderNumber)
        assertEquals(9L, workKeep.openCount)
        assertEquals(123, workKeep.paletteColor)
        assertEquals(4, workKeep.notificationCount)
        assertEquals(setOf("com.keep-com.keep.Main", "com.gone-com.gone.Main"), workRows.keys)
        assertNull(apps.findByIdentifier("old-work", "com.keep-com.keep.Main"))
        assertNull(apps.findByIdentifier("old-work", "com.stale-com.stale.Main"))
        val retainedStats = apps.findByIdentifier("default", "com.stale-com.stale.Main") ?: throw AssertionError("missing preserved non-layout data")
        assertEquals(5L, retainedStats.openCount)
        assertEquals(77, retainedStats.paletteColor)
        assertEquals(2, retainedStats.notificationCount)
        assertEquals(-1, retainedStats.orderNumber)
        assertEquals(false, retainedStats.appVisible)
        assertEquals(false, retainedStats.isFavorite)
        assertNull(retainedStats.folderName)
    }

    /**
     * Audit S2 (owner decision 2026-11-28, "lai"): an app that is INSTALLED but absent from the backup (installed after the backup was taken, or a
     * work-profile app that exports never carry) keeps the row it had, so it does not vanish from the grid and keeps its favourite/folder/pin. An app
     * that is no longer installed stays parked invisibly with only its stats, as the v2 design spec says.
     */
    @Test
    fun `replaceWorkspace keeps installed apps absent from the backup visible and parks only the uninstalled ones`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        apps.insert(AppPersistent(packageName="com.new", name="com.new.Main", identifier="com.new-com.new.Main", openCount=3, orderNumber=4, isFavorite=true, folderName="Mine", pinnedZone="START", lensId="default"))
        apps.insert(AppPersistent(packageName="com.work", name="com.work.Main", identifier="com.work-com.work.Main@u10", openCount=2, isFavorite=true, lensId="default"))
        apps.insert(AppPersistent(packageName="com.gone", name="com.gone.Main", identifier="com.gone-com.gone.Main", openCount=7, paletteColor=55, isFavorite=true, folderName="Old", lensId="default"))
        val backupRows = listOf(AppPersistent(packageName="com.kept", name="com.kept.Main", identifier="com.kept-com.kept.Main", orderNumber=1, lensId="default"))

        dao.replaceWorkspace(
            listOf(LensWorkspace.createDefault()), backupRows,
            installedIdentifiers = setOf("com.kept-com.kept.Main", "com.new-com.new.Main", "com.work-com.work.Main@u10")
        )

        val installedNew = apps.findByIdentifier("default", "com.new-com.new.Main") ?: throw AssertionError("installed app lost its row")
        assertEquals("an installed app stays visible", true, installedNew.appVisible)
        assertEquals(true, installedNew.isFavorite)
        assertEquals("Mine", installedNew.folderName)
        assertEquals("START", installedNew.pinnedZone)
        assertEquals(4, installedNew.orderNumber)
        assertEquals(true, apps.findByIdentifier("default", "com.work-com.work.Main@u10")?.appVisible)
        // Positive control: the same call still parks an app that is not installed, so "visible" above is not just "nothing was hidden at all".
        val gone = apps.findByIdentifier("default", "com.gone-com.gone.Main") ?: throw AssertionError("uninstalled app lost its stats")
        assertEquals(false, gone.appVisible)
        assertEquals(false, gone.isFavorite)
        assertNull(gone.folderName)
        assertEquals(7L, gone.openCount)
        assertEquals(55, gone.paletteColor)
    }

    @Test
    fun `replaceWorkspace keeps an installed app's row in a retained lens the backup does not list it for`() = runBlocking {
        val work = LensWorkspace("work", "Work", 1, 11L)
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(work)
        val x = "com.x-com.x.Main"
        apps.insert(AppPersistent(packageName="com.x", name="com.x.Main", identifier=x, orderNumber=9, lensId="default"))
        apps.insert(AppPersistent(packageName="com.x", name="com.x.Main", identifier=x, orderNumber=5, isFavorite=true, folderName="Mine", lensId="work"))
        val backupRows = listOf(AppPersistent(packageName="com.x", name="com.x.Main", identifier=x, orderNumber=1, lensId="default"))

        dao.replaceWorkspace(listOf(LensWorkspace.createDefault(), work), backupRows, installedIdentifiers = setOf(x))

        assertEquals("the backup row wins in the lens it lists", 1, apps.findByIdentifier("default", x)?.orderNumber)
        val kept = apps.findByIdentifier("work", x) ?: throw AssertionError("row in the retained work lens was dropped")
        assertEquals(5, kept.orderNumber)
        assertEquals(true, kept.isFavorite)
        assertEquals("Mine", kept.folderName)
    }

    @Test
    fun `replaceWorkspace does not collide when an uninstalled app is parked into a lens the backup already lists it for`() = runBlocking {
        val work = LensWorkspace("work", "Work", 1, 11L)
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(work)
        val x = "com.x-com.x.Main"
        apps.insert(AppPersistent(packageName="com.x", name="com.x.Main", identifier=x, orderNumber=5, lensId="work"))
        val backupRows = listOf(AppPersistent(packageName="com.x", name="com.x.Main", identifier=x, orderNumber=1, lensId="default"))

        dao.replaceWorkspace(listOf(LensWorkspace.createDefault(), work), backupRows, installedIdentifiers = emptySet())

        val rows = apps.getAllRows().filter { it.identifier == x }
        assertEquals("one row per (lens, app)", rows.size, rows.map { it.lensId }.toSet().size)
        assertEquals("the backup row wins in default", 1, apps.findByIdentifier("default", x)?.orderNumber)
    }

    @Test
    fun `replaceWorkspace moves an installed absent app out of a lens the import removed instead of leaving an orphan row`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        dao.insertOrUpdate(LensWorkspace("old-work", "Old work", 1, 11L))
        apps.insert(AppPersistent(packageName="com.new", name="com.new.Main", identifier="com.new-com.new.Main", openCount=3, isFavorite=true, folderName="Mine", lensId="old-work"))

        dao.replaceWorkspace(
            listOf(LensWorkspace.createDefault()), emptyList(),
            installedIdentifiers = setOf("com.new-com.new.Main")
        )

        assertNull("no row may stay in a lens that no longer exists", apps.findByIdentifier("old-work", "com.new-com.new.Main"))
        val moved = apps.findByIdentifier("default", "com.new-com.new.Main") ?: throw AssertionError("the installed app lost its row")
        assertEquals(true, moved.appVisible)
        assertEquals(true, moved.isFavorite)
        assertEquals("Mine", moved.folderName)
        assertEquals(3L, moved.openCount)
        assertEquals(listOf("default"), apps.getAllRows().map { it.lensId }.distinct())
    }

    @Test
    fun `replaceWorkspace with an empty installed set parks every absent app as before`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        apps.insert(AppPersistent(packageName="com.stale", name="com.stale.Main", identifier="com.stale-com.stale.Main", openCount=5, isFavorite=true, lensId="default"))

        dao.replaceWorkspace(listOf(LensWorkspace.createDefault()), emptyList(), installedIdentifiers = emptySet())

        assertEquals(false, apps.findByIdentifier("default", "com.stale-com.stale.Main")?.appVisible)
    }

    @Test
    fun `replaceWorkspace with an unknown installed set hides nothing`() = runBlocking {
        // null means the app list was not loaded yet: not knowing what is installed must never hide apps.
        dao.insertOrUpdate(LensWorkspace.createDefault())
        apps.insert(AppPersistent(packageName="com.new", name="com.new.Main", identifier="com.new-com.new.Main", isFavorite=true, lensId="default"))

        dao.replaceWorkspace(listOf(LensWorkspace.createDefault()), emptyList(), installedIdentifiers = null)

        val row = apps.findByIdentifier("default", "com.new-com.new.Main")
        assertEquals(true, row?.appVisible)
        assertEquals(true, row?.isFavorite)
    }

    @Test
    fun `replaceWorkspace transaction rolls back when an insert fails`() = runBlocking {
        dao.insertOrUpdate(LensWorkspace.createDefault())
        apps.insert(AppPersistent(packageName="com.keep", name="com.keep.Main", identifier="com.keep-com.keep.Main", orderNumber=5, lensId="default"))
        val originalLens = dao.getAll()
        val originalRows = apps.getAllForLens("default")
        try {
            dao.replaceWorkspace(
                listOf(LensWorkspace("default", "Replacement", 0)),
                listOf(
                    AppPersistent(packageName="com.a", name="com.a.Main", identifier="duplicate", lensId="default"),
                    AppPersistent(packageName="com.b", name="com.b.Main", identifier="duplicate", lensId="default")
                )
            )
            throw AssertionError("Expected unique-key insert to fail")
        } catch (_: Exception) {
            assertEquals(originalLens, dao.getAll())
            assertEquals(originalRows, apps.getAllForLens("default"))
            return@runBlocking
        }
        fail("Expected unique-key insert to fail")
    }

    @Test
    fun `replaceWorkspace never unlocks an app that is locked on the device`() = runBlocking {
        val id = "com.lock-com.lock.Main"
        dao.insertOrUpdate(LensWorkspace.createDefault())
        apps.insert(AppPersistent(packageName = "com.lock", name = "com.lock.Main", identifier = id, appOpened = false, lensId = "default"))
        val backupRows = listOf(
            AppPersistent(packageName = "com.lock", name = "com.lock.Main", identifier = id, appOpened = true, lensId = "default")
        )

        dao.replaceWorkspace(listOf(LensWorkspace.createDefault()), backupRows, installedIdentifiers = setOf(id))

        assertEquals("positive control: the row is still there", id, apps.findByIdentifier("default", id)?.identifier)
        assertEquals("an import must not remove a lock", false, apps.findByIdentifier("default", id)?.appOpened)
    }
}
