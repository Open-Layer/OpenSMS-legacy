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

These examples send the same request in several languages: [Python](#python), [JavaScript](#javascript-nodejs), [PHP](#php), [C#](#c-net), [Go](#go), [Rust](#rust) and [curl](#curl). They read the private key of the service account from `service-account.json`, and these two variables:

```bash
export OPENSMS_FID='the address of the phone'
export OPENSMS_API_KEY='the API key of the phone'
```

In all of them, `key` is the `idempotencyKey`. Use a different one for each request, and repeat the request with the same one if there is an error.

### Python

It needs `pip install google-auth requests`.

```python
import json
import os

from google.auth.transport.requests import AuthorizedSession
from google.oauth2 import service_account

SCOPE = "https://www.googleapis.com/auth/firebase.messaging"
credentials = service_account.Credentials.from_service_account_file("service-account.json", scopes=[SCOPE])
google = AuthorizedSession(credentials)


def send(to, message, key, **options):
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

### JavaScript (Node.js)

It needs Node.js 22 or later and `npm install google-auth-library`. Save it as `send.mjs`.

```javascript
import { readFileSync } from "node:fs";
import { JWT } from "google-auth-library";

const account = JSON.parse(readFileSync("service-account.json", "utf8"));
const google = new JWT({
  email: account.client_email,
  key: account.private_key,
  scopes: ["https://www.googleapis.com/auth/firebase.messaging"],
});

async function send(to, message, key, options = {}) {
  const push = {
    fid: process.env.OPENSMS_FID,
    data: {
      request: JSON.stringify({ to, message, ...options }),
      apiKey: process.env.OPENSMS_API_KEY,
      idempotencyKey: key,
    },
    android: { priority: "high", ttl: "3600s" },
  };
  const { token } = await google.getAccessToken();
  const answer = await fetch(`https://fcm.googleapis.com/v1/projects/${account.project_id}/messages:send`, {
    method: "POST",
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
    body: JSON.stringify({ message: push }),
    signal: AbortSignal.timeout(15000),
  });
  if (!answer.ok) throw new Error(`${answer.status}: ${await answer.text()}`);
}

await send(["+15555550100", "+15555550101"], "Tomorrow we open at 9", "notice-12", { reference: "notice-12" });
```

### PHP

It needs PHP 8.1 or later and `composer require google/auth`.

```php
<?php

require 'vendor/autoload.php';

use Google\Auth\Cache\MemoryCacheItemPool;
use Google\Auth\Credentials\ServiceAccountCredentials;
use Google\Auth\FetchAuthTokenCache;
use Google\Auth\Middleware\AuthTokenMiddleware;
use GuzzleHttp\Client;
use GuzzleHttp\HandlerStack;

$account = new ServiceAccountCredentials('https://www.googleapis.com/auth/firebase.messaging', 'service-account.json');
$stack = HandlerStack::create();
$stack->push(new AuthTokenMiddleware(new FetchAuthTokenCache($account, null, new MemoryCacheItemPool())));
$google = new Client(['handler' => $stack, 'auth' => 'google_auth', 'timeout' => 15]);

function send(array $to, string $message, string $key, array $options = []): void
{
    global $account, $google;

    $push = [
        'fid' => getenv('OPENSMS_FID'),
        'data' => [
            'request' => json_encode(['to' => $to, 'message' => $message] + $options, JSON_UNESCAPED_UNICODE | JSON_THROW_ON_ERROR),
            'apiKey' => getenv('OPENSMS_API_KEY'),
            'idempotencyKey' => $key,
        ],
        'android' => ['priority' => 'high', 'ttl' => '3600s'],
    ];
    $url = "https://fcm.googleapis.com/v1/projects/{$account->getProjectId()}/messages:send";
    $google->post($url, ['json' => ['message' => $push]]);
}

send(['+15555550100', '+15555550101'], 'Tomorrow we open at 9', 'notice-12', ['reference' => 'notice-12']);
```

### C# (.NET)

It needs .NET 8 or later and `dotnet add package Google.Apis.Auth`.

```csharp
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Encodings.Web;
using System.Text.Json;
using Google.Apis.Auth.OAuth2;

var account = CredentialFactory.FromFile<ServiceAccountCredential>("service-account.json");
ITokenAccess google = account.ToGoogleCredential().CreateScoped("https://www.googleapis.com/auth/firebase.messaging");
using var http = new HttpClient { Timeout = TimeSpan.FromSeconds(15) };

// Without it, the + of each number uses 6 bytes of the request instead of 1.
var compact = new JsonSerializerOptions { Encoder = JavaScriptEncoder.UnsafeRelaxedJsonEscaping };

await Send(
    new { to = new[] { "+15555550100", "+15555550101" }, message = "Tomorrow we open at 9", reference = "notice-12" },
    key: "notice-12");

async Task Send(object request, string key)
{
    var push = new
    {
        fid = Environment.GetEnvironmentVariable("OPENSMS_FID"),
        data = new
        {
            request = JsonSerializer.Serialize(request, compact),
            apiKey = Environment.GetEnvironmentVariable("OPENSMS_API_KEY"),
            idempotencyKey = key,
        },
        android = new { priority = "high", ttl = "3600s" },
    };
    var url = $"https://fcm.googleapis.com/v1/projects/{account.ProjectId}/messages:send";
    using var call = new HttpRequestMessage(HttpMethod.Post, url) { Content = JsonContent.Create(new { message = push }) };
    call.Headers.Authorization = new AuthenticationHeaderValue("Bearer", await google.GetAccessTokenForRequestAsync());
    using var answer = await http.SendAsync(call);
    answer.EnsureSuccessStatusCode();
}
```

### Go

It needs `go get golang.org/x/oauth2/google`.

```go
package main

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"io"
	"log"
	"net/http"
	"os"
	"time"

	"golang.org/x/oauth2"
	"golang.org/x/oauth2/google"
)

type Request struct {
	To        []string `json:"to"`
	Message   string   `json:"message"`
	Reference string   `json:"reference,omitempty"`
}

func send(client *http.Client, project string, request Request, key string) error {
	text, err := json.Marshal(request)
	if err != nil {
		return err
	}
	push := map[string]any{
		"fid": os.Getenv("OPENSMS_FID"),
		"data": map[string]string{
			"request":        string(text),
			"apiKey":         os.Getenv("OPENSMS_API_KEY"),
			"idempotencyKey": key,
		},
		"android": map[string]string{"priority": "high", "ttl": "3600s"},
	}
	body, err := json.Marshal(map[string]any{"message": push})
	if err != nil {
		return err
	}
	url := fmt.Sprintf("https://fcm.googleapis.com/v1/projects/%s/messages:send", project)
	answer, err := client.Post(url, "application/json", bytes.NewReader(body))
	if err != nil {
		return err
	}
	defer answer.Body.Close()
	if answer.StatusCode != http.StatusOK {
		reason, _ := io.ReadAll(answer.Body)
		return fmt.Errorf("%s: %s", answer.Status, reason)
	}
	return nil
}

func main() {
	file, err := os.ReadFile("service-account.json")
	if err != nil {
		log.Fatal(err)
	}
	ctx := context.Background()
	scope := "https://www.googleapis.com/auth/firebase.messaging"
	account, err := google.CredentialsFromJSONWithType(ctx, file, google.ServiceAccount, scope)
	if err != nil {
		log.Fatal(err)
	}
	client := oauth2.NewClient(ctx, account.TokenSource)
	client.Timeout = 15 * time.Second

	request := Request{
		To:        []string{"+15555550100", "+15555550101"},
		Message:   "Tomorrow we open at 9",
		Reference: "notice-12",
	}
	if err := send(client, account.ProjectID, request, "notice-12"); err != nil {
		log.Fatal(err)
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
use reqwest::Client;
use serde_json::{json, Value};

const SCOPE: &str = "https://www.googleapis.com/auth/firebase.messaging";

async fn send(
    account: &CustomServiceAccount,
    http: &Client,
    request: Value,
    key: &str,
) -> Result<(), Box<dyn Error>> {
    let project = account.project_id().ok_or("The file has no project_id")?;
    let token = account.token(&[SCOPE]).await?;
    let push = json!({
        "fid": env::var("OPENSMS_FID")?,
        "data": {
            "request": request.to_string(),
            "apiKey": env::var("OPENSMS_API_KEY")?,
            "idempotencyKey": key,
        },
        "android": { "priority": "high", "ttl": "3600s" },
    });
    http.post(format!("https://fcm.googleapis.com/v1/projects/{project}/messages:send"))
        .bearer_auth(token.as_str())
        .json(&json!({ "message": push }))
        .send()
        .await?
        .error_for_status()?;
    Ok(())
}

#[tokio::main]
async fn main() -> Result<(), Box<dyn Error>> {
    let account = CustomServiceAccount::from_file("service-account.json")?;
    let http = Client::builder().timeout(Duration::from_secs(15)).build()?;
    let request = json!({
        "to": ["+15555550100", "+15555550101"],
        "message": "Tomorrow we open at 9",
        "reference": "notice-12",
    });
    send(&account, &http, request, "notice-12").await
}
```

### curl

`curl` cannot sign the request for the permission of Google, so this Bash script also needs `openssl` and [`jq`](https://jqlang.org). The keys, the numbers and the text never go in the arguments of a command, because the other users of the computer could see them there.

```bash
#!/usr/bin/env bash
set -euo pipefail

account=service-account.json
base64url() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }

# Asks Google for a permission, which works for one hour.
claims=$(jq -c '{iss: .client_email, scope: "https://www.googleapis.com/auth/firebase.messaging",
  aud: .token_uri, iat: (now | floor), exp: ((now | floor) + 3600)}' "$account")
unsigned=$(printf '{"alg":"RS256","typ":"JWT"}' | base64url).$(printf '%s' "$claims" | base64url)
signature=$(printf '%s' "$unsigned" | openssl dgst -sha256 -sign <(jq -r .private_key "$account") | base64url)
token=$(printf 'grant_type=urn:ietf:params:oauth:grant-type:jwt-bearer&assertion=%s.%s' "$unsigned" "$signature" |
  curl --silent --show-error --fail --max-time 15 --data @- "$(jq -r .token_uri "$account")" |
  jq -r .access_token)

send() {
  to=$1 message=$2 key=$3 jq -n '{message: {
    fid: env.OPENSMS_FID,
    data: {
      request: ({to: (env.to | fromjson), message: env.message, reference: env.key} | tojson),
      apiKey: env.OPENSMS_API_KEY,
      idempotencyKey: env.key
    },
    android: {priority: "high", ttl: "3600s"}
  }}' |
    curl --silent --show-error --fail-with-body --max-time 15 --data @- \
      --header 'Content-Type: application/json' \
      --config <(printf 'header = "Authorization: Bearer %s"\n' "$token") \
      "https://fcm.googleapis.com/v1/projects/$(jq -r .project_id "$account")/messages:send"
}

send '["+15555550100", "+15555550101"]' 'Tomorrow we open at 9' notice-12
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
