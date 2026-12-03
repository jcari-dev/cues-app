# Cues protocol, version 1

This is what travels between the browser script, your backend and the Cues server. You only need it to write a client in another language.

## Token

Your backend signs a token for the signed-in account and puts it on the page. The browser cannot choose its account.

```
v1.<payload>.<signature>
payload   = base64url(account + "\n" + expiresAtEpochSeconds)
signature = base64url(HMAC-SHA256(CUES_SIGNING_SECRET, "v1." + payload))
```

Base64url is without padding. `account` is 1 to 64 characters of `A-Z a-z 0-9 _ . : -`. Keep tokens short-lived. Twelve hours is a sensible default.

Worked example, to check your own signer: with the secret `test-signing-secret-test-signing-secret`, account `demo-4812` and expiry `1800000000`, the token is

```
v1.ZGVtby00ODEyCjE4MDAwMDAwMDA.TPiGlcGilTfcRmmGCma6Eio-3Z7-OPqlMSIWCrUynRA
```

Node:

```js
const crypto = require('node:crypto'); // in an ES module: import crypto from 'node:crypto';

function cuesToken(account, secret, hours = 12) {
  const expires = Math.floor(Date.now() / 1000 + hours * 3600);
  const payload = Buffer.from(`${account}\n${expires}`).toString('base64url');
  const signature = crypto.createHmac('sha256', secret).update(`v1.${payload}`).digest('base64url');
  return `v1.${payload}.${signature}`;
}
```

Python:

```python
import base64, hashlib, hmac, time

def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()

def cues_token(account, secret, hours=12):
    payload = b64(f"{account}\n{int(time.time() + hours * 3600)}".encode())
    signature = b64(hmac.new(secret.encode(), f"v1.{payload}".encode(), hashlib.sha256).digest())
    return f"v1.{payload}.{signature}"
```

PHP:

```php
function cues_token(string $account, string $secret, int $hours = 12): string {
    $b64 = fn($data) => rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
    $payload = $b64($account . "\n" . (time() + $hours * 3600));
    return "v1.$payload." . $b64(hash_hmac('sha256', "v1.$payload", $secret, true));
}
```

Java: use `CuesToken` from `sdk-java`.

## Browser steps

`POST /v1/steps` with `Content-Type: text/plain` (to avoid a CORS preflight) or `application/json`. At most 64 KB. The request's `Origin` must be listed in `CUES_ALLOWED_ORIGINS`.

```json
{
  "v": 1,
  "token": "v1....",
  "visit": "k3J9xq2LmP0aZb7Q",
  "steps": [
    { "n": 1, "id": "a1b2c3d4e5", "t": 1764450000000, "kind": "view", "name": "/account/plan" },
    { "n": 2, "id": "f6g7h8i9j0", "t": 1764450004000, "kind": "click", "name": "cancel-subscription", "label": "Cancel subscription" },
    { "n": 3, "id": "k1l2m3n4o5", "t": 1764450004300, "kind": "response", "name": "cancel-subscription", "label": "Cancel subscription", "status": 500, "req": "req_8f2a" }
  ]
}
```

| Field | Rule |
| --- | --- |
| `visit` | 8 to 40 of `A-Z a-z 0-9 _ -`. New for every page load. |
| `steps` | 1 to 50 steps. |
| `n` | Step number within the visit, from 1. A missing number is shown as a gap. |
| `id` | 6 to 40 of `A-Z a-z 0-9 _ -`. Unique within the visit. Resending the same id is ignored, so retries are safe. |
| `t` | Client time in epoch milliseconds. Ignored if it is more than 5 minutes from server time, and the receive time is used instead. |
| `kind` | `view`, `click`, `change` or `response`. A `change` says a form field changed; it never carries the value. |
| `name` | For a view, the page path. Otherwise the tag: 1 to 64 of `a-z 0-9 . _ -`, starting with a letter or digit. |
| `label` | Optional. For a click, the visible text of the clicked element. For a change, the field's name, such as its `aria-label`. For a response, the label of the click it answers. |
| `status` | Required for a response: 0 to 599. Use 0 when no answer reached the browser. |
| `req` | Optional request id from the server's `x-request-id` header. |

The answer is `{"accepted": n}`, the number of new steps stored.

## Server events

`POST /v1/server-events` with `Content-Type: application/json` and `Authorization: Bearer <CUES_SERVER_KEY>`. Send these from your backend only.

```json
{
  "id": "3f2b8c1e-9a4d-4f6b-8e2a-1c5d7e9f0a1b",
  "account": "4812",
  "name": "cancel-subscription",
  "requestId": "req_8f2a",
  "data": { "plan": "monthly" }
}
```

`id` is 6 to 40 of `A-Z a-z 0-9 _ -` and makes retries safe. `requestId` is 1 to 100 of `A-Z a-z 0-9 _ . : / = + -`. `data` holds at most 20 entries. The answer is `{"accepted": n}`.

## Cleaning on the server

Every label, path and value is cleaned before it is stored:

- Paths lose their query string and fragment. Segments that are emails become `:email`, UUIDs become `:id`, and runs of six or more digits become `:num`. At most 200 characters.
- Labels (at most 80 characters) and values (at most 200) lose control characters and extra spaces. Emails become `[email]` and runs of six or more digits, even with spaces, dots, dashes, slashes or underscores between them, become `[number]`.

## Errors

Errors answer with `{"error": "a sentence saying what to fix"}`.

| Status | Meaning | What the script does |
| --- | --- | --- |
| 400 | The batch is invalid. | Drops it and logs the reason in debug mode. |
| 401 | The token is missing, invalid or expired. | Stops sending and keeps steps until `cues.setToken` is called. |
| 403 | The origin is not allowed, or no origins are configured. | Browsers hide this answer from the script, so it keeps trying. |
| 411 | The body has no `Content-Length`. | Not sent by the script. |
| 413 | More than 50 steps in one batch, or more than 64 KB. | Not sent by the script. |
| 429 | More than 120 batches a minute or 10,000 steps a day for one account. | Tries again after 2 seconds, then less often, up to every 30. Keeps the newest 500 steps. |
| 5xx | The server failed. | Same as 429. |

## Hash chain

Each account's steps are stored with a sequence number and a SHA-256 hash over the previous step's hash and the step's canonical fields, joined by the unit separator `U+001F`. A missing value is written as `U+0000`, and times are truncated to microseconds. The first step links to 32 zero bytes. When old steps are pruned, the last pruned hash is kept so the rest of the chain still verifies.
