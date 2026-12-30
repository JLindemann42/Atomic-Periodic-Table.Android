package com.jlindemann.science.learn

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WordPressPostsTest {

    /** A post as `/wp/v2/posts` sends it, with `_embed=wp:term`. */
    private fun post(
        title: String = "A post",
        content: String,
        categories: List<String> = listOf("uncategorized"),
        tags: List<String> = listOf("article"),
        id: Long = 7,
        image: String = ""
    ): Map<String, Any> = mapOf(
        "id" to id,
        "date_gmt" to "2026-10-30T09:00:00",
        "title" to mapOf("rendered" to title),
        "content" to mapOf("rendered" to content),
        "jetpack_featured_media_url" to image,
        "_embedded" to mapOf(
            "wp:term" to listOf(
                categories.map { mapOf("taxonomy" to "category", "slug" to it, "name" to it.replaceFirstChar(Char::uppercase)) },
                tags.map { mapOf("taxonomy" to "post_tag", "slug" to it, "name" to it) }
            )
        )
    )

    private fun parse(vararg posts: Map<String, Any>) = WordPressPosts.parse(Gson().toJson(posts))

    private fun single(vararg posts: Map<String, Any>) = parse(*posts).single()

    // ---- Which posts become what ---------------------------------------------------------------

    @Test
    fun `a post is an article, whole, with its metadata`() {
        val entry = single(
            post(
                "Atomic 5.3.0 &#8211; AI Enhanced",
                "<p>First</p><h2>Part</h2><p>Second</p>",
                id = 11031,
                image = "https://i0.wp.com/a.jpg?fit=1280%2C720&ssl=1"
            )
        )
        assertEquals("post-11031", entry.id)
        assertEquals(LearnEntry.ARTICLE, entry.kind)
        assertEquals("Atomic 5.3.0 – AI Enhanced", entry.title)
        assertEquals("At", entry.tile)
        assertEquals("https://i0.wp.com/a.jpg?fit=1280%2C720&ssl=1", entry.imageUrl)
        assertEquals(1793350800000L, entry.published)
        assertEquals(1, entry.minutes)
        // An article does not split at its headings.
        assertEquals(listOf("Atomic 5.3.0 – AI Enhanced"), entry.sections.map { it.title })
        assertEquals(LearnBlock.HEADING, entry.sections[0].blocks[1].type)
    }

    @Test
    fun `only a post tagged article or in the guides category reaches the app`() {
        val kept = parse(
            post("#11 Sodium", "<p>Yes</p>", id = 1),
            post("Atomic 5.3.0", "<p>No tag</p>", tags = emptyList(), id = 2),
            post("PaperSplash 1.13", "<p>Other tags</p>", categories = listOf("papersplash"), tags = listOf("update"), id = 3),
            post("A guide", "<p>Yes</p>", categories = listOf("guides"), tags = emptyList(), id = 4)
        )
        assertEquals(listOf("post-1", "post-4"), kept.map { it.id })
    }

    @Test
    fun `a guide also tagged article is a guide, and the tag is not its topic`() {
        val entry = single(post("G", "<p>One</p>", categories = listOf("guides"), tags = listOf("article")))
        assertEquals(LearnEntry.GUIDE, entry.kind)
        assertNull(entry.topic)
    }

    @Test
    fun `a post with nothing to show is dropped and a broken one does not lose the rest`() {
        val json = Gson().toJson(listOf(post("Only script", "<script>x()</script>", id = 1), mapOf("id" to 2), post("Fine", "<p>Text</p>", id = 3)))
        assertEquals(listOf("post-3"), WordPressPosts.parse(json).map { it.id })
    }

    // ---- Guides --------------------------------------------------------------------------------

    @Test
    fun `every Heading 2 of a guide starts a section, and the text before it is an introduction`() {
        val entry = single(
            post(
                "Bonding",
                "<p>Intro</p><h2>Ionic</h2><p>One</p><h3>Lattices</h3><p>Two</p><h2>Covalent</h2><p>Three</p>",
                categories = listOf("guides"),
                tags = listOf("physics", "bonding")
            )
        )
        assertEquals(LearnEntry.GUIDE, entry.kind)
        assertEquals("physics", entry.subject)
        assertEquals("Bonding", entry.topic)
        assertEquals(listOf("Bonding", "Ionic", "Covalent"), entry.sections.map { it.title })
        // A smaller heading stays inside its section.
        assertEquals(listOf(LearnBlock.TEXT, LearnBlock.HEADING, LearnBlock.TEXT), entry.sections[1].blocks.map { it.type })
    }

    @Test
    fun `a guide's subject tag does not become its topic, and its category never does`() {
        val entry = single(post("G", "<p>One</p>", categories = listOf("guides", "general"), tags = listOf("biology")))
        assertEquals("biology", entry.subject)
        assertNull(entry.topic)
    }

    @Test
    fun `a guide about water is listed under Water, by its tag or its category`() {
        val tagged = single(post("G", "<p>One</p>", categories = listOf("guides", "water"), tags = listOf("advanced", "guide", "water")))
        assertEquals("water", tagged.subject)
        assertEquals(LearnEntry.ADVANCED, tagged.level)
        assertNull(tagged.topic)
        assertEquals("water", single(post("G", "<p>One</p>", categories = listOf("guides", "water"))).subject)
    }

    @Test
    fun `a guide written the way the example post is reads as it should`() {
        val entry = single(
            post(
                "Electron configuration",
                """
                <p class="wp-block-paragraph">Every element&#8217;s chemistry comes down to its electrons.</p>
                <h2 class="wp-block-heading">Shells and subshells</h2>
                <p class="wp-block-paragraph">Electrons occupy shells.</p>
                <figure class="wp-block-table"><table><thead><tr><th>Subshell</th><th>Orbitals</th></tr></thead><tbody><tr><td>s</td><td>1</td></tr></tbody></table></figure>
                <p class="wp-block-paragraph">Q: How many electrons fit in a 3d subshell?</p>
                <p class="wp-block-paragraph">A: Ten. A d subshell has five orbitals.</p>
                <h2 class="wp-block-heading">Hund&#8217;s rule</h2>
                <h3 class="wp-block-heading">The order</h3>
                <ol class="wp-block-list"><li>1s, 2s, 2p</li><li>3s, 3p</li></ol>
                <p class="wp-block-paragraph">[orbitals] C | Carbon | 1s2 2s2 2p2 | two unpaired electrons</p>
                <p class="wp-block-paragraph">[orbitals] N | Nitrogen | 1s2 2s2 2p3 | three unpaired electrons</p>
                """.trimIndent(),
                categories = listOf("guides"),
                tags = listOf("atoms", "chemistry")
            )
        )
        assertEquals("chemistry", entry.subject)
        assertEquals("Atoms", entry.topic)
        assertEquals(listOf("Electron configuration", "Shells and subshells", "Hund’s rule"), entry.sections.map { it.title })
        assertEquals(listOf(LearnBlock.TEXT, LearnBlock.TABLE, LearnBlock.CHECK), entry.sections[1].blocks.map { it.type })
        assertEquals(
            listOf(LearnBlock.HEADING, LearnBlock.TEXT, LearnBlock.ORBITALS, LearnBlock.ORBITALS),
            entry.sections[2].blocks.map { it.type }
        )
    }

    @Test
    fun `the tag introduction beats another subject, and is not the guide's topic`() {
        val entry = single(post("G", "<p>One</p>", categories = listOf("guides"), tags = listOf("chemistry", "introduction", "atoms")))
        assertEquals(LearnEntry.INTRODUCTION, entry.subject)
        assertEquals("Atoms", entry.topic)
    }

    @Test
    fun `the tag guide makes a post a guide, and is not its topic`() {
        val entry = single(post("G", "<p>One</p>", tags = listOf("beginner", "chemistry", "guide")))
        assertEquals(LearnEntry.GUIDE, entry.kind)
        assertEquals(LearnEntry.BEGINNER, entry.level)
        assertNull(entry.topic)
    }

    @Test
    fun `a level tag sets a guide's level, whatever its case, and is not its topic`() {
        val entry = single(post("G", "<p>One</p>", categories = listOf("guides"), tags = listOf("Beginner", "atoms", "chemistry")))
        assertEquals(LearnEntry.BEGINNER, entry.level)
        assertEquals("Atoms", entry.topic)
    }

    @Test
    fun `a guide with no level tag has none, and neither does an article`() {
        assertNull(single(post("G", "<p>One</p>", categories = listOf("guides"), tags = listOf("atoms"))).level)
        assertNull(single(post("P", "<p>One</p>", tags = listOf("article", "advanced"))).level)
    }

    @Test
    fun `a guide with several level tags takes the easiest`() {
        val entry = single(post("G", "<p>One</p>", categories = listOf("guides"), tags = listOf("advanced", "intermediate")))
        assertEquals(LearnEntry.INTERMEDIATE, entry.level)
        assertNull(entry.topic)
    }

    @Test
    fun `an ordered list keeps its numbers`() {
        val html = single(post("P", "<ol><li>First</li><li><strong>Second</strong></li></ol>")).sections[0].blocks.single().html
        assertEquals("1. First<br>2. <strong>Second</strong>", html)
    }

    @Test
    fun `a guide that opens with a heading has no empty introduction`() {
        val entry = single(post("G", "<h2>First</h2><p>One</p><h2>Empty</h2><h2>Last</h2><p>Two</p>", categories = listOf("guides")))
        assertEquals(listOf("First", "Last"), entry.sections.map { it.title })
    }

    @Test
    fun `a guide with no heading is one section, in the default subject`() {
        val entry = single(post("G", "<p>One</p>", categories = listOf("guides")))
        assertEquals(listOf("G"), entry.sections.map { it.title })
        assertEquals("chemistry", entry.subject)
        assertNull(entry.topic)
    }

    @Test
    fun `Q and A paragraphs become a quick check`() {
        val blocks = single(
            post("G", "<h2>S</h2><p>Q: How many?</p><p>A: Ten.</p><p>After</p>", categories = listOf("guides"))
        ).sections[0].blocks
        assertEquals("How many?", blocks[0].question)
        assertEquals("Ten.", blocks[0].answer)
        assertEquals(LearnBlock.CHECK, blocks[0].type)
        assertEquals(LearnBlock.TEXT, blocks[1].type)
    }

    @Test
    fun `a question without an answer stays readable`() {
        val blocks = single(post("G", "<p>Q: How many?</p><p>Something else</p>", categories = listOf("guides"))).sections[0].blocks
        assertEquals("Q: How many?", blocks[0].text)
        assertEquals("Something else", blocks[1].html)
    }

    private val quiz = """
        <h2>Check yourself</h2>
        <p class="wp-block-paragraph"><strong>1. What happens when you tap an element?</strong></p>
        <ul class="wp-block-list"><li>A) It&#8217;s added to your favourites</li><li>B) Its element page opens</li><li>C) The table switches data</li></ul>
        <p class="wp-block-paragraph"><strong>2. You want the molar mass of CO<sub>2</sub>. Where?</strong></p>
        <ul class="wp-block-list"><li>A) The isotope table</li><li>B) The carbon page</li><li>C) The <em>molar mass</em> tool</li></ul>
        <details class="wp-block-details"><summary>Show answers</summary><p>1. B · 2. C</p></details>
    """.trimIndent()

    @Test
    fun `numbered questions with lettered options and an answer key become a quiz`() {
        val blocks = single(post("G", quiz, categories = listOf("guides"))).sections.single().blocks
        assertEquals(listOf(LearnBlock.QUIZ, LearnBlock.QUIZ), blocks.map { it.type })
        assertEquals("<strong>What happens when you tap an element?</strong>", blocks[0].question)
        assertEquals(listOf("It’s added to your favourites", "Its element page opens", "The table switches data"), blocks[0].options)
        assertEquals(1, blocks[0].correct)
        assertEquals(2, blocks[1].correct)
    }

    @Test
    fun `a quiz keeps formatting in its questions and options`() {
        val second = single(post("G", quiz, categories = listOf("guides"))).sections.single().blocks[1]
        assertEquals("<strong>You want the molar mass of CO<sub>2</sub>. Where?</strong>", second.question)
        assertEquals("The <em>molar mass</em> tool", second.options?.last())
    }

    @Test
    fun `options without answers stay as a list`() {
        val blocks = single(
            post("G", "<p>1. Which?</p><ul><li>A) One</li><li>B) Two</li></ul>", categories = listOf("guides"))
        ).sections.single().blocks
        assertEquals(listOf(LearnBlock.TEXT, LearnBlock.TEXT), blocks.map { it.type })
    }

    @Test
    fun `a Details block that is not an answer key is left to read`() {
        val blocks = single(
            post("G", "<p>1. Which?</p><ul><li>A) One</li><li>B) Two</li></ul><details><summary>More</summary><p>Some notes</p></details>", categories = listOf("guides"))
        ).sections.single().blocks
        assertEquals(listOf(LearnBlock.TEXT, LearnBlock.TEXT, LearnBlock.TEXT, LearnBlock.TEXT), blocks.map { it.type })
    }

    @Test
    fun `an answer that is not among the options leaves the question as text, and the answers in view`() {
        val blocks = single(
            post("G", "<p>1. Which?</p><ul><li>A) One</li><li>B) Two</li></ul><details><summary>Show</summary><p>1. D</p></details>", categories = listOf("guides"))
        ).sections.single().blocks
        assertTrue(blocks.none { it.type == LearnBlock.QUIZ })
        assertTrue(blocks.any { it.html == "1. D" })
    }

    @Test
    fun `an ordinary list is not mistaken for options`() {
        val blocks = single(
            post("G", "<p>1. Steps</p><ul><li>First</li><li>Second</li></ul><details><summary>Show</summary><p>1. A</p></details>", categories = listOf("guides"))
        ).sections.single().blocks
        assertTrue(blocks.none { it.type == LearnBlock.QUIZ })
    }

    @Test
    fun `an article leaves a quiz as text`() {
        val blocks = single(post("P", quiz)).sections.single().blocks
        assertTrue(blocks.none { it.type == LearnBlock.QUIZ })
    }

    @Test
    fun `an orbitals line becomes a diagram, and a bad one stays text`() {
        val good = single(post("G", "<p>[orbitals] O | Oxygen | 1s2 2s2 2p4 | two unpaired</p>", categories = listOf("guides"))).sections[0].blocks[0]
        assertEquals(LearnBlock.ORBITALS, good.type)
        assertEquals("O", good.element)
        assertEquals("Oxygen", good.name)
        assertEquals("1s2 2s2 2p4", good.config)
        assertEquals("two unpaired", good.note)

        val bad = single(post("G", "<p>[orbitals] O | Oxygen | not a config</p>", categories = listOf("guides"))).sections[0].blocks[0]
        assertEquals(LearnBlock.TEXT, bad.type)
    }

    @Test
    fun `an article leaves the guide syntax alone`() {
        val blocks = single(post("P", "<p>Q: Why?</p><p>A: Because.</p>")).sections[0].blocks
        assertEquals(listOf(LearnBlock.TEXT, LearnBlock.TEXT), blocks.map { it.type })
    }

    // ---- HTML ----------------------------------------------------------------------------------

    @Test
    fun `text keeps its emphasis and links and loses everything unsafe`() {
        val html = single(
            post("P", """<p class="x" onclick="evil()"><strong>Bold</strong> <a href="https://a.se" onclick="evil()">link</a> <a href="javascript:evil()">bad</a><script>evil()</script></p>""")
        ).sections[0].blocks.single().html!!
        assertTrue(html, "<strong>Bold</strong>" in html)
        assertTrue(html, """<a href="https://a.se">link</a>""" in html)
        assertFalse(html, "evil" in html)
        assertFalse(html, "class" in html)
    }

    @Test
    fun `lists survive, and scripts, frames and rules do not`() {
        val blocks = single(
            post("P", "<ul><li>One</li></ul><script>x()</script><iframe src='https://a.se'></iframe><hr><style>a{}</style>")
        ).sections[0].blocks
        assertEquals("<ul><li>One</li></ul>", blocks.single().html)
    }

    @Test
    fun `a figure gives its image and caption`() {
        val block = single(
            post("P", """<figure class="wp-block-image"><img src="https://a.se/i.png"><figcaption>Neon</figcaption></figure>""")
        ).sections[0].blocks.single()
        assertEquals(LearnBlock.IMAGE, block.type)
        assertEquals("https://a.se/i.png", block.url)
        assertEquals("Neon", block.caption)
    }

    @Test
    fun `an image that is not on the web is dropped`() {
        val entry = single(post("P", """<p>Text<img src="data:image/png;base64,AAAA"></p>"""))
        assertEquals(listOf(LearnBlock.TEXT), entry.sections[0].blocks.map { it.type })
    }

    @Test
    fun `a table figure gives its rows, header first`() {
        val block = single(
            post("P", """<figure class="wp-block-table"><table><thead><tr><th>Property</th><th>Value</th></tr></thead><tbody><tr><td>Symbol</td><td>Ne</td></tr></tbody></table></figure>""")
        ).sections[0].blocks.single()
        assertEquals(LearnBlock.TABLE, block.type)
        assertEquals(listOf(listOf("Property", "Value"), listOf("Symbol", "Ne")), block.rows)
    }

    @Test
    fun `an embed is reduced to its link`() {
        val block = single(
            post("P", """<figure class="wp-block-embed"><div><blockquote><a href="https://play.google.com/x">Get Atomic</a></blockquote><iframe src="https://a.se"></iframe></div></figure>""")
        ).sections[0].blocks.single()
        assertEquals("""<a href="https://play.google.com/x">Get Atomic</a>""", block.html)
    }

    @Test
    fun `layout wrappers are looked through`() {
        val blocks = single(post("P", """<div class="wp-block-columns"><div><p>One</p></div><div><p>Two</p></div></div>""")).sections[0].blocks
        assertEquals(listOf("One", "Two"), blocks.map { it.html })
    }

    @Test
    fun `reading time follows the length`() {
        val words = (1..500).joinToString(" ") { "word" }
        assertEquals(3, single(post("P", "<p>$words</p>")).minutes)
    }

    // ---- The import file ----------------------------------------------------------------------

    @Test
    fun `the articles in the import file read as articles`() {
        val file = listOf("../data/wordpress/atomic-articles.xml", "data/wordpress/atomic-articles.xml")
            .map(::File)
            .first { it.isFile }
        val items = Regex("""<item>.*?</item>""", RegexOption.DOT_MATCHES_ALL).findAll(file.readText()).map { it.value }.toList()
        assertEquals(4, items.size)

        for (item in items) {
            assertTrue(item, """nicename="article"""" in item)
            val title = Regex("<title>(.*?)</title>").find(item)!!.groupValues[1]
            val content = Regex("""<content:encoded><!\[CDATA\[(.*?)]]>""", RegexOption.DOT_MATCHES_ALL).find(item)!!.groupValues[1]
            val entry = single(post(title, content))

            assertEquals(LearnEntry.ARTICLE, entry.kind)
            val blocks = entry.sections.single().blocks
            assertTrue(title, blocks.count { it.type == LearnBlock.HEADING } >= 4)
            assertTrue(title, blocks.none { it.html.orEmpty().contains("wp:") })
            assertTrue(title, entry.minutes >= 2)
        }
    }

    // ---- Images --------------------------------------------------------------------------------

    @Test
    fun `thumbnails are asked of the image service when there is one`() {
        assertEquals(
            "https://i0.wp.com/jlindemann.se/a.jpg?w=168&ssl=1",
            WordPressPosts.thumbnail("https://i0.wp.com/jlindemann.se/a.jpg?fit=1280%2C720&ssl=1", 168)
        )
        assertEquals("https://other.se/a.jpg?x=1", WordPressPosts.thumbnail("https://other.se/a.jpg?x=1", 168))
    }

    // ---- The saved copy ------------------------------------------------------------------------

    @Test
    fun `an entry survives the file it is saved in`() {
        val entry = single(post("P", """<h2>Head</h2><p>Text</p><figure class="wp-block-table"><table><tr><td>A</td></tr></table></figure>"""))
        assertEquals(entry, Gson().fromJson(Gson().toJson(entry), LearnEntry::class.java))
    }

    // ---- Illustrations and Ask Atomic ---------------------------------------------------------

    private val drawing = """<figure class="atomic-figure" style="margin:1.5em 0"><svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 700 380" width="700" role="img" aria-label="The four blocks" style="max-width:100%;height:auto;font-family:system-ui" onload="alert(1)"><title>The four blocks</title><defs><marker id="m" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse"><path d="M0 0L10 5L0 10z" fill="#8c959f"/></marker></defs><script>alert(2)</script><foreignObject><p>x</p></foreignObject><a href="https://example.com"><rect x="1" y="1" width="5" height="5"/></a><rect x="60" y="50" width="27" height="27" rx="3" fill="#dc2626" fill-opacity="0.4" stroke="url(https://evil/x)"/><line x1="0" y1="0" x2="5" y2="5" marker-start="url(#m)" marker-end="url(#m)"/><text x="16" y="26" font-size="16" fill="#1f2328">s &amp; p</text></svg><figcaption>Blocks of the table</figcaption></figure>"""

    @Test
    fun `an illustration is kept as a drawing, with nothing in it that runs or fetches`() {
        val block = single(post("G", "<h2>One</h2>$drawing", categories = listOf("guides"))).sections[0].blocks.single()
        assertEquals(LearnBlock.SVG, block.type)
        assertEquals("Blocks of the table", block.caption)
        assertEquals("The four blocks", block.text)
        assertEquals(380f / 700f, block.ratio!!, 0.0001f)
        val svg = block.svg!!
        // The names the HTML parser lowercased, back as SVG has them.
        assertTrue(svg, svg.startsWith("<svg xmlns=\"http://www.w3.org/2000/svg\" font-family=\"sans-serif\" viewBox=\"0 0 700 380\""))
        assertTrue(svg, svg.contains("refX=\"9\"") && svg.contains("markerWidth=\"7\""))
        assertTrue(svg, svg.contains("width=\"700\" height=\"380\""))
        for (gone in listOf("onload", "script", "alert", "foreignObject", "example.com", "evil", "max-width", "<a")) {
            assertFalse(gone, svg.contains(gone))
        }
        assertTrue(svg, svg.contains("<text x=\"16\" y=\"26\" font-size=\"16\" fill=\"#1f2328\">s &amp; p</text>"))
        // A marker that turns round at the start of a line: a turned copy at the start, as it is at the end.
        assertTrue(svg, svg.contains("marker-start=\"url(#m-start)\" marker-end=\"url(#m)\""))
        assertTrue(svg, svg.contains("<marker id=\"m-start\""))
        assertTrue(svg, svg.contains("rotate(180 9 5)"))
        assertFalse(svg, svg.contains("auto-start-reverse"))
    }

    @Test
    fun `an illustration in an article is kept too`() {
        val block = single(post("A", drawing)).sections[0].blocks.single()
        assertEquals(LearnBlock.SVG, block.type)
    }

    @Test
    fun `the questions a guide suggests for Ask Atomic are something to tap`() {
        val entry = single(
            post(
                "G",
                "<h2>Ask Atomic</h2><ul><li>“Is germanium a metal or a nonmetal?”</li><li>\"Why is fluorine so reactive?\"</li></ul><h2>Check yourself</h2><ul><li>Not a question</li><li>Two</li></ul>",
                categories = listOf("guides")
            )
        )
        val ask = entry.sections[0].blocks.single()
        assertEquals(LearnBlock.ASK, ask.type)
        assertEquals(listOf("Is germanium a metal or a nonmetal?", "Why is fluorine so reactive?"), ask.options)
        assertEquals(LearnBlock.TEXT, entry.sections[1].blocks.single().type)
    }

    @Test
    fun `every illustration in the homepage's guides is kept`() {
        val saved = File("../../Atomic-Periodic-Table.Web/data/learn-posts.json")
        org.junit.Assume.assumeTrue("The web repository is not next to this one", saved.isFile)
        // The web build saves the posts with their terms beside them rather than embedded.
        val posts = com.google.gson.JsonParser.parseString(saved.readText()).asJsonArray.map { element ->
            val post = element.asJsonObject
            post.add("_embedded", com.google.gson.JsonObject().apply {
                add("wp:term", com.google.gson.JsonArray().apply { add(post.get("terms")) })
            })
            post
        }
        val entries = WordPressPosts.parse(Gson().toJson(posts))
        val inPosts = posts.sumOf { Regex("<svg").findAll(it.getAsJsonObject("content").get("rendered").asString).count() }
        val drawings = entries.flatMap { it.sections }.flatMap { it.blocks }.filter { it.type == LearnBlock.SVG }
        assertEquals(inPosts, drawings.size)
        assertTrue(drawings.all { it.ratio != null && it.svg!!.contains("viewBox") })
        assertTrue(entries.flatMap { it.sections }.flatMap { it.blocks }.count { it.type == LearnBlock.ASK } > 40)
    }
}
