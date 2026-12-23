# 0007 — REST API contract (v1)

- Status: Accepted
- Date: 2026-12-22
- Related issue: [#10](https://github.com/Open-Layer/OpenSMS/issues/10)

## Context

External systems will depend on the API, so its contract is difficult to change after the first release.

## Options

- **Message types:** SMS only, or SMS and MMS. SMS only was the initial recommendation, because MMS requires file uploads, size limits and attachment storage.
- **History:** every conversation on the phone, or only the messages sent through the gateway.

## Decision

| Method and path | Purpose | Token required |
|---|---|---|
| `POST /v1/messages` | Queue one SMS or MMS for one recipient | Yes |
| `GET /v1/messages/{id}` | Message and current status | Yes |
| `GET /v1/messages/{id}/attachments/{attachmentId}` | Download one MMS attachment | Yes |
| `GET /v1/messages` | List with filters and pagination | Yes |
| `GET /v1/conversations` | List conversations | Yes |
| `GET /v1/conversations/{id}/messages` | Messages in a conversation | Yes |
| `GET /v1/sims` | Available SIMs | Yes |
| `GET /v1/health` | Service status, no personal data | No |

**Conventions**

- JSON, timestamps in RFC 3339 and UTC, and phone numbers in E.164.
- Errors in the Problem Details format (RFC 9457), with stable error codes.
- Cursor pagination.
- `Idempotency-Key` header when sending ([ADR 0008](0008-outbound-queue-and-delivery-status.md)).
- SIMs are identified by slot, because the internal identifier of Android can change when a SIM is replaced.
- The OpenAPI document in `docs/` is the source of truth.

**MMS**

- A request without attachments is sent as JSON and produces an SMS. A request with attachments is sent as `multipart/form-data`, with one JSON part named `message` and one or more files, and produces an MMS.
- The API does not download attachments from a URL, because that would let a client use the phone to reach other systems.
- The app reduces images to the size limit that Android reports for the carrier. If the message still does not fit, or the file type is not supported, the API rejects it before queuing it.

**History**

- History covers every conversation on the phone, behind a switch that is disabled by default and can only be changed on the phone.
- While it is disabled, `GET /v1/messages/{id}` and its attachments work only for messages sent through the API. The list and conversation endpoints answer `403`.

There is no bulk or scheduled sending in v1.

## Consequences

- A system that only sends messages does not get access to private conversations, unless the user enables history.
- When history is enabled, every holder of the token can read all conversations, including verification codes.
- Group messages are available in the app, but not in the API.
- Sending MMS through the API depends on the MMS milestone ([ADR 0011](0011-default-sms-role-and-mms.md)).

## Supersedes / Superseded by

[ADR 0020](0020-operations-and-bulk-sending.md) changes the contract.
