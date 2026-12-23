# 0009 — Webhooks for delivery status and incoming messages

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#12](https://github.com/Open-Layer/OpenSMS/issues/12)

## Context

Systems need to know when a message changes status or a reply arrives. Incoming messages include verification codes and private conversations, so forwarding them is the most sensitive function in the app.

## Options

- **Destination:** local network only, or also the internet.
- **Configuration:** one URL, or several with event filters.
- **Incoming MMS:** with the files, or only with metadata.

## Decision

| Event | When |
|---|---|
| `message.sent` | Android confirmed the send |
| `message.delivered` | A delivery report arrived |
| `message.failed` | Definite failure, or unknown result |
| `message.received` | An SMS or MMS arrived |

- **Destinations:** the internet over HTTPS, or the local network over HTTP or HTTPS. HTTPS requires a certificate that Android trusts. For HTTP, the app checks before each delivery that the address is local. Redirects are not followed.
- **Configuration:** several URLs, each with its own event filter. They can be configured only on the phone.
- **Signature:** HMAC-SHA256 over the timestamp and the body, with a secret per webhook.
- **Retries:** with increasing delays, for up to 24 hours. After that the delivery is marked as failed and shown in the app.
- **Incoming messages:** `message.received` is disabled by default and has its own switch, with a clear explanation. Messages from blocked numbers are not forwarded.
- **Incoming MMS:** announced with the sender, the date, and the type and size of each attachment, without the files.

## Consequences

- Messages leave the phone only by explicit choice of the user.
- Deliveries can be repeated and arrive out of order. Each event has a unique `id`, and receivers must use it to discard duplicates.
- A client on the local network can download attachments through the API if history is enabled. Services on the internet cannot obtain them in v1.
- Google Play requires prominent disclosure and consent for this use of data ([ADR 0013](0013-distribution-and-signing.md)).

## Supersedes / Superseded by

[ADR 0023](0023-webhooks-of-the-messages.md) changes the events of the messages that the API sends, and lets a request choose the address. What this document says about incoming messages still applies.
