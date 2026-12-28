package com.mckimquyen.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Startup recovery builds a WorkspaceBackupRoomStore on an IO thread, and the store reads RApplication.appRefreshPipeline once, in its constructor.
 * A thread cannot be raced reliably here, so this reads onCreate: the pipeline must be assigned before the recovery is launched.
 */
class RApplicationStartupOrderTest {
    private fun onCreateSource(): String {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        val file = sequenceOf(
            File(wd, "src/main/java/com/mckimquyen/app/RApplication.java"),
            File(wd, "app/src/main/java/com/mckimquyen/app/RApplication.java")
        ).first { it.isFile }
        return file.readText()
    }

    @Test
    fun theRefreshPipelineExistsBeforeStartupRecoveryIsLaunched() {
        val source = onCreateSource()
        val assigned = source.indexOf("appRefreshPipeline = new TaskUpdateApps(")
        val bootstrap = source.indexOf("LayoutBackupIo.bootstrapWorkspace(this)")
        assertTrue("positive control: pipeline assignment found", assigned >= 0)
        assertTrue("positive control: bootstrap call found", bootstrap >= 0)
        assertTrue("bootstrapWorkspace must come after the pipeline assignment", assigned < bootstrap)
    }
}
