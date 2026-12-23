# 0023 — Webhooks of the messages

- Status: Accepted
- Date: 2026-12-23
- Related issue: [#35](https://github.com/Open-Layer/OpenSMS/issues/35)

## Context

[ADR 0009](0009-webhooks.md) decided how the phone notifies other systems. The architecture that the maintainer defined on 2026-12-23 asks for more events, for an event of the whole operation, for a `callbackUrl` in each request, and for protection against SSRF.

`callbackUrl` is the difficult part. If any address were valid, someone with an API key could make the phone call the router, or send the numbers of the messages to another place.

## Options

**Who chooses the address**

- **The client, any address.** Convenient, and unsafe for the reasons above.
- **Only the user, on the phone.** Safe, but every request notifies the same address.
- **The client, inside the addresses that the user authorized.** A request can have its own address, and the data only goes where the user decided.

**Format of the signature**

- **Our own.** Each system has to write the code that checks it.
- **[Standard Webhooks](https://www.standardwebhooks.com).** It is also HMAC-SHA256 over the date and the body, and has libraries for many languages.

**How the events wait**

- **In the memory.** They are lost if Android stops the app.
- **In the local database.** Each change of a message is already there, in `message_events`. The events come from that table, in one transaction, so none is lost or repeated by the phone.

## Decision

### Events

| Event | When |
|---|---|
| `message.submitted`, `message.sent`, `message.delivered`, `message.undelivered`, `message.rejected`, `message.canceled` | The message has that status |
| `message.failed` | Its status is `FAILED` or `UNKNOWN` |
| `operation.completed` | All the messages of the request have a result. Again, if someone retries one of them |

- Only the messages of the API. The ones that the user writes on the phone are private.
- They have the number and the status of the message, the identifiers and the reference. Never the text.

### Addresses

- Only the user can add them, on the phone. Before that, the phone says what it is going to send there.
- `https://` needs a certificate of an authority that Android trusts. `http://` only works in the local network, or in a VPN if the user allowed it. The phone checks it before each event, connects to the same address that it checked, and never uses the mobile network for it.
- A redirect is an error.
- `callbackUrl` is valid if it has the same scheme, host and port as an enabled webhook, and the same path or one inside it. The addresses with a user, `..`, or encoded slashes and dots are never valid. It is checked again before each event.
- A webhook can be for all the messages, or only for the requests that ask for it. With `callbackUrl`, the webhook that covers it receives the events there, and not also in its own address. If there are several, the most specific one.

### Signature

- As Standard Webhooks: the headers `webhook-id`, `webhook-timestamp` and `webhook-signature`, with a secret of 256 bits for each webhook.
- The phone needs the secret to sign, so it cannot keep only its hash. It is encrypted with a key of the Keystore of Android, and shown once.

### Deliveries

- Any answer from `200` to `299` is a success. The phone waits 10 seconds for it.
- After a failure, it tries again after 10 and 30 seconds, 2, 10 and 30 minutes, 1 hour, and then every 3 hours, for 24 hours. If there was no answer, the wait is 5 minutes at most, so that the events arrive soon after the system is back.
- Each webhook has its own turn. If it fails, its next event also waits, from 1 second to 5 minutes.
- The log keeps 7 days, without numbers or texts. An operation is not deleted while some system does not know it.
- They work while the API is on. If it is off, or OpenSMS is not the default app, the events wait.

### Cleartext traffic

Android blocks HTTP by default, and it cannot be allowed only for private addresses. The app allows it, and the only code that uses it checks each address. [ADR 0006](0006-api-authentication-and-transport.md) already accepted HTTP in the local network.

## Consequences

- The phone number of each message leaves the phone, only to the systems that the user chose. The privacy policy has to say it.
- An event can arrive twice or in another order. The systems must use `eventId` and `timestamp`.
- With HTTP, someone on the same network can read the events, but not create false ones.
- A phone without a connection for more than 24 hours loses events. The systems can still ask the API.
- The incoming messages are not notified yet ([#36](https://github.com/Open-Layer/OpenSMS/issues/36)).

## Supersedes / Superseded by

Changes the events, the configuration and the signature of [ADR 0009](0009-webhooks.md).
