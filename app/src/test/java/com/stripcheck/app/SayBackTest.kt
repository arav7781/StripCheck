package com.stripcheck.app

import com.stripcheck.app.data.match.TabletForm
import com.stripcheck.app.data.sayback.Agents
import com.stripcheck.app.data.sayback.Finding
import com.stripcheck.app.data.sayback.Habit
import com.stripcheck.app.data.sayback.Notes
import com.stripcheck.app.data.sayback.Question
import com.stripcheck.app.data.sayback.Said
import com.stripcheck.app.data.sayback.SayBack
import com.stripcheck.app.data.sayback.questions
import com.stripcheck.app.nav.SayBackPage
import java.io.IOException
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SayBackTest {
    private val slow = "Metoprolol Succinate Prolonged-release Tablets IP 50 mg"

    private fun habits(text: String) = SayBack.heard(text).associate { it.habit to it.certain }

    @Test
    fun hearsHindiEnglishAndHinglish() {
        for (text in listOf(
            "मैं आधी गोली लेती हूँ", "main aadhi goli todkar leti hoon", "I take half a tablet at night", "I cut it into two pieces", "गोली के दो टुकड़े करता हूँ",
        )) assertEquals(text, mapOf(Habit.BREAK to true), habits(text))
        for (text in listOf("I crush it in water", "गोली पीसकर देती हूँ", "pees kar deti hoon", "पानी में घोलकर"))
            assertEquals(text, mapOf(Habit.CRUSH to true), habits(text))
        assertEquals(mapOf(Habit.CHEW to true), habits("चबाकर खाता हूँ"))
        assertEquals(mapOf(Habit.OPEN to true), habits("I open the capsule and mix it with food"))
    }

    @Test
    fun halfAnHourIsNotHalfATablet() {
        for (text in listOf("I take it half an hour after food", "खाने के आधे घंटे बाद लेती हूँ", "आधा गिलास पानी के साथ", "aadha ghanta baad", "with half a glass of water", "I swallow it with water"))
            assertEquals(text, emptyMap<Habit, Boolean>(), habits(text))
    }

    @Test
    fun asksWhenTheWordsCanMeanSomethingElse() {
        // Pressed out of the strip, or broken? Denied, or done because it cannot be swallowed? Only the person knows.
        for (text in listOf("todkar leti hoon", "तोड़कर लेती हूँ", "I never break it", "मैं इसे आधी नहीं करती", "Can I take half?", "I can't swallow it so I crush it", "kholkar leta hoon"))
            assertTrue(text, habits(text).values.single() == false)
    }

    @Test
    fun bothWaysOfStoringAHindiLetterAreTheSame() {
        assertEquals(habits("तो\u095Cकर"), habits("तो\u0921\u093Cकर"))
        assertEquals(setOf(Habit.BREAK), habits("तो\u095Cकर").keys)
    }

    @Test
    fun theListenerNeedsTheExactWordsAndNeverMakesACertainty() {
        val text = "I nibble a bit in the morning, the rest later"
        val real = Said(Habit.BREAK, "nibble a bit", certain = true)
        assertEquals(listOf(real.copy(certain = false)), SayBack.merge(text, listOf(real, Said(Habit.CRUSH, "crush it", certain = true), Said(Habit.CHEW, "", certain = true))))
        // It cannot take back what the word list heard.
        assertEquals(mapOf(Habit.BREAK to true), SayBack.merge("I take half a tablet", emptyList()).associate { it.habit to it.certain })
    }

    @Test
    fun theDoubterOnlyMakesQuestions() {
        val said = SayBack.heard("I take half a tablet")
        assertEquals(said.map { it.copy(certain = false) }, SayBack.doubt(said, setOf(Habit.BREAK, Habit.CHEW)))
        assertEquals(said, SayBack.doubt(said, emptySet()))
    }

    @Test
    fun readsTheMarkOnTheStrip() {
        assertEquals("Prolonged-release", TabletForm.mark(slow))
        assertEquals("SR", TabletForm.mark("Diclofenac Tablets 100 mg SR"))
        assertEquals("Gastro-resistant", TabletForm.mark("Pantoprazole Gastro-resistant Tablets IP 40 mg"))
        assertEquals("MR", TabletForm.mark("Gliclazide MR 60 Tablets"))
        assertNull(TabletForm.mark("Paracetamol Tablets IP 650 mg"))
        assertEquals("Swallow whole", TabletForm.mark("Swallow whole. Keep out of reach of children"))
    }

    @Test
    fun aMarkThatOnlyTheReaderSawIsAskedAbout() {
        assertFalse(SayBack.print(slow).unsure)
        val alone = SayBack.print("Glycomet 500", phone = "GLYCOMET 500\nBatch X12", reader = "Glycomet SR 500 tablets")
        assertEquals("SR" to true, alone.mark to alone.unsure)
        val both = SayBack.print("Glycomet 500", phone = "GLYCOMET SR 500\nBatch X12", reader = "Glycomet SR 500 tablets")
        assertEquals("SR" to false, both.mark to both.unsure)
        // Letters in a licence number are no mark.
        assertNull(SayBack.print("Paracetamol Tablets IP", phone = "Lic. No. 12/CR/2020").mark)
    }

    @Test
    fun comparesWordsWithPrint() {
        fun findings(text: String, name: String) = SayBack.compare(text, SayBack.heard(text), SayBack.print(name))
        val clash = findings("main aadhi goli leti hoon", slow).single() as Finding.Clash
        assertEquals("Prolonged-release" to TabletForm.SLOW, clash.mark to clash.form)
        assertTrue("aadhi goli" in clash.said.quote)
        assertEquals(TabletForm.ASK, (findings("I take half", "Telmisartan Tablets IP 40 mg").single() as Finding.AskFirst).form)
        assertNull((findings("I take half", "Dolo").single() as Finding.AskFirst).form)
        assertTrue(findings("I open the capsule", "Omeprazole Gastro-resistant Capsules IP 20 mg").single() is Finding.AskFirst)
        assertEquals(emptyList<Finding>(), findings("I swallow it with water after dinner", slow))
    }

    @Test
    fun noticesAnotherStrength() {
        fun strength(text: String, name: String) = SayBack.compare(text, emptyList(), SayBack.print(name)).singleOrNull()
        assertEquals(Finding.OtherStrength("80 mg", "40 mg"), strength("I take the 80 mg one", "Telmisartan Tablets IP 40 mg"))
        assertEquals(Finding.OtherStrength("80 mg", "40 mg"), strength("८० एमजी वाली", "Telmisartan Tablets IP 40 mg"))
        assertNull(strength("40mg at night", "Telmisartan Tablets IP 40 mg"))
        assertNull(strength("two tablets", "Telmisartan Tablets IP 40 mg"))
        assertNull(strength("10 mg", "Pantoprazole 40 mg and Domperidone 30 mg Capsules"))
    }

    @Test
    fun choosesWhatToAskThePharmacist() {
        fun questions(text: String, name: String) = SayBack.compare(text, SayBack.heard(text), SayBack.print(name)).questions()
        assertEquals(listOf(Question.HOW, Question.FORM), questions("I take half a tablet and crush it", "Diclofenac Tablets 100 mg SR"))
        assertEquals(listOf(Question.BREAK), questions("I take half", "Telmisartan Tablets IP 40 mg"))
        assertEquals(listOf(Question.OPEN), questions("I open the capsule", "Omeprazole Gastro-resistant Capsules IP 20 mg"))
        assertEquals(listOf(Question.STRENGTH), questions("I take the 80 mg one", "Telmisartan Tablets IP 40 mg"))
        assertEquals(emptyList<Question>(), questions("I swallow it with water", "Telmisartan Tablets IP 40 mg"))
        val page = SayBackPage("Diclofenac SR", batch = "AB1").note("I take half", "SR", listOf(Question.HOW, Question.FORM))
        assertEquals(listOf(Question.HOW, Question.FORM), page.questions())
        assertEquals(emptyList<Question>(), SayBackPage("Dolo").note().questions())
    }

    @Test
    fun readsWhatTheAgentsSend() {
        val heard = Notes() + """{"agent":"listener","done":true,"habits":[{"habit":"BREAK","quote":"aadhi goli"},{"habit":"STOP","quote":"x"},7]}"""
        assertEquals(Notes(habits = listOf(Said(Habit.BREAK, "aadhi goli", false))), heard)
        val read = heard + """{"agent":"reader","done":true,"print":{"name":"Glycomet SR 500","advice":""}}"""
        assertEquals("Glycomet SR 500", read.print)
        assertEquals(setOf(Habit.OPEN), (read + """{"agent":"doubter","done":true,"doubts":["OPEN","SAFE",null]}""").doubts)
        for (line in listOf("", "no", "{", "[]", """{"agent":"doubter","done":false}""", """{"agent":"judge","done":true}""", """{"agent":"reader","done":true}"""))
            assertEquals(line, heard, heard + line)
    }

    @Test
    fun asksTheServerAndKeepsWhatArrived() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse(body = "{\"agent\":\"listener\",\"done\":true,\"habits\":[]}\n{\"agent\":\"doubter\",\"done\":true,\"doubts\":[\"BREAK\"]}\n"))
            server.enqueue(MockResponse(code = 503))
            server.start()
            val agents = Agents(OkHttpClient(), server.url("/").toString())
            val said = SayBack.heard("main aadhi goli leti hoon")
            val notes = agents.ask("main aadhi goli leti hoon", said, null).toList()
            assertEquals(listOf(Notes(emptyList()), Notes(emptyList(), doubts = setOf(Habit.BREAK))), notes)
            val request = server.takeRequest()
            assertEquals("/v1/say-back", request.url.encodedPath)
            assertEquals("""{"words":"main aadhi goli leti hoon","heard":[{"habit":"BREAK","quote":"main aadhi goli leti hoon"}]}""", request.body!!.utf8())
            assertTrue(runCatching { agents.ask("x", emptyList(), null).toList() }.exceptionOrNull() is IOException)
        }
    }
}
