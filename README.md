# Cues

Tamper-evident action receipts for support teams.

When a customer says "I clicked cancel and you still charged me", support usually has nothing to go on. Cues records the actions you tag in your app, links each click to the server's answer, and shows a rep a plain verdict:

> Clicked "Cancel subscription". The server failed with error 500.

Every step is hash-chained per account, so the trail shows whether anything was changed after it was recorded. Cues records what was clicked, never what was typed.

## What is in this repository

| Folder | What it is |
| --- | --- |
| `server` | Java 21 and Spring Boot service: ingest API, hash chain, Postgres storage, support view |
| `script` | The browser script, plain JavaScript with no dependencies, under 5 KB gzipped |
| `sdk-java` | A small Java client for signing tokens and recording server-side events |
| `example` | A sample subscription app connected to Cues |
| `docs` | The wire protocol, running Cues, and the roadmap |
| `site` | A static demo page that runs the real script against a simulated server. Serve the repository root and open `site/index.html`. |

## Quick start

Requires Docker with Compose.

```sh
./setup.sh            # Windows: powershell -ExecutionPolicy Bypass -File setup.ps1
docker compose up -d --build
```

The setup script creates `.env` with fresh secrets and never overwrites an existing one. The database keeps the password from its first start, so if you recreate `.env`, run `docker compose down -v` first (this deletes stored data). Set `CUES_DEMO=true` in `.env` for four sample accounts.

Open http://localhost:8080 and sign in with `CUES_ADMIN_USER` and `CUES_ADMIN_PASSWORD` from `.env`. With demo data on, try the accounts `demo-4812`, `demo-2291`, `demo-7350` and `demo-3377`.

To serve Cues on a public domain with automatic HTTPS, set `CUES_DOMAIN` and start the `https` profile:

```sh
docker compose --profile https up -d --build
```

Link to an account from your help desk with `https://your-cues-server/support/?account=ACCOUNT_ID`. Add `&from=2026-11-01&to=2026-11-30` for a date range. Open it as a link in a new tab. The support view refuses to load inside a frame, so it cannot sit in a help desk sidebar.

The support view's start screen lists actions that failed for customers in the last 7 days, across all accounts: server errors (5xx) and requests that got no answer. Refusals (4xx) are left out, since the customer's input is often the reason. Each entry opens the latest account it happened to. The list shows account ids, so prefer opaque ids over emails.

During a dispute, **Hold for dispute** on a trail keeps its old steps from being deleted until a rep releases the hold. Both actions are recorded in the trail. A hold does not bring back steps already deleted.

To back up, restore, upgrade or erase a customer, see [docs/operations.md](docs/operations.md).

## Adding Cues to your app

### 1. Allow your site

Set `CUES_ALLOWED_ORIGINS` in `.env` to the sites that may send steps, for example `https://app.example.com`, or `http://localhost:3000` while developing. Steps from any other origin are refused. After any change to `.env`, run `docker compose up -d`.

### 2. Hand the browser a signed token

Your backend signs a short-lived token for the signed-in account. The browser can never pick its own account. Give your backend `CUES_SIGNING_SECRET` and `CUES_SERVER_KEY` from `.env`, and keep both out of the browser.

```java
CuesClient cues = new CuesClient(URI.create("https://cues.example.com"), serverKey, signingSecret);
String token = cues.tokenFor(account.id(), Duration.ofHours(12));
```

For Node, Python or PHP, copy the few-line signer from [docs/protocol.md](docs/protocol.md#token). It comes with a worked example to check your own against.

### 3. Add the script tag and tag the actions that matter

```html
<script src="https://cues.example.com/cues.js"
        integrity="sha384-..."
        crossorigin="anonymous"
        data-api="https://cues.example.com"
        data-token="TOKEN_FROM_YOUR_BACKEND"
        defer></script>

<button data-cues="cancel-subscription">Cancel subscription</button>
```

Compute the `integrity` value from the script your server serves, and update it when you upgrade Cues:

```sh
curl -s https://cues.example.com/cues.js | openssl dgst -sha384 -binary | openssl base64 -A
```

Only elements with `data-cues` are recorded as clicks. A non-GET request, sent with `fetch` or `XMLHttpRequest` (so axios and jQuery work), that starts within two seconds of a tagged click is linked to it, and its status code and `x-request-id` header become the response step. If that API is on another origin, have it send `Access-Control-Expose-Headers: x-request-id`. Failures are sent at once, other steps within a few seconds or when the page closes. Any such request counts, including one from a third-party script, so keep other POSTs away from the moment of a tagged click.

Tag a form field to record that the customer changed it, never what they entered:

```html
<input data-cues="card-number" aria-label="Card number">
<fieldset>
  <legend>Why are you leaving?</legend>
  <label><input type="radio" name="reason" data-cues="cancel-reason"> Too expensive</label>
</fieldset>
```

Put the tag on the field itself. The timeline then shows "Changed Card number". A text field or select is named by its `aria-label`. A radio or checkbox is named by its fieldset's `legend`, the question, because its own label is the answer. Without one, the tag is shown. A tagged field is not recorded as a click. A field change can also be a journey step.

### Script options

| Attribute | Meaning |
| --- | --- |
| `data-api` | Base URL of your Cues server. Required. |
| `data-token` | The signed token for the signed-in account. Without it, steps wait until `cues.setToken` is called. |
| `data-respect-dnt="false"` | Record even when the browser sends Do Not Track or Global Privacy Control. Default is to respect them. |
| `data-debug` | Log what the script does to the console. |

### Script API

```js
cues.track('apply-coupon', 'Apply coupon'); // record a tagged action from code
cues.setToken(newToken);                    // after sign-in or token refresh
cues.flush();                               // send queued steps now
cues.version;
```

Every step goes to the account named in the token, never to one the browser picks. In a single-page app, call `cues.setToken` when a different person signs in. Steps the previous account had not sent yet are dropped rather than filed under the new one, and the new account starts its own visit. Steps recorded before the first sign-in go to the account that signs in. Steps recorded after one account signs out and before the next signs in are dropped too.

### Server-side events

Your backend can record what it actually did. These steps carry the most weight in a dispute, because the browser cannot forge them.

```java
cues.record(account.id(), "cancellation-saved", requestId, Map.of("plan", "monthly"));
```

Pass the same request id your server answers with in `x-request-id`, so the event is matched to the click that caused it. Log a failed call, and never let it fail the customer's request. In other languages, call [the HTTP endpoint](docs/protocol.md#server-events).

A whole working app in Node is in [`example`](example/server.mjs): a subscription page with a cancel journey, an exit survey and a switch that makes it fail.

### Journeys

A journey names the steps of a task, so support reads "Cancel subscription: stopped after step 2 of 4" instead of a list of clicks. Create a `config` folder next to `docker-compose.yml`, put a file like this in `config/journeys.json` and set `CUES_JOURNEYS_FILE=/config/journeys.json`:

```json
{
  "journeys": [
    {
      "id": "cancel",
      "name": "Cancel subscription",
      "steps": [
        { "tag": "cancel-subscription", "says": "Started cancelling" },
        { "tag": "cancel-survey", "says": "Answered the exit survey" },
        { "tag": "cancel-confirm", "says": "Confirmed the cancellation" },
        { "server": "cancellation-saved", "says": "Cancellation saved" }
      ]
    }
  ],
  "events": {
    "cancellation-saved": "Saved the cancellation",
    "renewal-charged": "Charged the monthly renewal"
  },
  "pages": {
    "/account/plan": "Subscription settings",
    "/orders/:num": "Order details"
  }
}
```

Each step is a `data-cues` tag or a server event name. A journey starts at its first tag and moves forward in order. It fails when a request in it gets no answer or a 4xx or 5xx error. After 30 quiet minutes it counts as stopped, or as "accepted, but never saved" when the server accepted the last request but the server event that should follow never arrived. A stopped journey names the step that was never recorded. The optional `events` map gives server events plain names on the timeline, and `pages` does the same for page paths as recorded, with the path still shown beside the name. Run `docker compose restart cues` after changing the file.

## How the safeguards work

1. **Signed token.** The account comes from a token your backend signs with HMAC-SHA256. A visitor cannot write to another account's trail.
2. **Allowed sites.** The ingest endpoint only accepts requests from the origins you list.
3. **Numbered steps.** Each page visit numbers its steps. A missing number shows in the timeline as a neutral gap, such as an ad blocker or a dropped connection, never as proof of anything.
4. **Server records first.** Server-side events are kept apart from browser steps and shown as server records.
5. **Integrity-checked script.** The script tag carries a Subresource Integrity hash, so a changed script does not run.

Each account's steps form a SHA-256 hash chain. The support view checks the chain every time it opens a trail and says plainly if a step was changed, removed or reordered.

## Privacy rules

- No input values and no keystrokes. Clicks record only the tag and the visible text of the tagged element, so keep personal details out of tagged buttons. Field changes record only the tag and the field's name, never its value or its label text.
- Labels and paths are cleaned on the server: emails become `[email]`, runs of six or more digits become `[number]`, path segments holding an email, a UUID or six or more digits become `:email`, `:id` or `:num`, and query strings are dropped.
- Steps are deleted after `CUES_RETENTION_DAYS` (90 by default), unless the account is on hold. The chain stays verifiable after pruning.
- When a rep opens a trail, that is recorded in the same trail, at most once every 10 minutes per rep. Every record download is recorded.

The privacy tests plant real-looking emails, card-like numbers and query strings, then scan every stored column to prove none survive.

## Limits

- Tamper evidence catches edits made after the fact. It does not stop someone with full database access from rewriting an entire chain and its head. Keeping copies of the chain heads with someone independent would.
- Plain HTML form posts are not linked to clicks, because the page unloads before the answer arrives.
- Dates written in labels are masked as `[number]`.

## Development

Requires Java 21 and Node 20 or later. Integration tests use Testcontainers and run when Docker is available.

```sh
./gradlew build          # server and SDK, unit and integration tests
cd script && npm test    # browser script tests
npm run size             # fails if the script grows past 5 KB gzipped
```

## License

[Apache License 2.0](LICENSE)
