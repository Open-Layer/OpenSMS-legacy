# 0018 — How the API shows the history

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#37](https://github.com/Open-Layer/OpenSMS/issues/37)

## Context

[ADR 0007](0007-rest-api-contract-v1.md) defines the endpoints of the history and the switch that protects them. It does not say how to identify the messages that OpenSMS did not send, which filters exist, or what an incoming message looks like.

## Options

- **Separate formats** for the messages of the API and for the ones of the history. A client would need two ways to read the same message.
- **A single format.** The fields that a message does not have are `null`.

## Decision

- All the messages have the same format. The incoming ones have the status `received`, `from` instead of `to`, and no `parts`.
- The identifier of a message that OpenSMS sent is the one that the client received. The others use `sms-` and their identifier in the message store.
- The filters are `direction`, `status`, `number`, `since` and `before`. A parameter that does not exist is an error, because a filter with a typing error must not return private messages that nobody asked for.
- The pages follow the date and the identifier, so a new message does not move the others. The cursor has no meaning for the clients.
- The history has only SMS. The MMS will be added with their milestone. The groups are not included, as ADR 0007 says.
- The conversations have the number and not the name of the contact, because the contacts are not part of the history.
- Reading the history never marks a message as read.
- The activity screen shows the status of each message of the API, still without the text or the number.

## Consequences

- When the gateway data of a message is deleted, its identifier in the history changes to the one of the message store. A client that needs the result of a message must read it before ([ADR 0010](0010-persistence-and-data-protection.md)).
- Filtering by number compares all the conversations of the phone, so it is slower than the other filters.

## Supersedes / Superseded by

Completes [ADR 0007](0007-rest-api-contract-v1.md). [ADR 0020](0020-operations-and-bulk-sending.md) changes the format and the filters.
