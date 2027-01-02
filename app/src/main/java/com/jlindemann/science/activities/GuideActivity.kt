package com.jlindemann.science.activities

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.PictureDrawable
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.method.LinkMovementMethod
import android.text.style.BulletSpan
import android.transition.TransitionManager
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TableLayout
import android.widget.TableRow
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.text.HtmlCompat
import androidx.core.view.children
import androidx.core.widget.NestedScrollView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions
import com.caverock.androidsvg.SVG
import com.caverock.androidsvg.SVGParseException
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.jlindemann.science.R
import com.jlindemann.science.animations.LearnMotion
import com.jlindemann.science.learn.CoverPanelCut
import com.jlindemann.science.learn.LearnBlock
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.learn.LearnProgress
import com.jlindemann.science.learn.LearnStore
import com.jlindemann.science.learn.LearnTints
import com.jlindemann.science.learn.OrbitalFill
import com.jlindemann.science.learn.Subshell
import com.jlindemann.science.learn.WordPressPosts
import com.jlindemann.science.preferences.ThemePreference
import com.jlindemann.science.sync.AutoSync

/** Reads a guide one section at a time, or an article in one go, and remembers where the user is. */
class GuideActivity : BaseActivity() {

    private lateinit var entry: LearnEntry
    private lateinit var progress: LearnProgress

    /** The section the reader is in: the one whose header has passed the middle of the window. */
    private var section = 0

    /** Whether the end has been reached, now or before: the place is then no longer kept, as on the website. */
    private var finished = false

    /**
     * The section the page opened at, kept in view while the header image and the pictures above it load and push
     * it down; null once there, or once the reader has touched the page.
     */
    private var resuming: Int? = null

    /**
     * Whether the place is the reader's own by now, and written down. Opening the page does not make it so: an old
     * place on this device would count as the latest and win over a newer one that the sync has not brought yet.
     */
    private var placeKept = false

    /** Where each section starts on the page: its header, or its first block for an entry of one section. */
    private val sectionStarts = ArrayList<View>()

    /** The blocks that have not been scrolled to yet, and are hidden until they are. */
    private val unrevealed = mutableListOf<View>()

    /** What a block does once it is seen. */
    private val onReveal = HashMap<View, () -> Unit>()

    /** How each multiple choice question stands, by section and position, for as long as this reader is open. */
    private val quizAnswers = HashMap<String, IntArray>()

    /** The illustrations drawn so far, by their markup, so that the same one is not drawn twice. */
    private val drawings = HashMap<String, PictureDrawable?>()

    /**
     * Ask Atomic opens over the reader, from the questions a guide suggests; the page has no button of its own for it.
     * Not one of [com.jlindemann.science.ai.chat.Screens]: the guide's own questions are its chips, so the chat
     * offers the general ones.
     */
    override val chatScreen: String get() = CHAT_SCREEN
    override val chatButton: Boolean get() = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val themePrefValue = ThemePreference(this).getValue()
        if (themePrefValue == 100) {
            when (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_NO -> setTheme(R.style.AppTheme)
                Configuration.UI_MODE_NIGHT_YES -> setTheme(R.style.AppThemeDark)
            }
        }
        if (themePrefValue == 0) setTheme(R.style.AppTheme)
        if (themePrefValue == 1) setTheme(R.style.AppThemeDark)
        setContentView(R.layout.activity_guide) //REMEMBER: Never move any function calls above this

        findViewById<View>(R.id.view_guide).systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        progress = LearnProgress(this)
        entry = LearnStore.content(this).entry(intent.getStringExtra(EXTRA_ENTRY_ID)) ?: run {
            finish()
            return
        }
        finished = progress.isFinished(entry.id)

        findViewById<View>(R.id.guide_back_btn).setOnClickListener { finish() }
        findViewById<View>(R.id.guide_finish_btn).setOnClickListener {
            finishEntry()
            finish()
        }
        findViewById<View>(R.id.guide_contents_btn).apply {
            visibility = if (hasContents && !contentsBeside) View.VISIBLE else View.GONE
            setOnClickListener { showContents() }
        }
        if (hasContents && contentsBeside) findViewById<View>(R.id.guide_side).visibility = View.VISIBLE

        val kind = getString(if (entry.isGuide) R.string.learn_kind_guide else R.string.learn_kind_article)
        findViewById<TextView>(R.id.guide_top_title).text =
            entry.topic?.let { getString(R.string.learn_reader_title, it, kind) } ?: kind

        val scroll = findViewById<NestedScrollView>(R.id.guide_scroll)
        scroll.setOnScrollChangeListener(NestedScrollView.OnScrollChangeListener { _, _, _, _, _ -> onScrolled() })
        scroll.setOnTouchListener { _, _ ->
            resuming = null
            false
        }
        // Images arrive late and quick checks close, both of which move what is in view without a scroll.
        findViewById<View>(R.id.guide_content).addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            resuming?.let { scroll.scrollTo(0, sectionTop(it)) }
            onScrolled()
        }

        savedInstanceState?.getBundle(KEY_QUIZ)?.let { saved ->
            for (key in saved.keySet()) saved.getIntArray(key)?.let { quizAnswers[key] = it }
        }
        buildPage()

        // Where the reader left off, or the top: a finished guide, and an article, open at the start.
        val resumeAt = savedInstanceState?.getInt(KEY_SECTION)
            ?: placeToOpenAt()
        section = resumeAt.coerceIn(0, entry.sections.lastIndex)
        // Turned, or brought back by the system: the reader had moved here.
        placeKept = savedInstanceState?.getBoolean(KEY_PLACE_KEPT) == true
        if (section > 0) resuming = section
        fillSideContents()
        // For a place further on, on another device. Does nothing when a sync just ran.
        AutoSync.syncNow(this)
    }

    private fun placeToOpenAt(): Int =
        if (entry.isGuide && !finished) progress.section(entry.id).coerceIn(0, entry.sections.lastIndex) else 0

    /** Write down that the reader is in [section], here and soon on their other devices. */
    private fun keepPlace() {
        placeKept = true
        progress.open(entry.id, if (finished) 0 else section)
        AutoSync.requestSync(this)
    }

    private fun finishEntry() {
        finished = true
        placeKept = true
        progress.finish(entry.id)
        AutoSync.requestSync(this)
    }

    /** Go to the place a sync brought from another device, unless the reader has begun to read here. */
    private val followSynced: () -> Unit = {
        if (!placeKept) {
            finished = progress.isFinished(entry.id)
            val place = placeToOpenAt()
            if (place != section) {
                section = place
                resuming = place.takeIf { it > 0 }
                findViewById<NestedScrollView>(R.id.guide_scroll).scrollTo(0, if (place > 0) sectionTop(place) else 0)
                fillSideContents()
            }
        }
    }

    /** Any touch or key, a question's answers included: the reader is reading here, and the page stays put. */
    override fun onUserInteraction() {
        super.onUserInteraction()
        if (!placeKept && ::entry.isInitialized) keepPlace()
    }

    override fun onResume() {
        super.onResume()
        AutoSync.addListener(followSynced)
        // One may have come through while the page was covered.
        followSynced()
    }

    override fun onPause() {
        super.onPause()
        AutoSync.removeListener(followSynced)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SECTION, section)
        outState.putBoolean(KEY_PLACE_KEPT, placeKept)
        outState.putBundle(KEY_QUIZ, Bundle().apply { quizAnswers.forEach { (key, state) -> putIntArray(key, state) } })
    }

    // The page has a layout of its own for wide windows, and its colours go to the edge.
    override val keepsSidesClear = false
    override fun pageScroll(): ViewGroup? = null

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        findViewById<View>(R.id.guide_top_bar).setPadding(left, top, right, 0)
        val side = findViewById<View>(R.id.guide_side)
        val beside = side.visibility == View.VISIBLE
        side.setPadding(0, 0, right, bottom)
        findViewById<View>(R.id.guide_content)
            .setPadding(left + dp(20), dp(16), (if (beside) 0 else right) + dp(20), bottom + dp(24))
    }

    /**
     * The whole entry, as the website shows it: the header with what it is, its title, reading time and picture, and
     * then every section under its number and title.
     */
    private fun buildPage() {
        val header = findViewById<View>(R.id.guide_header)
        header.backgroundTintList = ColorStateList.valueOf(LearnTints.header(header, entry))
        layOutHeader()
        showHero()
        val overline = findViewById<TextView>(R.id.guide_overline).apply {
            text = listOfNotNull(
                getString(if (entry.isGuide) R.string.learn_kind_guide else R.string.learn_kind_article),
                subjectName(entry.subject), levelName(entry.level)
            ).joinToString(" · ")
        }
        val title = findViewById<TextView>(R.id.guide_title).apply { text = entry.title }
        // An article with the day it was published, as in the lists.
        val meta = findViewById<TextView>(R.id.guide_meta).apply {
            val published = entry.published?.takeUnless { entry.isGuide }
                ?.let { java.text.DateFormat.getDateInstance(java.text.DateFormat.MEDIUM).format(java.util.Date(it)) }
            text = if (published != null) getString(R.string.learn_entry_meta, published, entry.minutes)
            else getString(R.string.learn_min_read, entry.minutes)
        }

        val blocks = findViewById<LinearLayout>(R.id.guide_blocks)
        blocks.removeAllViews()
        onReveal.clear()
        sectionStarts.clear()
        val count = entry.sections.size
        for ((index, current) in entry.sections.withIndex()) {
            val firstView = blocks.childCount
            // Numbered only where there is more than one; the first section's title is the entry's own.
            if (entry.isGuide && count > 1) {
                val header = LayoutInflater.from(this).inflate(R.layout.item_guide_section, blocks, false)
                header.findViewById<View>(R.id.section_rule).visibility = if (index > 0) View.VISIBLE else View.GONE
                header.findViewById<TextView>(R.id.section_label).text = getString(R.string.learn_section_of, index + 1, count)
                header.findViewById<TextView>(R.id.section_title).apply {
                    text = current.title
                    visibility = if (index == 0 && current.title == entry.title) View.GONE else View.VISIBLE
                }
                blocks.addView(header)
            }
            val checks = current.blocks.count { it.type == LearnBlock.CHECK }
            var checkNumber = 0
            val quizzes = current.blocks.count { it.type == LearnBlock.QUIZ }
            var quizNumber = 0
            for ((position, block) in current.blocks.withIndex()) {
                when (block.type) {
                    LearnBlock.TEXT -> addText(blocks, block)
                    LearnBlock.HEADING -> addHeading(blocks, block)
                    LearnBlock.IMAGE -> block.url?.let { addImage(blocks, it, block.caption) }
                    LearnBlock.SVG -> addDrawing(blocks, block)
                    LearnBlock.ASK -> addAsk(blocks, block)
                    LearnBlock.TABLE -> addTable(blocks, block)
                    LearnBlock.ORBITALS -> addOrbitals(blocks, block)
                    LearnBlock.CHECK -> addCheck(blocks, block, ++checkNumber, checks)
                    LearnBlock.QUIZ -> addQuiz(blocks, block, "$index:$position", ++quizNumber, quizzes)
                }
            }
            sectionStarts.add(blocks.getChildAt(firstView) ?: blocks)
        }

        LearnMotion.cascade(
            listOf(header, overline, title, meta),
            dy = dp(RISE_DP).toFloat()
        )
        // Only the layout can tell which of these are in view: revealDue sees to them after it.
        unrevealed.clear()
        unrevealed.addAll(blocks.children)
        unrevealed.add(findViewById(R.id.guide_finish_btn))
        unrevealed.forEach(LearnMotion::hide)
    }

    private fun subjectName(subject: String): String? = when (subject) {
        LearnEntry.INTRODUCTION -> getString(R.string.learn_subject_introduction)
        "chemistry" -> getString(R.string.learn_subject_chemistry)
        "physics" -> getString(R.string.learn_subject_physics)
        "mathematics" -> getString(R.string.learn_subject_mathematics)
        "biology" -> getString(R.string.learn_subject_biology)
        "water" -> getString(R.string.learn_subject_water)
        else -> null
    }

    private fun levelName(level: String?): String? = when (level) {
        LearnEntry.BEGINNER -> getString(R.string.learn_level_beginner)
        LearnEntry.INTERMEDIATE -> getString(R.string.learn_level_intermediate)
        LearnEntry.ADVANCED -> getString(R.string.learn_level_advanced)
        else -> null
    }

    /** Where section [index] starts, as a scroll position: its header just under the top bar. */
    private fun sectionTop(index: Int): Int {
        val start = sectionStarts.getOrNull(index) ?: return 0
        val blocks = findViewById<View>(R.id.guide_blocks)
        val content = findViewById<View>(R.id.guide_content)
        return (content.top + blocks.top + start.top - dp(SECTION_GAP_DP)).coerceAtLeast(0)
    }

    /**
     * After a scroll, or anything that moves the page: reveal what has come into view, show how far down the
     * reader is, keep the section they are in (the one at the top of the window, as on the website), and
     * finish the entry when its end is reached.
     */
    private fun onScrolled() {
        revealDue()
        val scroll = findViewById<NestedScrollView>(R.id.guide_scroll)
        val range = scroll.getChildAt(0).height - scroll.height
        val scrolled = if (range > 0) scroll.scrollY.toFloat() / range else 1f
        findViewById<LinearProgressIndicator>(R.id.guide_progress)
            .setProgressCompat((scrolled.coerceIn(0f, 1f) * PROGRESS_MAX).toInt(), true)

        val line = scroll.scrollY + dp(READING_LINE_DP)
        // While the page is still settling at the section it opened at, that is the section being read.
        val reading = resuming ?: sectionStarts.indices.lastOrNull { sectionTop(it) <= line } ?: 0
        if (reading != section) {
            section = reading
            if (!finished) keepPlace()
            fillSideContents()
        }
        if (!finished && resuming == null && range > 0 && !scroll.canScrollVertically(1)) {
            finishEntry()
        }
    }

    private val hasContents: Boolean get() = entry.isGuide && entry.sections.size > 1

    /** Whether the contents stay beside the page, from the width the website has them there. */
    private val contentsBeside: Boolean get() = resources.configuration.screenWidthDp >= CONTENTS_BESIDE_DP

    /** The contents in a sheet, from the button in the top bar. */
    private fun showContents() {
        val sheet = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        val view = LayoutInflater.from(this).inflate(R.layout.sheet_guide_contents, null)
        fillContents(view.findViewById(R.id.contents_list)) { sheet.dismiss() }
        sheet.setContentView(view)
        useAppSurface(sheet)
        sheet.show()
    }

    private fun fillSideContents() {
        if (hasContents && contentsBeside) fillContents(findViewById(R.id.guide_side_list)) {}
    }

    /** The sections, numbered, the one being read marked: a tap scrolls to it, after [onChosen]. */
    private fun fillContents(list: LinearLayout, onChosen: () -> Unit) {
        list.removeAllViews()
        val primary = getColorFromAttr(R.attr.colorPrimary)
        for ((index, part) in entry.sections.withIndex()) {
            val row = LayoutInflater.from(this).inflate(R.layout.item_guide_contents_row, list, false) as MaterialCardView
            val current = index == section
            row.findViewById<TextView>(R.id.contents_number).apply {
                text = (index + 1).toString()
                if (current) {
                    backgroundTintList = ColorStateList.valueOf(primary)
                    setTextColor(getColorFromAttr(R.attr.colorOnPrimary))
                }
            }
            row.findViewById<TextView>(R.id.contents_title).apply {
                text = part.title
                if (current) {
                    setTextColor(primary)
                    setTypeface(typeface, Typeface.BOLD)
                }
            }
            if (current) row.setCardBackgroundColor(getColorFromAttr(R.attr.colorSurfaceVariant))
            row.setOnClickListener {
                onChosen()
                resuming = null
                findViewById<NestedScrollView>(R.id.guide_scroll).smoothScrollTo(0, sectionTop(index))
            }
            list.addView(row)
        }
    }

    /** The picture two fifths of the header, beside the title, where there is room for both; under it otherwise. */
    private fun layOutHeader() {
        val header = findViewById<LinearLayout>(R.id.guide_header)
        val side = if (hasContents && contentsBeside) SIDE_WIDTH_DP else 0
        if (entry.imageUrl == null || resources.configuration.screenWidthDp - side < HEADER_BESIDE_DP) return
        header.orientation = LinearLayout.HORIZONTAL
        header.setPadding(dp(40), dp(40), dp(40), dp(40))
        findViewById<View>(R.id.guide_words).layoutParams =
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 3f)
        findViewById<View>(R.id.guide_hero).layoutParams =
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f).apply { marginStart = dp(32) }
        findViewById<TextView>(R.id.guide_title).setTextSize(TypedValue.COMPLEX_UNIT_SP, WIDE_TITLE_SP)
    }

    /**
     * The picture in the header, as on the website: only the illustration on a guide's cover, whose title the
     * header has as text, and an article's image whole.
     */
    private fun showHero() {
        val hero = findViewById<ImageView>(R.id.guide_hero)
        val url = entry.imageUrl
        hero.visibility = if (url != null) View.VISIBLE else View.GONE
        if (url == null) return
        val picture = Glide.with(this).load(WordPressPosts.thumbnail(url, HERO_WIDTH))
        // The whole cover is needed to find the illustration on it, with pixels that can be read.
        val shown = if (entry.isGuide) {
            picture.override(com.bumptech.glide.request.target.Target.SIZE_ORIGINAL).disallowHardwareConfig().transform(CoverPanelCut())
        } else {
            picture
        }
        shown
            .transition(DrawableTransitionOptions.withCrossFade())
            .listener(object : com.bumptech.glide.request.RequestListener<android.graphics.drawable.Drawable> {
                override fun onLoadFailed(
                    e: com.bumptech.glide.load.engine.GlideException?, model: Any?,
                    target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>, isFirstResource: Boolean
                ): Boolean {
                    hero.visibility = View.GONE
                    return false
                }

                override fun onResourceReady(
                    resource: android.graphics.drawable.Drawable, model: Any,
                    target: com.bumptech.glide.request.target.Target<android.graphics.drawable.Drawable>?,
                    dataSource: com.bumptech.glide.load.DataSource, isFirstResource: Boolean
                ): Boolean = false
            })
            .into(hero)
    }

    /** Bring in the blocks that have come into view, rising as they arrive. */
    private fun revealDue() {
        if (unrevealed.isEmpty()) return
        val scroll = findViewById<NestedScrollView>(R.id.guide_scroll)
        val content = findViewById<View>(R.id.guide_content)
        val bottom = scroll.scrollY + scroll.height
        val due = unrevealed.filter { pageTop(it, content) < bottom || !scroll.canScrollVertically(1) }
        if (due.isEmpty()) return
        unrevealed.removeAll(due)
        LearnMotion.cascade(due, dy = dp(RISE_DP).toFloat())
        due.forEach { onReveal.remove(it)?.invoke() }
    }

    /** Where [view] is on the page, counted from the top of [content]. */
    private fun pageTop(view: View, content: View): Int {
        var top = 0
        var at: View? = view
        while (at != null && at !== content) {
            top += at.top
            at = at.parent as? View
        }
        return top + content.top
    }

    private fun addText(parent: ViewGroup, block: LearnBlock) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_text, parent, false) as TextView
        if (block.html != null) {
            val text = SpannableStringBuilder(HtmlCompat.fromHtml(block.html, HtmlCompat.FROM_HTML_MODE_COMPACT).trimEnd())
            spaceBullets(text, view.currentTextColor)
            view.text = text
            view.movementMethod = LinkMovementMethod.getInstance()
        } else {
            view.text = block.text
        }
        parent.addView(view)
    }

    /** Android's own list bullets leave two pixels before the text, whatever the screen's density. */
    private fun spaceBullets(text: SpannableStringBuilder, color: Int) {
        for (bullet in text.getSpans(0, text.length, BulletSpan::class.java)) {
            val start = text.getSpanStart(bullet)
            val end = text.getSpanEnd(bullet)
            val flags = text.getSpanFlags(bullet)
            text.removeSpan(bullet)
            val spaced = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                BulletSpan(dp(BULLET_GAP_DP), color, dp(BULLET_RADIUS_DP))
            } else {
                BulletSpan(dp(BULLET_GAP_DP), color)
            }
            text.setSpan(spaced, start, end, flags)
        }
    }

    private fun addHeading(parent: ViewGroup, block: LearnBlock) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_heading, parent, false) as TextView
        view.text = block.text
        parent.addView(view)
    }

    private fun addImage(parent: ViewGroup, url: String, caption: String?) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_image, parent, false)
        Glide.with(this)
            .load(url)
            .transition(DrawableTransitionOptions.withCrossFade())
            .into(view.findViewById<ImageView>(R.id.guide_image))
        view.findViewById<TextView>(R.id.guide_image_caption).apply {
            text = caption
            visibility = if (caption != null) View.VISIBLE else View.GONE
        }
        parent.addView(view)
    }

    /**
     * One of the guide's illustrations, drawn as a picture: it scales to any width without blurring, and
     * nothing in it can run (see [com.jlindemann.science.learn.SvgMarkup]). One that cannot be drawn is left out.
     */
    private fun addDrawing(parent: ViewGroup, block: LearnBlock) {
        val markup = block.svg ?: return
        val picture = drawings.getOrPut(markup) { drawingOf(markup) } ?: return
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_drawing, parent, false)
        view.findViewById<ImageView>(R.id.guide_drawing).apply {
            setImageDrawable(picture)
            contentDescription = block.text ?: block.caption
        }
        view.findViewById<TextView>(R.id.guide_drawing_caption).apply {
            text = block.caption
            visibility = if (block.caption != null) View.VISIBLE else View.GONE
        }
        parent.addView(view)
    }

    private fun drawingOf(markup: String): PictureDrawable? = try {
        PictureDrawable(SVG.getFromString(markup).renderToPicture())
    } catch (e: SVGParseException) {
        null
    } catch (e: RuntimeException) {
        null
    }

    /** The questions the guide suggests asking: a tap asks Ask Atomic, which answers each of them. */
    private fun addAsk(parent: ViewGroup, block: LearnBlock) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_ask, parent, false) as LinearLayout
        for (question in block.options.orEmpty()) {
            val button = LayoutInflater.from(this).inflate(R.layout.item_guide_ask_question, view, false) as MaterialButton
            button.text = question
            button.contentDescription = getString(R.string.learn_ask_atomic_question, question)
            button.setOnClickListener { askAtomic(question) }
            view.addView(button)
        }
        parent.addView(view)
    }

    private fun addTable(parent: ViewGroup, block: LearnBlock) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_table, parent, false)
        val table = view.findViewById<TableLayout>(R.id.guide_table)
        block.rows.orEmpty().forEachIndexed { index, cells ->
            table.addView(TableRow(this).apply {
                for (cell in cells) {
                    addView(TextView(this@GuideActivity).apply {
                        text = cell
                        setPadding(dp(4), dp(4), dp(12), dp(4))
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                        setTextColor(getColorFromAttr(R.attr.colorOnSurfaceVariant))
                        if (index == 0) setTypeface(typeface, Typeface.BOLD)
                    })
                }
            })
        }
        parent.addView(view)
    }

    private fun addOrbitals(parent: ViewGroup, block: LearnBlock) {
        val config = block.config.orEmpty()
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_orbitals, parent, false)
        view.findViewById<TextView>(R.id.orbitals_element).text = block.element
        view.findViewById<TextView>(R.id.orbitals_name).text =
            getString(R.string.learn_reader_title, block.name, OrbitalFill.format(config))
        view.findViewById<TextView>(R.id.orbitals_note).text = block.note

        val row = view.findViewById<LinearLayout>(R.id.orbitals_row)
        val electrons = ArrayList<Pair<TextView, Int>>()
        for (subshell in OrbitalFill.parse(config)) {
            val boxes = ArrayList<TextView>()
            row.addView(subshellView(subshell, boxes))
            subshell.fillOrder().mapTo(electrons) { (box, count) -> boxes[box] to count }
        }
        onReveal[view] = { fillOrbitals(electrons) }
        parent.addView(view)
    }

    /** Add the electrons one at a time, in the order the diagram is there to teach. */
    private fun fillOrbitals(electrons: List<Pair<TextView, Int>>) {
        var added = 0
        ValueAnimator.ofInt(0, electrons.size).apply {
            startDelay = ORBITALS_DELAY_MS
            duration = minOf(electrons.size * ELECTRON_MS, MAX_FILL_MS)
            interpolator = null
            addUpdateListener {
                while (added < it.animatedValue as Int) {
                    val (box, count) = electrons[added++]
                    showElectrons(box, count)
                    LearnMotion.bump(box)
                }
            }
            start()
        }
    }

    private fun showElectrons(box: TextView, electrons: Int) {
        val primary = ColorStateList.valueOf(getColorFromAttr(R.attr.colorPrimary))
        val outline = ColorStateList.valueOf(getColorFromAttr(R.attr.colorOutline))
        box.text = when (electrons) {
            2 -> "↑↓"
            1 -> "↑"
            else -> ""
        }
        box.backgroundTintList = if (electrons == 1) primary else outline
        box.setTextColor(if (electrons == 1) primary else ColorStateList.valueOf(getColorFromAttr(R.attr.colorOnSurfaceVariant)))
    }

    /** @param boxes receives the subshell's orbitals, which start empty */
    private fun subshellView(subshell: Subshell, boxes: MutableList<TextView>): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { marginEnd = dp(12) }
        }
        val orbitals = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        repeat(subshell.boxes.size) {
            val box = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply { marginEnd = dp(2) }
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                setBackgroundResource(R.drawable.bg_orbital_box)
            }
            showElectrons(box, 0)
            boxes.add(box)
            orbitals.addView(box)
        }
        column.addView(orbitals)
        column.addView(TextView(this).apply {
            text = subshell.label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(getColorFromAttr(R.attr.colorOnSurfaceVariant))
            setPadding(0, dp(4), 0, 0)
        })
        return column
    }

    private fun addCheck(parent: ViewGroup, block: LearnBlock, number: Int, total: Int) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_check, parent, false)
        view.findViewById<TextView>(R.id.check_position).text = getString(R.string.learn_card_of, number, total)
        view.findViewById<TextView>(R.id.check_question).text = block.question
        val answer = view.findViewById<TextView>(R.id.check_answer)
        answer.text = block.answer
        val actions = view.findViewById<View>(R.id.check_actions)
        view.findViewById<View>(R.id.check_show_btn).setOnClickListener {
            TransitionManager.beginDelayedTransition(parent, LearnMotion.layoutChange())
            answer.visibility = View.VISIBLE
            actions.visibility = View.GONE
        }
        view.findViewById<View>(R.id.check_skip_btn).setOnClickListener {
            TransitionManager.beginDelayedTransition(parent, LearnMotion.layoutChange())
            view.visibility = View.GONE
        }
        parent.addView(view)
    }

    private fun addQuiz(parent: ViewGroup, block: LearnBlock, key: String, number: Int, total: Int) {
        val view = LayoutInflater.from(this).inflate(R.layout.item_guide_quiz, parent, false)
        view.findViewById<TextView>(R.id.quiz_position).text = getString(R.string.learn_question_of, number, total)
        view.findViewById<TextView>(R.id.quiz_question).text = fromHtml(block.question.orEmpty())
        QuizCard(parent, view, block, key)
        parent.addView(view)
    }

    /**
     * One multiple choice question. An option is chosen, then checked. A wrong one leaves the others
     * open to try, without giving away which is right, and the right one ends the question.
     */
    private inner class QuizCard(
        private val parent: ViewGroup,
        private val view: View,
        private val block: LearnBlock,
        private val key: String
    ) {
        private val correct = block.correct ?: 0
        private var chosen = quizAnswers[key]?.get(0) ?: NOTHING_CHOSEN
        private var checked = quizAnswers[key]?.get(1) == 1
        private val rows = ArrayList<MaterialCardView>()
        private val solved get() = checked && chosen == correct

        init {
            val options = view.findViewById<LinearLayout>(R.id.quiz_options)
            block.options.orEmpty().forEachIndexed { index, option ->
                val row = LayoutInflater.from(this@GuideActivity)
                    .inflate(R.layout.item_guide_quiz_option, options, false) as MaterialCardView
                row.findViewById<TextView>(R.id.quiz_option_letter).text = ('A' + index).toString()
                row.findViewById<TextView>(R.id.quiz_option_text).text = fromHtml(option)
                row.setOnClickListener { choose(index) }
                LearnMotion.pressable(row)
                options.addView(row)
                rows.add(row)
            }
            view.findViewById<View>(R.id.quiz_check_btn).setOnClickListener { check() }
            show()
        }

        private fun choose(index: Int) {
            if (index == chosen && !checked) return
            TransitionManager.beginDelayedTransition(parent, LearnMotion.layoutChange())
            chosen = index
            checked = false
            show()
            bumpChosen()
        }

        private fun check() {
            TransitionManager.beginDelayedTransition(parent, LearnMotion.layoutChange())
            checked = true
            show()
            bumpChosen()
        }

        private fun bumpChosen() {
            rows.getOrNull(chosen)?.let { LearnMotion.bump(it.findViewById(R.id.quiz_option_letter)) }
        }

        private fun show() {
            quizAnswers[key] = intArrayOf(chosen, if (checked) 1 else 0)
            rows.forEachIndexed(::showOption)
            view.findViewById<TextView>(R.id.quiz_result).apply {
                visibility = if (checked) View.VISIBLE else View.GONE
                setText(if (solved) R.string.learn_quiz_correct else R.string.learn_quiz_wrong)
            }
            view.findViewById<MaterialButton>(R.id.quiz_check_btn).apply {
                visibility = if (solved) View.GONE else View.VISIBLE
                isEnabled = chosen != NOTHING_CHOSEN && !checked
            }
        }

        private fun showOption(index: Int, row: MaterialCardView) {
            val isChosen = index == chosen
            val isRight = index == correct
            val color = when {
                !isChosen -> getColorFromAttr(R.attr.colorSurfaceVariant)
                !checked -> getColorFromAttr(R.attr.colorPrimary)
                isRight -> ContextCompat.getColor(this@GuideActivity, R.color.green)
                else -> getColorFromAttr(R.attr.colorError)
            }
            val onColor = when {
                !isChosen -> getColorFromAttr(R.attr.colorOnSurfaceVariant)
                !checked -> getColorFromAttr(R.attr.colorOnPrimary)
                isRight -> Color.WHITE
                else -> getColorFromAttr(R.attr.colorOnError)
            }
            row.isEnabled = !solved
            row.strokeWidth = if (isChosen) dp(QUIZ_STROKE_DP) else 0
            row.strokeColor = color
            row.findViewById<TextView>(R.id.quiz_option_letter).apply {
                backgroundTintList = ColorStateList.valueOf(color)
                setTextColor(onColor)
            }
            val showMark = isChosen && checked
            row.findViewById<ImageView>(R.id.quiz_option_mark).apply {
                if (showMark) {
                    setImageResource(if (isRight) R.drawable.ic_check else R.drawable.ic_close)
                    imageTintList = ColorStateList.valueOf(color)
                }
                LearnMotion.pop(this, showMark)
            }
        }
    }

    private fun fromHtml(html: String): CharSequence = HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT).trimEnd()

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_ENTRY_ID = "learn_entry_id"
        private const val CHAT_SCREEN = "guide"
        private const val KEY_SECTION = "guide_section"
        private const val KEY_QUIZ = "guide_quiz"
        private const val KEY_PLACE_KEPT = "guide_place_kept"

        private const val NOTHING_CHOSEN = -1
        private const val QUIZ_STROKE_DP = 2

        /** The progress bar's steps, from the top of the page to its end. */
        private const val PROGRESS_MAX = 1000

        /**
         * How near the top of the window a section's header has to come for it to be the one being read. Near the
         * top rather than the middle, so that a short section scrolled to is not passed over for the one after it,
         * already in view below it.
         */
        private const val READING_LINE_DP = 96

        /** The room left above a section's header when it is scrolled to. */
        private const val SECTION_GAP_DP = 8

        /** The width the header image is asked for, from the site's image service. */
        private const val HERO_WIDTH = 1200

        /** The widths of the website: of the header for the picture beside the title, of the page for the contents. */
        private const val HEADER_BESIDE_DP = 660
        private const val CONTENTS_BESIDE_DP = 1180
        private const val SIDE_WIDTH_DP = 304
        private const val WIDE_TITLE_SP = 40f
        private const val RISE_DP = 16

        private const val ORBITALS_DELAY_MS = 200L
        private const val ELECTRON_MS = 70L
        private const val MAX_FILL_MS = 1200L

        private const val BULLET_GAP_DP = 10
        private const val BULLET_RADIUS_DP = 2
    }
}
