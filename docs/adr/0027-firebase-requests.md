# 0027 — Requests through Firebase

- Status: Accepted
- Date: 2026-12-23
- Related issue: None. The maintainer asked for it, and chose whose project it is, that the requests are not encrypted, and how to know the results.

## Context

[ADR 0005](0005-connectivity-model.md) left the API only in the local network, so a system in another place needs a VPN, or its own server in the network of the phone. Mobile carriers do not let anyone connect to a phone from the internet.

Android has one connection that is always open: the one of Google for the push messages, Firebase Cloud Messaging (FCM). Anyone with a project in Firebase can use it for free to send data to an app. The maintainer proposed it because Traccar SMS Gateway, one of the references of [ADR 0002](0002-license-and-reference-policy.md), also has a mode that uses it. Only its public documentation was read, never its code.

## Options

- **Whose project:** one of OpenSMS needs a server of ours between the clients and Google, because the credentials to send cannot be public. With one of each user, nobody else is in the middle, but the user has to create it.
- **Privacy:** Google can read what goes through FCM. With an encryption of our own, Google would see nothing, but each client would need code to encrypt, and the common tools could not be used.
- **Results:** FCM only goes towards the phone. The webhooks of [ADR 0023](0023-webhooks-of-the-messages.md) already go in the other direction.

## Decision

- Each user has a project in Firebase, and loads its `google-services.json` in the app. OpenSMS does not have a project of its own, and the published app has no values of any.
- It is off by default. Until the user turns it on, the app does not connect to Google: the automatic start, the registration and the statistics of the library are disabled in the manifest. The phone warns before turning it on.
- A client sends a data message to the phone, with the API of Google and three fields: `request`, with the same JSON as `POST /v1/messages`; `apiKey`; and `idempotencyKey`, which is optional. The rules, the errors and the queue are the ones of the API.
- The API key is necessary, although only the project can send to the phone. In that way, a leaked service account is not enough to send SMS, and the user can revoke a key without changing the project.
- The requests are not encrypted, so Google can read the numbers, the texts and the API key. The maintainer accepted it, as the lack of encryption of [ADR 0006](0006-api-authentication-and-transport.md).
- Google can deliver a message twice. Without an `idempotencyKey`, the identifier of the message of Google is used. The phone remembers both for 24 hours, so it rejects the requests that arrive later than that.
- It works only while the API is on, because the same service sends the messages. When the API stops, the phone cancels its registration, and the client gets the error of Google instead of silence.
- If Android stopped the API, an urgent message starts it again. Android allows it for these messages.
- The phone shows the result of the last request. The webhooks tell the one of each message.
- It uses `firebase-messaging`. Only two files know the library, so it can be removed or go only in some builds.
- The library of Firebase is Apache-2.0, but it needs the ones of Google Play services, which are proprietary (Android Software Development Kit License). The maintainer approved them on 2026-12-23, only for this use.

## Consequences

- A phone with only mobile data can be a gateway, without a server or a VPN. The history and the lists still need the local network.
- FCM accepts 4,096 bytes in each message: about 250 numbers with a short text. A longer list needs several requests.
- The client does not know if the phone rejected a complete request. It has to notice that no webhook arrives, and look at the phone.
- If the phone is off, Google keeps 100 messages at most, and discards all of them if there are more. The app shows it when it happens.
- Anyone with an API key and the service account can send from anywhere. Before, they also had to be in the network.
- It does not work on the phones without the services of Google, such as the recent ones of Huawei.
- The code of OpenSMS is still Apache-2.0, but the app no longer has only free software.
- The library adds the permissions `WAKE_LOCK` and `com.google.android.c2dm.permission.RECEIVE`, which the user does not have to accept.
- The privacy policy mentions Firebase. The data form of Google Play has to do it too.

## Supersedes / Superseded by

Supersedes in part [ADR 0005](0005-connectivity-model.md): the requests can also come from the internet, through Google. There is still no server of the project.

Adds an exception to [ADR 0002](0002-license-and-reference-policy.md): the libraries of Google Play services that Firebase needs.
