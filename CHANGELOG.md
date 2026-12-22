# Changelog

All notable changes to this project will be documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project follows [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Architecture decision records for v1.
- Apache-2.0 license.
- Android project skeleton with its modules, automated checks and a simulated message transport.
- Screen that requests the default messaging role and explains its limits.
- Incoming SMS are stored in the message store of Android.
- Transport that sends real SMS through the selected SIM and reports the result of each part. Debug builds simulate it by default.
- Persistent queue that keeps the status of each message, retries only the failures that cannot duplicate it, and continues after a reboot.
- Conversations with their messages and, if the user allows it, the names of the contacts. Messages and conversations can be deleted.
- Writing SMS to a contact or a number, with SIM selection, the number of parts, and the option to send a failed message again. Other apps and links can open this screen.
- Notifications of new messages, one for each conversation, to answer or mark as read without opening the app. The lock screen hides their content if the user chooses it in Android.
- Search of messages by text, and of conversations by name or number. It opens the message in its conversation.
- Settings screen, avatars, and the number of the SIM of each message on the phones that can have more than one.
- Calling a number and adding it to the contacts from its conversation.
- Writing an SMS to up to 10 people at once. Each one receives a separate message, and the screen shows the total.
- History of SMS through the API, with filters and pages. It is off by default, and only the phone can allow it.
- Status of each message in the activity of the API.
- Guide of the API, in `docs/api-guide.md`.
- API to send SMS, read their status and list the SIMs. `Idempotency-Key` prevents duplicates for 24 hours. The contract is in `docs/openapi.yaml`.
- Limits for the messages of the API, by SIM, day and recipient, which only the phone can change. The API never sends to emergency numbers, and the user has to allow short codes and premium numbers.
- Activity of the API: the address of each system that sent a message, and when.
- Access token for the API. It is shown once, the phone keeps only its hash, and an address is blocked for 15 minutes after 10 wrong tokens. The API cannot be on without it.
- HTTP server for the API, which the user turns on in the settings. It works only in the local network.

### Changed

- Project documentation, to reflect the approved v1 scope and architecture.
