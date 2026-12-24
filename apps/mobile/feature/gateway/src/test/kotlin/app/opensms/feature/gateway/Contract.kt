package app.opensms.feature.gateway

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.yaml.snakeyaml.Yaml
import java.io.File

/** The document of the API. It supports only the part of OpenAPI that the document uses. */
class Contract {
    private val document = Yaml().load<Map<String, Any?>>(File("../../../../docs/openapi.yaml").readText())

    /** Each operation with each one of its answers. For example, "GET /v1/sims 200". */
    val answers: Set<String> =
        document
            .map("paths")
            .flatMap { (path, operations) ->
                operations.asMap().flatMap { (method, operation) ->
                    operation
                        .asMap()
                        .map("responses")
                        .keys
                        .map { "${method.uppercase()} $path $it" }
                }
            }.toSet()

    /** For example, "GET /v1/sims". */
    val operations: Set<String> = answers.map { it.substringBeforeLast(" ") }.toSet()

    val problemCodes: Set<Any?> =
        document
            .map("components")
            .map("schemas")
            .map("Problem")
            .map("properties")
            .map("code")
            .list("enum")
            .toSet()

    fun fieldsOf(schema: String): Set<String> =
        document
            .map("components")
            .map("schemas")
            .map(schema)
            .map("properties")
            .keys

    /** The parameters of the address, with their examples. */
    fun queryOf(operation: String): Map<String, String> {
        val (method, path) = operation.split(" ")
        return document
            .map("paths")
            .map(path)
            .map(method.lowercase())
            .list("parameters")
            .map { resolve(it.asMap()) }
            .filter { it["in"] == "query" }
            .associate { it.getValue("name") as String to it.getValue("example").toString() }
    }

    /** Fails if the answer is not as the document says. */
    fun check(
        operation: String,
        answer: Answer,
    ) {
        val (method, path) = operation.split(" ")
        val responses =
            document
                .map("paths")
                .map(path)
                .map(method.lowercase())
                .map("responses")
        val name = "$operation ${answer.status}"
        assertTrue("$name is not in the document", answer.status.toString() in responses)
        val response = resolve(responses.map(answer.status.toString()))
        val (type, content) = response.map("content").entries.single()
        assertEquals(name, type, answer.headers["content-type"]?.substringBefore(";"))
        (response["headers"]?.asMap().orEmpty()).keys.forEach {
            assertTrue(
                "$name $it",
                it.lowercase() in answer.headers,
            )
        }
        checkValue(name, content.asMap().map("schema"), Yaml().load(answer.body))
    }

    /** Fails if the body of a webhook is not as the document says. */
    fun checkEvent(
        name: String,
        body: String,
    ) {
        val content =
            document
                .map("webhooks")
                .map(name)
                .map("post")
                .map("requestBody")
                .map("content")
        checkValue(name, content.map("application/json").map("schema"), Yaml().load(body))
    }

    val webhooks: Set<String> = document.map("webhooks").keys

    private fun checkValue(
        name: String,
        reference: Map<String, Any?>,
        value: Any?,
    ) {
        val schema = resolve(reference)
        val types = (schema["type"] as? List<*>) ?: listOf(schema["type"])
        assertTrue("$name is $value instead of $types", value.type() in types)
        schema["enum"]?.let { assertTrue("$name is $value", value in it as List<*>) }
        schema["pattern"]?.let {
            assertTrue(
                "$name is $value",
                value == null || Regex(it as String) in value as String,
            )
        }
        (schema["minimum"] as Int?)?.let { assertTrue("$name is $value", value == null || value as Int >= it) }
        if (value is List<*>) value.forEach { checkValue("$name[]", schema.map("items"), it) }
        if (value is Map<*, *>) {
            // The document lists every field, so the answers have no others.
            assertEquals(name, false, schema["additionalProperties"])
            assertEquals(name, schema.map("properties").keys, value.keys)
            assertEquals(name, schema.map("properties").keys, schema.list("required").toSet())
            value.forEach { (key, item) -> checkValue("$name $key", schema.map("properties").map(key as String), item) }
        }
    }

    private fun Any?.type() =
        when (this) {
            null -> "null"
            is String -> "string"
            is Boolean -> "boolean"
            is Int -> "integer"
            is List<*> -> "array"
            else -> "object"
        }

    private fun resolve(value: Map<String, Any?>): Map<String, Any?> {
        val reference = value["\$ref"] as String? ?: return value
        return reference.removePrefix("#/").split("/").fold(document) { parent, key -> parent.map(key) }
    }
}

@Suppress("UNCHECKED_CAST")
private fun Any?.asMap() = this as Map<String, Any?>

private fun Map<String, Any?>.map(key: String) = getValue(key).asMap()

private fun Map<String, Any?>.list(key: String) = getValue(key) as List<*>
