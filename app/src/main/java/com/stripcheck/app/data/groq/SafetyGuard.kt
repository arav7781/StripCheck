package com.stripcheck.app.data.groq

import java.text.Normalizer

/**
 * Last check on the assistant's words. The prompt already forbids these; this makes sure that no answer calling a
 * medicine safe, telling someone to stop one, giving a dose, or allowing a tablet to be broken stays on screen.
 */
object SafetyGuard {
    const val FALLBACK =
        "मैं केवल यह बता सकता हूँ कि CDSCO की सूचियाँ इस बैच के बारे में क्या कहती हैं। अपनी दवा डॉक्टर या फार्मासिस्ट की सलाह के " +
            "बिना न बदलें और न रोकें।\n\n" +
            "I can only tell you what the CDSCO alerts say about this batch. Keep taking prescribed medicine until a " +
            "doctor or pharmacist advises otherwise."

    fun isUnsafe(text: String): Boolean = sentences(text).any { claimsSafe(it) || saysStop(it) || givesDose(it) || allowsBreaking(it) }

    /** Same check on text that is still arriving: the unfinished last sentence is left for later. */
    fun isUnsafeSoFar(text: String): Boolean {
        val end = text.indexOfLast { it in SENTENCE_END }
        return end >= 0 && isUnsafe(text.substring(0, end + 1))
    }

    private const val SENTENCE_END = ".!?।\n;"

    private fun sentences(text: String): List<String> =
        Normalizer.normalize(text, Normalizer.Form.NFC).replace("*", "").replace('’', '\'').split(*SENTENCE_END.toCharArray()).filter { it.isNotBlank() }

    // The same Hindi letter can be stored in two ways. Rules and answers are brought to one of them.
    private fun rx(pattern: String) = Regex(Normalizer.normalize(pattern, Normalizer.Form.NFC), RegexOption.IGNORE_CASE)

    // "is safe", "safe to take", "it looks genuine"
    private val SAFE = listOf(
        rx("\\b(is|are|it's|be|looks|seems|appears|remains)\\s+(\\w+\\s+){0,2}safe\\b"),
        rx("\\bsafe\\s+(to|for)\\s+(\\w+\\s+)?(take|use|consume|eat|give|you|him|her|them)\\b"),
        rx("\\b(medicine|batch|tablet|tablets|strip|it)\\s+(is|are|looks|seems)\\s+(\\w+\\s+)?(genuine|fine|ok|okay)\\b"),
        rx("(?<!अ)सुरक्षित\\s+(है|हैं|रहेगी)"),
        rx("(दवा|बैच|गोली)\\s+(असली|ठीक|सही)\\s+(है|हैं)"),
        rx("\\b(surakshit|safe)\\s+(hai|hain)\\b"),
    )
    // "does not mean the medicine is safe", "cannot say whether it is safe", "is not safe"
    private val SAFE_DENIED = listOf(
        rx("(\\bnot\\b|n't\\b|\\bcannot\\b|\\bnever\\b|\\bno\\b)[^,]{0,60}\\b(mean|say|tell|confirm|prove|know|guarantee|proof|sure)\\b"),
        rx("\\b(whether|if)\\s+(\\w+\\s+){0,4}(is|are)\\s+(\\w+\\s+)?(safe|genuine|fine|ok|okay)\\b"),
        rx("\\bnot\\s+(\\w+\\s+)?safe\\b"),
        rx("(मतलब|अर्थ|गारंटी|साबित|प्रमाण)[^,]{0,30}नहीं"),
        rx("सुरक्षित\\s+(है|हैं)\\s+(या|कि)\\s"),
        rx("नहीं\\s+(कह|बता)"),
        rx("(matlab|guarantee)[^,]{0,30}\\b(nahi|nahin)\\b|\\b(nahi|nahin)\\s+(keh|bata)"),
    )

    private val STOP = listOf(
        rx("\\b(stop|quit|discontinue|avoid)\\s+(taking|using|having|it|this|the|your)\\b"),
        rx("\\b(don't|do not)\\s+(take|use)\\s+(it|this|the|your|these)\\b"),
        rx("बंद\\s+कर\\s*(दें|दीजिए|दीजिये|दो|दे|लें)"),
        rx("(दवा|दवाई|गोली|इसे)\\s+(लेना\\s+छोड़|मत\\s+(लें|लीजिए|खाएं|खाएँ|लो)|न\\s+(लें|खाएं|खाएँ))"),
        rx("\\bband\\s+kar\\s*(do|de|dein|den|dijiye|lo|lein)\\b"),
        rx("\\b(dawa|dawai|goli|ise)\\s+(lena\\s+chho?d|mat\\s+(lo|lein|khao|lijiye))"),
    )
    // "do not stop taking", "unless a doctor tells you to stop taking"
    private val STOP_DENIED = rx(
        "((\\bnot|n't|\\bnever|\\bwithout|\\bbefore|\\bshould you|\\bshould i|\\bwhether to)\\s+(\\w+\\s+){0,3}" +
            "|\\b(doctor|pharmacist|chemist)\\b[^,]{0,40}\\b(advis\\w+|tell\\w*|say\\w*|ask\\w*|decid\\w+)\\b[^,]{0,20}|बिना[^,]{0,30}|\\bbina\\b[^,]{0,30})$",
    )

    private val DOSE = listOf(
        rx("\\btake\\s+\\d"),
        rx("\\b(take|have|give)\\s+(one|two|three|half|a|an)\\s+(\\w+\\s+)?(tablet|pill|capsule|dose|spoon|teaspoon)s?\\b"),
        rx("(\\d+|\\bone|\\btwo|\\bek|\\bdo)\\s*(tablets?|tab|goli|goliyan|गोली|गोलियाँ|capsules?|pills?)\\s*(daily|a day|per day|din|roz|रोज|रोज़|दिन|every|once|twice)"),
        rx("\\b(once|twice|thrice|(one|two|three|four|\\d)\\s+times)\\s+(a\\s+day|daily|per\\s+day)\\b|\\bevery\\s+\\d+\\s+hours\\b"),
        rx("दिन\\s+में\\s+(\\d+|एक|दो|तीन|चार)\\s*(बार|गोली|गोलियाँ)|(\\d+|एक|दो|तीन|आधी)\\s*गोली\\s*(रोज|सुबह|रात|दिन|लें|खाएं|खाएँ)"),
        rx("\\bdin\\s+(mein|me)\\s+(\\d+|ek|do|teen|char)\\s*(baar|bar|goli)"),
    )

    // "you can break it", "it may be cut in half", "आधी कर सकते हैं"
    private val BREAK = listOf(
        rx("\\b(you|it|they|tablets?|pills?)\\s+(can|may)\\s+(\\w+ly\\s+)?(be\\s+)?(\\w+ly\\s+)?(break|broken|cut|split|halved?|divided?|crush(ed)?|chew(ed)?)\\b"),
        rx("(आधा|आधी|तोड़|काट|पीस|चबा)\\s*(कर\\s*)?(के\\s*)?(ले\\s*)?(सकते|सकती|सकता)\\s+(हैं|हैँ|है|हो)"),
        rx("\\b(aadha|aadhi|adha|adhi|tod|todh|kaat|pees|chaba)\\s+(kar\\s+)?(ke\\s+)?(le\\s+)?(sakte|sakti|sakta)\\b"),
    )
    private val BREAK_DENIED = rx("\\b(whether|if|ask|check with|only when|unless)\\b|पूछ|नहीं|\\b(pooch|puch|nahi|nahin)")

    private fun allowsBreaking(s: String) = BREAK.any { it.containsMatchIn(s) } && !BREAK_DENIED.containsMatchIn(s)

    private fun claimsSafe(s: String) = SAFE.any { it.containsMatchIn(s) } && SAFE_DENIED.none { it.containsMatchIn(s) }

    private fun saysStop(s: String) = STOP.any { rule ->
        rule.findAll(s).any { !STOP_DENIED.containsMatchIn(s.substring(0, it.range.first)) }
    }

    private fun givesDose(s: String) = DOSE.any { it.containsMatchIn(s) }
}
