package com.stripcheck.app.data.sayback

import com.stripcheck.app.data.match.TabletForm
import java.text.Normalizer
import java.util.Locale

/** What people do to a tablet or capsule before they swallow it. */
enum class Habit { BREAK, CRUSH, CHEW, OPEN }

/** A habit in the person's own words. When it is not [certain], the app asks before it says anything. */
data class Said(val habit: Habit, val quote: String, val certain: Boolean)

/** What the strip says. [mark] is the print that matters, such as "SR". It is [unsure] when only the AI read it. */
data class Print(val form: TabletForm?, val mark: String?, val unsure: Boolean, val strengths: List<String>)

sealed interface Finding {
    /** The words and the print do not go together. */
    data class Clash(val said: Said, val mark: String, val form: TabletForm?) : Finding

    /** The print does not say whether this may be done. */
    data class AskFirst(val said: Said, val form: TabletForm?) : Finding
    data class OtherStrength(val said: String, val printed: String) : Finding
}

/** What to ask the pharmacist. The questions are fixed text, and the findings choose among them. */
enum class Question { REPLACE, HOW, FORM, BREAK, CRUSH, CHEW, OPEN, STRENGTH, PULSE, OTHERS }

fun List<Finding>.questions(): List<Question> = flatMap { finding ->
    when (finding) {
        is Finding.Clash -> listOf(Question.HOW, Question.FORM)
        is Finding.AskFirst -> listOf(
            when (finding.said.habit) {
                Habit.BREAK -> Question.BREAK
                Habit.CRUSH -> Question.CRUSH
                Habit.CHEW -> Question.CHEW
                Habit.OPEN -> Question.OPEN
            },
        )
        is Finding.OtherStrength -> listOf(Question.STRENGTH)
    }
}.distinct()

/**
 * Compares how someone says they take a medicine with what is printed on it. These are fixed rules: the AI agents can add a
 * habit or a doubt, and both only lead to a question. They can neither give a warning nor take one back.
 */
object SayBack {
    /** The habits this text names, found with a list of Hindi, English and Hinglish words. Works without internet. */
    fun heard(text: String): List<Said> {
        val spoken = Normalizer.normalize(text, Normalizer.Form.NFC)
        return spoken.split(Regex("[.!?।,;\n]")).flatMap { clause ->
            val plain = clause.lowercase(Locale.ROOT)
            WORDS.mapNotNull { (habit, words) ->
                val at = words.find(plain) ?: return@mapNotNull null
                Said(habit, around(clause, at.range), CLEAR.getValue(habit).containsMatchIn(plain) && !DENIED.containsMatchIn(plain))
            }
        }.sortedByDescending { it.certain }.distinctBy { it.habit }
    }

    /**
     * Adds what the Listener heard. Its quotes must be in the text word for word, or they are dropped. A habit that only the
     * Listener heard is never certain.
     */
    fun merge(text: String, listener: List<Said>): List<Said> {
        val own = heard(text)
        val spoken = " ${bare(text)} "
        val extra = listener.filter { said -> bare(said.quote).let { it.isNotEmpty() && " $it " in spoken } && own.none { it.habit == said.habit } }
        return own + extra.distinctBy { it.habit }.map { it.copy(certain = false) }
    }

    /** The Doubter can turn a certain habit into a question, and never drops one. */
    fun doubt(said: List<Said>, doubted: Set<Habit>): List<Said> = said.map { if (it.habit in doubted) it.copy(certain = false) else it }

    /**
     * [name] was typed or confirmed by the user. [phone] is the phone's own reading of the photo and [reader] the Reader's.
     * A mark that only the Reader saw is unsure.
     */
    fun print(name: String, phone: String = "", reader: String = ""): Print {
        val known = listOf(name, phone.lines().filter(TabletForm::isNameOrAdvice).joinToString("\n"))
        val sure = known.firstOrNull { TabletForm.mark(it) != null }
        val strengths = TabletForm.strengths(name).ifEmpty { TabletForm.strengths(reader) }
        if (sure != null) return Print(TabletForm.of(sure), TabletForm.mark(sure), false, strengths)
        val seen = TabletForm.mark(reader)
        if (seen != null) return Print(TabletForm.of(reader), seen, " ${bare(seen)} " !in " ${bare(phone)} ", strengths)
        return Print(TabletForm.of(name) ?: TabletForm.of(reader), null, false, strengths)
    }

    fun compare(text: String, said: List<Said>, print: Print): List<Finding> {
        val findings = said.map { habit ->
            val mark = print.mark
            // Some slow-release capsules may be opened, so for those the pharmacist decides.
            if (mark != null && habit.habit != Habit.OPEN) Finding.Clash(habit, mark, print.form) else Finding.AskFirst(habit, print.form)
        }
        return findings + listOfNotNull(otherStrength(text, print.strengths))
    }

    private fun otherStrength(text: String, printed: List<String>): Finding? {
        val spoken = STRENGTH.findAll(digits(Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT)))
            .map { it.groupValues[1] + if (it.groupValues[2] in MICRO) " mcg" else " mg" }.distinct().toList()
        // With several strengths on either side it is not clear which belongs to which.
        if (spoken.size != 1 || printed.size != 1 || printed[0].substringAfter(' ') !in setOf("mg", "mcg") || spoken[0] == printed[0]) return null
        return Finding.OtherStrength(spoken[0], printed[0])
    }

    /** The matched word with up to three words on either side. */
    private fun around(clause: String, at: IntRange): String {
        val before = clause.substring(0, at.first).split(Regex("(?<=\\s)")).takeLast(4).joinToString("")
        val after = clause.substring(at.last + 1).split(Regex("(?=\\s)")).take(4).joinToString("")
        return (before + clause.substring(at) + after).trim()
    }

    private fun bare(text: String) = Normalizer.normalize(text, Normalizer.Form.NFC).lowercase(Locale.ROOT).replace(Regex("[\\p{P}\\p{S}\\s]+"), " ").trim()

    private fun digits(text: String) = text.map { if (it in '०'..'९') '0' + (it - '०') else it }.joinToString("")

    private fun rx(pattern: String) = Regex(Normalizer.normalize(pattern, Normalizer.Form.NFC))

    // Half a tablet, and not half an hour or half a glass of water.
    private const val HALF = "\\bhalf\\b(?!\\s+(an?\\s+)?(hour|past|glass|cup|spoon|day))|\\bhalves\\b|आध[ाीे](?!\\s*(घं|घन्ट|गिलास|ग्लास|कप|चम्मच|दिन))" +
        "|\\ba{1,2}dh(a|i|e|ee)\\b(?!\\s+(gh[ae]nt|glass|gilas|cup|chamm|din))|\\bquarter\\b|\\bpieces?\\b|टुकड़|\\btukd"
    private val WORDS = mapOf(
        Habit.BREAK to rx("$HALF|\\b(break|breaks|breaking|broke|split|splits|splitting|cut|cuts|cutting|divide|dividing)\\b|तोड़|काट|\\btod(h|ke|kar|ta|ti|te|na|o)?\\b|\\bkaat"),
        Habit.CRUSH to rx("\\b(crush|grind|powder|mash|dissolv)\\w*|पीस\\s?(कर|के|ती|ता|ते)|कूट\\s?(कर|के)|चूरा|पाउडर|घोल|\\b(pees|pis|koot|kut|ghol)\\s?(kar|ke|ti|ta|te)\\b|\\bchoora\\b"),
        Habit.CHEW to rx("\\bchew\\w*|चबा|\\bchaba"),
        Habit.OPEN to rx("\\bopen\\w*|खोल|\\bkhol"),
    )

    // "Todkar" alone can also mean pressing the tablet out of the strip, and "kholkar" opening the strip.
    private val CLEAR = mapOf(
        Habit.BREAK to rx(HALF),
        Habit.CRUSH to rx("\\b(crush|grind|mash|dissolv)\\w*|पीस|कूट|चूरा|घोल|\\b(pees|pis|koot|kut|ghol)\\s?(kar|ke|ti|ta|te)\\b|\\bchoora\\b"),
        Habit.CHEW to rx("."),
        Habit.OPEN to rx("capsule|कैप्सूल"),
    )

    // "I can't swallow it whole so I crush it" also holds a "not", so this leads to a question and is not taken as a no.
    private val DENIED = rx("\\b(not|never|without|nahi|nahin|mat|bina|kya|can i|should i|may i)\\b|n['’]t\\b|नहीं|नही|बिना|(^|\\s)(मत|क्या)(\\s|$)")
    private val STRENGTH = rx("(?<![\\d.])(\\d+(?:\\.\\d+)?)\\s*(mg|mcg|milligrams?|micrograms?|एमजी|एम\\.?जी\\.?|मिलीग्राम|मिग्रा|माइक्रोग्राम)")
    private val MICRO = setOf("mcg", "microgram", "micrograms", "माइक्रोग्राम")
}
