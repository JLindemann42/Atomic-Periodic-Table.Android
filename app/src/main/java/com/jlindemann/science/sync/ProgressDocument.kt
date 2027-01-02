package com.jlindemann.science.sync

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

/**
 * Maps a [ProgressSnapshot] to and from the Firestore document at `users/{uid}`.
 *
 * **The document is co-owned with the Windows app.** That single fact drives the design: this build
 * must write only the fields it understands and leave everything else alone. Windows enforces it
 * with `updateMask.fieldPaths` on its REST PATCH; the equivalent here is `SetOptions.merge()`, which
 * touches only the keys present in the map and **deep-merges nested maps**. A bare `set()` on this
 * document would delete whatever the PC had written, so there must never be one.
 *
 * Field names are wire identifiers, not display strings - renaming one silently forks the two apps'
 * data.
 */
object ProgressDocument {

    const val XP = "xp"
    const val LEVEL = "level"
    const val STREAK = "streak"
    const val STREAK_LAST_PLAY = "streakLastPlay"
    const val ACHIEVEMENTS = "achievements"
    const val STATISTICS = "statistics"
    const val NOTES = "notes"
    const val LAST_UPDATED = "lastUpdated"

    /** The study coach's cards (roadmap 2.6): `study.cards.<key>` = `{s, d, due, last, reps, lapses}`. */
    const val STUDY = "study"
    const val STUDY_CARDS = "cards"

    /** Reading on the Learn tab: `learn.entries.<id>` = `{section, finished, opened}`. */
    const val LEARN = "learn"
    const val LEARN_ENTRIES = "entries"

    /** The Learning Games played: `gamesPlayed.<category>` = when, epoch ms. */
    const val GAMES_PLAYED = "gamesPlayed"

    /** How many Learning Games were played to the end, on every platform together. */
    const val GAMES_COMPLETED = "gamesCompleted"

    /** The exams: `examScores.<exam key>` = the best share of right answers, in percent. */
    const val EXAM_SCORES = "examScores"

    /**
     * The per-platform entitlement map: `entitlements.android`, `entitlements.windows`,
     * `entitlements.ios` (iPhone, iPad and Mac), `entitlements.web`, `entitlements.ultimate`.
     *
     * A map rather than three top-level fields so the platforms stay visibly parallel, and so a
     * third one costs a key rather than a schema change.
     */
    const val ENTITLEMENTS = "entitlements"

    const val ANDROID_TIER = "android"
    const val WINDOWS_TIER = "windows"
    const val WEB_TIER = "web"
    const val IOS_TIER = "ios"
    const val ULTIMATE = "ultimate"

    // ---- Reading -----------------------------------------------------------------------------

    /**
     * Read a document into a snapshot.
     *
     * Every field is optional. A document written by an older build, or by a platform that has not
     * shipped a feature yet, is a normal thing to meet - so a missing or oddly-typed field becomes
     * a default rather than an exception.
     */
    fun fromSnapshot(snapshot: DocumentSnapshot?): ProgressSnapshot {
        if (snapshot == null || !snapshot.exists()) return ProgressSnapshot.EMPTY

        val entitlements = snapshot.get(ENTITLEMENTS) as? Map<*, *>

        return ProgressSnapshot(
            xp = readLong(snapshot.get(XP)) ?: 0L,
            level = readInt(snapshot.get(LEVEL)) ?: 0,
            streak = readInt(snapshot.get(STREAK)) ?: 0,
            streakLastPlay = snapshot.getString(STREAK_LAST_PLAY),
            achievements = readAchievements(snapshot.get(ACHIEVEMENTS)),
            statistics = readStatistics(snapshot.get(STATISTICS)),
            notes = snapshot.getString(NOTES),
            androidTier = entitlements?.get(ANDROID_TIER) as? String,
            windowsTier = entitlements?.get(WINDOWS_TIER) as? String,
            webTier = entitlements?.get(WEB_TIER) as? String,
            iosTier = entitlements?.get(IOS_TIER) as? String,
            ultimate = entitlements?.get(ULTIMATE) as? Boolean ?: false,
            study = readStudy(snapshot.get(STUDY)),
            learn = readLearn(snapshot.get(LEARN)),
            gamesPlayed = readGamesPlayed(snapshot.get(GAMES_PLAYED)),
            gamesCompleted = readInt(snapshot.get(GAMES_COMPLETED)) ?: 0,
            examScores = readExamScores(snapshot.get(EXAM_SCORES)),
        )
    }

    /** `examScores`, dropping any score that is not a percentage. */
    fun readExamScores(raw: Any?): Map<String, Int> =
        (raw as? Map<*, *>)?.mapNotNull { (key, value) ->
            val exam = key as? String ?: return@mapNotNull null
            exam to (readInt(value)?.takeIf { it in 0..100 } ?: return@mapNotNull null)
        }?.toMap() ?: emptyMap()

    /** `gamesPlayed`, dropping any game whose time is missing or of the wrong type. */
    fun readGamesPlayed(raw: Any?): Map<String, Long> =
        (raw as? Map<*, *>)?.mapNotNull { (key, value) ->
            val category = key as? String ?: return@mapNotNull null
            category to (readLong(value) ?: return@mapNotNull null)
        }?.toMap() ?: emptyMap()

    /** `learn.entries`, dropping any entry whose fields are missing or of the wrong type. */
    fun readLearn(raw: Any?): Map<String, com.jlindemann.science.learn.LearnEntryState> {
        val entries = (raw as? Map<*, *>)?.get(LEARN_ENTRIES) as? Map<*, *> ?: return emptyMap()
        return entries.mapNotNull { (key, value) ->
            val id = key as? String ?: return@mapNotNull null
            val map = value as? Map<*, *> ?: return@mapNotNull null
            id to com.jlindemann.science.learn.LearnEntryState(
                section = readInt(map["section"])?.takeIf { it >= 0 } ?: return@mapNotNull null,
                finished = map["finished"] as? Boolean ?: return@mapNotNull null,
                opened = readLong(map["opened"]) ?: return@mapNotNull null,
            )
        }.toMap()
    }

    /** The `learn` value to write: every entry, whole. Merged into the document, so the other device's keys survive. */
    fun learnMap(entries: Map<String, com.jlindemann.science.learn.LearnEntryState>): Map<String, Any> =
        mapOf(LEARN_ENTRIES to entries.mapValues { (_, e) ->
            mapOf("section" to e.section, "finished" to e.finished, "opened" to e.opened)
        })

    /** `study.cards`, dropping any card whose fields are missing or of the wrong type. */
    fun readStudy(raw: Any?): Map<String, com.jlindemann.science.study.CardState> {
        val cards = (raw as? Map<*, *>)?.get(STUDY_CARDS) as? Map<*, *> ?: return emptyMap()
        return cards.mapNotNull { (key, value) ->
            val id = key as? String ?: return@mapNotNull null
            val map = value as? Map<*, *> ?: return@mapNotNull null
            id to com.jlindemann.science.study.CardState(
                stability = (map["s"] as? Number)?.toDouble() ?: return@mapNotNull null,
                difficulty = (map["d"] as? Number)?.toDouble() ?: return@mapNotNull null,
                due = readLong(map["due"]) ?: return@mapNotNull null,
                last = readLong(map["last"]) ?: return@mapNotNull null,
                reps = readInt(map["reps"]) ?: return@mapNotNull null,
                lapses = readInt(map["lapses"]) ?: return@mapNotNull null,
            )
        }.toMap()
    }

    /** The `study` value to write: every card, whole. Merged into the document, so the other device's keys survive. */
    fun studyMap(cards: Map<String, com.jlindemann.science.study.CardState>): Map<String, Any> =
        mapOf(STUDY_CARDS to cards.mapValues { (_, c) ->
            mapOf("s" to c.stability, "d" to c.difficulty, "due" to c.due, "last" to c.last, "reps" to c.reps, "lapses" to c.lapses)
        })

    /**
     * Achievement entries, whichever type the writer used for the numbers.
     *
     * An entry with no usable id cannot be merged against anything, so it is dropped rather than
     * carried as a phantom.
     */
    private fun readAchievements(raw: Any?): List<AchievementProgress> =
        (raw as? List<*>)?.mapNotNull { item ->
            val map = item as? Map<*, *> ?: return@mapNotNull null
            val id = readInt(map["id"]) ?: return@mapNotNull null
            val progress = readInt(map["progress"]) ?: return@mapNotNull null
            AchievementProgress(
                id = id,
                progress = progress,
                maxProgress = readInt(map["maxProgress"]) ?: progress,
                title = map["title"] as? String ?: "",
            )
        } ?: emptyList()

    private fun readStatistics(raw: Any?): Map<Int, Long> =
        (raw as? Map<*, *>)?.mapNotNull { (key, value) ->
            val id = when (key) {
                is String -> key.toIntOrNull()
                is Number -> key.toInt()
                else -> null
            } ?: return@mapNotNull null
            val progress = readLong(value) ?: return@mapNotNull null
            id to progress
        }?.toMap() ?: emptyMap()

    private fun readInt(value: Any?): Int? = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }

    private fun readLong(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }

    // ---- Writing -----------------------------------------------------------------------------

    /**
     * The body for a `set(..., SetOptions.merge())`.
     *
     * Only the fields this build owns appear. `chats` is absent on purpose - `ChatHistoryManager`
     * owns it - and so is `entitlements.windows`, which the PC owns.
     */
    fun toFirestoreMap(snapshot: ProgressSnapshot): Map<String, Any> {
        val data = mutableMapOf<String, Any>(
            XP to snapshot.xp,
            LEVEL to snapshot.level,
            STREAK to snapshot.streak,
            LAST_UPDATED to FieldValue.serverTimestamp(),
            ENTITLEMENTS to entitlementsMap(snapshot),
        )

        snapshot.streakLastPlay?.let { data[STREAK_LAST_PLAY] = it }
        if (snapshot.study.isNotEmpty()) data[STUDY] = studyMap(snapshot.study)
        if (snapshot.learn.isNotEmpty()) data[LEARN] = learnMap(snapshot.learn)
        if (snapshot.gamesPlayed.isNotEmpty()) data[GAMES_PLAYED] = snapshot.gamesPlayed
        if (snapshot.gamesCompleted > 0) data[GAMES_COMPLETED] = snapshot.gamesCompleted
        if (snapshot.examScores.isNotEmpty()) data[EXAM_SCORES] = snapshot.examScores
        snapshot.notes?.let { data[NOTES] = it }

        data[ACHIEVEMENTS] = snapshot.achievements.map { achievement ->
            mapOf(
                // A number, because that is what Windows now writes and expects. It reads a string
                // id too, but writing one back would leave the field's type flip-flopping with
                // whichever device synced last.
                "id" to achievement.id,
                "title" to achievement.title,
                "progress" to achievement.progress,
                "maxProgress" to achievement.maxProgress,
            )
        }

        // String keys, which is what Windows reads them as.
        data[STATISTICS] = snapshot.statistics.entries.associate { (id, progress) ->
            id.toString() to progress
        }

        return data
    }

    /**
     * The two sub-keys this platform owns.
     *
     * `windows` is never written: it is read and displayed, but speaking for a device this app
     * knows nothing about is exactly what the co-ownership rule forbids. `SetOptions.merge()`
     * deep-merges this map, so the PC's key survives.
     *
     * **`ultimate` is written only when true.** A false local flag means "no Ultimate seen" - the
     * document has not been read yet, or the phone is offline - and writing that over a true would
     * revoke a purchase made on the PC.
     */
    private fun entitlementsMap(snapshot: ProgressSnapshot): Map<String, Any> = buildMap {
        put(ANDROID_TIER, snapshot.androidTier ?: "free")
        if (snapshot.ultimate) put(ULTIMATE, true)
    }
}
