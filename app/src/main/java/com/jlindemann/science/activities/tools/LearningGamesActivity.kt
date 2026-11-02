package com.jlindemann.science.activities.tools

import com.jlindemann.science.utils.GameResultItem
import com.jlindemann.science.utils.UnifiedTitleBarController
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.app.AlertDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.constraintlayout.widget.ConstraintLayout
import com.google.android.material.card.MaterialCardView
import com.jlindemann.science.R
import com.jlindemann.science.activities.BaseActivity
import com.jlindemann.science.activities.tools.FlashCardActivity
import com.jlindemann.science.model.Achievement
import com.jlindemann.science.model.AchievementModel
import com.jlindemann.science.ai.cards.NfpaLabeller
import com.jlindemann.science.ai.core.AndroidStrings
import com.jlindemann.science.ai.data.AssetElementSource
import com.jlindemann.science.ai.data.KnowledgeStore
import com.jlindemann.science.quiz.GeneratorContext
import com.jlindemann.science.quiz.QuestionGenerators
import com.jlindemann.science.util.LivesManager
import com.jlindemann.science.util.XpManager
import com.jlindemann.science.utils.ExamManager
import com.jlindemann.science.utils.FlashcardCatalog
import com.jlindemann.science.utils.StreakManager
import com.jlindemann.science.views.AnimatedEffectView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlin.math.roundToInt

class LearningGamesActivity : BaseActivity() {
    /** A chat opened here starts with this screen's questions (roadmap 2.9). */

    private lateinit var questions: List<Question>
    private var currentQuestionIndex = 0
    private var difficulty = "easy"
    private var totalQuestions = 10
    private lateinit var animatedEffectView: AnimatedEffectView
    private var timerAnimator: ValueAnimator? = null
    private var isAnswering = true
    private var hasLeftGame = false
    private var leaveDialogShowing = false
    private var quizCompleted = false
    private lateinit var titleBar: UnifiedTitleBarController
    private lateinit var category: String
    private var exam: FlashcardCatalog.ExamSpec? = null

    private val handler = Handler(Looper.getMainLooper())
    private var pendingNextQuestionRunnable: Runnable? = null

    /** Lives forfeited for walking out mid-game. Shared with the warning dialog so they agree. */
    private val LEAVE_PENALTY_LIVES = 5

    // This project has no lifecycle-runtime-ktx, so no lifecycleScope; MainActivity uses the same
    // hand-rolled scope.
    private val quizScope = CoroutineScope(Dispatchers.Main)

    // Results tracking
    private val gameResults = mutableListOf<GameResultItem>()

    // Lifecycle-aware back callback and optional platform back-invoked callback
    private var backCallback: OnBackPressedCallback? = null
    private var onBackInvokedCb: android.window.OnBackInvokedCallback? = null

    data class Question(
        val question: String,
        val correctAnswer: String,
        val alternatives: List<String>,
        val baseXp: Int,
        /** The element and category the question is about, for the study coach (roadmap 2.6). */
        val subjectKey: String? = null,
        val category: String? = null
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val themePreference = com.jlindemann.science.preferences.ThemePreference(this)
        val themePrefValue = themePreference.getValue()
        if (themePrefValue == 100) {
            when (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) {
                android.content.res.Configuration.UI_MODE_NIGHT_NO -> setTheme(R.style.AppTheme)
                android.content.res.Configuration.UI_MODE_NIGHT_YES -> setTheme(R.style.AppThemeDark)
            }
        }
        if (themePrefValue == 0) setTheme(R.style.AppTheme)
        if (themePrefValue == 1) setTheme(R.style.AppThemeDark)

        setContentView(R.layout.activity_learninggames)
        findViewById<ConstraintLayout>(R.id.view_learn).systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        difficulty = intent.getStringExtra("difficulty") ?: "easy"
        category = intent.getStringExtra("category") ?: "element_symbols"

        exam = FlashcardCatalog.examFor(category)

        totalQuestions = exam?.let {
            FlashcardCatalog.examQuestionCount(it, difficulty)
        } ?: when (difficulty) {
            "easy" -> 8
            "medium" -> 16
            "hard" -> 24
            else -> 8
        }

        updateLivesCount()
        setupAnswerListeners()

        titleBar = UnifiedTitleBarController(findViewById(R.id.unified_titlebar_include))
        titleBar.setTitle(if (exam != null) R.string.exam_test_title else R.string.flashcards_title)
        titleBar.hideAction()
        titleBar.hideCategories()
        titleBar.searchRow.visibility = View.GONE
        titleBar.backButton.setOnClickListener { showExitConfirmationDialog() }

        val titleSurface = titleBar.container.findViewById<View>(R.id.unified_titlebar_surface)
        titleSurface.visibility = View.INVISIBLE
        titleBar.titleView.visibility = View.INVISIBLE
        titleBar.container.elevation = resources.getDimension(R.dimen.zero_elevation)

        //Title Controller
        findViewById<ScrollView>(R.id.quiz_scroll).viewTreeObserver
            .addOnScrollChangedListener {
                val scrollY = findViewById<ScrollView>(R.id.quiz_scroll).scrollY
                if (scrollY > 150) {
                    titleSurface.visibility = View.VISIBLE
                    titleBar.titleView.visibility = View.VISIBLE
                    titleBar.container.elevation = resources.getDimension(R.dimen.one_elevation)
                } else {
                    titleSurface.visibility = View.INVISIBLE
                    titleBar.titleView.visibility = View.INVISIBLE
                    titleBar.container.elevation = resources.getDimension(R.dimen.zero_elevation)
                }
            }

        // Register lifecycle-aware OnBackPressedCallback.
        backCallback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val consumed = handleBackPress()
                if (!consumed) {
                    showExitConfirmationDialog()
                } else {
                    backCallback?.isEnabled = anyOverlayOpen() || !hasLeftGame
                }
            }
        }
        onBackPressedDispatcher.addCallback(this, backCallback!!)

        setBackInterceptionEnabled(true)

        val effectOverlay = findViewById<FrameLayout>(R.id.effect_overlay)
        animatedEffectView = AnimatedEffectView(this)
        effectOverlay.addView(
            animatedEffectView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        startQuestionGeneration()
    }

    /**
     * Builds the questions off the main thread, then reveals the quiz.
     *
     * Comparison games read [KnowledgeStore], whose cold build is a ~1 MB JSON parse plus a typed
     * parse of 118 records. Doing that inline in onCreate stalled the screen on first entry.
     */
    private fun startQuestionGeneration() {
        showLoading(true)
        quizScope.launch {
            val generated = withContext(Dispatchers.IO) { generateQuestions(category, totalQuestions) }
            if (isFinishing || isDestroyed) return@launch

            if (generated.isEmpty()) {
                // Previously this returned from onCreate and left a dead, blank screen.
                showLoading(false)
                Toast.makeText(this@LearningGamesActivity, R.string.quiz_no_questions, Toast.LENGTH_LONG).show()
                finish()
                return@launch
            }

            questions = generated
            // A sparse category can yield fewer questions than asked for; the results screen
            // counts against what was actually asked.
            totalQuestions = generated.size
            showLoading(false)
            setupQuestionUI()
        }
    }

    private fun showLoading(loading: Boolean) {
        findViewById<View>(R.id.quiz_loading).visibility = if (loading) View.VISIBLE else View.GONE
        findViewById<View>(R.id.quiz_scroll).visibility = if (loading) View.INVISIBLE else View.VISIBLE
    }

    /** The typed data layer the generator-backed games rank over. Null if the assets fail to load. */
    private val generatorContext: GeneratorContext? by lazy {
        val source = AssetElementSource(assets)
        val store = KnowledgeStore.get(source) ?: return@lazy null
        val language = com.jlindemann.science.utils.ElementDataLoader.getAppLanguage(this)
        GeneratorContext(
            store,
            KnowledgeStore.overlay(source, language),
            AndroidStrings(this, language),
            difficulty
        )
    }

    private fun setupAnswerListeners() {
        val answerCards = listOf(
            findViewById<MaterialCardView>(R.id.answer_1),
            findViewById<MaterialCardView>(R.id.answer_2),
            findViewById<MaterialCardView>(R.id.answer_3),
            findViewById<MaterialCardView>(R.id.answer_4)
        )
        answerCards.forEachIndexed { index, card ->
            card.setOnClickListener {
                if (!this::questions.isInitialized || questions.isEmpty()) return@setOnClickListener
                if (currentQuestionIndex >= questions.size) return@setOnClickListener
                val q = questions[currentQuestionIndex]
                if (index >= q.alternatives.size) return@setOnClickListener

                if (isAnswering && !hasLeftGame) {
                    isAnswering = false
                    timerAnimator?.cancel()
                    val selectedAnswer = q.alternatives[index]
                    checkAnswer(selectedAnswer)
                }
            }
        }
    }


    override fun onBackPressed() {
        showExitConfirmationDialog()
    }

    private fun showExitConfirmationDialog() {
        if (leaveDialogShowing || hasLeftGame) return
        // Nothing has been played while questions are still generating, so leaving costs nothing —
        // and finishWithResults would read the uninitialised `questions`.
        if (!this::questions.isInitialized) {
            finish()
            return
        }
        leaveDialogShowing = true

        setBackInterceptionEnabled(true)

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.leave_game_title)
            .setMessage(getString(R.string.leave_game_message, LEAVE_PENALTY_LIVES))
            .setPositiveButton(R.string.leave_game_confirm) { _, _ ->
                leaveDialogShowing = false
                setBackInterceptionEnabled(anyOverlayOpen() || !hasLeftGame)
                leaveGameAndLoseLives()
            }
            .setNegativeButton(R.string.leave_game_stay) { dialogInterface, _ ->
                leaveDialogShowing = false
                dialogInterface.dismiss()
                setBackInterceptionEnabled(anyOverlayOpen() || !hasLeftGame)
            }
            .setCancelable(false)
            .create()

        dialog.setOnDismissListener {
            leaveDialogShowing = false
            setBackInterceptionEnabled(anyOverlayOpen() || !hasLeftGame)
        }

        dialog.show()
    }

    private fun leaveGameAndLoseLives() {
        if (!hasLeftGame) {
            hasLeftGame = true
            quizCompleted = false
            LivesManager.loseLives(this, LEAVE_PENALTY_LIVES)
            updateLivesCount()
            cleanupPending()
            finishWithResults(forceNotFinished = true)
        }
    }

    private fun cleanupPending() {
        timerAnimator?.cancel()
        pendingNextQuestionRunnable?.let { handler.removeCallbacks(it) }
    }

    private fun setupQuestionUI() {
        if (hasLeftGame) return
        isAnswering = true
        setAnswerEnabled(true)
        val timeLimit = when (difficulty) {
            "easy" -> 20_000L
            "medium" -> 12_000L
            "hard" -> 7_500L
            else -> 20_000L
        }
        val progressBar = findViewById<ProgressBar>(R.id.time_progress)
        val questionText = findViewById<TextView>(R.id.tv_question)
        val questionNumber = findViewById<TextView>(R.id.tv_question_number)
        val grid = findViewById<GridLayout>(R.id.grid_answers)

        questionNumber.text = "${currentQuestionIndex + 1}/${questions.size}"

        progressBar.visibility = View.VISIBLE
        progressBar.alpha = 1f
        progressBar.progress = 100
        questionText.visibility = View.VISIBLE
        questionText.alpha = 1f
        grid.visibility = View.VISIBLE
        grid.alpha = 0f

        timerAnimator?.cancel()
        timerAnimator = ValueAnimator.ofInt(100, 0).apply {
            duration = timeLimit
            addUpdateListener { va ->
                progressBar.progress = va.animatedValue as Int
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (isAnswering && !hasLeftGame) {
                        isAnswering = false
                        checkAnswer("__TIMEOUT__")
                    }
                }
            })
            start()
        }
        val q = questions[currentQuestionIndex]
        questionText.text = q.question
        val answerIds = listOf(R.id.answer_text_1, R.id.answer_text_2, R.id.answer_text_3, R.id.answer_text_4)
        q.alternatives.forEachIndexed { i, alt ->
            findViewById<TextView>(answerIds[i]).text = alt
        }

        // Only show as many cards as the question has alternatives. An exam mixes categories, so
        // the count varies from question to question and cannot be derived from the category.
        listOf(R.id.answer_1, R.id.answer_2, R.id.answer_3, R.id.answer_4).forEachIndexed { i, id ->
            findViewById<MaterialCardView>(id).visibility =
                if (i < q.alternatives.size) View.VISIBLE else View.GONE
        }

        grid.animate().alpha(1f).setDuration(300).start()
        progressBar.animate().alpha(1f).setDuration(300).start()
        questionText.animate().alpha(1f).setDuration(300).start()
    }

    private fun setAnswerEnabled(enabled: Boolean) {
        listOf(
            findViewById<MaterialCardView>(R.id.answer_1),
            findViewById<MaterialCardView>(R.id.answer_2),
            findViewById<MaterialCardView>(R.id.answer_3),
            findViewById<MaterialCardView>(R.id.answer_4)
        ).forEach {
            it.isEnabled = enabled
        }
    }

    private fun getXpMultiplier(): Double {
        return when (difficulty) {
            "medium" -> 1.3
            "hard" -> 1.5
            else -> 1.0
        }
    }

    private fun getBaseXp(category: String): Int = when (category) {
        "element_symbols" -> 8
        "element_names" -> 8
        "element_classifications" -> 13
        "discovered_by" -> 16
        "discovery_year" -> 16
        "appearance" -> 12
        "atomic_number" -> 8
        "electrical_type" -> 16
        "radioactive" -> 16
        "atomic_mass" -> 25
        "density" -> 40
        "electronegativity" -> 30
        "block" -> 15
        "magnetic_type" -> 18
        "phase_stp" -> 10
        "crystal_structure" -> 40
        "superconducting_point" -> 50
        "neutron_cross_sectional" -> 50
        "specific_heat_capacity" -> 50
        "mohs_hardness" -> 60
        "vickers_hardness" -> 60
        "brinell_hardness" -> 60
        "element_boiling_kelvin" -> 80
        "element_boiling_celsius" -> 80
        "element_boiling_fahrenheit" -> 80
        "element_melting_kelvin" -> 80
        "element_melting_celsius" -> 80
        "element_melting_fahrenheit" -> 80
        "earth_crust" -> 120
        "earth_soils" -> 120
        "nfpa_health" -> 100
        "nfpa_flammability" -> 100
        "nfpa_instability" -> 110
        "nfpa_diamond" -> 150
        else -> 5
    }

    private fun getLivesLost(): Int {
        return when (difficulty) {
            "hard" -> 2
            else -> 1 // easy and medium
        }
    }

    private fun checkAnswer(selectedAnswer: String) {
        if (hasLeftGame) return
        isAnswering = false
        setAnswerEnabled(false)
        timerAnimator?.cancel()
        val q = questions[currentQuestionIndex]
        val correct = normalizeLabel(selectedAnswer) == normalizeLabel(q.correctAnswer)
        // A timeout is a miss: the coach schedules the card sooner either way (roadmap 2.6).
        com.jlindemann.science.study.StudyStore.record(this, q.category, q.subjectKey, correct)

        gameResults.add(
            GameResultItem(
                question = q.question,
                pickedAnswer = if (selectedAnswer == "__TIMEOUT__") getString(R.string.answer_timeout) else selectedAnswer,
                correctAnswer = q.correctAnswer,
                wasCorrect = correct,
                baseXp = q.baseXp
            )
        )

        val effectColors = if (selectedAnswer == "__TIMEOUT__")
            listOf(Color.parseColor("#D32F2F"), Color.parseColor("#C62828"), Color.parseColor("#FFCDD2"))
        else if (correct)
            listOf(Color.parseColor("#43A047"), Color.parseColor("#388E3C"), Color.parseColor("#81C784"))
        else
            listOf(Color.parseColor("#D32F2F"), Color.parseColor("#C62828"), Color.parseColor("#FFCDD2"))

        val effectOverlay = findViewById<FrameLayout>(R.id.effect_overlay)
        val grid = findViewById<GridLayout>(R.id.grid_answers)
        val progressBar = findViewById<ProgressBar>(R.id.time_progress)
        val questionText = findViewById<TextView>(R.id.tv_question)

        fadeOutView(grid, 200) {
            fadeOutView(progressBar, 200)
            fadeOutView(questionText, 200)

            fadeInEffectOverlay(effectOverlay, 300)
            animatedEffectView.post {
                animatedEffectView.startAnimation(effectColors) {
                    fadeOutEffectOverlay(effectOverlay, 300)
                }
            }

            val xpGainedBase = if (selectedAnswer == "__TIMEOUT__" || !correct) 0 else (q.baseXp * getXpMultiplier()).roundToInt()
            if (selectedAnswer == "__TIMEOUT__") {
                showResultCard(false, selectedAnswer, 0)
            } else if (correct) {
                XpManager.addGameXp(this, xpGainedBase)
                val awardedDisplay = (xpGainedBase * XpManager.getXpBonusMultiplier(this)).roundToInt()
                showResultCard(true, selectedAnswer, awardedDisplay)
            } else {
                showResultCard(false, selectedAnswer, 0)
            }

            pendingNextQuestionRunnable?.let { handler.removeCallbacks(it) }
            pendingNextQuestionRunnable = Runnable {
                if (!hasLeftGame) {
                    hideResultCard()
                    nextQuestionWithFlip(grid, correct, selectedAnswer)
                }
            }
            handler.postDelayed(pendingNextQuestionRunnable!!, 2000)
        }

        val livesLost = getLivesLost()
        if (selectedAnswer == "__TIMEOUT__" || !correct) {
            val lost = LivesManager.loseLives(this, livesLost)
            updateLivesCount()
            if (lost && LivesManager.getLives(this) == 0) {
                finishWithResults()
            }
            if (!lost) {
                finishWithResults()
            }
        }
    }

    private fun nextQuestionWithFlip(grid: GridLayout, wasCorrect: Boolean, selectedAnswer: String) {
        if (hasLeftGame) return
        currentQuestionIndex++
        if (currentQuestionIndex >= questions.size) {
            quizCompleted = true
            finishWithResults()
        } else {
            setupQuestionUI()
            grid.rotationY = -90f
            grid.visibility = View.VISIBLE
            grid.animate().rotationY(0f).setDuration(300).start()
        }
    }

    private fun getDifficultyLabel(): String = getString(
        when (difficulty) {
            "medium" -> R.string.medium
            "hard" -> R.string.hard
            else -> R.string.easy
        }
    )

    private fun finishWithResults(forceNotFinished: Boolean = false) {
        cleanupPending()
        val allAnswersCompleted = gameResults.size == questions.size && gameResults.all { it.pickedAnswer != null }
        val finishedGame = quizCompleted && allAnswersCompleted && !forceNotFinished
        val xpMultiplier = getXpMultiplier()
        val xpElements = gameResults.filter { it.wasCorrect }.sumOf { (it.baseXp * xpMultiplier).roundToInt() }
        val xpGameWin = if (finishedGame) (25 * xpMultiplier).roundToInt() else 0
        val xpPerfect = if (finishedGame && gameResults.all { it.wasCorrect }) (20 * xpMultiplier).roundToInt() else 0
        val xpExam = if (finishedGame && exam != null)
            (FlashcardCatalog.EXAM_COMPLETION_XP * xpMultiplier).roundToInt() else 0
        val totalXp = xpElements + xpGameWin + xpPerfect + xpExam

        updateFlashcardAchievements(finishedGame, finishedGame && gameResults.all { it.wasCorrect })

        if (finishedGame) {
            XpManager.addGameXp(this, xpGameWin)
            if (gameResults.all { it.wasCorrect }) {
                XpManager.addGameXp(this, xpPerfect)
            }
            // Only a finished exam counts; running out of lives partway cannot set a best score.
            exam?.let {
                XpManager.addGameXp(this, xpExam)
                ExamManager.recordResult(this, it.key, gameResults.count { r -> r.wasCorrect }, questions.size)
            }
        }

        // Record a play for streak tracking (this will schedule reminders when streak >= 3)
        StreakManager.recordPlay(this)

        // Backing out before answering anything does not count as having played this game.
        if (gameResults.isNotEmpty()) com.jlindemann.science.utils.PlayedGames.record(this, category)

        val intent = Intent(this, com.jlindemann.science.activities.MainActivity::class.java)
        intent.putParcelableArrayListExtra("game_results", ArrayList(gameResults))
        intent.putExtra("game_finished", finishedGame)
        intent.putExtra("total_questions", totalQuestions)
        intent.putExtra("difficulty", difficulty)
        intent.putExtra("difficulty_label", getDifficultyLabel())
        intent.putExtra("xp_multiplier", xpMultiplier)
        intent.putExtra("total_xp", totalXp)
        intent.putExtra("category", category)
        intent.putExtra("show_flashcard_results", true)
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        startActivity(intent)
        finish()
    }

    private fun showResultCard(correct: Boolean, selectedAnswer: String, xpGained: Int = 0) {
        val resultCard = findViewById<FrameLayout>(R.id.result_card_overlay)
        val resultText = findViewById<TextView>(R.id.result_text)
        val resultSubtext = findViewById<TextView>(R.id.result_subtext)
        resultCard.visibility = View.VISIBLE

        val livesLost = getLivesLost()

        val livesLostText = resources.getQuantityString(R.plurals.lives_lost_result, livesLost, livesLost)
        if (selectedAnswer == "__TIMEOUT__") {
            resultText.text = getString(R.string.time_up)
            resultSubtext.text = livesLostText
        } else if (correct) {
            resultText.text = getString(R.string.correct)
            resultSubtext.text = if (xpGained > 0) getString(R.string.result_xp_gained, xpGained) else ""
        } else {
            resultText.text = getString(R.string.wrong)
            resultSubtext.text = livesLostText
        }

        setBackInterceptionEnabled(true)
    }

    private fun hideResultCard() {
        findViewById<FrameLayout>(R.id.result_card_overlay).visibility = View.GONE
        setBackInterceptionEnabled(anyOverlayOpen() || !hasLeftGame)
    }

    // Normalization function to canonicalize labels and answers (unit checks removed)
    private fun normalizeLabel(label: String): String {
        return label.trim()
            .replace("-", " ")
            .replace(Regex("\\bmetals\\b", RegexOption.IGNORE_CASE), "Metal")
            .replace(Regex("\\bmetal\\b", RegexOption.IGNORE_CASE), "Metal")
            .replace(Regex("^\\s*---\\s*$"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .split(" ")
            .joinToString(" ") { it.replaceFirstChar { c -> c.uppercase() } }
    }

    // Built once per game. An exam asks generateQuestions() once per question, and rebuilding 118
    // ElementData rows each time would be wasteful.
    private val elementPool: List<ElementData> by lazy {
        val language = com.jlindemann.science.utils.ElementDataLoader.getAppLanguage(this)
        // Shared loader handles the English fallback and caches the ~1 MB parse.
        loadElementsForLanguage(language).filter { it.element.isNotBlank() }
    }

    /**
     * An exam walks a shuffled rotation of every category it covers, so all of them get asked
     * rather than the mix landing on the same few by chance.
     */
    private fun generateExamQuestions(exam: FlashcardCatalog.ExamSpec, count: Int): List<Question> {
        val pool = FlashcardCatalog.categoriesForExam(exam).map { it.key }
        if (pool.isEmpty()) return emptyList()

        val questions = mutableListOf<Question>()
        val asked = mutableSetOf<String>()
        var order = pool.shuffled()
        var next = 0
        var attemptsLeft = count * 8

        while (questions.size < count && attemptsLeft > 0) {
            attemptsLeft--
            if (next >= order.size) {
                order = pool.shuffled()
                next = 0
            }
            val question = generateQuestions(order[next++], 1).firstOrNull() ?: continue
            if (!asked.add(question.question)) continue
            questions.add(question)
        }
        return questions
    }

    private fun generateQuestions(category: String, count: Int): List<Question> {
        FlashcardCatalog.examFor(category)?.let { return generateExamQuestions(it, count) }

        // Categories with a registered generator take that path; everything else falls through to
        // the field-lookup `when` below.
        QuestionGenerators.forCategory(category)?.let { generator ->
            val ctx = generatorContext ?: return emptyList()
            return generator.generate(ctx, count).map {
                Question(it.question, it.correctAnswer, it.alternatives, it.baseXp, it.subjectKey, it.category)
            }
        }

        val elements = elementPool

        val questions = mutableListOf<Question>()
        val usedElements = mutableSetOf<String>()

        fun wrongAnswersFor(fieldSelector: (ElementData) -> String, correct: String): List<String> =
            elements
                .map { fieldSelector(it) }
                .map(::normalizeLabel)
                .filter {
                    val v = it
                    v != normalizeLabel(correct) && v.isNotBlank() && v != "---"
                }
                .distinct()
                .shuffled()
                .take(3)

        var attemptsLeft = count * 6
        while (questions.size < count && attemptsLeft > 0) {
            attemptsLeft--
            val element = elements.filter { it.element !in usedElements }.randomOrNull() ?: elements.randomOrNull() ?: break
            usedElements.add(element.element)

            val baseXp = getBaseXp(category)
            val (questionText, correct, alternatives) = when (category) {
                "element_symbols" -> {
                    val question = getString(R.string.question_element_symbol, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.short)
                    val wrongs = wrongAnswersFor({ it.short }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_names" -> {
                    val question = getString(R.string.question_element_name, normalizeLabel(element.short))
                    val correct = normalizeLabel(element.element)
                    val wrongs = wrongAnswersFor({ it.element }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_classifications" -> {
                    val question = getString(R.string.question_element_group, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.element_group)
                    val wrongs = wrongAnswersFor({ it.element_group }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "discovered_by" -> {
                    val question = getString(R.string.question_discovered_by, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.element_discovered_name)
                    val wrongs = wrongAnswersFor({ it.element_discovered_name }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "discovery_year" -> {
                    val question = getString(R.string.question_discovery_year, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.element_year)
                    val wrongs = wrongAnswersFor({ it.element_year }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "appearance" -> {
                    val question = getString(R.string.question_appearance, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.appearance)
                    val wrongs = wrongAnswersFor({ it.appearance }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "atomic_number" -> {
                    val question = getString(R.string.question_atomic_number, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.atomic_number)
                    val wrongs = wrongAnswersFor({ it.atomic_number }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "electrical_type" -> {
                    val question = getString(R.string.question_electrical_type, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.electrical_type)
                    val wrongs = wrongAnswersFor({ it.electrical_type }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "radioactive" -> {
                    val question = getString(R.string.question_radioactive, normalizeLabel(element.element))
                    val isRadioactive = element.radioactive.trim().lowercase() == "yes"
                    // The data is always English "yes"/"no"; only the displayed answer is localized.
                    val correct = getString(if (isRadioactive) R.string.answer_yes else R.string.answer_no)
                    val options = listOf(getString(R.string.answer_yes), getString(R.string.answer_no))
                    Triple(question, correct, options)
                }
                "atomic_mass" -> {
                    val question = getString(R.string.question_atomic_mass, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.element_atomicmass)
                    val wrongs = wrongAnswersFor({ it.element_atomicmass }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "density" -> {
                    val question = getString(R.string.question_density, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.density)
                    val wrongs = wrongAnswersFor({ it.density }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "electronegativity" -> {
                    val question = getString(R.string.question_electronegativity, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.element_electronegativty)
                    val wrongs = wrongAnswersFor({ it.element_electronegativty }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "block" -> {
                    val question = getString(R.string.question_block, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.element_block)
                    val wrongs = wrongAnswersFor({ it.element_block }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "magnetic_type" -> {
                    val question = getString(R.string.question_magnetic_type, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.magnetic_type)
                    val wrongs = wrongAnswersFor({ it.magnetic_type }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "phase_stp" -> {
                    val question = getString(R.string.question_phase_stp, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.element_phase)
                    val wrongs = wrongAnswersFor({ it.element_phase }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "crystal_structure" -> {
                    val question = getString(R.string.question_crystal_structure, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.crystal_structure)
                    val wrongs = wrongAnswersFor({ it.crystal_structure }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "superconducting_point" -> {
                    val question = getString(R.string.question_superconducting_point, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.superconducting_point)
                    val wrongs = wrongAnswersFor({ it.superconducting_point }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "neutron_cross_sectional" -> {
                    val question = getString(R.string.question_neutron_cross_sectional, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.neutron_cross_sectional)
                    val wrongs = wrongAnswersFor({ it.neutron_cross_sectional }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "specific_heat_capacity" -> {
                    val question = getString(R.string.question_specific_heat_capacity, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.specific_heat_capacity)
                    val wrongs = wrongAnswersFor({ it.specific_heat_capacity }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "mohs_hardness" -> {
                    val question = getString(R.string.question_mohs_hardness, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.mohs_hardness)
                    val wrongs = wrongAnswersFor({ it.mohs_hardness }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "vickers_hardness" -> {
                    val question = getString(R.string.question_vickers_hardness, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.vickers_hardness)
                    val wrongs = wrongAnswersFor({ it.vickers_hardness }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "brinell_hardness" -> {
                    val question = getString(R.string.question_brinell_hardness, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.brinell_hardness)
                    val wrongs = wrongAnswersFor({ it.brinell_hardness }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_boiling_kelvin" -> {
                    val question = getString(R.string.question_boiling_point_kelvin, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.boiling_kelvin)
                    val wrongs = wrongAnswersFor({ it.boiling_kelvin }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_boiling_celsius" -> {
                    val question = getString(R.string.question_boiling_point_celsius, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.boiling_celsius)
                    val wrongs = wrongAnswersFor({ it.boiling_celsius }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_boiling_fahrenheit" -> {
                    val question = getString(R.string.question_boiling_point_fahrenheit, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.boiling_fahrenheit)
                    val wrongs = wrongAnswersFor({ it.boiling_fahrenheit }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_melting_kelvin" -> {
                    val question = getString(R.string.question_melting_point_kelvin, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.melting_kelvin)
                    val wrongs = wrongAnswersFor({ it.melting_kelvin }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_melting_celsius" -> {
                    val question = getString(R.string.question_melting_point_celsius, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.melting_celsius)
                    val wrongs = wrongAnswersFor({ it.melting_celsius }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "element_melting_fahrenheit" -> {
                    val question = getString(R.string.question_melting_point_fahrenheit, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.melting_fahrenheit)
                    val wrongs = wrongAnswersFor({ it.melting_fahrenheit }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "earth_crust" -> {
                    val question = getString(R.string.question_earth_crust_abundance, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.earth_crust)
                    val wrongs = wrongAnswersFor({ it.earth_crust }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "earth_soils" -> {
                    val question = getString(R.string.question_earth_soils_abundance, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.earth_soils)
                    val wrongs = wrongAnswersFor({ it.earth_soils }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "nfpa_health" -> {
                    val question = getString(R.string.question_nfpa_health, normalizeLabel(element.element))
                    val correct = normalizeLabel(healthLabel(element.health))
                    val wrongs = wrongAnswersFor({ healthLabel(it.health) }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "nfpa_flammability" -> {
                    val question = getString(R.string.question_nfpa_flammability, normalizeLabel(element.element))
                    val correct = normalizeLabel(flammabilityLabel(element.flammability))
                    val wrongs = wrongAnswersFor({ flammabilityLabel(it.flammability) }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "nfpa_instability" -> {
                    val question = getString(R.string.question_nfpa_instability, normalizeLabel(element.element))
                    val correct = normalizeLabel(instabilityLabel(element.instability))
                    val wrongs = wrongAnswersFor({ instabilityLabel(it.instability) }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "nfpa_diamond" -> {
                    val question = getString(R.string.question_nfpa_diamond, normalizeLabel(element.element))
                    val correct = normalizeLabel(diamondLabel(element))
                    val wrongs = wrongAnswersFor({ diamondLabel(it) }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
                "mixed_questions" -> {
                    val categories = listOf(
                        "element_symbols", "element_names", "element_classifications", "discovered_by", "discovery_year",
                        "appearance", "atomic_number", "electrical_type", "radioactive",
                        "atomic_mass", "density", "electronegativity", "block",
                        "magnetic_type", "phase_stp", "crystal_structure", "superconducting_point"
                    )
                    val cat = categories.random()
                    val mixedQ = generateQuestions(cat, 1).firstOrNull()
                    if (mixedQ != null) Triple(mixedQ.question, mixedQ.correctAnswer, mixedQ.alternatives)
                    else {
                        val question = getString(R.string.question_element_symbol, normalizeLabel(element.element))
                        val correct = normalizeLabel(element.short)
                        val wrongs = wrongAnswersFor({ it.short }, correct)
                        Triple(question, correct, (wrongs + correct).distinct().shuffled())
                    }
                }
                else -> {
                    val question = getString(R.string.question_element_symbol, normalizeLabel(element.element))
                    val correct = normalizeLabel(element.short)
                    val wrongs = wrongAnswersFor({ it.short }, correct)
                    Triple(question, correct, (wrongs + correct).distinct().shuffled())
                }
            }

            if (correct.isBlank() || correct == "---") {
                continue
            }
            val filteredAlternatives = alternatives
                .map(::normalizeLabel)
                .filter { it.isNotBlank() && it != "---" }
                .distinct()
            if (filteredAlternatives.size < 2) {
                continue
            }
            questions.add(Question(questionText, correct, filteredAlternatives, baseXp))
        }
        return questions
    }

    // NFPA 704 ratings arrive as "0".."4", or blank for the elements that carry no rating. A blank
    // label makes the generator skip that element rather than inventing a hazard for it.
    private fun healthLabel(raw: String): String =
        raw.trim().toIntOrNull()?.let { getString(NfpaLabeller.healthDescription(it)) } ?: ""

    private fun flammabilityLabel(raw: String): String =
        raw.trim().toIntOrNull()?.let { getString(NfpaLabeller.flammabilityDescription(it)) } ?: ""

    private fun instabilityLabel(raw: String): String =
        raw.trim().toIntOrNull()?.let { getString(NfpaLabeller.instabilityDescription(it)) } ?: ""

    /** The full diamond, only asked when all three axes are known. */
    private fun diamondLabel(element: ElementData): String {
        val health = element.health.trim().toIntOrNull() ?: return ""
        val flammability = element.flammability.trim().toIntOrNull() ?: return ""
        val instability = element.instability.trim().toIntOrNull() ?: return ""
        return getString(
            R.string.hazard_diamond_answer,
            health.toString(), flammability.toString(), instability.toString()
        )
    }

    data class ElementData(
        val element: String,
        val short: String,
        val element_group: String,
        val element_atomicmass: String,
        val appearance: String,
        val density: String,
        val element_ion_charge: String,
        val atomic_number: String,
        val element_discovered_name: String,
        val element_year: String,
        val electrical_type: String,
        val radioactive: String,
        val element_electronegativty: String,
        val element_block: String,
        val magnetic_type: String,
        val element_phase: String,
        val crystal_structure: String,
        val superconducting_point: String,
        val neutron_cross_sectional: String,
        val specific_heat_capacity: String,
        val mohs_hardness: String,
        val vickers_hardness: String,
        val brinell_hardness: String,
        val boiling_kelvin: String,
        val boiling_celsius: String,
        val boiling_fahrenheit: String,
        val melting_kelvin: String,
        val melting_celsius: String,
        val melting_fahrenheit: String,
        val earth_crust: String,
        val earth_soils: String,
        val health: String,
        val flammability: String,
        val instability: String
    )

    private fun loadElementsForLanguage(language: String): List<ElementData> {
        return try {
            val jsonObject = com.jlindemann.science.utils.ElementDataLoader
                .getAllElements(assets, language) ?: return emptyList()
            val elementsList = mutableListOf<ElementData>()

            // Iterate over all keys (element names) in the JSON object
            val keys = jsonObject.keys()
            while (keys.hasNext()) {
                val elementKey = keys.next()
                val obj = jsonObject.getJSONObject(elementKey)
                
                elementsList.add(ElementData(
                    element = obj.optString("element"),
                    short = obj.optString("short"),
                    appearance = obj.optString("element_appearance"),
                    density = obj.optString("element_density"),
                    element_group = obj.optString("element_group"),
                    element_atomicmass = obj.optString("element_atomicmass"),
                    element_ion_charge = obj.optString("element_ion_charge"),
                    atomic_number = obj.optString("element_atomic_number"),
                    element_discovered_name = obj.optString("element_discovered_name"),
                    element_year = obj.optString("element_year"),
                    electrical_type = obj.optString("electrical_type"),
                    radioactive = obj.optString("radioactive"),
                    element_electronegativty = obj.optString("element_electronegativty"),
                    element_block = obj.optString("element_block"),
                    magnetic_type = obj.optString("magnetic_type"),
                    element_phase = obj.optString("element_phase"),
                    crystal_structure = obj.optString("crystal_structure"),
                    superconducting_point = obj.optString("superconducting_point"),
                    neutron_cross_sectional = obj.optString("neutron_cross_sectional"),
                    specific_heat_capacity = obj.optString("element_specific_heat_capacity"),
                    mohs_hardness = obj.optString("mohs_hardness"),
                    vickers_hardness = obj.optString("vickers_hardness"),
                    brinell_hardness = obj.optString("brinell_hardness"),
                    boiling_kelvin = obj.optString("element_boiling_kelvin"),
                    boiling_celsius = obj.optString("element_boiling_celsius"),
                    boiling_fahrenheit = obj.optString("element_boiling_fahrenheit"),
                    melting_kelvin = obj.optString("element_melting_kelvin"),
                    melting_celsius = obj.optString("element_melting_celsius"),
                    melting_fahrenheit = obj.optString("element_melting_fahrenheit"),
                    earth_crust = obj.optString("earth_crust"),
                    earth_soils = obj.optString("earth_soils"),
                    health = obj.optString("health"),
                    flammability = obj.optString("flammability"),
                    instability = obj.optString("instability")
                ))
            }
            
            elementsList
        } catch (e: Exception) {
            e.printStackTrace()
            emptyList()
        }
    }

    override fun updateLivesCount() {
        val proPlusPref = com.jlindemann.science.preferences.ProPlusVersion(this)
        val isInfinite = proPlusPref.getValue() == 100 || LivesManager.getLives(this) == Int.MAX_VALUE
        val livesTextView = findViewById<TextView>(R.id.tv_lives_count)
        val livesLabelView = findViewById<TextView>(R.id.tv_lives)
        if (isInfinite) {
            livesTextView?.text = "∞"
            livesLabelView?.text = getString(R.string.lives_unlimited)
        } else {
            val lives = LivesManager.getLives(this)
            livesTextView?.text = lives.toString()
            livesLabelView?.text = getString(R.string.lives_label, lives.toString())
        }
    }

    override fun onResume() {
        super.onResume()
        if (!hasLeftGame) {
            LivesManager.refillLivesIfNeeded(this)
            updateLivesCount()
        }
    }

    private fun updateFlashcardAchievements(finishedGame: Boolean, allCorrect: Boolean) {
        val achievementIds = listOf(101001, 101002, 101003, 101004)
        val achievements = ArrayList<Achievement>()
        AchievementModel.getList(this, achievements)
        val achMap = achievements.associateBy { it.id }

        if (allCorrect) {
            achMap[101001]?.let {
                it.incrementProgress(this, 1)
            }
        }

        if (finishedGame) {
            listOf(101002, 101003, 101004).forEach { id ->
                achMap[id]?.let { it.incrementProgress(this, 1) }
            }
        }
    }

    override fun onApplySystemInsets(top: Int, bottom: Int, left: Int, right: Int) {
        val params = titleBar.container.layoutParams as ViewGroup.LayoutParams
        params.height = top + resources.getDimensionPixelSize(R.dimen.title_bar)
        titleBar.container.layoutParams = params

        val params2 = findViewById<TextView>(R.id.tv_question_number).layoutParams as ViewGroup.MarginLayoutParams
        params2.topMargin = top + resources.getDimensionPixelSize(R.dimen.title_bar) +
                resources.getDimensionPixelSize(R.dimen.header_down_margin)
        findViewById<TextView>(R.id.tv_question_number).layoutParams = params2
    }

    private fun fadeInEffectOverlay(effectOverlay: View, duration: Long = 300, onEnd: (() -> Unit)? = null) {
        effectOverlay.alpha = 0f
        effectOverlay.visibility = View.VISIBLE
        effectOverlay.animate()
            .alpha(1f)
            .setDuration(duration)
            .withEndAction { onEnd?.invoke() }
            .start()
    }

    private fun fadeOutEffectOverlay(effectOverlay: View, duration: Long = 300, onEnd: (() -> Unit)? = null) {
        effectOverlay.animate()
            .alpha(0f)
            .setDuration(duration)
            .withEndAction {
                effectOverlay.visibility = View.GONE
                onEnd?.invoke()
            }
            .start()
    }

    private fun fadeOutView(view: View, duration: Long = 300, onEnd: (() -> Unit)? = null) {
        view.animate()
            .alpha(0f)
            .setDuration(duration)
            .withEndAction {
                view.visibility = View.INVISIBLE
                onEnd?.invoke()
            }.start()
    }

    private fun fadeInView(view: View, duration: Long = 300, onEnd: (() -> Unit)? = null) {
        view.alpha = 0f
        view.visibility = View.VISIBLE
        view.animate()
            .alpha(1f)
            .setDuration(duration)
            .withEndAction { onEnd?.invoke() }
            .start()
    }

    private fun anyOverlayOpen(): Boolean {
        val resultCard = findViewById<FrameLayout?>(R.id.result_card_overlay)
        return leaveDialogShowing || (resultCard?.visibility == View.VISIBLE)
    }

    private fun setBackInterceptionEnabled(enabled: Boolean) {
        backCallback?.isEnabled = enabled

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (enabled) {
                if (onBackInvokedCb == null) {
                    onBackInvokedCb = android.window.OnBackInvokedCallback {
                        handler.post {
                            try {
                                onBackPressedDispatcher.onBackPressed()
                            } catch (e: Exception) {
                                val consumed = handleBackPress()
                                if (!consumed) showExitConfirmationDialog()
                            }
                        }
                    }
                    onBackInvokedDispatcher.registerOnBackInvokedCallback(
                        android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                        onBackInvokedCb!!
                    )
                }
            } else {
                if (onBackInvokedCb != null) {
                    try {
                        onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBackInvokedCb!!)
                    } catch (_: Exception) { }
                    onBackInvokedCb = null
                }
            }
        }
    }

    private fun handleBackPress(): Boolean {
        val resultCard = findViewById<FrameLayout>(R.id.result_card_overlay)

        if (leaveDialogShowing) {
            leaveDialogShowing = false
            setBackInterceptionEnabled(anyOverlayOpen() || !hasLeftGame)
            return true
        }
        if (resultCard.visibility == View.VISIBLE) {
            hideResultCard()
            return true
        }
        return false
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)

        findViewById<FrameLayout>(R.id.view_learn).systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION

        try {
            val effectOverlay = findViewById<FrameLayout>(R.id.effect_overlay)
            if (this::animatedEffectView.isInitialized) {
                effectOverlay.removeView(animatedEffectView)
                effectOverlay.addView(
                    animatedEffectView,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT
                    )
                )
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        updateLivesCount()
        try {
            if (!hasLeftGame && this::questions.isInitialized && currentQuestionIndex < questions.size) {
                setupQuestionUI()
            }
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        super.onDestroy()
        quizScope.cancel()
        cleanupPending()
        backCallback?.remove()
        backCallback = null
        if (onBackInvokedCb != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            try {
                onBackInvokedDispatcher.unregisterOnBackInvokedCallback(onBackInvokedCb!!)
            } catch (_: Exception) { }
            onBackInvokedCb = null
        }
    }
}