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

These examples send the same request: [curl](#curl), [Python](#python), [JavaScript](#javascript-nodejs), [PHP](#php), [C#](#c-net), [Go](#go) and [Rust](#rust). All of them need the private key of the service account in `service-account.json`, and two variables:

```bash
export OPENSMS_FID='the address of the phone'
export OPENSMS_API_KEY='the API key of the phone'
```

Write a different `idempotencyKey` for each request. If there is an error, repeat the request with the same one.

### curl

It is useful to try it by hand. Ask Google for a permission with [`gcloud`](https://cloud.google.com/sdk/docs/install):

```bash
gcloud auth activate-service-account --key-file=service-account.json
export ACCESS_TOKEN=$(gcloud auth print-access-token)
export PROJECT_ID='the project_id of service-account.json'
```

`gcloud` keeps using this account until you choose another one with `gcloud config set account`.

Then, send the request:

```bash
curl --fail-with-body --max-time 15 \
  "https://fcm.googleapis.com/v1/projects/$PROJECT_ID/messages:send" \
  --header "Authorization: Bearer $ACCESS_TOKEN" \
  --header "Content-Type: application/json" \
  --data @- <<END
{
  "message": {
    "fid": "$OPENSMS_FID",
    "data": {
      "request": "{\"to\":[\"+15555550100\",\"+15555550101\"],\"message\":\"Tomorrow we open at 9\",\"reference\":\"notice-12\"}",
      "apiKey": "$OPENSMS_API_KEY",
      "idempotencyKey": "notice-12"
    },
    "android": { "priority": "high", "ttl": "3600s" }
  }
}
END
```

`request` is a JSON inside a string, so each of its quotes needs a `\`. The permission works for one hour. In a system that works alone, use one of the other languages, which ask for it when they need it.

### Python

It needs `pip install google-auth requests`.

```python
import json
import os

from google.auth.transport.requests import AuthorizedSession
from google.oauth2 import service_account

# 1. The permission of Google
account = service_account.Credentials.from_service_account_file(
    "service-account.json",
    scopes=["https://www.googleapis.com/auth/firebase.messaging"],
)
google = AuthorizedSession(account)

# 2. What the phone has to send
request = {
    "to": ["+15555550100", "+15555550101"],
    "message": "Tomorrow we open at 9",
    "reference": "notice-12",
}

# 3. The message of Firebase that takes it to the phone
message = {
    "fid": os.environ["OPENSMS_FID"],
    "data": {
        "request": json.dumps(request, ensure_ascii=False),
        "apiKey": os.environ["OPENSMS_API_KEY"],
        "idempotencyKey": "notice-12",
    },
    "android": {"priority": "high", "ttl": "3600s"},
}
url = f"https://fcm.googleapis.com/v1/projects/{account.project_id}/messages:send"
answer = google.post(url, json={"message": message}, timeout=15)
answer.raise_for_status()
```

### JavaScript (Node.js)

It needs Node.js 22 or later and `npm install google-auth-library`. Save it as `send.mjs`.

```javascript
import { readFileSync } from "node:fs";
import { JWT } from "google-auth-library";

// 1. The permission of Google
const account = JSON.parse(readFileSync("service-account.json", "utf8"));
const google = new JWT({
  email: account.client_email,
  key: account.private_key,
  scopes: ["https://www.googleapis.com/auth/firebase.messaging"],
});
const { token } = await google.getAccessToken();

// 2. What the phone has to send
const request = {
  to: ["+15555550100", "+15555550101"],
  message: "Tomorrow we open at 9",
  reference: "notice-12",
};

// 3. The message of Firebase that takes it to the phone
const message = {
  fid: process.env.OPENSMS_FID,
  data: {
    request: JSON.stringify(request),
    apiKey: process.env.OPENSMS_API_KEY,
    idempotencyKey: "notice-12",
  },
  android: { priority: "high", ttl: "3600s" },
};
const answer = await fetch(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`, {
  method: "POST",
  headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
  body: JSON.stringify({ message }),
  signal: AbortSignal.timeout(15000),
});
if (!answer.ok) throw new Error(await answer.text());
```

### PHP

It needs PHP 8.1 or later and `composer require google/auth`.

```php
<?php

require 'vendor/autoload.php';

use Google\Auth\Credentials\ServiceAccountCredentials;
use GuzzleHttp\Client;

// 1. The permission of Google
$account = new ServiceAccountCredentials('https://www.googleapis.com/auth/firebase.messaging', 'service-account.json');
$token = $account->fetchAuthToken()['access_token'];

// 2. What the phone has to send
$request = [
    'to' => ['+15555550100', '+15555550101'],
    'message' => 'Tomorrow we open at 9',
    'reference' => 'notice-12',
];

// 3. The message of Firebase that takes it to the phone
$message = [
    'fid' => getenv('OPENSMS_FID'),
    'data' => [
        'request' => json_encode($request, JSON_UNESCAPED_UNICODE),
        'apiKey' => getenv('OPENSMS_API_KEY'),
        'idempotencyKey' => 'notice-12',
    ],
    'android' => ['priority' => 'high', 'ttl' => '3600s'],
];
$url = "https://fcm.googleapis.com/v1/projects/{$account->getProjectId()}/messages:send";
$client = new Client();
$client->post($url, [
    'headers' => ['Authorization' => "Bearer $token"],
    'json' => ['message' => $message],
    'timeout' => 15,
]);
```

### C# (.NET)

It needs .NET 8 or later and `dotnet add package Google.Apis.Auth`.

```csharp
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Encodings.Web;
using System.Text.Json;
using Google.Apis.Auth.OAuth2;

// 1. The permission of Google
var account = CredentialFactory.FromFile<ServiceAccountCredential>("service-account.json");
ITokenAccess google = account.ToGoogleCredential().CreateScoped("https://www.googleapis.com/auth/firebase.messaging");
var token = await google.GetAccessTokenForRequestAsync();

// 2. What the phone has to send
var request = new
{
    to = new[] { "+15555550100", "+15555550101" },
    message = "Tomorrow we open at 9",
    reference = "notice-12",
};

// 3. The message of Firebase that takes it to the phone
// Without this option, the + of each number uses 6 bytes instead of 1.
var compact = new JsonSerializerOptions { Encoder = JavaScriptEncoder.UnsafeRelaxedJsonEscaping };
var message = new
{
    fid = Environment.GetEnvironmentVariable("OPENSMS_FID"),
    data = new
    {
        request = JsonSerializer.Serialize(request, compact),
        apiKey = Environment.GetEnvironmentVariable("OPENSMS_API_KEY"),
        idempotencyKey = "notice-12",
    },
    android = new { priority = "high", ttl = "3600s" },
};
using var http = new HttpClient { Timeout = TimeSpan.FromSeconds(15) };
http.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", token);
var url = $"https://fcm.googleapis.com/v1/projects/{account.ProjectId}/messages:send";
using var answer = await http.PostAsJsonAsync(url, new { message });
answer.EnsureSuccessStatusCode();
```

### Go

It needs `go get golang.org/x/oauth2/google`.

```go
package main

import (
	"bytes"
	"context"
	"encoding/json"
	"log"
	"net/http"
	"os"
	"time"

	"golang.org/x/oauth2"
	"golang.org/x/oauth2/google"
)

func check(err error) {
	if err != nil {
		log.Fatal(err)
	}
}

func main() {
	// 1. The permission of Google
	file, err := os.ReadFile("service-account.json")
	check(err)
	ctx := context.Background()
	scope := "https://www.googleapis.com/auth/firebase.messaging"
	account, err := google.CredentialsFromJSONWithType(ctx, file, google.ServiceAccount, scope)
	check(err)
	client := oauth2.NewClient(ctx, account.TokenSource)
	client.Timeout = 15 * time.Second

	// 2. What the phone has to send
	request, err := json.Marshal(map[string]any{
		"to":        []string{"+15555550100", "+15555550101"},
		"message":   "Tomorrow we open at 9",
		"reference": "notice-12",
	})
	check(err)

	// 3. The message of Firebase that takes it to the phone
	body, err := json.Marshal(map[string]any{
		"message": map[string]any{
			"fid": os.Getenv("OPENSMS_FID"),
			"data": map[string]string{
				"request":        string(request),
				"apiKey":         os.Getenv("OPENSMS_API_KEY"),
				"idempotencyKey": "notice-12",
			},
			"android": map[string]string{"priority": "high", "ttl": "3600s"},
		},
	})
	check(err)
	url := "https://fcm.googleapis.com/v1/projects/" + account.ProjectID + "/messages:send"
	answer, err := client.Post(url, "application/json", bytes.NewReader(body))
	check(err)
	defer answer.Body.Close()
	if answer.StatusCode != http.StatusOK {
		log.Fatal(answer.Status)
	}
}
```

### Rust

It needs these packages:

```bash
cargo add gcp_auth serde_json
cargo add reqwest --features json
cargo add tokio --features full
```

```rust
use std::{env, error::Error, time::Duration};

use gcp_auth::{CustomServiceAccount, TokenProvider};
use serde_json::json;

#[tokio::main]
async fn main() -> Result<(), Box<dyn Error>> {
    // 1. The permission of Google
    let account = CustomServiceAccount::from_file("service-account.json")?;
    let scope = "https://www.googleapis.com/auth/firebase.messaging";
    let token = account.token(&[scope]).await?;

    // 2. What the phone has to send
    let request = json!({
        "to": ["+15555550100", "+15555550101"],
        "message": "Tomorrow we open at 9",
        "reference": "notice-12",
    });

    // 3. The message of Firebase that takes it to the phone
    let message = json!({
        "fid": env::var("OPENSMS_FID")?,
        "data": {
            "request": request.to_string(),
            "apiKey": env::var("OPENSMS_API_KEY")?,
            "idempotencyKey": "notice-12",
        },
        "android": { "priority": "high", "ttl": "3600s" },
    });
    let project = account.project_id().ok_or("The file has no project_id")?;
    let url = format!("https://fcm.googleapis.com/v1/projects/{project}/messages:send");
    reqwest::Client::new()
        .post(url)
        .bearer_auth(token.as_str())
        .timeout(Duration::from_secs(15))
        .json(&json!({ "message": message }))
        .send()
        .await?
        .error_for_status()?;
    Ok(())
}
```

If you already use the libraries of Firebase, [they can send it too](https://firebase.google.com/docs/cloud-messaging/send/admin-sdk).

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
