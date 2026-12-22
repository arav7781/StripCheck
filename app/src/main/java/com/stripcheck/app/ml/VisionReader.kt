package com.stripcheck.app.ml

import com.stripcheck.app.data.groq.GroqClient
import com.stripcheck.app.data.groq.GroqModels
import com.stripcheck.app.data.groq.Prompts
import com.stripcheck.app.data.groq.asObject
import com.stripcheck.app.data.groq.text
import com.stripcheck.app.data.match.BatchNormalizer
import com.stripcheck.app.ml.StripFields.Field
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.util.Base64

data class VisionItem(val fields: StripFields, val batchConfidence: Double, val brandConfidence: Double)

/** Asks Groq's image model to read the photo, and combines its answer with what the phone read. */
class VisionReader(private val client: GroqClient) {
    suspend fun read(jpeg: ByteArray, ocr: String): List<VisionItem> {
        val image = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg)
        val body = buildJsonObject {
            put("model", GroqModels.VISION)
            put("temperature", 0.0)
            put("max_completion_tokens", 1500)
            put("reasoning_effort", "none")
            put("messages", buildJsonArray {
                add(buildJsonObject {
                    put("role", "user")
                    put("content", buildJsonArray {
                        add(buildJsonObject { put("type", "text"); put("text", Prompts.vision(ocr.take(4000))) })
                        add(buildJsonObject { put("type", "image_url"); put("image_url", buildJsonObject { put("url", image) }) })
                    })
                })
            })
        }
        return parse(client.complete(body, timeoutSeconds = 10))
    }

    companion object {
        private const val SURE = 0.8

        /** Takes the first { to the last } and ignores anything around it. */
        fun parse(reply: String): List<VisionItem> {
            val start = reply.indexOf('{')
            val end = reply.lastIndexOf('}')
            if (start < 0 || end <= start) return emptyList()
            val root = runCatching { Json.parseToJsonElement(reply.substring(start, end + 1)) }.getOrNull().asObject()
            return (root?.get("items") as? JsonArray).orEmpty().mapNotNull { element ->
                val item = element.asObject() ?: return@mapNotNull null
                fun value(name: String) = item.text(name)?.trim().orEmpty()
                fun sure(name: String) = item["confidence"].asObject()?.get(name)
                    ?.let { runCatching { it.jsonPrimitive.doubleOrNull }.getOrNull() } ?: 0.0
                val fields = StripFields(
                    brand = value("brand"), generic = value("generic"), strength = value("strength"), maker = value("maker"),
                    batch = value("batch"), mfg = StripDate.parse(value("mfg")).orEmpty(), exp = StripDate.parse(value("exp")).orEmpty(),
                )
                VisionItem(fields, sure("batch"), sure("brand")).takeUnless { fields.isEmpty }
            }
        }

        /** Fields where phone and model differ, or that the model is unsure of, are marked for the user to check. */
        fun merge(phone: StripFields, vision: List<VisionItem>, fromCode: Boolean): List<StripFields> {
            if (vision.isEmpty()) {
                val doubtful = phone.doubtful + if (fromCode || phone.batch.isBlank()) emptySet() else setOf(Field.BATCH)
                return listOf(phone.copy(doubtful = doubtful))
            }
            return vision.map { item ->
                val alone = vision.size == 1
                val seen = item.fields
                val phoneText = BatchNormalizer.norm(phone.raw)
                val agree = when {
                    seen.batch.isBlank() -> false
                    alone && phone.batch.isNotBlank() -> BatchNormalizer.norm(seen.batch) == BatchNormalizer.norm(phone.batch)
                    else -> BatchNormalizer.norm(seen.batch) in phoneText
                }
                // A QR code holds the batch exactly, so it wins over both readings.
                val batch = if (alone && fromCode && phone.batch.isNotBlank()) phone.batch else seen.batch.ifBlank { if (alone) phone.batch else "" }
                val sureOfBatch = (alone && fromCode && phone.batch.isNotBlank()) || (agree && item.batchConfidence >= SURE)
                val base = if (alone) seen.orElse(phone) else seen
                base.copy(
                    batch = batch,
                    doubtful = buildSet {
                        if (!sureOfBatch) add(Field.BATCH)
                        if (item.brandConfidence < SURE && base.brand.isNotBlank()) add(Field.BRAND)
                        if (alone && phone.exp.isNotBlank() && seen.exp.isNotBlank() && phone.exp != seen.exp) add(Field.EXP)
                    },
                    raw = phone.raw,
                )
            }
        }
    }
}
