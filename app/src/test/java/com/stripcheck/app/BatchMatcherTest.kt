package com.stripcheck.app

import com.stripcheck.app.data.match.BatchMatcher
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.MatchKind
import com.stripcheck.app.data.match.MatchRow
import com.stripcheck.app.data.match.NameSimilarity
import com.stripcheck.app.data.match.ResultState
import com.stripcheck.app.data.match.testNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** Rows are from CDSCO's October 2026 alerts. */
class BatchMatcherTest {
    private var nextId = 1L

    private fun row(batch: String, product: String, brand: String?, maker: String, spurious: Boolean = false) =
        MatchRow(nextId++, BatchNormalizer.norm(batch), BatchNormalizer.skeleton(batch), product, brand, maker, spurious)

    private val matcher = BatchMatcher(
        listOf(
            row("OT-252343", "Azithromycin& Lactic Acid BacillusTablets", null, "Orchid Bio-Tech Ltd"),
            row(
                "ITP25001", "Pantoprazole 20 mg Gastro-Resistant And Domperidone 10 mg Prolonged Release Tablets IP",
                "CarePanta D2 Tablets", "Inducare Pharmaceuticals And Research Foundation",
            ),
            row("CT/25/663", "Amoxycillin & Potassium Clavulanate Tablets IP", "POCLAV M X T", "Ciphem Pharma", spurious = true),
            row("25180633", "Cefriaxone Injection IP", null, "Alkem Health Science"),
            row("56002197", "ASPIRIN GASTRO-RESISTANT TABLETS IP 75 MG", null, "USV Pvt. Ltd"),
            row("STS-190", "Telmisartan Tablets IP 40mg", null, "Marc Lifesciences Sikkim"),
            row("GTF2281A", "Ursodeoxycholic Acid Tablets IP", null, "Under Investigation", spurious = true),
        ),
    )

    private fun search(batch: String, product: String = "", maker: String = "", brand: String = "") =
        matcher.search(BatchQuery(batch, product, brand, maker))

    @Test
    fun exactInAnyPrintedForm() {
        for (typed in listOf("OT-252343", "ot 252343", "OT/252343", " OT252343 ")) {
            val found = search(typed)
            assertEquals(typed, ResultState.FAILED, found.state)
            assertEquals(MatchKind.EXACT, found.matches.first().kind)
            assertEquals("Azithromycin& Lactic Acid BacillusTablets", found.matches.first().row.product)
        }
    }

    @Test
    fun zeroForLetterOIsLookAlike() {
        val found = search("0T-252343")
        assertEquals(ResultState.POSSIBLE, found.state)
        assertEquals(MatchKind.LOOK_ALIKE, found.matches.first().kind)
    }

    @Test
    fun lowerCaseLForOneIsLookAlike() {
        val found = search("ITP2500l")
        assertEquals(ResultState.POSSIBLE, found.state)
        assertEquals(MatchKind.LOOK_ALIKE, found.matches.first().kind)
        assertEquals("CarePanta D2 Tablets", found.matches.first().row.brand)
    }

    @Test
    fun exactBatchOfAnotherMedicineIsOnlyPossible() {
        assertEquals(ResultState.POSSIBLE, search("25180633", product = "Paracetamol").state)
        assertEquals(ResultState.FAILED, search("25180633", product = "Ceftriaxone Injection").state)
    }

    @Test
    fun exactBatchOfAnotherMakerIsOnlyPossible() {
        assertEquals(ResultState.POSSIBLE, search("STS-190", product = "Telmisartan 40", maker = "Glenmark Pharmaceuticals Ltd").state)
        assertEquals(ResultState.FAILED, search("STS-190", product = "Telmisartan 40", maker = "Marc Lifesciences").state)
    }

    /** The lists hold batch numbers like "35". Such a number alone does not say which medicine it is. */
    @Test
    fun shortNumberNeedsTheName() {
        val short = BatchMatcher(listOf(row("35", "Rolled Bandage", null, "Example Surgicals"), row("A-1980", "Heena Paste", null, "Example Herbal")))
        assertEquals(ResultState.POSSIBLE, short.search(BatchQuery("35")).state)
        assertEquals(ResultState.FAILED, short.search(BatchQuery("35", product = "Rolled Bandage")).state)
        assertEquals(ResultState.POSSIBLE, short.search(BatchQuery("35", product = "Azithromycin")).state)
        assertEquals(ResultState.FAILED, short.search(BatchQuery("A1980")).state)
    }

    @Test
    fun unknownBatchIsNotListed() {
        val found = search("XYZ12345")
        assertEquals(ResultState.NOT_LISTED, found.state)
        assertTrue(found.matches.isEmpty())
        assertEquals(ResultState.NOT_LISTED, search(" - ").state)
    }

    @Test
    fun spuriousBatch() {
        assertEquals(ResultState.SPURIOUS, search("ct/25/663").state)
        assertEquals(ResultState.SPURIOUS, search("CT25663", brand = "Poclav MXT").state)
    }

    @Test
    fun makerUnderInvestigationDoesNotCountAsDifferent() {
        assertEquals(ResultState.SPURIOUS, search("GTF2281A", "Ursodeoxycholic Acid Tablets", "Sun Pharma Laboratories").state)
    }

    @Test
    fun oneSlipAndCutOff() {
        assertEquals(MatchKind.ONE_SLIP, search("ITP25007").matches.first().kind)
        assertEquals(MatchKind.CUT_OFF, search("25001").matches.first().kind)
        assertEquals(ResultState.NOT_LISTED, search("5001").state)
    }

    @Test
    fun nearMatchOfAnotherMedicineIsDropped() {
        assertEquals(ResultState.NOT_LISTED, search("ITP25007", product = "Paracetamol").state)
    }

    @Test
    fun oneSlipRule() {
        assertTrue(BatchMatcher.isOneSlip("ABC123", "ABC124"))
        assertTrue(BatchMatcher.isOneSlip("ABC123", "ABC1234"))
        assertTrue(BatchMatcher.isOneSlip("ABC123", "ABC23"))
        assertTrue(BatchMatcher.isOneSlip("ABC123", "ACB123"))
        assertFalse(BatchMatcher.isOneSlip("ABC123", "ABC123"))
        assertFalse(BatchMatcher.isOneSlip("ABC123", "ABD124"))
        assertFalse(BatchMatcher.isOneSlip("ABC123", "A2C1B3"))
    }

    @Test
    fun names() {
        assertEquals(100, NameSimilarity.score("Pantoprazole", "Pantoprazole 20 mg and Domperidone 10 mg Tablets"))
        assertTrue(NameSimilarity.score("Care Panta D2", "CarePanta D2 Tablets") >= 80)
        assertTrue(NameSimilarity.score("Azithromicin 500", "Azithromycin Tablets IP 500 mg") >= 80)
        assertTrue("a shared strength is not a shared medicine", NameSimilarity.score("Paracetamol 500 mg", "Azithromycin 500 mg") < 40)
        assertTrue("generic company words do not match", NameSimilarity.score("Omega Pharma Pvt Ltd", "Ciphem Pharma Pvt Ltd") < 40)
    }

    @Test
    fun searchIsFastOnTwoYearsOfAlerts() {
        val random = Random(7)
        fun batch() = buildString { repeat(random.nextInt(5, 11)) { append("ABCDEFGHIKLMNPRSTVXZ0123456789".random(random)) } }
        val big = BatchMatcher(List(6000) { row(batch(), "Paracetamol Tablets IP 500 mg", null, "Example Ltd") })
        val slowest = List(2000) { batch() }.maxOf { typed ->
            val start = System.nanoTime()
            big.search(BatchQuery(typed, "Paracetamol"))
            System.nanoTime() - start
        }
        assertTrue("slowest search took ${slowest / 1_000_000} ms", slowest < 50_000_000)
    }

    @Test
    fun labWordingIsShortenedToTheTests() {
        assertEquals("Dissolution", testNames("The sample does not conform to I.P. with respect to the test for Dissolution."))
        assertEquals("Assay of Rabeprazole Sodium", testNames("Sample does not conform to claim w.r.t the Assay of Rabeprazole Sodium"))
        assertEquals("Sterility", testNames("Test for Sterility"))
        assertEquals("pH, Sterility and Assay", testNames("pH, Sterility and Assay"))
        assertEquals("Misbranded", testNames("Misbranded"))
    }
}
