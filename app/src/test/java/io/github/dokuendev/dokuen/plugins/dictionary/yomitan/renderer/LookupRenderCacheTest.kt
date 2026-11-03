package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryDao
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.DictionaryEntity
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaDao
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LookupRenderCacheTest {

    private fun tag(dictionary: String, name: String) =
        TagMetaEntity(dictionary = dictionary, name = name, category = "partOfSpeech", notes = "", order = 0, score = 0)

    private fun dictionary(title: String, styles: String) = DictionaryEntity(
        title = title,
        revision = "1.0",
        sequenced = true,
        version = 3,
        importDate = 0L,
        prefixWildcardsSupported = true,
        styles = styles,
        counts = null,
        importSuccess = true
    )

    @Test
    fun tagMetaIsLoadedOncePerDictionary() = runBlocking<Unit> {
        val tagDao: TagMetaDao = mock()
        val db: AppDatabase = mock()
        whenever(db.tagMetaDao()).thenReturn(tagDao)
        whenever(tagDao.findAllForDictionary("A")).thenReturn(listOf(tag("A", "n")))
        whenever(tagDao.findAllForDictionary("B")).thenReturn(listOf(tag("B", "v")))

        val cache = LookupRenderCache(db)
        repeat(3) { assertEquals("n", cache.tagMeta("A").single().name) }
        assertEquals("v", cache.tagMeta("B").single().name)

        verify(tagDao, times(1)).findAllForDictionary("A")
        verify(tagDao, times(1)).findAllForDictionary("B")
    }

    @Test
    fun stylesAreLoadedOncePerDictionary() = runBlocking<Unit> {
        val dictionaryDao: DictionaryDao = mock()
        val db: AppDatabase = mock()
        whenever(db.dictionaryDao()).thenReturn(dictionaryDao)
        whenever(dictionaryDao.getDictionaryByTitle("A")).thenReturn(dictionary("A", "a { }"))

        val cache = LookupRenderCache(db)
        repeat(3) { assertEquals("a { }", cache.styles("A")) }
        assertEquals("", cache.styles("B"))
        assertEquals("", cache.styles("B"))

        verify(dictionaryDao, times(1)).getDictionaryByTitle("A")
        verify(dictionaryDao, times(1)).getDictionaryByTitle("B")
    }

    @Test
    fun newCacheSeesNewData() = runBlocking<Unit> {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val db = AppDatabase.getDatabase(app)
        withContext(Dispatchers.IO) { db.clearAllTables() }

        val first = LookupRenderCache(db)
        assertTrue(first.tagMeta("A").isEmpty())

        withContext(Dispatchers.IO) { db.tagMetaDao().bulkAdd(listOf(tag("A", "n"))) }

        assertTrue(first.tagMeta("A").isEmpty())
        assertEquals(listOf("n"), LookupRenderCache(db).tagMeta("A").map { it.name })
    }
}
