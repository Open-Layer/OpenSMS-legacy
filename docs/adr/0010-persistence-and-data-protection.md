# 0010 — Persistence and data protection

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#13](https://github.com/Open-Layer/OpenSMS/issues/13)

## Context

Android has a shared message store, and the default messaging app is responsible for writing to it. OpenSMS also needs to store data that does not belong there, such as the queue, idempotency keys, the API token and webhooks.

## Options

- **Messages:** the system store as the source of truth, or an own copy that is faster to search but duplicates sensitive data.
- **Encryption:** the storage encryption of Android with secrets protected by Android Keystore, or additional encryption of the local database.

## Decision

- The system store is the source of truth for messages. Search queries it directly.
- A local database (Room) stores gateway data only.
- Data at rest relies on the storage encryption of Android. Secrets are protected by Android Keystore. The local database has no additional encryption.
- There is no analytics, telemetry or automatic crash reporting. The user can export a diagnostic file without personal data.

| Data | Retention |
|---|---|
| Messages | Until the user deletes them |
| Gateway status and queue records | 30 days |
| Webhook delivery log | 7 days, without message text |
| Idempotency keys | 24 hours |
| Attachments received through the API | Until the message reaches a final status |

- Logs never contain message text, full phone numbers or tokens, in any build type.
- Gateway data is excluded from the automatic backups and device transfers of Android.
- Deleting a message in the app also deletes its gateway record.

## Consequences

- Messages stay on the phone if the user changes apps or uninstalls OpenSMS.
- Other apps with permission to read SMS can also read the messages. Additional encryption of the local database would not change that.
- Search may be slow with large histories. It needs a measured performance target.
- The system store behaves differently between manufacturers, especially with MMS and dual SIM.

## Supersedes / Superseded by

[ADR 0020](0020-operations-and-bulk-sending.md) changes the data of the gateway, and [ADR 0022](0022-api-keys-and-retention.md) lets the user choose the retention.
