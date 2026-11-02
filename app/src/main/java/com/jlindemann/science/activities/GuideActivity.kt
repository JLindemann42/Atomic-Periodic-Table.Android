package com.jlindemann.science.activities

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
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
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.jlindemann.science.R
import com.jlindemann.science.animations.LearnMotion
import com.jlindemann.science.learn.LearnBlock
import com.jlindemann.science.learn.LearnEntry
import com.jlindemann.science.learn.LearnProgress
import com.jlindemann.science.learn.LearnStore
import com.jlindemann.science.learn.OrbitalFill
import com.jlindemann.science.learn.Subshell
import com.jlindemann.science.preferences.ThemePreference

/** Reads a guide one section at a time, or an article in one go, and remembers where the user is. */
class GuideActivity : BaseActivity() {

    private lateinit var entry: LearnEntry
    private lateinit var progress: LearnProgress
    private var section = 0

    /** The blocks of this section that have not been scrolled to yet, and are hidden until they are. */
    private val unrevealed = mutableListOf<View>()

    /** What a block does once it is seen. */
    private val onReveal = HashMap<View, () -> Unit>()

    /** The side the section's first blocks come in from; afterwards they rise as they are scrolled to. */
    private var arrivalSide = 0

    /** How each multiple choice question stands, by section and position, for as long as this reader is open. */
    private val quizAnswers = HashMap<String, IntArray>()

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

        findViewById<View>(R.id.guide_back_btn).setOnClickListener { finish() }
        findViewById<View>(R.id.guide_previous_btn).setOnClickListener { showSection(section - 1, side = -1) }
        findViewById<View>(R.id.guide_next_btn).setOnClickListener {
            if (section < entry.sections.lastIndex) {
                showSection(section + 1, side = 1)
            } else {
                progress.finish(entry.id)
                finish()
            }
        }

        val kind = getString(if (entry.isGuide) R.string.learn_kind_guide else R.string.learn_kind_article)
        findViewById<TextView>(R.id.guide_top_title).text =
            entry.topic?.let { getString(R.string.learn_reader_title, it, kind) } ?: kind

        findViewById<NestedScrollView>(R.id.guide_scroll).setOnScrollChangeListener(
            NestedScrollView.OnScrollChangeListener { view, _, _, _, _ ->
                // An article is read when its end has been reached. A guide's end is the Finish button,
                // since reaching the bottom of the last section still leaves its quick check to do.
                if (!entry.isGuide && !view.canScrollVertically(1) && !progress.isFinished(entry.id)) {
                    progress.finish(entry.id)
                }
                revealDue()
                showReadingProgress()
            }
        )
        // Images arrive late and quick checks close, both of which move what is in view without a scroll.
        findViewById<View>(R.id.guide_blocks).addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            revealDue()
            showReadingProgress()
        }

        savedInstanceState?.getBundle(KEY_QUIZ)?.let { saved ->
            for (key in saved.keySet()) saved.getIntArray(key)?.let { quizAnswers[key] = it }
        }
        val resumeAt = savedInstanceState?.getInt(KEY_SECTION) ?: progress.section(entry.id)
        showSection(resumeAt.coerceIn(0, entry.sections.lastIndex))
        if (savedInstanceState == null) {
            LearnMotion.enter(findViewById(R.id.guide_footer), dy = dp(FOOTER_SHIFT_DP).toFloat(), delay = FOOTER_DELAY_MS)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_SECTION, section)
        outState.putBundle(KEY_QUIZ, Bundle().apply { quizAnswers.forEach { (key, state) -> putIntArray(key, state) } })
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        findViewById<View>(R.id.guide_top_bar).setPadding(left, top, right, 0)
        findViewById<View>(R.id.guide_footer).setPadding(left + dp(16), dp(8), right + dp(16), bottom + dp(8))
    }

    /**
     * Move to a section, which has already happened as far as the saved place and the footer go. On
     * a second tap in quick succession the first section's end action is dropped, and only the last
     * one is built.
     *
     * @param side 1 on the way forward, -1 on the way back, 0 for the section the reader opens at
     */
    private fun showSection(index: Int, side: Int = 0) {
        section = index
        progress.open(entry.id, index)
        findViewById<LinearProgressIndicator>(R.id.guide_progress).max = entry.sections.size * PROGRESS_PER_SECTION

        val footer = findViewById<ViewGroup>(R.id.guide_footer)
        if (side != 0) TransitionManager.beginDelayedTransition(footer, LearnMotion.layoutChange())
        findViewById<View>(R.id.guide_previous_btn).visibility = if (index > 0) View.VISIBLE else View.GONE
        findViewById<MaterialButton>(R.id.guide_next_btn).text =
            entry.sections.getOrNull(index + 1)?.let { getString(R.string.learn_next, it.title) }
                ?: getString(R.string.learn_finish)

        val content = findViewById<View>(R.id.guide_content)
        content.animate().cancel()
        if (side == 0) {
            buildSection(side)
        } else {
            LearnMotion.leave(content, -side * dp(SECTION_SHIFT_DP).toFloat()) { buildSection(side) }
        }
    }

    private fun buildSection(side: Int) {
        val index = section
        val current = entry.sections[index]
        val count = entry.sections.size
        val content = findViewById<View>(R.id.guide_content)
        content.alpha = 1f
        content.translationX = 0f

        val label = findViewById<TextView>(R.id.guide_section_label).apply {
            visibility = if (count > 1) View.VISIBLE else View.GONE
            text = getString(R.string.learn_section_of, index + 1, count)
        }
        val title = findViewById<TextView>(R.id.guide_section_title)
        title.text = current.title

        val blocks = findViewById<LinearLayout>(R.id.guide_blocks)
        blocks.removeAllViews()
        onReveal.clear()
        val checks = current.blocks.count { it.type == LearnBlock.CHECK }
        var checkNumber = 0
        val quizzes = current.blocks.count { it.type == LearnBlock.QUIZ }
        var quizNumber = 0
        entry.imageUrl?.takeIf { !entry.isGuide }?.let { addImage(blocks, it, null) }
        for ((position, block) in current.blocks.withIndex()) {
            when (block.type) {
                LearnBlock.TEXT -> addText(blocks, block)
                LearnBlock.HEADING -> addHeading(blocks, block)
                LearnBlock.IMAGE -> block.url?.let { addImage(blocks, it, block.caption) }
                LearnBlock.TABLE -> addTable(blocks, block)
                LearnBlock.ORBITALS -> addOrbitals(blocks, block)
                LearnBlock.CHECK -> addCheck(blocks, block, ++checkNumber, checks)
                LearnBlock.QUIZ -> addQuiz(blocks, block, "$index:$position", ++quizNumber, quizzes)
            }
        }
        findViewById<NestedScrollView>(R.id.guide_scroll).scrollTo(0, 0)

        arrivalSide = side
        LearnMotion.cascade(
            listOf(label, title).filter { it.visibility == View.VISIBLE },
            dx = side * dp(SECTION_SHIFT_DP).toFloat(),
            dy = if (side == 0) dp(RISE_DP).toFloat() else 0f
        )
        // Only the layout can tell which of these are in view: revealDue sees to them after it.
        unrevealed.clear()
        unrevealed.addAll(blocks.children)
        unrevealed.forEach(LearnMotion::hide)
    }

    /** Bring in the blocks that have come into view, all of them at the first call for a section. */
    private fun revealDue() {
        if (unrevealed.isEmpty()) return
        val scroll = findViewById<NestedScrollView>(R.id.guide_scroll)
        val blocks = findViewById<View>(R.id.guide_blocks)
        val bottom = scroll.scrollY + scroll.height
        val due = unrevealed.filter { it.top + blocks.top < bottom || !scroll.canScrollVertically(1) }
        if (due.isEmpty()) return
        unrevealed.removeAll(due)

        val first = arrivalSide != NO_ARRIVAL
        LearnMotion.cascade(
            due,
            dx = if (first) arrivalSide * dp(SECTION_SHIFT_DP).toFloat() else 0f,
            dy = if (first && arrivalSide != 0) 0f else dp(RISE_DP).toFloat(),
            first = if (first) HEADER_VIEWS else 0
        )
        arrivalSide = NO_ARRIVAL
        due.forEach { onReveal.remove(it)?.invoke() }
    }

    /** How far through the whole entry the reader is, sections and scrolling together. */
    private fun showReadingProgress() {
        val scroll = findViewById<NestedScrollView>(R.id.guide_scroll)
        val range = scroll.getChildAt(0).height - scroll.height
        val scrolled = if (range > 0) scroll.scrollY.toFloat() / range else 1f
        findViewById<LinearProgressIndicator>(R.id.guide_progress)
            .setProgressCompat(((section + scrolled) * PROGRESS_PER_SECTION).toInt(), true)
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
        private const val KEY_SECTION = "guide_section"
        private const val KEY_QUIZ = "guide_quiz"

        private const val NOTHING_CHOSEN = -1
        private const val QUIZ_STROKE_DP = 2

        private const val PROGRESS_PER_SECTION = 100
        private const val SECTION_SHIFT_DP = 32
        private const val RISE_DP = 16
        private const val FOOTER_SHIFT_DP = 24
        private const val FOOTER_DELAY_MS = 120L

        /** The section's label and title, which come in just ahead of its blocks. */
        private const val HEADER_VIEWS = 2

        /** In place of [arrivalSide], once the section's first blocks are in. */
        private const val NO_ARRIVAL = 2

        private const val ORBITALS_DELAY_MS = 200L
        private const val ELECTRON_MS = 70L
        private const val MAX_FILL_MS = 1200L

        private const val BULLET_GAP_DP = 10
        private const val BULLET_RADIUS_DP = 2
    }
}
