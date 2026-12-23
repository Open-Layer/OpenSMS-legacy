# 0017 — Recognizing emergency, short and premium numbers

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#34](https://github.com/Open-Layer/OpenSMS/issues/34)

## Context

[ADR 0012](0012-abuse-prevention-and-rate-limiting.md) blocks emergency numbers, short codes and premium numbers in the API. Android tells which numbers are emergency numbers in the current country, but apps cannot ask it whether a number is premium. A rule of our own would need the numbering plan of every country.

## Options

- **Only accept complete numbers.** Blocks emergency numbers and short codes, but not premium numbers.
- **Our own list of premium prefixes.** Small, but incomplete and out of date soon.
- **libphonenumber.** The library that Android uses, with the plans of every country. Apache-2.0, so [ADR 0002](0002-license-and-reference-policy.md) accepts it. It adds its data to the app.

## Decision

- `:core:messaging` uses libphonenumber to recognize premium numbers and the emergency numbers of every country. It also asks Android for the emergency numbers.
- A number is a short code if it has from 3 to 6 digits and no country code. The API rejects other incomplete numbers.
- A number whose country does not exist is treated as a premium number.
- The API does not reject a number because the library considers it invalid. The plans change, and the library could be out of date.
- The user allows short codes and premium numbers with a single switch on the phone. Emergency numbers are always rejected.
- The limits count the messages of the last 30 minutes, 24 hours or 10 minutes, not of the current hour or day.

## Consequences

- The library must be updated from time to time. Its data comes with each version.
- A premium number that the library does not know is sent. The other limits still apply, and Android has its own warning for premium short codes.
- A short code that is an emergency number in another country is rejected, even if the user allows short codes.

## Supersedes / Superseded by

Completes [ADR 0012](0012-abuse-prevention-and-rate-limiting.md). [ADR 0019](0019-no-sending-limits.md) removes the limits of messages. [ADR 0020](0020-operations-and-bulk-sending.md) changes the numbers of a country that does not exist.
