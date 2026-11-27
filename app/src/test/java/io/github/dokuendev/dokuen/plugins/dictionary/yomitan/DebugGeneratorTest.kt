package io.github.dokuendev.dokuen.plugins.dictionary.yomitan

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

// Robolectric supplies android.icu, whose collator sorts tag names.
@RunWith(RobolectricTestRunner::class)
class DebugGeneratorTest {
    @Test
    fun testDebugGeneratorRunsSuccessfully() {
        DebugGenerator.main()
    }
}
