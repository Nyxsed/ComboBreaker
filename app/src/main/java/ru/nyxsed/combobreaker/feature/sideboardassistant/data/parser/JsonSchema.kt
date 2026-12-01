package ru.nyxsed.combobreaker.feature.sideboardassistant.data.parser

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** One broken rule of a schema, with the path of the value, e.g. `$.in[0].quantity`. */
data class SchemaViolation(val path: String, val problem: Problem, val detail: String = "") {
    enum class Problem { MISSING, WRONG_TYPE, NOT_ALLOWED_VALUE, TOO_SMALL, TOO_SHORT, UNEXPECTED_PROPERTY }
}

/**
 * Checks a value against the part of JSON Schema that the contracts use: `type` (also a list of
 * types), `properties`, `required`, `items`, `enum`, `minimum`, `minLength` and
 * `additionalProperties: false`. A schema using anything else is a programming error that the
 * tests of the contracts catch.
 */
object JsonSchema {

    val SUPPORTED_KEYWORDS = setOf(
        "\$schema", "title", "description", "type", "properties", "required", "items", "enum",
        "minimum", "minLength", "additionalProperties",
    )

    fun validate(value: JsonElement, schema: JsonObject, path: String = "$"): List<SchemaViolation> {
        val types = when (val type = schema["type"]) {
            is JsonArray -> type.map { it.jsonPrimitive.content }
            is JsonPrimitive -> listOf(type.content)
            else -> emptyList()
        }
        if (types.isNotEmpty() && types.none { value.isOfType(it) }) {
            return listOf(SchemaViolation(path, SchemaViolation.Problem.WRONG_TYPE, types.joinToString("|")))
        }
        val violations = mutableListOf<SchemaViolation>()
        (schema["enum"] as? JsonArray)?.let { allowed ->
            if (value !in allowed) {
                violations += SchemaViolation(path, SchemaViolation.Problem.NOT_ALLOWED_VALUE, allowed.joinToString())
            }
        }
        val primitive = value as? JsonPrimitive
        schema["minimum"]?.let { minimum ->
            val number = primitive?.takeUnless { it.isString }?.doubleOrNull
            if (number != null && number < minimum.jsonPrimitive.content.toDouble()) {
                violations += SchemaViolation(path, SchemaViolation.Problem.TOO_SMALL, minimum.toString())
            }
        }
        schema["minLength"]?.let { minimum ->
            if (primitive?.isString == true && primitive.content.trim().length < minimum.jsonPrimitive.int) {
                violations += SchemaViolation(path, SchemaViolation.Problem.TOO_SHORT)
            }
        }
        if (value is JsonObject) violations += validateObject(value, schema, path)
        if (value is JsonArray) {
            (schema["items"] as? JsonObject)?.let { items ->
                value.forEachIndexed { index, item -> violations += validate(item, items, "$path[$index]") }
            }
        }
        return violations
    }

    /**
     * [value] without the `null`s of properties that are not required and whose type does not
     * allow `null`: they mean the property is left out. A strict schema mode makes a model write
     * every property, with `null` for such a one.
     */
    fun withoutOptionalNulls(value: JsonElement, schema: JsonObject): JsonElement = when (value) {
        is JsonObject -> {
            val properties = schema["properties"] as? JsonObject
            val required = (schema["required"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
            JsonObject(
                buildMap {
                    value.forEach { (name, item) ->
                        val property = properties?.get(name) as? JsonObject
                        val isLeftOut = item is JsonNull && property != null && name !in required &&
                            validate(item, property).isNotEmpty()
                        if (!isLeftOut) put(name, property?.let { withoutOptionalNulls(item, it) } ?: item)
                    }
                },
            )
        }
        is JsonArray -> (schema["items"] as? JsonObject)
            ?.let { items -> JsonArray(value.map { withoutOptionalNulls(it, items) }) }
            ?: value
        else -> value
    }

    private fun validateObject(value: JsonObject, schema: JsonObject, path: String): List<SchemaViolation> {
        val properties = schema["properties"] as? JsonObject ?: JsonObject(emptyMap())
        val required = (schema["required"] as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
        val missing = required.filter { it !in value }
            .map { SchemaViolation("$path.$it", SchemaViolation.Problem.MISSING) }
        val nested = value.flatMap { (name, item) ->
            val property = properties[name] as? JsonObject
            when {
                property != null -> validate(item, property, "$path.$name")
                (schema["additionalProperties"] as? JsonPrimitive)?.booleanOrNull == false ->
                    listOf(SchemaViolation("$path.$name", SchemaViolation.Problem.UNEXPECTED_PROPERTY))
                else -> emptyList()
            }
        }
        return missing + nested
    }

    private fun JsonElement.isOfType(type: String): Boolean = when (type) {
        "object" -> this is JsonObject
        "array" -> this is JsonArray
        "null" -> this is JsonNull
        "string" -> this is JsonPrimitive && isString
        "boolean" -> this is JsonPrimitive && !isString && booleanOrNull != null
        "number" -> this is JsonPrimitive && this !is JsonNull && !isString && doubleOrNull != null
        // 2 is an integer; 2.5, "2" and true are not.
        "integer" -> this is JsonPrimitive && this !is JsonNull && !isString && longOrNull != null
        else -> false
    }
}
