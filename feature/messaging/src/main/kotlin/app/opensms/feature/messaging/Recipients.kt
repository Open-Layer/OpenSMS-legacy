package app.opensms.feature.messaging

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import app.opensms.core.data.isSameNumber
import app.opensms.core.model.ContactNumber
import app.opensms.core.model.MessageAddress

/** The people that a new message is for. See docs/adr/0016-sms-to-several-people.md. */
internal class Recipients(
    initial: List<ContactNumber> = emptyList(),
) {
    var all: List<ContactNumber> by mutableStateOf(emptyList())
        private set

    val full: Boolean get() = all.size >= MAX

    init {
        initial.forEach(::add)
    }

    /** The same person never receives the message twice. */
    fun add(recipient: ContactNumber) {
        if (!full && all.none { it.number.isSameNumber(recipient.number) }) all = all + recipient
    }

    /** The name of a number that the user wrote is known a moment later. */
    fun rename(
        number: MessageAddress,
        name: String,
    ) {
        all = all.map { if (it.number == number) it.copy(name = name) else it }
    }

    fun remove(recipient: ContactNumber) {
        all = all - recipient
    }

    /** Leaves only those that did not get the message. */
    fun keep(numbers: List<MessageAddress>) {
        all = all.filter { it.number in numbers }
    }

    companion object {
        /** It is for writing to some people, not for sending in bulk. */
        const val MAX = 10

        val Saver: Saver<Recipients, Any> =
            listSaver(
                save = { recipients -> recipients.all.flatMap { listOf(it.name, it.number.value) } },
                restore = { saved ->
                    Recipients(saved.chunked(2).map { (name, number) -> ContactNumber(name, MessageAddress(number)) })
                },
            )
    }
}

/** @return the number that the user wrote, if it is one. Until its name is known, it is the number itself. */
internal fun String.toRecipient(): ContactNumber? =
    trim()
        .takeIf { it.isNotEmpty() }
        ?.let { ContactNumber(it, MessageAddress(it)) }
        ?.takeIf { it.number.isNumber }
