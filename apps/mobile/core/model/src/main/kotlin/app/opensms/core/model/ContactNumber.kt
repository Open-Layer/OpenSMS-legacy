package app.opensms.core.model

/** A phone number of a contact. [toString] does not expose the name. */
data class ContactNumber(
    val name: String,
    val number: MessageAddress,
) {
    override fun toString(): String = "ContactNumber(number=$number)"
}
