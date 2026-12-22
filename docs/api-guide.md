# Use the API

OpenSMS turns an Android phone into an SMS gateway for your own systems. They send requests to the phone through the local network, and the phone sends the SMS with its SIM.

[openapi.yaml](openapi.yaml) is the complete reference. You can open it in any OpenAPI viewer or generate a client from it.

> **The API does not encrypt what it sends.** Someone else on the same network could read the messages and the token. Use it only on a network that you trust, or through a VPN.

## Turn it on

1. Connect the phone and your system to the same network.
2. In OpenSMS, open **Settings > Local network API** and turn it on.
3. Copy the token. The phone shows it only once. If you lose it, or if someone else could have read it, create another one: the previous one stops working.
4. Prevent Android from stopping the app, with the steps that the same screen shows for your phone.

The screen shows the address of the phone, such as `http://192.168.1.20:8080`. Reserve that address in your router, so that it does not change.

The examples use these variables:

```bash
export OPENSMS_URL="http://192.168.1.20:8080"
export OPENSMS_TOKEN="the token of the phone"
```

## Check the connection

It does not need the token.

```bash
curl "$OPENSMS_URL/v1/health"
```

The answer is `{"status":"ok"}`.

## Send an SMS

```bash
curl "$OPENSMS_URL/v1/messages" \
  -H "Authorization: Bearer $OPENSMS_TOKEN" \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-1024" \
  -d '{"to": "+15555550100", "text": "Your order is ready"}'
```

| Field | Meaning |
|---|---|
| `to` | The number of one person, with `+` and the code of the country. |
| `text` | The text. A long one uses several SMS, and the carrier charges each one. |
| `sim` | Optional. The slot of the SIM, from 1. `GET /v1/sims` lists them. |

The phone answers `202` and sends the message as soon as possible:

```json
{
  "id": "0f8b3c1e-6a53-4f0e-9d0b-2f1f6f0f7f11",
  "conversation": "12",
  "direction": "outgoing",
  "status": "sending",
  "from": null,
  "to": "+15555550100",
  "text": "Your order is ready",
  "sim": 1,
  "parts": 1,
  "failure": null,
  "acceptedAt": "2026-01-31T18:00:00.000Z",
  "updatedAt": "2026-01-31T18:00:00.000Z"
}
```

**Always send an `Idempotency-Key`**, different for each message. If there is no answer, repeat the request with the same key: for 24 hours, the phone answers `200` with the first message and does not send it again.

**How many SMS a text uses.** One SMS has 160 characters, or 70 if the text has emojis or letters that are not in the basic alphabet of SMS, such as `á`, `í`, `ó` and `ú`. The letters `é`, `ñ`, `¡` and `¿` are in it. The field `parts` says how many SMS the message uses.

## Know the status of a message

Use the `id` of the answer:

```bash
curl "$OPENSMS_URL/v1/messages/0f8b3c1e-6a53-4f0e-9d0b-2f1f6f0f7f11" \
  -H "Authorization: Bearer $OPENSMS_TOKEN"
```

| `status` | Meaning | What to do |
|---|---|---|
| `queued` | The phone will send it. If `failure` has a value, an attempt failed and there will be another one. | Wait. |
| `sending` | Android has it, without a result yet. | Wait. |
| `sent` | The network accepted it. | Nothing. It changes to `delivered` only if the carrier reports it. |
| `delivered` | The other phone has it. | Nothing. |
| `failed` | It was not sent. `failure` says why. | Solve the reason and send another message. |
| `unknown` | The phone could not know the result. It could have arrived. | Decide whether to send it again. |

Android does not say that the SIM has no credit. The messages usually end as `failed` with `unspecified`, but some carriers accept them and never deliver them. If several messages in a row fail, stop and check the credit.

The screen **Activity** of the phone shows the status of every message of the API, without the text or the number.

## Read the history

By default, a system can only read the messages that were sent through the API. To read all the SMS of the phone, turn on **Allow reading all your SMS** in the screen of the API. Only the phone can change it.

> Any system with the token will be able to read private conversations and verification codes. Turn it on only if you need it.

```bash
curl --get "$OPENSMS_URL/v1/messages" \
  -H "Authorization: Bearer $OPENSMS_TOKEN" \
  --data-urlencode "direction=outgoing" \
  --data-urlencode "status=failed" \
  --data-urlencode "since=2026-01-31T00:00:00Z"
```

| Parameter | Meaning |
|---|---|
| `direction` | `incoming` or `outgoing`. |
| `status` | One status of the outgoing messages. |
| `number` | Only the messages with this number. |
| `since`, `before` | From this date, and before this date. |
| `limit` | From 1 to 100 messages in each page. The default is 50. |
| `cursor` | The `nextCursor` of the previous page. |

The messages go from the newest to the oldest. If `nextCursor` is not `null`, there are more: repeat the request with the same filters and that `cursor`.

`GET /v1/conversations` lists the conversations, and `GET /v1/conversations/{id}/messages` reads one of them. The groups and the MMS are not included.

## Limits

They protect your credit if someone gets the token. You can change them in **Sending limits**, on the phone.

| Limit | Default |
|---|---|
| Each SIM, in 30 minutes | 25 SMS |
| Each SIM, in 24 hours | 200 SMS |
| Each person, in 10 minutes | 5 SMS |

When a message does not fit, the answer is `429` and the header `Retry-After` says how many seconds to wait. The messages that you write on the phone also count for their SIM.

The API is not for bulk messages. Carriers can block a line that sends the same text to many people, and many countries require the consent of each person.

The API never sends to emergency numbers. Short codes and premium numbers need your permission, on the phone.

## Errors

They have the format of [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457). Use `code`, because `title` can change:

```json
{
  "type": "urn:opensms:problem:invalid_recipient",
  "title": "\"to\" must be a number in the E.164 format, such as +15555550100",
  "status": 422,
  "code": "invalid_recipient"
}
```

| Status | `code` | Solution |
|---|---|---|
| 400 | `invalid_json`, `invalid_idempotency_key`, `invalid_parameter` | Correct the request. |
| 401 | `unauthorized` | Check the token. After 10 wrong ones, the phone blocks the address for 15 minutes. |
| 403 | `host_not_allowed` | Use the address and the port that the phone shows, not a name. |
| 403 | `address_not_allowed` | Connect from the same network. To use a VPN, allow it on the phone. |
| 403 | `history_not_allowed` | Allow reading the history on the phone. |
| 404 | `message_not_found`, `conversation_not_found` | It does not exist, or it was deleted. |
| 409 | `message_deleted` | The message of this key was deleted from the phone. Use another key to send it again. |
| 422 | `invalid_recipient`, `invalid_text`, `text_too_long` and others | Correct the message. |
| 429 | `sending_limit_reached`, `too_many_failed_attempts` | Wait for the seconds of `Retry-After`. |
| 503 | `phone_not_ready` | Repeat the request with the same key. OpenSMS must be the default messaging app. |

If there is no answer, check that the phone is on, in the same network, and that its address did not change. Some Wi-Fi networks for guests do not let the devices see each other.

## Example in Python

It sends a message, repeats the request if there is no answer, and waits for the result. It only needs Python.

```python
import json
import os
import time
import urllib.error
import urllib.request

URL = os.environ["OPENSMS_URL"]
TOKEN = os.environ["OPENSMS_TOKEN"]


def call(method, path, body=None, key=None):
    headers = {"Authorization": f"Bearer {TOKEN}"}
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


message = call("POST", "/v1/messages", {"to": "+15555550100", "text": "Your order is ready"}, key="order-1024")
while message["status"] in ("queued", "sending"):
    time.sleep(2)
    message = call("GET", f"/v1/messages/{message['id']}")
print(message["status"], message["failure"])
```
