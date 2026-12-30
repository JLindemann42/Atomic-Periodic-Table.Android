package com.jlindemann.science.learn

import org.jsoup.Jsoup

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
data class GuideProgress(val finished: Int, val total: Int, val percent: Int) {

    /** How far along the user is, by the share of guides finished. The headline on All follows it. */
    val journey: Journey
        get() = when {
            finished == 0 -> Journey.NEW
            finished >= total -> Journey.ALL
            finished * 4 >= total * 3 -> Journey.MOST
            finished * 2 >= total -> Journey.HALF
            finished * 4 >= total -> Journey.QUARTER
            else -> Journey.STARTED
        }
}

enum class Journey { NEW, STARTED, QUARTER, HALF, MOST, ALL }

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
     * it was published, and guides published together go by the number they give themselves
     * ("Guide 4 of 20"), as on the website.
     */
    fun guidesByLevel(subject: String): List<GuideLevel> = byLevel(guides.filter { it.subject == subject })

    /** The guides of [topic], in the order of [guidesByLevel]. */
    fun topicGuidesByLevel(topic: String): List<GuideLevel> = byLevel(guides.filter { it.topic == topic })

    private fun byLevel(guides: List<LearnEntry>): List<GuideLevel> {
        val oldestFirst = inReadingOrder(guides)
        return (LearnEntry.LEVELS + null).mapNotNull { level ->
            oldestFirst.filter { it.level == level }.takeIf { it.isNotEmpty() }?.let { GuideLevel(level, it) }
        }
    }

    private val numbers: Map<String, Int?> by lazy { guides.associate { it.id to seriesNumber(it) } }

    private fun inReadingOrder(guides: List<LearnEntry>): List<LearnEntry> =
        guides.sortedWith(compareBy({ it.published ?: Long.MAX_VALUE }, { numbers[it.id] ?: Int.MAX_VALUE }))

    /**
     * The subject of [subjects] to go on with, the only one All shows: the one of the guide being read, or of the
     * guide read last, and once all of that subject is read the next one in order that is not. Null when every
     * guide is read.
     *
     * @param states every entry the user has opened
     */
    fun currentSubject(subjects: List<String>, states: Map<String, LearnEntryState>): String? {
        val finished = { guide: LearnEntry -> states[guide.id]?.finished == true }
        val opened = guides.filter { it.id in states }.sortedByDescending { states.getValue(it.id).opened }
        val last = opened.firstOrNull { !finished(it) } ?: opened.firstOrNull()
        val at = subjects.indexOf(last?.subject).coerceAtLeast(0)
        return (subjects.drop(at) + subjects.take(at)).firstOrNull { guideCount(it) > 0 && !isSubjectFinished(it, finished) }
    }

    /**
     * [subjects] as the band on All lists them: the one to go on with ([current]) first, then those after it in order,
     * round to the start, and those without a guide last.
     */
    fun bandOrder(subjects: List<String>, current: String?): List<String> {
        val at = subjects.indexOf(current).coerceAtLeast(0)
        return (subjects.drop(at) + subjects.take(at)).sortedBy { guideCount(it) == 0 }
    }

    /**
     * What a shelf of [subject] holds, [count] at most: its guides from the easiest level on, those not
     * [isFinished] first, so that it always starts with what to read next.
     */
    fun shelf(subject: String, count: Int, isFinished: (LearnEntry) -> Boolean): List<LearnEntry> =
        guidesByLevel(subject).flatMap { it.guides }.sortedBy(isFinished).take(count)

    /**
     * What Guides shows of [subject]: the level to go on with, which is the easiest one with a guide that is not
     * [isFinished], or the first once all are. Its guides not read yet come first, as on a [shelf]. Null without guides.
     */
    fun currentLevel(subject: String, isFinished: (LearnEntry) -> Boolean): GuideLevel? {
        val levels = guidesByLevel(subject)
        val level = levels.firstOrNull { !it.guides.all(isFinished) } ?: levels.firstOrNull() ?: return null
        return level.copy(guides = level.guides.sortedBy(isFinished))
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

    companion object {
        private val SERIES = Regex("\\bGuide\\s+(\\d+)\\s+of\\s+\\d+")

        /** The number a guide gives itself in a series, "Guide 4 of 20", in its opening lines; null when it gives none. */
        fun seriesNumber(guide: LearnEntry): Int? =
            guide.sections.firstOrNull()?.blocks.orEmpty().take(3).firstNotNullOfOrNull { block ->
                val text = block.text ?: block.html?.let { Jsoup.parse(it).text() }
                text?.let { SERIES.find(it) }?.groupValues?.get(1)?.toIntOrNull()
            }
    }
}
