package com.stripcheck.app.ml

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.net.URLDecoder

/** Reads whatever a strip's QR, Data Matrix or bar code holds: JSON, GS1 fields, a web link or labelled text. */
object CodeParser {
    private const val GROUP_SEPARATOR = '\u001d'
    private val BRACKETED = Regex("\\((\\d{2,4})\\)([^(]*)")
    private val DIGITAL_LINK = Regex("/(01|10|17|21)/([^/?#]+)")

    // Label spellings seen on Indian packs, in the order they are tried.
    private val BATCH = listOf("batch number", "batch no", "batch", "b.no", "bno", "bn", "lot", "10")
    private val BRAND = listOf("brand name", "brand", "trade name")
    private val GENERIC = listOf("proper and generic name of the drug", "generic name", "generic", "product name", "product", "name")
    private val MAKER = listOf("name and address of the manufacturer", "manufacturer name", "manufacturer", "manufactured by", "maker", "mfr")
    private val EXP = listOf("date of expiry", "expiry date", "exp date", "expiry", "exp", "17")
    private val MFG = listOf("date of manufacturing", "date of manufacture", "manufacturing date", "mfg date", "mfg", "mfd", "11")
    private val ALL = BATCH + BRAND + GENERIC + MAKER + EXP + MFG

    fun parse(raw: String): StripFields {
        val text = raw.trim()
        val values = json(text) ?: gs1(text) ?: link(text) ?: labelled(text)
        fun pick(keys: List<String>) = keys.firstNotNullOfOrNull { values[it]?.trim()?.takeIf(String::isNotEmpty) }.orEmpty()
        fun date(keys: List<String>) = pick(keys).let { StripDate.parse(it) ?: StripDate.parseGs1(it) }.orEmpty()
        return StripFields(
            brand = pick(BRAND), generic = pick(GENERIC), maker = pick(MAKER).substringBefore(','),
            batch = pick(BATCH), mfg = date(MFG), exp = date(EXP), raw = raw,
        )
    }

    private fun json(text: String): Map<String, String>? {
        if (!text.startsWith("{")) return null
        val parsed = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: return null
        return parsed.entries.mapNotNull { (key, value) ->
            runCatching { value.jsonPrimitive.contentOrNull }.getOrNull()?.let { key.lowercase().replace('_', ' ') to it }
        }.toMap()
    }

    private fun gs1(text: String): Map<String, String>? {
        if (text.startsWith("(")) {
            return BRACKETED.findAll(text).associate { it.groupValues[1] to it.groupValues[2].trim() }.ifEmpty { null }
        }
        // Raw element string: fixed-length fields run on, the batch ends at a group separator.
        var rest = text.removePrefix("]d2").removePrefix("]Q3").removePrefix("]C1").trimStart(GROUP_SEPARATOR)
        if (!Regex("01\\d{14}.+", RegexOption.DOT_MATCHES_ALL).matches(rest)) return null
        val found = mutableMapOf<String, String>()
        while (rest.length > 2) {
            val field = rest.take(2)
            val body = rest.drop(2)
            val value = when (field) {
                "01" -> body.take(14)
                "11", "13", "15", "17" -> body.take(6)
                "10", "21" -> body.substringBefore(GROUP_SEPARATOR).take(20)
                else -> return found.ifEmpty { null }
            }
            found[field] = value
            rest = body.drop(value.length).trimStart(GROUP_SEPARATOR)
        }
        return found
    }

    private fun link(text: String): Map<String, String>? {
        if (!text.startsWith("http", ignoreCase = true)) return null
        fun decode(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)
        val path = DIGITAL_LINK.findAll(text.substringBefore('?')).associate { it.groupValues[1] to decode(it.groupValues[2]) }
        val query = text.substringAfter('?', "").substringBefore('#').split('&').filter { '=' in it }
            .associate { decode(it.substringBefore('=')).lowercase() to decode(it.substringAfter('=')) }
        return path + query
    }

    private fun labelled(text: String): Map<String, String> {
        val label = ALL.filterNot { it.all(Char::isDigit) }.distinct().sortedByDescending { it.length }
            .joinToString("|") { Regex.escape(it) }
        val pair = Regex("(?<![a-z])($label)\\.?\\s*[:=\\-]\\s*(.*?)(?=\\s*(?:[,;|\\n]\\s*)?(?<![a-z])(?:$label)\\.?\\s*[:=\\-]|[\\n;|]|$)", RegexOption.IGNORE_CASE)
        val found = pair.findAll(text).associate { it.groupValues[1].lowercase() to it.groupValues[2].trim(' ', ',') }
        // A bar code that holds nothing but the batch.
        return found.ifEmpty { if (Regex("[A-Za-z0-9/\\-]{4,20}").matches(text) && text.any(Char::isLetter)) mapOf("batch" to text) else emptyMap() }
    }
}
