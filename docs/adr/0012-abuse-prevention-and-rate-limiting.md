# 0012 — Abuse prevention and rate limiting

- Status: Accepted, partly superseded by [ADR 0019](0019-no-sending-limits.md)
- Date: 2026-12-22
- Related issue: [#15](https://github.com/Open-Layer/OpenSMS/issues/15)

## Context

A leaked token or a faulty client can generate charges, get the SIM blocked or send spam from the owner's number.

Android also has its own limit. Community sources and code derived from AOSP put it at 30 messages in 30 minutes per app. Above it, Android asks for confirmation on the phone, which stops an unattended gateway. Google does not document these values.

## Options

- **No own limits.** A single leaked token can cause unlimited charges.
- **Fixed limits.** Predictable, but too strict for some legitimate users.
- **Safe defaults that the user can change on the phone.** Covers both cases.

## Decision

Safe defaults that can be changed only on the phone, never through the API. These values are provisional until the real limit of Android is measured on several devices.

| Limit | Default |
|---|---|
| Per SIM | 25 messages in 30 minutes |
| Per SIM and day | 200 messages |
| Per recipient | 5 messages in 10 minutes |
| MMS per SIM | 10 in 30 minutes, also counted in the limits above |
| Request size | Slightly above the MMS limit of the carrier |
| Failed authentication | Temporary block after 10 failures per address |

- The parts of a long message count separately. When a limit is reached, the API answers `429` with `Retry-After`.
- The API never sends to emergency numbers. Short codes and premium numbers are blocked by default, and the user can allow them on the phone.
- The limits and the blocked destinations apply only to messages sent through the API. Messages written in the app are never blocked by them, but count towards the totals per SIM.
- An activity log records the client address and the time of each message sent through the API, without its text.

## Consequences

- OpenSMS is not suitable for bulk sending.
- With a single token, the client address is the only way to tell clients apart.
- Many personal mobile plans forbid automated sending. The documentation must state that the user is responsible for carrier terms, recipient consent and local law.

## Supersedes / Superseded by

[ADR 0019](0019-no-sending-limits.md) removes the limits of messages by SIM, day and recipient. The other controls still apply. [ADR 0022](0022-api-keys-and-retention.md) limits the HTTP requests, and changes how the phone tells the clients apart.
