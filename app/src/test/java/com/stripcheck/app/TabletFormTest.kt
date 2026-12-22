package com.stripcheck.app

import com.stripcheck.app.data.groq.SafetyGuard
import com.stripcheck.app.data.groq.ToolRunner
import com.stripcheck.app.data.match.TabletForm
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The names are copied from CDSCO's lists, with their typing errors. */
class TabletFormTest {
    private fun check(expected: TabletForm?, vararg names: String) = names.forEach { assertEquals(it, expected, TabletForm.of(it)) }

    @Test
    fun slowRelease() = check(
        TabletForm.SLOW,
        "Glitel M2 (Glimepride & Metformin Hydrochloride Prolonged Releasre Tablets IP)",
        "Ramipril & Metoprolol Succinate Sustain Release Tablets Ramril-M 2.5/25",
        "Telapp MT 25 (Telmisartan & Metoprolol Succinate (ER) Tablets)",
        "Clonazepam and Paroxetine Hydrochloride CR Tablets Exotine CR",
        "Zeora DSR Rabeprazole and Domperidone Capsule",
        "Pantoprazole Gastro ? Resistant & Domperidone Prolonged ? Release Capsules IP Pentokwid ? DSR",
        "Gliclazide MR Tablets",
    )

    @Test
    fun coated() = check(
        TabletForm.COATED,
        "ASPIRIN GASTRO-RESISTANT TABLETS IP 75 MG", "Pantoprazole Sodium GR Tablets IP 40 MG",
        "Aspirin Gastro-Resistance and Atorvastatin Capsules IP (75mg+10mg)", "Arthopan EC - 500 Tablets, Naproxen Tablets IP,",
    )

    @Test
    fun lettersThatMeanSomethingElse() = check(
        TabletForm.ASK,
        "Aceclofenac, Paracetamol & Chlorzoxazone Tablets We5-MR Tablets", // muscle relaxant
        "Amoxycillin & Potassium Clavulanate Tablets IP (500mg+125mg), Symbiotik XL-625", // brand name
        "Emiral OD Tablets, Ondansetron orally disintegrating Tablets IP",
        "Paracetamol Tablets IP 500 mg",
    )

    @Test
    fun notATablet() {
        check(null, "Azithromycin Oral Suspension IP Azicob XL 200 Suspension", "Oxytetracycline Dihydrate Inj. I.P. OXY-LA Injection Vet.", "Azithral 500", "")
        check(TabletForm.CAPSULE, "Pregabalin Capsules IP 300 mg")
    }

    @Test
    fun whatTheAssistantIsTold() {
        val told = { name: String -> ToolRunner.describeForm(name).getValue("advice").jsonPrimitive.content }
        assertTrue(told("ASPIRIN GASTRO-RESISTANT TABLETS IP 75 MG").startsWith("Do not break"))
        assertTrue("Ask" in told("Paracetamol Tablets IP 500 mg"))
        for (name in listOf("Gliclazide MR Tablets", "ASPIRIN GASTRO-RESISTANT TABLETS IP 75 MG", "Pregabalin Capsules", "Paracetamol Tablets", "Azithral 500"))
            assertFalse(name, SafetyGuard.isUnsafe(told(name)))
    }

    @Test
    fun strength() {
        assertEquals("75 mg", TabletForm.strength("ASPIRIN GASTRO-RESISTANT TABLETS IP 75 MG"))
        assertEquals("75 mg + 10 mg", TabletForm.strength("Aspirin Gastro-Resistance and Atorvastatin Capsules IP (75mg+10mg)"))
        assertEquals("2.5 mg", TabletForm.strength("Letrozole Tablets IP 2.5mg"))
        assertNull(TabletForm.strength("Azithromycin Oral Suspension IP 100 mg/5ml"))
        assertNull(TabletForm.strength("CarePanta D2 Tablets"))
    }
}
