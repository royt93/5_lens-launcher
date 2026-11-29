package com.mckimquyen.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Every locale must translate the workspace-backup strings and keep the format placeholders of the default text. */
class WorkspaceBackupStringsTest {
    private val keys = listOf(
        "layout_import_workspace_preview_message",
        "layout_import_workspace_failed",
        "layout_import_workspace_recovery_required",
        "layout_import_v1_default_lens_note"
    )
    private val placeholder = Regex("%\\d+\\$[a-z]")

    private fun resDir(): File {
        val wd = File(requireNotNull(System.getProperty("user.dir")))
        return listOf(File(wd, "src/main/res"), File(wd, "app/src/main/res")).first { it.isDirectory }
    }

    private fun value(file: File, key: String): String? =
        Regex("<string name=\"$key\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
            .find(file.readText())?.groupValues?.get(1)

    @Test
    fun everyLocaleTranslatesWorkspaceStringsAndKeepsPlaceholders() {
        val res = resDir()
        val defaults = keys.associateWith { requireNotNull(value(File(res, "values/strings.xml"), it)) { "missing default $it" } }
        val locales = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") && File(f, "strings.xml").exists() }!!
        assertTrue("expected translated locales", locales.size >= 15)
        for (dir in locales) {
            for (key in keys) {
                val translated = value(File(dir, "strings.xml"), key) ?: continue
                assertNotEquals("${dir.name}/$key is still English", defaults.getValue(key), translated)
                assertEquals(
                    "${dir.name}/$key placeholders",
                    placeholder.findAll(defaults.getValue(key)).map { it.value }.sorted().toList(),
                    placeholder.findAll(translated).map { it.value }.sorted().toList()
                )
            }
        }
    }

    @Test
    fun everyLocaleDefinesAllWorkspaceStrings() {
        val res = resDir()
        val locales = res.listFiles { f -> f.isDirectory && f.name.startsWith("values-") && File(f, "strings.xml").exists() }!!
        for (dir in locales) {
            if (value(File(dir, "strings.xml"), "layout_import_preview_message") == null) continue
            for (key in keys) assertTrue("${dir.name} lacks $key", value(File(dir, "strings.xml"), key) != null)
        }
    }

    /**
     * I18N-001: since S2 an installed app that a v2 backup does not list stays visible; only an app that is no longer installed is parked.
     * The confirmation text used to promise the opposite ("apps absent from this backup stay hidden") in every locale. This pins that the old
     * sentence is gone from each locale. It cannot prove the new sentence is true (that is the job of the import tests); a revert of the
     * strings, or a new locale copied from the old text, fails here.
     */
    @Test
    fun importPreviewNoLongerContainsTheOldHiddenSentence() {
        val oldSentence = mapOf(
            "values" to "Apps absent from this backup stay hidden on the default lens.",
            "values-ar" to "التطبيقات غير الموجودة في هذه النسخة تبقى مخفية في العدسة الافتراضية.",
            "values-de" to "Apps, die nicht in dieser Sicherung enthalten sind, bleiben in der Standardlinse ausgeblendet.",
            "values-es" to "Las apps ausentes de esta copia permanecen ocultas en la lente predeterminada.",
            "values-fr" to "Les apps absentes de cette sauvegarde restent masquées sur la lentille par défaut.",
            "values-hi" to "इस बैकअप में न मौजूद ऐप डिफ़ॉल्ट लेंस में छिपे रहेंगे।",
            "values-in" to "Aplikasi yang tidak ada di cadangan ini tetap disembunyikan di lensa default.",
            "values-it" to "Le app assenti da questo backup restano nascoste nella lente predefinita.",
            "values-ja" to "このバックアップにないアプリは、デフォルトのレンズで非表示のままになります。",
            "values-km" to "កម្មវិធីដែលមិនមានក្នុងការបម្រុងទុកនេះនៅតែលាក់នៅឡេនលំនាំដើម។",
            "values-ko" to "이 백업에 없는 앱은 기본 렌즈에서 숨겨진 상태로 유지됩니다.",
            "values-lo" to "ແອັບທີ່ບໍ່ມີໃນການສຳຮອງນີ້ຈະຍັງຖືກເຊື່ອງຢູ່ໃນເລນເລີ່ມຕົ້ນ.",
            "values-pt" to "Apps ausentes deste backup permanecem ocultos na lente padrão.",
            "values-ru" to "Приложения, которых нет в этой копии, останутся скрытыми в линзе по умолчанию.",
            "values-th" to "แอปที่ไม่มีในข้อมูลสำรองนี้จะยังถูกซ่อนอยู่ในเลนส์เริ่มต้น",
            "values-vi" to "Ứng dụng không có trong bản sao lưu sẽ bị ẩn ở thấu kính mặc định.",
            "values-zh" to "此备份中不存在的应用将继续在默认镜头中隐藏。"
        )
        val res = resDir()
        val dirs = res.listFiles { f -> f.isDirectory && f.name in oldSentence && File(f, "strings.xml").exists() }!!
        assertEquals("every locale of the table must have a strings.xml", oldSentence.keys, dirs.map { it.name }.toSet())
        for (dir in dirs) {
            val text = requireNotNull(value(File(dir, "strings.xml"), "layout_import_workspace_preview_message")) { "${dir.name} lacks the key" }
            assertFalse("${dir.name}: the old 'absent apps stay hidden' sentence is back", text.contains(oldSentence.getValue(dir.name)))
        }
    }
}
