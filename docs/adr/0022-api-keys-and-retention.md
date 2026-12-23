# 0022 — API keys, request limit and retention

- Status: Accepted
- Date: 2026-12-23
- Related issues: [#69](https://github.com/Open-Layer/OpenSMS/issues/69) and [#38](https://github.com/Open-Layer/OpenSMS/issues/38)

## Context

The API had a single token. Replacing it disconnected every system, and the phone could not tell which one had sent a message. The architecture that the maintainer defined on 2026-12-23 asks for API keys that can be created, revoked and rotated, a limit of HTTP requests, a local audit log, and a retention that the user can change.

## Options

**Permissions of the keys**

- **The same for all of them.** Simple. A key gives access to everything that the user turned on.
- **Different for each key.** Limits the damage of a leaked key, but nobody asked for it, and it can be added later without changing the contract.

**Where to keep the settings of the API**

- **In files, as until now.** Nothing changes, but the keys, the log and the settings are in different places.
- **In the local database.** One place, and the screens notice each change.

## Decision

### Keys

- The user creates the keys on the phone, one for each system, with a name. They cannot be managed through the API: a leaked key would create others.
- Each key has 256 random bits and is shown once. The phone keeps its SHA-256, its last 4 characters, and when it was created and used. The hash is fast on purpose: a slow one protects the passwords that people choose, not random keys.
- Replacing a key keeps its name, and its previous value stops working at once. A revoked key never works again.
- All the keys have the same permissions. The header is still `Authorization: Bearer`.
- The token of the previous versions becomes the first key, so the systems that use it do not change anything.
- Each operation keeps the key that sent it, and the phone shows it with the address.
- The other controls of [ADR 0006](0006-api-authentication-and-transport.md) still apply. The API cannot be turned on without a key.

### Limit of requests

- An address can send 300 requests in one minute. After that, the answer is `429` with the code `too_many_requests` and the header `Retry-After`.
- It protects the phone from a client with an error. It does not limit the SMS, because one request can have the complete list ([ADR 0019](0019-no-sending-limits.md)).
- The count is in the memory, so it starts again with the app.

### Security log

The phone records when the API was turned on or off, when a key was created, replaced or revoked, when the user changed what the API is allowed to do, and which address was blocked for using wrong keys. It never has the keys, the texts or the phone numbers.

### Retention

| Data | Retention |
|---|---|
| Operations, messages, attempts and events | The days that the user chooses, from 1 to 365. The default is 30 |
| Security log and revoked keys | The same |
| Idempotency keys | 24 hours |
| Messages of the phone | Until the user deletes them |

- OpenSMS deletes the old data when it starts, every hour, and when the user changes the days.
- What did not finish yet stays until it finishes.

### Data

- The settings of the API are now in the table `settings`, the keys in `api_keys`, and the log in `audit_events`.
- The update moves the token and the settings inside the migration of the database, and only then deletes the old files. If the migration fails, nothing is lost.

## Consequences

- A leaked key still gives access to everything that the user turned on. The user can revoke it without disconnecting the other systems.
- Many clients behind the same address, such as a VPN server, share the limit of requests.
- The counts of `GET /v1/status` and of each SIM only include the days of the retention.
- It is not possible to go back to a previous version of the app without losing the data of the gateway.

## Supersedes / Superseded by

Changes the single token of [ADR 0006](0006-api-authentication-and-transport.md), the retention of [ADR 0010](0010-persistence-and-data-protection.md), and adds a limit to [ADR 0012](0012-abuse-prevention-and-rate-limiting.md).
