package dev.droidtop.plugins.conformance

import dev.droidtop.lib.plugins.ui.LoginFacetParse
import dev.droidtop.lib.plugins.ui.LoginFacetV1
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Test-only fixture (not a Gradle test, no production parser). Reads schemas/login-facet-v1.vectors.json from stdin and
// runs every facet through the exact LoginFacetV1.parse. Common Kotlin: compiles for JVM and Kotlin/Native with
// kotlinx-serialization-json and LoginFacet.kt on the compile classpath. Exits non-zero on any mismatch.

/** A JSON number kept as its lexical text, so `isOne` sees exactly what the document said (no Double conversion). */
private class LexicalNumber(private val text: String) : Number() {
    override fun toString(): String = text
    override fun toDouble(): Double = text.toDouble()
    override fun toFloat(): Float = text.toFloat()
    override fun toLong(): Long = text.toDouble().toLong()
    override fun toInt(): Int = text.toDouble().toInt()
    override fun toShort(): Short = text.toDouble().toInt().toShort()
    override fun toByte(): Byte = text.toDouble().toInt().toByte()
}

private fun convert(e: JsonElement): Any? = when (e) {
    is JsonNull -> null
    is JsonObject -> e.entries.associate { (k, v) -> k to convert(v) }
    is JsonArray -> e.map { convert(it) }
    is JsonPrimitive -> when {
        e.isString -> e.content
        e.content == "true" -> true
        e.content == "false" -> false
        else -> LexicalNumber(e.content)
    }
}

fun main() {
    val input = generateSequence { readlnOrNull() }.joinToString("\n")
    val vectors = Json.parseToJsonElement(input) as JsonArray
    var failed = 0
    for (item in vectors) {
        val record = item as JsonObject
        val name = (record.getValue("name") as JsonPrimitive).content
        val valid = (record.getValue("valid") as JsonPrimitive).content == "true"
        val facet = convert(record.getValue("facet")) as? Map<*, *>
        val accepted = facet != null && LoginFacetV1.parse(facet) is LoginFacetParse.Accepted
        if (accepted != valid) {
            println("FAILED: $name (expected valid=$valid)")
            failed++
        }
    }
    if (failed > 0) throw IllegalStateException("$failed of ${vectors.size} vectors failed")
    println("LoginFacet vectors: ${vectors.size} OK")
}
