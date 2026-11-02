package com.jlindemann.science.learn

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnStoreTest {

    private val minute = 60_000L

    private fun entry(kind: String) = LearnEntry("post-1", kind, "", null, "T", "Ti", 1, emptyList())

    private val both = LearnContent(listOf(entry(LearnEntry.GUIDE), entry(LearnEntry.ARTICLE)))

    @Test
    fun `nothing saved means fetching`() {
        assertTrue(LearnStore.shouldFetch(null, LearnContent(emptyList())))
    }

    @Test
    fun `recent posts stand and old ones do not`() {
        assertFalse(LearnStore.shouldFetch(1 * minute, both))
        assertTrue(LearnStore.shouldFetch(5 * minute, both))
        assertTrue(LearnStore.shouldFetch(60 * minute, both))
    }

    @Test
    fun `a recent result that is missing a kind of post is fetched again`() {
        // What happened in practice: fetched just before the first articles were published.
        assertTrue(LearnStore.shouldFetch(1 * minute, LearnContent(emptyList())))
        assertTrue(LearnStore.shouldFetch(1 * minute, LearnContent(listOf(entry(LearnEntry.GUIDE)))))
        assertTrue(LearnStore.shouldFetch(1 * minute, LearnContent(listOf(entry(LearnEntry.ARTICLE)))))
    }
}
