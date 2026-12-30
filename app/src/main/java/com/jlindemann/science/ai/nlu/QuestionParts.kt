package com.jlindemann.science.ai.nlu

import com.jlindemann.science.ai.core.DialogueState
import com.jlindemann.science.ai.core.EntityRef
import com.jlindemann.science.ai.core.Intent
import com.jlindemann.science.ai.core.QueryPlan
import com.jlindemann.science.ai.data.FieldKind
import com.jlindemann.science.ai.data.FieldRegistry
import com.jlindemann.science.ai.retrieval.TextMatching
import com.jlindemann.science.ai.retrieval.Tokenizer

/**
 * Several things asked for in one question: "the density of gold and the melting point of iron",
 * "electron shells, crystal structure and isotopes of iron", "the emission spectra of hydrogen, helium
 * and neon".
 *
 * The planner reads a question as one. This spreads its plan over everything the question names, one
 * plan for each part of the answer, and leaves the planner itself alone. Mirrors the web's
 * `ai/questions.js` and the Windows `QuestionParts.cs`.
 */
class QuestionParts(private val planner: QueryPlanner) {

    private val store = planner.store

    /** A place in the question that names an element, or a value or topic. [start] is -1 where it has none. */
    private data class Mention(val isElement: Boolean, val id: String, val start: Int, val end: Int)

    private class Said(val text: String, val placed: Boolean, val all: List<Mention>) {
        val elements = all.filter { it.isElement }
        val things = all.filterNot { it.isElement }
    }

    /** What is asked of which elements. */
    private data class Group(val things: List<String>, val elements: List<String>)

    private data class Place(val start: Int, val end: Int)

    /**
     * The plans that together answer [query], of which [plan] answers a part; null when it asks for
     * nothing more, as far as this can tell.
     */
    fun of(query: String, plan: QueryPlan, state: DialogueState): List<QueryPlan>? {
        if (plan.fieldOrdinal != null || plan.showSteps) return null
        val parts = when (plan.intent) {
            Intent.PROPERTY_LOOKUP, Intent.COMPARISON, Intent.ISOTOPES, Intent.SAFETY, Intent.EMISSION_SPECTRUM ->
                aboutElements(query, plan, state)
            // "金的密度和铁的熔点是多少": 多少 asks for a value as well as for a count.
            Intent.AGGREGATE -> if (query.any(Tokenizer::isHan)) aboutElements(query, plan, state) else sameAgain(query, plan, state)
            Intent.FILTER_LIST -> ofFamily(query, plan)
            Intent.SUPERLATIVE, Intent.TREND -> overFields(query, plan)
            else -> sameAgain(query, plan, state)
        } ?: return null
        // One plan is news too when it is another kind: "the spectra of hydrogen and neon" is no
        // comparison of their numbers. So is a comparison of what was named, in that order, where the
        // planner reads fewer elements or more values.
        val news = parts.size > 1 ||
                (parts.size == 1 && (parts[0].intent != plan.intent || parts[0].intent == Intent.COMPARISON))
        return parts.takeIf { news }
    }

    // ---- Values and pictures of elements ----------------------------------------------------------

    private fun aboutElements(query: String, plan: QueryPlan, state: DialogueState): List<QueryPlan>? {
        if (plan.filters.isNotEmpty()) return null
        val said = mentions(query)
        val groups = groups(said) ?: run {
            // "Its density and melting point", or "and silver?" after a question about both.
            val elements = ids(said.elements).ifEmpty { plan.elementKeys }
            var things = ids(said.things)
            if (things.size > 1 && !listed(said.text, said.things)) return null
            val before = state.lastPlan
            if (things.isEmpty() && plan.intent == Intent.PROPERTY_LOOKUP &&
                before?.intent == Intent.PROPERTY_LOOKUP && before.fieldIds.size > 1
            ) things = before.fieldIds
            if (elements.isEmpty() || things.isEmpty()) return null
            listOf(Group(things, elements))
        }
        if (groups.size == 1) {
            val (things, elements) = groups[0]
            if (things.size * elements.size < 2) return null
            // Values of a few elements side by side are the planner's own comparison.
            if (elements.size > 1 && plan.intent == Intent.COMPARISON &&
                sameThings(things, plan.fieldIds) && sameThings(elements, plan.elementKeys)
            ) return listOf(plan.copy(fieldIds = things))
        }
        return groups.flatMap { plansFor(it, plan) }
    }

    private fun ofFamily(query: String, plan: QueryPlan): List<QueryPlan>? {
        if (plan.filters.isEmpty() || plan.fieldIds.isNotEmpty()) return null
        val things = ids(mentions(query).things).filter { it in DRAWN }
        if (things.isEmpty()) return null
        val elements = store.elements.filter { element -> plan.filters.all { it.matches(element, store) } }.map { it.key }
        return if (elements.size in 1..MAX_THINGS) plansFor(Group(things, elements), plan) else null
    }

    private fun plansFor(group: Group, plan: QueryPlan): List<QueryPlan> {
        val (things, elements) = group
        fun about(intent: Intent, keys: List<String>, fieldIds: List<String> = emptyList(), limit: Int = 1) = QueryPlan(
            intent = intent,
            entities = keys.map { EntityRef.Element(it) },
            fieldIds = fieldIds,
            limit = limit,
            targetUnit = plan.targetUnit,
            confidence = plan.confidence,
            rawQuery = plan.rawQuery,
            evidence = plan.evidence + "one of several"
        )

        val plans = ArrayList<QueryPlan>()
        val fields = ArrayList<String>()
        fun compareFields() {
            if (fields.isNotEmpty()) plans.add(about(Intent.COMPARISON, elements, fields.toList()))
            fields.clear()
        }
        for (thing in things) {
            if (thing in FieldRegistry.byId) {
                if (elements.size > 1) fields.add(thing)
                else plans.add(about(Intent.PROPERTY_LOOKUP, elements, listOf(recorded(thing, elements[0]))))
                continue
            }
            compareFields()
            when (val intent = Intent.valueOf(thing)) {
                Intent.EMISSION_SPECTRUM -> plans.add(about(intent, elements))
                Intent.ISOTOPES -> elements.mapTo(plans) {
                    about(intent, listOf(it), limit = if (elements.size > 1) FEWER_ISOTOPES else maxOf(plan.limit, ALL_ISOTOPES))
                }
                else -> elements.mapTo(plans) { about(intent, listOf(it)) }
            }
        }
        compareFields()
        return plans
    }

    private fun recorded(fieldId: String, key: String): String {
        val element = store.element(key) ?: return fieldId
        val sibling = QueryPlanner.CRUST_SIBLINGS[fieldId] ?: return fieldId
        return if (element.value(fieldId).isMissing && !element.value(sibling).isMissing) sibling else fieldId
    }

    /** What [query] names, in the order it does. */
    private fun mentions(query: String): Said {
        val text = TextMatching.normalizeForLookup(query)
        var placed = true
        val found = ArrayList<Mention>()
        fun add(isElement: Boolean, id: String, places: List<Place>) {
            if (places.isEmpty()) {
                placed = false
                found.add(Mention(isElement, id, -1, -1))
            }
            places.mapTo(found) { Mention(isElement, id, it.start, it.end) }
        }

        for (match in planner.entities.resolveAll(query, MAX_THINGS)) {
            // "सोने" is found as "सोना": the word that is read as the element is where it stands.
            add(true, match.key, placesOf(text, TextMatching.normalizeForLookup(match.matched)).ifEmpty {
                wordsOf(text).filter { (word, _) -> planner.entities.resolveAll(word, 1).firstOrNull()?.key == match.key }.map { it.second }
            })
        }

        fun said(words: List<String>): List<Place> = words.flatMap { placesOf(text, it) }
        for ((intent, words) in TOPICS) said(words).forEach { add(false, intent.name, listOf(it)) }

        // "Who discovered oxygen and when": the two words ask for two things.
        val discovered = Lexicon.DISCOVERY_WORDS.any { TextMatching.containsWord(text, it) }
        if (discovered) {
            said(Lexicon.WHO_WORDS).takeIf { it.isNotEmpty() }?.let { add(false, "discovered_by", it) }
            said(Lexicon.WHEN_WORDS).takeIf { it.isNotEmpty() }?.let { add(false, "year_discovered", it) }
        }
        for (match in planner.fields.resolveAll(query, MAX_THINGS)) {
            if (match.matched == "discovery" ||
                TOPICS.any { (_, words) -> words.any { TextMatching.containsWord(match.matched, it) } }
            ) continue
            if (discovered && (match.spec.id == "discovered_by" || match.spec.id == "year_discovered")) continue
            add(false, match.spec.id, placesOf(text, match.matched))
        }

        // "Electrons" in "electron shells" is not asked for: the longer of two in one place is what was meant.
        fun isPartOfAnother(m: Mention, index: Int): Boolean = found.withIndex().any { (i, o) ->
            i != index && o.start >= 0 && m.start < o.end && o.start < m.end &&
                    (o.end - o.start > m.end - m.start || (o.end - o.start == m.end - m.start && i < index))
        }
        return Said(text, placed, found.filterIndexed { i, m -> !isPartOfAnother(m, i) }.sortedBy { it.start })
    }

    /**
     * What is asked of which elements. "The density of gold and silver, and the melting point of iron"
     * is two groups; what comes last without an element of its own ("and its melting point") is about
     * the ones before.
     */
    private fun groups(said: Said): List<Group>? {
        if (!said.placed || said.elements.isEmpty() || said.things.isEmpty()) return null
        if (said.things.size > 1 && !listed(said.text, said.things)) return null
        if (said.elements.size > 1 && !listed(said.text, said.elements)) return null

        val elementsLead = said.all[0].isElement
        val open = ArrayList<Pair<MutableList<String>, MutableList<String>>>()
        var closed = true
        for (mention in said.all) {
            if (closed && mention.isElement == elementsLead) {
                open.add(ArrayList<String>() to ArrayList())
                closed = false
            }
            if (mention.isElement != elementsLead) closed = true
            val list = if (mention.isElement) open.last().second else open.last().first
            if (mention.id !in list) list.add(mention.id)
        }

        val groups = ArrayList<Group>()
        for ((ownThings, ownElements) in open) {
            val before = groups.lastOrNull()
            val part = Group(ownThings.ifEmpty { before!!.things }, ownElements.ifEmpty { before!!.elements })
            when {
                before != null && sameThings(before.things, part.things) ->
                    groups[groups.size - 1] = before.copy(elements = (before.elements + part.elements).distinct())
                before != null && sameThings(before.elements, part.elements) ->
                    groups[groups.size - 1] = before.copy(things = (before.things + part.things).distinct())
                else -> groups.add(part)
            }
        }
        return groups
    }

    // ---- The highest, and trends ------------------------------------------------------------------

    /** "The highest density and melting point", "electronegativity and atomic radius down group 1": one for each field. */
    private fun overFields(query: String, plan: QueryPlan): List<QueryPlan>? {
        val said = mentions(query)
        // "Group 1" and "the periodic table" say where to look.
        val fields = said.things.filter {
            FieldRegistry.byId[it.id]?.kind == FieldKind.NUMERIC && it.id != "group_number" && it.id != "period"
        }
        if (fields.size < 2 || fields[0].start < 0 || !listed(said.text, fields)) return null

        // "Electronegativity in group 17 and ionization energy in period 3" are two questions, each with its own set.
        if (plan.filters.size > 1 &&
            said.things.any { it !in fields && it.start > fields.first().start && it.start < fields.last().start }
        ) return null

        // "The highest density and the lowest melting point".
        fun degree(words: List<String>): List<Int> =
            words.filter { TextMatching.containsWord(said.text, it) }.flatMap { w -> placesOf(said.text, w).map { it.start } }
        val most = degree(Lexicon.MOST)
        val least = degree(Lexicon.LEAST)
        fun lastBefore(places: List<Int>, at: Int): Int = places.filter { it < at }.maxOrNull() ?: -1

        return fields.distinctBy { it.id }.map {
            val up = lastBefore(most, it.start)
            val down = lastBefore(least, it.start)
            plan.copy(
                fieldIds = listOf(it.id),
                sortField = if (plan.sortField == null) null else it.id,
                sortDescending = if (up == down) plan.sortDescending else up > down
            )
        }
    }

    // ---- The same question about something else ------------------------------------------------------

    /** "The molar mass of H2O and CO2", "what is an acid and a base", "convert 5 km to miles and 10 kg to pounds". */
    private fun sameAgain(query: String, plan: QueryPlan, state: DialogueState): List<QueryPlan>? {
        val definition = plan.intent == Intent.EXPLANATION || plan.intent == Intent.DATASET_LOOKUP || plan.intent == Intent.UNKNOWN
        if (plan.evidence.any { it.startsWith("question of ") }) return null
        var pieces = pieces(query)
        if (pieces.size < 2) return null

        var asksLast = false
        val ask: (String) -> List<String> = when {
            plan.intent == Intent.FORMULA_MASS -> { piece -> listOf("${Lexicon.MOLAR_MASS_WORDS[0]} $piece") }
            plan.intent == Intent.UNIT_CONVERT -> {
                val amount = QuantityScanner.scan(query).firstOrNull()?.let { query.substring(it.range) };
                { piece -> listOfNotNull("convert $piece", amount?.let { "convert $it to $piece" }) }
            }
            definition -> {
                // The shortest, without its article: "what is an acid and a base".
                fun shortest(fits: (String) -> Boolean): String? =
                    (EXPLAINERS + Lexicon.DEFINITION_FRAMES).filter(fits).minByOrNull { it.length }
                val normalized = TextMatching.normalizeForLookup(query)
                val opener = shortest { normalized.startsWith("$it ") || (Tokenizer.isHan(it[0]) && normalized.startsWith(it)) }
                if (opener != null) {
                    { piece -> listOf("$opener $piece") }
                } else {
                    // "आयन और अणु क्या है" asks at its end.
                    val asked = normalized.replace(ASKED_ENDING, "")
                    val closer = shortest { asked.endsWith(" $it") } ?: return null
                    asksLast = true
                    pieces = pieces(asked.dropLast(closer.length));
                    { piece -> listOf("$piece $closer") }
                }
            }
            else -> return null
        }

        val plans = pieces.mapIndexed { i, piece ->
            (if (i == 0 && !asksLast) listOf(piece) else ask(piece)).asSequence()
                .map { planner.plan(it, state) }
                .firstOrNull {
                    it.confidence >= planner.threshold &&
                            (if (definition) it.intent == Intent.EXPLANATION || it.intent == Intent.DATASET_LOOKUP else it.intent == plan.intent)
                } ?: return null
        }
        val subjects = plans.distinctBy { Triple(if (definition) it.literal else it.rawQuery, it.entities, it.targetUnit) }
        return plans.takeIf { subjects.size == plans.size }
    }

    companion object {
        private const val MAX_THINGS = 8
        private const val FEWER_ISOTOPES = 5
        private const val ALL_ISOTOPES = 8

        /** What has an answer of its own rather than a value: a kind of plan by its words. */
        private val TOPICS = listOf(
            Intent.ISOTOPES to Lexicon.ISOTOPE_WORDS,
            Intent.SAFETY to Lexicon.SAFETY_WORDS,
            Intent.EMISSION_SPECTRUM to Lexicon.SPECTRUM_WORDS
        )

        /** What a card can be drawn of for each element of a family: "the electron shells of the noble gases". */
        private val DRAWN = setOf("electron_shells", "electron_configuration", "crystal_structure", Intent.EMISSION_SPECTRUM.name)

        /** What opens a question about a term, beside the lexicon's: "explain ionic and covalent bonds". */
        private val EXPLAINERS = listOf(
            "what is", "explain", "describe", "forklara", "beskriv", "erklare", "beschreibe", "explica",
            "explique", "decris", "spiega", "descrivi", "descreva", "verduidelik", "beskryf",
            "ipaliwanag", "ilarawan", "解释", "描述"
        )

        private val JOINING_WORDS = setOf(
            "and", "plus", "also", "och", "samt", "und", "sowie", "y", "e", "ed", "et", "en", "at",
            "और", "एवं", "तथा", "اور"
        )

        private val JOINING_MARKS = listOf(
            ",", "，", "、", "،", ";", "；", "/", "&", "+", "?", "？", "؟", "\n", "和", "与", "及", "还有", "跟"
        )

        private val WORD = Regex("[\\p{L}\\p{M}0-9]+")
        private val JOINT = Regex("\\s*[,，、،;；\\&]\\s*(?=\\S)|\\s+([\\p{L}\\p{M}]+)(?=\\s)|[和与及]")
        private val ENDING = Regex("[?？؟!.。]+\\s*\\z")
        private val ASKED_ENDING = Regex("[?？؟।۔\\s]+\\z")

        /** [query] cut at every "and" and comma. */
        fun pieces(query: String): List<String> {
            val cut = query.replace(ENDING, "")
            val pieces = ArrayList<String>()
            var from = 0
            for (joint in JOINT.findAll(cut)) {
                val word = joint.groups[1]?.value
                if (word != null && TextMatching.normalizeForLookup(word) !in JOINING_WORDS) continue
                pieces.add(cut.substring(from, joint.range.first).trim())
                from = joint.range.last + 1
            }
            pieces.add(cut.substring(from).trim())
            return pieces.filter { it.isNotEmpty() }
        }

        private fun ids(mentions: List<Mention>): List<String> = mentions.map { it.id }.distinct()

        private fun sameThings(a: List<String>, b: List<String>): Boolean = a.size == b.size && a.all { it in b }

        private fun joins(between: String): Boolean =
            JOINING_MARKS.any { it in between } || TextMatching.splitQueryTokens(between).any { it in JOINING_WORDS }

        /** Whether [places] stand in [text] as a list: "protons, neutrons and electrons". */
        private fun listed(text: String, places: List<Mention>): Boolean {
            var joined = false
            for ((one, next) in places.zipWithNext()) {
                val between = if (one.end >= 0 && one.end < next.start) text.substring(one.end, next.start) else ""
                if (joins(between)) joined = true
                else if (between.isNotBlank()) return false
            }
            return joined
        }

        private fun wordsOf(text: String): List<Pair<String, Place>> =
            WORD.findAll(text).map { it.value to Place(it.range.first, it.range.last + 1) }.toList()

        /** Every place of the word or words [phrase] in [text], also with an ending. */
        private fun placesOf(text: String, phrase: String): List<Place> {
            val found = ArrayList<Place>()
            if (phrase.any(Tokenizer::isHan)) {
                var at = text.indexOf(phrase)
                while (at >= 0) {
                    found.add(Place(at, at + phrase.length))
                    at = text.indexOf(phrase, at + phrase.length)
                }
                return found
            }
            val words = wordsOf(text)
            val parts = TextMatching.splitQueryTokens(phrase)
            if (parts.isEmpty()) return found
            for (i in 0..words.size - parts.size) {
                if (parts.indices.all { reads(words[i + it].first, parts[it]) })
                    found.add(Place(words[i].second.start, words[i + parts.size - 1].second.end))
            }
            return found
        }

        private fun reads(word: String, part: String): Boolean =
            word == part ||
                    (part.length >= 4 && word.length > part.length && word.length - part.length <= 3 && word.startsWith(part)) ||
                    (part.length >= 5 && part.endsWith("y") && word == part.dropLast(1) + "ies")
    }
}
