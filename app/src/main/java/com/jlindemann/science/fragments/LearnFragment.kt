package com.jlindemann.science.fragments

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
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
import android.widget.GridLayout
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
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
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
import com.jlindemann.science.learn.LearnContent
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.learn.LearnProgress
import com.jlindemann.science.learn.LearnStore
import com.jlindemann.science.learn.WordPressPosts
import com.jlindemann.science.preferences.ProPlusVersion
import com.jlindemann.science.study.StudyStore
import com.jlindemann.science.util.LivesManager
import com.jlindemann.science.util.XpManager
import com.jlindemann.science.utils.AnalyticsSource
import com.jlindemann.science.utils.EntitlementManager
import com.jlindemann.science.utils.FlashcardCatalog
import com.jlindemann.science.utils.PlayedGames
import com.jlindemann.science.utils.StreakManager
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/**
 * The Learn tab: guides, articles and the flashcards, under one set of chips.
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

    private enum class PostsState { LOADING, LOADED, FAILED }

    /**
     * @property wide whether its card takes the width of two
     * @property onGuides whether it has a card on the Guides section, and not only under View all
     */
    private class Subject(
        val key: String,
        val nameRes: Int,
        val iconRes: Int,
        @AttrRes val card: Int,
        @AttrRes val onCard: Int,
        val wide: Boolean = false,
        val onGuides: Boolean = true
    )

    /** A page of its own over the section it was opened from, going back to [parent] and then to that section. */
    private sealed class GuidesPage(val parent: GuidesPage? = null) {
        object AllSubjects : GuidesPage()
        class OfSubject(val key: String, parent: GuidesPage?) : GuidesPage(parent)
        class OfTopic(val name: String) : GuidesPage()
    }

    private lateinit var content: LearnContent
    private lateinit var progress: LearnProgress

    /** The section on screen, which [requested] takes over from once the transition has got that far. */
    private var section = Section.ALL
    private var requested = Section.ALL

    private var guidesPage: GuidesPage? = null
    private var breakdownOpen = false

    private val pageBack = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            // This was added after MainActivity's callback, so it comes first and has to step aside.
            if (getMainActivity()?.closeOverlay() != true) leaveGuidesPage()
        }
    }

    /** What is on its way out, until [requested] replaces it. */
    private var leaving: View? = null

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
        leaving = null

        setupSearch(view)
        setupAllSection(view)
        setupSubjects(view)
        for (id in STATUS_VIEWS) view.findViewById<View>(id).setOnClickListener { refreshPosts(force = true) }

        savedInstanceState?.getString(KEY_SECTION)?.let { section = Section.valueOf(it) }
        breakdownOpen = savedInstanceState?.getBoolean(KEY_BREAKDOWN) == true
        val allSubjects = GuidesPage.AllSubjects.takeIf { savedInstanceState?.getBoolean(KEY_ALL_SUBJECTS) == true }
        guidesPage = savedInstanceState?.getString(KEY_SUBJECT)?.let { GuidesPage.OfSubject(it, allSubjects) }
            ?: savedInstanceState?.getString(KEY_TOPIC)?.let { GuidesPage.OfTopic(it) }
            ?: allSubjects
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
        if (requested != section) return
        val page = guidesPage
        outState.putBoolean(KEY_ALL_SUBJECTS, page === GuidesPage.AllSubjects || page?.parent === GuidesPage.AllSubjects)
        when (page) {
            is GuidesPage.OfSubject -> outState.putString(KEY_SUBJECT, page.key)
            is GuidesPage.OfTopic -> outState.putString(KEY_TOPIC, page.name)
            GuidesPage.AllSubjects, null -> Unit
        }
    }

    override fun onResume() {
        super.onResume()
        view?.let {
            bindStreak(it)
            bindToday(it)
            bindFlashcardSummary(it)
            bindContinueCard(it)
            // Again on every return, for the read marks.
            bindLists(it)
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
        guidesPage === GuidesPage.AllSubjects -> R.id.section_subjects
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
            postsState = if (fresh) PostsState.LOADED else PostsState.FAILED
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
        fillEntries(root.findViewById(R.id.popular_list), content.guides)
        fillEntries(root.findViewById(R.id.articles_list), content.articles)
        fillEntries(root.findViewById(R.id.learn_new_articles), content.articles.take(NEW_ARTICLES))
        root.findViewById<View>(R.id.new_articles_group).visibility = visibleIf(content.articles.isNotEmpty())
        root.findViewById<View>(R.id.textView3).visibility = visibleIf(content.guides.isNotEmpty())
        bindSubjects(root)
        bindLevelsPage(root)
        bindGuideProgress(root)
        bindStatus(root)
        applyVisibleSection(root)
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
        root.findViewById<TextView>(R.id.guide_progress_toggle)
            .setText(if (breakdownOpen) R.string.learn_hide_breakdown else R.string.learn_show_breakdown)
        bindBreakdown(root)
    }

    private fun bindBreakdown(root: View) {
        val subjects = SUBJECTS.mapNotNull { subject ->
            content.subjectProgress(subject.key, progress::percent).takeIf { it.total > 0 }?.let {
                ProgressRow(subject.key, getString(subject.nameRes), it) {
                    showGuidesPage(GuidesPage.OfSubject(subject.key, parent = null))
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

    /** Rows stay in place from one call to the next, just as [fillEntries] keeps its rows. */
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

    /** Introduction has done its job once its guides are read, and moves out of the way to View all. */
    private fun bindSubjects(root: View) {
        val introductionDone = content.isSubjectFinished(LearnEntry.INTRODUCTION) { progress.isFinished(it.id) }
        fillSubjects(
            root.findViewById(R.id.subject_grid),
            SUBJECTS.filter { it.onGuides && !(it.key == LearnEntry.INTRODUCTION && introductionDone) },
            parent = null
        )
        fillSubjects(root.findViewById(R.id.all_subjects_grid), SUBJECTS, parent = GuidesPage.AllSubjects)
    }

    /** Cards stay in place from one call to the next, just as [fillEntries] keeps its rows. */
    private fun fillSubjects(grid: GridLayout, subjects: List<Subject>, parent: GuidesPage?) {
        val existing = grid.children.associateBy { it.tag as String }
        val changed = existing.keys.toList() != subjects.map { it.key }
        if (changed) {
            TransitionManager.beginDelayedTransition(grid, LearnMotion.layoutChange())
            grid.removeAllViews()
        }
        val inflater = LayoutInflater.from(grid.context)
        for (subject in subjects) {
            val card = existing[subject.key] ?: subjectCard(inflater, grid, subject, parent)
            val count = content.guideCount(subject.key)
            card.findViewById<TextView>(R.id.subject_guide_count).text =
                resources.getQuantityString(R.plurals.learn_guide_count, count, count)
            if (changed) grid.addView(card)
        }
    }

    private fun subjectCard(inflater: LayoutInflater, grid: GridLayout, subject: Subject, parent: GuidesPage?): View {
        val card = inflater.inflate(R.layout.item_learn_subject, grid, false) as MaterialCardView
        card.tag = subject.key
        card.setCardBackgroundColor(MaterialColors.getColor(card, subject.card))
        val onCard = MaterialColors.getColor(card, subject.onCard)
        card.findViewById<ImageView>(R.id.subject_icon).apply {
            setImageResource(subject.iconRes)
            imageTintList = ColorStateList.valueOf(onCard)
        }
        card.findViewById<TextView>(R.id.subject_name).apply {
            setText(subject.nameRes)
            setTextColor(onCard)
        }
        card.findViewById<TextView>(R.id.subject_guide_count).setTextColor(onCard)
        if (subject.wide) {
            (card.layoutParams as GridLayout.LayoutParams).columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 2, 1f)
        }
        card.setOnClickListener { showGuidesPage(GuidesPage.OfSubject(subject.key, parent)) }
        LearnMotion.pressable(card)
        return card
    }

    /** What the page lists by level. The page of all subjects has no such thing. */
    private fun groupsOf(page: GuidesPage): List<GuideLevel> = when (page) {
        is GuidesPage.OfSubject -> content.guidesByLevel(page.key)
        is GuidesPage.OfTopic -> content.topicGuidesByLevel(page.name)
        GuidesPage.AllSubjects -> emptyList()
    }

    /** Levels and rows stay in place from one call to the next, just as [fillEntries] keeps its rows. */
    private fun bindLevelsPage(root: View) {
        val page = guidesPage ?: return
        if (page === GuidesPage.AllSubjects) return
        val groups = groupsOf(page)
        val total = groups.sumOf { it.guides.size }
        root.findViewById<TextView>(R.id.levels_title).text = when (page) {
            is GuidesPage.OfSubject -> SUBJECTS.firstOrNull { it.key == page.key }?.let { getString(it.nameRes) }
            is GuidesPage.OfTopic -> page.name
            GuidesPage.AllSubjects -> null
        }
        root.findViewById<TextView>(R.id.levels_count).text =
            resources.getQuantityString(R.plurals.learn_guide_count, total, total)

        val levels = root.findViewById<LinearLayout>(R.id.levels_list)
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
            view.findViewById<TextView>(R.id.level_read).text = getString(
                R.string.learn_level_read, group.guides.count { progress.isFinished(it.id) }, group.guides.size
            )
            fillEntries(view.findViewById(R.id.level_entries), group.guides)
            if (changed) levels.addView(view)
        }
    }

    private fun bindTopics(root: View) {
        val topics = root.findViewById<LinearLayout>(R.id.learn_topics)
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
        leaving?.let(LearnMotion::settle)
        leaving = null

        if (!animated || target == section) {
            showSection(root, target, practiceSource)
            return
        }

        // The search box goes along when the section it is in does, but stays through the others.
        val wholePage = target == Section.PRACTICE || section == Section.PRACTICE
        val side = if (target.ordinal > section.ordinal) 1 else -1
        swap(root, side, wholePage) { showSection(root, target, practiceSource) }
    }

    /** Slide what is showing out away from [side], make the [change], and slide in what it left showing. */
    private fun swap(root: View, side: Int, wholePage: Boolean, change: () -> Unit) {
        val shift = side * dp(TAB_SHIFT_DP)
        val outgoing = sectionView(root, wholePage)
        leaving = outgoing
        LearnMotion.leave(outgoing, -shift) {
            // This view may have been replaced while the last moments of it played out.
            if (view === root) {
                leaving = null
                change()
                LearnMotion.settle(outgoing)
                LearnMotion.enter(sectionView(root, wholePage), dx = shift, duration = LearnMotion.QUICK_ENTER_MS)
                sweepProgress(root)
            }
        }
    }

    private fun leaveGuidesPage() = showGuidesPage(guidesPage?.parent, side = -1)

    /**
     * Change to [page], or to the section underneath when it is null.
     *
     * @param side 1 when moving further in, -1 when coming back
     */
    private fun showGuidesPage(page: GuidesPage?, side: Int = 1) {
        val root = view ?: return
        leaving?.let(LearnMotion::settle)
        swap(root, side, wholePage = false) {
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
        root.findViewById<View>(R.id.section_levels).visibility =
            visibleIf(page != null && page !== GuidesPage.AllSubjects && !hasQuery)
        root.findViewById<View>(R.id.section_subjects).visibility = visibleIf(page === GuidesPage.AllSubjects && !hasQuery)
        pageBack.isEnabled = page != null
        root.findViewById<View>(R.id.section_articles).visibility = visibleIf(section == Section.ARTICLES && !hasQuery)
        resultsSection.visibility = visibleIf(hasQuery)
        LearnMotion.pop(root.findViewById(R.id.search_clear), query.isNotEmpty())

        if (hasQuery) {
            val results = content.search(query)
            fillEntries(root.findViewById(R.id.results_list), results)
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
        root.findViewById<View>(R.id.topics_see_all).setOnClickListener { select(Section.GUIDES) }
        root.findViewById<View>(R.id.articles_see_all).setOnClickListener { select(Section.ARTICLES) }
        root.findViewById<View>(R.id.today_review_btn).setOnClickListener { getMainActivity()?.startStudyReview() }
        root.findViewById<View>(R.id.guide_progress_toggle).setOnClickListener { toggleBreakdown(root) }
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
                .putExtra("difficulty", HUB_DIFFICULTY)
                .putExtra("category", category)
        )
    }

    private fun setupSubjects(root: View) {
        root.findViewById<View>(R.id.subjects_view_all).setOnClickListener { showGuidesPage(GuidesPage.AllSubjects) }
        root.findViewById<View>(R.id.subjects_back).setOnClickListener { leaveGuidesPage() }
        root.findViewById<View>(R.id.levels_back).setOnClickListener { leaveGuidesPage() }
        // The chip of the section underneath is already checked, so tapping it changes nothing by itself.
        for (underneath in listOf(Section.ALL, Section.GUIDES)) {
            root.findViewById<View>(underneath.chipId).setOnClickListener {
                if (guidesPage != null && section == underneath && requested == underneath) showGuidesPage(null, side = -1)
            }
        }
    }

    /**
     * Rows stay in place from one call to the next, and this runs on every return to the tab, so that
     * a refresh neither restarts an animation nor rebuilds what has not changed. Only a change to which
     * posts are listed moves anything.
     */
    private fun fillEntries(container: LinearLayout, entries: List<LearnEntry>) {
        val existing = container.children.associateBy { it.tag as String }
        val changed = existing.keys.toList() != entries.map { it.id }
        if (changed) {
            TransitionManager.beginDelayedTransition(container, LearnMotion.layoutChange())
            container.removeAllViews()
        }
        val inflater = LayoutInflater.from(container.context)
        for (entry in entries) {
            val kept = existing[entry.id]
            val row = kept ?: inflater.inflate(R.layout.item_learn_entry, container, false).also {
                it.tag = entry.id
                LearnMotion.pressable(it)
            }
            bindEntry(row, entry, isNew = kept == null)
            if (changed) container.addView(row)
        }
    }

    private fun bindEntry(row: View, entry: LearnEntry, isNew: Boolean) {
        row.findViewById<TextView>(R.id.entry_title).text = entry.title
        val label = entry.published?.takeUnless { entry.isGuide }
            ?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)) }
            ?: kindLabel(entry)
        row.findViewById<TextView>(R.id.entry_meta).text = getString(R.string.learn_entry_meta, label, entry.minutes)
        row.findViewById<TextView>(R.id.entry_tile).apply {
            // Not under an image: it would show through a transparent one.
            text = if (entry.imageUrl == null) entry.tile else ""
            val (tile, onTile) = subjectColors(entry.subject)
            tint(this, tile, onTile)
        }
        // The header image whole, in a 4:3 thumbnail (the shape the homepage's featured images have) rather
        // than a square that cut it off, as on the website; the tile stays square.
        row.findViewById<View>(R.id.entry_tile_box).updateLayoutParams<ViewGroup.LayoutParams> {
            val density = resources.displayMetrics.density
            width = ((if (entry.imageUrl != null) THUMBNAIL_BOX_WIDTH_DP else TILE_DP) * density).toInt()
            height = ((if (entry.imageUrl != null) THUMBNAIL_BOX_HEIGHT_DP else TILE_DP) * density).toInt()
        }
        row.findViewById<ImageView>(R.id.entry_image).apply {
            visibility = visibleIf(entry.imageUrl != null)
            entry.imageUrl?.let { url ->
                Glide.with(this@LearnFragment)
                    .load(WordPressPosts.thumbnail(url, THUMBNAIL_WIDTH))
                    .transition(DrawableTransitionOptions.withCrossFade())
                    .into(this)
            }
        }
        val done = row.findViewById<View>(R.id.entry_done)
        val finished = progress.isFinished(entry.id)
        // After the reader has closed, so that the mark earned there is seen arriving.
        if (isNew) done.visibility = visibleIf(finished) else LearnMotion.pop(done, finished, READ_MARK_DELAY_MS)
        row.setOnClickListener { open(entry, it) }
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
        val entry = inProgress ?: content.guides.firstOrNull { !progress.isFinished(it.id) }

        root.findViewById<View>(R.id.today_continue).apply {
            visibility = visibleIf(entry != null)
            setOnClickListener { view -> entry?.let { open(it, view) } }
        }
        if (entry != null) {
            root.findViewById<TextView>(R.id.today_continue_tile).text = entry.tile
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
        val games = context.getSharedPreferences("game_stats", Context.MODE_PRIVATE).getInt("completed_quizzes", 0)
        val bonus = ((XpManager.getXpBonusMultiplier(context) - 1.0f) * 100).toInt()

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
        root.findViewById<TextView>(R.id.summary_detail).text =
            if (bonus > 0) getString(R.string.learn_reader_title, played, getString(R.string.learn_bonus_xp, bonus))
            else played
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
        const val KEY_ALL_SUBJECTS = "learn_all_subjects"
        const val KEY_BREAKDOWN = "learn_breakdown"
        const val TAG_PRACTICE = "practice"
        const val NEW_ARTICLES = 2
        const val HUB_DIFFICULTY = "easy"
        const val MAX_TOPICS = 4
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
            R.id.topics_group, R.id.learn_topics, R.id.new_articles_group, R.id.learn_new_articles,
            R.id.subject_grid, R.id.all_subjects_grid, R.id.continue_group, R.id.popular_list, R.id.articles_list, R.id.results_list,
            R.id.levels_list, R.id.level_group, R.id.level_entries
        )
        val PRESSABLE_VIEWS = listOf(
            R.id.today_continue, R.id.card_flashcards, R.id.tile_next, R.id.tile_shuffle, R.id.summary_play_btn,
            R.id.card_continue
        )

        /** Pixels, for an 80dp thumbnail on the densest screens. */
        const val THUMBNAIL_WIDTH = 320

        /** A row's tile, square, and its header image, 4:3. */
        const val TILE_DP = 56
        const val THUMBNAIL_BOX_WIDTH_DP = 80
        const val THUMBNAIL_BOX_HEIGHT_DP = 60

        /**
         * Every subject, in the order they are listed. A new one needs a line here, with `onGuides = false`
         * to appear only under View all, and its tag added to [WordPressPosts].
         */
        val SUBJECTS = listOf(
            Subject(
                LearnEntry.INTRODUCTION, R.string.learn_subject_introduction, R.drawable.ic_learn,
                R.attr.colorPrimary, R.attr.colorOnPrimary, wide = true
            ),
            Subject("chemistry", R.string.learn_subject_chemistry, R.drawable.ic_chemistry, R.attr.colorPrimaryContainer, R.attr.colorOnPrimaryContainer),
            Subject("physics", R.string.learn_subject_physics, R.drawable.ic_physics, R.attr.colorSecondaryContainer, R.attr.colorOnSecondaryContainer),
            Subject("mathematics", R.string.learn_subject_mathematics, R.drawable.ic_math, R.attr.colorTertiaryContainer, R.attr.colorOnTertiaryContainer),
            Subject("biology", R.string.learn_subject_biology, R.drawable.ic_biology, R.attr.colorSurfaceVariant, R.attr.colorOnSurfaceVariant)
        )

        val TILE_COLORS = listOf(
            R.attr.colorPrimaryContainer to R.attr.colorOnPrimaryContainer,
            R.attr.colorSecondaryContainer to R.attr.colorOnSecondaryContainer,
            R.attr.colorTertiaryContainer to R.attr.colorOnTertiaryContainer,
            R.attr.colorSurface to R.attr.colorOnSurface
        )
    }
}
