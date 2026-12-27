package id.shinlaunch.tools

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

private val prettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

/** Formats any valid JSON value, including object, array, string, number, boolean, and null roots. */
internal fun formatJsonDocument(source: String): String {
    val parsed: JsonElement = Json.parseToJsonElement(source)
    return prettyJson.encodeToString(JsonElement.serializer(), parsed)
}
