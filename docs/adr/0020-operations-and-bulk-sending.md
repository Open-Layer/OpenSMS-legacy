# 0020 — Operations and bulk sending

- Status: Accepted
- Date: 2026-12-23
- Related issue: [#66](https://github.com/Open-Layer/OpenSMS/issues/66)

## Context

A system that writes to many people needed one request for each person, and had to add up the results by itself. The maintainer defined the architecture of the gateway on 2026-12-23: one phone without a server, where each request is an operation that can be followed, canceled and retried.

There is no published version, so no other system depends on the previous contract.

## Options

- **The client controls the pace**, with one request for each person. Simple for the phone, but every client has to be written with care, and stays connected for hours.
- **The phone sends everything at once.** Android 10 to 12 ask the user after 30 messages in one minute, and a carrier can block the line.
- **The phone stores the list and sends it with a pause.** The client sends one request, and the phone continues even if the client disconnects.

## Decision

### Contract

- `POST /v1/messages` receives one number or a list. It always answers `202` with an operation, also for one person.
- `docs/openapi.yaml` replaces the contract of [ADR 0007](0007-rest-api-contract-v1.md) without keeping the old one. The statuses are in capital letters, `text` is `message`, `parts` is `segments`, and `sim`, from 1, is `slot`, from 0.
- A number that is not valid or not allowed is `REJECTED`, and the others are sent. If none is valid, the answer is `422` and nothing is stored.
- A repeated number receives one message and counts once. A number without the code of the country is of the country of the SIM.
- `GET /v1/messages` has only the messages of the API. `GET /v1/conversations` has all the SMS of the phone, still with its own switch.
- Repeating a request with the same `Idempotency-Key` answers `202` with the first operation and the header `Idempotency-Replayed`.

### Sending

- The messages of a request with many people wait 10 seconds between them for each SMS that the text uses. The user can change it on the phone, from 1 second to 1 hour. The other messages do not wait for them.
- While the API is off, its messages wait. They continue when the user turns it on.
- A failure that is temporary is tried again after 1, 5, 15, 30 and 60 minutes. The user chooses how many attempts there are, 5 by default. The limit of 1 hour of [ADR 0008](0008-outbound-queue-and-delivery-status.md) is now only for the messages that the user writes on the phone.
- A client can retry only what is `FAILED` or `UNDELIVERED`. An `UNKNOWN` message could have arrived.
- A client can cancel only what Android does not have yet.

### Status of an operation

| Status | Condition |
|---|---|
| `SCHEDULED`, `QUEUED` | No message has been sent yet |
| `PROCESSING` | Some messages do not have a result |
| `COMPLETED` | All were sent |
| `PARTIALLY_COMPLETED` | It finished with different results, or some are unknown |
| `FAILED` | All failed, were rejected or were not delivered |
| `CANCELED` | All were canceled, except the rejected ones |

### Data

- The local database stores the number and the text of the messages of the API. A message that waits for its turn is not in the message store of Android, because the user has not sent it yet. It appears in its conversation when it is sent.
- They are deleted 30 days after the request, if the operation finished. If the user deletes a message of the phone, its number is deleted, and also the text if no other message of the operation needs it.
- Each change of status is an event, and each attempt has its SIM and its result.
- The messages of previous versions become operations of one message, with the same identifiers.

## Consequences

- A list of 1,000 people takes almost 3 hours with the default pause.
- The number and the text are twice on the phone for 30 days. Both copies have the encryption of Android, and are not in its backups.
- If the phone stops while it hands a message to Android, that message ends as `UNKNOWN` and is not sent again.
- The phone stays awake while a list is being sent.

## Supersedes / Superseded by

Supersedes the contract of [ADR 0007](0007-rest-api-contract-v1.md) and of [ADR 0018](0018-history-of-the-api.md), the statuses and the limit of time of [ADR 0008](0008-outbound-queue-and-delivery-status.md), and what [ADR 0010](0010-persistence-and-data-protection.md) says about the data of the gateway. Changes [ADR 0017](0017-destination-types.md): a number of a country that does not exist is not valid.
