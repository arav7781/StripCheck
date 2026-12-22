package com.stripcheck.app

import com.stripcheck.app.data.match.BatchNormalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** Runs the same cases as tools/alert_pipeline/tests, so the two normalizers cannot drift apart. */
class BatchNormalizerTest {
    @Test
    fun sharedCases() {
        val cases = Json.parseToJsonElement(File("../shared/normalizer_cases.json").readText()).jsonArray
        assertEquals(50, cases.size)
        for (case in cases) {
            fun value(name: String) = case.jsonObject.getValue(name).jsonPrimitive.content
            assertEquals(value("norm"), BatchNormalizer.norm(value("input")))
            assertEquals(value("skeleton"), BatchNormalizer.skeleton(value("input")))
        }
    }
}
