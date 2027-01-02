package com.jlindemann.science.learn

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.jlindemann.science.utils.OfflineMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The Learn tab's content, all of it from the homepage's posts.
 *
 * The posts are kept in a file, so they open at once and work offline, and refreshed in the
 * background. A failed refresh keeps what is there.
 */
object LearnStore {

    private const val TAG = "LearnStore"

    /** Bump when [LearnEntry] changes shape: a stale file is then simply fetched again. */
    private const val CACHE = "learn_posts_v6.json"

    private const val POSTS_URL = "https://jlindemann.se/homepage/?rest_route=/wp/v2/posts" +
        "&per_page=100&_fields=id,date_gmt,title,content,jetpack_featured_media_url,_links&_embed=wp:term"
    private const val MAX_PAGES = 10
    private const val REFRESH_INTERVAL_MS = 5 * 60 * 1000L

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }
    private val refreshing = Mutex()

    @Volatile
    private var posts: List<LearnEntry>? = null

    fun content(context: Context): LearnContent {
        val loaded = posts ?: synchronized(this) {
            posts ?: loadCache(context).also { posts = it }
        }
        return LearnContent(loaded)
    }

    /**
     * Whether what is saved should be replaced. Recent posts can stand, so that returning to the tab
     * does not download them all again, but a saved result with nothing of a kind in it never can:
     * the tab would stay empty after the first post of that kind has been published.
     *
     * @param ageMs how long ago the posts were saved, or null when none have been
     */
    fun shouldFetch(ageMs: Long?, saved: LearnContent): Boolean =
        ageMs == null || ageMs >= REFRESH_INTERVAL_MS || saved.articles.isEmpty() || saved.guides.isEmpty()

    /**
     * Fetch the posts, unless that was done recently and [force] is not set.
     *
     * @return true when the posts are up to date, false when the fetch failed or offline mode is on
     */
    suspend fun refresh(context: Context, force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        refreshing.withLock {
            val file = File(context.filesDir, CACHE)
            val age = if (file.isFile) System.currentTimeMillis() - file.lastModified() else null
            if (!force && !shouldFetch(age, content(context))) return@withLock true
            if (OfflineMode.isOn) return@withLock false
            try {
                val fetched = fetchPosts()
                saveCache(file, fetched)
                posts = fetched
                true
            } catch (e: IOException) {
                Log.w(TAG, "Failed to fetch the posts", e)
                false
            } catch (e: RuntimeException) {
                // The site answered with something other than a list of posts.
                Log.w(TAG, "Failed to read the posts", e)
                false
            }
        }
    }

    private fun fetchPosts(): List<LearnEntry> {
        val entries = ArrayList<LearnEntry>()
        var page = 1
        var pages = 1
        while (page <= pages && page <= MAX_PAGES) {
            val request = Request.Builder().url("$POSTS_URL&page=$page").build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                pages = response.header("X-WP-TotalPages")?.toIntOrNull() ?: 1
                entries.addAll(WordPressPosts.parse(response.body.string()))
            }
            page++
        }
        return entries
    }

    private fun loadCache(context: Context): List<LearnEntry> = try {
        File(context.filesDir, CACHE).takeIf { it.isFile }?.readText()?.let { text ->
            JsonParser.parseString(text).asJsonArray.map { Gson().fromJson(it, LearnEntry::class.java) }
        }.orEmpty()
    } catch (e: Exception) {
        Log.w(TAG, "Failed to load the saved posts", e)
        emptyList()
    }

    /** Through a temporary file, so being killed halfway cannot leave half a list. */
    private fun saveCache(file: File, entries: List<LearnEntry>) {
        val temporary = File(file.parentFile, "${file.name}.tmp")
        temporary.writeText(Gson().toJson(entries))
        if (!temporary.renameTo(file)) throw IOException("Could not replace ${file.name}")
    }
}

/**
 * How far one entry has been read, as it crosses the wire in `learn.entries`.
 *
 * @property section the section being read
 * @property finished whether the end has ever been reached
 * @property opened when it was last opened, epoch ms
 */
data class LearnEntryState(val section: Int, val finished: Boolean, val opened: Long) {
    companion object {
        /**
         * The place from whichever device opened it last, and finished once finished anywhere. The
         * same whichever side is passed first, so two devices cannot flip a value back and forth.
         */
        fun merge(a: LearnEntryState, b: LearnEntryState): LearnEntryState = LearnEntryState(
            section = when {
                a.opened != b.opened -> if (a.opened > b.opened) a.section else b.section
                else -> maxOf(a.section, b.section)
            },
            finished = a.finished || b.finished,
            opened = maxOf(a.opened, b.opened)
        )

        fun merge(a: Map<String, LearnEntryState>, b: Map<String, LearnEntryState>): Map<String, LearnEntryState> =
            (a.keys + b.keys).associateWith { key ->
                val left = a[key]
                val right = b[key]
                if (left != null && right != null) merge(left, right) else (left ?: right)!!
            }
    }
}

/** How far the user has read: kept on the device, and synced with the rest of their progress. */
class LearnProgress(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isFinished(id: String): Boolean = prefs.getBoolean(KEY_FINISHED + id, false)

    /** The section to open [id] at. */
    fun section(id: String): Int = prefs.getInt(KEY_SECTION + id, 0)

    /** Remember that the user is reading [section] of [id]. */
    fun open(id: String, section: Int) {
        prefs.edit()
            .putInt(KEY_SECTION + id, section)
            .putLong(KEY_OPENED + id, System.currentTimeMillis())
            .apply()
    }

    /** Remember that the user reached the end of [id]. Opening it again starts from the top. */
    fun finish(id: String) {
        prefs.edit()
            .putBoolean(KEY_FINISHED + id, true)
            .putInt(KEY_SECTION + id, 0)
            .putLong(KEY_OPENED + id, System.currentTimeMillis())
            .apply()
    }

    /** The share of [entry] that is behind the user, 0 to 100. The section being read does not count yet. */
    fun percent(entry: LearnEntry): Int = when {
        isFinished(entry.id) -> 100
        entry.sections.isEmpty() -> 0
        else -> section(entry.id).coerceAtMost(entry.sections.size) * 100 / entry.sections.size
    }

    /**
     * The guide to pick up again, if the user left one unfinished: the one opened last. Articles are
     * short and read in one go, so one left open does not take its place.
     */
    fun inProgress(content: LearnContent): LearnEntry? {
        val states = snapshot()
        return content.guides
            .filter { it.id in states && !isFinished(it.id) }
            .maxByOrNull { states.getValue(it.id).opened }
    }

    /** Every entry the user has opened, as the sync writes them. */
    fun snapshot(): Map<String, LearnEntryState> =
        prefs.all.keys.filter { it.startsWith(KEY_OPENED) }.map { it.removePrefix(KEY_OPENED) }.associateWith { id ->
            LearnEntryState(section(id), isFinished(id), prefs.getLong(KEY_OPENED + id, 0L))
        }

    /**
     * Fold in entries from elsewhere (the cloud). Merged against what is here now rather than what
     * the sync read, since the user may have turned a page while it ran.
     */
    fun mergeFrom(entries: Map<String, LearnEntryState>) {
        val editor = prefs.edit()
        for ((id, state) in LearnEntryState.merge(snapshot(), entries)) {
            editor.putInt(KEY_SECTION + id, state.section)
                .putBoolean(KEY_FINISHED + id, state.finished)
                .putLong(KEY_OPENED + id, state.opened)
        }
        editor.apply()
    }

    private companion object {
        const val PREFS = "learn_progress"
        const val KEY_SECTION = "section_"
        const val KEY_FINISHED = "finished_"
        const val KEY_OPENED = "opened_"
    }
}
