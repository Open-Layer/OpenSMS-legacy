# 0008 — Outbound queue, retries, idempotency and delivery status

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#11](https://github.com/Open-Layer/OpenSMS/issues/11)

## Context

A message costs money and cannot be recalled. Android reports the result of a send later, and the app can be stopped at any point before it arrives.

## Options

When the app does not know whether a message was sent:

- **Never resend automatically.** A message may be lost, but is never duplicated.
- **Resend automatically.** Fewer lost messages, but the recipient may receive duplicates and the owner may pay twice.

## Decision

| Status | Meaning | Final |
|---|---|---|
| `queued` | Accepted and stored | No |
| `sending` | Handed to Android, no result yet | No |
| `sent` | Android confirmed the send | Unless a delivery report arrives |
| `delivered` | Delivery report received | Yes |
| `failed` | Definite failure, with a reason | Yes |
| `unknown` | The app stopped before learning the result | Yes, unless a late result arrives |

- A message whose result is unknown is never resent automatically.
- A definite failure, such as no service, is retried with increasing delays, up to 5 attempts and 1 hour since the message was accepted. While it waits, the message stays `queued`. After that it ends as `failed`.
- Repeating a request with the same `Idempotency-Key` and the same content returns the original message without sending again. The same key with different content returns an error. Keys are kept for 24 hours and cover the content of attachments.
- A message split into several parts is `sent` or `delivered` only when all its parts are.
- SMS, MMS and messages written in the app use the same queue and the same rules.
- The queue survives restarts and reboots.
- If the app loses the default messaging role, queued messages end as `failed` with a specific reason, and are not sent later.

## Consequences

- Clients must handle `unknown` and decide whether to send again.
- Delivery reports depend on the carrier. Many messages, MMS in particular, stay at `sent`, and this is not a failure.
- All clients share one token, so they also share the same set of idempotency keys. They should use unique values, such as UUIDs.

## Supersedes / Superseded by

[ADR 0020](0020-operations-and-bulk-sending.md) changes the statuses and the limit of 1 hour for the messages of the API.
