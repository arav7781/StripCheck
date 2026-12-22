package com.stripcheck.app

import com.stripcheck.app.ml.CodeParser
import com.stripcheck.app.ml.StripDate
import com.stripcheck.app.ml.StripParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Text as a phone camera returns it, with the usual line breaks and label styles. */
class StripParserTest {
    private fun check(text: String, batch: String, mfg: String = "", exp: String = "") {
        val read = StripParser.parse(text)
        assertEquals("batch in: $text", batch, read.batch)
        assertEquals("mfg in: $text", mfg, read.mfg)
        assertEquals("exp in: $text", exp, read.exp)
    }

    @Test fun s01_demoCard() = check("CarePanta D2\nPantoprazole and Domperidone Tablets\nB.No. ITP25001\nMFG 06/2025\nEXP 05/2028", "ITP25001", "2025-06", "2028-05")
    @Test fun s02_colons() = check("Batch No.: CT/25/663\nMfg. Date: NOV.2025\nExp. Date: APR.2027", "CT/25/663", "2025-11", "2027-04")
    @Test fun s03_oneLine() = check("B.No.:STS-190 Mfd.12/2025 Exp.11/2027 M.R.P.Rs.85.00", "STS-190", "2025-12", "2027-11")
    @Test fun s04_shortYears() = check("Batch No GT60004 MFG 04/26 EXP 03/28", "GT60004", "2026-04", "2028-03")
    @Test fun s05_labelsThenValues() = check("B.No.\nMFG.\nEXP.\nITTM5001\n06/2025\n05/2028", "ITTM5001", "2025-06", "2028-05")
    @Test fun s06_lot() = check("LOT NO: ZP26C031\nUSE BEFORE JUN 2028", "ZP26C031", exp = "2028-06")
    @Test fun s07_noSpace() = check("BATCH NO.GTH1128A MFD.MAR.2026 EXP.FEB.2029", "GTH1128A", "2026-03", "2029-02")
    @Test fun s08_digitsOnly() = check("B. No. 56002197\nMfg. 04/2026\nExp. 03/2028", "56002197", "2026-04", "2028-03")
    @Test fun s09_monthDash() = check("Batch: OT-252343 Mfg Date Mar-2026 Expiry Date Feb-2028", "OT-252343", "2026-03", "2028-02")
    @Test fun s10_priceAfterLabel() = check("B.No.\nRs. 112.50\nVHL2504012\nEXP 03/2027", "VHL2504012", exp = "2027-03")
    @Test fun s11_hindiLabel() = check("बैच नं. MKLD-25026\nEXP 09/2027", "MKLD-25026", exp = "2027-09")
    @Test fun s12_noBatch() = check("Paracetamol Tablets IP 500 mg\nStore in a cool dry place", "")
    @Test fun s13_dateIsNotABatch() = check("B.No. 06/2025\nEXP 05/2028", "", "2025-06", "2028-05")
    @Test fun s14_bestBefore() = check("Lot No GBL25085\nBest before 10/2027", "GBL25085", exp = "2027-10")
    @Test fun s15_dayMonthYear() = check("Batch No. 2508000965 Mfg. 15/07/2025 Exp. 14/06/2027", "2508000965", "2025-07", "2027-06")

    @Test
    fun namesAndMaker() {
        val read = StripParser.parse(
            "I-Sartan 40\nTelmisartan and Metoprolol Succinate Tablets IP 40 mg\nB.No. ITTM5001\nEXP 05/2028\n" +
                "Manufactured by: Inducare Pharmaceuticals, Jejuri, Pune",
        )
        assertEquals("I-Sartan 40", read.brand)
        assertTrue(read.generic.startsWith("Telmisartan"))
        assertEquals("40 mg", read.strength)
        assertEquals("Inducare Pharmaceuticals", read.maker)
    }

    @Test
    fun dates() {
        for (text in listOf("06/2025", "6/25", "JUN.2025", "Jun 25", "June-2025", "2025-06", "15.06.2025")) {
            assertEquals(text, "2025-06", StripDate.parse(text))
        }
        assertEquals(null, StripDate.parse("13/2025"))
        assertEquals(null, StripDate.parse(""))
    }

    @Test
    fun codes() {
        val card = CodeParser.parse("""{"brand":"CarePanta D2","batch":"ITP25001","maker":"Inducare","exp":"05/2028"}""")
        assertEquals(listOf("CarePanta D2", "ITP25001", "Inducare", "2028-05"), listOf(card.brand, card.batch, card.maker, card.exp))

        val bracketed = CodeParser.parse("(01)08901234567890(17)280531(10)CT/25/663")
        assertEquals("CT/25/663" to "2028-05", bracketed.batch to bracketed.exp)

        val raw = CodeParser.parse("010890123456789017280531" + "10ITP25001\u001d21SERIAL9")
        assertEquals("ITP25001" to "2028-05", raw.batch to raw.exp)

        val link = CodeParser.parse("https://example.org/01/08901234567890/10/AB%2F123?17=280531")
        assertEquals("AB/123" to "2028-05", link.batch to link.exp)
        assertEquals("AB12", CodeParser.parse("https://example.org/verify?batch=AB12&exp=05/2028").batch)
        assertEquals("", CodeParser.parse("https://example.org/about").batch)

        val text = CodeParser.parse(
            "Unique product identification code: 890123\nProper and generic name of the drug: Telmisartan Tablets IP\n" +
                "Brand name: Example 40\nName and address of the manufacturer: Example Ltd, Baddi\nBatch number: EX-1234\n" +
                "Date of manufacturing: 06/2025\nDate of expiry: 05/2028\nManufacturing licence number: MB/01/123",
        )
        assertEquals("Telmisartan Tablets IP", text.generic)
        assertEquals("Example 40", text.brand)
        assertEquals("Example Ltd", text.maker)
        assertEquals("EX-1234", text.batch)
        assertEquals("2025-06" to "2028-05", text.mfg to text.exp)

        assertEquals("ZP26C031", CodeParser.parse("ZP26C031").batch)
        assertEquals("a product number is not a batch", "", CodeParser.parse("8901234567890").batch)
    }
}
