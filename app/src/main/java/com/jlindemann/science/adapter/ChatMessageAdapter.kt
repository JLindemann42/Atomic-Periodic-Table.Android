package com.jlindemann.science.adapter

import android.animation.ValueAnimator
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.SystemClock
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.BulletSpan
import android.text.style.ForegroundColorSpan
import android.text.style.LeadingMarginSpan
import android.text.style.QuoteSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.widget.LinearLayout
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.jlindemann.science.ai.chat.QuizVerdict
import com.jlindemann.science.ai.chat.QuizView
import com.jlindemann.science.ai.chat.RichReplyCodec
import com.jlindemann.science.ai.data.DeepLinkTarget
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.jlindemann.science.R
import com.jlindemann.science.ai.cards.ChatCardCodec
import com.jlindemann.science.ai.cards.ChatCardKind
import com.jlindemann.science.ai.compose.ChatAction
import com.jlindemann.science.ai.compose.ChatActionCodec
import com.jlindemann.science.model.ChatMessage
import com.jlindemann.science.utils.AnalyticsEvent
import com.jlindemann.science.utils.AnalyticsHelper
import com.jlindemann.science.utils.AnalyticsParam
import com.jlindemann.science.views.ProCardGate

class ChatMessageAdapter(
    private val messages: List<ChatMessage>,
    /**
     * Invoked when the user taps a source chip. Defaulted so existing call sites, which do not
     * offer navigation, continue to compile and simply render no chips.
     */
    private val onAction: ((ChatAction) -> Unit)? = null,
    /**
     * Fills a visual card. Defaulted to null so a host that does not supply one renders text only,
     * which is what happens before the agent has finished loading.
     */
    private val cardBinder: ChatCardBinder? = null,
    /**
     * Whether the viewer has PRO+, which is what the visual cards require. PRO alone is not enough:
     * the answer's *text* follows the app's ordinary paywall, but the card that illustrates it is a
     * PRO+ feature in its own right, whatever tier the underlying field sits behind.
     *
     * Read on every bind rather than captured once, so a purchase takes effect the moment the list
     * rebinds instead of needing the chat reopened.
     */
    private val isProPlusUser: () -> Boolean = { true },
    /** Sends the user to the PRO page. Null renders the lock without a button. */
    private val onUpgrade: (() -> Unit)? = null,
    /**
     * Shares an answer as an image (roadmap 2.10), with the answer as shown and its card when the
     * card may be shared: null for none, and for a locked one. Null hides the share button.
     */
    private val onShare: ((message: ChatMessage, shown: CharSequence, card: View?) -> Unit)? = null,
    /** Sends a tapped quiz answer as the user's reply. Null leaves the answer buttons disabled. */
    private val onQuizPick: ((String) -> Unit)? = null
) : RecyclerView.Adapter<ChatMessageAdapter.ChatViewHolder>() {

    /** Answers tapped in a quiz card, by message, so the colours survive a rebind. */
    private val quizPicks = HashMap<String, String>()

    /** When each quiz card was first shown, to ignore a tap that arrives with it. */
    private val quizShownAt = HashMap<String, Long>()

    /**
     * Messages whose entrance animation has already played.
     *
     * Without this, scrolling back up replays the slide-in for every row that comes into view, which
     * reads as the conversation re-arriving.
     */
    private val animated = HashSet<String>()

    /**
     * Messages whose locked card has already been reported.
     *
     * `bindCard` runs on every rebind and every scroll pass, so without this the paywall impression
     * would be counted once per time the row crossed the viewport rather than once per answer.
     */
    private val lockedCardReported = HashSet<String>()

    inner class ChatViewHolder(
        itemView: View,
        private val cardKind: ChatCardKind?,
        private val cardView: View?
    ) : RecyclerView.ViewHolder(itemView) {
        private val userContainer: CardView = itemView.findViewById(R.id.userMessageContainer)
        private val aiRoot: View = itemView.findViewById(R.id.aiMessageRoot)
        private val userMessageText: TextView = itemView.findViewById(R.id.userMessageText)
        private val aiMessageText: TextView = itemView.findViewById(R.id.aiMessageText)
        private val aiMascotIcon: android.widget.ImageView = itemView.findViewById(R.id.aiMascotIcon)
        private val aiGlow: View = itemView.findViewById(R.id.aiMessageGlow)
        private val aiActions: ChipGroup = itemView.findViewById(R.id.aiMessageActions)
        private val shareButton: View = itemView.findViewById(R.id.aiShareButton)
        private val cardContainer: FrameLayout = itemView.findViewById(R.id.aiMessageCardContainer)
        private val cardHost: FrameLayout = itemView.findViewById(R.id.aiMessageCardHost)
        private val proOverlay: View = itemView.findViewById(R.id.aiCardProOverlay)
        private val proScrim: View = itemView.findViewById(R.id.aiCardProScrim)
        private val quizVerdict: TextView = itemView.findViewById(R.id.aiQuizVerdict)
        private val quizCard: View = itemView.findViewById(R.id.aiQuizCard)
        private val quizProgressLabel: TextView = itemView.findViewById(R.id.aiQuizProgressLabel)
        private val quizXp: TextView = itemView.findViewById(R.id.aiQuizXp)
        private val quizProgress: LinearProgressIndicator = itemView.findViewById(R.id.aiQuizProgress)
        private val quizAsk: View = itemView.findViewById(R.id.aiQuizAsk)
        private val quizQuestion: TextView = itemView.findViewById(R.id.aiQuizQuestion)
        private val quizOptions: LinearLayout = itemView.findViewById(R.id.aiQuizOptions)
        private val quizSummary: View = itemView.findViewById(R.id.aiQuizSummary)
        private val quizRing: CircularProgressIndicator = itemView.findViewById(R.id.aiQuizRing)
        private val quizScore: TextView = itemView.findViewById(R.id.aiQuizScore)
        private val quizResultTitle: TextView = itemView.findViewById(R.id.aiQuizResultTitle)
        private val quizResultXp: TextView = itemView.findViewById(R.id.aiQuizResultXp)
        private val tileRoot: View = itemView.findViewById(R.id.aiElementTile)
        private val tileSquare: View = itemView.findViewById(R.id.aiTileSquare)
        private val tileNumber: TextView = itemView.findViewById(R.id.aiTileNumber)
        private val tileSymbol: TextView = itemView.findViewById(R.id.aiTileSymbol)
        private val tileName: TextView = itemView.findViewById(R.id.aiTileName)
        private val tileSeries: TextView = itemView.findViewById(R.id.aiTileSeries)
        private val tileFacts: TextView = itemView.findViewById(R.id.aiTileFacts)

        // Held so they can be cancelled. Previously both ran forever on a view that was then
        // recycled onto a different message, so a long conversation accumulated animators that
        // nothing ever stopped.
        private var glowAnimator: ValueAnimator? = null
        private var mascotAnimator: ValueAnimator? = null

        fun bind(message: ChatMessage) {
            if (message.isFromUser) {
                userContainer.visibility = View.VISIBLE
                aiRoot.visibility = View.GONE
                aiMascotIcon.visibility = View.GONE
                userMessageText.text = formatMarkdown(message.text)
                return
            }

            userContainer.visibility = View.GONE
            aiRoot.visibility = View.VISIBLE
            aiMascotIcon.visibility = View.VISIBLE
            val quiz = RichReplyCodec.decodeQuiz(message.quiz)
            // With a quiz card the question, its answers and the verdict are drawn; the text keeps
            // only what is said before them.
            val shown = if (quiz != null) quiz.lead else message.text
            aiMessageText.text = formatMarkdown(shown)
            aiMessageText.visibility = if (shown.isBlank()) View.GONE else View.VISIBLE
            bindQuiz(message, quiz)
            bindTile(message)
            bindActions(message)
            val shareableCard = bindCard(message)
            // Only an answer to a question: the greeting has nothing to share.
            val answersAQuestion = messages.getOrNull(bindingAdapterPosition - 1)?.isFromUser == true
            shareButton.visibility = if (onShare != null && answersAQuestion) View.VISIBLE else View.GONE
            shareButton.setOnClickListener {
                val text = if (quiz != null) formatMarkdown(message.text) else aiMessageText.text
                onShare?.invoke(message, text, if (shareableCard) cardHost else null)
            }

            if (animated.add(message.id)) animateEntrance(aiRoot, aiMascotIcon)
            startGlowAnimation(aiGlow)
            startMascotAnimation(aiMascotIcon)
        }

        /**
         * Fill the card this holder was created for.
         *
         * The view type already guarantees the inflated card matches the message's kind, so there is
         * no "hide the other seven" branch here — RecyclerView pools per view type.
         *
         * @return whether a card is shown unlocked, and so may be shared
         */
        private fun bindCard(message: ChatMessage): Boolean {
            val card = cardKind?.let { ChatCardCodec.decode(message.cards) }
            val view = cardView
            val bound = card != null && view != null && cardBinder?.bind(view, card) == true
            cardContainer.visibility = if (bound) View.VISIBLE else View.GONE
            if (!bound) {
                proOverlay.visibility = View.GONE
                ProCardGate.apply(view, locked = false)
                return false
            }

            // The card is bound either way and only obscured, so unlocking is a one-frame change
            // with no re-bind. The answer's text is never gated — only the visual is.
            val locked = !isProPlusUser()
            ProCardGate.apply(view, locked)
            proOverlay.visibility = if (locked) View.VISIBLE else View.GONE
            if (locked) {
                if (lockedCardReported.add(message.id)) {
                    AnalyticsHelper.logEvent(
                        itemView.context,
                        AnalyticsEvent.AI_CARD_LOCKED,
                        AnalyticsParam.CARD_KIND to card.kind.name
                    )
                }
                proScrim.visibility = if (ProCardGate.needsScrim()) View.VISIBLE else View.GONE
                proScrim.alpha = ProCardGate.SCRIM_ALPHA
                // Swallow taps on the card itself so a locked visual cannot be interacted with.
                proOverlay.setOnClickListener { onUpgrade?.invoke() }
                itemView.findViewById<View>(R.id.aiCardProButton)?.apply {
                    visibility = if (onUpgrade == null) View.GONE else View.VISIBLE
                    setOnClickListener { onUpgrade?.invoke() }
                }
            }
            return !locked
        }

        /** Render the answer's sources as tappable chips, or hide the group when there are none. */
        private fun bindActions(message: ChatMessage) {
            aiActions.removeAllViews()
            val actions = if (onAction == null) emptyList() else ChatActionCodec.decode(message.actions)
            if (actions.isEmpty()) {
                aiActions.visibility = View.GONE
                return
            }
            aiActions.visibility = View.VISIBLE
            val context = aiActions.context
            for (action in actions) {
                val chip = Chip(context).apply {
                    text = action.label
                    isCheckable = false
                    isClickable = true
                    textSize = 12f
                    chipBackgroundColor = null
                    setChipBackgroundColorResource(android.R.color.transparent)
                    chipStrokeWidth = 1f
                    setEnsureMinTouchTargetSize(false)
                    setOnClickListener { onAction?.invoke(action) }
                }
                aiActions.addView(chip)
            }
        }

        /** Stop everything this row owns before it is reused for a different message. */
        fun release() {
            glowAnimator?.cancel(); glowAnimator = null
            mascotAnimator?.cancel(); mascotAnimator = null
            aiGlow.animate().cancel()
            aiMascotIcon.animate().cancel()
            aiRoot.animate().cancel()
            aiRoot.alpha = 1f
            aiRoot.translationX = 0f
            aiMascotIcon.apply { alpha = 1f; scaleX = 1f; scaleY = 1f; rotation = 0f }
            cardBinder?.unbind(cardView)
            // Clear the blur before the row is reused; a pooled view would otherwise carry it onto
            // an unlocked card.
            ProCardGate.apply(cardView, locked = false)
        }

        // ---- Quiz card ---------------------------------------------------------------------

        /** The verdict pill, the question with its answer buttons, or the score at the end. */
        private fun bindQuiz(message: ChatMessage, quiz: QuizView?) {
            if (quiz == null) {
                quizVerdict.visibility = View.GONE
                quizCard.visibility = View.GONE
                return
            }
            val context = itemView.context

            // The verdict on the previous pick.
            val verdict = quiz.verdict
            if (verdict != null && !quiz.verdictText.isNullOrBlank()) {
                val colour = if (verdict == QuizVerdict.RIGHT) RIGHT_COLOUR else WRONG_COLOUR
                quizVerdict.visibility = View.VISIBLE
                quizVerdict.text = formatMarkdown(quiz.verdictText)
                quizVerdict.setTextColor(colour)
                quizVerdict.background = pill(withAlpha(colour, 0x2E), dp(18f))
            } else {
                quizVerdict.visibility = View.GONE
            }

            if (!quiz.asking && !quiz.finished) {
                quizCard.visibility = View.GONE
                return
            }
            quizCard.visibility = View.VISIBLE
            val total = quiz.total.coerceAtLeast(1)
            val tertiary = MaterialColors.getColor(quizXp, com.google.android.material.R.attr.colorTertiaryContainer)
            quizXp.text = "⚡ ${quiz.xp} XP"
            quizXp.background = pill(tertiary, dp(12f))
            val done = if (quiz.finished) quiz.answered else quiz.index
            quizProgress.setProgressCompat(done * 100 / total, false)

            if (quiz.finished) {
                quizProgressLabel.text = context.getString(R.string.ai_quiz_card_progress, quiz.answered, quiz.total)
                quizAsk.visibility = View.GONE
                quizSummary.visibility = View.VISIBLE
                val answered = quiz.answered.coerceAtLeast(1)
                val ratio = quiz.correct.toFloat() / answered
                quizScore.text = "${quiz.correct}/${quiz.answered}"
                quizRing.setIndicatorColor(if (ratio >= 0.5f) RIGHT_COLOUR else WRONG_COLOUR)
                quizRing.setProgressCompat((ratio * 100).toInt(), animated.contains(message.id + RING))
                animated.add(message.id + RING)
                quizResultTitle.text = context.getString(
                    when {
                        quiz.answered > 0 && quiz.correct == quiz.answered -> R.string.ai_quiz_result_perfect
                        ratio >= 0.6f -> R.string.ai_quiz_result_great
                        else -> R.string.ai_quiz_result_keep
                    }
                )
                quizResultXp.text = context.getString(R.string.ai_quiz_card_xp_earned, quiz.xp)
                quizResultXp.background = pill(tertiary, dp(12f))
                return
            }

            quizSummary.visibility = View.GONE
            quizAsk.visibility = View.VISIBLE
            quizProgressLabel.text = context.getString(R.string.ai_quiz_card_progress, quiz.index + 1, quiz.total)
            quizQuestion.text = formatMarkdown(quiz.question.orEmpty())
            bindOptions(message, quiz)
        }

        /**
         * One button per answer. Once picked — tapped here, or typed as the next message — the right
         * answer turns green, a wrong pick red, and the rest fade; only the newest question is live.
         */
        private fun bindOptions(message: ChatMessage, quiz: QuizView) {
            quizOptions.removeAllViews()
            val position = bindingAdapterPosition
            val next = messages.getOrNull(position + 1)
            val pick = quizPicks[message.id] ?: next?.takeIf { it.isFromUser }?.text?.let { reply ->
                quiz.options.firstOrNull { it.equals(reply.trim(), ignoreCase = true) } ?: reply
            }
            val live = pick == null && onQuizPick != null && position == messages.size - 1
            val buttons = quiz.options.map { option ->
                MaterialButton(
                    itemView.context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle
                ).apply {
                    text = option
                    isAllCaps = false
                    textSize = 14f
                    insetTop = 0
                    insetBottom = 0
                    minHeight = dp(46f).toInt()
                    cornerRadius = dp(14f).toInt()
                    setTextColor(MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = dp(8f).toInt() }
                    isEnabled = live
                }
            }
            buttons.forEach { quizOptions.addView(it) }
            if (pick != null) {
                markAnswered(buttons, quiz, pick)
                return
            }
            val shownAt = quizShownAt.getOrPut(message.id) { SystemClock.uptimeMillis() }
            buttons.forEach { button ->
                button.setOnClickListener {
                    val chosen = button.text.toString()
                    if (quizPicks.containsKey(message.id)) return@setOnClickListener
                    // Only the newest question takes an answer. A tap that lands as the card appears
                    // was meant for the card it replaced, which sat in the same spot: acting on it
                    // answered the next question too, and the one after, with the same button.
                    if (messages.lastOrNull()?.id != message.id) return@setOnClickListener
                    if (SystemClock.uptimeMillis() - shownAt < QUIZ_TAP_GUARD_MS) return@setOnClickListener
                    quizPicks[message.id] = chosen
                    markAnswered(buttons, quiz, chosen)
                    button.animate().scaleX(1.04f).scaleY(1.04f).setDuration(120).withEndAction {
                        button.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                    }.start()
                    onQuizPick?.invoke(chosen)
                }
            }
        }

        private fun markAnswered(buttons: List<MaterialButton>, quiz: QuizView, pick: String) {
            for (button in buttons) {
                val option = button.text.toString()
                button.isEnabled = false
                when {
                    option == quiz.answer -> style(button, RIGHT_COLOUR, "✓  ")
                    option.equals(pick, ignoreCase = true) -> style(button, WRONG_COLOUR, "✗  ")
                    else -> button.alpha = 0.45f
                }
            }
        }

        /** Colour an answered button. Disabled buttons fade their colours, so they are set explicitly. */
        private fun style(button: MaterialButton, colour: Int, mark: String) {
            button.alpha = 1f
            button.text = mark + button.text
            button.strokeColor = ColorStateList.valueOf(colour)
            button.strokeWidth = dp(2f).toInt()
            button.backgroundTintList = ColorStateList.valueOf(withAlpha(colour, 0x2E))
            button.setTextColor(colour)
            button.typeface = Typeface.DEFAULT_BOLD
        }

        // ---- Element tile --------------------------------------------------------------------

        /** The overview's element as a periodic-table tile in its series colour; tapping opens it. */
        private fun bindTile(message: ChatMessage) {
            val tile = RichReplyCodec.decodeTile(message.tile)
            if (tile == null) {
                tileRoot.visibility = View.GONE
                return
            }
            val context = itemView.context
            val colour = ContextCompat.getColor(context, seriesColour(tile.series))
            tileRoot.visibility = View.VISIBLE
            tileSquare.background = pill(colour, dp(14f))
            tileNumber.text = tile.atomicNumber.toString()
            tileSymbol.text = tile.symbol
            tileName.text = tile.name
            tileSeries.text = tile.seriesLabel
            tileSeries.visibility = if (tile.seriesLabel.isBlank()) View.GONE else View.VISIBLE
            tileSeries.background = pill(colour, dp(10f))
            tileFacts.text = tile.facts.joinToString(" · ")
            tileFacts.visibility = if (tile.facts.isEmpty()) View.GONE else View.VISIBLE
            tileRoot.background = pill(
                MaterialColors.getColor(tileRoot, com.google.android.material.R.attr.colorSurfaceContainerHigh),
                dp(18f)
            )
            tileRoot.setOnClickListener {
                onAction?.invoke(ChatAction(tile.name, DeepLinkTarget.ELEMENT_INFO, mapOf("key" to tile.key)))
            }
            tileRoot.isClickable = onAction != null
        }

        private fun seriesColour(series: String): Int = when (series) {
            "ALKALI_METAL" -> R.color.alkali_metals
            "ALKALINE_EARTH_METAL" -> R.color.alkaline
            "TRANSITION_METAL" -> R.color.transition_metals
            "POST_TRANSITION_METAL" -> R.color.post_transition_metals
            "METALLOID" -> R.color.metalloids
            "REACTIVE_NONMETAL", "OTHER_NONMETAL", "HALOGEN" -> R.color.non_metals
            "NOBLE_GAS" -> R.color.noble_gas
            "LANTHANOID" -> R.color.lanthanoids
            "ACTINIDE" -> R.color.actinoids
            else -> R.color.post_transition_metals
        }

        private fun dp(v: Float): Float = v * itemView.resources.displayMetrics.density

        private fun pill(colour: Int, radius: Float) = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radius
            setColor(colour)
        }

        private fun withAlpha(colour: Int, alpha: Int): Int = (colour and 0x00FFFFFF) or (alpha shl 24)

        // ---- Text ----------------------------------------------------------------------------

        /**
         * The answer's light markdown, drawn as the web panel draws it and a little more: `###` and
         * `##` headings in the accent colour, `•`/`-` bullet lists with a hanging indent, `1.`
         * numbered lists, a `💡` tip as a quote bar, and **bold**, *italic* and `code` inline.
         */
        private fun formatMarkdown(text: String): CharSequence {
            val builder = SpannableStringBuilder()
            val lines = text.split("\n")
            val accent = MaterialColors.getColor(aiMessageText, androidx.appcompat.R.attr.colorPrimary)
            val gap = dp(10f).toInt()

            for (i in lines.indices) {
                val line = lines[i]
                val trimmed = line.trimStart()
                val start = builder.length
                val heading = HEADING.find(trimmed)
                val bullet = BULLET.find(trimmed)
                val numbered = NUMBERED.find(trimmed)
                when {
                    heading != null -> {
                        appendInline(builder, trimmed.substring(heading.range.last + 1).trim())
                        val end = builder.length
                        builder.setSpan(StyleSpan(Typeface.BOLD), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        builder.setSpan(RelativeSizeSpan(1.15f), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        builder.setSpan(ForegroundColorSpan(accent), start, end, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    bullet != null -> {
                        appendInline(builder, trimmed.substring(bullet.range.last + 1))
                        val span = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            BulletSpan(gap, accent, dp(3f).toInt())
                        } else {
                            BulletSpan(gap, accent)
                        }
                        builder.setSpan(span, start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    numbered != null -> {
                        val number = numbered.groupValues[1] + ". "
                        builder.append(number)
                        builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        builder.setSpan(ForegroundColorSpan(accent), start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        appendInline(builder, trimmed.substring(numbered.range.last + 1))
                        builder.setSpan(
                            LeadingMarginSpan.Standard(0, dp(18f).toInt()), start, builder.length,
                            Spannable.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                    trimmed.startsWith("💡") -> {
                        appendInline(builder, trimmed)
                        val span = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            QuoteSpan(accent, dp(3f).toInt(), gap)
                        } else {
                            QuoteSpan(accent)
                        }
                        builder.setSpan(span, start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                        builder.setSpan(StyleSpan(Typeface.ITALIC), start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    else -> appendInline(builder, line)
                }

                if (i < lines.size - 1) builder.append("\n")
            }
            return builder
        }

        /** **bold**, *italic* and `code` within one line. */
        private fun appendInline(builder: SpannableStringBuilder, text: String) {
            var lastIdx = 0
            INLINE.findAll(text).forEach { match ->
                builder.append(text.substring(lastIdx, match.range.first))
                val start = builder.length
                val (bold, code, italic) = match.destructured
                when {
                    bold.isNotEmpty() -> {
                        builder.append(bold)
                        builder.setSpan(StyleSpan(Typeface.BOLD), start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    code.isNotEmpty() -> {
                        builder.append(code)
                        builder.setSpan(TypefaceSpan("monospace"), start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                    else -> {
                        builder.append(italic)
                        builder.setSpan(StyleSpan(Typeface.ITALIC), start, builder.length, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
                    }
                }
                lastIdx = match.range.last + 1
            }
            if (lastIdx < text.length) builder.append(text.substring(lastIdx))
        }

        private fun animateEntrance(root: View, mascot: View) {
            root.alpha = 0f
            root.translationX = -50f
            root.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(400)
                .setInterpolator(android.view.animation.DecelerateInterpolator())
                .start()

            mascot.alpha = 0f
            mascot.scaleX = 0f
            mascot.scaleY = 0f
            mascot.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(500)
                .setInterpolator(android.view.animation.OvershootInterpolator())
                .start()
        }

        private fun startGlowAnimation(view: View) {
            glowAnimator?.cancel()
            glowAnimator = ValueAnimator.ofFloat(0.1f, 1.0f).apply {
                duration = 1000
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { anim ->
                    val value = anim.animatedValue as Float
                    view.alpha = value
                    val scale = 1.0f + (value * 0.2f)
                    view.scaleX = scale
                    view.scaleY = scale
                }
                start()
            }
        }

        /**
         * The mascot's idle sway.
         *
         * A single reversing animator rather than the previous self-re-entrant `withEndAction`
         * chain, which had no handle to cancel and so kept rescheduling itself for the lifetime of
         * the process.
         */
        private fun startMascotAnimation(view: View) {
            mascotAnimator?.cancel()
            mascotAnimator = ValueAnimator.ofFloat(-15f, 15f).apply {
                duration = 1000
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                addUpdateListener { anim ->
                    val value = anim.animatedValue as Float
                    view.rotation = value
                    val scale = 1.0f + (kotlin.math.abs(value) / 15f) * 0.1f
                    view.scaleX = scale
                    view.scaleY = scale
                }
                start()
            }
        }
    }

    /**
     * User rows, plain AI rows and one type per card kind.
     *
     * Encoding the kind in the view type is what lets the card be inflated once, when the holder is
     * created, instead of on every bind while scrolling. RecyclerView pools per type, so a holder
     * always receives a message whose card matches what it inflated.
     */
    override fun getItemViewType(position: Int): Int {
        val message = messages[position]
        if (message.isFromUser) return TYPE_USER
        val kind = ChatCardCodec.kindOf(message.cards) ?: return TYPE_AI_PLAIN
        return TYPE_AI_CARD_BASE + kind.ordinal
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ChatViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        val view = inflater.inflate(R.layout.item_chat_message, parent, false)
        val kind = kindForViewType(viewType)
        val cardView = kind?.let { layoutFor(it) }?.let { layout ->
            inflater.inflate(layout, view.findViewById<FrameLayout>(R.id.aiMessageCardHost), true)
        }
        return ChatViewHolder(view, kind, cardView)
    }

    override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
        holder.bind(messages[position])
    }

    override fun onViewRecycled(holder: ChatViewHolder) {
        super.onViewRecycled(holder)
        holder.release()
    }

    override fun getItemCount() = messages.size

    private fun kindForViewType(viewType: Int): ChatCardKind? {
        if (viewType < TYPE_AI_CARD_BASE) return null
        return ChatCardKind.values().getOrNull(viewType - TYPE_AI_CARD_BASE)
    }

    private fun layoutFor(kind: ChatCardKind): Int = when (kind) {
        ChatCardKind.ELECTRON_SHELL -> R.layout.card_ai_electron_shell
        ChatCardKind.CRYSTAL_STRUCTURE -> R.layout.card_ai_crystal_structure
        ChatCardKind.EMISSION_SPECTRUM -> R.layout.card_ai_emission_spectrum
        ChatCardKind.POISSON_BAND -> R.layout.card_ai_poisson_band
        ChatCardKind.NFPA_DIAMOND -> R.layout.card_ai_nfpa_diamond
        ChatCardKind.IONIZATION_SERIES -> R.layout.card_ai_ionization_series
        ChatCardKind.ISOTOPE_DECAY -> R.layout.card_ai_isotope_decay
        ChatCardKind.ABUNDANCE -> R.layout.card_ai_abundance
        ChatCardKind.TREND_LINE -> R.layout.card_ai_trend_line
        ChatCardKind.HEAT_MAP -> R.layout.card_ai_heat_map
    }

    private companion object {
        const val TYPE_USER = 0
        const val TYPE_AI_PLAIN = 1
        const val TYPE_AI_CARD_BASE = 2

        /** Right and wrong in a quiz: readable on both the light and the dark surface. */
        const val RIGHT_COLOUR = 0xFF2E9E4F.toInt()
        const val WRONG_COLOUR = 0xFFD64545.toInt()

        /** How long a new quiz card ignores taps, so one tap cannot answer two questions. */
        const val QUIZ_TAP_GUARD_MS = 600L

        /** Suffix in [animated] for a score ring whose fill has already been animated. */
        const val RING = "#ring"

        val HEADING = Regex("^#{2,3}\\s+")
        val BULLET = Regex("^[•\\-*]\\s+")
        val NUMBERED = Regex("^(\\d{1,2})[.)]\\s+")
        val INLINE = Regex("\\*\\*(.+?)\\*\\*|`([^`]+)`|(?<![*\\w])\\*(?![\\s*])([^*]+?)\\*(?![*\\w])")
    }
}
