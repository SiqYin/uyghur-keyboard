package com.siqyin.uyghurkeyboard.engine

/**
 * Uyghur grammatical suffix catalog and morphophonological engine.
 *
 * Pure Kotlin (no Android dependencies) so it can be unit-tested on the JVM.
 * Works internally in UEY (Arabic script) where vowel letters (ا/ە, و/ۆ, ۇ/ۈ) and
 * uvular/velar consonants (ق/ك) are unambiguous; callers convert to ULY via
 * [Transliterator] when needed.
 *
 * Rules implemented (grounded in Uyghur grammar & checked against the 231k lexicon):
 *  - Back/front vowel harmony (rightmost non-neutral vowel a/e/o/u/ö/ü; for stems with
 *    only neutral i/é fall back to q-gh vs k-g consonant harmony, default back).
 *  - Rounding harmony for high rounded link vowels (u / ü / i), e.g. qol+um, köz+üm.
 *  - Suffix-initial devoicing (d -> t, g -> k, gh -> q) after voiceless consonants
 *    (p, t, q, k, b, s, sh, ch, x, f, h), e.g. kitab+ta, sa'et+ke, tash+qa.
 *  - Dative -gha/-ge after vowels & sonorants (r, l, n, m, ng, y, z, zh), and -qa/-ke
 *    after voiceless stops/fricatives and final gh (bagh+qa -> baghqa, bulaq+qa).
 *  - Final-syllable vowel weakening (a / e -> i) for vowel-final stems before
 *    vowel-containing suffixes (ana -> anisi, mahalla -> mahallide) and before
 *    possessive link vowels in CVC-final polysyllabic stems (bulaq -> buliqi,
 *    qelem -> qelimim, tamaq -> tamiqi), plus common verb-stem alternations
 *    (yaz -> yez-ip, kel -> kel-ip, ber -> ber-ip, al -> el-ip).
 *  - Homorganic simplification for q-final + -qi (bulaq + qi -> buliqi, never bulaqqi).
 */
object UyghurSuffixes {

    enum class Group { CASE, DERIV, PLURAL, POSSESSIVE, VERB }

    data class Suggestion(
        val ruleId: String,
        val suffixUey: String,
        val inflectedUey: String,
        val group: Group,
        val score: Int,
    )

    /** Internal result of applying one rule: display suffix (harmonized) + inflected word. */
    private class Applied(val displaySuffix: String, val inflected: String)

    private class Rule(
        val id: String,
        val group: Group,
        val priority: Int,
        val apply: (stem: String, h: Boolean, freq: (String) -> Int) -> Applied?,
    )

    private val VOWELS = setOf('ا', 'ە', 'ى', 'و', 'ۇ', 'ۆ', 'ۈ', 'ې')
    private val BACK_VOWELS = setOf('ا', 'و', 'ۇ')
    private val FRONT_VOWELS = setOf('ە', 'ۆ', 'ۈ')
    private val VOICELESS = setOf('پ', 'ت', 'ق', 'ك', 'ب', 'س', 'ش', 'چ', 'خ', 'ف', 'ھ')
    private val DATIVE_VOICED = setOf('ر', 'ل', 'ن', 'م', 'ڭ', 'ي', 'ز', 'ژ')

    val UEY_LETTERS: Set<Char> = VOWELS + setOf(
        'ئ', 'ب', 'پ', 'ت', 'ج', 'چ', 'خ', 'د', 'ر', 'ز', 'ژ',
        'س', 'ش', 'غ', 'ف', 'ق', 'ك', 'گ', 'ڭ', 'ل', 'م', 'ن', 'ھ', 'ۋ', 'ي',
    )

    /** Conjunctions/particles that do not naturally decline as nominal stems. */
    private val NON_DECLINABLE = setOf(
        "ھەم", "لېكىن", "بىراق", "ياكى", "ۋە", "مەن", "سەن", "سىز", "ئۇ",
        "ھەر", "بەلكى", "تەك", "لا", "قۇر", "غۇ", "چۇ", "مۇ",
    )

    /** Verb stems with regular vowel change in converb (-ip) and nominalizer (-ish) forms. */
    private val VERB_SHIFT_STEM = mapOf(
        "ياز" to "يېز",
        "كەل" to "كېل",
        "بەر" to "بېر",
        "ئال" to "ئېل",
        "بار" to "بېر",
    )

    private fun isBack(stem: String): Boolean {
        for (i in stem.length - 1 downTo 0) {
            val c = stem[i]
            if (c in BACK_VOWELS) return true
            if (c in FRONT_VOWELS) return false
        }
        // Only neutral vowels (ى / ې): q/gh/x pull back, k/g pull front, default back.
        for (i in stem.length - 1 downTo 0) {
            when (stem[i]) {
                'ق', 'غ', 'خ' -> return true
                'ك', 'گ' -> return false
            }
        }
        return true
    }

    /** High rounded/neutral link vowel chosen by the last non-neutral vowel (o/u -> u, ö/ü -> ü, else i). */
    private fun roundedLink(stem: String): Char {
        for (i in stem.length - 1 downTo 0) {
            when (stem[i]) {
                'و', 'ۇ' -> return 'ۇ'
                'ۆ', 'ۈ' -> return 'ۈ'
                'ا', 'ە' -> return 'ى'
                'ى', 'ې' -> { /* neutral: keep scanning */ }
                else -> Unit
            }
        }
        return 'ى'
    }

    private fun roundedLiqSuffix(h: Boolean, stem: String): String {
        for (i in stem.length - 1 downTo 0) {
            when (stem[i]) {
                'و', 'ۇ' -> return "لۇق"
                'ۆ', 'ۈ' -> return "لۈك"
                'ا' -> return "لىق"
                'ە' -> return "لىك"
                'ى', 'ې' -> Unit
                else -> Unit
            }
        }
        return if (h) "لىق" else "لىك"
    }

    private fun isVowel(c: Char) = c in VOWELS

    /** Raise final open/closed unstressed a/e to i: ا or ە -> ى at the end of the stem. */
    private fun raiseFinalLowVowel(s: String): String =
        if (s.isNotEmpty() && (s.last() == 'ا' || s.last() == 'ە')) s.dropLast(1) + "ى" else s

    /**
     * Attach a consonant-initial suffix (or the consonant part of a suffix) to a nominal stem.
     * @param raiseVowelFinal raise stem-final ا/ە -> ى when stem ends in a vowel
     * @param raiseCvc try raising penultimate vowel of CVC-final stems (used for possessives)
     */
    private fun attachCons(
        stem: String,
        suffix: String,
        raiseVowelFinal: Boolean = true,
        raiseCvc: Boolean = false,
        freq: (String) -> Int = { 0 },
    ): String {
        val last = stem.last()
        if (isVowel(last)) {
            val base = if (raiseVowelFinal && (last == 'ا' || last == 'ە')) raiseFinalLowVowel(stem) else stem
            return base + suffix
        }
        if (raiseCvc && stem.length >= 3 && (stem[stem.length - 2] == 'ا' || stem[stem.length - 2] == 'ە')) {
            val raised = StringBuilder(stem).also { it[stem.length - 2] = 'ى' }.toString()
            val unraised = stem
            val rForm = raised + suffix
            val uForm = unraised + suffix
            val rf = freq(rForm)
            val uf = freq(uForm)
            val chooseRaised = when {
                rf != uf -> rf > uf
                stem[stem.length - 2] == 'ە' -> true
                last == 'ق' || last == 'ر' || last == 'م' -> true
                else -> false
            }
            return if (chooseRaised) rForm else uForm
        }
        return stem + suffix
    }

    private fun nomStem(stem: String, suffix: String, freq: (String) -> Int): String {
        // Special demonstrative genitive/accusative: بۇ -> بۇنىڭ / بۇنى, شۇ -> شۇنىڭ / شۇنى.
        if (suffix.startsWith("نى") || suffix.startsWith("نىڭ")) {
            if (stem == "بۇ" || stem == "شۇ") return stem + suffix
        }
        return attachCons(stem, suffix, raiseVowelFinal = true, raiseCvc = false, freq = freq)
    }

    private fun locSuffix(stem: String, h: Boolean): String {
        val last = stem.last()
        val voicelessAfter = last in VOICELESS || last == 'غ'
        return if (voicelessAfter) (if (h) "تا" else "تە") else (if (h) "دا" else "دە")
    }

    private fun datSuffix(stem: String, h: Boolean): String {
        val last = stem.last()
        return when {
            isVowel(last) || last in DATIVE_VOICED -> if (h) "غا" else "گە"
            else -> if (h) "قا" else "كە"
        }
    }

    private fun datAttach(stem: String, suffix: String): String {
        val base = if (stem.last() == 'ە') raiseFinalLowVowel(stem) else stem
        return base + suffix
    }

    private fun verbConvForm(stem: String): Pair<String, String> {
        // Returns (link+suffix display, inflected form) for converb -p.
        if (isVowel(stem.last())) {
            return Pair("پ", stem + "پ")
        }
        val vStem = VERB_SHIFT_STEM[stem] ?: stem
        val link = roundedLink(stem)
        return Pair(link.toString() + "پ", vStem + link + "پ")
    }


    private fun verbPastForm(stem: String, personSuffix: String): Pair<String, String> {
        val cons = if (stem.last() in VOICELESS) "ت" else "د"
        val suf = cons + personSuffix
        return Pair(suf, stem + suf)
    }

    private val RULES: List<Rule> = buildList {
        // ---------------- CASE (declension) ----------------
        add(Rule("gen", Group.CASE, 110) { s, _, f ->
            val suf = "نىڭ"
            Applied(suf, nomStem(s, suf, f))
        })
        add(Rule("acc", Group.CASE, 106) { s, _, f ->
            val suf = "نى"
            Applied(suf, nomStem(s, suf, f))
        })
        add(Rule("dat", Group.CASE, 108) { s, h, _ ->
            val suf = datSuffix(s, h)
            Applied(suf, datAttach(s, suf))
        })
        add(Rule("loc", Group.CASE, 104) { s, h, f ->
            val suf = locSuffix(s, h)
            Applied(suf, nomStem(s, suf, f))
        })
        add(Rule("abl", Group.CASE, 101) { s, _, f ->
            val suf = if (s.last() in VOICELESS) "تىن" else "دىن"
            Applied(suf, nomStem(s, suf, f))
        })
        add(Rule("locqual", Group.CASE, 93) { s, _, f ->
            val suf = if (s.last() in VOICELESS) "تىكى" else "دىكى"
            Applied(suf, nomStem(s, suf, f))
        })
        add(Rule("sim", Group.CASE, 79) { s, _, f ->
            val suf = if (s.last() in VOICELESS) "تەك" else "دەك"
            Applied(suf, nomStem(s, suf, f))
        })
        add(Rule("lim", Group.CASE, 74) { s, h, _ ->
            val suf = if (s.last() in VOICELESS) (if (h) "قىچە" else "كىچە") else (if (h) "غىچە" else "گىچە")
            Applied(suf, datAttach(s, suf))
        })
        add(Rule("rep", Group.CASE, 68) { s, _, f ->
            val suf = "نىڭكى"
            Applied(suf, nomStem(s, suf, f))
        })
        add(Rule("equ", Group.CASE, 80) { s, _, f ->
            val suf = "چە"
            Applied(suf, nomStem(s, suf, f))
        })

        // ---------------- PLURAL ----------------
        add(Rule("pl", Group.PLURAL, 115) { s, h, f ->
            val suf = if (h) "لار" else "لەر"
            Applied(suf, nomStem(s, suf, f))
        })

        // ---------------- DERIVATION ----------------
        // Relational adjectivizer -qi/-ki (explicitly requested: bulaq + -qi -> buliqi).
        add(Rule("rel_qi", Group.DERIV, 126) { s, h, f ->
            val suf = if (h) "قى" else "كى"
            val out = if (s.last() == 'ق' && suf == "قى") {
                // Homorganic coalescence + vowel weakening: بۇلاق + قى -> بۇلىقى (buliqi)
                val raised = if (s.length >= 3 && (s[s.length - 2] == 'ا' || s[s.length - 2] == 'ە')) {
                    StringBuilder(s).also { it[s.length - 2] = 'ى' }.toString()
                } else {
                    raiseFinalLowVowel(s)
                }
                raised + "ى"
            } else {
                attachCons(s, suf, raiseVowelFinal = false, raiseCvc = false, freq = f)
            }
            Applied(suf, out)
        })
        add(Rule("liq", Group.DERIV, 105) { s, h, f ->
            val suf = roundedLiqSuffix(h, s)
            Applied(suf, attachCons(s, suf, raiseVowelFinal = true, raiseCvc = false, freq = f))
        })
        add(Rule("chi", Group.DERIV, 100) { s, _, f ->
            val suf = "چى"
            Applied(suf, attachCons(s, suf, raiseVowelFinal = true, raiseCvc = false, freq = f))
        })
        add(Rule("siz", Group.DERIV, 86) { s, _, f ->
            val suf = "سىز"
            Applied(suf, attachCons(s, suf, raiseVowelFinal = true, raiseCvc = false, freq = f))
        })
        add(Rule("siman", Group.DERIV, 70) { s, _, f ->
            val suf = "سىمان"
            Applied(suf, attachCons(s, suf, raiseVowelFinal = true, raiseCvc = false, freq = f))
        })
        add(Rule("xana", Group.DERIV, 66) { s, _, f ->
            val suf = "خانا"
            Applied(suf, attachCons(s, suf, raiseVowelFinal = true, raiseCvc = false, freq = f))
        })

        // ---------------- POSSESSIVE / PERSON ----------------
        add(Rule("poss1sg", Group.POSSESSIVE, 99) { s, _, f ->
            if (isVowel(s.last())) {
                Applied("م", attachCons(s, "م", raiseVowelFinal = false, freq = f))
            } else {
                val link = roundedLink(s)
                val suf = link.toString() + "م"
                Applied(suf, attachCons(s, suf, raiseCvc = true, freq = f))
            }
        })
        add(Rule("poss3", Group.POSSESSIVE, 96) { s, _, f ->
            if (isVowel(s.last())) {
                Applied("سى", attachCons(s, "سى", raiseVowelFinal = true, freq = f))
            } else {
                Applied("ى", attachCons(s, "ى", raiseCvc = true, freq = f))
            }
        })
        add(Rule("poss2sg", Group.POSSESSIVE, 92) { s, _, f ->
            if (isVowel(s.last())) {
                Applied("ڭ", attachCons(s, "ڭ", raiseVowelFinal = false, freq = f))
            } else {
                val link = roundedLink(s)
                val suf = link.toString() + "ڭ"
                Applied(suf, attachCons(s, suf, raiseCvc = true, freq = f))
            }
        })
        add(Rule("poss1pl", Group.POSSESSIVE, 85) { s, _, f ->
            if (isVowel(s.last())) {
                Applied("مىز", attachCons(s, "مىز", raiseVowelFinal = true, freq = f))
            } else {
                Applied("ىمىز", attachCons(s, "ىمىز", raiseCvc = true, freq = f))
            }
        })
        add(Rule("poss2pol", Group.POSSESSIVE, 81) { s, _, f ->
            val suf = "ڭىز"
            Applied(suf, attachCons(s, suf, raiseVowelFinal = true, raiseCvc = true, freq = f))
        })
        add(Rule("poss_resp", Group.POSSESSIVE, 76) { s, _, f ->
            val suf = "لىرى"
            Applied(suf, attachCons(s, suf, raiseVowelFinal = true, freq = f))
        })

        // ---------------- VERBAL SUFFIXES ----------------
        add(Rule("v_pres", Group.VERB, 108) { s, _, _ ->
            if (isVowel(s.last())) {
                Applied("يدۇ", s + "يدۇ")
            } else {
                Applied("ىدۇ", s + "ىدۇ")
            }
        })
        add(Rule("v_past3", Group.VERB, 98) { s, _, _ ->
            val (disp, out) = verbPastForm(s, "ى")
            Applied(disp, out)
        })
        add(Rule("v_past1", Group.VERB, 93) { s, _, _ ->
            val (disp, out) = verbPastForm(s, "ىم")
            Applied(disp, out)
        })
        add(Rule("v_part", Group.VERB, 97) { s, h, _ ->
            val suf = when {
                s.last() in VOICELESS -> if (h) "قان" else "كەن"
                else -> if (h) "غان" else "گەن"
            }
            // Final gh/q stems coalesce nicely without extra change in orthography.
            Applied(suf, s + suf)
        })
        add(Rule("v_nom", Group.VERB, 96) { s, _, _ ->
            if (isVowel(s.last())) {
                Applied("ش", s + "ش")
            } else {
                val vStem = VERB_SHIFT_STEM[s] ?: s
                val link = roundedLink(s)
                val suf = link.toString() + "ش"
                Applied(suf, vStem + suf)
            }
        })
        add(Rule("v_inf", Group.VERB, 94) { s, h, _ ->
            val suf = if (h) "ماق" else "مەك"
            Applied(suf, s + suf)
        })
        add(Rule("v_conv", Group.VERB, 102) { s, _, _ ->
            val (disp, out) = verbConvForm(s)
            Applied(disp, out)
        })
        add(Rule("v_negpres", Group.VERB, 87) { s, h, _ ->
            val suf = if (h) "مايدۇ" else "مەيدۇ"
            Applied(suf, s + suf)
        })
        add(Rule("v_cop", Group.VERB, 70) { s, _, _ ->
            val suf = if (s.last() in VOICELESS) "تۇر" else "دۇر"
            Applied(suf, s + suf)
        })
    }

    private val RULE_MAP: Map<String, Rule> = RULES.associateBy { it.id }

    fun isValidUeyWord(word: String): Boolean {
        if (word.isEmpty() || word.length > 48) return false
        if (word.contains("ئئ")) return false
        return word.all { it in UEY_LETTERS }
    }

    private fun computeRule(rule: Rule, stem: String, freq: (String) -> Int): Suggestion? {
        val h = isBack(stem)
        val applied = rule.apply(stem, h, freq) ?: return null
        val inflected = applied.inflected
        if (inflected == stem || !isValidUeyWord(inflected) || !isValidUeyWord(applied.displaySuffix)) return null
        val wf = freq(inflected)
        val attestedBonus = if (wf > 0) 1500 + minOf(wf, 400) else 0
        val score = rule.priority + attestedBonus
        return Suggestion(rule.id, applied.displaySuffix, inflected, rule.group, score)
    }

    /** Apply a single rule by id (used to re-derive from the actual word currently on screen). */
    fun inflectByRule(stemUey: String, ruleId: String, freq: (String) -> Int = { 0 }): Suggestion? {
        val rule = RULE_MAP[ruleId] ?: return null
        if (stemUey.isEmpty() || !stemUey.all { it in UEY_LETTERS } || stemUey in NON_DECLINABLE) return null
        return computeRule(rule, stemUey, freq)
    }

    /**
     * Suggest a balanced, non-redundant list of suffixes for [stemUey].
     *
     * - Only includes VERB suggestions when at least two verbal inflections are attested
     *   in the bundled dictionary (data-driven verb evidence, avoids turning pure nouns into verbs).
     * - Deduplicates identical inflected outputs (prefers the higher-priority rule, so for
     *   bulaq -> buliqi the adjectival rule -qi wins over 3rd-person -i and displays -qi).
     * - Round-robin across grammatical groups so case declensions, -qi derivation, plural
     *   and possessive endings all appear rather than crowding each other out.
     */
    fun suggest(
        stemUey: String,
        limit: Int = 6,
        freq: (String) -> Int = { 0 },
    ): List<Suggestion> {
        val clean = stemUey.trim()
        if (limit <= 0 || clean.length < 2 || !clean.all { it in UEY_LETTERS } || clean in NON_DECLINABLE) {
            return emptyList()
        }

        val all = RULES.mapNotNull { computeRule(it, clean, freq) }

        // Deduplicate by inflected word: higher score first (priority breaks ties in favor of rel_qi).
        val byWord = LinkedHashMap<String, Suggestion>()
        for (s in all.sortedWith(compareByDescending<Suggestion> { it.score }.thenBy { RULE_MAP[it.ruleId]!!.priority })) {
            if (!byWord.containsKey(s.inflectedUey)) byWord[s.inflectedUey] = s
        }
        val dedup = byWord.values.toList()

        val byGroup = dedup.groupBy { it.group }.mapValues { (_, list) ->
            list.sortedWith(compareByDescending<Suggestion> { it.score }.thenByDescending { RULE_MAP[it.ruleId]!!.priority })
        }

        val verbEvidenceCount = (byGroup[Group.VERB] ?: emptyList()).count { freq(it.inflectedUey) > 0 }
        val activeGroups = buildList {
            add(Group.CASE)
            add(Group.DERIV)
            add(Group.PLURAL)
            add(Group.POSSESSIVE)
            if (verbEvidenceCount >= 2 || clean.length <= 4 && verbEvidenceCount >= 1) add(Group.VERB)
        }

        val groupCaps = mapOf(
            Group.CASE to 3,
            Group.DERIV to 2,
            Group.PLURAL to 1,
            Group.POSSESSIVE to 2,
            Group.VERB to 2,
        )
        val positions = HashMap<Group, Int>()
        val out = ArrayList<Suggestion>(limit)
        val pickedWords = HashSet<String>()
        val pickedRules = HashSet<String>()

        // Round-robin passes across active groups respecting caps.
        var progress = true
        while (out.size < limit && progress) {
            progress = false
            for (g in activeGroups) {
                if (out.size >= limit) break
                val used = positions[g] ?: 0
                val cap = groupCaps[g] ?: 1
                if (used >= cap) continue
                val list = byGroup[g].orEmpty()
                if (used >= list.size) continue
                val item = list[used]
                positions[g] = used + 1
                progress = true
                // Prefer distinct suffix labels so two slots don't show identical "-qi" etc.
                if (item.inflectedUey in pickedWords) continue
                if (item.suffixUey in out.map { it.suffixUey } && g != Group.CASE) continue
                pickedWords.add(item.inflectedUey)
                pickedRules.add(item.ruleId)
                out.add(item)
            }
        }
        return out
    }
}
