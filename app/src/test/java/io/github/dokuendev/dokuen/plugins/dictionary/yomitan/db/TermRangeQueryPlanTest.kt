package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Checks that the prefix and suffix range queries are answered by the range index on the term
 * column rather than by the dictionary-only index, which would walk every row of the dictionary.
 *
 * The SQL is read from DictionaryDao.kt so the test always inspects the query the DAO runs.
 */
@RunWith(RobolectricTestRunner::class)
class TermRangeQueryPlanTest {

    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        val app: Application = ApplicationProvider.getApplicationContext()
        db = AppDatabase.getDatabase(app)
    }

    private fun daoQuerySql(functionName: String): String {
        val source = File(
            "src/main/java/io/github/dokuendev/dokuen/plugins/dictionary/yomitan/db/DictionaryDao.kt"
        ).readText()
        val match = Regex(
            """@Query\(\s*${'"'}""([^"]*)${'"'}""\s*\)\s*suspend fun $functionName\(""",
            RegexOption.DOT_MATCHES_ALL
        ).find(source)
        assertNotNull("Query for $functionName not found", match)
        // Room expands the list parameter to one placeholder per value; one is enough for a plan.
        return match!!.groupValues[1].replace(Regex(""":\w+"""), "?").trim()
    }

    private fun plan(sql: String): String {
        val cursor = db.openHelper.readableDatabase.query("EXPLAIN QUERY PLAN $sql", arrayOf("a", "b", "c"))
        cursor.use {
            val detail = it.getColumnIndexOrThrow("detail")
            val lines = mutableListOf<String>()
            while (it.moveToNext()) lines += it.getString(detail)
            return lines.joinToString("\n")
        }
    }

    private fun assertUsesRangeIndex(functionName: String, expectedIndex: String) {
        val plan = plan(daoQuerySql(functionName))
        assertFalse("$functionName plan: $plan", plan.contains("index_terms_dictionary"))
        assertTrue("$functionName plan: $plan", plan.contains("USING INDEX $expectedIndex"))
    }

    @Test
    fun expressionPrefixUsesExpressionIndex() =
        assertUsesRangeIndex("findByExpressionPrefix", "index_terms_expression_dictionary")

    @Test
    fun readingPrefixUsesReadingIndex() =
        assertUsesRangeIndex("findByReadingPrefix", "index_terms_reading_dictionary")

    @Test
    fun expressionSuffixUsesExpressionReverseIndex() =
        assertUsesRangeIndex("findByExpressionSuffix", "index_terms_expressionReverse_dictionary")

    @Test
    fun readingSuffixUsesReadingReverseIndex() =
        assertUsesRangeIndex("findByReadingSuffix", "index_terms_readingReverse_dictionary")
}
