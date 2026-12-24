# Use the API

OpenSMS turns an Android phone into an SMS gateway for your own systems. They send requests to the phone through the local network, and the phone sends the SMS with its SIM. From outside that network, they can [send through Firebase](firebase-guide.md).

[openapi.yaml](openapi.yaml) is the complete reference. You can open it in any OpenAPI viewer or generate a client from it. The phone also has it, with a summary and examples for its own address, in **API > How to use it**.

> **The API does not encrypt what it sends.** Someone else on the same network could read the messages and the API key. Use it only on a network that you trust, or through a VPN.

## Turn it on

1. Connect the phone and your system to the same network.
2. In OpenSMS, open **Settings** and turn on **Use the API**.
3. Copy the API key. The phone shows it only once.
4. Prevent Android from stopping the app, with the steps that the same screen shows for your phone.

The screen shows the address of the phone, such as `http://192.168.1.20:8080`. Reserve that address in your router, so that it does not change.

The examples use these variables:

```bash
export OPENSMS_URL="http://192.168.1.20:8080"
export OPENSMS_API_KEY="the key of the phone"
```

## Use a key for each system

In **Settings > Keys and permissions** you can create a key for each system, with a name. All of them can do the same.

- If you lose a key, or if someone else could have read it, replace it: the previous value stops working at once.
- If a system does not need the API anymore, revoke its key. The others keep working.
- The phone shows when each key was used, which one sent each operation, and in **Security log**, what changed and which addresses were blocked.

## Check the connection

It does not need the API key.

```bash
curl "$OPENSMS_URL/v1/health"
```

The answer is `{"status":"ok"}`.

## Send an SMS

```bash
curl "$OPENSMS_URL/v1/messages" \
  -H "Authorization: Bearer $OPENSMS_API_KEY" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-1024" \
  -d '{"to": "+15555550100", "message": "Your order is ready"}'
```

| Field | Meaning |
|---|---|
| `to` | The number of one person, or a list of numbers. Use `+` and the code of the country. Without them, the phone uses the country of its SIM. |
| `message` | The text. A long one uses several SMS, and the carrier charges each one. |
| `slot` | Optional. The slot of the SIM, from 0. Without it, the SIMs take turns. |
| `reference` | Optional. What your system uses to find the operation later. |
| `callbackUrl` | Optional. Where to receive the events of these messages. See [Receive events](#receive-events). |
| `scheduledAt` | Optional. When to send the messages. See [Schedule a message](#schedule-a-message). |

The phone stores the request and answers `202`:

```json
{
  "operationId": "op_019be2a0f8c07d3e9a4b5c6d7e8f9a0b",
  "status": "QUEUED",
  "total": 1,
  "accepted": 1,
  "rejected": 0,
  "createdAt": "2026-01-31T18:00:00.000Z"
}
```

**Always send an `Idempotency-Key`**, different for each request. If there is no answer, repeat the request with the same key: for 24 hours, the phone answers with the first operation and does not send anything again. That answer has the header `Idempotency-Replayed: true`.

**How many SMS a text uses.** One SMS has 160 characters, or 70 if the text has emojis or letters that are not in the basic alphabet of SMS, such as `á`, `í`, `ó` and `ú`. The letters `é`, `ñ`, `¡` and `¿` are in it. The field `segments` of each message says how many SMS it uses.

## Send to many people

Use a list in the same request:

```bash
curl "$OPENSMS_URL/v1/messages" \
  -H "Authorization: Bearer $OPENSMS_API_KEY" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: notice-12" \
  -d '{
    "to": ["+15555550100", "+15555550101", "+15555550102"],
    "message": "Tomorrow we open at 9",
    "reference": "notice-12"
  }'
```

- The phone sends the messages one by one, even if your system disconnects. It waits 10 seconds between them, for each SMS that the text uses. You can change it on the phone, in **Settings > SIMs and sending**.
- A list of 1,000 people takes almost 3 hours. Meanwhile, a request for one person does not wait.
- If a number is not valid, its message is `REJECTED` and the others are sent. If none is valid, the answer is `422`.
- A repeated number receives only one message.
- If you turn off the API, the messages wait until you turn it on.

## Schedule a message

Add `scheduledAt` to send the messages later, up to a year. Write the date with its time zone, such as `2026-01-31T12:00:00-06:00`, or in UTC, such as `2026-01-31T18:00:00Z`:

```json
{
  "to": "+15555550100",
  "message": "Your appointment is tomorrow at 9",
  "scheduledAt": "2026-01-31T18:00:00Z"
}
```

- The messages are `SCHEDULED` until their date, and then `QUEUED`. Until they are sent, you can cancel them.
- The API must be on at that time. If it is off, the messages are sent when you turn it on, even if it is much later: cancel the ones that are no longer useful.
- While nobody uses the phone, Android can delay them, up to one hour or more. To avoid it, do not let Android optimize the battery of OpenSMS: **Settings > Connection > Battery saver** opens that setting.
- A date that already passed answers `invalid_date`, so that a mistake with the time zone does not send the message at once.

## Follow an operation

```bash
curl "$OPENSMS_URL/v1/operations/op_019be2a0f8c07d3e9a4b5c6d7e8f9a0b" \
  -H "Authorization: Bearer $OPENSMS_API_KEY"
```

`stats` has how many messages have each status, and `status` summarizes them:

| `status` of the operation | Meaning |
|---|---|
| `SCHEDULED` | Its messages wait for their date. |
| `QUEUED` | No message has been sent yet. |
| `PROCESSING` | Some messages do not have a result yet. |
| `COMPLETED` | All were sent. |
| `PARTIALLY_COMPLETED` | It finished, but only some were sent, or some are not confirmed. |
| `FAILED` | None was sent. |
| `CANCELED` | It was canceled before sending any message. |

`GET /v1/operations/{id}/messages` lists its messages, and `GET /v1/messages/{id}` has the details of one of them:

| `status` of the message | Meaning | What to do |
|---|---|---|
| `SCHEDULED` | It waits for its date. | Wait. |
| `QUEUED` | The phone will send it. If `errorCode` has a value, an attempt failed and there will be another one. | Wait. |
| `PROCESSING`, `SUBMITTED` | Android has it, without a result yet. | Wait. |
| `SENT` | The network accepted it. | Nothing. It changes to `DELIVERED` only if the carrier reports it. |
| `DELIVERED` | The other phone has it. | Nothing. |
| `UNDELIVERED` | The network could not deliver it. | Check the number, and retry it. |
| `FAILED` | It was not sent. `errorCode` says why. | Solve the reason, and retry it. |
| `UNKNOWN` | The phone could not know the result. It could have arrived. | Decide whether to send another message. |
| `REJECTED` | The number is not valid or is not allowed. | Correct the number. |
| `CANCELED` | It was canceled before it was sent. | Nothing. |

Android does not say that the SIM has no credit. The messages usually end as `FAILED` with `unspecified`, but some carriers accept them and never deliver them. After 3 failures in a row, OpenSMS stops using that SIM and shows a notification. Check the credit, and touch **Use it again** on the phone. The messages that failed are not sent again by themselves: retry them.

The phone shows the same in the **API** tab: the totals, the operations, the messages, and the events and errors. It keeps them for 30 days, which you can change in **Settings > Keep the activity**.

## Receive events

Your system can find out what happens to each message without asking. The phone calls an address of your system, which is a webhook.

1. In **Settings > Notices to your systems**, touch **Add a webhook** and write the address of your system.
2. Choose which notices it receives, and whether it is for all the messages or only for the requests that ask for it.
3. Copy the secret. The phone shows it only once.

The address must use `https://` with a valid certificate. In your local network, or in a VPN that you allowed, it can also use `http://`. Only the phone can add addresses, so that nobody with an API key can send your data to another place.

| Event | When |
|---|---|
| `message.submitted` | Android has the message. |
| `message.sent` | The network accepted it. |
| `message.delivered` | The other phone has it. |
| `message.undelivered` | The network could not deliver it. |
| `message.failed` | It was not sent, or the result is unknown. |
| `message.rejected` | The number is not valid or is not allowed. |
| `message.canceled` | It was canceled before it was sent. |
| `operation.completed` | All the messages of a request have a result. It has the totals in `stats`. |

```json
{
  "event": "message.delivered",
  "eventId": "evt_019be2a14b6a7c1f8d2e3f4a5b6c7d8e",
  "operationId": "op_019be2a0f8c07d3e9a4b5c6d7e8f9a0b",
  "messageId": "msg_019be2a0f8c17a5b9c8d7e6f5a4b3c2d",
  "to": "+15555550100",
  "slot": 0,
  "status": "DELIVERED",
  "errorCode": null,
  "reference": "order-1024",
  "timestamp": "2026-01-31T18:00:08.000Z"
}
```

- Answer with a status from `200` to `299` in less than 10 seconds, and do the slow work later.
- If your system does not answer, the phone tries again for 24 hours. In **Webhooks > See the notices**, the phone shows what each system received in the last 7 days.
- An event can arrive more than once: ignore an `eventId` that you already have. They can also arrive in another order: `timestamp` says when each one happened.
- The events never have the text of the message.

### Choose the address in each request

Send `callbackUrl` to receive the events of one request in its own address. It must be one of the addresses of the phone, or something inside it. For example, with the webhook `https://example.com/sms`:

```json
{
  "to": "+15555550100",
  "message": "Your order is ready",
  "callbackUrl": "https://example.com/sms/orders?id=1024"
}
```

That webhook receives these events there, and not also in its own address. If the address is not in the phone, the answer is `422` with `callback_not_allowed`.

### Check that an event comes from your phone

Anyone who knows your address could send false events. The phone signs each one as [Standard Webhooks](https://www.standardwebhooks.com) says, which has libraries for many languages. This example in Python does not need any:

```python
import base64
import hashlib
import hmac
import time


def is_valid(secret, headers, body):
    """`body` is what arrived, in bytes, before reading it as JSON."""
    sent = headers["webhook-timestamp"]
    if abs(time.time() - int(sent)) > 300:
        return False
    key = base64.b64decode(secret.removeprefix("whsec_"))
    content = f"{headers['webhook-id']}.{sent}.".encode() + body
    expected = "v1," + base64.b64encode(hmac.new(key, content, hashlib.sha256).digest()).decode()
    return hmac.compare_digest(expected, headers["webhook-signature"])
```

If the secret leaks, touch **New secret** on the phone and change it in your system.

## SIMs

With two SIMs, the messages take turns between them, so a list takes half the time and uses the credit of both. To use only one, turn off the other in **Settings > SIMs and sending**, or send `slot` in the request.

`GET /v1/sims` answers with the SIMs of the phone:

```json
{
  "sims": [
    {"slot": 0, "name": "Work", "operator": "Carrier", "status": "AVAILABLE", "enabled": true}
  ]
}
```

| Status | Meaning |
|---|---|
| `AVAILABLE` | It can send. |
| `NO_SERVICE` | It has no signal, or the phone is in airplane mode. |
| `PAUSED` | Its last 3 messages failed. Check its credit and continue on the phone. |
| `ABSENT` | It is not in the phone anymore. |

- If a request asks for a SIM that is `ABSENT` or that you turned off, the answer is `422`.
- If the SIM is there but cannot send now, the message waits for it. Another SIM never replaces it.
- If no SIM can send, the messages wait 24 hours, and then they are `FAILED` with `sim_unavailable`. You can change it on the phone, from 1 hour to 7 days.

## Cancel and retry

| Request | What it does |
|---|---|
| `POST /v1/operations/{id}/cancel` | Cancels the messages that were not sent. |
| `POST /v1/messages/{id}/cancel` | Cancels one message, if it was not sent. |
| `POST /v1/messages/{id}/retry` | Sends again a message that is `FAILED` or `UNDELIVERED`. |

They do not need a body. If it is not possible, the answer is `409`.

The phone also tries again by itself when there is no signal, up to 5 times. You can change it in **Settings > SIMs and sending**.

## Find messages and operations

`GET /v1/messages` reads the messages of all the operations:

```bash
curl --get "$OPENSMS_URL/v1/messages" \
  -H "Authorization: Bearer $OPENSMS_API_KEY" \
  --data-urlencode "status=FAILED" \
  --data-urlencode "sentSince=2026-01-31T00:00:00Z"
```

| Parameter | Where | Meaning |
|---|---|---|
| `status`, `to`, `slot` | Messages | One status, one number or one SIM. |
| `sentSince`, `sentBefore` | Messages | Sent from this date, and before this date. |
| `operationId` | Messages | Only one operation. |
| `reference` | Messages and operations | The one of the request. |
| `since`, `before` | Operations | Received from this date, and before this date. |
| `limit` | All the lists | From 1 to 100 elements in each page. The default is 50. |
| `cursor` | All the lists | The `nextCursor` of the previous page. |

The lists go from the newest request to the oldest. If `pagination.nextCursor` is not `null`, there are more: repeat the request with the same filters and that `cursor`.

`GET /v1/status` has the version of the app, when the API started, and the totals.

## Read all the SMS of the phone

By default, a system can only read the messages that were sent through the API. To read all the SMS, turn on **Read all your SMS** in **Settings > Keys and permissions**. Only the phone can change it.

> Any system with an API key will be able to read private conversations and verification codes. Turn it on only if you need it.

`GET /v1/conversations` lists the conversations, and `GET /v1/conversations/{id}/messages` reads one of them, with the filters `direction` (`incoming` or `outgoing`), `status`, `since` and `before`. The groups and the MMS are not included.

## How much you can send

OpenSMS has no limit of messages, so protect the API keys: anyone who has one can spend all the balance of your SIM.

Carriers can block a line that sends the same text to many people, and many countries require the consent of each person. Keep the pause between the messages of a list, and check your balance before a long one. On Android 10 to 12, the phone can also ask you for confirmation if an app sends more than 30 SMS in one minute.

The API never sends to emergency numbers. Short codes and premium numbers need your permission, on the phone.

An address can send 300 requests in one minute. It does not limit the SMS: use one request with the complete list, not one for each person.

## Errors

They have the format of [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457). Use `code`, because `title` can change:

```json
{
  "type": "urn:opensms:problem:invalid_recipient",
  "title": "\"to\" is not a valid number. Use the E.164 format, such as +15555550100",
  "status": 422,
  "code": "invalid_recipient"
}
```

| Status | `code` | Solution |
|---|---|---|
| 400 | `invalid_json`, `invalid_idempotency_key`, `invalid_parameter` | Correct the request. |
| 401 | `unauthorized` | Check the API key. After 10 wrong ones, the phone blocks the address for 15 minutes. |
| 403 | `host_not_allowed` | Use the address and the port that the phone shows, not a name. |
| 403 | `address_not_allowed` | Connect from the same network. To use a VPN, allow it on the phone. |
| 403 | `history_not_allowed` | Allow reading the history on the phone. |
| 404 | `message_not_found`, `operation_not_found`, `conversation_not_found` | It does not exist, or the phone does not keep it anymore. |
| 409 | `not_cancelable`, `not_retryable` | Read the message again: its status changed. |
| 413 | `request_too_large` | Divide the list. A request can have 1 MiB, about 60,000 numbers. |
| 422 | `invalid_recipient`, `invalid_message`, `message_too_long` and others | Correct the request. |
| 422 | `invalid_date` | Use a date of the next 12 months, with its time zone. Check the clock of the phone. |
| 422 | `callback_not_allowed` | Add the address to the webhooks of the phone. |
| 429 | `too_many_requests`, `too_many_failed_attempts` | Wait for the seconds of `Retry-After`. |
| 503 | `phone_not_ready` | Repeat the request with the same key. OpenSMS must be the default messaging app. |

If there is no answer, check that the phone is on, in the same network, and that its address did not change. Some Wi-Fi networks for guests do not let the devices see each other.

## Example in Python

It sends a message to several people, repeats the request if there is no answer, and waits for the results. It only needs Python.

```python
import json
import os
import time
import urllib.error
import urllib.request

URL = os.environ["OPENSMS_URL"]
API_KEY = os.environ["OPENSMS_API_KEY"]


def call(method, path, body=None, key=None):
    headers = {"Authorization": f"Bearer {API_KEY}"}
    if body is not None:
        headers["Content-Type"] = "application/json"
        headers["Idempotency-Key"] = key
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(URL + path, data, headers, method=method)
    while True:
        try:
            with urllib.request.urlopen(request, timeout=15) as answer:
                return json.load(answer)
        except urllib.error.HTTPError as error:
            if error.code not in (429, 503):
                raise RuntimeError(json.load(error)["code"]) from error
            time.sleep(int(error.headers.get("Retry-After", 5)))
        except OSError:
            # The same key makes it safe to repeat the request.
            time.sleep(5)


people = ["+15555550100", "+15555550101"]
receipt = call("POST", "/v1/messages", {"to": people, "message": "Tomorrow we open at 9"}, key="notice-12")
path = f"/v1/operations/{receipt['operationId']}"
operation = call("GET", path)
while operation["status"] in ("QUEUED", "PROCESSING"):
    time.sleep(5)
    operation = call("GET", path)
print(operation["status"], operation["stats"])
for message in call("GET", path + "/messages")["messages"]:
    print(message["to"], message["status"])
```
