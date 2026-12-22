package app.opensms.feature.gateway

import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

val LOCALHOST: InetAddress = InetAddress.getByName("127.0.0.1")

/** @return a port that nobody uses. */
fun freePort(): Int = ServerSocket(0, 1, LOCALHOST).use { it.localPort }

class Answer(
    val status: Int,
    val headers: Map<String, String>,
    val body: String,
)

/** It writes the requests by hand, because the clients of Java do not allow to change some headers. */
class TestClient(
    private val port: Int,
) {
    /** @param headers with `null`, the header is not sent. */
    fun send(
        method: String,
        path: String,
        headers: Map<String, String?> = emptyMap(),
        body: String? = null,
    ): Answer =
        Socket(LOCALHOST, port).use { socket ->
            val bytes = body.orEmpty().toByteArray()
            val all =
                mapOf("Host" to "127.0.0.1:$port", "Connection" to "close") +
                    (if (method == "GET") emptyMap() else mapOf("Content-Length" to bytes.size.toString())) + headers
            val head =
                "$method $path HTTP/1.1\r\n" +
                    all.filterValues { it != null }.map { (name, value) -> "$name: $value\r\n" }.joinToString("")
            socket.soTimeout = TIMEOUT
            socket.getOutputStream().run {
                write("$head\r\n".toByteArray())
                write(bytes)
                flush()
            }
            parse(socket.getInputStream().readBytes().decodeToString())
        }

    private fun parse(answer: String): Answer {
        val lines = answer.substringBefore("\r\n\r\n").split("\r\n")
        return Answer(
            status = lines.first().split(" ")[1].toInt(),
            headers = lines.drop(1).associate { it.substringBefore(": ").lowercase() to it.substringAfter(": ") },
            body = answer.substringAfter("\r\n\r\n"),
        )
    }

    private companion object {
        const val TIMEOUT = 10_000
    }
}
