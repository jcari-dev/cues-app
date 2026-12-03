# Connecting your app

The setup page at `/support/setup.html` has the code. This is what each part does.

## Allow your site

`CUES_ALLOWED_ORIGINS` in `.env` lists the sites that may send steps, separated by commas. Steps from any other origin are refused. After any change to `.env`, run `docker compose up -d`, with `--profile https` if you use it.

## Give the browser a token

Your backend signs a short-lived token for the signed-in account, so the browser can never pick its own. An account id is 1 to 64 letters, digits, `_`, `.`, `:` or `-`, so not an email. Keep `CUES_SIGNING_SECRET` and `CUES_SERVER_KEY` out of the browser.

With `data-token-url`, the script asks an address on the same origin as the page for the token when the page opens and again when it expires. Answer with the token as plain text, or 401 when nobody is signed in. A page opened before sign-in asks again on its next load, or call `cues.setToken`. Call `cues.setToken('')` when someone signs out without a page load.

## Add the script tag and wrap the flow

```html
<script src="https://cues.example.com/cues.js" data-token-url="/cues-token" defer></script>

<div data-cues="cancel-subscription">
  ...your existing buttons and fields, unchanged...
</div>
```

Your Cues server serves the script, so it always matches the server and needs no CDN. If you serve it from somewhere else, set `data-api`.

## Say when it is saved

When your backend has saved it, record an event with the same name:

```java
cues.record(account.id(), "cancel-subscription", requestId, Map.of());
```

Support now reads "Cancel subscription: completed", "failed at “Confirm”", "stopped after “Continue”" or "accepted, but no save was recorded", with each click in between.

- Keep the name the same over time, because it ties old and new trails together. Rewording, adding or removing buttons needs no change in Cues.
- The same name can be on several pages, or on a single button. A dialog that renders outside the wrapper needs the name as well.
- Pass the request id your server answers with in `x-request-id`: 1 to 100 letters, digits or `_.:/=+-`, and unique, so not a counter that starts over. Without it, the save is shown but never completes an attempt.
- A job that saves later sends the id of the request that started it. A late save shows the time it arrived.
- `record` sends again up to 3 times, over about a minute at most, and returns a `CompletableFuture`. Log its failure, and never let it fail the customer's request.
- In other languages, call [the HTTP endpoint](protocol.md#server-events). Send it again with the same `id`, which is stored once.
- A save is lost if your app stops, or Cues stays down, before it is sent. To survive that, write the event to a table in the same transaction as the save, and delete the row once Cues answers 200 or 400.
- Other events, such as `renewal-charged`, are recorded the same way.

A whole working app in Node is in [`example`](../example/server.mjs): a subscription page with a cancel flow, an exit survey and a switch that makes it fail.

## What is recorded

The [README](../README.md#what-is-recorded) has the short version.

**The text of every button and link in a wrapper is recorded.** Emails and long numbers are masked, but a name cannot be. Keep a button such as "Remove Jane Doe" outside, or give it an `aria-label` without the name.

A text field or select is named by its `aria-label` or its label. A radio or checkbox is named by its fieldset's `legend`, the question, because its own label is the answer. Without a name it reads "a field". The text of a button that shows a picked value, such as `role="combobox"`, `role="radio"` or `aria-haspopup="listbox"`, is never recorded, only its `aria-label`. A label that shows a live value in plain text would be recorded, so put the value in an `<output>` or outside the label. A button made of plain `div`s needs `role="button"`. A custom element needs its own `data-cues` and an `aria-label`, and fields inside a shadow root are not seen. The nearest `data-cues` around an element wins.

## How answers are linked

A non-GET request to your own site, sent with `fetch` or `XMLHttpRequest` (so axios and jQuery work), that starts within two seconds of a tagged click is linked to it, and its status code and `x-request-id` header become the response step. Your own site means the same domain, such as `app.example.com` and `api.example.com` (the last two parts of the name are compared); list any other API in `data-hosts`. If the API is on another origin, have it send `Access-Control-Expose-Headers: x-request-id`. Failures are sent at once, other steps within a few seconds or when the page closes. The first such request counts, and after a 401 also the same request sent again. So do not send another POST to your own site, such as a log or a token refresh, between the click and its request.

## Script options

| Attribute | Meaning |
| --- | --- |
| `data-token-url` | Address on the page's own origin that answers with the signed token. |
| `data-token` | The token itself, instead of an address. When neither gives one, steps wait until `cues.setToken` is called. |
| `data-api` | Base URL of your Cues server, when it is not where the script came from. |
| `data-hosts` | Other hosts your app sends requests to, such as `abc.supabase.co`. |
| `data-respect-dnt="false"` | Record even when the browser sends Do Not Track or Global Privacy Control. Default is to respect them. |
| `data-debug` | Log what the script does to the console. |

## Script API

```js
window.cues?.track('apply-coupon', 'Apply coupon'); // record a tagged action from code
window.cues?.setToken(newToken);                    // after sign-in or token refresh
window.cues?.flush();                               // send queued steps now
```

Write `window.cues?.`, since an ad blocker can stop the script. Every step goes to the account named in the token, never to one the browser picks. In a single-page app, call `cues.setToken` when a different person signs in. Steps the previous account had not sent yet are dropped rather than filed under the new one, and the new account starts its own visit. Steps recorded before the first sign-in go to the account that signs in. Steps recorded after one account signs out and before a different one signs in are dropped too.

## How attempts are read

Cues reports what was recorded and never guesses.

- Everything under one name is one attempt until 30 quiet minutes pass.
- An answer belongs to the latest click with the same label that has none, or to no click.
- A save completes an attempt only when it carries the id of a request the browser saw answered. Any other save is shown as "not tied to a click".
- The title names the worst failure, a 4xx or 5xx error or no answer, even when the attempt was saved. The attempt lists every one.
- A request accepted after the save, with no save of its own, is named in the title. If your flow ends with a feedback form, give the form its own name.
- "Not recorded" means exactly that. Steps can be lost, so it is not proof that something did not happen.

## Integrity check

To refuse a script that was changed on the way, add `integrity="sha384-..."` and `crossorigin="anonymous"` to the tag. Compute the value from the script your server serves, and update it when you upgrade Cues:

```sh
curl -s https://cues.example.com/cues.js | openssl dgst -sha384 -binary | openssl base64 -A
```

## Limits

- When a token is renewed before a request is sent, the renewal may be taken for the answer to the click. The same happens after a 401 when every request goes to one URL, as in GraphQL. A retry sent to a different URL is not linked.
- A request sent more than two seconds after its click, for example after a card check, is not linked. Call `cues.track` right before sending it.
- A request your code cancels with an `AbortController` is not recorded. `AbortSignal.timeout()` is, as no answer.
- Two buttons with the same text under one name cannot be told apart.
- Plain HTML form posts are not linked to clicks, because the page unloads before the answer arrives.
- Dates of six or more digits in labels, such as 11/20/2026, are masked as `[number]`.
- On a shared ending such as `.co.uk` or `github.io`, every other site with that ending counts as your own.
