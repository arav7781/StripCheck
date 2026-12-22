package com.stripcheck.app.data.groq

import com.stripcheck.app.data.alerts.CheckResult
import com.stripcheck.app.data.alerts.NameSearch
import com.stripcheck.app.data.db.AlertHit
import com.stripcheck.app.data.match.BatchQuery
import com.stripcheck.app.data.match.MatchKind
import com.stripcheck.app.data.match.ResultState
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.put

/** The alert look-ups the assistant may ask for. AlertRepository provides them. */
interface AlertLookup {
    suspend fun batch(query: BatchQuery): CheckResult
    suspend fun names(text: String, from: String?, to: String?): NameSearch
}

/** [check] is set for batch look-ups, so the chat can show the app's own result card. */
data class ToolOutput(val json: String, val check: CheckResult? = null)

/** Runs the assistant's tools on the phone, against the alert table. */
class ToolRunner(private val alerts: AlertLookup) {
    suspend fun run(call: ToolCall): ToolOutput {
        val args = runCatching { Json.parseToJsonElement(call.arguments.ifBlank { "{}" }) }.getOrNull().asObject()
            ?: return problem("The arguments were not valid JSON.")
        fun arg(name: String) = args.text(name)?.trim().orEmpty()
        return when (call.name) {
            SEARCH_BATCH -> {
                if (arg("batch").isEmpty()) return problem("batch is required")
                val result = alerts.batch(BatchQuery(arg("batch"), product = arg("product"), maker = arg("maker")))
                ToolOutput(describe(result).toString(), result)
            }
            SEARCH_ALERTS -> {
                val text = "${arg("product")} ${arg("maker")}".trim()
                if (text.isEmpty()) return problem("Give a product or a maker.")
                val month = Regex("\\d{4}-\\d{2}")
                val found = alerts.names(text, arg("from_month").takeIf(month::matches), arg("to_month").takeIf(month::matches))
                ToolOutput(describe(found).toString())
            }
            else -> problem("Unknown tool ${call.name}")
        }
    }

    private fun problem(text: String) = ToolOutput(buildJsonObject { put("error", text) }.toString())

    companion object {
        const val SEARCH_BATCH = "search_batch"
        const val SEARCH_ALERTS = "search_alerts"

        fun describe(result: CheckResult): JsonObject = buildJsonObject {
            put("batch_searched", result.query.batch)
            put(
                "outcome",
                when (result.state) {
                    ResultState.FAILED -> "failed quality test (NSQ)"
                    ResultState.SPURIOUS -> "listed as spurious"
                    ResultState.POSSIBLE -> "possible match only, ask the user to compare with the strip"
                    ResultState.NOT_LISTED -> "not on any list held"
                },
            )
            put("rows", buildJsonArray {
                for (checked in result.hits) add(row(checked.hit) {
                    put("match_type", if (checked.confirmed || checked.kind == MatchKind.EXACT) "exact" else "near")
                    put("name_agrees", checked.confirmed)
                    put("score", checked.score)
                })
            })
            put("rows_searched", result.coverage.rows)
            put("months_covered", result.coverage.describe())
        }

        fun describe(found: NameSearch): JsonObject = buildJsonObject {
            put("total_found", found.total)
            put("rows", buildJsonArray { found.hits.forEach { add(row(it) {}) } })
            put("rows_searched", found.coverage.rows)
            put("months_covered", found.coverage.describe())
        }

        private fun row(hit: AlertHit, extra: JsonObjectBuilder.() -> Unit) = buildJsonObject {
            extra()
            put("product", hit.row.product)
            put("brand", hit.row.brand)
            put("batch", hit.row.batchRaw)
            put("maker", hit.row.maker)
            put("mfg_date", hit.row.mfg)
            put("exp_date", hit.row.exp)
            put("result", (if (hit.row.isSpurious) "SPURIOUS. " else "") + hit.row.result.take(400))
            put("lab", hit.row.lab)
            put("alert_title", hit.title)
            put("alert_month", hit.month)
            put("source_url", hit.sourceUrl)
        }

        val DEFINITIONS: JsonArray = Json.parseToJsonElement(
            """
            [
              {"type": "function", "function": {
                "name": "search_batch",
                "description": "Look up a batch number in CDSCO NSQ and spurious drug alerts. Returns exact and near matches.",
                "parameters": {"type": "object", "properties": {
                  "batch": {"type": "string"},
                  "product": {"type": "string", "description": "Brand or generic name if known"},
                  "maker": {"type": "string"}
                }, "required": ["batch"]}}},
              {"type": "function", "function": {
                "name": "search_alerts",
                "description": "List alert rows by medicine or maker, optionally within a month range.",
                "parameters": {"type": "object", "properties": {
                  "product": {"type": "string"},
                  "maker": {"type": "string"},
                  "from_month": {"type": "string", "description": "YYYY-MM"},
                  "to_month": {"type": "string", "description": "YYYY-MM"}
                }}}}
            ]
            """,
        ).jsonArray
    }
}
