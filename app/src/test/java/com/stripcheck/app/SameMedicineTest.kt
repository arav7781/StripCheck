package com.stripcheck.app

import com.stripcheck.app.data.match.Expiry
import com.stripcheck.app.data.match.Repeat
import com.stripcheck.app.data.match.SameMedicine
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Test

class SameMedicineTest {
    @Test
    fun findsOneIngredientUnderTwoBrands() = assertEquals(
        listOf(Repeat("paracetamol", listOf("Brand A", "Brand B"))),
        SameMedicine.find(
            listOf(
                "Brand A" to "Paracetamol Tablets IP 650 mg", "Brand B" to "Aceclofenac & Paracetamol Tablets", "Brand C" to "Telmisartan Tablets IP 40 mg",
            ),
        ),
    )

    @Test
    fun namesTheWholePairOnce() = assertEquals(
        listOf(Repeat("domperidone + pantoprazole", listOf("Brand A", "Brand B"))),
        SameMedicine.find(listOf("Brand A" to "Pantoprazole and Domperidone Capsules", "Brand B" to "PANTOPRAZOLE GASTRO-RESISTANT & DOMPERIDONE PROLONGED-RELEASE CAPSULES IP")),
    )

    @Test
    fun aNewStripOfTheSameMedicineIsNotTwice() =
        assertEquals(emptyList<Repeat>(), SameMedicine.find(listOf("Brand A" to "Paracetamol Tablets IP", "brand-a" to "Paracetamol Tablets IP 650 mg")))

    @Test
    fun looksAlikeIsNotTheSame() = assertEquals(
        emptyList<Repeat>(),
        SameMedicine.find(
            listOf(
                "A" to "Prednisolone Tablets", "B" to "Methylprednisolone Tablets", "C" to "Cetirizine Tablets", "D" to "Levocetirizine Tablets",
                "E" to "Metformin Hydrochloride Tablets", "F" to "Ondansetron Hydrochloride Tablets", "G" to "Unknown Brand 500",
            ),
        ),
    )

    @Test
    fun knowsOtherSpellings() {
        assertEquals(setOf("amoxicillin", "clavulanic acid"), SameMedicine.ingredients("Amoxycillin and Potassium Clavulanate Tablets IP"))
        assertEquals(setOf("levothyroxine"), SameMedicine.ingredients("Thyroxine Sodium Tablets IP 50 mcg"))
    }

    @Test
    fun aMedicineLastsUntilTheEndOfItsMonth() {
        val now = YearMonth.of(2026, 12)
        assertEquals(Expiry.PASSED, Expiry.of(YearMonth.of(2026, 11), now))
        assertEquals(Expiry.THIS_MONTH, Expiry.of(now, now))
        assertEquals(Expiry.LATER, Expiry.of(YearMonth.of(2027, 1), now))
    }
}
