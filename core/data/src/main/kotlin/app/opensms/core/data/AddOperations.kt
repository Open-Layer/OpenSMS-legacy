package app.opensms.core.data

import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

/**
 * Turns each message that the API accepted into an operation with one message.
 *
 * The first versions only had the number and the text in the message store, so [OutgoingRepository.completeOld] reads
 * them later. The messages keep their identifiers, because Android can still send reports with them.
 */
@Suppress("MagicNumber") // The versions of the database.
internal object AddOperations : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        (NEW_TABLES + COPIES + OLD_TABLES).forEach { connection.execSQL(it) }
    }
}

/** As Room creates them. */
private val NEW_TABLES =
    listOf(
        "CREATE TABLE operations (id TEXT NOT NULL, text TEXT, reference TEXT, simSlot INTEGER, " +
            "client TEXT NOT NULL, keyHash TEXT, contentHash TEXT, createdAt INTEGER NOT NULL, PRIMARY " +
            "KEY(id))",
        "CREATE UNIQUE INDEX index_operations_keyHash ON operations (keyHash)",
        "CREATE INDEX index_operations_createdAt_id ON operations (createdAt, id)",
        "CREATE TABLE messages (id TEXT NOT NULL, operationId TEXT, number TEXT, smsId INTEGER, " +
            "requestedSlot INTEGER, simSlot INTEGER, status TEXT NOT NULL, failure TEXT, segments INTEGER " +
            "NOT NULL, attempt INTEGER NOT NULL, oldAttempts INTEGER NOT NULL, bulk INTEGER NOT NULL, " +
            "createdAt INTEGER NOT NULL, nextAttemptAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
            "sentAt INTEGER, deliveredAt INTEGER, stored INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN " +
            "KEY(operationId) REFERENCES operations(id) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE UNIQUE INDEX index_messages_smsId ON messages (smsId)",
        "CREATE INDEX index_messages_operationId ON messages (operationId)",
        "CREATE INDEX index_messages_status_nextAttemptAt ON messages (status, nextAttemptAt)",
        "CREATE INDEX index_messages_createdAt_id ON messages (createdAt, id)",
        "CREATE TABLE message_attempts (id TEXT NOT NULL, messageId TEXT NOT NULL, number INTEGER NOT " +
            "NULL, simSlot INTEGER, status TEXT NOT NULL, failure TEXT, startedAt INTEGER NOT NULL, " +
            "updatedAt INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(messageId) REFERENCES messages(id) " +
            "ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE UNIQUE INDEX index_message_attempts_messageId_number ON message_attempts (messageId, " +
            "number)",
        "CREATE TABLE message_parts (messageId TEXT NOT NULL, attempt INTEGER NOT NULL, part INTEGER " +
            "NOT NULL, sent INTEGER NOT NULL, delivered INTEGER NOT NULL, undelivered INTEGER NOT NULL, " +
            "failure TEXT, PRIMARY KEY(messageId, attempt, part), FOREIGN KEY(messageId) REFERENCES " +
            "messages(id) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE TABLE message_events (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, messageId TEXT " +
            "NOT NULL, status TEXT NOT NULL, failure TEXT, simSlot INTEGER, createdAt INTEGER NOT NULL, " +
            "FOREIGN KEY(messageId) REFERENCES messages(id) ON UPDATE NO ACTION ON DELETE CASCADE )",
        "CREATE INDEX index_message_events_messageId ON message_events (messageId)",
        "CREATE TABLE settings (name TEXT NOT NULL, value TEXT NOT NULL, PRIMARY KEY(name))",
    )

private val COPIES =
    listOf(
        "INSERT INTO operations (id, simSlot, client, keyHash, contentHash, createdAt) " +
            "SELECT 'op_' || id, simSlot, client, keyHash, contentHash, acceptedAt " +
            "FROM accepted_message WHERE client IS NOT NULL",
        "INSERT INTO messages (id, operationId, smsId, requestedSlot, simSlot, status, failure, segments, attempt, " +
            "oldAttempts, bulk, createdAt, nextAttemptAt, updatedAt, sentAt, deliveredAt, stored) " +
            "SELECT o.id, CASE WHEN a.client IS NULL THEN NULL ELSE 'op_' || o.id END, o.smsId, o.simSlot, " +
            "CASE WHEN o.attempt > 0 THEN o.simSlot END, " +
            "CASE o.status WHEN 'SENDING' THEN 'SUBMITTED' ELSE o.status END, o.failure, COALESCE(a.parts, 1), " +
            "o.attempt, 0, 0, o.acceptedAt, o.nextAttemptAt, o.updatedAt, " +
            "CASE o.status WHEN 'SENT' THEN o.updatedAt END, " +
            "CASE o.status WHEN 'DELIVERED' THEN o.updatedAt END, o.stored " +
            "FROM outgoing_message o LEFT JOIN accepted_message a ON a.id = o.id",
        // The user deleted these ones, so nobody knows what happened with them.
        "INSERT INTO messages (id, operationId, requestedSlot, status, segments, attempt, oldAttempts, bulk, " +
            "createdAt, nextAttemptAt, updatedAt, stored) " +
            "SELECT id, 'op_' || id, simSlot, 'UNKNOWN', parts, 0, 0, 0, acceptedAt, acceptedAt, acceptedAt, 1 " +
            "FROM accepted_message WHERE client IS NOT NULL AND id NOT IN (SELECT id FROM outgoing_message)",
        "INSERT INTO message_attempts (id, messageId, number, simSlot, status, failure, startedAt, updatedAt) " +
            "SELECT 'att_' || id, id, attempt, simSlot, CASE status WHEN 'QUEUED' THEN 'FAILED' ELSE status END, " +
            "failure, updatedAt, updatedAt FROM messages WHERE attempt > 0",
        "INSERT INTO message_parts (messageId, attempt, part, sent, delivered, undelivered, failure) " +
            "SELECT messageId, attempt, part, sent, delivered, 0, failure FROM outgoing_part",
        "INSERT INTO message_events (messageId, status, failure, simSlot, createdAt) " +
            "SELECT id, status, failure, simSlot, updatedAt FROM messages ORDER BY updatedAt",
    )

private val OLD_TABLES = listOf("outgoing_part", "outgoing_message", "accepted_message").map { "DROP TABLE $it" }
