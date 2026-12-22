package com.stripcheck.app

import com.stripcheck.app.data.match.BatchCompare
import com.stripcheck.app.data.match.BatchPair
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatchCompareTest {
    private fun differing(yours: String, listed: String) = BatchCompare.align(yours, listed).filterNot { it.same }

    @Test
    fun aZeroForAnOIsTheOnlyDifference() {
        assertEquals(listOf(BatchPair('0', 'O')), differing("0T-252343", "OT-252343"))
        assertEquals(BatchPair('0', 'O'), BatchCompare.onlySwap("0T-252343", "OT-252343"))
    }

    @Test
    fun bothBatchesComeBackWhole() {
        for ((a, b) in listOf("0T-252343" to "OT-252343", "CT25663" to "CT/25/663", "AB12" to "AB1234", "" to "X1", "12345" to "12354")) {
            val pairs = BatchCompare.align(a, b)
            assertEquals(a, pairs.mapNotNull { it.yours }.joinToString(""))
            assertEquals(b, pairs.mapNotNull { it.listed }.joinToString(""))
        }
    }

    @Test
    fun capitalsDoNotMatter() = assertEquals(emptyList<BatchPair>(), differing("ot-252343", "OT-252343"))

    @Test
    fun aMissingDashIsNotTheQuestion() = assertEquals(BatchPair('0', 'O'), BatchCompare.onlySwap("0T252343", "OT-252343"))

    @Test
    fun missingOrSeveralCharactersAreNotOneSwap() {
        assertNull(BatchCompare.onlySwap("OT-25234", "OT-252343"))
        assertNull(BatchCompare.onlySwap("0T-2S2343", "OT-252343"))
        assertNull(BatchCompare.onlySwap("OT-252343", "OT-252343"))
        assertNull(BatchCompare.onlySwap("OT-252334", "OT-252343"))
    }
}
