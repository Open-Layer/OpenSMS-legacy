# OpenSMS

Open-source messaging app for Android that also works as an SMS and MMS gateway for your local network.

> **Status:** in development. SMS and the API to send and read them work in development builds. There is no version to install yet, and MMS and the replies through webhooks are missing.

## What v1 will include

- **Messaging app:** SMS, MMS and group conversations, dual SIM, search, number blocking and quick replies. It replaces the default messaging app.
- **Optional gateway:** a REST API that runs on the phone, so your own systems can send messages and find out what happens to each one, by asking or through webhooks. It is disabled by default.
- **No servers of ours:** no accounts, no telemetry and no relay server. To send from the internet, you can use a project of your own in Firebase, which is off by default.

## Use the API

In the app, open Settings and turn on **Use the API**. The phone shows an API key, only once, and the API tab shows its address.

```bash
curl http://192.168.1.20:8080/v1/messages \
  -H "Authorization: Bearer $OPENSMS_API_KEY" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-1024" \
  -d '{"to": "+15555550100", "message": "Your order is ready"}'
```

[docs/api-guide.md](docs/api-guide.md) explains how to use it step by step: many people in one request, the status of the messages, how to cancel and retry them, and the errors. `to` can also be a list of numbers. [docs/openapi.yaml](docs/openapi.yaml) describes every request and answer.

[docs/firebase-guide.md](docs/firebase-guide.md) explains how to send from outside your network, without a server.

## Know before you use it

- The API uses HTTP with API keys and does not encrypt traffic. Enable it only on a trusted network or through a VPN.
- With Firebase, Google can read the numbers, the texts and the API key of your requests.
- RCS chats are not available, because Android does not offer them to other apps.
- Messages are sent through your mobile plan, with its prices and conditions. Carriers can block a line that sends the same text to many people.

## Build

You need JDK 17 and the Android SDK with platform 37.0. The project of Android is in `apps/mobile/`:

```bash
cd apps/mobile
```

```bash
./gradlew assembleDebug
```

```bash
./gradlew check
```

Debug builds use a simulated transport and do not send real messages. To build one that does, which can cost money:

```bash
./gradlew assembleDebug -Popensms.realTransport=true
```

The app can already replace the default messaging app for SMS, but MMS are lost. Do not use it on your main phone.

On Android 10, restart the phone if you update a development build that did not have the API. Android does not give network access to it until then.

## Repository

| Folder | Content |
|---|---|
| [apps/mobile](apps/mobile) | The Android app |
| [apps/website](apps/website/README.md) | The website of the project |
| [docs](docs/README.md) | The documentation, the API contract and the decisions |
| [docs/brand](docs/brand/README.md) | The logo and its colors |
| [docs/play-store](docs/play-store/README.md) | The texts and images for Google Play |

## Documentation

- [API contract](docs/openapi.yaml)
- [Architecture decisions](docs/adr/README.md)
- [Project documentation](docs/README.md)
- [Website](apps/website/README.md)
- [Contribution standards](https://github.com/Open-Layer/.github/blob/main/CONTRIBUTING.md)

This project is not related to [daslearning-org/OpenSMS](https://github.com/daslearning-org/OpenSMS), which has the same name.

## License

[Apache-2.0](LICENSE)

The app includes the libraries of Google Play services that Firebase needs. They are proprietary, with the [Android Software Development Kit License](https://developer.android.com/studio/terms).
