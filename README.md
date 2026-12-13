# Cues

**See what your customer actually clicked.**

A customer says "I cancelled! Why was I charged?" Cues shows support each click, and how your server answered.

[Try the live demo](https://jcari-dev.github.io/cues-app/site/). Nothing to install.

<p align="center"><img src="docs/images/setup.webp" width="420" alt="Adding Cues to a website. On your page: add one script tag, and wrap the buttons you care about. In your backend: paste the code Cues gives you. Cues runs in Docker and shows support the result, such as: Cancel subscription failed at Confirm cancellation, the server failed with error 500."></p>

## Set it up

You need [Docker](https://docs.docker.com/get-docker/).

```sh
git clone https://github.com/jcari-dev/cues-app.git
cd cues-app
./setup.sh
```

On Windows, the last line is `powershell -ExecutionPolicy Bypass -File setup.ps1`.

Press Enter to try it on your computer. You get a link and a password. The page behind that link connects your site in 3 short steps, or gives you one message to paste into your AI coding assistant.

## Put it on a live site

1. Get a small server with Docker, and open ports 80 and 443.
2. Point an address at it, like `cues.yoursite.com`.
3. Run the same setup there, and type that address when it asks. HTTPS turns on by itself.

## What support sees

> Cancel subscription: failed at "Confirm cancellation". Clicked "Confirm cancellation" on Dec 2 at 3:00:18 PM: the server failed with error 500 (request req_8f2a).

![Cues demo. Left: the customer's tab is closed, and ten days later they write "I cancelled! Why was I charged?" Right: the support page finds "Cancel subscription: stopped after Submit", lists each step with its time, shows no save recorded by the server, then the renewal charge ten days later.](docs/images/demo.webp)

## How it works

1. A small script records clicks inside the part of the page you wrapped. It never records what people type.
2. It links each click to the status your server answered with.
3. Your backend can tell Cues when the change is really saved.
4. Cues groups the steps into attempts and says how each ended: completed, failed, stopped, or accepted but not saved.
5. Every step is chained to the one before it with SHA-256, so an edited, removed or reordered step shows.

## What is recorded

| Where | What is recorded |
| --- | --- |
| A page with the script | Its path, without the query string |
| A click in a wrapper on a button, a link or a `role="button"` | Its text |
| A changed field in a wrapper | That it changed and its name, never the value |
| Anything else | Nothing |

Emails and numbers of six or more digits in labels, paths and event values are masked before they are stored. A name in a button's text cannot be, so keep it out of the text. Steps are deleted after 90 days, or the number you set. Each rep who opens a trail is recorded in it.

## Trust and limits

- The account comes from a token your backend signs, so a visitor cannot write to another account.
- Browser steps come from the customer's browser, so a customer could fake steps on their own account. Server records they cannot.
- Visitors with Do Not Track or Global Privacy Control leave no steps, unless you turn that off.
- Browsers can send steps only from the sites you list.
- Missing steps show as gaps when a later step of the same visit arrived. Not recorded is not proof that something did not happen.
- Someone who can write to the database, such as whoever runs it, could rewrite a whole chain and its end marker. Keeping copies of the end markers with someone independent would catch that.
- Plain HTML form posts are not linked to clicks.
- Version 0.1.0. It has not been used by a real company yet. HTTPS was tested on localhost, not on a public domain.

## Documentation

| Page | What it is |
| --- | --- |
| [Connecting your app](docs/connecting.md) | Every option, what is linked to what, and the details of what is recorded |
| [Running Cues](docs/operations.md) | Sample data, stopping, HTTPS, backup, restore, upgrade, disputes, erasing a customer |
| [Protocol](docs/protocol.md) | The HTTP formats, to write a client in another language |
| [Sample app](example/server.mjs) | A subscription page connected to Cues |
| [Demo](site/index.html) | The real support page with recorded answers. Serve the repository's root folder with any static server and open `/site/index.html`. |

## Development

Java 21 and Spring Boot in `server`, a plain JavaScript browser script in `script`, a Java client in `sdk-java`. You need Java 21, Node 22 or later, Chrome, and Docker for the integration tests.

```sh
./gradlew build          # server and Java client
cd script && npm test    # browser script
npm run test:browser     # the script in a real headless Chrome
npm run size             # fails if the script grows past 6 KB gzipped
```

There are 141 tests: 97 for the server, 32 of them against a real PostgreSQL in Docker (including tamper detection), 12 for the Java client, and 32 for the browser script and the setup page, 18 of them in headless Chrome. Start Docker before `./gradlew build`: without it, the 32 PostgreSQL tests are skipped, not failed.

## License

Copyright 2026 Jorge Caridad. Licensed under the [Apache License 2.0](LICENSE).
