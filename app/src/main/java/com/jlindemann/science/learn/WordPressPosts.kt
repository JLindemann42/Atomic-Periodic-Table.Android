package com.jlindemann.science.learn

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import org.jsoup.parser.Parser
import org.jsoup.safety.Safelist
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.IdentityHashMap
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil
import kotlin.math.max

/**
 * Turns the homepage's WordPress posts into Learn entries. Pure, so it can be tested on saved
 * responses; [LearnStore] does the fetching.
 *
 * What a post becomes is decided on the homepage, by its categories and tags (see `docs/user-guide/
 * learning.md`):
 * - a post in the [GUIDE_TERM] category or tagged [GUIDE_TAG] is a guide, and every Heading 2 in it starts a new section;
 *   its tags say its subject, its level and its topic
 * - a post tagged [ARTICLE_TERM] is an article
 * - any other post stays on the website
 *
 * The HTML is taken apart into native blocks rather than shown in a WebView, so a post can never run
 * script in the app, and embeds that only make sense on the website are simply left behind.
 */
object WordPressPosts {

    const val GUIDE_TERM = "guides"
    const val GUIDE_TAG = "guide"
    const val ARTICLE_TERM = "article"
    const val ID_PREFIX = "post-"

    /** In order of precedence, for a post with several: an introduction to chemistry is an introduction. */
    private val SUBJECTS = listOf(LearnEntry.INTRODUCTION, "chemistry", "physics", "mathematics", "biology", "water")
    private const val DEFAULT_SUBJECT = "chemistry"
    private const val WORDS_PER_MINUTE = 200.0

    private val SAFE_HTML: Safelist = Safelist.none()
        .addTags("b", "strong", "i", "em", "u", "s", "br", "sub", "sup", "code", "a", "ul", "ol", "li")
        .addAttributes("a", "href")
        .addProtocols("a", "href", "http", "https")

    private val OUTPUT = Document.OutputSettings().prettyPrint(false)
    private val HEADING = Regex("h[1-6]")

    /** The posts in one page of `/wp/v2/posts`. A post that cannot be read is skipped. */
    fun parse(json: String): List<LearnEntry> =
        JsonParser.parseString(json).asJsonArray.mapNotNull { element ->
            try {
                entry(element.asJsonObject)
            } catch (_: RuntimeException) {
                null
            }
        }

    private fun entry(post: JsonObject): LearnEntry? {
        val title = Parser.unescapeEntities(post.rendered("title"), false).trim()
        val terms = terms(post)
        val slugs = terms.map { it.slug }
        val isGuide = GUIDE_TERM in slugs || GUIDE_TAG in slugs
        if (!isGuide && ARTICLE_TERM !in slugs) return null

        val document = Jsoup.parseBodyFragment(post.rendered("content"), BASE_URL)
        document.outputSettings(OUTPUT)
        val sections = Walker(title, isGuide).sections(document.body())
        if (sections.isEmpty()) return null

        return LearnEntry(
            id = ID_PREFIX + post.get("id").asLong,
            kind = if (isGuide) LearnEntry.GUIDE else LearnEntry.ARTICLE,
            subject = if (isGuide) SUBJECTS.firstOrNull { it in slugs } ?: DEFAULT_SUBJECT else "",
            // A guide's tag that does not name its subject or level names its topic.
            topic = if (isGuide) terms.firstOrNull { it.isTag && it.slug !in SUBJECTS && it.slug !in LearnEntry.LEVELS && it.slug != GUIDE_TERM && it.slug != GUIDE_TAG && it.slug != ARTICLE_TERM }?.name else null,
            // The easiest, should a post carry more than one.
            level = if (isGuide) LearnEntry.LEVELS.firstOrNull { it in slugs } else null,
            title = title,
            tile = tile(title),
            minutes = max(1, ceil(document.body().text().split(Regex("\\s+")).size / WORDS_PER_MINUTE).toInt()),
            sections = sections,
            imageUrl = post.string("jetpack_featured_media_url")?.takeIf(::isWebUrl),
            published = published(post.string("date_gmt"))
        )
    }

    private class Term(val slug: String, val name: String, val isTag: Boolean)

    /** A post's categories and tags, embedded by `_embed=wp:term`. */
    private fun terms(post: JsonObject): List<Term> {
        val groups = post.getAsJsonObject("_embedded")?.getAsJsonArray("wp:term") ?: return emptyList()
        return groups.flatMap { group ->
            group.asJsonArray.mapNotNull { element ->
                val term = element.asJsonObject
                val slug = term.string("slug")?.lowercase() ?: return@mapNotNull null
                // Capitalised for display, since a tag is often typed in lower case.
                val name = Parser.unescapeEntities(term.string("name") ?: slug, false).replaceFirstChar { it.uppercase() }
                Term(slug, name, term.string("taxonomy") == "post_tag")
            }
        }
    }

    private fun JsonObject.rendered(field: String): String =
        getAsJsonObject(field).get("rendered").asString

    private fun JsonObject.string(field: String): String? =
        get(field)?.takeUnless(JsonElement::isJsonNull)?.asString?.takeIf { it.isNotBlank() }

    /** The fallback tile: the first two letters of the title's first word, as `At` for Atomic 5.3.0. */
    fun tile(title: String): String {
        val word = Regex("\\p{L}+").find(title)?.value.orEmpty()
        return word.take(2).lowercase().replaceFirstChar { it.uppercase() }
    }

    private fun published(dateGmt: String?): Long? = try {
        dateGmt?.let {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)
                .apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(it)?.time
        }
    } catch (_: java.text.ParseException) {
        null
    }

    private fun isWebUrl(url: String): Boolean = url.startsWith("https://") || url.startsWith("http://")

    /**
     * A small version of an image for a list. The site serves its images through Jetpack's image
     * service, which resizes on request; anywhere else the original is all there is.
     */
    fun thumbnail(url: String, width: Int): String =
        if (Regex("^https://i\\d\\.wp\\.com/").containsMatchIn(url)) "${url.substringBefore('?')}?w=$width&ssl=1" else url

    /** Collects a post's blocks, starting a new section at each Heading 2 of a guide. */
    private class Walker(private val title: String, private val splitSections: Boolean) {

        private val sections = ArrayList<LearnSection>()
        private var sectionTitle = title
        private var blocks = ArrayList<LearnBlock>()
        private var question: String? = null

        /** The text of the heading the walk is under, of any level. */
        private var lastHeading = ""

        /** Each multiple choice question's paragraph, with the block to show in its place. */
        private val quizzes = IdentityHashMap<Element, LearnBlock>()

        /** What the [quizzes] have taken over: their lists of options, and the answers. */
        private val usedByQuiz: MutableSet<Element> = Collections.newSetFromMap(IdentityHashMap())

        fun sections(body: Element): List<LearnSection> {
            if (splitSections) body.select("details").forEach(::findQuiz)
            walkChildren(body)
            closeSection()
            return sections
        }

        private fun closeSection() {
            flushQuestion()
            if (blocks.isNotEmpty()) sections.add(LearnSection(sectionTitle, blocks))
            blocks = ArrayList()
        }

        /**
         * Multiple choice, written so that it also reads well on the website: paragraphs numbered as
         * questions, each followed by a list of options lettered from `A)`, and then a Details block
         * with the answers, as `1. B · 2. C · 3. A`. What the answers do not cover stays as it is.
         */
        private fun findQuiz(details: Element) {
            val answers = ANSWER_KEY.findAll(details.text()).associate { it.groupValues[1].toInt() to it.groupValues[2][0] }
            if (answers.isEmpty()) return
            val lists = generateSequence(details.previousElementSibling()) { it.previousElementSibling() }
                .takeWhile { !it.normalName().matches(HEADING) && it.normalName() != "details" }
                .filter(::isOptionList)
                .toList()
                .reversed()
            var found = 0
            lists.forEachIndexed { index, list ->
                val paragraph = list.previousElementSibling()?.takeIf { it.normalName() == "p" } ?: return@forEachIndexed
                val number = QUESTION_NUMBER.find(paragraph.text())?.groupValues?.get(1)?.toInt() ?: (index + 1)
                val correct = (answers[number] ?: return@forEachIndexed) - 'A'
                if (correct !in list.children().indices) return@forEachIndexed
                quizzes[paragraph] = LearnBlock(
                    LearnBlock.QUIZ,
                    question = withoutPrefix(paragraph, QUESTION_NUMBER),
                    options = list.children().map { withoutPrefix(it, OPTION_LETTER) },
                    correct = correct
                )
                usedByQuiz.add(list)
                found++
            }
            if (found > 0 && found == lists.size) usedByQuiz.add(details)
        }

        private fun isOptionList(element: Element): Boolean {
            val items = element.children()
            return element.normalName() == "ul" && items.size >= 2 && items.withIndex().all { (index, item) ->
                OPTION_LETTER.find(item.text())?.groupValues?.get(1)?.get(0) == 'A' + index
            }
        }

        /** The clean html of [element], without what [prefix] matches at the start of its text. */
        private fun withoutPrefix(element: Element, prefix: Regex): String {
            val copy = element.clone()
            copy.allElements.flatMap { it.textNodes() }.firstOrNull { !it.isBlank }?.let { first ->
                first.text(first.text().trimStart().replaceFirst(prefix, ""))
            }
            return Jsoup.clean(copy.html(), BASE_URL, SAFE_HTML, OUTPUT).trim()
        }

        /** A question nobody answered is just a paragraph. */
        private fun flushQuestion() {
            question?.let { blocks.add(LearnBlock(LearnBlock.TEXT, text = "$QUESTION_MARK $it")) }
            question = null
        }

        private fun walkChildren(parent: Element) {
            for (node in parent.childNodes()) {
                when {
                    node is Element -> walk(node)
                    node is TextNode && !node.isBlank -> addHtml(node.text())
                }
            }
        }

        private fun walk(element: Element) {
            quizzes[element]?.let {
                flushQuestion()
                blocks.add(it)
                return
            }
            if (element in usedByQuiz) return
            val tag = element.normalName()
            when {
                tag.matches(HEADING) -> heading(tag, element.text())
                tag == "p" -> paragraph(element)
                tag == "ul" && splitSections && lastHeading.equals(ASK_HEADING, ignoreCase = true) -> askList(element)
                tag == "ul" -> addHtml(element.outerHtml())
                tag == "svg" -> drawing(element, null)
                tag == "ol" -> orderedList(element)
                tag == "blockquote" || tag == "pre" -> addHtml(element.html())
                tag == "table" -> table(element)
                tag == "img" -> image(element, null)
                tag == "figure" -> figure(element)
                tag == "script" || tag == "style" || tag == "iframe" || tag == "hr" -> Unit
                else -> walkChildren(element)
            }
        }

        /** Numbered by hand: Android draws every list item as a bullet, and here the order is the point. */
        private fun orderedList(element: Element) {
            addHtml(element.children().mapIndexed { index, item -> "${index + 1}. ${item.html()}" }.joinToString("<br>"))
        }

        private fun heading(tag: String, text: String) {
            if (text.isBlank()) return
            lastHeading = text.trim()
            if (splitSections && tag == SECTION_HEADING) {
                closeSection()
                sectionTitle = text
            } else {
                flushQuestion()
                blocks.add(LearnBlock(LearnBlock.HEADING, text = text))
            }
        }

        private fun paragraph(element: Element) {
            element.select("img").forEach { image(it, null) }
            val text = element.text()
            if (splitSections) {
                when {
                    text.startsWith(ANSWER_MARK) && question != null -> {
                        blocks.add(LearnBlock(LearnBlock.CHECK, question = question, answer = text.removePrefix(ANSWER_MARK).trim()))
                        question = null
                        return
                    }
                    text.startsWith(QUESTION_MARK) -> {
                        flushQuestion()
                        question = text.removePrefix(QUESTION_MARK).trim()
                        return
                    }
                    text.startsWith(ORBITALS_MARK) && orbitals(text) -> return
                }
            }
            addHtml(element.html())
        }

        /** `[orbitals] O | Oxygen | 1s2 2s2 2p4 | two unpaired electrons`. Anything else stays text. */
        private fun orbitals(text: String): Boolean {
            val cells = text.removePrefix(ORBITALS_MARK).split('|').map { it.trim() }
            if (cells.size < 3 || OrbitalFill.parse(cells[2]).isEmpty()) return false
            flushQuestion()
            blocks.add(
                LearnBlock(LearnBlock.ORBITALS, element = cells[0], name = cells[1], config = cells[2], note = cells.getOrNull(3))
            )
            return true
        }

        /**
         * The questions a guide suggests under its "Ask Atomic" heading, written in quotes so that they
         * read as something to type on the website. In the app they are something to tap.
         */
        private fun askList(element: Element) {
            val questions = element.children().filter { it.normalName() == "li" }
                .map { it.text().trim().removePrefix("“").removePrefix("\"").removeSuffix("”").removeSuffix("\"").trim() }
                .filter { it.isNotEmpty() }
            if (questions.isEmpty()) return addHtml(element.outerHtml())
            flushQuestion()
            blocks.add(LearnBlock(LearnBlock.ASK, options = questions))
        }

        /** An illustration drawn in the post, with the caption under it. */
        private fun drawing(svg: Element, caption: String?) {
            val drawing = SvgMarkup.drawing(svg) ?: return
            flushQuestion()
            blocks.add(
                LearnBlock(
                    LearnBlock.SVG, svg = drawing.markup, ratio = drawing.ratio, text = drawing.label,
                    caption = caption?.trim()?.takeIf { it.isNotEmpty() }
                )
            )
        }

        private fun figure(element: Element) {
            val table = element.selectFirst("table")
            val images = element.select("img")
            val link = element.selectFirst("a[href]")
            val drawings = element.select("svg")
            when {
                // The guides' illustrations: an SVG drawing in a figure, with its caption under it.
                drawings.isNotEmpty() -> drawings.forEach { drawing(it, element.selectFirst("figcaption")?.text()) }
                table != null -> table(table)
                images.isNotEmpty() -> images.forEach { image(it, element.selectFirst("figcaption")?.text()) }
                // An embed: what it shows stays on the website, but where it points is still useful.
                link != null && link.text().isNotBlank() -> addHtml(link.outerHtml())
            }
        }

        private fun image(element: Element, caption: String?) {
            val url = element.absUrl("src")
            if (!isWebUrl(url)) return
            flushQuestion()
            blocks.add(LearnBlock(LearnBlock.IMAGE, url = url, caption = caption?.takeIf { it.isNotBlank() }))
        }

        private fun table(element: Element) {
            val rows = element.select("tr")
                .map { row -> row.select("th, td").map { it.text() } }
                .filter { it.isNotEmpty() }
            if (rows.isEmpty()) return
            flushQuestion()
            blocks.add(LearnBlock(LearnBlock.TABLE, rows = rows))
        }

        private fun addHtml(html: String) {
            val clean = Jsoup.clean(html, BASE_URL, SAFE_HTML, OUTPUT).trim()
            if (Jsoup.parseBodyFragment(clean).body().text().isBlank()) return
            flushQuestion()
            blocks.add(LearnBlock(LearnBlock.TEXT, html = clean))
        }
    }

    private const val BASE_URL = "https://jlindemann.se/homepage/"
    private const val SECTION_HEADING = "h2"
    private const val QUESTION_MARK = "Q:"
    private const val ANSWER_MARK = "A:"
    private const val ORBITALS_MARK = "[orbitals]"
    private const val ASK_HEADING = "Ask Atomic"

    private val ANSWER_KEY = Regex("(\\d+)\\s*[.):]\\s*([A-Z])\\b")
    private val QUESTION_NUMBER = Regex("^(\\d+)[.)]\\s*")
    private val OPTION_LETTER = Regex("^([A-Z])[.)]\\s+")
}
