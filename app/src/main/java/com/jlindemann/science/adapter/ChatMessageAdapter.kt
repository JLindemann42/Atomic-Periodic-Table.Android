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
import com.google.android.material.card.MaterialCardView
import com.google.android.material.color.MaterialColors
import com.google.android.material.progressindicator.CircularProgressIndicator
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.jlindemann.science.ai.chat.ElementTile
import com.jlindemann.science.ai.chat.QuizVerdict
import com.jlindemann.science.ai.chat.QuizView
import com.jlindemann.science.ai.chat.RichReplyCodec
import com.jlindemann.science.ai.data.DeepLinkTarget
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.TextView
import androidx.cardview.widget.CardView
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.chip.ChipGroup
import com.jlindemann.science.R
import com.jlindemann.science.ai.cards.AnswerLayout
import com.jlindemann.science.ai.cards.ChatCard
import com.jlindemann.science.ai.cards.ChatCardCodec
import com.jlindemann.science.ai.cards.ChatCardKind
import com.jlindemann.science.ai.data.FormulaText
import com.jlindemann.science.ai.compose.ChatAction
import com.jlindemann.science.ai.compose.ChatActionCodec
import com.jlindemann.science.model.ChatMessage
import com.jlindemann.science.utils.AnalyticsEvent
import com.jlindemann.science.utils.AnalyticsHelper
import com.jlindemann.science.utils.AnalyticsParam
import com.jlindemann.science.utils.SharedPiece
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
     * Shares an answer as an image (roadmap 2.10), with the answer as shown and those of its cards
     * that may be shared: not a locked one. Null hides the share button.
     */
    private val onShare: ((message: ChatMessage, shown: List<SharedPiece>) -> Unit)? = null,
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
        private val pieces: LinearLayout = itemView.findViewById(R.id.aiAnswerPieces)
        private val cardContainer: MaterialCardView = itemView.findViewById(R.id.aiMessageCardContainer)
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

        /** The drawings in [pieces], to let go of when the row is reused. */
        private val drawings = ArrayList<View>()

        /**
         * What the quiz, the element tile and the drawings lie on: the panel's surface with a little
         * of the accent, so it follows the user's palette in light and in dark. The theme's own
         * container colours are a flat grey, or missing before Android 12.
         */
        private val cardColour: Int = MaterialColors.layer(
            MaterialColors.getColor(itemView, com.google.android.material.R.attr.colorSurface),
            MaterialColors.getColor(itemView, androidx.appcompat.R.attr.colorPrimary),
            CARD_TINT
        )

        init {
            (quizCard as MaterialCardView).setCardBackgroundColor(cardColour)
        }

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
            val several = isLaidOut(message)
            clearPieces()
            pieces.visibility = if (several) View.VISIBLE else View.GONE
            aiMessageText.text = if (several) "" else formatAnswer(shown)
            aiMessageText.visibility = if (several || shown.isBlank()) View.GONE else View.VISIBLE
            bindQuiz(message, quiz)
            val tile = if (several) null else RichReplyCodec.decodeTile(message.tile)
            tileRoot.visibility = if (tile == null) View.GONE else View.VISIBLE
            tile?.let { bindTile(tileRoot, it) }
            val shareable = if (several) {
                cardContainer.visibility = View.GONE
                bindPieces(message)
            } else {
                val card = cardKind?.let { ChatCardCodec.decode(message.cards) }
                val drawn = card != null && cardView != null && bindCard(cardContainer, cardView, card, message)
                cardContainer.visibility = if (drawn) View.VISIBLE else View.GONE
                listOf(SharedPiece(aiMessageText.text, if (drawn && isProPlusUser()) listOf(cardContainer) else emptyList()))
            }
            // Only an answer to a question: the greeting has nothing to share.
            val answersAQuestion = messages.getOrNull(bindingAdapterPosition - 1)?.isFromUser == true
            // And not a quiz: its picture would give the answers away without the buttons.
            bindActions(message, shareable = onShare != null && answersAQuestion && quiz == null)
            shareButton.setOnClickListener {
                onShare?.invoke(message, shareable)
            }

            if (animated.add(message.id)) animateEntrance(aiRoot, aiMascotIcon)
            startGlowAnimation(aiGlow)
            startMascotAnimation(aiMascotIcon)
        }

        /**
         * An answer with several visuals, in the order it is read (see [AnswerLayout]): its text cut
         * where they stand, with the tiles and the cards in those places. Several cards in one place
         * are a row that scrolls sideways.
         */
        private fun bindPieces(message: ChatMessage): List<SharedPiece> {
            val inflater = LayoutInflater.from(itemView.context)
            val unlocked = isProPlusUser()
            var upsell = true
            return AnswerLayout.layOut(
                message.text, ChatCardCodec.decodeAll(message.cards), RichReplyCodec.decodeTiles(message.tile)
            ).map { piece ->
                var text: CharSequence = ""
                if (piece.text.isNotEmpty()) {
                    val view = inflater.inflate(R.layout.chat_answer_text, pieces, false) as TextView
                    text = formatAnswer(piece.text)
                    view.text = text
                    pieces.addView(view)
                }
                for (tile in piece.tiles) {
                    val view = inflater.inflate(R.layout.chat_answer_tile, pieces, false)
                    bindTile(view, tile)
                    view.visibility = View.VISIBLE
                    pieces.addView(view)
                }
                val cards = piece.cards.mapNotNull { card ->
                    val container = inflater.inflate(R.layout.chat_answer_card, pieces, false) as MaterialCardView
                    val drawing = inflater.inflate(layoutFor(card.kind), container.findViewById<FrameLayout>(R.id.aiMessageCardHost), true)
                    if (!bindCard(container, drawing, card, message, upsell)) return@mapNotNull null
                    upsell = false
                    drawings.add(drawing)
                    container.visibility = View.VISIBLE
                    container
                }
                if (cards.size == 1) {
                    (cards[0].layoutParams as ViewGroup.MarginLayoutParams).width = cardContainer.layoutParams.width
                    pieces.addView(cards[0])
                } else if (cards.isNotEmpty()) {
                    pieces.addView(rowOf(cards))
                }
                SharedPiece(text, if (unlocked) cards else emptyList())
            }
        }

        /** Cards side by side, sharing the width while they fit and scrolling when they do not. */
        private fun rowOf(cards: List<MaterialCardView>): View {
            val room = cardContainer.layoutParams.width
            val gap = dp(8f).toInt()
            val shared = (room - gap * (cards.size - 1)) / cards.size
            // The next card shows that there is more.
            val width = maxOf(shared, minOf(dp(ROW_CARD_DP).toInt(), (room * ROW_CARD_SHARE).toInt()))
            val row = LinearLayout(itemView.context)
            for ((i, card) in cards.withIndex()) {
                row.addView(card, LinearLayout.LayoutParams(width, LinearLayout.LayoutParams.MATCH_PARENT).apply {
                    if (i > 0) marginStart = gap
                })
            }
            return HorizontalScrollView(itemView.context).apply {
                isHorizontalScrollBarEnabled = false
                isHorizontalFadingEdgeEnabled = true
                setFadingEdgeLength(dp(24f).toInt())
                addView(row)
                layoutParams = LinearLayout.LayoutParams(room, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(dp(4f).toInt(), dp(6f).toInt(), dp(4f).toInt(), dp(8f).toInt())
                }
            }
        }

        private fun clearPieces() {
            drawings.forEach { cardBinder?.unbind(it) }
            drawings.clear()
            pieces.removeAllViews()
        }

        /**
         * Fill [container] with [card], drawn in [view].
         *
         * @param upsell whether the lock says what unlocks the card; the first of an answer does
         * @return false when the card cannot be drawn
         */
        private fun bindCard(
            container: MaterialCardView, view: View, card: ChatCard, message: ChatMessage, upsell: Boolean = true
        ): Boolean {
            val proOverlay = container.findViewById<View>(R.id.aiCardProOverlay)
            if (cardBinder?.bind(view, card) != true) {
                proOverlay.visibility = View.GONE
                ProCardGate.apply(view, locked = false)
                return false
            }
            container.setCardBackgroundColor(cardColour)
            container.findViewById<TextView>(R.id.aiCardTitle).text = card.title
            val subtitle = cardBinder.subtitle(card)
            container.findViewById<TextView>(R.id.aiCardSubtitle).apply {
                text = subtitle
                visibility = if (subtitle.isNullOrBlank()) View.GONE else View.VISIBLE
            }

            // The card is bound either way and only obscured, so unlocking is a one-frame change
            // with no re-bind. The answer's text is never gated — only the visual is.
            val locked = !isProPlusUser()
            ProCardGate.apply(view, locked)
            // Room for the lock and its button over a drawing that is lower than they are.
            view.minimumHeight = if (locked) dp(LOCKED_HEIGHT_DP).toInt() else 0
            proOverlay.visibility = if (locked) View.VISIBLE else View.GONE
            if (locked) {
                if (lockedCardReported.add(message.id)) {
                    AnalyticsHelper.logEvent(
                        itemView.context,
                        AnalyticsEvent.AI_CARD_LOCKED,
                        AnalyticsParam.CARD_KIND to card.kind.name
                    )
                }
                // The card's own colour over the drawing: a dark spectrum hid the lock and its text.
                container.findViewById<View>(R.id.aiCardProScrim).apply {
                    setBackgroundColor(cardColour)
                    visibility = View.VISIBLE
                    alpha = if (ProCardGate.needsScrim()) ProCardGate.SCRIM_ALPHA else ProCardGate.BLURRED_SCRIM_ALPHA
                }
                // Swallow taps on the card itself so a locked visual cannot be interacted with.
                proOverlay.setOnClickListener { onUpgrade?.invoke() }
                container.findViewById<View>(R.id.aiCardProText).visibility = if (upsell) View.VISIBLE else View.GONE
                container.findViewById<View>(R.id.aiCardProButton).apply {
                    visibility = if (onUpgrade == null || !upsell) View.GONE else View.VISIBLE
                    setOnClickListener { onUpgrade?.invoke() }
                }
            }
            return true
        }

        /** The answer's sources as outlined buttons, and the share button after them on the same row. */
        private fun bindActions(message: ChatMessage, shareable: Boolean) {
            aiActions.removeViews(0, aiActions.indexOfChild(shareButton))
            val actions = if (onAction == null) emptyList() else ChatActionCodec.decode(message.actions)
            shareButton.visibility = if (shareable) View.VISIBLE else View.GONE
            aiActions.visibility = if (actions.isEmpty() && !shareable) View.GONE else View.VISIBLE
            val accent = MaterialColors.getColor(aiActions, androidx.appcompat.R.attr.colorPrimary)
            for (action in actions) {
                val button = MaterialButton(
                    itemView.context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle
                ).apply {
                    text = action.label
                    isAllCaps = false
                    textSize = 13f
                    maxLines = 1
                    insetTop = 0
                    insetBottom = 0
                    minWidth = 0
                    minimumWidth = 0
                    minHeight = 0
                    minimumHeight = 0
                    setPadding(dp(14f).toInt(), 0, dp(14f).toInt(), 0)
                    cornerRadius = dp(19f).toInt()
                    setTextColor(accent)
                    strokeColor = ColorStateList.valueOf(accent)
                    layoutParams = ViewGroup.MarginLayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(38f).toInt())
                    setOnClickListener { onAction?.invoke(action) }
                }
                aiActions.addView(button, aiActions.indexOfChild(shareButton))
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
            clearPieces()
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
                quizVerdict.text = formatAnswer(quiz.verdictText)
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
            quizQuestion.text = formatAnswer(quiz.question.orEmpty())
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
        private fun bindTile(root: View, tile: ElementTile) {
            val colour = ContextCompat.getColor(itemView.context, seriesColour(tile.series))
            root.findViewById<View>(R.id.aiTileSquare).background = pill(colour, dp(14f))
            root.findViewById<TextView>(R.id.aiTileNumber).text = tile.atomicNumber.toString()
            root.findViewById<TextView>(R.id.aiTileSymbol).text = tile.symbol
            root.findViewById<TextView>(R.id.aiTileName).text = tile.name
            root.findViewById<TextView>(R.id.aiTileSeries).apply {
                text = tile.seriesLabel
                visibility = if (tile.seriesLabel.isBlank()) View.GONE else View.VISIBLE
                background = pill(colour, dp(10f))
            }
            root.findViewById<TextView>(R.id.aiTileFacts).apply {
                text = tile.facts.joinToString(" · ")
                visibility = if (tile.facts.isEmpty()) View.GONE else View.VISIBLE
            }
            root.background = pill(cardColour, dp(18f))
            root.setOnClickListener {
                onAction?.invoke(ChatAction(tile.name, DeepLinkTarget.ELEMENT_INFO, mapOf("key" to tile.key)))
            }
            root.isClickable = onAction != null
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

        /** What the assistant says, with its formulas as they are printed; what the user typed stays as typed. */
        private fun formatAnswer(text: String): CharSequence = formatMarkdown(FormulaText.inText(text))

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
     * User rows, plain AI rows, one type per card kind, and answers with several visuals, which are
     * put together on every bind.
     *
     * Encoding the kind in the view type is what lets the card be inflated once, when the holder is
     * created, instead of on every bind while scrolling. RecyclerView pools per type, so a holder
     * always receives a message whose card matches what it inflated.
     */
    override fun getItemViewType(position: Int): Int {
        val message = messages[position]
        if (message.isFromUser) return TYPE_USER
        if (isLaidOut(message)) return TYPE_AI_PIECES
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
        if (cardView != null || viewType == TYPE_AI_PIECES) fitCard(view, parent)
        return ChatViewHolder(view, kind, cardView)
    }

    /**
     * Give the card the width of the conversation: nine tenths of it, where an answer ends, and no
     * more than a chart gains from on a tablet. An explicit width, because the answer around it wraps
     * its content.
     */
    private fun fitCard(row: View, parent: ViewGroup) {
        val card = row.findViewById<View>(R.id.aiMessageCardContainer)
        val density = parent.resources.displayMetrics.density
        val margins = card.layoutParams as ViewGroup.MarginLayoutParams
        // The guideline that ends an answer counts from inside the row's own padding.
        val inside = parent.width - parent.paddingLeft - parent.paddingRight - row.paddingLeft - row.paddingRight
        val room = inside * ANSWER_SHARE - margins.leftMargin - margins.rightMargin
        // Before the list is laid out its width is unknown, and the layout's own width stands.
        if (room > 0) margins.width = room.toInt().coerceAtMost((MAX_CARD_DP * density).toInt())
    }

    override fun onBindViewHolder(holder: ChatViewHolder, position: Int) {
        holder.bind(messages[position])
    }

    override fun onViewRecycled(holder: ChatViewHolder) {
        super.onViewRecycled(holder)
        holder.release()
    }

    override fun getItemCount() = messages.size

    /** Whether the visuals of [message] have places in its text, or are several. */
    private fun isLaidOut(message: ChatMessage): Boolean = message.quiz == null &&
            (ChatCardCodec.isLaidOut(message.cards) || RichReplyCodec.decodeTiles(message.tile).any { it.at != null })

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
        const val TYPE_AI_PIECES = 2
        const val TYPE_AI_CARD_BASE = 3

        /** Right and wrong in a quiz: readable on both the light and the dark surface. */
        const val RIGHT_COLOUR = 0xFF2E9E4F.toInt()
        const val WRONG_COLOUR = 0xFFD64545.toInt()

        /** How long a new quiz card ignores taps, so one tap cannot answer two questions. */
        const val QUIZ_TAP_GUARD_MS = 600L

        /** Where `guideline` in the row's layout ends an answer. */
        const val ANSWER_SHARE = 0.9f
        const val MAX_CARD_DP = 420
        const val LOCKED_HEIGHT_DP = 124f

        /** The widest a card in a row gets before the row scrolls, and how much of the row it takes at most. */
        const val ROW_CARD_DP = 280f
        const val ROW_CARD_SHARE = 0.84f

        /** How much of the accent colour is in the surface of a card. */
        const val CARD_TINT = 0.08f

        /** Suffix in [animated] for a score ring whose fill has already been animated. */
        const val RING = "#ring"

        val HEADING = Regex("^#{2,3}\\s+")
        val BULLET = Regex("^[•\\-*]\\s+")
        val NUMBERED = Regex("^(\\d{1,2})[.)]\\s+")
        val INLINE = Regex("\\*\\*(.+?)\\*\\*|`([^`]+)`|(?<![*\\w])\\*(?![\\s*])([^*]+?)\\*(?![*\\w])")
    }
}
