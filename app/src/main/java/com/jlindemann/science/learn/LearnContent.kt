package com.jlindemann.science.learn

/**
 * One piece of a section. [type] says which fields are in use:
 * - [TEXT]: [text], or [html] for rich text
 * - [HEADING]: [text]
 * - [IMAGE]: [url] and [caption]
 * - [SVG]: an illustration drawn in the post, [svg] its markup (see [SvgMarkup]), [ratio] its height to its
 *   width, [text] what it shows and [caption]
 * - [TABLE]: [rows], the first of them the header
 * - [ORBITALS]: [element], [name], [config] and [note]
 * - [CHECK]: [question] and [answer]
 * - [QUIZ]: [question] and [options] as html, with [correct] the position of the right option
 * - [ASK]: the questions a guide suggests asking Ask Atomic, as plain text in [options]
 */
data class LearnBlock(
    val type: String,
    val text: String? = null,
    val html: String? = null,
    val url: String? = null,
    val caption: String? = null,
    val rows: List<List<String>>? = null,
    val element: String? = null,
    val name: String? = null,
    val config: String? = null,
    val note: String? = null,
    val question: String? = null,
    val answer: String? = null,
    val options: List<String>? = null,
    val correct: Int? = null,
    val svg: String? = null,
    val ratio: Float? = null
) {
    companion object {
        const val TEXT = "text"
        const val HEADING = "heading"
        const val IMAGE = "image"
        const val SVG = "svg"
        const val TABLE = "table"
        const val ORBITALS = "orbitals"
        const val CHECK = "check"
        const val QUIZ = "quiz"
        const val ASK = "ask"
    }
}

data class LearnSection(val title: String, val blocks: List<LearnBlock>)

/**
 * A guide or an article, from a post on the homepage (see [WordPressPosts]). Both read the same way;
 * a guide just has several sections to step through.
 *
 * @property topic the name of the topic a guide is listed under
 * @property imageUrl the post's featured image
 * @property published when the post was published, epoch ms
 * @property level one of [LEVELS], or null for a guide that has not been given one
 */
data class LearnEntry(
    val id: String,
    val kind: String,
    val subject: String,
    val topic: String? = null,
    val title: String,
    val tile: String,
    val minutes: Int,
    val sections: List<LearnSection>,
    val imageUrl: String? = null,
    val published: Long? = null,
    val level: String? = null
) {
    val isGuide: Boolean get() = kind == GUIDE

    companion object {
        const val GUIDE = "guide"
        const val ARTICLE = "article"

        const val INTRODUCTION = "introduction"

        const val BEGINNER = "beginner"
        const val INTERMEDIATE = "intermediate"
        const val ADVANCED = "advanced"

        /** The levels a guide can be tagged with, easiest first. */
        val LEVELS = listOf(BEGINNER, INTERMEDIATE, ADVANCED)
    }
}

/** The guides of one level, or of none when [level] is null. */
data class GuideLevel(val level: String?, val guides: List<LearnEntry>)

/**
 * How far through some guides the user is.
 *
 * @property percent across them all, counting those part read. It only reaches 100 once all are finished.
 */
data class GuideProgress(val finished: Int, val total: Int, val percent: Int)

/** Everything the Learn tab offers, newest first as the homepage lists it. */
data class LearnContent(val entries: List<LearnEntry>) {

    val guides: List<LearnEntry> get() = entries.filter { it.isGuide }
    val articles: List<LearnEntry> get() = entries.filter { !it.isGuide }

    /** The topics that have a guide. */
    val topics: List<String> get() = guides.mapNotNull { it.topic }.distinct()

    fun entry(id: String?): LearnEntry? = entries.firstOrNull { it.id == id }

    fun guideCount(subject: String): Int = guides.count { it.subject == subject }

    /** Whether [subject] has guides and every one of them [isFinished]. A new guide reopens it. */
    fun isSubjectFinished(subject: String, isFinished: (LearnEntry) -> Boolean): Boolean {
        val inSubject = guides.filter { it.subject == subject }
        return inSubject.isNotEmpty() && inSubject.all(isFinished)
    }

    /** @param percentOf how much of a guide is behind the user, 0 to 100 */
    fun guideProgress(percentOf: (LearnEntry) -> Int): GuideProgress = progressOf(guides, percentOf)

    fun subjectProgress(subject: String, percentOf: (LearnEntry) -> Int): GuideProgress =
        progressOf(guides.filter { it.subject == subject }, percentOf)

    /** @param level one of [LearnEntry.LEVELS], or null for the guides without one */
    fun levelProgress(level: String?, percentOf: (LearnEntry) -> Int): GuideProgress =
        progressOf(guides.filter { it.level == level }, percentOf)

    private fun progressOf(guides: List<LearnEntry>, percentOf: (LearnEntry) -> Int): GuideProgress {
        val percents = guides.map(percentOf)
        return GuideProgress(
            finished = percents.count { it == 100 },
            total = guides.size,
            percent = if (guides.isEmpty()) 0 else percents.sum() / guides.size
        )
    }

    /**
     * The guides of [subject], easiest level first and those without a level last. Levels with no
     * guides are left out. Within a level the oldest comes first, so that a series reads in the order
     * it was published.
     */
    fun guidesByLevel(subject: String): List<GuideLevel> = byLevel(guides.filter { it.subject == subject })

    /** The guides of [topic], in the order of [guidesByLevel]. */
    fun topicGuidesByLevel(topic: String): List<GuideLevel> = byLevel(guides.filter { it.topic == topic })

    private fun byLevel(guides: List<LearnEntry>): List<GuideLevel> {
        val oldestFirst = guides.sortedBy { it.published ?: Long.MAX_VALUE }
        return (LearnEntry.LEVELS + null).mapNotNull { level ->
            oldestFirst.filter { it.level == level }.takeIf { it.isNotEmpty() }?.let { GuideLevel(level, it) }
        }
    }

    /** The entries matching every word of [query], in order. A word can match the title, the subject, the topic or the level. */
    fun search(query: String): List<LearnEntry> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return entries.filter { entry ->
            val haystack = listOfNotNull(entry.title, entry.subject, entry.topic, entry.level)
                .joinToString(" ")
                .lowercase()
            words.all { it in haystack }
        }
    }
}
