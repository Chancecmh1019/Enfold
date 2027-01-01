package com.enfold.studio

import java.io.File
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Measure preprocessing separately from the model on the same synthetic fixtures. */
fun main(args: Array<String>) {
    require(args.size == 1)
    val cases = JSONObject(File(args.single()).readText()).getJSONArray("cases")
    for (i in 0 until cases.length()) {
        val case = cases.getJSONObject(i)
        val kind = case.getString("inputKind")
        val input = case.getJSONArray("lines").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
        val source = input.joinToString("\n") { it.getString("text") }
        val geometry = if (kind == "note") null else input.map { line ->
            val box = line.optJSONArray("bbox")
            OrganizerOcrLine(line.getString("text"), line.getInt("block"), line.getInt("id") - 1,
                box?.getInt(0), box?.getInt(1), box?.getInt(2), box?.getInt(3))
        }
        val prepared = OrganizerSignals.prepare(source, if (kind == "screenshot") "screenshot.png" else null,
            kind != "note", geometry, LocalDate.of(2027, 1, 1))
        val gold = case.getJSONObject("gold")
        println(JSONObject()
            .put("id", case.getString("id")).put("kind", kind)
            .put("gated", prepared.abstain).put("gold_abstain", gold.getBoolean("abstain"))
            .put("gold_important_ids", gold.getJSONArray("importantLineIds"))
            .put("available_source_ids", JSONArray(prepared.lines.flatMap { it.sourceIds }.distinct()))
            .put("facts", JSONArray(prepared.lines.flatMap { it.facts }.map {
                JSONObject().put("kind", it.kind.name).put("text", it.text)
            })).toString())
    }
}
