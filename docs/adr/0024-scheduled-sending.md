# 0024 — Scheduled sending

- Status: Accepted
- Date: 2026-12-23
- Related issue: [#72](https://github.com/Open-Layer/OpenSMS/issues/72)

## Context

[ADR 0001](0001-product-scope-v1.md) left the scheduled messages out of v1. The architecture that the maintainer defined on 2026-12-23 includes them: a request to the API can have a date, `scheduledAt`.

Android decides when an app wakes up. A normal alarm can arrive up to one hour late, and more while the phone is idle. An exact alarm needs a permission since Android 12, which the user has to give since Android 14, and Google Play reviews who asks for it.

## Options

- **Ask for the permission of the exact alarms.** Always on time, with one more permission for all the users, also the ones that never turn on the API.
- **Only normal alarms.** No permission, but a message for 9:00 could be sent at 10:00.
- **Exact alarms only if the phone already allows them.** Android 10 and 11 do. Since Android 12, it also allows them without the permission to the apps that do not have the battery optimization, which OpenSMS already recommends for the API.

## Decision

- `scheduledAt` is a date with its time zone, up to a year later. A date of the past is an error, with a margin of one minute for the difference between the clocks. Almost always it is a mistake with the time zone, and an SMS cannot be unsent.
- The messages are `SCHEDULED` until their date. Then they are `QUEUED` and follow the rules of [ADR 0020](0020-operations-and-bulk-sending.md): the turns, the pauses, the SIMs and the attempts. The time that they can wait for a SIM starts at their date.
- The numbers are checked when the request arrives, not at the date.
- Exact alarms only if the phone already allows them. If not, a normal one. While the API is on and the phone is awake, they do not depend on the alarm.
- If the API is off at the date, the messages wait until it is on, as the others.
- They can be canceled, one by one or the whole operation.
- The time that the phone keeps the activity starts at the date, not when the request arrived.
- Only the API can schedule messages. The user cannot do it yet from a conversation.

## Consequences

- With the battery optimization on, a message can be sent an hour late, or more. The guide says it.
- A message can wait for a year on the phone, with its number and its text. The user can see it and cancel it.
- If the user turns on the API weeks later, the scheduled messages of those weeks are sent. The guide says to cancel the ones that are no longer useful.
- `Idempotency-Key` still protects for 24 hours after the request, not after the date.

## Supersedes / Superseded by

Changes the scope of [ADR 0001](0001-product-scope-v1.md).
