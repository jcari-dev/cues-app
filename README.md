# Cues

Tamper-evident action receipts for support teams.

When a customer says "I clicked cancel and you still charged me", support usually has nothing to go on. You wrap a flow in your app with one name. Cues records what is clicked in it, links each click to the server's answer, and shows a rep a plain verdict:

> Cancel subscription: failed at "Confirm". Clicked "Confirm" on Nov 20 at 7:54 PM: the server failed with error 500.

Every step is hash-chained per account, so the trail shows whether anything was changed after it was recorded. Cues records what was clicked, never what was typed.

## What is in this repository

| Folder | What it is |
| --- | --- |
| `server` | Java 21 and Spring Boot service: ingest API, hash chain, Postgres storage, support view |
| `script` | The browser script, plain JavaScript with no dependencies, under 6 KB gzipped |
| `sdk-java` | A small Java client for signing tokens and recording server-side events |
| `example` | A sample subscription app connected to Cues |
| `docs` | The wire protocol, running Cues, and the roadmap |
| `site` | A static demo of the real support page, with answers recorded from a real server: `index.html` tells the story, `console.html` is the page on its own. Serve the repository root. |

## Quick start

Requires Docker with Compose. One command asks for your site, creates `.env` with fresh secrets and starts Cues:

```sh
./setup.sh            # Windows: powershell -ExecutionPolicy Bypass -File setup.ps1
```

Open http://localhost:8080/support/setup.html and sign in as `admin` with `CUES_ADMIN_PASSWORD` from `.env`. The page fills in the code for your site and backend, and checks that it works:

1. A script tag and a wrapper around your buttons.
2. Two small functions in your backend: one gives the page a token, one says the change is saved.
3. Try your flow, and see what arrived.

A coding assistant can do the same steps from [llms.txt](llms.txt).

To look around first, set `CUES_DEMO=true` in `.env`, run `docker compose up -d` and open the accounts `demo-4812`, `demo-2291`, `demo-7350` and `demo-3377`. Setup never overwrites an existing `.env`. The database keeps the password from its first start, so if you recreate `.env`, run `docker compose down -v` first (this deletes stored data).

To serve Cues on a public domain with automatic HTTPS, set `CUES_DOMAIN` and start the `https` profile:

```sh
docker compose --profile https up -d --build
```

Link to an account from your help desk with `https://your-cues-server/support/?account=ACCOUNT_ID`. Add `&from=2026-11-01&to=2026-11-30` for a date range. Open it as a link in a new tab. The support view refuses to load inside a frame, so it cannot sit in a help desk sidebar.

During a dispute, **Hold for dispute** on a trail keeps its old steps from being deleted until a rep releases the hold. Both actions are recorded in the trail. A hold does not bring back steps already deleted.

To back up, restore, upgrade or erase a customer, see [docs/operations.md](docs/operations.md).

## How the setup works

The setup page has the code. This is what each part does.

### 1. Allow your site

`CUES_ALLOWED_ORIGINS` in `.env` lists the sites that may send steps, separated by commas. Steps from any other origin are refused. After any change to `.env`, run `docker compose up -d`, with `--profile https` if you use it.

### 2. Give the browser a token

Your backend signs a short-lived token for the signed-in account, so the browser can never pick its own. An account id is 1 to 64 letters, digits, `_`, `.`, `:` or `-`, so not an email. Keep `CUES_SIGNING_SECRET` and `CUES_SERVER_KEY` out of the browser.

With `data-token-url`, the script asks an address on the same origin as the page for the token when the page opens and again when it expires. Answer with the token as plain text, or 401 when nobody is signed in. A page opened before sign-in asks again on its next load, or call `cues.setToken`. Call `cues.setToken('')` when someone signs out without a page load.

### 3. Add the script tag and wrap the flow

```html
<script src="https://cues.example.com/cues.js" data-token-url="/cues-token" defer></script>

<div data-cues="cancel-subscription">
  ...your existing buttons and fields, unchanged...
</div>
```

Your Cues server serves the script, so it always matches the server and needs no CDN. If you serve it from somewhere else, set `data-api`.

### 4. Say when it is saved

When your backend has saved it, record an event with the same name:

```java
cues.record(account.id(), "cancel-subscription", requestId, Map.of());
```

That is all. Support now reads "Cancel subscription: completed", "failed at “Confirm”", "stopped after “Continue”" or "accepted, but no save was recorded", with each click in between. Rewording, adding or removing buttons needs no change in Cues. Keep the name the same over time, because it ties old and new trails together.

A tag on a single button works too, and the same name can be on several pages. If the flow starts with a button elsewhere, give that button the same name. A dialog that renders outside the wrapper needs the name as well.

Pass the same request id your server answers with in `x-request-id`. It must be unique, so not a counter that starts over, and 1 to 100 letters, digits or `_.:/=+-`. Without it, the save is shown but never counts as completing anything. A job that saves later should send the id of the request that started it. `record` sends again up to 3 times over 35 to 75 seconds when Cues fails or does not answer, and returns a `CompletableFuture`: log its failure, and never let it fail the customer's request. A save is lost if your app stops before then or Cues stays down longer. In other languages, call [the HTTP endpoint](docs/protocol.md#server-events) and send it again with the same `id`, which is stored once. To survive a crash, write the event to a table in the same transaction as the save, and delete the row once Cues answers 200, or 400, which never succeeds. A late save shows the time it arrived. These steps carry the most weight in a dispute, because the browser cannot forge them. You can record any other event the same way, such as `renewal-charged`.

A whole working app in Node is in [`example`](example/server.mjs): a subscription page with a cancel flow, an exit survey and a switch that makes it fail.

### What is recorded in a wrapper

| In the wrapper | What is recorded |
| --- | --- |
| A click on a button, a link or a `role="button"` | Its text |
| A changed field | That it changed and its name, never the value |
| A click on anything else | Nothing |

**The text of every button and link in a wrapper is recorded.** Emails and long numbers are masked, but a name cannot be. Keep a button such as "Remove Jane Doe" outside, or give it an `aria-label` without the name.

A text field or select is named by its `aria-label` or its label. A radio or checkbox is named by its fieldset's `legend`, the question, because its own label is the answer. Without a name it reads "a field". The text of a button that shows a picked value, such as `role="combobox"`, `role="radio"` or `aria-haspopup="listbox"`, is never recorded, only its `aria-label`. A label that shows a live value in plain text would be recorded, so put the value in an `<output>` or outside the label. A button made of plain `div`s needs `role="button"`. A custom element needs its own `data-cues` and an `aria-label`, and fields inside a shadow root are not seen. The nearest `data-cues` around an element wins.

To refuse a script that was changed on the way, add `integrity="sha384-..."` and `crossorigin="anonymous"` to the tag. Compute the value from the script your server serves, and update it when you upgrade Cues:

```sh
curl -s https://cues.example.com/cues.js | openssl dgst -sha384 -binary | openssl base64 -A
```

A non-GET request to your own site, sent with `fetch` or `XMLHttpRequest` (so axios and jQuery work), that starts within two seconds of a tagged click is linked to it, and its status code and `x-request-id` header become the response step. Your own site means the same domain, such as `app.example.com` and `api.example.com` (the last two parts of the name are compared); list any other API in `data-hosts`. If the API is on another origin, have it send `Access-Control-Expose-Headers: x-request-id`. Failures are sent at once, other steps within a few seconds or when the page closes. The first such request counts, and after a 401 also the same request sent again. So do not send another POST to your own site, such as a log or a token refresh, between the click and its request.

### Script options

| Attribute | Meaning |
| --- | --- |
| `data-token-url` | Address on the page's own origin that answers with the signed token. |
| `data-token` | The token itself, instead of an address. When neither gives one, steps wait until `cues.setToken` is called. |
| `data-api` | Base URL of your Cues server, when it is not where the script came from. |
| `data-hosts` | Other hosts your app sends requests to, such as `abc.supabase.co`. |
| `data-respect-dnt="false"` | Record even when the browser sends Do Not Track or Global Privacy Control. Default is to respect them. |
| `data-debug` | Log what the script does to the console. |

### Script API

```js
window.cues?.track('apply-coupon', 'Apply coupon'); // record a tagged action from code
window.cues?.setToken(newToken);                    // after sign-in or token refresh
window.cues?.flush();                               // send queued steps now
```

Write `window.cues?.`, since an ad blocker can stop the script. Every step goes to the account named in the token, never to one the browser picks. In a single-page app, call `cues.setToken` when a different person signs in. Steps the previous account had not sent yet are dropped rather than filed under the new one, and the new account starts its own visit. Steps recorded before the first sign-in go to the account that signs in. Steps recorded after one account signs out and before the next signs in are dropped too.

### How attempts are read

Cues reports what was recorded and never guesses.

- Everything under one name is one attempt until 30 quiet minutes pass.
- An answer belongs to the latest click with the same label that has none, or to no click.
- A save completes an attempt only when it carries the id of a request the browser saw answered. Any other save is shown as "not tied to a click".
- The title names the worst failure, a 4xx or 5xx error or no answer, even when the attempt was saved. The attempt lists every one.
- A request accepted after the save, with no save of its own, is named in the title. If your flow ends with a feedback form, give the form its own name.
- "Not recorded" means exactly that. Steps can be lost, so it is not proof that something did not happen.

## How the safeguards work

1. **Signed token.** The account comes from a token your backend signs with HMAC-SHA256. A visitor cannot write to another account's trail.
2. **Allowed sites.** The ingest endpoint only accepts requests from the origins you list.
3. **Numbered steps.** Each page visit numbers its steps. A missing number shows in the timeline as a neutral gap, such as an ad blocker or a dropped connection, never as proof of anything.
4. **Server records first.** Server-side events are kept apart from browser steps and shown as server records.
5. **Integrity check, optional.** With an `integrity` hash on the script tag, a changed script does not run.

Each account's steps form a SHA-256 hash chain. The support view checks the chain every time it opens a trail and says plainly if a step was changed, removed or reordered.

## Privacy rules

- No input values and no keystrokes. Clicks record only the tag and the visible text of the button or link, so keep personal details out of them. Field changes record only the tag and the field's name, never its value.
- Labels and paths are cleaned on the server: emails become `[email]`, runs of six or more digits become `[number]`, path segments holding an email, a UUID or six or more digits become `:email`, `:id` or `:num`, and query strings are dropped.
- Steps are deleted after `CUES_RETENTION_DAYS` (90 by default), unless the account is on hold. The chain stays verifiable after pruning.
- When a rep opens a trail, that is recorded in the same trail, at most once every 10 minutes per rep. Every record download is recorded.

The privacy tests plant real-looking emails, card-like numbers and query strings, then scan every stored column to prove none survive.

## Limits

- Tamper evidence catches edits made after the fact. It does not stop someone who can write to the database from rewriting an entire chain and its head, cutting off its start or end together with the head, or lifting a hold. Keeping copies of the chain heads with someone independent would.
- When a token is renewed before a request is sent, the renewal may be taken for the answer to the click. The same happens after a 401 when every request goes to one URL, as in GraphQL. A retry sent to a different URL is not linked.
- A request sent more than two seconds after its click, for example after a card check, is not linked. Call `cues.track` right before sending it.
- A request your code cancels with an `AbortController` is not recorded. `AbortSignal.timeout()` is, as no answer.
- Two buttons with the same text under one name cannot be told apart.
- Plain HTML form posts are not linked to clicks, because the page unloads before the answer arrives.
- Dates written in labels are masked as `[number]`.

## Development

Requires Java 21 and Node 20 or later. Integration tests use Testcontainers and run when Docker is available.

```sh
./gradlew build          # server and SDK, unit and integration tests
cd script && npm test    # browser script tests
npm run test:browser     # the script in a real headless Chrome
npm run size             # fails if the script grows past 6 KB gzipped
```

## License

[Apache License 2.0](LICENSE)
