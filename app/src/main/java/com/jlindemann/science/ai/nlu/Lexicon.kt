package com.jlindemann.science.ai.nlu

import com.jlindemann.science.ai.data.Block
import com.jlindemann.science.ai.data.SeriesId

/**
 * The operator vocabulary the planner recognises, across all twelve supported languages.
 *
 * These are the words that turn a lookup into a computation — comparators, superlatives,
 * aggregations, counts and subset names. The legacy agent had superlatives in one undifferentiated
 * bag, so it could not tell "densest" from "least dense" and had to re-test with English
 * `contains` checks inside its handler. Here the two directions are separate sets from the start.
 *
 * Entries are matched against text that has already been lowercased and stripped of diacritics,
 * so accented forms are written here in their folded shape.
 */
object Lexicon {

    /** "greater than", in the sense of a numeric threshold. */
    val GREATER = listOf(
        "greater than", "more than", "higher than", "above", "over", "exceeds", "exceeding", "at least",
        "higher temperature than", "hotter than", "at a higher temperature than",
        "storre an", "mer an", "hogre an", "over", "minst",                 // sv
        "grosser als", "mehr als", "hoher als", "uber", "mindestens",       // de
        "mas de", "mayor que", "superior a", "por encima de",               // es
        "plus de", "superieur a", "au-dessus de", "plus grand que",         // fr
        "piu di", "maggiore di", "superiore a", "sopra",                    // it
        "mais de", "maior que", "superior a", "acima de",                   // pt
        "meer as", "groter as", "bo",                                       // af
        "higit sa", "mas mataas sa", "lampas sa",                           // fil
        "se adhik", "se jyada", "se zyada",                                 // hi (romanised)
        "se ziyada", "se barh",                                             // ur (romanised)
        "以上", "大于", "超过", "高于", "多于",                                  // zh
        "sopra", "al di sopra di", "acima de", "encima de", "por encima de", "bo", "sa itaas ng", "से ऊपर", "سے اوپر", "以上", "高于", "超过",
        // Only the romanised spellings of the Hindi and Urdu comparatives were listed, so "सोने से
        // अधिक घने" — "denser than gold" — carried no comparator at all.
        "से अधिक", "से ज्यादा", "سے زیادہ", "سے بڑھ کر"
    )

    /** "less than", in the sense of a numeric threshold. */
    val LESS = listOf(
        "less than", "lower than", "below", "under", "beneath", "at most", "smaller than",
        "lower temperature than", "colder than", "at a lower temperature than",
        "mindre an", "lagre an", "under", "hogst",                          // sv
        "weniger als", "kleiner als", "niedriger als", "unter", "hochstens", // de
        "menos de", "menor que", "inferior a", "por debajo de",             // es
        "moins de", "inferieur a", "en dessous de", "plus petit que",       // fr
        "meno di", "minore di", "inferiore a", "sotto",                     // it
        "menos de", "menor que", "inferior a", "abaixo de",                 // pt
        "minder as", "kleiner as", "onder",                                 // af
        "mas mababa sa", "kulang sa",                                       // fil
        "se kam",                                                           // hi
        "se kam", "se chota",                                               // ur
        "以下", "小于", "低于", "少于",                                          // zh
        "sotto", "al di sotto di", "abaixo de", "debajo de", "por debajo de", "onder", "sa ibaba ng", "से नीचे", "سے نیچے", "以下", "低于"
    )

    /** Superlatives asking for the largest value. */
    val MOST = listOf(
        "most", "highest", "largest", "greatest", "maximum", "max", "biggest", "heaviest",
        "densest", "hardest", "strongest", "hottest", "top",
        // "Which element conducts heat best" carried no superlative marker at all, so it fell
        // through to the dictionary. "Best" is a superlative in every language listed here.
        "best", "greatest of all",
        "bast", "am besten", "beste", "mejor", "meilleur", "migliore", "melhor",
        "pinakamahusay", "सबसे अच्छा", "بہترین", "最好", "最佳",
        "mest", "hogst", "storst", "tyngst", "tatast", "hardast", "starkast", "hetast",
        "meiste", "hochste", "grosste", "schwerste", "dichteste", "harteste",
        "mas", "mayor", "maximo", "mas alto", "mas pesado", "mas denso", "mas duro",
        "plus", "maximal", "le plus", "plus eleve", "plus lourd", "plus dense", "plus dur",
        "piu", "massimo", "piu alto", "piu pesante", "piu denso", "piu duro",
        "maior", "maximo", "mais alto", "mais pesado", "mais denso",
        "meeste", "hoogste", "grootste", "swaarste", "digste",
        // Filipino prefixes the superlative onto the adjective, producing one long token that no
        // suffix rule reaches from "pinaka" — so each form has to be listed.
        "pinaka", "pinakamataas", "pinakamabigat", "pinakamalaki",
        "pinakamadensidad", "pinakadensidad", "pinakamadense", "pinakamainit", "pinakamatigas",
        "sabse adhik", "sabse jyada", "sabse bhari", "uchchatam",
        "sab se ziyada", "sab se bara",
        "सबसे", "सबसे अधिक", "सबसे ज्यादा", "सबसे भारी",
        "سب سے", "سب سے زیادہ", "سب سے بڑا",
        "最高", "最大", "最重", "最密", "最硬", "最强",
        // Chinese ranks with 第N followed by the degree character — 第二大 is "second largest". The
        // rank and the direction are in the same word, so listing it here is what makes the query
        // carry a superlative at all; RANK_ORDINALS then reads the 第二 out of it.
        "第二大", "第三大", "第二高", "第三高", "第二重", "第三重",
        "更", "最", "pinaka", "زیادہ", "سب سے", "अधिक", "सबसे"
    )

    /** Superlatives asking for the smallest value. */
    val LEAST = listOf(
        "least", "lowest", "smallest", "minimum", "min", "lightest", "softest", "weakest",
        "coldest", "sparsest", "rarest", "thinnest",
        "minst", "lagst", "lattast", "mjukast", "svagast", "kallast", "ovanligast",
        "wenigste", "niedrigste", "kleinste", "leichteste", "weichste", "kalteste",
        "menor", "minimo", "mas bajo", "mas ligero", "mas blando", "menos",
        "moins", "minimal", "le moins", "plus bas", "plus leger", "plus doux",
        "minimo", "piu basso", "piu leggero", "piu morbido", "meno",
        "menor", "minimo", "mais baixo", "mais leve", "mais macio",
        "minste", "laagste", "kleinste", "ligste", "sagste",
        "pinakamababa", "pinakamagaan", "pinakamaliit",
        "sabse kam", "sabse halka", "nyunatam",
        "sab se kam", "sab se halka",
        "सबसे कम", "सबसे हल्का",
        "سب سے کم", "سب سے ہلکا",
        "最低", "最小", "最轻", "最软", "最弱"
    )

    /**
     * Particles that turn a superlative word into a comparison.
     *
     * Romance languages build both from the same word: French "le plus dense" is a superlative,
     * "plus dense **que** l'or" is a comparison. Without the particle the two are indistinguishable
     * and "which elements are denser than gold" was answered with a single densest element.
     */
    val THAN_WORDS = listOf(
        "than", "an", "som", "als", "que", "che", "do que", "kaysa", "se", "比",
        "se", "سے", "में", "kaysa sa", "dan",
        "से",
        // Afrikaans "as" is spelled the same as the Portuguese and Spanish feminine plural
        // article, and "e as suas densidades" is not a comparison. Listed with the comparative it
        // always follows instead, which is how Afrikaans actually builds one — "swaarder as",
        // "groter as" — so nothing is lost and the collision goes away.
        "er as", "ter as", "der as"
    )

    /** Words asking for a mean. */
    val AVERAGE = listOf(
        "average", "mean", "avg",
        "genomsnitt", "medel", "medelvarde",
        "durchschnitt", "mittelwert", "durchschnittlich",
        "promedio", "media",
        "moyenne", "moyen",
        "media", "medio",
        "media", "medio",
        "gemiddelde",
        "karaniwan", "average",
        "ausat",
        "aosat",
        "平均",
        "اوسط", "औसत", "平均"
    )

    /** Words asking for a total. */
    val SUM = listOf(
        "sum", "total", "combined", "altogether",
        "summa", "totalt", "sammanlagt",
        "summe", "gesamt", "insgesamt",
        "suma", "total",
        "somme", "total",
        "somma", "totale",
        "soma", "total",
        "som", "totaal",
        "kabuuan", "kabuuang",
        "yog", "kul",
        "总和", "总计", "合计",
        // Inflected and native-script forms. Only the stems were listed, so "die gesamte Atommasse"
        // and "कुल परमाणु द्रव्यमान" asked for a sum and were answered with a single element's mass.
        "gesamte", "gesamten", "totale", "totala", "totalt",
        "कुल", "کل", "总"
    )

    /** Words asking how many. */
    val COUNT = listOf(
        "how many", "count", "number of", "how much",
        "hur manga", "antal", "antalet",
        "wie viele", "anzahl",
        "cuantos", "cuantas", "numero de", "cantidad",
        "combien", "nombre de",
        "quanti", "quante", "numero di",
        "quantos", "quantas", "numero de",
        "hoeveel", "aantal",
        "ilan", "bilang ng",
        "kitne", "kitni", "sankhya",
        "kitne", "tadad",
        "多少", "几个", "数量",
        "कितनه9", "کتنے", "cuantos hay", "combien y en a", "有多少",
        "کتنے", "کتنی", "کتنا", "کितने", "कितने", "कितनी", "有多少", "多少个",
        // Filipino inflects the counter itself — "ilan" becomes "ilang" before the noun, which is
        // the form every natural phrasing uses ("ilang noble gas ang mayroon").
        "ilang", "gaano karami"
    )

    /** The word "element" itself, for questions about the table rather than about an element. */
    val ELEMENT_WORDS = listOf(
        "element", "elements", "grundamne", "grundamnen", "element", "elemente",
        "elemento", "elementos", "elemenceptif", "elementi", "elemente",
        "तत्व", "عنصر", "元素",
        "عناصر", "عنصر", "तत्व", "तत्वों", "元素"
    )

    /** Phrases introducing a range, paired with the word joining its two bounds. */
    val BETWEEN_WORDS = listOf(
        "between", "from", "in the range",
        "mellan", "zwischen", "entre", "entre", "tra", "fra", "tussen", "sa pagitan",
        "के बीच", "کے درمیان", "之间"
    )

    /** Words joining the two bounds of a range. */
    val RANGE_JOINERS = listOf(
        "and", "to", "och", "till", "und", "bis", "y", "a", "et", "e", "en", "至", "和",
        // Filipino joins the bounds with "at", Hindi with "और", Urdu with "اور" and Chinese
        // colloquially with "到" — none of which were listed, so the upper bound was never found
        // and "between 5 and 10" became a bare lower bound.
        "at", "और", "اور", "到", "ate", "hasta", "fino a"
    )

    /** Negations that invert a subset filter. */
    val NEGATIONS = listOf(
        "not ", "non-", "non ", "aren't", "arent", "isn't", "isnt", "except", "excluding",
        "inte ", "icke-", "nicht ", "kein", "no ", "non ", "nao ", "nie ",
        "hindi ", "नहीं", "نہیں", "不", "非"
    )

    /** Ordinal words selecting a rank other than the first. */
    val RANK_ORDINALS: Map<String, Int> = mapOf(
        "second" to 2, "2nd" to 2, "andra" to 2, "zweit" to 2, "segundo" to 2, "deuxieme" to 2,
        "third" to 3, "3rd" to 3, "tredje" to 3, "dritt" to 3, "tercer" to 3, "troisieme" to 3,
        "fourth" to 4, "4th" to 4, "fjarde" to 4, "viert" to 4, "cuarto" to 4,
        "fifth" to 5, "5th" to 5, "femte" to 5, "funft" to 5, "quinto" to 5,
        "sixth" to 6, "6th" to 6, "seventh" to 7, "7th" to 7,
        "eighth" to 8, "8th" to 8, "ninth" to 9, "9th" to 9, "tenth" to 10, "10th" to 10,
        // German writes the rank as a compound — "das zweitdichteste Element" — and Chinese as a
        // numeral phrase. Neither had an entry, so "the second densest" ranked first.
        "zweitdichteste" to 2, "zweitgrosste" to 2, "zweithochste" to 2, "zweitschwerste" to 2,
        "第二" to 2, "第三" to 3, "第四" to 4, "第五" to 5,
        "segunda" to 2, "seconda" to 2, "segundo elemento" to 2, "tweede" to 2,
        "pangalawa" to 2, "pangalawang" to 2, "दूसरा" to 2, "दूसरे" to 2,
        "دوسرا" to 2, "دوسرے" to 2
    )

    /** Phrases asking for elements sharing a group or period with a named element. */
    val SAME_AS_WORDS = listOf(
        "same group as", "same column as", "same family as", "same period as", "same row as",
        "samma grupp som", "samma period som", "gleiche gruppe wie", "gleiche periode wie",
        "mismo grupo que", "mismo periodo que", "meme groupe que", "meme periode que",
        "stesso gruppo di", "mesmo grupo que", "同一族", "同一周期",
        // Case and article forms. German declines the adjective after a preposition ("in der
        // gleichen Gruppe wie"), Italian contracts the article into the preposition ("dello stesso
        // gruppo del"), and six languages had no entry — so the question resolved the element and
        // the word "group" and was answered with that element's own group number.
        "gleichen gruppe wie", "gleichen periode wie",
        "stesso gruppo del", "stesso gruppo dell", "stesso periodo del",
        "dieselfde groep as", "dieselfde periode as",
        "parehong grupo ng", "parehong periodo ng",
        "समान समूह", "उसी समूह", "समान आवर्त",
        "ہی گروپ", "اسی گروپ", "ہی دور",
        // Anaphoric forms. "What else is in that group", asked after establishing an element's
        // group, is the same question as "which elements are in the same group as iron" — and it
        // was answered by repeating that element's own group number.
        "in that group", "in that period", "in the same group", "in the same period",
        "else is in", "i den gruppen", "i samma grupp", "in dieser gruppe",
        "en ese grupo", "dans ce groupe", "in quel gruppo", "nesse grupo",
        "in daardie groep", "sa grupong iyon", "उस समूह में", "اس گروپ میں", "在那一族"
    )

    /**
     * The four sets an element belongs to, by the words that name them (roadmap 1.7): group,
     * period, block and series ("family"). Read with [SET_DETERMINERS] - "in **its** period", "of
     * **that** group" - to find a set the question takes from an element rather than naming it.
     * A word may carry a short ending: "gruppen", "perioden", "blocket".
     */
    val SET_DIMENSIONS: Map<String, String> = mapOf(
        "group" to "group", "column" to "group", "grupp" to "group", "gruppe" to "group",
        "grupo" to "group", "groupe" to "group", "gruppo" to "group", "groep" to "group",
        "grupong" to "group", "समूह" to "group", "گروپ" to "group", "族" to "group",
        "period" to "period", "row" to "period", "periode" to "period", "periodo" to "period",
        "आवर्त" to "period", "دور" to "period", "周期" to "period",
        "block" to "block", "bloque" to "block", "bloc" to "block", "blocco" to "block",
        "bloco" to "block", "blok" to "block", "ब्लॉक" to "block", "بلاک" to "block", "区" to "block",
        "family" to "series", "series" to "series", "familj" to "series", "serie" to "series",
        "familie" to "series", "familia" to "series", "famille" to "series", "famiglia" to "series",
        "pamilya" to "series", "परिवार" to "series", "خاندان" to "series", "系列" to "series"
    )

    /**
     * What comes before a set's name when the question means an element's own set: a preposition
     * and a demonstrative, a possessive or "same" (roadmap 1.7). Fused forms are listed whole -
     * "nello stesso", "nesse", "del mismo" - and the Han ones are written without the space they
     * never have.
     */
    val SET_DETERMINERS = listOf(
        "in that", "in this", "in its", "in the same", "of that", "of its", "of the same",
        "from that", "from its", "rest of that", "rest of its", "share its",
        "i den", "i denna", "i samma", "i dess", "av samma", "inom samma", "resten av",
        "in dieser", "in diesem", "in derselben", "in demselben", "in der gleichen", "im gleichen",
        "im selben", "in seiner", "in seinem", "aus dieser", "aus derselben", "aus der gleichen",
        "en ese", "en este", "en esa", "en esta", "en su", "en el mismo", "en la misma", "de su",
        "del mismo", "de la misma", "de ese", "de este", "resto de su", "resto del",
        "dans ce", "dans cette", "dans son", "dans sa", "dans le meme", "dans la meme", "de son",
        "de sa", "du meme", "de la meme", "de ce", "reste de son",
        "in quel", "in quella", "in questo", "in questa", "nel suo", "nella sua", "nello stesso",
        "nella stessa", "del suo", "della sua", "dello stesso", "della stessa", "di quel",
        "nesse", "nessa", "neste", "nesta", "no seu", "na sua", "no mesmo", "na mesma", "do seu",
        "da sua", "do mesmo", "da mesma", "desse", "dessa",
        "in daardie", "in hierdie", "in sy", "in dieselfde", "van sy", "van dieselfde", "van daardie",
        "sa parehong", "sa kanyang", "ng parehong", "ng kanyang",
        "उस", "उसी", "इसके", "इसी", "इस",
        "اس", "اسی", "اس کے",
        "那一", "同一", "这一", "这个", "那个", "它的", "该"
    )

    /**
     * "Else", "other", "the rest": a set without the element it was read off (roadmap 1.7). Only a
     * list or a count leaves the element out - "más" and "mais" also make superlatives, and the
     * densest in iron's group may be iron.
     */
    val OTHER_WORDS = listOf(
        "else", "other", "others", "rest",
        "mer", "andra", "annat", "ovriga", "resten",
        "noch", "andere", "anderen", "ubrigen",
        "mas", "otro", "otros", "otra", "otras", "resto", "demas",
        "autre", "autres", "reste",
        "altri", "altre", "altro",
        "outro", "outros", "outra", "outras", "mais",
        "ander", "res", "nog",
        "iba", "ibang", "natitira",
        "और", "अन्य", "बाकी",
        "اور", "دوسرے", "باقی",
        "其他", "其余", "别的", "还有"
    )

    /**
     * The [SERIES_WORDS] surfaces that are plural.
     *
     * "What is a noble gas" asks for the definition; "what are the noble gases" asks for the
     * fifteen-odd members, and only the plural says which. Both open with a definitional frame, so
     * the frame alone routed every one of them to the dictionary — "wat is die edelgasse" and "ano
     * ang mga noble gas" were answered with a paragraph explaining what a noble gas is.
     *
     * Kept as an explicit set rather than a morphological rule, because the plural is formed nine
     * different ways across the twelve languages and two of them mark it with a separate particle.
     */
    val PLURAL_SERIES_WORDS = setOf(
        "noble gases", "adelgaser", "adelgaserna", "edelgase", "edelgasen", "edelgasse",
        "gases nobles", "gases nobres", "gas nobili", "gaz nobles", "mga noble gas",
        "उत्कृष्ट गैसें", "उत्कृष्ट गैसों", "نیک گیسیں", "نیک گیسوں", "惰性气体", "稀有气体",
        "halogens", "halogener", "halogene", "halogenes", "alogeni", "halogenos", "halogenios",
        "हैलोजन", "ہیلوجن", "卤素",
        "alkali metals", "alkalimetalle", "alkalimetaller", "alkalimetallerna", "alkalimetale",
        "metales alcalinos", "metaux alcalins", "metalli alcalini", "metais alcalinos",
        "mga alkali metal", "क्षार धातुओं", "الکلی دھاتوں", "碱金属",
        "alkaline earth metals",
        "transition metals", "oorgangsmetale", "metalli di transizione", "metais de transicao",
        "metaux de transition", "过渡金属",
        "lanthanides", "lanthanoids", "actinides", "metalloids", "nonmetals", "non-metals"
    )

    /**
     * Vocabulary that names one of the app's reference tables rather than an element property.
     *
     * The dataset fallback holds a deliberately high bar when the query names an element, because
     * the element is itself evidence the question is about the element — and relaxing that bar
     * wholesale was measured and rejected: it recovered five dataset answers and lost four
     * must-defer rows.
     *
     * These cues are the missing discriminator. "Standard electrode potential of zinc" names a
     * table the app ships and a topic no element field covers; "what is the weather today" names
     * neither, so the low bar can be granted on this evidence without letting chatter through.
     */
    val DATASET_TOPIC_CUES = listOf(
        "electrode potential", "reduction potential", "oxidation potential", "standard potential",
        "half cell", "half-cell",
        "solubility", "soluble", "insoluble", "dissolves in", "dissolve in",
        "elektrodpotential", "reduktionspotential", "loslighet", "losligt", "loslig",
        "elektrodenpotential", "loslichkeit", "loslich",
        "potencial de electrodo", "solubilidad", "soluble",
        "potentiel d electrode", "solubilite", "soluble",
        "potenziale di elettrodo", "solubilita", "solubile",
        "potencial de eletrodo", "solubilidade", "soluvel",
        "elektrodepotensiaal", "oplosbaarheid",
        "natutunaw sa tubig", "solubility ng",
        "घुलनशीलता", "इलेक्ट्रोड विभव",
        "حل پذیری", "الیکٹروڈ پوٹینشل",
        "溶解度", "电极电位", "标准电极电势"
    )

    /**
     * Words that carry no subject, per language: grammar and the frame a question is asked in.
     *
     * Dataset retrieval scores a row by how much of the query's *content* it covers (roadmap 1.1),
     * and these are what is not content. IDF cannot discount them on its own: the index is reference
     * text, which is declarative, so "what" appears in two documents of ~800 and outweighed
     * "electron" - "what is the weather today" covered the Pauli exclusion principle completely.
     *
     * Proposed by `shared/tools/stopword_candidates.py` from the element descriptions and the
     * assistant's own questions, then reviewed: the frequent *domain* words it also proposes
     * ("atomic", "element", "symbol", "metal") are deliberately absent, because they are what a
     * dataset question is about. Folded like every other entry; the retriever tokenizes them, so
     * they match whatever the tokenizer makes of the query. English is always applied as well,
     * because the reference tables and the dataset gloss are English.
     */
    val STOPWORDS: Map<String, List<String>> = mapOf(
        "en" to listOf(
            "a", "an", "the", "of", "in", "on", "at", "to", "for", "from", "by", "with", "about",
            "and", "or", "as", "into", "than", "that", "this", "these", "those", "it", "its",
            "is", "are", "was", "were", "be", "been", "do", "does", "did", "has", "have", "had",
            "can", "could", "would", "will", "should", "may", "might",
            "what", "which", "who", "whom", "whose", "how", "why", "when", "where",
            "much", "many", "some", "any",
            "i", "me", "my", "you", "your", "we", "us", "our",
            "tell", "show", "give", "explain", "describe", "define", "definition", "meaning", "mean",
            "know", "like", "want", "please", "value", "s",
            "made", "make", "consist", "consists", "use", "used", "uses",
            "more", "else", "other", "others", "again", "also", "another", "next", "continue",
            "further", "anything", "something", "convert"
        ),
        "sv" to listOf(
            "en", "ett", "den", "det", "de", "och", "eller", "i", "pa", "av", "till", "for", "fran",
            "med", "om", "som", "an", "att", "ar", "var", "vara", "har", "hade", "kan", "skulle",
            "vad", "vilken", "vilket", "vilka", "vem", "hur", "varfor", "nar", "var",
            "mycket", "manga", "jag", "mig", "du", "dig", "vi", "oss",
            "beratta", "visa", "ge", "forklara", "beskriv", "definiera", "betyder", "betydelse",
            "vill", "veta", "snalla", "varde", "finns", "mer",
            "gjort", "gjord", "gjorda", "anvands", "anvander",
            "mera", "annat", "andra", "igen", "ocksa", "nasta", "fortsatt", "nagot", "nat",
            "omvandla", "konvertera"
        ),
        "de" to listOf(
            "der", "die", "das", "den", "dem", "des", "ein", "eine", "einen", "einem", "einer",
            "und", "oder", "in", "im", "an", "am", "auf", "zu", "zum", "zur", "von", "vom", "mit",
            "fur", "uber", "als", "es", "ist", "sind", "war", "wird", "wurde", "hat", "haben",
            "kann", "konnen", "was", "welche", "welcher", "welches", "wer", "wie", "warum",
            "wann", "wo", "viel", "viele", "ich", "mir", "mich", "du", "dir", "wir",
            "erzahl", "erzahle", "zeig", "zeige", "gib", "erklar", "erklare", "beschreibe",
            "definiere", "bedeutet", "bedeutung", "mochte", "mochtest", "wissen", "bitte", "wert",
            "gemacht", "besteht", "verwendet", "benutzt",
            "mehr", "weiter", "andere", "anderes", "nochmal", "noch", "auch", "nachste", "etwas",
            "umrechnen", "umwandeln", "rechne"
        ),
        "es" to listOf(
            "el", "la", "los", "las", "un", "una", "unos", "unas", "de", "del", "al", "en", "a",
            "con", "por", "para", "sobre", "y", "o", "que", "como", "se", "es", "son", "fue",
            "era", "esta", "estan", "tiene", "tienen", "ha", "puede",
            "cual", "cuales", "quien", "cuanto", "cuanta", "cuantos", "cuantas", "por que",
            "cuando", "donde", "mi", "me", "yo", "tu", "te", "nos",
            "dime", "habla", "hablame", "muestra", "muestrame", "dame", "explica", "explicame", "describe", "define",
            "significa", "significado", "quiero", "saber", "gustaria", "favor", "valor",
            "hecho", "usa", "usan", "uso", "usado",
            "mas", "otro", "otra", "otros", "otras", "tambien", "siguiente", "continua", "sigue", "algo",
            "convertir", "convierte", "convierta"
        ),
        "fr" to listOf(
            "le", "la", "les", "l", "un", "une", "des", "du", "de", "d", "au", "aux", "en", "dans",
            "sur", "avec", "par", "pour", "et", "ou", "que", "qu", "qui", "quoi", "est", "sont",
            "etait", "a", "ont", "peut", "il", "elle", "c", "ce", "cette",
            "quel", "quelle", "quels", "quelles", "comment", "pourquoi", "quand", "combien",
            "je", "me", "moi", "vous", "tu", "nous",
            "dis", "dites", "parle", "parlez", "montre", "montrez", "donne", "explique", "expliquez", "decris",
            "definis", "signifie", "signification", "veux", "voudrais", "savoir", "plait", "valeur",
            "fait", "faite", "utilise", "sert",
            "plus", "autre", "autres", "encore", "aussi", "suivant", "continue", "quelque", "chose",
            "convertir", "convertis", "convertissez"
        ),
        "it" to listOf(
            "il", "lo", "la", "i", "gli", "le", "l", "un", "uno", "una", "di", "del", "della",
            "dei", "delle", "nel", "nella", "a", "al", "alla", "da", "in", "con", "per", "su",
            // Elided before a vowel: "dell'energia" tokenizes to "dell" and "energia".
            "dell", "nell", "all", "dall", "sull",
            "e", "o", "che", "come", "si", "e", "sono", "era", "fu", "ha", "hanno", "puo",
            "qual", "quale", "quali", "chi", "quanto", "quanti", "perche", "quando", "dove",
            "mi", "me", "io", "tu", "ti", "noi", "dimmi", "parlami", "mostra", "mostrami", "dammi",
            "spiega", "spiegami", "descrivi", "definisci", "significa", "significato",
            "voglio", "vorrei", "sapere", "favore", "valore",
            "fatto", "fatta", "usa", "usato", "uso", "usare",
            "piu", "altro", "altra", "altri", "ancora", "anche", "prossimo", "continua", "qualcosa",
            "convertire", "converti", "convertisci"
        ),
        "pt" to listOf(
            "o", "a", "os", "as", "um", "uma", "de", "do", "da", "dos", "das", "em", "no", "na",
            "nos", "nas", "ao", "com", "por", "para", "sobre", "e", "ou", "que", "como", "se",
            "e", "sao", "foi", "era", "tem", "pode",
            "qual", "quais", "quem", "quanto", "quantos", "por que", "quando", "onde",
            "me", "eu", "voce", "nos",
            "diga", "fale", "fala", "mostre", "de", "explique", "descreva", "defina", "significa", "significado",
            "quero", "gostaria", "saber", "favor", "valor",
            "feito", "feita", "usa", "usado", "uso",
            "mais", "outro", "outra", "outros", "tambem", "proximo", "continue", "algo",
            "converter", "converta", "converte"
        ),
        "af" to listOf(
            "die", "n", "en", "of", "in", "op", "aan", "na", "van", "vir", "met", "oor", "as",
            "is", "was", "het", "kan", "sal", "wat", "watter", "wie", "hoe", "hoekom", "waarom",
            "wanneer", "waar", "hoeveel", "baie", "ek", "my", "jy", "jou", "ons",
            "vertel", "wys", "gee", "verduidelik", "beskryf", "definieer", "beteken", "betekenis",
            "wil", "weet", "asseblief", "waarde", "dit",
            "gemaak", "gebruik", "word",
            "meer", "ander", "weer", "ook", "volgende", "nog", "iets",
            "omskakel", "omsit"
        ),
        "fil" to listOf(
            "ang", "ng", "sa", "si", "ni", "mga", "ay", "at", "o", "na", "ba", "may", "isang",
            "ano", "alin", "sino", "paano", "bakit", "kailan", "saan", "ilan", "gaano",
            "ko", "ako", "akin", "mo", "ikaw", "iyo", "natin", "namin",
            "sabihin", "ipakita", "ibigay", "ipaliwanag", "ilarawan", "kahulugan", "ibig", "sabihin",
            "gusto", "malaman", "alam", "pakiusap", "halaga", "tungkol", "nito", "nga", "po",
            "gawa", "ginagamit", "gamit",
            "pa", "iba", "ulit", "din", "rin", "susunod", "higit",
            "i-convert", "convert", "palitan"
        ),
        "hi" to listOf(
            "का", "की", "के", "को", "में", "से", "पर", "और", "या", "है", "हैं", "था", "थी", "थे",
            "एक", "यह", "वह", "जो", "कि", "भी", "क्या", "कौन", "कौनसा", "कौन सा", "कैसे", "क्यों",
            "कब", "कहाँ", "कितना", "कितने", "कितनी", "मैं", "मुझे", "मेरा", "आप", "आपका", "हम",
            "बताओ", "बताइए", "बताएं", "दिखाओ", "दिखाइए", "समझाइए", "समझाओ", "परिभाषा", "मतलब",
            "अर्थ", "चाहता", "चाहती", "चाहते", "जानना", "कृपया", "मान", "बारे",
            "बना", "बनता", "उपयोग", "इस्तेमाल",
            "ज़्यादा", "अधिक", "दूसरा", "दूसरे", "फिर", "अगला", "कुछ",
            "बदलें", "बदलो", "रूपांतरित"
        ),
        "ur" to listOf(
            "کا", "کی", "کے", "کو", "میں", "سے", "پر", "اور", "یا", "ہے", "ہیں", "تھا", "تھی", "تھے",
            "ایک", "یہ", "وہ", "جو", "کہ", "بھی", "کیا", "کون", "کونسا", "کون سا", "کیسے", "کیوں",
            "کب", "کہاں", "کتنا", "کتنے", "کتنی", "میں", "مجھے", "میرا", "آپ", "آپکا", "ہم",
            "بتائیں", "بتاؤ", "دکھائیں", "دکھاؤ", "سمجھائیں", "تعریف", "مطلب", "معنی",
            "چاہتا", "چاہتی", "چاہتے", "جاننا", "براہ", "کرم", "قدر", "بارے",
            "بنا", "بنتا", "استعمال",
            "مزید", "زیادہ", "دوسرا", "دوسرے", "پھر", "اگلا", "کچھ",
            "تبدیل"
        ),
        "zh" to listOf(
            "的", "是", "了", "吗", "呢", "吧", "在", "和", "与", "或", "有", "这", "那", "一个",
            "什么", "哪个", "哪些", "谁", "怎么", "怎样", "如何", "为什么", "什么时候", "哪里",
            "多少", "几", "我", "你", "您", "我们", "请", "告诉", "显示", "给", "解释", "描述",
            "定义", "意思", "意味着", "想", "知道", "关于", "一下", "值",
            "做", "制成", "用", "使用",
            "更多", "其他", "别的", "还", "再", "也", "下一个",
            "换算", "转换", "转成", "换成"
        )
    )

    /**
     * Localized names for topics that live only in the app's English reference tables.
     *
     * The tables are English — `DatasetIndex` says so — and BM25 is lexical, so a Swedish user
     * asking "vad är stål gjort av" retrieves nothing at all: the row is titled "Steel". The gloss
     * is appended to the *retrieval* query only; the answer is still composed in the user's
     * language and still carries the disclosure that the table itself is English.
     *
     * Small on purpose. It covers the topics users actually ask for by name, not the whole table.
     */
    val DATASET_GLOSS: Map<String, String> = mapOf(
        // Alloys
        "stal" to "steel", "stahl" to "steel", "acero" to "steel", "acier" to "steel",
        "acciaio" to "steel", "aco" to "steel", "staal" to "steel", "asero" to "steel",
        "इस्पात" to "steel", "فولاد" to "steel", "钢" to "steel",
        "massing" to "brass", "messing" to "brass", "laton" to "brass", "laiton" to "brass",
        "ottone" to "brass", "latao" to "brass", "黄铜" to "brass",
        "brons" to "bronze", "bronze" to "bronze", "bronce" to "bronze", "bronzo" to "bronze",
        "青铜" to "bronze",
        // Constants
        "elektronens massa" to "electron mass", "elektronmassa" to "electron mass",
        "elektronenmasse" to "electron mass", "masa del electron" to "electron mass",
        "masse de l electron" to "electron mass", "massa dell elettrone" to "electron mass",
        "massa do eletron" to "electron mass", "elektronmassa se" to "electron mass",
        "इलेक्ट्रॉन द्रव्यमान" to "electron mass", "الیکٹران کی کمیت" to "electron mass",
        "电子质量" to "electron mass",
        "protonens massa" to "proton mass", "protonenmasse" to "proton mass",
        "质子质量" to "proton mass",
        "ljusets hastighet" to "speed of light", "lichtgeschwindigkeit" to "speed of light",
        "velocidad de la luz" to "speed of light", "vitesse de la lumiere" to "speed of light",
        "velocita della luce" to "speed of light", "velocidade da luz" to "speed of light",
        "光速" to "speed of light",
        "gaskonstanten" to "gas constant", "allmanna gaskonstanten" to "gas constant",
        "constante des gaz" to "gas constant", "constante de los gases" to "gas constant",
        "气体常数" to "gas constant",
        "avogadros tal" to "avogadro", "avogadro zahl" to "avogadro",
        "numero de avogadro" to "avogadro", "阿伏伽德罗常数" to "avogadro",
        // The tables' own vocabulary (roadmap 1.1). The rows above are topics; these are the words
        // a question about *any* row is asked with. ("Convert" is not here: it frames a question
        // rather than naming what it is about, so it is a stopword.) Without them "was ist die faraday konstante"
        // covered half its content - "Konstante" is in no English row - and was declined, while
        // French and Spanish "constante" only matched because the suffix fold happens to leave
        // "constant". Words that already fold to the English one are left out.
        "konstante" to "constant", "konstanten" to "constant", "konstant" to "constant",
        "costante" to "constant", "costanti" to "constant", "konstanta" to "constant",
        "स्थिरांक" to "constant", "مستقل" to "constant", "常数" to "constant", "常量" to "constant",
        "formel" to "formula", "formeln" to "formula", "formule" to "formula", "formulas" to "formula",
        "pormula" to "formula", "सूत्र" to "formula", "फ़ॉर्मूला" to "formula", "فارمولا" to "formula",
        "公式" to "formula",
        "gleichung" to "equation", "ekvation" to "equation", "ekvationen" to "equation",
        "ecuacion" to "equation", "equazione" to "equation", "equacao" to "equation",
        "vergelyking" to "equation", "ekwasyon" to "equation", "समीकरण" to "equation",
        "مساوات" to "equation", "方程" to "equation", "方程式" to "equation"
    )

    /** Words asking for a median. */
    val MEDIAN = listOf(
        "median", "mediane", "mediana", "medianen", "mediaan", "中位数", "中位",
        "माध्यिका", "وسطی"
    )

    /**
     * Words that close a compound whose first part names the property, without changing what is
     * asked about it (roadmap 1.5): "elektronegativitets**värdet**", "kokpunkts**temperatur**",
     * "Dichte**unterschied**". `Morphology` splits a compound only into words it knows, and these are
     * the known words that are neither a field nor a statistic.
     */
    val COMPOUND_HEADS = listOf(
        "varde", "temperatur", "skillnad",
        "wert", "unterschied", "differenz",
        "waarde", "temperatuur", "verskil"
    )

    /**
     * Adjectives a superlative affix attaches to, and the superlative the lexicon knows each by
     * (roadmap 1.5). Afrikaans adds -ste ("hardste", "ligste"); Filipino prefixes pinaka-
     * ("pinakamatigas"), with the linker -ng before a noun. Only the stems that imply a property are
     * here: "hoogste" and "pinakamataas" say which way, not what, and are listed in [MOST] whole.
     */
    val SUPERLATIVE_STEMS: Map<String, String> = mapOf(
        "hard" to "hardest", "sag" to "softest", "lig" to "lightest", "swaar" to "heaviest",
        "dig" to "densest", "warm" to "hottest", "elektronegatief" to "most electronegative",
        "matigas" to "hardest", "malambot" to "softest", "mabigat" to "heaviest",
        "siksik" to "densest", "masiksik" to "densest", "mainit" to "hottest",
        "densidad" to "densest", "madensidad" to "densest"
    )

    /**
     * Conversational words the speller never corrects (roadmap 1.6), beside the stopwords, the
     * "yes, go on" words and [DEFER_TO_PERSONALITY]. Reactions and greetings arrive constantly and
     * name nothing, which makes them the worst possible thing to guess about: "more" became boron
     * once already (Windows porting notes, D47). Folded, like every other entry.
     */
    val NEVER_CORRECTED = listOf(
        "nice", "cool", "great", "awesome", "amazing", "wonderful", "interesting", "really", "wow",
        "thanks", "thank", "hello", "goodbye", "love", "good", "fine", "okay", "haha", "lol",
        "tack", "hej", "bra", "danke", "hallo", "gracias", "hola", "merci", "bonjour", "grazie",
        "ciao", "obrigado", "obrigada", "dankie", "salamat", "kumusta", "shukriya", "namaste"
    )

    /** Leading words that mark a query as a filtered list rather than a lookup. */
    val WHICH = listOf(
        "which", "what", "list", "show me", "find", "all",
        "vilka", "vilket", "lista", "visa", "alla",
        "welche", "welches", "liste", "zeige", "alle",
        "cuales", "cual", "lista", "muestra", "todos",
        "quels", "quelles", "liste", "montre", "tous",
        "quali", "quale", "elenco", "mostra", "tutti",
        "quais", "qual", "lista", "mostre", "todos",
        "watter", "lys", "wys", "alle",
        "alin", "aling", "ipakita", "lahat",
        "kaun", "kaunse", "suchi", "sabhi",
        "kaun", "konsa", "fehrist", "tamam",
        "कौन", "कौन सा", "कौन से", "कौनसा",
        "کون", "کون سا", "کونسا",
        "哪些", "哪个", "列出", "全部", "所有",
        "وسطی", "माध्यिका", "中位数",
        // Spanish and Urdu select with a word that cannot be listed bare. Spanish "qué" folds to
        // "que", which is also its comparison particle, and Urdu "کس" is a one-syllable oblique
        // that appears all over the language — so both are listed only in the phrases where they
        // unambiguously open a question about elements. Without these, "qué elemento tiene el
        // punto de ebullición más alto" and "کس عنصر کا نقطہ ابال سب سے زیادہ ہے" were declined
        // outright, while their "cuál"/"کون سا" synonyms worked.
        "que elemento", "que elementos", "کس عنصر", "کن عناصر",
        "فہرست", "सूची",
        // Imperative list openers. Only the noun form of each was listed ("elenco", "lista"), so
        // "elenca i metalli alcalini" and "ilista ang mga alkali metal" named a family and were
        // still not read as asking for its members.
        "elenca", "elencare", "ilista", "lys", "liste", "listar", "liste die", "auflisten",
        "mostrami", "enumera"
    )

    /**
     * Words that genuinely select *between* candidates.
     *
     * Deliberately not [WHICH], which contains "what" and is therefore true for "what is its
     * density" — using that as a selection signal turned every ordinary follow-up into a
     * comparison. These are the words that only appear when the user is choosing between things.
     */
    val SELECTIVE = listOf(
        "which", "whichever",
        "vilket", "vilken", "vilka",
        "welches", "welche", "welcher",
        "quel", "quelle", "lequel",
        "cual", "cuales",
        "quale", "quali",
        "qual", "quais",
        "watter", "alin", "aling",
        "kaun", "kaunsa", "konsa",
        "कौन", "कौन सा", "कौन से",
        "کون", "کون سا",
        "哪个", "哪种", "哪一个",
        "que elemento", "que elementos", "کس عنصر", "کن عناصر"
    )

    /** Subset names mapped to the series they select. */
    val SERIES_WORDS: Map<String, Set<SeriesId>> = mapOf(
        "gaz nobles" to setOf(SeriesId.NOBLE_GAS),
        "gaz noble" to setOf(SeriesId.NOBLE_GAS),
        "edelgasse" to setOf(SeriesId.NOBLE_GAS),
        "noble gas" to setOf(SeriesId.NOBLE_GAS),
        "mga noble gas" to setOf(SeriesId.NOBLE_GAS),
        "उत्कृष्ट गैस" to setOf(SeriesId.NOBLE_GAS),
        "उत्कृष्ट गैसें" to setOf(SeriesId.NOBLE_GAS),
        "نیک گیس" to setOf(SeriesId.NOBLE_GAS),
        "نیک گیسیں" to setOf(SeriesId.NOBLE_GAS),
        "oorgangsmetale" to setOf(SeriesId.TRANSITION_METAL),
        "metalli di transizione" to setOf(SeriesId.TRANSITION_METAL),
        "metais de transicao" to setOf(SeriesId.TRANSITION_METAL),
        "transition metals" to setOf(SeriesId.TRANSITION_METAL),
        "संक्रमण धातु" to setOf(SeriesId.TRANSITION_METAL),
        "منتقلی دھات" to setOf(SeriesId.TRANSITION_METAL),
        "过渡金属" to setOf(SeriesId.TRANSITION_METAL),
        "alkali metal" to setOf(SeriesId.ALKALI_METAL),
        "alkali metals" to setOf(SeriesId.ALKALI_METAL),
        "alkalimetall" to setOf(SeriesId.ALKALI_METAL),
        "alkalimetalle" to setOf(SeriesId.ALKALI_METAL),
        "alkaline earth" to setOf(SeriesId.ALKALINE_EARTH_METAL),
        "alkaline earth metal" to setOf(SeriesId.ALKALINE_EARTH_METAL),
        "alkaline earth metals" to setOf(SeriesId.ALKALINE_EARTH_METAL),
        "jordalkalimetall" to setOf(SeriesId.ALKALINE_EARTH_METAL),
        "transition metal" to setOf(SeriesId.TRANSITION_METAL),
        "transition metals" to setOf(SeriesId.TRANSITION_METAL),
        "overgangsmetall" to setOf(SeriesId.TRANSITION_METAL),
        "ubergangsmetall" to setOf(SeriesId.TRANSITION_METAL),
        "metal de transicion" to setOf(SeriesId.TRANSITION_METAL),
        "metaux de transition" to setOf(SeriesId.TRANSITION_METAL),
        "过渡金属" to setOf(SeriesId.TRANSITION_METAL),
        "post-transition metal" to setOf(SeriesId.POST_TRANSITION_METAL),
        "post transition metal" to setOf(SeriesId.POST_TRANSITION_METAL),
        "metalloid" to setOf(SeriesId.METALLOID),
        "metalloids" to setOf(SeriesId.METALLOID),
        "halbmetall" to setOf(SeriesId.METALLOID),
        "noble gas" to setOf(SeriesId.NOBLE_GAS),
        "noble gases" to setOf(SeriesId.NOBLE_GAS),
        "adelgas" to setOf(SeriesId.NOBLE_GAS),
        // Swedish and German definite plurals. Subset names are matched on word boundaries, so
        // "ädelgaserna" — the form a Swedish speaker actually writes — does not match "adelgas"
        // and "Vilka är ädelgaserna?" was answered with a single-element dump instead of a list.
        "adelgaser" to setOf(SeriesId.NOBLE_GAS),
        "adelgaserna" to setOf(SeriesId.NOBLE_GAS),
        "edelgas" to setOf(SeriesId.NOBLE_GAS),
        "edelgase" to setOf(SeriesId.NOBLE_GAS),
        "edelgasen" to setOf(SeriesId.NOBLE_GAS),
        "edelgasse" to setOf(SeriesId.NOBLE_GAS),
        "gas noble" to setOf(SeriesId.NOBLE_GAS),
        "惰性气体" to setOf(SeriesId.NOBLE_GAS),
        "稀有气体" to setOf(SeriesId.NOBLE_GAS),
        "halogen" to setOf(SeriesId.HALOGEN),
        "halogens" to setOf(SeriesId.HALOGEN),
        "halogener" to setOf(SeriesId.HALOGEN),
        "halogene" to setOf(SeriesId.HALOGEN),
        "卤素" to setOf(SeriesId.HALOGEN),
        "镧系" to setOf(SeriesId.LANTHANOID),
        "镧系元素" to setOf(SeriesId.LANTHANOID),
        "锕系" to setOf(SeriesId.ACTINIDE),
        "lantanidi" to setOf(SeriesId.LANTHANOID),
        "lantanidos" to setOf(SeriesId.LANTHANOID),
        "lantanideos" to setOf(SeriesId.LANTHANOID),
        "lanthanoide" to setOf(SeriesId.LANTHANOID),
        "lanthanides" to setOf(SeriesId.LANTHANOID),
        "lantaniderna" to setOf(SeriesId.LANTHANOID),
        "lantaniede" to setOf(SeriesId.LANTHANOID),
        "लैंथेनाइड" to setOf(SeriesId.LANTHANOID),
        "لینتھانائیڈ" to setOf(SeriesId.LANTHANOID),
        "lanthanide" to setOf(SeriesId.LANTHANOID),
        "lanthanides" to setOf(SeriesId.LANTHANOID),
        "lanthanoid" to setOf(SeriesId.LANTHANOID),
        "lanthanoids" to setOf(SeriesId.LANTHANOID),
        "lantanid" to setOf(SeriesId.LANTHANOID),
        "actinide" to setOf(SeriesId.ACTINIDE),
        "actinides" to setOf(SeriesId.ACTINIDE),
        "aktinid" to setOf(SeriesId.ACTINIDE),
        // ---- Halogens and alkali metals, outside English -------------------------------------
        // Only the English and German spellings were listed, so "quali elementi sono alogeni" and
        // "क्षार धातुओं की सूची दें" resolved no subset and the whole question was declined. Every
        // one of these is the ordinary way to name the family in that language.
        // Plural family names. The singular was listed and the plural was not, which is the form
        // every "which elements are …" question uses.
        "gases nobles" to setOf(SeriesId.NOBLE_GAS),
        "gases nobres" to setOf(SeriesId.NOBLE_GAS),
        "gas nobili" to setOf(SeriesId.NOBLE_GAS),
        "gas nobile" to setOf(SeriesId.NOBLE_GAS),
        "gaz nobles" to setOf(SeriesId.NOBLE_GAS),
        "alogeni" to setOf(SeriesId.HALOGEN),
        "alogeno" to setOf(SeriesId.HALOGEN),
        "halogenos" to setOf(SeriesId.HALOGEN),
        "halogeno" to setOf(SeriesId.HALOGEN),
        "halogenios" to setOf(SeriesId.HALOGEN),
        "halogenes" to setOf(SeriesId.HALOGEN),
        "हैलोजन" to setOf(SeriesId.HALOGEN),
        "ہیلوجن" to setOf(SeriesId.HALOGEN),
        "alkalimetaller" to setOf(SeriesId.ALKALI_METAL),
        "alkalimetallerna" to setOf(SeriesId.ALKALI_METAL),
        "alkalimetalle" to setOf(SeriesId.ALKALI_METAL),
        "alkalimetale" to setOf(SeriesId.ALKALI_METAL),
        "metales alcalinos" to setOf(SeriesId.ALKALI_METAL),
        "metal alcalino" to setOf(SeriesId.ALKALI_METAL),
        "metaux alcalins" to setOf(SeriesId.ALKALI_METAL),
        "metal alcalin" to setOf(SeriesId.ALKALI_METAL),
        "metalli alcalini" to setOf(SeriesId.ALKALI_METAL),
        "metallo alcalino" to setOf(SeriesId.ALKALI_METAL),
        "metais alcalinos" to setOf(SeriesId.ALKALI_METAL),
        "alkali metal" to setOf(SeriesId.ALKALI_METAL),
        "mga alkali metal" to setOf(SeriesId.ALKALI_METAL),
        "क्षार धातु" to setOf(SeriesId.ALKALI_METAL),
        "क्षार धातुओं" to setOf(SeriesId.ALKALI_METAL),
        "الکلی دھات" to setOf(SeriesId.ALKALI_METAL),
        "الکلی دھاتوں" to setOf(SeriesId.ALKALI_METAL),
        "碱金属" to setOf(SeriesId.ALKALI_METAL),
        "उत्कृष्ट गैसों" to setOf(SeriesId.NOBLE_GAS),
        "نیک گیسوں" to setOf(SeriesId.NOBLE_GAS),
        "nonmetal" to setOf(SeriesId.REACTIVE_NONMETAL, SeriesId.OTHER_NONMETAL),
        "nonmetals" to setOf(SeriesId.REACTIVE_NONMETAL, SeriesId.OTHER_NONMETAL),
        "non-metal" to setOf(SeriesId.REACTIVE_NONMETAL, SeriesId.OTHER_NONMETAL),
        "non-metals" to setOf(SeriesId.REACTIVE_NONMETAL, SeriesId.OTHER_NONMETAL),
        "ickemetall" to setOf(SeriesId.REACTIVE_NONMETAL, SeriesId.OTHER_NONMETAL),
        "nichtmetall" to setOf(SeriesId.REACTIVE_NONMETAL, SeriesId.OTHER_NONMETAL),
        "非金属" to setOf(SeriesId.REACTIVE_NONMETAL, SeriesId.OTHER_NONMETAL)
    )

    /**
     * Concepts the element data has no field for, so the planner must decline them and let the
     * bespoke handlers answer. Reactivity is scored from group and position, not stored.
     */
    /**
     * Small talk, quizzes and games — conversational turns the grounded engine must never claim.
     *
     * Without this the dataset-retrieval fallback answers them: "quiz me" scored high enough
     * against the constants table to be answered with the mass of an electron, and "tell me a
     * joke" and "write me a poem" went the same way. Retrieval has no way to know that a query
     * is not a question about chemistry at all, so the deny-list has to be explicit.
     */
    val DEFER_TO_PERSONALITY = listOf(
        // Quizzes, tests and games
        "quiz", "test me", "ask me", "play a game", "lets play", "let s play", "game",
        "fragesport", "fraga mig", "testa mig", "ge mig en fraga", "spel", "spela",
        "quiz mich", "teste mich", "spiel", "spielen",
        "interroge moi", "hazme una pregunta", "pregunta", "juego", "gioco", "jogo",
        "测验", "游戏", "quizmo", "toets", "pagsusulit",
        // Greetings, thanks and farewells
        "hello", "hi there", "hey", "good morning", "good afternoon", "good evening",
        "thanks", "thank you", "bye", "goodbye", "see you",
        "hej", "hejsan", "god morgon", "tack", "hej da",
        "hallo", "guten morgen", "guten tag", "danke", "tschuss", "auf wiedersehen",
        "bonjour", "merci", "au revoir", "hola", "gracias", "adios",
        "ciao", "grazie", "ola", "obrigado", "goeie more", "dankie",
        "kumusta", "salamat", "namaste", "dhanyavaad", "salam", "shukriya",
        "你好", "谢谢", "再见",
        // Jokes, facts and other chit-chat
        "joke", "fun fact", "tell me a fact", "give me a fact", "something interesting",
        "surprise me", "what can you do", "help me", "who are you",
        // Asking what the assistant can do is a question about the app, not about chemistry, and
        // the answer is the feature overview the personality layer holds. The grounded engine has
        // to decline it in every language or it never gets there — and it *will* claim it, because
        // "vilka funktioner har du" and "quali funzioni" both look like ordinary questions.
        "what do you do", "what are you able", "how can you help", "what can i ask",
        "what can you help", "how to use", "how do i use", "what features", "capabilities",
        "vad kan du gora", "vad kan du hjalpa", "vilka funktioner", "hur anvander jag",
        "was kannst du", "wobei kannst du", "welche funktionen", "wie benutze ich",
        "que puedes hacer", "en que puedes ayudar", "que funciones", "como se usa",
        "que peux-tu faire", "que sais-tu faire", "quelles fonctionnalites",
        "cosa sai fare", "cosa puoi fare", "quali funzioni", "come si usa",
        "o que voce pode fazer", "quais funcoes", "como usar",
        "wat kan jy doen", "watter funksies", "hoe gebruik ek",
        "ano ang kaya mong gawin", "ano ang magagawa mo", "paano gamitin",
        "क्या कर सकते हो", "आप क्या कर सकते हैं", "कौन सी सुविधाएं", "कैसे उपयोग करें",
        "کیا کر سکتے ہو", "آپ کیا کر سکتے ہیں", "کون سی خصوصیات", "کیسے استعمال",
        "你能做什么", "你会做什么", "你可以做什么", "有哪些功能", "怎么使用",
        "skamt", "kul fakta", "roligt", "berätta nagot intressant", "vad kan du gora", "hjalp",
        "witz", "spass", "was kannst du", "hilfe",
        "blague", "chiste", "barzelletta", "piada", "grap",
        "笑话", "有趣"
    )

    /**
     * Questions about usage, discovery, origin and biological role.
     *
     * These are narrative: the answer is prose drawn from the element's description, not a stored
     * field. They matter here because of what happens when they are *not* recognised — the query
     * names an element, resolves no field, and slot inheritance hands it whatever field the
     * previous turn used. That is what answered "Vad används titan till" with titanium's atomic
     * number, and "Användning av Titan" with its crustal abundance.
     *
     * `discovered_by` and `year_discovered` are deliberately absent: those *are* stored fields,
     * and are handled by the resolver's cognate list instead.
     */
    val NARRATIVE_INTENTS = listOf(
        "used for", "use of", "uses of", "usage", "used in", "used to", "application",
        "applications", "what is it for", "good for",
        // Swedish and German put the subject between the verb and its particle — "vad *används
        // titan till*" — so the two-word phrase never appears contiguously. The verb alone is a
        // safe marker: "används" and "verwendet" occur in little else.
        "anvandning", "anvands", "anvander", "anvandningsomraden",
        "verwendung", "verwendet", "wofur wird", "anwendung",
        "utilisation", "utilise", "sert a", "usage",
        "uso", "usos", "se usa", "utiliza", "para que sirve", "serve",
        "utilizzo", "usato", "gebruik", "ginagamit",
        "upyog", "istemal", "用途", "用于",
        // Biological role
        "biological role", "in the body", "for the body", "essential for life",
        "biologisk roll", "i kroppen", "biologische rolle", "role biologique",
        "papel biologico", "ruolo biologico", "生物作用",
        // Etymology and naming
        "name come from", "come from", "named after", "why is it called", "origin of the name",
        "etymology",
        "varifran kommer namnet", "namnet kommer", "varfor kallas", "uppkallad efter",
        "woher kommt der name", "benannt nach", "warum heisst",
        "origine du nom", "origen del nombre", "origine del nome", "名字的由来",
        "come from", "comes from", "came from", "origin of the name", "name origin",
        "etymology", "etymologically", "named after", "why is it called", "where does the name",
        "etymologi", "namnets ursprung", "uppkallad efter", "herkunft des namens",
        "etymologie", "etimologia", "origen del nombre"
    )

    /**
     * Discourse markers that introduce a second, independent question.
     *
     * "…och sen densitet av väte" and "…Furthermore, what is the density of iron" are both second
     * questions, but neither tail opens with a question word, so the splitter left the whole query
     * whole and it was planned as a two-element comparison.
     */
    val DISCOURSE_MARKERS = listOf(
        "furthermore", "additionally", "in addition", "moreover", "besides", "next",
        "sen", "sedan", "dessutom", "vidare", "darefter",
        "ausserdem", "zusatzlich", "weiterhin", "danach",
        "de plus", "en outre", "ensuite", "puis",
        "ademas", "adicionalmente", "luego", "despues",
        "inoltre", "poi", "alem disso", "depois",
        "verder", "bukod pa", "iske alawa", "此外", "另外", "然后"
    )

    val UNBACKED_CONCEPTS = listOf(
        // Reactivity is scored from group and position, not stored.
        "reactive", "reactivity", "reaktiv", "reaktivitet", "reaktivaste", "reaktivitat",
        "reactivo", "reactividad", "reactif", "reactivite", "reattivo", "reattivita",
        "reativo", "reatividade", "reaktief", "reaktibo", "活泼", "反应性",
        // What happens when substances react is chemistry, not a field lookup. Without this,
        // "sodium and chlorine react" names two elements and would be answered as a
        // side-by-side property comparison instead.
        "react", "reaction", "reagera", "reaktion", "reagieren", "reagir", "reaccionar",
        "reagire", "reazione", "reaccion", "reaction", "प्रतिक्रिया", "अभिक्रिया",
        "radd-e-amal", "反应", "fanying", "reaksyon",
        // Similarity is a judgement over several properties, not a stored value.
        "similar", "liknar", "liknande", "ahnlich", "similaire", "parecido", "simile",
        "semelhante", "soortgelyk", "katulad", "समान", "相似"
    )

    /**
     * Words selecting a whole family of properties rather than a single one.
     *
     * The legacy handler had branches that returned several related fields together — asking
     * about "thermal properties" gave fusion heat, vaporization heat, specific heat and
     * conductivity in one answer. These preserve that.
     */
    val CATEGORY_WORDS: Map<String, com.jlindemann.science.ai.data.FieldCategory> = mapOf(
        "thermal" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "thermodynamic" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "heat" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "termisk" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "termodynamisk" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "thermisch" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "termico" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "thermique" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "热" to com.jlindemann.science.ai.data.FieldCategory.THERMO,

        "electromagnetic" to com.jlindemann.science.ai.data.FieldCategory.ELECTROMAGNETIC,
        "magnetic properties" to com.jlindemann.science.ai.data.FieldCategory.ELECTROMAGNETIC,
        "electrical properties" to com.jlindemann.science.ai.data.FieldCategory.ELECTROMAGNETIC,
        "elektromagnetisk" to com.jlindemann.science.ai.data.FieldCategory.ELECTROMAGNETIC,
        "elektromagnetisch" to com.jlindemann.science.ai.data.FieldCategory.ELECTROMAGNETIC,
        "electromagnetico" to com.jlindemann.science.ai.data.FieldCategory.ELECTROMAGNETIC,
        "电磁" to com.jlindemann.science.ai.data.FieldCategory.ELECTROMAGNETIC,

        "mechanical" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "elastic" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "mekanisk" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "mechanisch" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "mecanico" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "mecanique" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "机械" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        // Agreement forms and the six languages with no entry at all. "Propiedades mecánicas" is
        // how the question is actually asked; only the masculine singular "mecánico" was listed.
        "mecanicas" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "mecanicos" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "meccaniche" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "meccanico" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "meganiese" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "mekanikal" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "यांत्रिक" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,
        "میکانکی" to com.jlindemann.science.ai.data.FieldCategory.MECHANICAL,

        // The identity block — symbol, number, name, family. "Identity of gold" named the category
        // the registry already has and resolved nothing, because no word mapped to it.
        "identity" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "identification" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "identitet" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "identitat" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "identidad" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "identite" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "identita" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "identidade" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "पहचान" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "شناخت" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,
        "身份" to com.jlindemann.science.ai.data.FieldCategory.IDENTITY,

        "atomic properties" to com.jlindemann.science.ai.data.FieldCategory.ATOMIC,
        "atomara" to com.jlindemann.science.ai.data.FieldCategory.ATOMIC,
        "atomare" to com.jlindemann.science.ai.data.FieldCategory.ATOMIC,
        "原子性质" to com.jlindemann.science.ai.data.FieldCategory.ATOMIC,

        "crystal properties" to com.jlindemann.science.ai.data.FieldCategory.CRYSTAL,
        "nuclear properties" to com.jlindemann.science.ai.data.FieldCategory.NUCLEAR,

        "crystallographic" to com.jlindemann.science.ai.data.FieldCategory.CRYSTAL,
        "kristallografisk" to com.jlindemann.science.ai.data.FieldCategory.CRYSTAL,

        "abundance" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "where is it found" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "where is" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        // "where is gold found" already worked; these are the phrasings that did not, and each was
        // left unplannable rather than answered wrongly — the engine declined and the narrative
        // handler produced an overview instead of the nine abundance figures.
        "where does" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "where can" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "how common" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "how abundant" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "occur" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "forekomst" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "var finns" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "vart finns" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "hur vanligt" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "vorkommen" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "wo kommt" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "wo findet" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "abundancia" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "donde se encuentra" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "abondance" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "ou trouve" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "onde se encontra" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "dove si trova" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "丰度" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,

        // The phrasing each language's own "Where is %1$s found?" suggestion chip uses. Six of
        // the twelve had no entry that could match it, so tapping the chip was declined in
        // Portuguese, Hindi, Urdu, Chinese, Afrikaans and Filipino. Portuguese puts the element
        // between "onde" and the participle, so the participle carries it.
        "encontrado" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "encontrada" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "कहाँ मिलता" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "कहां मिलता" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "کہاں پایا" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "在哪里找到" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "哪里找到" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "waar kom" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "saan matatagpuan" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "matatagpuan" to com.jlindemann.science.ai.data.FieldCategory.ABUNDANCE,
        "propiedades termicas" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "proprieta termiche" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "propriedades termicas" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "termiese eienskappe" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "thermal properties" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "तापीय गुण" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "حرارتی خصوصیات" to com.jlindemann.science.ai.data.FieldCategory.THERMO,
        "热学性质" to com.jlindemann.science.ai.data.FieldCategory.THERMO
    )

    /** Words that ask for a narrative overview, which the engine leaves to the personality layer. */
    val OVERVIEW_WORDS = listOf(
        "tell me about", "what is", "who is", "describe", "overview", "summary", "explain",
        "berätta om", "beratta om", "vad ar", "erzahl mir", "was ist", "beschreibe",
        "hablame de", "que es", "parle moi de", "qu est ce que", "parlami di", "cos e",
        "fale sobre", "o que e", "vertel my van", "wat is", "sabihin mo sa akin",
        "batao", "bataye", "介绍", "是什么"
    )

    /** Words asking about an element's isotopes. */
    val ISOTOPE_WORDS = listOf(
        "isotope", "isotopes", "half life", "half-life", "halflife", "nuclide", "decay",
        "isotop", "isotoper", "halveringstid", "sonderfall",
        "isotope", "halbwertszeit", "zerfall",
        "isotopo", "isotopos", "vida media", "desintegracion",
        "isotope", "demi-vie", "desintegration",
        "isotopi", "tempo di dimezzamento", "decadimento",
        "isotopos", "meia-vida", "decaimento",
        "isotoop", "halfleeftyd", "isotopo", "kalahating buhay",
        "समस्थानिक", "अर्ध आयु",
        // The word Urdu's own "Isotopes of %1$s" chip uses; the list had only the
        // transliteration, so the chip named something the planner could not find.
        "ہم جا", "ہم جاء", "آاइسوٹوپ", "نصف زندگی",
        "同位素", "半衰期", "衰变",
        // "How long does plutonium 239 last" is a half-life question that never says "half-life".
        // The frame is what carries it; the query resolved no field and was declined outright.
        "how long does", "how long is", "how long do", "how long will",
        "hur lange", "wie lange", "combien de temps", "cuanto dura", "quanto dura",
        "quanto tempo", "hoe lank", "gaano katagal", "कितने समय", "کتنی دیر", "能持续多久",
        "stable", "unstable", "stability", "decays",
        "stabil", "stabilt", "instabil", "sonderfallt", "zerfallt", "estable", "stabile",
        "isotopi", "isotopo", "isotopos", "isotopen", "isotope", "समस्थानिक", "آئسوٹوپ", "同位素"
    )

    /** Words asking whether an element is hazardous. */
    val SAFETY_WORDS = listOf(
        "safe", "safety", "danger", "dangerous", "hazard", "hazardous", "toxic", "toxicity",
        "poisonous", "harmful", "nfpa", "flammable", "corrosive",
        "saker", "sakerhet", "farlig", "fara", "giftig", "brandfarlig",
        "sicher", "sicherheit", "gefahrlich", "gefahr", "giftig", "entzundlich",
        "seguro", "seguridad", "peligroso", "peligro", "toxico", "inflamable",
        "sur", "securite", "dangereux", "danger", "toxique", "inflammable",
        "sicuro", "sicurezza", "pericoloso", "pericolo", "tossico", "infiammabile",
        "seguro", "seguranca", "perigoso", "perigo", "toxico", "inflamavel",
        "veilig", "gevaarlik", "giftig", "ligtas", "mapanganib", "nakakalason",
        "खतरनाक", "जहरीला", "सुरक्षित", "خطرناک", "زہریلا", "محفوظ",
        "危险", "有毒", "安全", "易燃",
        // "what are the risks of handling caesium" is a safety question that named no hazard word,
        // so it was declined outright rather than answered from the NFPA ratings.
        "risk", "risks", "risker", "riesgo", "riesgos", "risiko", "risque", "rischio", "risco",
        "风险",
        "危险", "有毒", "安全吗", "خطرناک", "زہریلا",
        "farligt", "gefahrliche", "pericoloso", "pericolosa", "perigoso", "perigosa", "gevaarlik", "delikado", "mapanganib", "खतरनाक", "خطرناک", "危险吗", "有毒吗"
    )

    /**
     * Words asking to see an element's emission spectrum.
     *
     * Its own shape rather than a field: the app stores the spectrum as an image per element and
     * holds no wavelengths at all, so there is nothing to look up and the answer is the picture.
     * Without this, "what does the emission spectrum of iron look like" resolved `appearance` and
     * described the metal's colour.
     */
    val SPECTRUM_WORDS = listOf(
        "emission spectrum", "emission spectra", "emission line", "emission lines",
        "spectral line", "spectral lines", "spectrum", "spectra",
        "emissionsspektrum", "emissionslinjer", "spektrallinjer", "spektrum",
        "emissionsspektren", "spektrallinien", "spektrallinien",
        "espectro de emision", "lineas espectrales", "espectro",
        "spectre d emission", "raies spectrales", "spectre",
        "spettro di emissione", "righe spettrali", "spettro",
        "espectro de emissao", "linhas espectrais",
        "emissiespektrum", "spektraallyne",
        "espektro ng emisyon", "mga linya ng spektrum",
        "उत्सर्जन स्पेक्ट्रम", "स्पेक्ट्रम", "वर्णक्रम",
        "اخراجی طیف", "طیف", "طیفی لکیریں",
        "发射光谱", "光谱", "谱线"
    )

    /** Words asking for a formula's molar mass. */
    val MOLAR_MASS_WORDS = listOf(
        "molar mass", "molecular mass", "molecular weight", "formula mass", "formula weight",
        "molmassa", "molmasse", "molare masse", "massa molare", "masa molar", "masse molaire",
        "massa molar", "molere massa", "molar na masa", "मोलर द्रव्यमान", "مولر ماس", "摩尔质量"
    )

    /** Words asking for the percentage breakdown of a compound. */
    val COMPOSITION_WORDS = listOf(
        "percentage composition", "percent composition", "composition of", "mass percent",
        "percentage of", "made up of", "sammansattning", "zusammensetzung",
        "composicion", "composition", "composizione", "composicao", "samestelling",
        "komposisyon", "संघटन", "ترکیب", "组成", "百分比组成",
        // One element's share, "mass percent of oxygen in water" (roadmap 2.8).
        "percent by mass", "percentage by mass", "mass percentage", "mass fraction", "masshalt",
        "massprocent", "viktprocent", "massenanteil", "massenprozent", "porcentaje en masa",
        "pourcentage massique", "pourcentage en masse", "percentuale in massa", "porcentagem em massa",
        "percentagem em massa", "massapercentage", "massaprocent", "porsyento ayon sa masa",
        "द्रव्यमान प्रतिशत", "کمیتی فیصد", "质量分数", "质量百分比"
    )

    /** Words asking for an empirical formula, the simplest whole-number ratio (roadmap 2.8). */
    val EMPIRICAL_WORDS = listOf(
        "empirical formula", "simplest formula", "empirisk formel", "enklaste formel",
        "empirische formel", "verhaltnisformel", "formula empirica", "formule empirique",
        "formula minima", "empirische formule", "empirikal na pormula", "pinakasimpleng pormula",
        "मूलानुपाती सूत्र", "आनुभविक सूत्र", "تجربی فارمولا", "سادہ ترین فارمولا", "最简式", "实验式"
    )

    /** Words asking for a molecular formula, which needs a molar mass beside the ratio (roadmap 2.8). */
    val MOLECULAR_FORMULA_WORDS = listOf(
        "molecular formula", "molekylformel", "summenformel", "molekularformel", "formula molecular",
        "formule moleculaire", "formula molecolare", "molecuulformule", "molekular na pormula",
        "आण्विक सूत्र", "आणविक सूत्र", "سالمی فارمولا", "分子式"
    )

    /** Words asking about neutron counts. */
    val NEUTRON_WORDS = listOf(
        "neutron", "neutrons", "neutroner", "neutronen", "neutrones", "neutroni",
        "neutrões", "neutrone", "न्यूट्रॉन", "نیوٹران", "中子"
    )

    /** Words asking about moles or particle counts. */
    val MOLE_WORDS = listOf(
        "mole", "moles", "mol", "avogadro", "atoms in", "particles",
        "molekyler", "teilchen", "moles", "molecole", "मोल", "مول", "摩尔", "阿伏伽德罗",
        // Plurals the languages actually write: Italian "2 moli di carbonio", Portuguese "2 mols".
        "moli", "mols", "mole di", "atomi in", "atomos em", "atome in",
        // "How many atoms are in 12 g of carbon" says no mole at all.
        "atoms are in", "atoms are there in", "molecules are in", "molecules are there in", "atomer finns", "atomer i", "atomer ar det i"
    )

    /**
     * Compounds users name in words rather than writing the formula, and that are not a cation
     * followed by an anion: molecules, acids and household names. Salts are not listed here; they
     * are composed from [ANION_NAMES] and the element names (roadmap 1.2), see
     * `EntityResolver.scanCompounds`.
     */
    val COMMON_COMPOUNDS: Map<String, String> = mapOf(
        "water" to "H2O", "vatten" to "H2O", "wasser" to "H2O", "agua" to "H2O",
        "eau" to "H2O", "acqua" to "H2O", "tubig" to "H2O", "पानी" to "H2O", "پانی" to "H2O",
        "水" to "H2O",
        "carbon dioxide" to "CO2", "koldioxid" to "CO2", "kohlendioxid" to "CO2",
        "kohlenstoffdioxid" to "CO2", "dioxido de carbono" to "CO2", "dioxyde de carbone" to "CO2",
        "anidride carbonica" to "CO2", "biossido di carbonio" to "CO2", "koolstofdioksied" to "CO2",
        "कार्बन डाइऑक्साइड" to "CO2", "کاربن ڈائی آکسائیڈ" to "CO2", "二氧化碳" to "CO2",
        "carbon monoxide" to "CO", "kolmonoxid" to "CO", "kohlenmonoxid" to "CO",
        "kohlenstoffmonoxid" to "CO", "monoxido de carbono" to "CO", "monoxyde de carbone" to "CO",
        "monossido di carbonio" to "CO", "koolstofmonoksied" to "CO", "一氧化碳" to "CO",
        "sulfur dioxide" to "SO2", "sulphur dioxide" to "SO2", "svaveldioxid" to "SO2",
        "schwefeldioxid" to "SO2", "二氧化硫" to "SO2",
        "nitrogen dioxide" to "NO2", "kvavedioxid" to "NO2", "stickstoffdioxid" to "NO2",
        "二氧化氮" to "NO2",
        "hydrogen peroxide" to "H2O2", "vateperoxid" to "H2O2", "wasserstoffperoxid" to "H2O2",
        "peroxido de hidrogeno" to "H2O2", "peroxyde d hydrogene" to "H2O2",
        "perossido di idrogeno" to "H2O2", "peroxido de hidrogenio" to "H2O2", "过氧化氢" to "H2O2",
        "table salt" to "NaCl", "salt" to "NaCl", "koksalt" to "NaCl", "bordssalt" to "NaCl",
        "kochsalz" to "NaCl", "speisesalz" to "NaCl", "sal de mesa" to "NaCl", "sel de table" to "NaCl",
        "sale da cucina" to "NaCl", "sal de cozinha" to "NaCl", "tafelsout" to "NaCl", "食盐" to "NaCl",
        "baking soda" to "NaHCO3", "bakpulver" to "NaHCO3", "natron" to "NaHCO3",
        "bicarbonato de sodio" to "NaHCO3", "bicarbonate de soude" to "NaHCO3",
        "bicarbonato di sodio" to "NaHCO3", "sodium bicarbonate" to "NaHCO3", "小苏打" to "NaHCO3",
        "sulfuric acid" to "H2SO4", "sulphuric acid" to "H2SO4", "svavelsyra" to "H2SO4",
        "schwefelsaure" to "H2SO4", "acido sulfurico" to "H2SO4", "acide sulfurique" to "H2SO4",
        "acido solforico" to "H2SO4", "swaelsuur" to "H2SO4",
        "nitric acid" to "HNO3", "salpetersyra" to "HNO3", "salpetersaure" to "HNO3",
        "acido nitrico" to "HNO3", "acide nitrique" to "HNO3", "硝酸" to "HNO3",
        "hydrochloric acid" to "HCl", "saltsyra" to "HCl", "salzsaure" to "HCl",
        "acido clorhidrico" to "HCl", "acide chlorhydrique" to "HCl", "acido cloridrico" to "HCl",
        "soutsuur" to "HCl", "盐酸" to "HCl",
        "ammonia" to "NH3", "ammoniak" to "NH3", "amoniaco" to "NH3", "ammoniac" to "NH3",
        "ammoniaca" to "NH3", "amonia" to "NH3", "氨" to "NH3",
        "methane" to "CH4", "metan" to "CH4", "methan" to "CH4", "metano" to "CH4", "metaan" to "CH4",
        "甲烷" to "CH4",
        "ethanol" to "C2H6O", "etanol" to "C2H6O", "etanolo" to "C2H6O", "乙醇" to "C2H6O",
        "glucose" to "C6H12O6", "glukos" to "C6H12O6", "glucosa" to "C6H12O6",
        "glucosio" to "C6H12O6", "glicose" to "C6H12O6", "glukose" to "C6H12O6", "葡萄糖" to "C6H12O6",
        "sucrose" to "C12H22O11", "sackaros" to "C12H22O11", "saccharose" to "C12H22O11",
        "sacarosa" to "C12H22O11", "saccarosio" to "C12H22O11", "sacarose" to "C12H22O11",
        "蔗糖" to "C12H22O11"
    )

    /**
     * Anion names, in every language, to the ion they name (roadmap 1.2). A salt is named as a
     * cation and one of these - "sodium chloride", "natriumklorid", "cloruro de sodio", "氯化钠" -
     * and the formula follows from the two charges, so the salts themselves are not listed. The
     * Han entries are the prefix a salt's name opens with (氯化 in 氯化钠), not a word of their own.
     */
    val ANION_NAMES: Map<String, String> = mapOf(
        "chloride" to "Cl^-", "klorid" to "Cl^-", "chlorid" to "Cl^-", "chloried" to "Cl^-",
        "cloruro" to "Cl^-", "chlorure" to "Cl^-", "cloreto" to "Cl^-", "klorido" to "Cl^-",
        "क्लोराइड" to "Cl^-", "کلورائیڈ" to "Cl^-", "氯化" to "Cl^-",
        "bromide" to "Br^-", "bromid" to "Br^-", "bromied" to "Br^-", "bromuro" to "Br^-",
        "bromure" to "Br^-", "brometo" to "Br^-", "bromido" to "Br^-", "ब्रोमाइड" to "Br^-",
        "برومائیڈ" to "Br^-", "溴化" to "Br^-",
        "iodide" to "I^-", "jodid" to "I^-", "iodid" to "I^-", "jodied" to "I^-", "yoduro" to "I^-",
        "iodure" to "I^-", "ioduro" to "I^-", "iodeto" to "I^-", "iodido" to "I^-",
        "आयोडाइड" to "I^-", "آیوڈائیڈ" to "I^-", "碘化" to "I^-",
        "fluoride" to "F^-", "fluorid" to "F^-", "fluoried" to "F^-", "fluoruro" to "F^-",
        "fluorure" to "F^-", "fluoreto" to "F^-", "fluorido" to "F^-", "फ्लोराइड" to "F^-",
        "فلورائیڈ" to "F^-", "氟化" to "F^-",
        "oxide" to "O^2-", "oxid" to "O^2-", "oksied" to "O^2-", "oxido" to "O^2-", "oxyde" to "O^2-",
        "ossido" to "O^2-", "oksido" to "O^2-", "ऑक्साइड" to "O^2-", "آکسائیڈ" to "O^2-",
        "氧化" to "O^2-",
        "sulfide" to "S^2-", "sulphide" to "S^2-", "sulfid" to "S^2-", "sulfied" to "S^2-",
        "sulfuro" to "S^2-", "sulfure" to "S^2-", "solfuro" to "S^2-", "sulfeto" to "S^2-",
        "sulpido" to "S^2-", "सल्फाइड" to "S^2-", "سلفائیڈ" to "S^2-", "硫化" to "S^2-",
        "hydroxide" to "OH^-", "hydroxid" to "OH^-", "hidroksied" to "OH^-", "hidroxido" to "OH^-",
        "hydroxyde" to "OH^-", "idrossido" to "OH^-", "haydroksayd" to "OH^-",
        "हाइड्रॉक्साइड" to "OH^-", "ہائیڈرو آکسائیڈ" to "OH^-", "氢氧化" to "OH^-",
        "sulfate" to "SO4^2-", "sulphate" to "SO4^2-", "sulfat" to "SO4^2-", "sulfaat" to "SO4^2-",
        "sulfato" to "SO4^2-", "solfato" to "SO4^2-", "sulpate" to "SO4^2-", "सल्फेट" to "SO4^2-",
        "سلفیٹ" to "SO4^2-", "硫酸" to "SO4^2-",
        "sulfite" to "SO3^2-", "sulphite" to "SO3^2-", "sulfit" to "SO3^2-", "sulfiet" to "SO3^2-",
        "sulfito" to "SO3^2-", "solfito" to "SO3^2-", "सल्फाइट" to "SO3^2-", "سلفائٹ" to "SO3^2-",
        "亚硫酸" to "SO3^2-",
        "carbonate" to "CO3^2-", "karbonat" to "CO3^2-", "carbonat" to "CO3^2-",
        "karbonaat" to "CO3^2-", "carbonato" to "CO3^2-", "karbonato" to "CO3^2-",
        "कार्बोनेट" to "CO3^2-", "کاربونیٹ" to "CO3^2-", "碳酸" to "CO3^2-",
        "nitrate" to "NO3^-", "nitrat" to "NO3^-", "nitraat" to "NO3^-", "nitrato" to "NO3^-",
        "नाइट्रेट" to "NO3^-", "نائٹریٹ" to "NO3^-", "硝酸" to "NO3^-",
        "phosphate" to "PO4^3-", "fosfat" to "PO4^3-", "phosphat" to "PO4^3-", "fosfaat" to "PO4^3-",
        "fosfato" to "PO4^3-", "pospeyt" to "PO4^3-", "फॉस्फेट" to "PO4^3-", "فاسفیٹ" to "PO4^3-",
        "磷酸" to "PO4^3-",
        "chromate" to "CrO4^2-", "kromat" to "CrO4^2-", "chromat" to "CrO4^2-",
        "chromaat" to "CrO4^2-", "cromato" to "CrO4^2-", "铬酸" to "CrO4^2-",
        "acetate" to "CH3CO2^-", "acetat" to "CH3CO2^-", "asetaat" to "CH3CO2^-",
        "acetato" to "CH3CO2^-", "asetat" to "CH3CO2^-", "एसीटेट" to "CH3CO2^-",
        "ایسیٹیٹ" to "CH3CO2^-", "乙酸" to "CH3CO2^-", "醋酸" to "CH3CO2^-",
        "silicate" to "SiO3^2-", "silikat" to "SiO3^2-", "silikaat" to "SiO3^2-",
        "silicato" to "SiO3^2-", "सिलिकेट" to "SiO3^2-", "سلیکیٹ" to "SiO3^2-", "硅酸" to "SiO3^2-"
    )

    /** The word between anion and cation where a language writes one: "cloruro de sodio". */
    val COMPOUND_CONNECTORS = listOf("de", "d", "di", "do", "da")

    /**
     * The charge a metal's ion carries when a salt's name does not say, for the metals that have
     * one common charge. A metal with several (iron, tin, chromium) is absent: "iron oxide" is still
     * recognised as a compound, so it is not answered as iron, but it has no formula unless the
     * name gives the charge - "iron(III) chloride".
     */
    val CATION_CHARGES: Map<String, String> = mapOf(
        "hydrogen" to "1", "lithium" to "1", "sodium" to "1", "potassium" to "1", "rubidium" to "1",
        "caesium" to "1", "silver" to "1",
        "beryllium" to "2", "magnesium" to "2", "calcium" to "2", "strontium" to "2", "barium" to "2",
        "zinc" to "2", "cadmium" to "2", "nickel" to "2", "copper" to "2", "lead" to "2",
        "cobalt" to "2", "mercury" to "2",
        "aluminium" to "3"
    )

    /** Ammonium, the one cation in a salt's name that is not an element. */
    val AMMONIUM_NAMES = listOf(
        "ammonium", "amonio", "ammonio", "amonyum", "अमोनियम", "امونیم", "铵"
    )

    /** Words asking for a compound's formula, which its composition answers. */
    val FORMULA_WORDS = listOf(
        "formula", "chemical formula", "formel", "kemisk formel", "chemische formel", "formula quimica",
        "formule", "formule chimique", "formula chimica", "formula quimica", "chemiese formule",
        "pormula", "सूत्र", "فارمولا", "化学式", "分子式"
    )

    /** Words asking whether something dissolves. */
    val SOLUBILITY_WORDS = listOf(
        "soluble", "solubility", "insoluble", "dissolve", "dissolves", "loslig", "losligt", "losliga",
        "loslighet", "olosligt", "loslich", "loslichkeit", "unloslich", "solubilidad", "solubilite",
        "solubile", "solubilita", "insolubile", "soluvel", "solubilidade", "insoluvel", "oplosbaar",
        "oplosbaarheid", "natutunaw", "घुलनशील", "घुलनशीलता", "حل پذیر", "溶解", "可溶", "难溶", "不溶"
    )

    /** What a mole question says when it asks for a mass rather than a count. */
    val MASS_WORDS = listOf(
        "mass", "gram", "grams", "weigh", "weight", "massa", "vikt", "vager", "gewicht", "masse", "gramm",
        "gramos", "gramas", "grammes", "grammi", "peso", "poids", "gramme", "timbang", "द्रव्यमान", "ग्राम",
        "وزن", "گرام", "质量", "克"
    )

    /** Openers marking a question as asking for an explanation rather than a value. */
    val WHY_WORDS = listOf(
        "why", "how come", "explain", "reason",
        "varfor", "forklara", "warum", "wieso", "erklare",
        "por que", "porque", "explica", "pourquoi", "explique",
        "perche", "spiega", "por que", "explique", "hoekom", "waarom", "verduidelik",
        "bakit", "ipaliwanag", "क्यों", "समझाओ", "کیوں", "وضاحت", "为什么", "解释"
    )

    /** Frames marking a question as asking for a definition. */
    val DEFINITION_FRAMES = listOf(
        "what is a", "what is an", "what are", "what is the", "define", "definition of",
        "vad ar en", "vad ar ett", "vad ar", "was ist ein", "was ist eine", "was ist",
        "que es un", "que es una", "que es", "qu est ce qu", "cos e un", "cos e",
        "o que e", "wat is n", "wat is", "ano ang", "क्या है", "کیا ہے", "什么是", "是什么",
        // French elides and hyphenates its definitional frame, and the tokenizer splits on both —
        // so "qu'est-ce que l'électronégativité" never matched the spaced spelling above and every
        // French "what is a …" was declined.
        "qu'est-ce que", "qu'est ce que", "qu est ce que", "qu'est-ce qu", "c'est quoi"
    )

    /**
     * Concepts a "why" question is really about, mapped to the dictionary entry that explains
     * them. Without this the plain "Atomic radius" definition outranks the trend entry that
     * actually answers "why does atomic radius increase down a group".
     */
    val EXPLANATION_TOPICS: Map<String, String> = mapOf(
        "atomic radius" to "Periodic trend: atomic radius",
        "atomic size" to "Periodic trend: atomic radius",
        "ionization energy" to "Periodic trend: ionization energy",
        "ionisation energy" to "Periodic trend: ionization energy",
        "electronegativity" to "Periodic trend: electronegativity",
        "electronegative" to "Periodic trend: electronegativity",
        "reactive" to "Periodic trend: reactivity",
        "reactivity" to "Periodic trend: reactivity",
        "metallic character" to "Metallic character",
        "alkali metal" to "Alkali metal",
        "noble gas" to "Noble gas",
        "inert" to "Noble gas",
        "halogen" to "Halogen",
        "transition metal" to "Transition metal",
        "lanthanide" to "Lanthanide",
        "actinide" to "Actinide",
        "4s" to "Aufbau principle",
        "3d" to "Aufbau principle",
        "aufbau" to "Aufbau principle",
        "hund" to "Hund's rule",
        "pauli" to "Pauli exclusion principle",
        "electron configuration unusual" to "Anomalous electron configuration",
        "configuration unusual" to "Anomalous electron configuration",
        "chromium" to "Anomalous electron configuration",
        "synthetic" to "Synthetic element",
        "valence electron" to "Valence electrons",
        "oxidation state" to "Oxidation state",
        "mass number" to "Mass number",
        "atomic number" to "Atomic number",
        "atomic mass" to "Atomic mass",

        // ---- Other languages ------------------------------------------------------------------
        // The dictionary rows themselves are English — `DatasetIndex` says so — but the *topic* a
        // question names has to be recognised in the language it was asked in, or the question is
        // declined outright. "Vad är masstal" and "was ist Elektronegativität" resolved nothing and
        // fell through to a vague deflection, which is worse than an English definition.
        //
        // Only the concepts users actually ask to have explained, in the languages whose spelling
        // differs from English. The composer discloses that the definition itself is English.
        "masstal" to "Mass number",
        "massenzahl" to "Mass number",
        "numero de masa" to "Mass number",
        "nombre de masse" to "Mass number",
        "numero di massa" to "Mass number",
        "numero de massa" to "Mass number",
        "质量数" to "Mass number",
        "atomnummer" to "Atomic number",
        "ordnungszahl" to "Atomic number",
        "numero atomico" to "Atomic number",
        "numero atomique" to "Atomic number",
        "原子序数" to "Atomic number",
        "atommassa" to "Atomic mass",
        "atommasse" to "Atomic mass",
        "masa atomica" to "Atomic mass",
        "massa atomica" to "Atomic mass",
        "masse atomique" to "Atomic mass",
        "原子质量" to "Atomic mass",
        "elektronegativitet" to "Periodic trend: electronegativity",
        "elektronegativitat" to "Periodic trend: electronegativity",
        "electronegatividad" to "Periodic trend: electronegativity",
        "electronegativite" to "Periodic trend: electronegativity",
        "elettronegativita" to "Periodic trend: electronegativity",
        "eletronegatividade" to "Periodic trend: electronegativity",
        "电负性" to "Periodic trend: electronegativity",
        "atomradie" to "Periodic trend: atomic radius",
        "atomradius" to "Periodic trend: atomic radius",
        "radio atomico" to "Periodic trend: atomic radius",
        "rayon atomique" to "Periodic trend: atomic radius",
        "raggio atomico" to "Periodic trend: atomic radius",
        "原子半径" to "Periodic trend: atomic radius",
        "joniseringsenergi" to "Periodic trend: ionization energy",
        "ionisierungsenergie" to "Periodic trend: ionization energy",
        "energia de ionizacion" to "Periodic trend: ionization energy",
        "energie d ionisation" to "Periodic trend: ionization energy",
        "电离能" to "Periodic trend: ionization energy",
        "isotop" to "Isotope",
        "isotope" to "Isotope",
        "isotopo" to "Isotope",
        "同位素" to "Isotope",
        "adelgas" to "Noble gas",
        "edelgas" to "Noble gas",
        "gas noble" to "Noble gas",
        "gaz noble" to "Noble gas",
        "惰性气体" to "Noble gas",
        "halogen" to "Halogen",
        "halogene" to "Halogen",
        "halogeno" to "Halogen",
        "卤素" to "Halogen",
        "alkalimetall" to "Alkali metal",
        "metal alcalino" to "Alkali metal",
        "metal alcalin" to "Alkali metal",
        "碱金属" to "Alkali metal",
        "overgangsmetall" to "Transition metal",
        "ubergangsmetall" to "Transition metal",
        "metal de transicion" to "Transition metal",
        "过渡金属" to "Transition metal",
        "oxidationstal" to "Oxidation state",
        "oxidationszahl" to "Oxidation state",
        "estado de oxidacion" to "Oxidation state",
        "氧化态" to "Oxidation state",
        "valenselektron" to "Valence electrons",
        "valenzelektron" to "Valence electrons",
        "electron de valencia" to "Valence electrons",
        "价电子" to "Valence electrons",
        "elektronkonfiguration" to "Anomalous electron configuration",
        "elektronenkonfiguration" to "Anomalous electron configuration"
    )

    /**
     * Comparative adjectives and the field each implies, with the direction they point.
     *
     * "Is gold denser than lead" names no property explicitly; the adjective is the property.
     * The boolean is true when the adjective means "greater value".
     */
    val COMPARATIVE_ADJECTIVES: Map<String, Pair<String, Boolean>> = mapOf(
        "denser" to ("density" to true),
        "more dense" to ("density" to true),
        "less dense" to ("density" to false),
        "lighter" to ("density" to false),
        "heavier" to ("atomic_mass" to true),
        "more massive" to ("atomic_mass" to true),
        "harder" to ("mohs_hardness" to true),
        "softer" to ("mohs_hardness" to false),
        "hotter" to ("melting_point" to true),
        "more electronegative" to ("electronegativity" to true),
        "less electronegative" to ("electronegativity" to false),
        "bigger" to ("atomic_radius" to true),
        "larger" to ("atomic_radius" to true),
        "smaller" to ("atomic_radius" to false),
        // Positive-degree forms ("dense", "tät", "dicht") are deliberately *not* here. They name the
        // property, not a comparison, so "how dense is osmium" is a plain lookup — listing them as
        // comparatives turned it into a filtered list of everything denser. They live in
        // FieldResolver's cognates instead.
        "storre" to ("atomic_radius" to true),
        "grosser" to ("atomic_radius" to true),
        "tatare" to ("density" to true),
        "tyngre" to ("atomic_mass" to true),
        "lattare" to ("density" to false),
        "dichter" to ("density" to true),
        "schwerer" to ("atomic_mass" to true),
        "leichter" to ("density" to false),
        "mas denso" to ("density" to true),
        "mas pesado" to ("atomic_mass" to true),
        "plus dense" to ("density" to true),
        // The plural periphrastic comparatives. "Quali elementi sono più densi dell'oro" and "quais
        // elementos são mais densos que o ouro" ask for every element above a threshold set by one
        // named element, and neither the singular forms above nor a bare degree word reach them.
        "piu denso" to ("density" to true),
        "piu densi" to ("density" to true),
        "mais denso" to ("density" to true),
        "mais densos" to ("density" to true),
        "mas densos" to ("density" to true),
        "plus denses" to ("density" to true),
        "mas madensidad" to ("density" to true),
        "plus lourd" to ("atomic_mass" to true),
        "更重" to ("atomic_mass" to true),
        "更密" to ("density" to true),
        "tatare" to ("density" to true),
        "dichter" to ("density" to true),
        "digter" to ("density" to true),
        "tyngre" to ("atomic_mass" to true),
        "schwerer" to ("atomic_mass" to true),
        "swaarder" to ("atomic_mass" to true),
        "lattare" to ("density" to false),
        "leichter" to ("density" to false),
        // Chinese marks the comparison with the particle 比 and leaves the adjective bare, so the
        // "更X" forms above never appear in the phrasing users actually write: 铅比铁重吗 is
        // "is lead heavier than iron". Without the bare adjective the query named two elements and
        // no field, and was answered with a five-row side-by-side table instead of yes or no.
        // Kept to the two adjectives the corpus actually exercises. 大 and 小 would be the obvious
        // next pair, but they are also the second character of 最大/最小, so admitting them
        // untested risks reading every Chinese superlative as a comparison.
        "重" to ("atomic_mass" to true),
        "轻" to ("density" to false),
        // Romance and Filipino "heavier". Spanish and French were listed; Italian, Portuguese and
        // Filipino were not, so "è più pesante dell'argento" was read as a superlative over the
        // whole table and "mas mabigat ba ito kaysa sa pilak" as a filtered list.
        "piu pesante" to ("atomic_mass" to true),
        "mais pesado" to ("atomic_mass" to true),
        "mais pesada" to ("atomic_mass" to true),
        "mas mabigat" to ("atomic_mass" to true),
        // Verb phrasings of a comparison. "Which melts first, iron or copper" names the field with
        // a verb and the *direction* with an adverb — and the direction is not the obvious one:
        // melting first means the **lower** melting point. Without these the question was answered
        // with a side-by-side table instead of a winner, and a naive fix would have named the wrong
        // one.
        "melts first" to ("melting_point" to false),
        "melts sooner" to ("melting_point" to false),
        "melts last" to ("melting_point" to true),
        "boils first" to ("boiling_point" to false),
        "boils last" to ("boiling_point" to true),
        "conducts heat better" to ("thermal_conductivity" to true),
        "conducts heat best" to ("thermal_conductivity" to true),
        "conducts electricity better" to ("electrical_conductivity" to true),
        "piu leggero" to ("density" to false),
        "mais leve" to ("density" to false),
        "mas magaan" to ("density" to false),
        "swaarder" to ("atomic_mass" to true),
        "digter" to ("density" to true)
    )

    /** Openers marking a yes/no question. */
    val YESNO_OPENERS = listOf(
        "is ", "are ", "does ", "do ", "can ", "has ", "have ",
        "ar ", "har ", "kan ", "ist ", "sind ", "hat ", "kann ",
        "es ", "son ", "tiene ", "est ", "sont ", "sono ",
        // Accented, and matched against the *raw* query rather than the folded one. Italian "è"
        // and Portuguese "é" mean "is"; their unaccented "e" means "and". Folding erases the only
        // difference, so a bare "e " opener turned every "e le loro densità" — an ordinary
        // follow-up — into a yes/no comparison of the two elements before it.
        "è ", "é ",
        "是", "有", "能"
    )

    /** Phrases asking which of two named things wins on some measure. */
    val WHICH_OF_TWO = listOf(
        "which is", "which one is", "which has", "which of", "who is",
        "vilken ar", "vilket ar", "welche ist", "welches ist",
        "cual es", "quel est", "quale e", "qual e", "watter is", "alin ang",
        "कौन सा", "کون سا", "哪个",
        // "How does that compare to iron" is a request for a winner, not for a table. It named no
        // comparative adjective and no "which", so it was answered side-by-side.
        "how does that compare", "how does it compare", "how do they compare",
        "hur star sig", "wie schneidet", "comment se compare", "como se compara",
        "come si confronta", "hoe vergelyk", "如何比较"
    )

    /** Phrases asking by how much two things differ. */
    val BY_HOW_MUCH = listOf(
        "how much", "how many times", "what factor", "ratio of", "difference between",
        "hur mycket", "hur manga ganger", "wie viel", "um wie viel",
        "cuanto", "combien", "quanto", "quanto mais", "hoeveel", "gaano",
        "कितना", "کتنا", "多少倍", "相差"
    )

    /** Phrases asking for the element next to another in the table. */
    val NEIGHBOUR_WORDS: Map<String, Int> = mapOf(
        "comes after" to 1, "come after" to 1, "after" to 1, "next after" to 1,
        "follows" to 1, "next element" to 1,
        "comes before" to -1, "come before" to -1, "before" to -1, "precedes" to -1,
        "kommer efter" to 1, "kommer fore" to -1,
        "kommt nach" to 1, "kommt vor" to -1,
        "despues de" to 1, "antes de" to -1,
        "apres" to 1, "avant" to -1,
        "dopo" to 1, "prima di" to -1, "prima del" to -1, "prima dell" to -1,
        "之后" to 1, "之前" to -1,
        // The six languages with no entry at all. A neighbour question resolved one element and no
        // field, so it inherited the previous turn's property and answered something else entirely.
        "depois de" to 1, "depois do" to 1, "vem depois" to 1,
        "antes do" to -1, "vem antes" to -1,
        "kom na" to 1, "kom voor" to -1,
        "kasunod ng" to 1, "kasunod na" to 1, "nauna sa" to -1, "bago ang" to -1,
        "के बाद" to 1, "से पहले" to -1,
        "کے بعد" to 1, "سے پہلے" to -1
    )

    /** Words that mark a query as a comparison between elements. */
    val COMPARE = listOf(
        "compare", "versus", "vs", "difference between", "denser than", "heavier than",
        "jamfor", "mot", "skillnad mellan",
        "vergleiche", "gegen", "gegenuber", "unterschied zwischen",
        "compara", "contra", "diferencia entre",
        "compare", "contre", "difference entre",
        "confronta", "contro", "differenza tra",
        "compare", "contra", "diferenca entre",
        "vergelyk", "teen",
        "ihambing", "kumpara",
        "tulna", "antar",
        "moazna", "farq",
        "比较", "对比", "区别",
        "比较", "对比", "比一比"
    )

    /** Words selecting every metal, regardless of which metal series. */
    val METAL_WORDS = listOf("metal", "metals", "metall", "metaller", "metalle", "metales", "metaux", "metalli", "metais", "metaal", "metale", "金属")

    val BLOCK_WORDS: Map<String, Block> = mapOf(
        "s-block" to Block.S, "s block" to Block.S,
        "p-block" to Block.P, "p block" to Block.P,
        "d-block" to Block.D, "d block" to Block.D,
        "f-block" to Block.F, "f block" to Block.F
    )

    val PHASE_WORDS: Map<String, String> = mapOf(
        "solid" to "solid", "fast" to "solid", "fest" to "solid", "solido" to "solid",
        "solide" to "solid", "solido" to "solid", "vast" to "solid", "固体" to "solid",
        "liquid" to "liquid", "flytande" to "liquid", "flussig" to "liquid",
        "liquido" to "liquid", "liquide" to "liquid", "vloeistof" to "liquid", "液体" to "liquid",
        "gas" to "gas", "gases" to "gas", "gasses" to "gas", "gaseous" to "gas",
        "gasformig" to "gas", "gasformigt" to "gas", "gaser" to "gas", "gase" to "gas",
        "gaseoso" to "gas", "gazeux" to "gas", "gassoso" to "gas", "气体" to "gas",
        "solids" to "solid", "liquids" to "liquid",
        // Plural and native-script forms. "Watter elemente is gasse" fell through to dataset
        // retrieval, and the Hindi and Urdu phrasings resolved nothing at all.
        "gasse" to "gas", "gaz" to "gas", "gases" to "gas", "गैस" to "gas", "گیس" to "gas",
        "vloeibaar" to "liquid", "द्रव" to "liquid", "مائع" to "liquid",
        "vaste" to "solid", "ठोस" to "solid", "ٹھوس" to "solid"
    )

    /** Phrases restricting a query to elements that occur in nature. */
    val NATURAL_WORDS = listOf(
        "naturally occurring", "natural", "occurs naturally", "occur naturally", "found in nature",
        "occur in nature", "exist in nature", "non-synthetic",
        "naturligt", "naturlig", "naturlich", "natural", "naturel", "naturale",
        "natuurlik", "natural", "प्राकृतिक", "قدرتی", "天然"
    )

    /**
     * Cues for "which elements have a value recorded for this field at all".
     *
     * This is a question about coverage rather than about chemistry, and it is worth answering
     * honestly: several fields are recorded for a handful of elements, and a reader who asks is
     * better served by "17 of 118" than by silence.
     */
    val HAS_VALUE_WORDS = listOf(
        "have a", "have an", "have any", "has a", "has an", "have data", "have values",
        "recorded", "known", "measured", "listed",
        "har ett", "har en", "har nagot", "haben ein", "haben einen", "ont un", "ont une",
        "tienen un", "tienen una", "hanno un", "tem um", "het n"
    )

    /**
     * Anaphors that refer to *several* subjects at once.
     *
     * "And their melting points" after comparing gold and silver is a question about both, and
     * inheriting only the focus element answered it about one — the single most common way a
     * comparison thread quietly narrowed to a lookup.
     */
    val PLURAL_ANAPHORS = listOf(
        "their", "them", "these", "those", "both", "all three", "each of them", "the two",
        "deras", "dem", "bada", "de tva", "ihre", "ihnen", "beide", "leurs", "eux", "les deux",
        "sus", "ambos", "los dos", "loro", "entrambi", "seus", "ambos os", "他们", "两者",
        // "suas" was in ANAPHORS but not here, so the Portuguese feminine plural possessive —
        // "e as suas densidades" — inherited only the focus element and answered half the question.
        "suas", "le loro", "as suas", "os seus", "sus dos",
        "i loro", "hul", "hulle", "kanilang", "nila", "उनके", "उनकी", "ان کے", "ان کی", "它们的", "两者",
        // "Compare the two" is how a thread asks for its two subjects side by side, and only the
        // English, Swedish, French and Spanish spellings were listed — so the same turn in the
        // other eight languages resolved no subject at all and was declined.
        "die beiden", "die twee", "i due", "os dois", "as duas", "ang dalawa", "de tvaa",
        "दोनों", "دونوں", "这两个", "这两种", "两个"
    )

    /**
     * Frames meaning "the same question, about this instead".
     *
     * These have to be named rather than inferred, for two reasons that pull in opposite
     * directions. German "was ist mit Kupfer" opens with the same two words as "was ist Kupfer",
     * so the overview guard declined it as a request for narrative — it is the *"mit"* that makes
     * it a follow-up. And Filipino "paano naman" is built from words that appear nowhere in the
     * corpus, so the unknown-term test read it as a change of subject.
     */
    val WHAT_ABOUT_FRAMES = listOf(
        "what about", "how about", "and what about",
        "hur ar det med", "vad sags om",
        "was ist mit", "wie sieht es mit", "und wie ist es mit",
        "que hay de", "y que hay de",
        "qu en est il de", "et pour",
        "che mi dici di", "e per quanto riguarda",
        "e quanto a", "e sobre",
        "wat van", "hoe lyk dit met",
        "paano naman", "kumusta naman",
        "के बारे में", "کے بارے میں",
        // Chinese marks the whole construction with one sentence-final particle — 铜呢 *is*
        // "what about copper" — and it appears in nothing else, so it is safe on its own.
        "呢"
    )

    /**
     * Cues asking for the size of a difference already established.
     *
     * "By how much" is a complete question only in context: it means "quantify the comparison you
     * just made", and it names neither subject nor field.
     */
    val MARGIN_WORDS = listOf(
        "by how much", "how much more", "how much bigger", "how much larger", "what is the difference",
        "the difference", "how big is the gap",
        "hur mycket", "hur stor ar skillnaden", "skillnaden", "um wie viel", "der unterschied",
        "de combien", "la difference", "por cuanto", "la diferencia", "di quanto", "la differenza",
        "por quanto", "a diferenca",
        // The languages that ask for the margin without any of the phrases above. Chinese 相差多少
        // is literally "differ how much", and its 多少 is also the count word — so the turn was
        // read as "how many" and answered with the size of the set instead of the gap.
        "hoeveel meer", "hoeveel groter", "die verskil",
        "gaano kalaki ang pagkakaiba", "pagkakaiba", "gaano kalaki",
        "कितना अधिक", "कितना ज्यादा", "अंतर",
        "کتنا زیادہ", "فرق",
        "相差", "相差多少", "差多少"
    )

    /**
     * Asking how a field runs across a set of elements (roadmap 2.3): "across period 3", "down group
     * 1", "the trend in". Folded, like every vocabulary here.
     */
    val TREND_WORDS = listOf(
        "trend", "trends", "across", "down group", "down the group", "down a group", "vary", "varies",
        "variation", "change across", "change down", "changes across", "changes down",
        "trenden", "genom perioden", "over perioden", "nedat i gruppen", "varierar", "forandras",
        "verlauf", "entlang", "uber die periode", "in der gruppe nach unten", "variiert", "andert sich",
        "tendance", "evolution", "a travers", "le long de", "en descendant", "varie",
        "tendencia", "a lo largo", "a traves", "al bajar", "evolucion",
        "tendenza", "andamento", "lungo il", "lungo la", "attraverso", "scendendo",
        "ao longo", "atraves", "descendo", "evolucao",
        "tendens", "neiging", "oor die periode", "deur die periode", "af in die groep", "wissel", "verander",
        "takbo", "pababa sa grupo", "nagbabago",
        "प्रवृत्ति", "रुझान", "बदलता", "बदलती",
        "رجحان", "رحجان", "تبدیلی",
        "趋势", "变化", "规律"
    )

    /**
     * Which way a "why" question reads the table, for picking the explanation of a trend (roadmap
     * 2.4): down a group, or across a period. Folded.
     */
    val EXPLAIN_DOWN_WORDS = listOf(
        "down a group", "down the group", "down group", "down a column", "going down", "in a group",
        "in the group", "nedat i en grupp", "nedat i gruppen", "i en grupp", "i gruppen",
        "in einer gruppe", "in der gruppe", "nach unten", "dans un groupe", "dans le groupe", "en descendant", "vers le bas",
        "le long du groupe", "le long d un groupe", "le long dun groupe",
        "en un grupo", "en el grupo", "al bajar", "in un gruppo", "nel gruppo", "scendendo",
        "em um grupo", "num grupo", "no grupo", "descendo", "in 'n groep", "in n groep", "in die groep",
        "af in", "sa isang grupo", "sa grupo", "pababa", "समूह में", "گروپ میں", "同族", "族中", "从上到下"
    )

    /** See [EXPLAIN_DOWN_WORDS]. */
    val EXPLAIN_ACROSS_WORDS = listOf(
        "across a period", "across the period", "across period", "across a row", "left to right",
        "in a period", "in the period", "over en period", "over perioden", "i en period", "i perioden",
        "fran vanster till hoger", "in einer periode", "in der periode", "von links nach rechts",
        "uber die periode", "dans une periode", "dans la periode", "de gauche a droite", "le long",
        "en un periodo", "en el periodo", "de izquierda a derecha", "in un periodo", "nel periodo",
        "da sinistra a destra", "em um periodo", "num periodo", "no periodo", "da esquerda para a direita",
        "oor 'n periode", "oor n periode", "in die periode", "van links na regs", "sa isang period",
        "sa period", "mula kaliwa pakanan", "आवर्त में", "बाएँ से दाएँ", "دور میں", "بائیں سے دائیں",
        "同周期", "周期中", "从左到右"
    )

    /** The ideal gas law by name (roadmap 2.8). Folded. */
    val GAS_LAW_WORDS = listOf(
        "ideal gas", "gas law", "pv=nrt", "pv = nrt", "gaslagen", "allmanna gaslagen", "idealgas",
        "ideales gas", "gasgesetz", "gaz parfait", "loi des gaz", "gas ideal", "ley de los gases",
        "gas ideale", "legge dei gas", "lei dos gases", "ideale gas", "gaswet", "batas ng gas",
        "आदर्श गैस", "गैस नियम", "مثالی گیس", "گیس کا قانون", "理想气体", "气体定律",
        // Asking for the pressure frames it as well: "pressure of 2 mol in 10 L at 300 K" gives
        // no pressure to see. Three gas quantities are still required, so a conversion is not caught.
        "pressure", "tryck", "trycket", "druck", "pression", "presion", "pressione", "pressao", "druk",
        "presyon", "दाब", "دباؤ", "压强", "压力"
    )

    /** Standard temperature and pressure (roadmap 2.8). Folded. */
    val STP_WORDS = listOf(
        "stp", "standard temperature and pressure", "normalforhallanden", "normbedingungen", "cntp", "tpn",
        "condiciones normales", "condizioni normali", "condicoes normais", "standaardtemperatuur en druk",
        "मानक ताप और दाब", "معیاری درجہ حرارت اور دباؤ", "标准状况", "标准状态"
    )

    /** "Configuration" on its own, for "Fe3+ configuration" (roadmap 2.8). Folded. */
    val CONFIGURATION_WORDS = listOf(
        "configuration", "config", "konfiguration", "konfigurasie", "configuracion", "configurazione",
        "configuracao", "kumpigurasyon", "विन्यास", "ترتیب", "排布", "构型"
    )

    /** Asking for a field over the whole table at once: a heat map (roadmap 2.3). Folded. */
    val HEATMAP_WORDS = listOf(
        "heat map", "heatmap", "map of", "across the periodic table", "over the periodic table",
        "on the periodic table", "across the table",
        "varmekarta", "over periodiska systemet", "i periodiska systemet",
        "warmekarte", "im periodensystem", "uber das periodensystem",
        "carte de chaleur", "dans le tableau periodique", "sur le tableau periodique",
        "mapa de calor", "en la tabla periodica",
        "mappa di calore", "nella tavola periodica",
        "na tabela periodica",
        "hittekaart", "oor die periodieke tabel",
        "sa periodic table", "sa buong periodic table",
        "हीट मैप", "आवर्त सारणी में", "आवर्त सारणी पर",
        "ہیٹ میپ", "دوری جدول میں",
        "热图", "热力图", "周期表上"
    )

    /**
     * Asking for a calculation's working, step by step (roadmap 2.2): with the calculation, or as
     * "show the steps" after one. Folded, like every vocabulary here.
     */
    val STEPS_WORDS = listOf(
        "step by step", "show the steps", "show steps", "show me the steps", "show the working",
        "show your working", "show your work", "show the calculation", "how did you calculate",
        "steg for steg", "visa stegen", "visa utrakningen", "hur raknade du",
        "schritt fur schritt", "zeig die schritte", "zeige die schritte", "zeig den rechenweg", "rechenweg",
        "etape par etape", "montre les etapes", "montre le calcul",
        "paso a paso", "muestra los pasos", "muestra el calculo",
        "passo dopo passo", "passo per passo", "mostra i passaggi", "mostra il calcolo",
        "passo a passo", "mostre os passos", "mostra os passos", "mostre o calculo",
        "stap vir stap", "wys die stappe", "wys die berekening",
        "hakbang-hakbang", "ipakita ang mga hakbang", "ipakita ang solusyon",
        "चरण दर चरण", "चरण दिखाएँ", "चरण दिखाओ",
        "مرحلہ وار", "مراحل دکھائیں",
        "一步一步", "逐步", "显示步骤", "计算过程"
    )

    /**
     * Words naming the act of discovery, in every shipped language.
     *
     * Paired with [WHEN_WORDS] and [WHO_WORDS] to choose between the two discovery fields, which
     * share every alias they have: "who discovered helium" and "when was helium discovered" differ
     * only in the interrogative, and answering either with the other is a confident wrong answer.
     */
    val DISCOVERY_WORDS = listOf(
        "discovered", "discover", "discovery", "found", "identified", "isolated",
        "upptackt", "upptackte", "upptacktes", "entdeckt", "entdeckte", "gefunden",
        "decouvert", "decouverte", "descubierto", "descubrio", "scoperto", "scoperta",
        "descoberto", "descobriu", "ontdek", "natuklasan",
        // The four scripts that had no entry at all. Both discovery fields were unreachable in
        // Filipino, Hindi, Urdu and Chinese, so "who discovered helium" resolved no field, inherited
        // whatever the previous turn used, and answered a question about history with a number.
        "nakatuklas", "tuklas", "खोज", "खोजा", "दریافت", "دریافت", "发现", "发现了"
    )

    /** Interrogatives asking for a time. */
    val WHEN_WORDS = listOf(
        "when", "nar", "wann", "quand", "cuando", "quando", "wanneer", "kailan",
        "what year", "vilket ar", "welches jahr",
        "कब", "کب", "什么时候", "何时", "哪一年", "किस वर्ष", "کس سال"
    )

    /** Interrogatives asking for a person. */
    val WHO_WORDS = listOf(
        "who", "vem", "wer", "qui", "quien", "chi", "quem", "sino", "kaun", "kon",
        "किसने", "किसके", "کس نے", "谁"
    )

    /**
     * Frames that ask *how something works* rather than what a value is.
     *
     * These questions have no grounded answer in a table of properties, and the damage they do is
     * specific: the query mentions a real field in passing, so the planner resolves it and answers
     * with a number nobody asked for. "Why does radius decrease left to right, despite adding
     * electrons" was answered "Potassium's Electrons is 19" — confidently, with a citation.
     *
     * Recognised so the planner can decline them outright instead of falling through to a lookup.
     */
    val MECHANISM_FRAMES = listOf(
        "how does", "how do ", "how did", "how is it that", "how come", "how would",
        "what happens when", "what happens if", "what would happen", "what causes",
        "explain why", "explain how", "reason for", "the reason", "account for",
        "hur kommer det sig", "hur gar det till", "vad hander nar", "vad hander om",
        "varfor ar det", "wie kommt es", "was passiert wenn", "wieso", "warum ist",
        "comment se fait", "que se passe", "pourquoi est", "por que ocurre", "que pasa cuando",
        "come mai", "cosa succede", "o que acontece"
    )

    /**
     * Questions about where a name or symbol came from.
     *
     * Split out of [NARRATIVE_INTENTS] because these have to outrank a resolved field: the field is
     * what the question is *about*, not what it asks for.
     */
    val ETYMOLOGY_INTENTS = listOf(
        "come from", "comes from", "came from", "origin of the name", "name origin",
        "etymology", "etymologically", "named after", "why is it called", "where does the name",
        "etymologi", "namnets ursprung", "uppkallad efter", "varifran kommer namnet",
        "herkunft des namens", "benannt nach", "etymologie", "etimologia", "origen del nombre"
    )

    /**
     * Pronouns standing in for the element already under discussion.
     *
     * The counterpart to [PLURAL_ANAPHORS]. Needed to tell "is it radioactive" — a question about
     * the element in play — from "noble gases", which is the same length and also carries a family
     * word but introduces its own subject.
     */
    val ANAPHORS = listOf(
        "it", "its", "that", "this", "they", "the same",
        "den", "det", "dess", "denna", "detta", "es", "ihr", "dessen",
        "il", "elle", "son", "sa", "lo", "la", "su", "esse", "questo",
        "dit", "sy", "ito", "nito", "iyon", "esso", "essa", "seus", "suas", "sus", "leurs", "यह", "इस", "इसके", "इनके", "اس", "اس کے", "ان کے", "یہ", "它", "它们", "它的",
        // The singular possessives. Only their plurals were listed, so "qual é a sua densidade"
        // looked subject-less and the Romance interrogative in front of it was read as a choice
        // between the two elements of the previous turn.
        "sua", "seu", "suo", "suoi", "ses", "seine", "seiner", "sein", "sy se", "kanya", "kanyang"
    )

    /**
     * Degree words that are ambiguous between a comparative and a superlative.
     *
     * English marks the two apart morphologically — "denser" against "densest" — so a superlative
     * there is unmistakable. The Romance languages, Filipino, Hindi, Urdu and Chinese all build both
     * from the same degree word, separated only by an article or by context: "plus dense" against
     * "le plus dense", "更致密" against "最致密".
     *
     * Only these words license reading a superlative marker as a comparison between the two
     * elements already in play. Keyed on this rather than on [MOST] as a whole, because doing the
     * latter turned every English "which is the densest" follow-up into a two-element comparison.
     */
    val AMBIGUOUS_DEGREE = listOf(
        "more", "less", "plus", "mas", "más", "mais", "piu", "più", "meer",
        "更", "अधिक", "ज्यादा", "زیادہ"
    )

    /**
     * Fixed terms that contain a phase word without being about that phase.
     *
     * Removed from the query before phase matching, so "the gas constant" and "the ideal gas law"
     * stop producing a filtered list of every gaseous element.
     */
    val PHASE_EXEMPT_PHRASES = listOf(
        "gas constant", "ideal gas law", "gas law", "natural gas", "greenhouse gas",
        "gaskonstant", "allmanna gaslagen", "idealgaslagen",
        "gaskonstante", "ideales gasgesetz", "gasgesetz",
        "constante des gaz", "loi des gaz", "constante de los gases", "ley de los gases",
        "costante dei gas", "legge dei gas", "constante dos gases", "lei dos gases",
        "气体常数", "理想气体定律",
        // The noble gases are a *series*, and every language but English names them with its word
        // for "gas". Admitting the plural phase words above without these would turn "quels
        // éléments sont des gaz nobles" into a list of every gaseous element.
        "gaz noble", "gaz nobles", "gases nobles", "gases nobres", "gas nobili", "gas nobile",
        "edelgas", "edelgase", "edelgasse", "adelgas", "adelgaser", "noble gas", "noble gases",
        "mga noble gas", "उत्कृष्ट गैस", "उत्कृष्ट गैसें", "उत्कृष्ट गैसों",
        "نیک گیس", "نیک گیسیں", "نیک گیسوں"
    )

    /** Phrases restricting a query to elements made artificially. */
    val SYNTHETIC_WORDS = listOf(
        "synthetic", "man-made", "manmade", "artificial", "artificially",
        "syntetisk", "konstgjord", "synthetisch", "kunstlich",
        "sintetico", "artificial", "synthetique", "artificiel", "sintetico", "artificiale",
        "sinteties", "sintetiko", "कृत्रिम", "مصنوعی", "人造", "合成",
        // Agreement forms. "Which elements are synthetic" puts the adjective in the plural in every
        // Romance and Scandinavian language, and only the singular was listed — so the question was
        // declined in five of the twelve.
        "syntetiska", "sinteticos", "sinteticas", "sintetica",
        "synthetiques", "synthetique", "sintetici", "sintetiche",
        "kunstliche", "kunstlich", "sintetiese"
    )

    val RADIOACTIVE_WORDS = listOf(
        "radioactive", "radioaktiv", "radioaktivt", "radiactivo", "radioactif",
        "radioattivo", "radioativo", "radioaktief", "radyoaktibo", "rediyoaktiv", "放射性",
        // Plural and agreement forms. "Vilka grundämnen är radioaktiva" and "quels éléments sont
        // radioactifs" are the natural way to ask, and only the singular was listed.
        "radioaktiva", "radioaktive", "radioaktiven", "radiactivos", "radiactivas",
        "radioactifs", "radioactives", "radioattivi", "radioattive", "radioativos", "radioativas",
        "radioaktiewe", "रेडियोधर्मी", "تابکار",
        "radiactivo", "radiactivos", "radiactiva", "radiactivas"
    )

    /** Ordinal words for banked fields such as "second ionization energy". */
    val ORDINALS: Map<String, Int> = mapOf(
        "first" to 1, "1st" to 1, "forsta" to 1, "erste" to 1, "primero" to 1, "premier" to 1, "primo" to 1, "第一" to 1,
        // Feminine and the four languages with no entry. "La première énergie d'ionisation" and
        // "a primeira energia de ionização" are how the question is written; only the masculine was
        // listed, so the ordinal was lost and the first ionization energy came back unbanked.
        "premiere" to 1, "primeira" to 1, "prima energia" to 1, "eerste" to 1,
        "पहली" to 1, "पहला" to 1, "پہلی" to 1, "پہلا" to 1,
        "second" to 2, "2nd" to 2, "andra" to 2, "zweite" to 2, "segundo" to 2, "deuxieme" to 2, "secondo" to 2, "第二" to 2,
        "third" to 3, "3rd" to 3, "tredje" to 3, "dritte" to 3, "tercero" to 3, "troisieme" to 3, "terzo" to 3, "第三" to 3,
        "fourth" to 4, "4th" to 4, "fjarde" to 4, "vierte" to 4, "cuarto" to 4, "quatrieme" to 4, "quarto" to 4,
        "fifth" to 5, "5th" to 5, "femte" to 5, "funfte" to 5, "quinto" to 5, "cinquieme" to 5
    )

    /** Prepositions that introduce a requested output unit. */
    val UNIT_PREPOSITIONS = listOf(
        "in", "as", "to", "i", "als", "en", "com", "em", "用", "以",
        // Hindi and Urdu are postpositional — "सेल्सियस में" is "celsius in" — and Filipino uses
        // "sa". Without these, a bare unit follow-up resolved nothing at all.
        "में", "میں", "sa",
        // The prepositions that introduce a conversion *target*. Without these, "omvandla 500 K
        // till °C" found no target at all, and the sentence was answered as a comparison of
        // potassium and carbon — the two elements its unit symbols also spell.
        "till", "a", "para", "zu", "nach", "auf", "su", "naar", "vers", "verso",
        // Afrikaans "skakel 500 K om na °C". It only counts beside a unit, so Filipino's linker "na"
        // is not affected; the Afrikaans chip had been answered as potassium against carbon.
        "na",
        "成", "为", "到", "换算成", "में बदलें", "میں"
    )

    /** Unit names the planner accepts as a conversion target. */
    val UNIT_WORDS: Map<String, String> = mapOf(
        "kelvin" to "K", "k" to "K",
        "celsius" to "°C", "centigrade" to "°C", "c" to "°C",
        "fahrenheit" to "°F", "f" to "°F",
        // The three scripts that transliterate the unit names rather than borrowing them.
        "सेल्सियस" to "°C", "फारेनहाइट" to "°F", "केल्विन" to "K",
        "سیلسیس" to "°C", "فارن ہائیٹ" to "°F", "کیلون" to "K",
        "摄氏度" to "°C", "华氏度" to "°F", "开尔文" to "K",
        "grader celsius" to "°C", "grad celsius" to "°C",
        // The degree sign survives normalisation, so "in °F" is matched as written; without it the
        // one-letter "f" is too short to count, and the F was read as fluorine (roadmap 2.1).
        "°f" to "°F", "°c" to "°C",
        // Superscript as well as plain: "kg/m³" is how the app itself writes the unit.
        "gram per cubic centimetre" to "g/cm³", "g/cm3" to "g/cm³", "g/cm³" to "g/cm³",
        "kilograms per cubic metre" to "kg/m³", "kg/m3" to "kg/m³", "kg/m³" to "kg/m³",
        "picometre" to "pm", "picometer" to "pm", "pm" to "pm",
        "angstrom" to "Å",
        "gigapascal" to "GPa", "gpa" to "GPa",
        "megapascal" to "MPa", "mpa" to "MPa",
        "electronvolt" to "eV", "ev" to "eV",
        "kilojoule per mole" to "kJ/mol", "kj/mol" to "kJ/mol",
        // Time, volume, amount and molarity, so "in years" and "in millilitres" reach the same
        // target-unit path that already makes "in Fahrenheit" work on a property lookup.
        "second" to "s", "seconds" to "s", "minute" to "min", "minutes" to "min",
        "hour" to "h", "hours" to "h", "day" to "d", "days" to "d",
        "year" to "yr", "years" to "yr",
        "litre" to "L", "litres" to "L", "liter" to "L", "liters" to "L",
        "millilitre" to "mL", "millilitres" to "mL", "milliliter" to "mL", "milliliters" to "mL",
        "mole" to "mol", "moles" to "mol", "millimole" to "mmol", "millimoles" to "mmol",
        "molar" to "M", "millimolar" to "mM"
    )

    /**
     * Unit spellings in the scripts the regex scanner cannot reach.
     *
     * [com.jlindemann.science.ai.data.UnitConverter.ALIASES] already carries every Latin-script
     * form, including the Swedish, German, Spanish, French, Italian and Portuguese words. What it
     * cannot help with is Devanagari, Arabic and Han: the number-plus-unit regex matches an ASCII
     * letter run, so "११४६० साल" never presents a token for the alias table to fold. These are
     * looked up by substring instead.
     */
    val SCRIPT_UNIT_WORDS: Map<String, String> = mapOf(
        // Time
        "सेकंड" to "s", "मिनट" to "min", "घंटे" to "h", "घंटा" to "h", "दिन" to "d",
        "साल" to "yr", "वर्ष" to "yr",
        "سیکنڈ" to "s", "منٹ" to "min", "گھنٹے" to "h", "دن" to "d", "سال" to "yr",
        "秒" to "s", "分钟" to "min", "小时" to "h", "天" to "d", "年" to "yr",
        // Volume
        "लीटर" to "L", "मिलीलीटर" to "mL",
        "لیٹر" to "L", "ملی لیٹر" to "mL",
        "升" to "L", "毫升" to "mL",
        // Amount and concentration
        "मोल" to "mol", "मोलर" to "M",
        "مول" to "mol", "مولر" to "M",
        "摩尔" to "mol", "摩尔每升" to "M"
    )

    /**
     * Verbs asking for an equation to be balanced.
     *
     * A confidence hint only. The arrow is what identifies an equation — a user who writes
     * "Fe + O2 -> Fe2O3" with no verb at all is asking exactly one thing.
     */
    val BALANCE_WORDS = listOf(
        "balance", "balanced", "balancing", "balansera", "balansera formeln",
        "ausgleichen", "ausgleich", "gleiche aus", "equilibrar", "balancear", "ajustar",
        "equilibrer", "equilibrez", "bilanciare", "bilancia", "balanseer",
        "timbangin", "balansehin", "संतुलित", "संतुलन", "متوازن", "توازن",
        "配平", "平衡"
    )

    /** Words framing a question as being about a solution's concentration. */
    val SOLUTION_WORDS = listOf(
        "solution", "molarity", "molar concentration", "concentration", "concentrated",
        "losning", "molaritet", "koncentration",
        "losung", "molaritat", "konzentration",
        "solucion", "molaridad", "concentracion", "disolucion",
        "solution", "molarite", "concentration",
        "soluzione", "molarita", "concentrazione",
        "solucao", "molaridade", "concentracao",
        "oplossing", "molariteit", "konsentrasie",
        "solusyon", "konsentrasyon",
        "विलयन", "घोल", "मोलरता", "सांद्रता",
        "محلول", "مولرتا", "ارتکاز",
        "溶液", "摩尔浓度", "浓度"
    )

    /** Words framing a question as a dilution. */
    val DILUTION_WORDS = listOf(
        "dilute", "diluted", "dilution", "water down",
        "spada", "spadning", "utspadd",
        "verdunnen", "verdunnung",
        "diluir", "dilucion", "diluida",
        "diluer", "dilution",
        "diluire", "diluizione",
        "diluicao", "verdun",
        "lawin", "palabnawin",
        "तनुकरण", "पतला",
        "تخفیف", "پتلا",
        "稀释"
    )

    /** Words asking how much of a sample is left after decay. */
    val REMAINS_WORDS = listOf(
        "remain", "remains", "remaining", "left", "left over", "is left",
        "kvar", "aterstar", "blir kvar",
        "ubrig", "bleibt ubrig", "verbleibt",
        "queda", "quedan", "restante", "sobra",
        "reste", "restant", "il reste",
        "rimane", "rimanente", "resta",
        "resta", "restante", "sobra",
        "oor", "bly oor",
        "natitira", "matitira",
        "बचेगा", "बचता", "शेष",
        "باقی", "بچے گا",
        "剩下", "剩余", "还剩"
    )

    /**
     * The nine in-app tools the assistant can point at, and the words that name them.
     *
     * Lives here rather than in `strings.xml` because it is vocabulary, not display text: the same
     * reason every other multilingual word list in the assistant is Kotlin. Splitting keywords into
     * resources and answers into resources would look tidier and leave nothing tying a feature's
     * twelve spellings to the paragraph they resolve to.
     */
    val APP_FEATURE_WORDS: Map<String, List<String>> = mapOf(
        "nuclide_table" to listOf(
            "nuclide", "nuclides", "table of nuclides", "isotope table", "chart of nuclides",
            "nuklid", "nuklider", "nuklidkarta", "nuklidkarte", "nuclido", "nuclidos",
            "nucleide", "nuclide", "nuclidi", "nuclideo", "nuklied",
            "न्यूक्लाइड", "نیوکلائیڈ", "核素", "核素表"
        ),
        "emission_spectrum" to listOf(
            "emission spectrum", "emission spectra", "spectral line", "spectrum viewer",
            "emissionsspektrum", "spektrum", "espectro de emision", "espectro",
            "spectre d emission", "spettro di emissione", "espectro de emissao",
            "emissiespektrum", "spektro",
            "उत्सर्जन स्पेक्ट्रम", "اخراجی طیف", "发射光谱", "光谱"
        ),
        "flashcards" to listOf(
            "flashcard", "flashcards", "flash card", "study card",
            "flashkort", "lernkarten", "karteikarten", "tarjetas", "fichas",
            "cartes memoire", "flashcard", "carte", "cartoes", "flitskaarte",
            "फ्लैशकार्ड", "فلیش کارڈ", "抽认卡", "记忆卡"
        ),
        "achievements" to listOf(
            "achievement", "achievements", "badge", "badges", "trophy",
            "prestation", "prestationer", "erfolge", "abzeichen", "logros", "insignias",
            "succes", "obiettivi", "conquistas", "prestasies", "tagumpay",
            "उपलब्धि", "کامیابی", "成就", "徽章"
        ),
        "molar_mass" to listOf(
            "molar mass calculator", "molar mass tool", "mass calculator", "formula calculator",
            "molmassa", "molmassenrechner", "calculadora de masa molar",
            "calculateur de masse molaire", "calcolatore di massa molare",
            "calculadora de massa molar", "molmassa sakrekenaar",
            "मोलर द्रव्यमान कैलकुलेटर", "مولر ماس کیلکولیٹر", "摩尔质量计算器"
        ),
        "unit_converter" to listOf(
            "unit converter", "convert units", "conversion tool",
            "enhetsomvandlare", "einheitenumrechner", "conversor de unidades",
            "convertisseur d unites", "convertitore di unita", "conversor de unidades",
            "eenheidsomskakelaar", "unit converter",
            "इकाई परिवर्तक", "یونٹ کنورٹر", "单位换算", "单位转换"
        ),
        "ideal_gas" to listOf(
            "ideal gas", "gas law", "pv nrt",
            "ideal gas", "idealgas", "gaslag", "gasgesetz", "gas ideal", "ley de los gases",
            "gaz parfait", "gas perfetto", "gas ideal", "ideale gas",
            "आदर्श गैस", "مثالی گیس", "理想气体"
        ),
        "reaction_balancer" to listOf(
            "reaction balancer", "balance reactions", "chemical reactions tool",
            "reaktionsbalanserare", "reaktionsgleichung", "balanceador de reacciones",
            "equilibreur de reactions", "bilanciatore di reazioni",
            "balanceador de reacoes", "reaksiebalanseerder",
            "अभिक्रिया संतुलक", "تعاملات کا توازن", "反应配平", "配平"
        ),
        "capabilities" to listOf(
            "what can you do", "what do you do", "your features", "help me",
            "vad kan du", "vad kan du gora", "was kannst du", "deine funktionen",
            "que puedes hacer", "que sabes hacer", "que peux tu faire",
            "cosa puoi fare", "o que voce pode fazer", "wat kan jy doen",
            "ano ang kaya mo", "तुम क्या कर सकते हो", "آپ کیا کر سکتے ہیں",
            "你能做什么", "你会什么"
        )
    )
}
