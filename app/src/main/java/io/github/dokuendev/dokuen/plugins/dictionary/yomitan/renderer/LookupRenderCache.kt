package io.github.dokuendev.dokuen.plugins.dictionary.yomitan.renderer

import android.util.Log
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.AppDatabase
import io.github.dokuendev.dokuen.plugins.dictionary.yomitan.db.TagMetaEntity

/**
 * Holds each dictionary's tag metadata and styles for the duration of one lookup.
 *
 * Every rendered entry needs its dictionary's tags and styles, and a broad lookup renders many
 * entries from the same few dictionaries. Each value is queried once per dictionary and then
 * reused. Create a new instance for each lookup so that later imports and deletions are seen.
 * It is not thread-safe, so use it only from the coroutine that renders the lookup.
 */
class LookupRenderCache(private val db: AppDatabase) {

    private val tagMetaByDictionary = mutableMapOf<String, List<TagMetaEntity>>()
    private val stylesByDictionary = mutableMapOf<String, String>()

    suspend fun tagMeta(dictionary: String): List<TagMetaEntity> {
        tagMetaByDictionary[dictionary]?.let { return it }
        val loaded = try {
            db.tagMetaDao().findAllForDictionary(dictionary)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load tag metadata for dictionary '$dictionary'", e)
            emptyList()
        }
        tagMetaByDictionary[dictionary] = loaded
        return loaded
    }

    suspend fun styles(dictionary: String): String {
        stylesByDictionary[dictionary]?.let { return it }
        val loaded = db.dictionaryDao().getDictionaryByTitle(dictionary)?.styles ?: ""
        stylesByDictionary[dictionary] = loaded
        return loaded
    }

    private companion object {
        const val TAG = "LookupRenderCache"
    }
}
