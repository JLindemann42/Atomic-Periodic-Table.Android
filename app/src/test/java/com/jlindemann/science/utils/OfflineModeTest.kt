package com.jlindemann.science.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Offline mode is only as good as its least careful call. Whatever can reach the network may be used
 * in the files below, which ask [OfflineMode] first, and nowhere else.
 */
class OfflineModeTest {

    private val main = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private val sources = File(main, "java").walkTopDown().filter { it.extension == "kt" }.associate { it.name to code(it) }

    /** What can reach the network, and the files that may use it. */
    private val gated = mapOf(
        """\bOkHttpClient\b""" to setOf("LearnStore.kt"),
        """\bHttpGlideUrlLoader\b""" to setOf("OfflineGlideModule.kt"),
        """\bFirebaseFirestore\.getInstance\(""" to setOf(
            "AtomicApplication.kt", "OfflineMode.kt", "ChatHistoryManager.kt", "UnansweredQuestions.kt",
            "FavoritesSyncManager.kt", "ProgressSyncManager.kt"
        ),
        """\bBillingClient\.newBuilder\(""" to setOf("BillingManager.kt"),
        """\bReviewManagerFactory\b""" to setOf("UserActivity.kt"),
        """\bbeginSignIn\(""" to setOf("UserActivity.kt", "FlashCardActivity.kt", "FlashcardFragment.kt"),
        """\bsetAnalyticsCollectionEnabled\(""" to setOf("AnalyticsHelper.kt"),
        """\b(openConnection|openStream|HttpURLConnection|Socket|WebView|DownloadManager)\(""" to emptySet(),
    )

    @Test fun onlyGatedFilesReachTheNetwork() {
        for ((pattern, files) in gated) {
            val found = sources.filterValues { Regex(pattern).containsMatchIn(it) }.keys
            assertEquals("files that use $pattern", files, found)
            for (file in found) assertTrue("$file must ask OfflineMode first", "OfflineMode" in sources.getValue(file))
        }
    }

    /** Picasso has no gate, so it may only be given pictures that ship with the app. */
    @Test fun picassoOnlyLoadsBundledPictures() {
        for ((file, text) in sources) for (load in Regex("""Picasso\.get\(\)\.load\((.*)""").findAll(text)) {
            assertTrue("$file: ${load.value}", load.groupValues[1].startsWith("EmissionSpectrumUrl.of("))
        }
    }

    @Test fun glideIsGatedInTheManifest() {
        val manifest = File(main, "AndroidManifest.xml").readText()
        assertTrue(Regex("""OfflineGlideModule"\s+android:value="GlideModule"""").containsMatchIn(manifest))
    }

    @Test fun theSpectraShipWithTheApp() {
        val spectra = File(main, "assets/emission_lines").listFiles().orEmpty()
        assertEquals(94, spectra.size)
        for (file in spectra) assertTrue(file.name, String(file.readBytes(), 0, 4, Charsets.US_ASCII) == "GIF8")
    }

    private fun code(file: File) = file.readLines()
        .filterNot { it.trimStart().startsWith("import ") || it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
        .joinToString("\n")
}
