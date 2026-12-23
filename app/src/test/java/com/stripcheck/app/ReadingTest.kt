package com.stripcheck.app

import com.stripcheck.app.data.alerts.Coverage
import com.stripcheck.app.data.match.FailureReason
import com.stripcheck.app.data.match.spelled
import com.stripcheck.app.data.match.testNames
import com.stripcheck.app.ml.StripFields
import com.stripcheck.app.ml.StripFields.Field
import com.stripcheck.app.ml.VisionReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingTest {
    private fun vision(batch: String, sure: Double, more: String = "") = VisionReader.parse(
        "Here you go:\n```json\n{\"items\":[{\"brand\":\"CarePanta D2\",\"batch\":\"$batch\",\"exp\":\"05/2028\",\"confidence\":{\"batch\":$sure,\"brand\":0.9}}$more]}\n```",
    )

    private val phone = StripFields(batch = "ITP25001", exp = "2028-05", raw = "B.No. ITP25001 EXP 05/2028")

    @Test
    fun agreementNeedsNoCheck() {
        val merged = VisionReader.merge(phone, vision("ITP 25001", 0.95), fromCode = false).single()
        assertFalse(Field.BATCH in merged.doubtful)
        assertEquals("CarePanta D2", merged.brand)
    }

    @Test
    fun differenceOrDoubtIsMarked() {
        assertTrue(Field.BATCH in VisionReader.merge(phone, vision("ITP25007", 0.99), false).single().doubtful)
        assertTrue(Field.BATCH in VisionReader.merge(phone, vision("ITP25001", 0.5), false).single().doubtful)
        assertTrue("phone alone is not enough", Field.BATCH in VisionReader.merge(phone, emptyList(), false).single().doubtful)
    }

    @Test
    fun codeWinsOverBothReadings() {
        val merged = VisionReader.merge(phone, vision("ITP25OO1", 0.9), fromCode = true).single()
        assertEquals("ITP25001", merged.batch)
        assertFalse(Field.BATCH in merged.doubtful)
    }

    @Test
    fun billGivesSeveralItems() {
        val items = vision("ITP25001", 0.9, ",{\"brand\":\"Other\",\"batch\":\"ZZ-1\",\"confidence\":{\"batch\":0.9}},{}")
        val merged = VisionReader.merge(phone, items, false)
        assertEquals(listOf("ITP25001", "ZZ-1"), merged.map { it.batch })
        assertEquals("not in the phone's text", setOf(Field.BATCH, Field.BRAND), merged[1].doubtful)
    }

    @Test
    fun uselessReplies() {
        assertTrue(VisionReader.parse("I cannot read this").isEmpty())
        assertTrue(VisionReader.parse("{\"items\":\"none\"}").isEmpty())
        assertTrue(VisionReader.parse("{broken}").isEmpty())
    }

    @Test
    fun coverageShowsGaps() {
        val spans = Coverage.spansOf(listOf("2026-01", "2025-12", "2026-02", "2026-05"))
        assertEquals(2, spans.size)
        assertEquals("central laboratories Dec 2025 to Feb 2026, May 2026", Coverage(spans, emptyList(), 0).describe())
        assertEquals("Dec 2025 to Feb 2026, May 2026", Coverage(spans, spans, 0).describe())
    }

    @Test
    fun failureReasons() {
        assertEquals(listOf(FailureReason.DISSOLUTION), FailureReason.of("does not conform with respect to the test for Dissolution"))
        assertEquals(FailureReason.PURPORTED_SPURIOUS, FailureReason.of("The product is purported to be spurious").first())
        assertFalse(FailureReason.SPURIOUS in FailureReason.of("The product is purported to be spurious"))
        assertTrue(FailureReason.of("Xyz").isEmpty())
    }

    /** The wordings are from CDSCO's lists. */
    @Test
    fun slipsInTheListsDoNotHideTheReason() {
        assertEquals("does not conform to the I.P. 2022 with respect to the test for Dissolution.", spelled("does not confrom to the I.P. 2022 with repect to the test for Dissolutiom."))
        assertEquals("DISINTEGRATION, Sterility", spelled("DISINTERGRATION, Sterillity"))
        assertEquals("the name stays as it is printed", "Assay of Rabeprazoe Sodium", spelled("Assay of Rabeprazoe Sodium"))
        assertEquals("Dissolution", testNames("The sample received does not conform to the I.P. 2022 with respect to the test for Dissolutiom."))
        assertEquals(listOf(FailureReason.IMPURITIES), FailureReason.of("Related Susbtances"))
        for (text in listOf("Hence the sample is Spuriou", "Spourios")) assertEquals(text, FailureReason.SPURIOUS, FailureReason.of(text).first())
    }

    @Test
    fun otherWordsForTheSameTest() {
        for ((text, reason) in listOf(
            "BET" to FailureReason.ENDOTOXIN, "It fails the 'Descriptive part' for tablets as per IP" to FailureReason.APPEARANCE,
            "does not contain Amoxycillin ( NIL)" to FailureReason.IDENTIFICATION, "the Test of Total viable count" to FailureReason.MICROBIAL,
            "Mis-Branded" to FailureReason.MISLABELLED,
        )) assertEquals(text, listOf(reason), FailureReason.of(text))
        assertTrue("a food with too few live germs", FailureReason.of("Total viable count found Less than 2 billion spores/5ml").isEmpty())
    }

    @Test
    fun contentAloneMeansTheAmount() {
        for (text in listOf("Content", "Content (Nil)", "content - Methyl Salicylate", "Guaiphenesin Content", "Dissolution & Content", "with respect to the content Clindamycin in Clindamycin Phosphate")) {
            assertTrue(text, FailureReason.ASSAY in FailureReason.of(text))
        }
        for (text in listOf("Net content", "Alcohol Content and Propylene Glycol content", "Uniformity of content", "Test for Total Fatty Substance Content", "The contents had visible particles in 14 bottles")) {
            assertFalse(text, FailureReason.ASSAY in FailureReason.of(text))
        }
    }
}
