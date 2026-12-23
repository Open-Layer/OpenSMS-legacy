# 0016 — SMS to several people from the app

- Status: Accepted, partly superseded by [ADR 0019](0019-no-sending-limits.md)
- Date: 2026-12-22
- Related issue: [#4](https://github.com/Open-Layer/OpenSMS/issues/4)

## Context

After using the first version, the maintainer asked for a screen where the user can write to more than one person at once. [ADR 0001](0001-product-scope-v1.md) leaves bulk sending out of v1, and groups need MMS, which does not exist yet.

## Options

- **Wait for groups.** Everybody sees the answers of the others, but it needs MMS.
- **A separate SMS to each person.** It works now and the answers are private. Each SMS has its own cost.

## Decision

- The user can write to up to 10 people from the screen for new messages. Each one receives a separate SMS, in their own conversation.
- The screen shows how many SMS will be sent in total before sending them.
- The same person never receives the message twice, even if the number is written in different ways.
- The messages use the same queue and the same rules as the others ([ADR 0008](0008-outbound-queue-and-delivery-status.md)).
- The API does not change: one recipient per request, without bulk or scheduled sending ([ADR 0007](0007-rest-api-contract-v1.md)).

## Consequences

- With long messages, 10 people can reach the limit that Android has for each app. Then, some messages fail and the user can send them again from their conversation.
- When groups exist, the screen will have to distinguish between a group and separate messages.

## Supersedes / Superseded by

[ADR 0019](0019-no-sending-limits.md) removes the limit of 10 people.

Clarifies [ADR 0001](0001-product-scope-v1.md): writing to a few people from the app is not bulk sending.
