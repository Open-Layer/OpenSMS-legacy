# Send from the internet with Firebase

Your system can send SMS through the phone from anywhere, also if the phone only has mobile data. You do not need a server, a VPN or a public address. Your system gives the request to Google, and Google takes it to the phone through Firebase Cloud Messaging, which is free.

You use a project of your own in Firebase. OpenSMS does not have a server in the middle.

> **Google can read what you send this way:** the phone numbers, the texts and the API key. If you cannot accept it, use [the API](api-guide.md) in your network or through a VPN.

## 1. Create the project

You need a Google account. It takes about 5 minutes.

1. Open the [Firebase console](https://console.firebase.google.com) and create a project. It does not need Google Analytics.
2. In the project, add an **Android app**. As its package name, write the one that OpenSMS shows in **Settings > Connection > Firebase**.
3. Download `google-services.json` and move it to the phone. Skip the other steps that the console shows, because they are for developers.
4. In **Project settings > Service accounts**, generate a new private key. It is another file, for your system.

> **The private key of the service account is a secret.** Never put it on the phone, in an app or in a repository. If someone else could have read it, delete it in the Google Cloud console and create another one.

## 2. Connect the phone

1. In OpenSMS, turn on the API in **Settings**, and prevent Android from stopping it, as [the guide of the API](api-guide.md#turn-it-on) explains.
2. In **Settings > Keys and permissions**, create an API key only for Firebase.
3. In **Settings > Connection > Firebase**, choose `google-services.json` and turn on **Receive requests**.
4. Copy the address of the phone, which Google calls `fid`. It changes if you delete the data of the app or install it again.

The phone needs the Google Play services.

## 3. Send a request

Send a data message with these fields. All of them are strings:

| Field | Meaning |
|---|---|
| `request` | The same JSON as in [`POST /v1/messages`](api-guide.md#send-an-sms), as a string. |
| `apiKey` | The API key of the phone. |
| `idempotencyKey` | Optional, but recommended. If you send two requests with the same one in 24 hours, the messages are sent only once. |

Always use the priority `high`. With the normal one, Android can keep the request for hours while nobody uses the phone. With `ttl`, Google discards the request if it cannot deliver it in that time.

This example in Python needs `pip install google-auth requests`:

```python
import json
import os

from google.auth.transport.requests import AuthorizedSession
from google.oauth2 import service_account

SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
credentials = service_account.Credentials.from_service_account_file("service-account.json", scopes=[SCOPE])
google = AuthorizedSession(credentials)


def send(to, message, key, **options):
    """`key` must be different for each request. Repeat the request with the same one if there is an error."""
    request = {"to": to, "message": message, **options}
    push = {
        "fid": os.environ["OPENSMS_FID"],
        "data": {
            "request": json.dumps(request, ensure_ascii=False, separators=(",", ":")),
            "apiKey": os.environ["OPENSMS_API_KEY"],
            "idempotencyKey": key,
        },
        "android": {"priority": "high", "ttl": "3600s"},
    }
    url = f"https://fcm.googleapis.com/v1/projects/{credentials.project_id}/messages:send"
    answer = google.post(url, json={"message": push}, timeout=15)
    answer.raise_for_status()


send(["+15555550100", "+15555550101"], "Tomorrow we open at 9", key="notice-12", reference="notice-12")
```

The libraries of Firebase for [other languages](https://firebase.google.com/docs/cloud-messaging/send/admin-sdk) do the same.

## 4. Know the results

The answer of Google only says that it has the request. The phone cannot answer through Firebase, so use the [webhooks](api-guide.md#receive-events): the phone calls an address of your system each time that a message changes. Write a `reference` in each request, because all the events have it.

Without webhooks, look at the **API** tab of the phone. The requests of Firebase have `firebase` instead of the address of the client.

If the phone rejects a complete request, there are no events. **Settings > Connection > Firebase** shows the last one and the reason:

| Reason | Solution |
|---|---|
| Without an API key that works | Check `apiKey`. |
| It arrived more than a day late | Send it again with another `idempotencyKey`. |
| Google discarded the requests that were waiting | The phone was off for a long time, or had more than 100 requests waiting. Find out which messages have no events, and send them again. |
| A code, such as `invalid_json` | It is one of [the errors of the API](api-guide.md#errors). |

## Errors of Google

| Error | Solution |
|---|---|
| `UNREGISTERED` (404) | The phone does not receive requests now: the API or Firebase is off, or the address changed. Check it on the phone. |
| `INVALID_ARGUMENT` (400) | Check that all the fields are strings, and that they have less than 4,096 bytes together. |
| `PERMISSION_DENIED` (403), `SENDER_ID_MISMATCH` (403) | The service account and `google-services.json` must be of the same project. |
| `QUOTA_EXCEEDED` (429), `UNAVAILABLE` (503) | Wait, and repeat the request with the same `idempotencyKey`. |

## Limits

- A request can have 4,096 bytes, which is about 250 numbers with a short text. For more people, send several requests, each one with its own `idempotencyKey`.
- Google accepts 240 requests per minute for each phone, and 5,000 per hour. It does not limit the SMS: use one request with a list, not one for each person.
- You can only send. To read the messages, the SIMs or the history, use [the API](api-guide.md) in the network of the phone.
