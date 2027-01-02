package com.jlindemann.science.fragments

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.annotation.AttrRes
import androidx.core.app.ActivityOptionsCompat
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.ChipGroup
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.jlindemann.science.R
import com.jlindemann.science.activities.GuideActivity
import com.jlindemann.science.activities.tools.LearningGamesActivity
import com.jlindemann.science.animations.LearnMotion
import com.jlindemann.science.learn.GuideLevel
import com.jlindemann.science.learn.GuideProgress
import com.jlindemann.science.learn.Journey
import com.jlindemann.science.learn.LearnContent
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.learn.LearnProgress
import com.jlindemann.science.learn.LearnStore
import com.jlindemann.science.learn.LearnSubject
import com.jlindemann.science.learn.LearnTints
import com.jlindemann.science.learn.WordPressPosts
import com.jlindemann.science.preferences.ProPlusVersion
import com.jlindemann.science.study.StudyStore
import com.jlindemann.science.util.LivesManager
import com.jlindemann.science.util.XpManager
import com.jlindemann.science.utils.AnalyticsSource
import com.jlindemann.science.utils.EntitlementManager
import com.jlindemann.science.utils.BonusTrack
import com.jlindemann.science.utils.FlashcardCatalog
import com.jlindemann.science.utils.GameStats
import com.jlindemann.science.utils.OfflineMode
import com.jlindemann.science.utils.PlayedGames
import com.jlindemann.science.sync.AutoSync
import com.jlindemann.science.views.TileGrid
import com.jlindemann.science.utils.StreakManager
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * The Learn tab: guides, articles and the flashcards, under one set of chips. Laid out as the website's
 * Learn page and the Windows app's: a band with a tile per subject, and guides and articles as covers, as
 * many beside each other as the width has room for ([TileGrid]).
 *
 * Practice is the whole of [FlashcardFragment], hosted as a child and rebuilt each time it is
 * selected, just as the bottom navigation rebuilds a tab. The rest are plain views in one scroll.
 */
class LearnFragment : BaseFragment() {

    private enum class Section(val chipId: Int) {
        ALL(R.id.chipAll),
        GUIDES(R.id.chipGuides),
        ARTICLES(R.id.chipArticles),
        PRACTICE(R.id.chipPractice)
    }

    private enum class PostsState { LOADING, LOADED, FAILED, OFFLINE }

    /** A subject under its name: on Guides its [levels], and on All a row of what to read next of them. */
    private class Shelf(val subject: LearnSubject, val levels: List<GuideLevel>) {
        val guides: List<LearnEntry> get() = levels.flatMap { it.guides }
    }

    /** A page of its own over the section it was opened from. */
    private sealed class GuidesPage {
        class OfSubject(val key: String) : GuidesPage()
        class OfTopic(val name: String) : GuidesPage()
    }

    private lateinit var content: LearnContent
    private lateinit var progress: LearnProgress

    /** The section on screen, which [requested] takes over from once the transition has got that far. */
    private var section = Section.ALL
    private var requested = Section.ALL

    private var guidesPage: GuidesPage? = null
    private var breakdownOpen = false

    /** Whether the band on All has every subject, rather than the one to go on with and a few more. */
    private var subjectsOpen = false

    private val pageBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // This was added after MainActivity's callback, so it comes first and has to step aside.
            if (getMainActivity()?.closeOverlay() != true) leaveGuidesPage()
        }
    }

    /** What is on its way out, until [requested] replaces it. */
    private var leaving: List<View> = emptyList()

    /** A section is replacing another, which brings in all it needs without [applyVisibleSection]'s help. */
    private var switching = false

    private var postsState = PostsState.LOADING
    private var entrancePending = true

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View? {
        return inflater.inflate(R.layout.fragment_learn, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        content = LearnStore.content(requireContext())
        progress = LearnProgress(requireContext())
        entrancePending = true
        leaving = emptyList()

        setupSearch(view)
        setupAllSection(view)
        setupSubjects(view)
        for (id in STATUS_VIEWS) view.findViewById<View>(id).setOnClickListener { refreshPosts(force = true) }

        savedInstanceState?.getString(KEY_SECTION)?.let { section = Section.valueOf(it) }
        breakdownOpen = savedInstanceState?.getBoolean(KEY_BREAKDOWN) == true
        subjectsOpen = savedInstanceState?.getBoolean(KEY_SUBJECTS) == true
        guidesPage = savedInstanceState?.getString(KEY_SUBJECT)?.let { GuidesPage.OfSubject(it) }
            ?: savedInstanceState?.getString(KEY_TOPIC)?.let { GuidesPage.OfTopic(it) }
        requested = section
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, pageBack)
        view.findViewById<ChipGroup>(R.id.chipGroup).apply {
            check(section.chipId)
            setOnCheckedStateChangeListener { _, checkedIds ->
                Section.values().firstOrNull { it.chipId == checkedIds.firstOrNull() }
                    ?.takeIf { it != requested }
                    ?.let { select(it) }
            }
        }
        select(section)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_SECTION, requested.name)
        outState.putBoolean(KEY_BREAKDOWN, breakdownOpen)
        outState.putBoolean(KEY_SUBJECTS, subjectsOpen)
        if (requested != section) return
        when (val page = guidesPage) {
            is GuidesPage.OfSubject -> outState.putString(KEY_SUBJECT, page.key)
            is GuidesPage.OfTopic -> outState.putString(KEY_TOPIC, page.name)
            null -> Unit
        }
    }

    /** What was played or read on another platform, once a sync has brought it. */
    private val showSynced: () -> Unit = { view?.let { bindProgress(it) } }

    override fun onPause() {
        super.onPause()
        AutoSync.removeListener(showSynced)
    }

    private fun bindProgress(root: View) {
        bindStreak(root)
        bindToday(root)
        bindFlashcardSummary(root)
        bindContinueCard(root)
        // Again on every return, for the read marks.
        bindLists(root)
    }

    override fun onResume() {
        super.onResume()
        AutoSync.addListener(showSynced)
        view?.let {
            bindProgress(it)
            // Here rather than on creation, since only now is there anything to bring in.
            if (entrancePending) {
                entrancePending = false
                playEntrance(it)
            }
        }
        refreshPosts()
    }

    private fun playEntrance(root: View) {
        val shift = dp(ENTER_SHIFT_DP)
        if (section != Section.PRACTICE) LearnMotion.enter(root.findViewById(R.id.learn_search_box), dy = shift)
        animateSection(root, dy = shift, first = 1)
    }

    /** Bring in what the current section shows piece by piece, without the search box, which stays. */
    private fun animateSection(root: View, dy: Float = 0f, first: Int = 0) {
        if (section == Section.PRACTICE) {
            LearnMotion.enter(root.findViewById(R.id.practice_container), dy = dy)
            return
        }
        LearnMotion.cascade(cascadeTargets(root.findViewById(visibleSectionId(root))), dy = dy, first = first)
        sweepProgress(root)
    }

    private fun sweepProgress(root: View) {
        when (visibleSectionId(root)) {
            R.id.section_all -> {
                LearnMotion.sweep(root.findViewById(R.id.today_continue_progress))
                LearnMotion.sweep(root.findViewById(R.id.guide_progress_bar))
                LearnMotion.sweep(root.findViewById(R.id.summary_progress))
                if (breakdownOpen) sweepBreakdown(root)
            }
            R.id.section_guides -> LearnMotion.sweep(root.findViewById(R.id.progress_continue))
        }
    }

    private fun visibleSectionId(root: View): Int = when {
        root.findViewById<EditText>(R.id.searchBar).text.isNotBlank() -> R.id.section_results
        guidesPage != null -> R.id.section_levels
        section == Section.GUIDES -> R.id.section_guides
        section == Section.ARTICLES -> R.id.section_articles
        else -> R.id.section_all
    }

    /** What moves on its own: the children of [group], and those of the groups listed as holding rows. */
    private fun cascadeTargets(group: ViewGroup): List<View> =
        group.children.filter { it.visibility == View.VISIBLE }.flatMap { child ->
            if (child.id in CASCADE_GROUPS) cascadeTargets(child as ViewGroup).asSequence() else sequenceOf(child)
        }.toList()

    private fun dp(value: Int): Float = value * resources.displayMetrics.density

    /** Show the saved posts straight away, and then whatever the homepage has now. */
    private fun refreshPosts(force: Boolean = false) {
        val context = requireContext().applicationContext
        postsState = PostsState.LOADING
        view?.let(::bindStatus)
        viewLifecycleOwner.lifecycleScope.launch {
            val fresh = LearnStore.refresh(context, force)
            postsState = when {
                fresh -> PostsState.LOADED
                OfflineMode.isOn -> PostsState.OFFLINE
                else -> PostsState.FAILED
            }
            val hadNothing = content.entries.isEmpty()
            content = LearnStore.content(context)
            view?.let {
                bindToday(it)
                bindContinueCard(it)
                bindLists(it)
                if (hadNothing && content.entries.isNotEmpty()) animateSection(it, dy = dp(ENTER_SHIFT_DP))
            }
        }
    }

    private fun bindLists(root: View) {
        bindTopics(root)
        bindShelves(root)
        fillCovers(root.findViewById(R.id.articles_list), content.articles)
        bindNews(root)
        bindLevelsPage(root)
        bindGuideProgress(root)
        bindStatus(root)
        applyVisibleSection(root)
    }

    /** The bands and the covers of All and Guides. Those of Guides, a row for each subject, only while it is the section. */
    private fun bindShelves(root: View) {
        bindAllBand(root.findViewById(R.id.band_all))
        val shelves = SUBJECTS.map { Shelf(it, content.guidesByLevel(it.key)) }
        // One subject at a time: the next one takes its place once it is read. The others are a tile away in the band.
        val current = currentSubject()
        fillShelves(root.findViewById(R.id.learn_shelves), shelves.filter { it.subject.key == current }, byLevel = false)
        if (section != Section.GUIDES) return
        bindBand(root.findViewById(R.id.band_guides), EVERY_TILE, current = EVERYTHING)
        fillShelves(root.findViewById(R.id.guide_shelves), shelves, byLevel = true)
    }

    private fun currentSubject(): String? = content.currentSubject(SUBJECTS.map { it.key }, progress.snapshot())

    /** What to read next of [subject], [count] at most, starting with what is not read yet. */
    private fun shelf(subject: String, count: Int): List<LearnEntry> = content.shelf(subject, count) { progress.isFinished(it.id) }

    /**
     * The band on All, under its headline: the subject to go on with, two wide, and four more. The rest, and
     * [EVERYTHING], once they are asked for.
     */
    private fun bindAllBand(band: View) {
        val next = currentSubject()
        val order = content.bandOrder(SUBJECTS.map { it.key }, next)
        // Nothing is left to go on with once every guide is read.
        val label = next?.let {
            val opened = progress.snapshot()
            val started = content.guides.any { guide -> guide.subject == it && guide.id in opened }
            if (started) R.string.continue_learning else R.string.learn_band_next
        }
        bindBand(band, if (subjectsOpen) order + EVERYTHING else order.take(BAND_SIZE), current = null, label = label)
        band.findViewById<TextView>(R.id.band_title).apply {
            visibility = View.VISIBLE
            setText(HEADLINES.getValue(content.guideProgress(progress::percent).journey))
        }
        band.findViewById<TextView>(R.id.band_toggle).apply {
            visibility = View.VISIBLE
            setText(if (subjectsOpen) R.string.learn_show_fewer_subjects else R.string.learn_show_all_subjects)
        }
    }

    private fun toggleSubjects(root: View) {
        TransitionManager.beginDelayedTransition(root.findViewById(R.id.section_all), LearnMotion.layoutChange())
        subjectsOpen = !subjectsOpen
        bindAllBand(root.findViewById(R.id.band_all))
    }

    /**
     * Tiles stay in place from one call to the next, just as [fill] keeps its entries.
     *
     * @param keys the tiles, each a subject or [EVERYTHING]
     * @param current the one shown, or null where none of them is
     * @param label what the first tile has over its name
     */
    private fun bindBand(band: View, keys: List<String>, current: String?, label: Int? = null) {
        band.visibility = visibleIf(content.guides.isNotEmpty())
        band.backgroundTintList = ColorStateList.valueOf(LearnTints.band(band))
        band.findViewById<View>(R.id.band_title).visibility = View.GONE
        val tiles = band.findViewById<TileGrid>(R.id.band_tiles)
        tiles.columns = if (EVERYTHING in keys) TileGrid.Columns.EVERY_TILE else TileGrid.Columns.TILES
        val existing = tiles.children.associateBy { it.tag as String }
        val changed = existing.keys.toList() != keys
        if (changed) tiles.removeAllViews()
        val inflater = LayoutInflater.from(tiles.context)
        keys.forEachIndexed { index, key ->
            val tile = existing[key] ?: inflater.inflate(R.layout.item_learn_band_tile, tiles, false).also {
                it.tag = key
                it.setOnClickListener { openTile(key) }
                LearnMotion.pressable(it)
            }
            bindTile(tile as MaterialCardView, key, key == current)
            val first = label.takeIf { index == 0 }
            tile.findViewById<TextView>(R.id.tile_label).apply {
                visibility = visibleIf(first != null)
                first?.let(::setText)
            }
            tile.findViewById<TextView>(R.id.tile_name)
                .setTextSize(TypedValue.COMPLEX_UNIT_SP, if (first != null) NEXT_TILE_SP else TILE_SP)
            if (changed) tiles.addView(tile)
        }
    }

    private fun bindTile(tile: MaterialCardView, key: String, current: Boolean) {
        val subject = SUBJECTS.firstOrNull { it.key == key }
        val part = if (subject == null) content.guideProgress(progress::percent) else content.subjectProgress(key, progress::percent)
        // The one shown swaps its colours round, as the website marks it.
        val fill = MaterialColors.getColor(tile, if (current) R.attr.colorOnPrimaryContainer else R.attr.colorSurface)
        val text = MaterialColors.getColor(tile, if (current) R.attr.colorPrimaryContainer else R.attr.colorOnSurface)
        tile.setCardBackgroundColor(fill)
        tile.isEnabled = part.total > 0
        tile.alpha = if (part.total > 0) 1f else DISABLED_ALPHA
        tile.isSelected = current
        tile.findViewById<TextView>(R.id.tile_name).apply {
            setText(subject?.nameRes ?: R.string.learn_everything)
            setTextColor(text)
        }
        tile.findViewById<TextView>(R.id.tile_count).apply {
            this.text = resources.getQuantityString(R.plurals.learn_guide_count, part.total, part.total)
            setTextColor(text)
        }
        tile.findViewById<LinearProgressIndicator>(R.id.tile_progress).apply {
            visibility = visibleIf(part.percent > 0)
            setIndicatorColor(if (current) text else MaterialColors.getColor(tile, R.attr.colorPrimary))
            trackColor = MaterialColors.compositeARGBWithAlpha(text, TRACK_ALPHA)
            setProgressCompat(part.percent, false)
        }
    }

    /** Everything leads to Guides, and a subject to its page. */
    private fun openTile(key: String) {
        val shown = (guidesPage as? GuidesPage.OfSubject)?.key
        when {
            key != EVERYTHING -> if (key != shown) showGuidesPage(GuidesPage.OfSubject(key))
            section != Section.GUIDES -> select(Section.GUIDES)
            guidesPage != null -> showGuidesPage(null, side = -1)
        }
    }

    /**
     * Shelves stay in place from one call to the next, just as [fill] keeps its entries.
     *
     * @param byLevel only guides of the level to go on with, under its name, rather than what is next of them all
     */
    private fun fillShelves(container: LinearLayout, shelves: List<Shelf>, byLevel: Boolean) {
        val shown = shelves.filter { it.levels.isNotEmpty() }
        val existing = container.children.associateBy { it.tag as String }
        val changed = existing.keys.toList() != shown.map { it.subject.key }
        if (changed) container.removeAllViews()
        val inflater = LayoutInflater.from(container.context)
        for (shelf in shown) {
            val name = getString(shelf.subject.nameRes)
            val view = existing[shelf.subject.key] ?: inflater.inflate(R.layout.item_learn_shelf, container, false).also {
                it.tag = shelf.subject.key
                it.findViewById<TextView>(R.id.shelf_title).text = name
                it.findViewById<MaterialButton>(R.id.shelf_see_all).apply {
                    contentDescription = seeAllLabel(name)
                    setOnClickListener { showGuidesPage(GuidesPage.OfSubject(shelf.subject.key)) }
                }
            }
            view.findViewById<TextView>(R.id.shelf_read).text = readCount(shelf.guides)
            val level = if (byLevel) content.currentLevel(shelf.subject.key) { progress.isFinished(it.id) } else null
            // "More guides" means nothing when they are the only ones.
            view.findViewById<View>(R.id.shelf_level).visibility =
                visibleIf(level != null && (level.level != null || shelf.levels.size > 1))
            if (level != null) {
                view.findViewById<TextView>(R.id.shelf_level_title).setText(LEVEL_NAMES.getValue(level.level))
                view.findViewById<TextView>(R.id.shelf_level_read).apply {
                    // A single level has read as many as its subject, which says so already.
                    visibility = visibleIf(shelf.levels.size > 1)
                    text = readCount(level.guides)
                }
            }
            fillCovers(
                view.findViewById(R.id.shelf_covers),
                level?.guides?.take(SHELF_SIZE) ?: shelf(shelf.subject.key, SHELF_SIZE)
            )
            if (changed) container.addView(view)
        }
    }

    private fun seeAllLabel(name: String): String = "${getString(R.string.learn_see_all)}, $name"

    private fun readCount(guides: List<LearnEntry>): String =
        getString(R.string.learn_level_read, guides.count { progress.isFinished(it.id) }, guides.size)

    /** The newest articles as the homepage lists its news: the day, the title and how long it takes. */
    private fun bindNews(root: View) {
        root.findViewById<View>(R.id.new_articles_group).apply {
            visibility = visibleIf(content.articles.isNotEmpty())
            backgroundTintList = ColorStateList.valueOf(LearnTints.news(this))
        }
        fill(root.findViewById(R.id.learn_new_articles), content.articles.take(NEW_ARTICLES), R.layout.item_learn_news_row) { row, article, _ ->
            row.findViewById<TextView>(R.id.news_day).text = dayOf(article) ?: kindLabel(article)
            row.findViewById<TextView>(R.id.news_minutes).text = getString(R.string.learn_min_read, article.minutes)
            row.findViewById<TextView>(R.id.entry_title).text = article.title
            row.setOnClickListener { open(article, it) }
        }
    }

    /** One line of the breakdown. @param onClick where it leads, if anywhere */
    private class ProgressRow(val key: String, val name: String, val progress: GuideProgress, val onClick: (() -> Unit)? = null)

    private fun bindGuideProgress(root: View) {
        val overall = content.guideProgress(progress::percent)
        root.findViewById<View>(R.id.card_guide_progress).visibility = visibleIf(overall.total > 0)
        if (overall.total == 0) return

        val context = requireContext()
        LearnMotion.countTo(root.findViewById(R.id.guide_progress_percent), overall.percent) {
            context.getString(R.string.learn_progress_percent, it)
        }
        root.findViewById<CircularProgressIndicator>(R.id.guide_progress_bar).setProgressCompat(overall.percent, true)
        root.findViewById<TextView>(R.id.guide_progress_count).text = resources.getQuantityString(
            R.plurals.learn_guides_finished, overall.total, overall.finished, overall.total
        )
        val left = overall.total - overall.finished
        root.findViewById<TextView>(R.id.guide_progress_message).text = when {
            left == 0 -> getString(R.string.learn_progress_done)
            overall.percent == 0 -> getString(R.string.learn_progress_start)
            else -> resources.getQuantityString(R.plurals.learn_guides_left, left, left)
        }
        root.findViewById<View>(R.id.guide_progress_breakdown).visibility = visibleIf(breakdownOpen)
        // Beside each other, the flashcards keep their own height while the breakdown is open.
        root.findViewById<TileGrid>(R.id.learn_dash).stretch = !breakdownOpen
        root.findViewById<TextView>(R.id.guide_progress_toggle)
            .setText(if (breakdownOpen) R.string.learn_hide_breakdown else R.string.learn_show_breakdown)
        bindBreakdown(root)
    }

    private fun bindBreakdown(root: View) {
        val subjects = SUBJECTS.mapNotNull { subject ->
            content.subjectProgress(subject.key, progress::percent).takeIf { it.total > 0 }?.let {
                ProgressRow(subject.key, getString(subject.nameRes), it) {
                    showGuidesPage(GuidesPage.OfSubject(subject.key))
                }
            }
        }
        fillProgressRows(root.findViewById(R.id.guide_progress_subjects), subjects)

        val levels = (LearnEntry.LEVELS + null).mapNotNull { level ->
            content.levelProgress(level, progress::percent).takeIf { it.total > 0 }?.let {
                ProgressRow(level.orEmpty(), getString(LEVEL_NAMES.getValue(level)), it)
            }
        }
        // Without any level tags in use, this would only repeat the total.
        val showLevels = levels.any { it.key.isNotEmpty() }
        root.findViewById<View>(R.id.guide_progress_levels_title).visibility = visibleIf(showLevels)
        fillProgressRows(root.findViewById(R.id.guide_progress_levels), if (showLevels) levels else emptyList())
    }

    /** Rows stay in place from one call to the next, just as [fill] keeps its entries. */
    private fun fillProgressRows(container: LinearLayout, rows: List<ProgressRow>) {
        val existing = container.children.associateBy { it.tag as String }
        val changed = existing.keys.toList() != rows.map { it.key }
        if (changed) container.removeAllViews()
        val inflater = LayoutInflater.from(container.context)
        for (row in rows) {
            val view = existing[row.key] ?: inflater.inflate(R.layout.item_learn_progress_row, container, false).also {
                it.tag = row.key
                if (row.onClick != null) {
                    it.setBackgroundResource(selectableBackground(it))
                    LearnMotion.pressable(it)
                }
            }
            view.findViewById<TextView>(R.id.progress_row_name).text = row.name
            view.findViewById<TextView>(R.id.progress_row_count).text =
                getString(R.string.learn_progress_row_count, row.progress.finished, row.progress.total)
            view.findViewById<LinearProgressIndicator>(R.id.progress_row_bar).setProgressCompat(row.progress.percent, true)
            row.onClick?.let { onClick -> view.setOnClickListener { onClick() } }
            if (changed) container.addView(view)
        }
    }

    private fun selectableBackground(view: View): Int =
        TypedValue().also { view.context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true) }.resourceId

    private fun toggleBreakdown(root: View) {
        TransitionManager.beginDelayedTransition(root.findViewById(R.id.section_all), LearnMotion.layoutChange())
        breakdownOpen = !breakdownOpen
        bindGuideProgress(root)
        if (breakdownOpen) sweepBreakdown(root)
    }

    private fun sweepBreakdown(root: View) {
        for (id in listOf(R.id.guide_progress_subjects, R.id.guide_progress_levels)) {
            root.findViewById<LinearLayout>(id).children.forEach { LearnMotion.sweep(it.findViewById(R.id.progress_row_bar)) }
        }
    }

    /** What the page lists by level. */
    private fun groupsOf(page: GuidesPage): List<GuideLevel> = when (page) {
        is GuidesPage.OfSubject -> content.guidesByLevel(page.key)
        is GuidesPage.OfTopic -> content.topicGuidesByLevel(page.name)
    }

    private fun bindLevelsPage(root: View) {
        val page = guidesPage ?: return
        bindBand(root.findViewById(R.id.band_levels), EVERY_TILE, current = (page as? GuidesPage.OfSubject)?.key)
        val groups = groupsOf(page)
        val total = groups.sumOf { it.guides.size }
        root.findViewById<TextView>(R.id.levels_title).text = when (page) {
            is GuidesPage.OfSubject -> SUBJECTS.firstOrNull { it.key == page.key }?.let { getString(it.nameRes) }
            is GuidesPage.OfTopic -> page.name
        }
        root.findViewById<TextView>(R.id.levels_count).text =
            resources.getQuantityString(R.plurals.learn_guide_count, total, total)

        fillLevels(root.findViewById(R.id.levels_list), groups)
    }

    /**
     * Guides by level, each level under its name. Levels stay in place from one call to the next, just as [fill]
     * keeps its entries.
     */
    private fun fillLevels(levels: LinearLayout, groups: List<GuideLevel>) {
        val existing = levels.children.associateBy { it.tag as String }
        val changed = existing.keys.toList() != groups.map { it.level.orEmpty() }
        if (changed) levels.removeAllViews()
        val inflater = LayoutInflater.from(levels.context)
        for (group in groups) {
            val view = existing[group.level.orEmpty()]
                ?: inflater.inflate(R.layout.item_learn_level, levels, false).also { it.tag = group.level.orEmpty() }
            // "More guides" means nothing when they are the only ones.
            view.findViewById<View>(R.id.level_header).visibility = visibleIf(group.level != null || groups.size > 1)
            view.findViewById<TextView>(R.id.level_title).setText(LEVEL_NAMES.getValue(group.level))
            view.findViewById<TextView>(R.id.level_read).text = readCount(group.guides)
            fillCovers(view.findViewById(R.id.level_entries), group.guides)
            if (changed) levels.addView(view)
        }
    }

    private fun bindTopics(root: View) {
        val topics = root.findViewById<ChipGroup>(R.id.learn_topics)
        root.findViewById<View>(R.id.topics_group).visibility = visibleIf(content.topics.isNotEmpty())
        val shown = content.topics.take(MAX_TOPICS)
        if (topics.tag == shown) return
        topics.tag = shown
        TransitionManager.beginDelayedTransition(topics, LearnMotion.layoutChange())
        topics.removeAllViews()
        val inflater = LayoutInflater.from(topics.context)
        shown.forEachIndexed { index, topic ->
            val row = inflater.inflate(R.layout.item_learn_topic, topics, false)
            row.findViewById<TextView>(R.id.topic_title).text = topic
            row.findViewById<TextView>(R.id.topic_tile).apply {
                text = WordPressPosts.tile(topic)
                val (container, onContainer) = TILE_COLORS[index % TILE_COLORS.size]
                tint(this, container, onContainer)
            }
            row.setOnClickListener { showGuidesPage(GuidesPage.OfTopic(topic)) }
            LearnMotion.pressable(row)
            topics.addView(row)
        }
    }

    /** Only where there is nothing else to show: what is saved beats a message about the network. */
    private fun bindStatus(root: View) {
        val message = when (postsState) {
            PostsState.LOADING -> R.string.learn_content_loading
            PostsState.FAILED -> R.string.learn_content_failed
            PostsState.OFFLINE -> R.string.offline_mode_on
            PostsState.LOADED -> R.string.learn_content_empty
        }
        bindStatus(root.findViewById(R.id.all_status), content.entries.isEmpty(), message)
        bindStatus(root.findViewById(R.id.guides_status), content.guides.isEmpty(), message)
        bindStatus(root.findViewById(R.id.articles_status), content.articles.isEmpty(), message)
        bindStatus(root.findViewById(R.id.levels_status), guidesPage?.let { groupsOf(it).isEmpty() } == true, message)
    }

    private fun bindStatus(status: TextView, empty: Boolean, message: Int) {
        status.visibility = visibleIf(empty)
        status.setText(message)
    }

    /** Show the results of a finished game, which belong to the Practice section. */
    fun handleGameResults(intent: Intent) {
        if (view == null) return
        // At once: the results are handed to the fragment Practice holds, on the next line.
        select(Section.PRACTICE, AnalyticsSource.FLASHCARD_RESULTS, animated = false)
        (childFragmentManager.findFragmentByTag(TAG_PRACTICE) as? FlashcardFragment)?.handleGameResults(intent)
    }

    /**
     * Go to a section. The chip follows at once. The one on screen then slides away from the side the
     * new chip lies on, and the new one comes in from there, so that the sections feel laid out in the
     * order of their chips. A further tap in that time replaces the section on its way in.
     */
    private fun select(target: Section, practiceSource: String = AnalyticsSource.LEARN_TAB, animated: Boolean = true) {
        val root = view ?: return
        requested = target
        root.findViewById<ChipGroup>(R.id.chipGroup).check(target.chipId)
        leaving.forEach(LearnMotion::settle)
        leaving = emptyList()

        if (!animated || target == section) {
            showSection(root, target, practiceSource)
            return
        }

        // The search box goes along when the section it is in does, but stays through the others.
        val wholePage = target == Section.PRACTICE || section == Section.PRACTICE
        val side = if (target.ordinal > section.ordinal) 1 else -1
        // From a subject's page to Everything, still among the guides.
        val fade = guidesPage != null && target == Section.GUIDES
        swap(root, if (fade) 0 else side, wholePage) { showSection(root, target, practiceSource) }
    }

    /**
     * Slide what is showing out away from [side], make the [change], and slide in what it left showing.
     *
     * With a [side] of 0 it only fades, and the band of subjects stays where it is while it can be seen: what was
     * tapped in it then changes what is below.
     */
    private fun swap(root: View, side: Int, wholePage: Boolean, change: () -> Unit) {
        val shift = side * dp(TAB_SHIFT_DP)
        val keepBand = side == 0 && root.findViewById<View>(R.id.learn_scroll).scrollY == 0
        val outgoing = movingViews(root, wholePage, keepBand)
        leaving = outgoing
        val afterwards = {
            // This view may have been replaced while the last moments of it played out.
            if (view === root) {
                leaving = emptyList()
                change()
                outgoing.forEach(LearnMotion::settle)
                for (incoming in movingViews(root, wholePage, keepBand)) {
                    LearnMotion.enter(incoming, dx = shift, duration = LearnMotion.QUICK_ENTER_MS)
                }
                sweepProgress(root)
            }
        }
        // They end together, so the last one stands for them all.
        outgoing.forEach { LearnMotion.leave(it, -shift, if (it === outgoing.last()) afterwards else ({})) }
    }

    private fun movingViews(root: View, wholePage: Boolean, keepBand: Boolean): List<View> {
        val view = sectionView(root, wholePage)
        if (!keepBand || view !is ViewGroup) return listOf(view)
        return view.children.filter { it.visibility == View.VISIBLE && it.id !in BANDS }.toList().ifEmpty { listOf(view) }
    }

    private fun leaveGuidesPage() = showGuidesPage(null, side = -1)

    /**
     * Change to [page], or to the section underneath when it is null. Among the guides, from one subject to another
     * or to all of them, it fades; from All or back to it, it slides.
     *
     * @param side 1 when moving further in, -1 when coming back
     */
    private fun showGuidesPage(page: GuidesPage?, side: Int = 1) {
        val root = view ?: return
        leaving.forEach(LearnMotion::settle)
        val fade = section == Section.GUIDES || (guidesPage != null && page != null)
        swap(root, if (fade) 0 else side, wholePage = false) {
            switching = true
            dismissSearch(root)
            switching = false
            guidesPage = page
            bindLevelsPage(root)
            bindStatus(root)
            applyVisibleSection(root)
            root.findViewById<View>(R.id.learn_scroll).scrollTo(0, 0)
        }
    }

    private fun sectionView(root: View, wholePage: Boolean): View = root.findViewById(
        when {
            !wholePage -> visibleSectionId(root)
            section == Section.PRACTICE -> R.id.practice_container
            else -> R.id.learn_scroll
        }
    )

    private fun showSection(root: View, target: Section, practiceSource: String) {
        val changed = target != section
        section = target
        if (changed) guidesPage = null

        val practice = target == Section.PRACTICE
        root.findViewById<View>(R.id.learn_scroll).visibility = if (practice) View.GONE else View.VISIBLE
        root.findViewById<View>(R.id.practice_container).visibility = if (practice) View.VISIBLE else View.GONE
        showPractice(practice, practiceSource)

        // Results come from all the posts, so with a search left in place the chips would change nothing.
        switching = changed
        if (changed) dismissSearch(root)
        switching = false

        // A finished game is counted after this tab resumes, while its results are on Practice.
        if (target == Section.ALL) bindFlashcardSummary(root)

        if (target == Section.GUIDES) bindShelves(root)

        applyVisibleSection(root)
        root.findViewById<View>(R.id.learn_scroll).scrollTo(0, 0)
    }

    private fun dismissSearch(root: View) {
        val search = root.findViewById<EditText>(R.id.searchBar)
        search.text.clear()
        search.clearFocus()
        (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
            .hideSoftInputFromWindow(search.windowToken, 0)
    }

    private fun showPractice(show: Boolean, source: String) {
        val existing = childFragmentManager.findFragmentByTag(TAG_PRACTICE)
        if (show && existing == null) {
            val fragment = FlashcardFragment().apply {
                arguments = Bundle().apply { putString(ARG_ENTRY_SOURCE, source) }
            }
            // Allowing state loss, since a transition can end after the app has gone to the background
            // and this fragment is rebuilt whenever Practice is selected anyway.
            childFragmentManager.beginTransaction()
                .replace(R.id.practice_container, fragment, TAG_PRACTICE)
                .commitNowAllowingStateLoss()
        } else if (!show && existing != null) {
            childFragmentManager.beginTransaction().remove(existing).commitNowAllowingStateLoss()
        }
    }

    private fun applyVisibleSection(root: View) {
        val query = root.findViewById<EditText>(R.id.searchBar).text.toString()
        val hasQuery = query.isNotBlank()
        val resultsSection = root.findViewById<View>(R.id.section_results)
        val wasSearching = resultsSection.visibility == View.VISIBLE
        val page = guidesPage
        root.findViewById<View>(R.id.section_all).visibility = visibleIf(section == Section.ALL && page == null && !hasQuery)
        root.findViewById<View>(R.id.section_guides).visibility = visibleIf(section == Section.GUIDES && page == null && !hasQuery)
        root.findViewById<View>(R.id.section_levels).visibility = visibleIf(page != null && !hasQuery)
        pageBack.isEnabled = page != null
        root.findViewById<View>(R.id.section_articles).visibility = visibleIf(section == Section.ARTICLES && !hasQuery)
        resultsSection.visibility = visibleIf(hasQuery)
        LearnMotion.pop(root.findViewById(R.id.search_clear), query.isNotEmpty())

        if (hasQuery) {
            val results = content.search(query)
            fill(root.findViewById(R.id.results_list), results, R.layout.item_learn_entry, ::bindEntry)
            root.findViewById<View>(R.id.results_empty).visibility = visibleIf(results.isEmpty())
        }
        if (hasQuery != wasSearching && !switching) animateSection(root, dy = dp(ENTER_SHIFT_DP))
    }

    private fun setupSearch(root: View) {
        val search = root.findViewById<EditText>(R.id.searchBar)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable) = applyVisibleSection(root)
        })
        root.findViewById<View>(R.id.search_clear).setOnClickListener { dismissSearch(root) }
    }

    private fun setupAllSection(root: View) {
        val openPractice = View.OnClickListener { select(Section.PRACTICE) }
        root.findViewById<View>(R.id.card_flashcards).setOnClickListener(openPractice)
        root.findViewById<View>(R.id.summary_play_btn).setOnClickListener(openPractice)
        root.findViewById<View>(R.id.tile_shuffle).setOnClickListener {
            LearnMotion.spin(root.findViewById(R.id.tile_shuffle_icon))
            startRandomGame()
        }
        root.findViewById<View>(R.id.topics_see_all).apply {
            contentDescription = seeAllLabel(getString(R.string.learn_topics))
            setOnClickListener { select(Section.GUIDES) }
        }
        root.findViewById<View>(R.id.articles_see_all).apply {
            contentDescription = seeAllLabel(getString(R.string.learn_new_articles))
            setOnClickListener { select(Section.ARTICLES) }
        }
        root.findViewById<View>(R.id.today_review_btn).setOnClickListener { getMainActivity()?.startStudyReview() }
        root.findViewById<View>(R.id.guide_progress_toggle).setOnClickListener { toggleBreakdown(root) }
        root.findViewById<View>(R.id.band_all).findViewById<View>(R.id.band_toggle).setOnClickListener { toggleSubjects(root) }
        for (id in PRESSABLE_VIEWS) LearnMotion.pressable(root.findViewById(id))
    }

    private fun startRandomGame() {
        val context = requireContext()
        val level = XpManager.getLevel(XpManager.getXp(context))
        startGame(FlashcardCatalog.unlockedCategories(level, hasProPlus(context)).random().key)
    }

    private fun hasProPlus(context: Context) = ProPlusVersion(context).getValue() == 100

    /** What the large tile offers changes as games get played, so this runs on every return. */
    private fun bindNextGame(root: View, level: Int) {
        val context = requireContext()
        val played = PlayedGames.snapshot(context)
        val next = FlashcardCatalog.nextGame(level, hasProPlus(context), played)
        root.findViewById<TextView>(R.id.tile_next_label).setText(
            if (next.key in played) R.string.learn_tile_play_again else R.string.learn_tile_next_game
        )
        root.findViewById<TextView>(R.id.tile_next_name).setText(next.labelRes)
        root.findViewById<View>(R.id.tile_next).setOnClickListener { startGame(next.key) }
    }

    /** Out of lives, there is no game to start: Practice says when the next life comes. */
    private fun startGame(category: String) {
        val context = requireContext()
        LivesManager.refillLivesIfNeeded(context)
        if (LivesManager.getLives(context) <= 0) {
            select(Section.PRACTICE)
            return
        }
        startActivity(
            Intent(context, LearningGamesActivity::class.java)
                .putExtra("difficulty", GameStats.difficulty(context))
                .putExtra("category", category)
        )
    }

    private fun setupSubjects(root: View) {
        root.findViewById<View>(R.id.levels_back).setOnClickListener { leaveGuidesPage() }
        // The chip of the section underneath is already checked, so tapping it changes nothing by itself.
        for (underneath in listOf(Section.ALL, Section.GUIDES)) {
            root.findViewById<View>(underneath.chipId).setOnClickListener {
                if (guidesPage != null && section == underneath && requested == underneath) showGuidesPage(null, side = -1)
            }
        }
    }

    /**
     * Entries stay in place from one call to the next, and this runs on every return to the tab, so that
     * a refresh neither restarts an animation nor rebuilds what has not changed. Only a change to which
     * posts are listed moves anything.
     *
     * @param layout one entry, which [bind] fills in, told whether it is new here
     */
    private fun fill(container: ViewGroup, entries: List<LearnEntry>, layout: Int, bind: (View, LearnEntry, Boolean) -> Unit) {
        val existing = container.children.associateBy { it.tag as String }
        val changed = existing.keys.toList() != entries.map { it.id }
        if (changed) {
            TransitionManager.beginDelayedTransition(container, LearnMotion.layoutChange())
            container.removeAllViews()
        }
        val inflater = LayoutInflater.from(container.context)
        for (entry in entries) {
            val kept = existing[entry.id]
            val view = kept ?: inflater.inflate(layout, container, false).also {
                it.tag = entry.id
                LearnMotion.pressable(it)
            }
            bind(view, entry, kept == null)
            if (changed) container.addView(view)
        }
    }

    private fun fillCovers(grid: TileGrid, entries: List<LearnEntry>) = fill(grid, entries, R.layout.item_learn_cover, ::bindCover)

    /** The header image large and whole; without one, or when it does not load, the title is the cover. */
    private fun bindCover(cover: View, entry: LearnEntry, isNew: Boolean) {
        cover.findViewById<TextView>(R.id.entry_title).text = entry.title
        cover.findViewById<TextView>(R.id.entry_meta).text = metaOf(entry)

        val (tone, onTone) = subjectColors(entry.subject)
        cover.findViewById<View>(R.id.cover_frame).backgroundTintList = ColorStateList.valueOf(
            if (entry.isGuide) MaterialColors.getColor(cover, tone) else LearnTints.news(cover)
        )
        val title = cover.findViewById<TextView>(R.id.cover_title).apply {
            text = entry.title
            setTextColor(MaterialColors.getColor(cover, if (entry.isGuide) onTone else R.attr.colorOnSurface))
            visibility = visibleIf(entry.imageUrl == null)
        }
        cover.findViewById<ImageView>(R.id.cover_image).apply {
            visibility = visibleIf(entry.imageUrl != null)
            entry.imageUrl?.let { url ->
                Glide.with(this@LearnFragment)
                    .load(WordPressPosts.thumbnail(url, COVER_WIDTH))
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .listener(object : RequestListener<Drawable> {
                        override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>, isFirstResource: Boolean): Boolean {
                            title.visibility = View.VISIBLE
                            return false
                        }

                        override fun onResourceReady(
                            resource: Drawable, model: Any, target: Target<Drawable>?, dataSource: DataSource, isFirstResource: Boolean
                        ): Boolean {
                            title.visibility = View.GONE
                            return false
                        }
                    })
                    .into(this)
            }
        }
        // Part read: how far, as on the website.
        val percent = progress.percent(entry)
        cover.findViewById<LinearProgressIndicator>(R.id.entry_progress).apply {
            visibility = visibleIf(percent in 1..99)
            setProgressCompat(percent, false)
        }
        bindDone(cover, entry, isNew)
        cover.setOnClickListener { open(entry, it) }
    }

    /** An entry as a row, which the search finds. */
    private fun bindEntry(row: View, entry: LearnEntry, isNew: Boolean) {
        row.findViewById<TextView>(R.id.entry_title).text = entry.title
        row.findViewById<TextView>(R.id.entry_meta).text = metaOf(entry)
        bindThumbnail(row.findViewById(R.id.entry_tile_box), row.findViewById(R.id.entry_tile), row.findViewById(R.id.entry_image), entry)
        bindDone(row, entry, isNew)
        row.setOnClickListener { open(entry, it) }
    }

    /** "Guide · Beginner · 4 min read"; an article has the day it was published instead. */
    private fun metaOf(entry: LearnEntry): String {
        val label = if (entry.isGuide) kindLabel(entry) else dayOf(entry) ?: kindLabel(entry)
        val level = entry.level?.let { LEVEL_NAMES[it] }?.let { getString(it) }
        return getString(R.string.learn_entry_meta, listOfNotNull(label, level).joinToString(" · "), entry.minutes)
    }

    private fun dayOf(entry: LearnEntry): String? =
        entry.published?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }

    private fun bindDone(view: View, entry: LearnEntry, isNew: Boolean) {
        val done = view.findViewById<View>(R.id.entry_done)
        val finished = progress.isFinished(entry.id)
        // After the reader has closed, so that the mark earned there is seen arriving.
        if (isNew) done.visibility = visibleIf(finished) else LearnMotion.pop(done, finished, READ_MARK_DELAY_MS)
    }

    /**
     * The header image whole, in a 4:3 thumbnail (the shape the homepage's featured images have) rather than
     * a square that cut it off, as on the website; the tile it has without one stays square.
     */
    private fun bindThumbnail(box: View, tile: TextView, image: ImageView, entry: LearnEntry) {
        // Not under an image: it would show through a transparent one.
        tile.text = if (entry.imageUrl == null) entry.tile else ""
        val (container, onContainer) = subjectColors(entry.subject)
        tint(tile, container, onContainer)
        box.updateLayoutParams<ViewGroup.LayoutParams> {
            width = dp(if (entry.imageUrl != null) THUMBNAIL_BOX_WIDTH_DP else TILE_DP).toInt()
            height = dp(if (entry.imageUrl != null) THUMBNAIL_BOX_HEIGHT_DP else TILE_DP).toInt()
        }
        image.visibility = visibleIf(entry.imageUrl != null)
        entry.imageUrl?.let { url ->
            Glide.with(this)
                .load(WordPressPosts.thumbnail(url, THUMBNAIL_WIDTH))
                .transition(DrawableTransitionOptions.withCrossFade())
                .into(image)
        }
    }

    private fun bindStreak(root: View) {
        val streak = StreakManager.getCurrentStreak(requireContext())
        root.findViewById<TextView>(R.id.learn_streak).apply {
            LearnMotion.pop(this, streak > 0)
            text = getString(R.string.learn_streak, streak)
        }
    }

    private fun bindToday(root: View) {
        val inProgress = progress.inProgress(content)
        // The next one of the subject All shows below.
        val entry = inProgress ?: currentSubject()?.let { shelf(it, 1).firstOrNull() }

        root.findViewById<View>(R.id.today_continue).apply {
            visibility = visibleIf(entry != null)
            setOnClickListener { view -> entry?.let { open(it, view) } }
        }
        if (entry != null) {
            bindThumbnail(
                root.findViewById(R.id.today_continue_tile_box), root.findViewById(R.id.today_continue_tile),
                root.findViewById(R.id.today_continue_image), entry
            )
            root.findViewById<TextView>(R.id.today_continue_title).text = entry.title
            root.findViewById<LinearProgressIndicator>(R.id.today_continue_progress)
                .setProgressCompat(progress.percent(entry), true)
            root.findViewById<TextView>(R.id.today_continue_detail).text =
                if (inProgress != null) {
                    getString(R.string.learn_continue_reading, progress.section(entry.id) + 1, entry.sections.size)
                } else {
                    getString(R.string.learn_start_reading, entry.minutes)
                }
        }

        val due = dueCards()
        root.findViewById<View>(R.id.today_review).visibility = visibleIf(due > 0)
        root.findViewById<TextView>(R.id.today_review_title).text =
            resources.getQuantityString(R.plurals.learn_cards_due, due, due)
        root.findViewById<View>(R.id.card_today).visibility = visibleIf(entry != null || due > 0)
    }

    /** The study coach's cards waiting for review. It only schedules cards with PRO. */
    private fun dueCards(): Int {
        val context = requireContext()
        if (!EntitlementManager.hasAnyPro(context)) return 0
        return StudyStore.deck(context).due(System.currentTimeMillis(), Int.MAX_VALUE).size
    }

    private fun bindFlashcardSummary(root: View) {
        val context = requireContext()
        val xp = XpManager.getXp(context)
        val level = XpManager.getLevel(xp)
        val xpInLevel = xp - XpManager.getXpForLevel(level)
        val xpRequired = XpManager.getXpForLevel(level + 1) - XpManager.getXpForLevel(level)
        val games = GameStats.completed(context)
        val bonus = XpManager.getXpBonusPercent(context)

        bindNextGame(root, level)
        root.findViewById<TextView>(R.id.summary_level).text = level.toString()
        // Rolls up to what a finished game has just earned. Context, since it may outlast this view.
        LearnMotion.countTo(root.findViewById(R.id.summary_xp), xpInLevel) {
            context.getString(R.string.learn_xp_of, it, xpRequired)
        }
        root.findViewById<LinearProgressIndicator>(R.id.summary_progress).apply {
            max = xpRequired
            setProgressCompat(xpInLevel, true)
        }
        val played = resources.getQuantityString(R.plurals.learn_games_played, games, games)
        val track = BonusTrack.forXp(xp)
        root.findViewById<TextView>(R.id.summary_detail).text = listOfNotNull(
            played,
            if (bonus > 0) getString(R.string.learn_bonus_xp, bonus) else null,
            // The bonuses are for PRO+, so others are told that next to the level.
            track?.let {
                getString(
                    if (hasProPlus(context)) R.string.learn_next_bonus else R.string.learn_next_bonus_pro_plus,
                    it.bonusLevel
                )
            }
        ).joinToString(" · ")
    }

    private fun bindContinueCard(root: View) {
        val entry = progress.inProgress(content)
        root.findViewById<View>(R.id.continue_group).visibility = visibleIf(entry != null)
        if (entry == null) return

        val subject = SUBJECTS.firstOrNull { it.key == entry.subject }
        subject?.let { root.findViewById<ImageView>(R.id.icon_continue).setImageResource(it.iconRes) }
        root.findViewById<TextView>(R.id.title_continue).text = entry.title
        root.findViewById<TextView>(R.id.category_continue).text = subject?.let { getString(it.nameRes) }
        val percent = progress.percent(entry)
        root.findViewById<TextView>(R.id.progress_text_continue).text = getString(R.string.learn_percent_completed, percent)
        root.findViewById<LinearProgressIndicator>(R.id.progress_continue).setProgressCompat(percent, true)
        root.findViewById<View>(R.id.card_continue).setOnClickListener { open(entry, it) }
    }

    /** The reader opens out of [from], the card that was tapped. */
    private fun open(entry: LearnEntry, from: View) {
        startActivity(
            Intent(requireContext(), GuideActivity::class.java).putExtra(GuideActivity.EXTRA_ENTRY_ID, entry.id),
            ActivityOptionsCompat.makeClipRevealAnimation(from, 0, 0, from.width, from.height).toBundle()
        )
    }

    private fun kindLabel(entry: LearnEntry): String =
        getString(if (entry.isGuide) R.string.learn_kind_guide else R.string.learn_kind_article)

    private fun subjectColors(subject: String): Pair<Int, Int> = when (subject) {
        "physics" -> TILE_COLORS[1]
        "mathematics" -> TILE_COLORS[2]
        "biology" -> TILE_COLORS[3]
        "water" -> TILE_COLORS[1]
        else -> TILE_COLORS[0]
    }

    private fun tint(tile: TextView, @AttrRes background: Int, @AttrRes text: Int) {
        tile.backgroundTintList = ColorStateList.valueOf(MaterialColors.getColor(tile, background))
        tile.setTextColor(MaterialColors.getColor(tile, text))
    }

    private fun visibleIf(visible: Boolean) = if (visible) View.VISIBLE else View.GONE

    private companion object {
        const val KEY_SECTION = "learn_section"
        const val KEY_SUBJECT = "learn_subject"
        const val KEY_TOPIC = "learn_topic"
        const val KEY_BREAKDOWN = "learn_breakdown"
        const val KEY_SUBJECTS = "learn_subjects_open"
        const val TAG_PRACTICE = "practice"
        /** The tile for every guide, among the keys of the subjects. */
        const val EVERYTHING = ""

        /** The subjects in the band on All before the rest are asked for: the one to go on with, and four more. */
        const val BAND_SIZE = 5

        const val TILE_SP = 16f
        const val NEXT_TILE_SP = 22f

        /** What a shelf holds: a row on the widest screen. A narrower one leaves out what does not fit. */
        const val SHELF_SIZE = 5
        /** The band's headline on All, which moves on as guides are read. */
        val HEADLINES = mapOf(
            Journey.NEW to R.string.learn_band_title,
            Journey.STARTED to R.string.learn_band_started,
            Journey.QUARTER to R.string.learn_band_quarter,
            Journey.HALF to R.string.learn_band_half,
            Journey.MOST to R.string.learn_band_most,
            Journey.ALL to R.string.learn_band_all
        )
        val BANDS = setOf(R.id.band_guides, R.id.band_levels)
        const val NEW_ARTICLES = 5
        const val MAX_TOPICS = 12

        const val DISABLED_ALPHA = 0.45f

        /** Of 255, for the track of a tile's progress. */
        const val TRACK_ALPHA = 46
        val STATUS_VIEWS = listOf(R.id.all_status, R.id.guides_status, R.id.articles_status, R.id.levels_status)

        val LEVEL_NAMES = mapOf(
            LearnEntry.BEGINNER to R.string.learn_level_beginner,
            LearnEntry.INTERMEDIATE to R.string.learn_level_intermediate,
            LearnEntry.ADVANCED to R.string.learn_level_advanced,
            null to R.string.learn_level_none
        )

        const val ENTER_SHIFT_DP = 16
        const val TAB_SHIFT_DP = 24
        const val READ_MARK_DELAY_MS = 250L

        val CASCADE_GROUPS = setOf(
            R.id.learn_dash, R.id.learn_dash_side, R.id.learn_shelves, R.id.guide_shelves, R.id.continue_group,
            R.id.articles_list, R.id.results_list, R.id.levels_list
        )
        val PRESSABLE_VIEWS = listOf(
            R.id.today_continue, R.id.card_flashcards, R.id.tile_next, R.id.tile_shuffle, R.id.summary_play_btn,
            R.id.card_continue
        )

        /** Pixels: enough for a cover of two beside each other on a phone. */
        const val COVER_WIDTH = 640

        /** Pixels, for an 80dp thumbnail on the densest screens. */
        const val THUMBNAIL_WIDTH = 320

        /** A row's tile, square, and its header image, 4:3. */
        const val TILE_DP = 56
        const val THUMBNAIL_BOX_WIDTH_DP = 80
        const val THUMBNAIL_BOX_HEIGHT_DP = 60

        val SUBJECTS = LearnSubject.ALL

        /** The tiles of a band with every subject in it. */
        val EVERY_TILE = listOf(EVERYTHING) + SUBJECTS.map { it.key }

        val TILE_COLORS = listOf(
            R.attr.colorPrimaryContainer to R.attr.colorOnPrimaryContainer,
            R.attr.colorSecondaryContainer to R.attr.colorOnSecondaryContainer,
            R.attr.colorTertiaryContainer to R.attr.colorOnTertiaryContainer,
            R.attr.colorSurface to R.attr.colorOnSurface
        )
    }
}
