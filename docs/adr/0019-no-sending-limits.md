# 0019 — No limits of messages

- Status: Accepted
- Date: 2026-12-23
- Related issue: [#64](https://github.com/Open-Layer/OpenSMS/issues/64)

## Context

[ADR 0012](0012-abuse-prevention-and-rate-limiting.md) limited the messages of the API to 25 for each SIM in 30 minutes, 200 in a day, and 5 for each person in 10 minutes. The maintainer sent a message to about 1,400 people with the first version. Even with the highest values, the limits made it last more than a day.

ADR 0012 also said that Android allows about 30 messages in 30 minutes for each app. The source code of Android 10, 13 and 16 shows another thing: 30 messages in one minute, and since Android 13 at the latest, the default messaging app is exempt.

## Options

- **Keep the limits, with higher maximums.** A stolen token would have a ceiling, but the user would still have to change them for a long list.
- **Turn them off with a switch.** Another option to explain, for a protection that the user does not want.
- **Remove them.** Simpler, without that protection.

## Decision

OpenSMS does not limit how many messages can be sent, neither through the API nor when the user writes to several people. The maintainer chose it knowing that a stolen token can spend all the balance.

These controls of ADR 0012 stay:

- An address is blocked for 15 minutes after 10 wrong tokens.
- The API never sends to emergency numbers. Short codes and premium numbers need the permission of the user.
- The activity shows which address sent each message, and when.

A text of more than 255 parts is still rejected, because the format of SMS does not allow it.

## Consequences

- The app and the guide say that the token gives access to all the balance.
- A carrier can block the line. OpenSMS cannot know its rules.
- Before Android 13, the phone can ask for confirmation if the app sends more than 30 messages in one minute.

## Supersedes / Superseded by

Supersedes the limits of [ADR 0012](0012-abuse-prevention-and-rate-limiting.md) and the maximum of 10 people of [ADR 0016](0016-sms-to-several-people.md).
