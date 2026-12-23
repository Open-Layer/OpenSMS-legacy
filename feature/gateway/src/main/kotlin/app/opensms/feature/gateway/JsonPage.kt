package app.opensms.feature.gateway

import app.opensms.core.data.Position
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/**
 * Writes one page of a list.
 *
 * @param found the elements of the page, and one more if there is another page.
 * @param total how many elements there are in all the pages.
 */
internal class JsonPage<T>(
    private val query: ApiQuery,
    private val found: List<T>,
    private val total: Int,
    private val position: (T) -> Position,
) {
    fun write(
        builder: JsonObjectBuilder,
        name: String,
        toJson: (T) -> JsonObject,
    ) {
        val page = found.take(query.limit)
        val next = page.lastOrNull()?.takeIf { found.size > page.size }?.let(position)
        builder.putJsonArray(name) { page.forEach { add(toJson(it)) } }
        builder.putJsonObject("pagination") {
            put("total", total)
            put("limit", query.limit)
            put("nextCursor", next?.let(ApiQuery::cursor))
        }
    }
}
