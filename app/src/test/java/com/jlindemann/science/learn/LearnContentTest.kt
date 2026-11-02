package com.jlindemann.science.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnContentTest {

    private fun guide(id: String, title: String, subject: String = "chemistry", topic: String? = null) =
        LearnEntry(id, LearnEntry.GUIDE, subject, topic, title, "Gu", 5, emptyList())

    private fun article(id: String, title: String) =
        LearnEntry(id, LearnEntry.ARTICLE, "", null, title, "Ar", 3, emptyList())

    private val content = LearnContent(
        listOf(
            article("why-gold", "Why gold doesn't tarnish"),
            guide("electrons", "Electron configuration", topic = "Atoms"),
            guide("decay", "Radioactive decay", subject = "physics", topic = "Atoms"),
            guide("bonds", "Chemical bonding", topic = "Bonding"),
            guide("powers", "Scientific notation", subject = "mathematics")
        )
    )

    @Test
    fun `guides and articles are told apart`() {
        assertEquals(listOf("electrons", "decay", "bonds", "powers"), content.guides.map { it.id })
        assertEquals(listOf("why-gold"), content.articles.map { it.id })
    }

    @Test
    fun `the topics are those that have a guide, once each`() {
        assertEquals(listOf("Atoms", "Bonding"), content.topics)
    }

    @Test
    fun `guides are counted by subject`() {
        assertEquals(2, content.guideCount("chemistry"))
        assertEquals(1, content.guideCount("physics"))
        assertEquals(0, content.guideCount("biology"))
    }

    private fun levelled(id: String, level: String?, published: Long? = null, subject: String = "chemistry") =
        LearnEntry(id, LearnEntry.GUIDE, subject, null, id, "Gu", 5, emptyList(), published = published, level = level)

    @Test
    fun `a subject's guides are grouped by level, easiest first and those without one last`() {
        val groups = LearnContent(
            listOf(
                levelled("none", null),
                levelled("hard", LearnEntry.ADVANCED),
                levelled("easy", LearnEntry.BEGINNER),
                levelled("medium", LearnEntry.INTERMEDIATE)
            )
        ).guidesByLevel("chemistry")
        assertEquals(listOf(LearnEntry.BEGINNER, LearnEntry.INTERMEDIATE, LearnEntry.ADVANCED, null), groups.map { it.level })
        assertEquals(listOf("easy", "medium", "hard", "none"), groups.map { it.guides.single().id })
    }

    @Test
    fun `a level with no guides of the subject is left out`() {
        val groups = LearnContent(
            listOf(levelled("mine", LearnEntry.ADVANCED), levelled("theirs", LearnEntry.BEGINNER, subject = "physics"))
        ).guidesByLevel("chemistry")
        assertEquals(listOf(LearnEntry.ADVANCED), groups.map { it.level })
        assertEquals(emptyList<GuideLevel>(), LearnContent(emptyList()).guidesByLevel("chemistry"))
    }

    @Test
    fun `within a level the oldest guide comes first, and one without a date last`() {
        val group = LearnContent(
            listOf(
                levelled("undated", LearnEntry.BEGINNER),
                levelled("newer", LearnEntry.BEGINNER, published = 200L),
                levelled("older", LearnEntry.BEGINNER, published = 100L)
            )
        ).guidesByLevel("chemistry").single()
        assertEquals(listOf("older", "newer", "undated"), group.guides.map { it.id })
    }

    @Test
    fun `articles are not listed under a subject's levels`() {
        assertEquals(listOf("electrons", "bonds"), content.guidesByLevel("chemistry").single().guides.map { it.id })
        assertEquals(emptyList<GuideLevel>(), content.guidesByLevel(""))
    }

    @Test
    fun `a topic's guides are grouped by level across subjects`() {
        val groups = LearnContent(
            listOf(
                levelled("hard", LearnEntry.ADVANCED, subject = "physics").copy(topic = "Atoms"),
                levelled("easy", LearnEntry.BEGINNER).copy(topic = "Atoms"),
                levelled("other", LearnEntry.BEGINNER).copy(topic = "Bonding"),
                levelled("untagged", null).copy(topic = "Atoms")
            )
        ).topicGuidesByLevel("Atoms")
        assertEquals(listOf(LearnEntry.BEGINNER, LearnEntry.ADVANCED, null), groups.map { it.level })
        assertEquals(listOf("easy", "hard", "untagged"), groups.map { it.guides.single().id })
    }

    @Test
    fun `a topic no guide uses has nothing to list`() {
        assertEquals(emptyList<GuideLevel>(), content.topicGuidesByLevel("Gone"))
    }

    @Test
    fun `search matches a guide's level`() {
        val found = LearnContent(listOf(levelled("easy", LearnEntry.BEGINNER), levelled("hard", LearnEntry.ADVANCED)))
            .search("beginner")
        assertEquals(listOf("easy"), found.map { it.id })
    }

    private val percents = mapOf("done" to 100, "half" to 50, "new" to 0, "physics" to 100)

    private val progressContent = LearnContent(
        listOf(
            levelled("done", LearnEntry.BEGINNER),
            levelled("half", LearnEntry.BEGINNER),
            levelled("new", null),
            levelled("physics", LearnEntry.ADVANCED, subject = "physics"),
            article("why-gold", "Why gold doesn't tarnish")
        )
    )

    private fun percentOf(entry: LearnEntry) = percents.getValue(entry.id)

    @Test
    fun `overall progress counts part-read guides, and articles not at all`() {
        assertEquals(GuideProgress(finished = 2, total = 4, percent = 62), progressContent.guideProgress(::percentOf))
    }

    @Test
    fun `progress breaks down by subject and by level`() {
        assertEquals(GuideProgress(1, 3, 50), progressContent.subjectProgress("chemistry", ::percentOf))
        assertEquals(GuideProgress(1, 1, 100), progressContent.subjectProgress("physics", ::percentOf))
        assertEquals(GuideProgress(1, 2, 75), progressContent.levelProgress(LearnEntry.BEGINNER, ::percentOf))
        assertEquals(GuideProgress(0, 1, 0), progressContent.levelProgress(null, ::percentOf))
    }

    @Test
    fun `progress over no guides is zero rather than a division by zero`() {
        assertEquals(GuideProgress(0, 0, 0), LearnContent(emptyList()).guideProgress { 100 })
        assertEquals(GuideProgress(0, 0, 0), progressContent.subjectProgress("biology", ::percentOf))
    }

    @Test
    fun `progress only reaches a hundred when every guide is finished`() {
        val nearly = LearnContent(List(200) { levelled("guide-$it", null) })
        assertEquals(99, nearly.guideProgress { if (it.id == "guide-0") 99 else 100 }.percent)
    }

    @Test
    fun `a subject is finished once all its guides are, and a new one reopens it`() {
        val intro = { id: String -> levelled(id, null, subject = LearnEntry.INTRODUCTION) }
        val two = LearnContent(listOf(intro("first"), intro("second"), levelled("other", null)))
        assertFalse(two.isSubjectFinished(LearnEntry.INTRODUCTION) { it.id == "first" })
        assertTrue(two.isSubjectFinished(LearnEntry.INTRODUCTION) { it.id != "other" })

        val three = LearnContent(two.entries + intro("third"))
        assertFalse(three.isSubjectFinished(LearnEntry.INTRODUCTION) { it.id != "other" && it.id != "third" })
    }

    @Test
    fun `a subject with no guides is not finished`() {
        assertFalse(LearnContent(emptyList()).isSubjectFinished(LearnEntry.INTRODUCTION) { true })
    }

    @Test
    fun `an entry is found by its id`() {
        assertEquals("Chemical bonding", content.entry("bonds")?.title)
        assertEquals(null, content.entry("gone"))
        assertEquals(null, content.entry(null))
    }

    @Test
    fun `search matches title, subject and topic`() {
        assertEquals(listOf("why-gold"), content.search("gold").map { it.id })
        assertEquals(listOf("decay"), content.search("physics").map { it.id })
        assertEquals(listOf("electrons", "decay"), content.search("Atoms").map { it.id })
    }

    @Test
    fun `search needs every word and ignores a blank query`() {
        assertEquals(listOf("electrons"), content.search("  ELECTRON   config ").map { it.id })
        assertTrue(content.search("electron bonding").isEmpty())
        assertTrue(content.search("   ").isEmpty())
    }
}
