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
- Writing an SMS to several people at once. Each one receives a separate message, and the screen shows the total.
- History of SMS through the API, with filters and pages. It is off by default, and only the phone can allow it.
- Status of each message in the activity of the API.
- Guide of the API, in `docs/api-guide.md`.
- Website in English and Spanish, with the privacy policy, the terms and conditions, and a page of support. Its code is in `apps/website/`.
- API to send SMS, read their status and list the SIMs. `Idempotency-Key` prevents duplicates for 24 hours. The contract is in `docs/openapi.yaml`.
- The API never sends to emergency numbers, and the user has to allow short codes and premium numbers.
- Activity of the API: the address of each system that sent a message, and when.
- API keys, one for each system, which the user can name, replace and revoke on the phone. Each one is shown once, the phone keeps only its hash, and an address is blocked for 15 minutes after 10 wrong keys. The API cannot be on without one.
- HTTP server for the API, which the user turns on in the settings. It works only in the local network.

- Documentation of the API in the app, with examples for the phone, and the contract to save it.
- `scheduledAt` sends the messages of a request at a date of the next year.
- One request for many people. The phone sends the messages one by one, with a pause of 10 seconds that the user can change, and a message to one person does not wait for them.
- Operations: each request has the count of its messages by status. The API and the phone can read them, cancel what was not sent and retry what failed.
- `GET /v1/status`, with the version of the app and the totals.
- Dashboard of the API on the phone, with the totals, the operations, the messages with their attempts, and the events and errors.
- The user chooses how many times the phone tries to send a message.
- With two SIMs, the messages of the API take turns between them. A request can still ask for one.
- Screen of the SIMs, with their name, status and totals. The user chooses which ones the API can use.
- A SIM stops after 3 failures in a row, and the phone shows a notification.
- If no SIM can send, the messages of the API wait 24 hours. The user can change it.
- New statuses, such as `UNDELIVERED` when the network says that a message will not arrive.
- Security log on the phone: changes in the API, its keys and its permissions, and blocked addresses.
- Limit of 300 requests to the API in one minute for each address. It does not limit the SMS.
- Webhooks: the phone tells other systems what happens to each message, with a signature, and tries again for 24 hours. `callbackUrl` chooses the address in each request, among the ones that the user added on the phone.
- Log of the notices that each system received in the last 7 days.
- The user chooses for how many days the phone keeps the activity of the API, 30 by default.
- Bar with the main screens: the messages, the API and the settings.
- Links to the terms and conditions and to the privacy policy, in the settings.
- Requests to send from the internet, without a server, through a Firebase project of the user. It is off by default. The guide is in `docs/firebase-guide.md`.

### Changed

- All the settings are in one screen, in groups that show what the user chose. The ones of the API are no longer inside its activity.
- The API screen shows first its address, the SIMs that stopped and how many messages are waiting, sent or with errors. The list of messages is filtered by these groups, and not by each status.
- New contract of the API, which replaces the previous one: `message`, `slot` from 0, `segments`, statuses in capital letters, and always an operation in the answer. `GET /v1/messages` has only the messages of the API.
- The phone keeps the number and the text of the messages of the API for 30 days.
- The API and the app do not limit how many messages can be sent.
- The code of the app is in `apps/mobile/`, and the website in `apps/website/`.
- Project documentation, to reflect the approved v1 scope and architecture.
