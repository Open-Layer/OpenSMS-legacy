# 0021 — SIM selection

- Status: Accepted
- Date: 2026-12-23
- Related issue: [#67](https://github.com/Open-Layer/OpenSMS/issues/67)

## Context

Until now, a message that did not ask for a SIM used the default one of Android. The architecture that the maintainer defined on 2026-12-23 asks for sharing the messages between the SIMs of the phone, and for keeping what each one does.

## Options

- **The user chooses one SIM for the API.** Simple, but the other one does nothing, and a list takes twice as long.
- **Decide the SIM when the request arrives.** The client knows it at once. If the SIM fails later, its messages have to be shared again.
- **Decide it when each message is sent.** A message that was not sent can always use another SIM.

## Decision

### Which SIM sends

- The SIMs that are available and that the user lets the API use take turns, one message each. It is the same for a request with one message and for a list.
- The SIM is decided when the message is sent, so another attempt can use the other SIM. Each attempt keeps the one that it used.
- A request can ask for a SIM. If it is not in the phone, the answer is `sim_not_available`, and if the user turned it off, `sim_disabled`. If it cannot send at the moment, the message waits for it. Another SIM never replaces it.
- The pause between the messages of a list is counted for each SIM.
- The messages that the user writes on the phone do not take turns, and do not depend on what the user chose for the API.
- `SimBalancer` decides the turns. Another way of sharing is another implementation of it.

### Status of a SIM

| Status | Condition |
|---|---|
| `AVAILABLE` | It is in the phone and has signal, or the phone does not say it |
| `NO_SERVICE` | Android says that it has no signal or that the radio is off |
| `PAUSED` | Its last 3 messages of the API failed without a known reason |
| `ABSENT` | It was in the phone, and it is not there anymore |

- OpenSMS listens to the changes of the SIMs and of their signal. It does not ask for the location permission: reading the signal directly needs it, but the listeners do not.
- Android does not say that a SIM has no credit. After 3 failures in a row, OpenSMS stops using that SIM and shows a notification. The user continues from the phone. The messages that failed are not sent again by themselves.
- A message that no SIM can send waits 24 hours, and then it is `FAILED` with `sim_unavailable`. The user can change it, from 1 hour to 7 days. The time starts when the last SIM stops being available, so a long list does not expire while it is being sent.

### Data

- The table `sim_cards` has one row for each slot: the identifier of Android, the name, the alias, the carrier, the number if the SIM has it, and what the user chose. `GET /v1/sims` does not include the number.
- With another SIM in the slot, the alias and the pause of the previous one are deleted. Whether the API can use the slot does not change.
- How many messages each SIM sent and when it was used are counted from the messages, so they are deleted with them.

## Consequences

- With two SIMs, a list takes half the time, and uses the credit of both.
- The people who receive several messages can get them from different numbers. A client that does not want it has to ask for a SIM.
- Some carriers accept messages without credit and do not deliver them. OpenSMS does not notice it.
- `default` is not in `GET /v1/sims` anymore.

## Supersedes / Superseded by

Changes what [ADR 0007](0007-rest-api-contract-v1.md) says about the default SIM.
