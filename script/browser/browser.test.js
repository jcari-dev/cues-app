'use strict';

// Runs cues.js in a real headless Chrome against a real HTTP server. No packages needed.
// CHROME names the browser to use when it is not in a usual place.
const { test, before, after, beforeEach, afterEach } = require('node:test');
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const fs = require('node:fs');
const http = require('node:http');
const os = require('node:os');
const path = require('node:path');

const CHROME = [process.env.CHROME, 'C:/Program Files/Google/Chrome/Application/chrome.exe', '/usr/bin/google-chrome',
  '/usr/bin/chromium', '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome']
  .find((file) => file && fs.existsSync(file));
const script = fs.readFileSync(path.join(__dirname, '../src/cues.js'));
const SUPPORT = path.join(__dirname, '../../server/src/main/resources/static/support');
const token = `v1.${Buffer.from('ana\n4000000000').toString('base64url')}.signature`;
const expired = token.replace('signature', 'expired');
const PAGE = `<!doctype html><script src="/cues.js" data-token="${token}" data-respect-dnt="false"></script>
<div data-cues="cancel-subscription">
  <p id="text">Balance 99 dollars</p>
  <button id="cancel">Cancel <b id="bold">now</b></button>
  <button id="other">Close</button>
  <label>Note <input id="note"></label>
  <input id="date" role="button">
  <button id="picked" aria-haspopup="listbox">Jane Doe</button>
  <fieldset><legend>Why?</legend><label><input type="radio" name="why" id="why"> Too pricey</label></fieldset>
</div>
<button id="outside">Outside</button>`;

let chrome;
let profile;
let server;
let origin;
let bodies = [];
let down = false;
let refused = 0;
let sessions = 0;
let signs = {};
let devtools;
// Pages from earlier tests. A closing tab can send its last steps twice, and the copy can arrive during the next test.
const earlier = new Set();
const tabs = new Set();

const steps = () => bodies.flatMap((body) => JSON.parse(body).steps);

async function until(check, what, limit = 10000) {
  const deadline = Date.now() + limit;
  while (!check()) {
    assert.ok(Date.now() < deadline, `${what}. Received: ${bodies.join(' ')}`);
    await new Promise((resolve) => setTimeout(resolve, 20));
  }
}

before(async () => {
  assert.ok(CHROME, 'Chrome was not found. Set CHROME to its path.');
  server = http.createServer(async (request, response) => {
    let body = '';
    for await (const chunk of request) body += chunk;
    if (request.url === '/lost') return request.socket.destroy();
    if (request.url === '/v1/steps' && down) return (refused += 1, response.writeHead(503).end());
    if (request.url === '/v1/steps' && JSON.parse(body).token === expired) return response.writeHead(401).end();
    if (request.url === '/v1/steps' && !earlier.has(JSON.parse(body).visit)) bodies.push(body);
    if (request.url === '/cues-token') return response.end(`${token}
`);
    if (request.url === '/login-page') return response.end('<html>Sign in</html>');
    const page = /^\/(no|expired)-token(\/login-page)?/.exec(request.url);
    if (page) {
      return response.writeHead(200, { 'content-type': 'text/html' }).end(PAGE.replace(`data-token="${token}"`,
        `data-token-url="${page[2] || '/cues-token'}" ${page[1] === 'expired' ? `data-token="${expired}"` : ''}`));
    }
    if (request.url === '/cues.js') return response.writeHead(200, { 'content-type': 'text/javascript' }).end(script);
    if (request.url === '/api/support/setup') return response.end(JSON.stringify(signs));
    if (request.url === '/support/llms.txt') return response.end(fs.readFileSync(path.join(__dirname, '../../llms.txt')));
    if (request.url.startsWith('/support/')) {
      const type = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript' }[path.extname(request.url)];
      return response.writeHead(200, { 'content-type': type }).end(fs.readFileSync(path.join(SUPPORT, path.basename(request.url))));
    }
    if (request.url === '/slow') await new Promise((resolve) => setTimeout(resolve, 300));
    const status = /^\/api\/(\d+)/.exec(request.url === '/expired' ? `/api/${sessions++ ? 500 : 401}` : request.url);
    if (status) return response.writeHead(Number(status[1]), { 'x-request-id': `req_${status[1]}` }).end('body');
    response.writeHead(200, { 'content-type': 'text/html' }).end(PAGE);
  }).listen(0, '127.0.0.1');
  await new Promise((resolve) => server.on('listening', resolve));
  origin = `http://127.0.0.1:${server.address().port}`;
  profile = fs.mkdtempSync(path.join(os.tmpdir(), 'cues-browser-'));
  chrome = spawn(CHROME, ['--headless=new', '--no-first-run', '--no-sandbox', '--remote-debugging-port=0',
    `--user-data-dir=${profile}`, 'about:blank'], { stdio: 'ignore' });
  // Its first start can be slow on a build server.
  await until(() => (devtools = devtoolsAddress()), 'Chrome did not start', 60000);
});

/** Read once, at the start: Chrome writes it to a file, and Windows can refuse a read while that file is in use. */
function devtoolsAddress() {
  try {
    const [port, rest] = fs.readFileSync(path.join(profile, 'DevToolsActivePort'), 'utf8').split('\n');
    return rest && `http://127.0.0.1:${port}/json`;
  } catch {
    return undefined;
  }
}

after(async () => {
  server.closeAllConnections();
  server.close();
  const exited = new Promise((resolve) => chrome.on('exit', resolve));
  chrome.kill();
  await exited;
  try {
    fs.rmSync(profile, { recursive: true, force: true, maxRetries: 10, retryDelay: 200 });
  } catch {
    // Chrome's helpers can still be writing. It is a temporary folder.
  }
});

beforeEach(() => {
  for (const body of bodies) earlier.add(JSON.parse(body).visit);
  bodies = [];
  down = false;
});

afterEach(async () => {
  for (const tab of tabs) await tab.leave();
});

/** Opens the page in a new tab and returns ways to use it. */
async function open(url = '/account', ready = '!!window.cues') {
  const tab = await (await fetch(`${devtools}/new?about:blank`, { method: 'PUT' })).json();
  const socket = new WebSocket(tab.webSocketDebuggerUrl);
  await new Promise((resolve) => socket.addEventListener('open', resolve));
  const waiting = new Map();
  socket.addEventListener('message', ({ data }) => {
    const message = JSON.parse(data);
    if (waiting.has(message.id)) waiting.get(message.id)(message.result);
  });
  const send = (method, params = {}) => new Promise((resolve) => {
    const id = waiting.size + 1;
    waiting.set(id, resolve);
    socket.send(JSON.stringify({ id, method, params }));
  });
  const run = async (expression) => {
    const { result, exceptionDetails } = await send('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true });
    assert.ok(!exceptionDetails, exceptionDetails?.exception?.description);
    return result.value;
  };
  await send('Page.navigate', { url: origin + url });
  for (let i = 0; !await run(`document.readyState === "complete" && ${ready}`); i++) assert.ok(i < 2000, 'The page did not load');
  const page = {
    run,
    /** A real mouse click, not element.click(). */
    async click(id) {
      const at = await run(`(({ x, y, width, height }) => ({ x: x + width / 2, y: y + height / 2 }))(document.getElementById('${id}').getBoundingClientRect())`);
      for (const type of ['mousePressed', 'mouseReleased']) {
        await send('Input.dispatchMouseEvent', { type, ...at, button: 'left', clickCount: 1 });
      }
    },
    type: (text) => send('Input.insertText', { text }),
    flush: () => run('window.cues.flush()'),
    async close() {
      tabs.delete(page);
      const closed = new Promise((resolve) => socket.addEventListener('close', resolve));
      await fetch(`${devtools}/close/${tab.id}`);
      await closed;
    },
    /** Closes the tab without the copy of its last steps that cues.js sends when a page is hidden. */
    async leave() {
      await run('navigator.sendBeacon = () => true; 0');
      await page.close();
    }
  };
  tabs.add(page);
  return page;
}

/** Clicks the button, runs the app's request, and returns what the app saw and the one answer recorded. */
async function answerTo(request) {
  const page = await open();
  await page.click('cancel');
  const app = await page.run(request);
  await page.flush();
  const answers = () => steps().filter((step) => step.kind === 'response');
  await until(() => answers().length, 'No answer was recorded');
  assert.equal(answers().length, 1);
  const { name, label, status, req } = answers()[0];
  return { app, answer: [name, label, status, req] };
}

const CLICKED = ['cancel-subscription', 'Cancel now'];
const post = (url) => `fetch('${url}', { method: 'POST' }).then((r) => r.text())`;
const xhr = (url) => `new Promise((resolve) => { const x = new XMLHttpRequest(); x.open('POST', '${url}'); x.onloadend = () => resolve(x.status + x.responseText); x.send(); })`;

test('a click and the answer to its request are recorded', async () => {
  assert.deepEqual(await answerTo(post('/api/200')), { app: 'body', answer: [...CLICKED, 200, 'req_200'] });
  assert.deepEqual(steps().map((step) => step.kind), ['view', 'click', 'response']);
});

test('time spent in a confirm box does not use up the two seconds', async () => {
  const page = await open();
  await page.run(`document.getElementById('cancel').onclick = () => {
    const end = Date.now() + 2500; while (Date.now() < end); // Blocks the page, as confirm() does.
    fetch('/api/500', { method: 'POST' });
  }; 0`);
  await page.click('cancel');
  await until(() => steps().some((step) => step.status === 500), 'The answer was not recorded');
});

test('a page without a token gets one, and an expired one is replaced before steps are lost', async () => {
  for (const url of ['/no-token', '/expired-token']) {
    bodies = [];
    const page = await open(url);
    await page.click('cancel');
    await page.flush();
    await until(() => steps().some((step) => step.kind === 'click'), `No click from ${url}`);
    await page.leave();
  }
});

test('a sign-in page is not taken for a token', async () => {
  const page = await open('/no-token/login-page');
  await page.click('cancel');
  await page.flush();
  await new Promise((resolve) => setTimeout(resolve, 500));
  assert.deepEqual(bodies, []);
  await page.run(`cues.setToken('')`);
  await page.click('other');
  await page.run(`cues.setToken('${token}')`);
  await until(() => steps().some((step) => step.kind === 'click'), 'The kept click was not sent');
  assert.deepEqual(steps().filter((step) => step.kind === 'click').map((step) => step.label), ['Close'], 'A click from before the sign-out was sent');
});

test('a lost connection is recorded and the app still gets its own error', async () => {
  assert.deepEqual(await answerTo(post('/lost') + '.catch((e) => e.name)'), { app: 'TypeError', answer: [...CLICKED, 0, undefined] });
});

test('XMLHttpRequest is recorded the same way', async () => {
  assert.deepEqual(await answerTo(xhr('/api/500')), { app: '500body', answer: [...CLICKED, 500, 'req_500'] });
});

test('a lost XMLHttpRequest is recorded', async () => {
  assert.deepEqual(await answerTo(xhr('/lost')), { app: '0', answer: [...CLICKED, 0, undefined] });
});

test('cancelled requests, reads and requests without a recent click are not answers', async () => {
  const page = await open();
  await page.click('cancel');
  await page.run(`(() => { const c = new AbortController(); const r = fetch('/slow', { method: 'POST', signal: c.signal }).catch(() => 0); c.abort(); return r; })()`);
  await page.click('cancel');
  await page.run(`new Promise((resolve) => { const x = new XMLHttpRequest(); x.open('POST', '/slow'); x.onloadend = () => resolve(0); x.send(); x.abort(); })`);
  await page.click('cancel');
  await page.run(`fetch('/api/500').then(() => new Promise((resolve) => setTimeout(resolve, 2100)))`);
  await page.run(post('/api/500'));
  await page.flush();
  await until(() => steps().length >= 4, 'A click was not recorded');
  assert.deepEqual(steps().map((step) => step.kind), ['view', 'click', 'click', 'click']);
});

test('a request to a third party neither counts as an answer nor takes the place of one', async () => {
  const elsewhere = origin.replace('127.0.0.1', 'localhost');
  assert.deepEqual(await answerTo(`fetch('${elsewhere}/lost', { method: 'POST' }).catch(() => ${post('/api/500')})`),
    { app: 'body', answer: [...CLICKED, 500, 'req_500'] });
});

test('a renewed session and the second try are recorded, not the renewal', async () => {
  const page = await open();
  await page.click('cancel');
  await page.run(`${post('/expired')}.then(() => ${post('/api/200')}).then(() => ${post('/expired')})`);
  await page.flush();
  await until(() => steps().length === 4, 'An answer is missing');
  assert.deepEqual(steps().slice(2).map((step) => step.status), [401, 500]);
});

test('an answer to one customer never lands in the trail of the next', async () => {
  const page = await open();
  await page.click('cancel');
  await page.run(`window.slow = fetch('/slow', { method: 'POST' }); cues.setToken('v1.' + btoa('ben\\n4000000000') + '.x'); window.slow.then(() => 0)`);
  await page.flush();
  await until(() => steps().length, 'Nothing was sent');
  assert.deepEqual(steps().map((step) => step.kind), ['view']);
});

test('a slow answer belongs to the click that asked for it', async () => {
  const page = await open();
  await page.click('cancel');
  await page.run(`window.slow = fetch('/slow', { method: 'POST' }); 0`);
  await page.click('other');
  await page.run(post('/api/404') + '.then(() => window.slow).then(() => 0)');
  await page.flush();
  await until(() => steps().length === 5, 'An answer is missing');
  assert.deepEqual(steps().filter((step) => step.kind === 'response').map((step) => [step.label, step.status]),
    [['Close', 404], ['Cancel now', 200]]);
});

test('closing the tab still delivers the last click', async () => {
  const page = await open();
  await page.click('cancel');
  await page.close();
  await until(() => steps().some((step) => step.kind === 'click'), 'The click was lost');
});

test('typed values, answers, page text and other buttons are never sent', async () => {
  const page = await open('/account?secret=hunter2');
  await page.click('note');
  await page.type('hunter2');
  await page.click('date');
  await page.type('hunter2');
  await page.click('picked');
  await page.click('why');
  await page.click('text');
  await page.click('outside');
  await page.click('bold');
  await page.flush();
  await until(() => steps().some((step) => step.kind === 'click'), 'The click was not recorded');
  assert.deepEqual(steps().map((step) => [step.kind, step.label]),
    [['view', undefined], ['change', 'Note'], ['click', undefined], ['change', undefined], ['click', undefined],
      ['change', 'Why?'], ['click', 'Cancel now']]);
  assert.doesNotMatch(bodies.join(), /hunter2|Jane|pricey|Balance|Outside/);
});

test('page changes inside a single-page app are recorded', async () => {
  const page = await open();
  await page.run(`history.pushState(null, '', '/account/plan'); history.replaceState(null, '', '/account/plan?x=1'); history.back();
    new Promise((resolve) => addEventListener('popstate', () => resolve(0)))`);
  await page.flush();
  await until(() => steps().length >= 3, 'A page is missing');
  assert.deepEqual(steps().map((step) => step.name), ['/account', '/account/plan', '/account']);
});

test('with the Cues server down the app works, and the steps arrive once it is back', async () => {
  down = true;
  const page = await open();
  await page.click('cancel');
  assert.equal(await page.run(post('/api/200')), 'body');
  await page.flush();
  await until(() => refused, 'Nothing was sent');
  assert.equal(steps().length, 0);
  down = false;
  await until(() => steps().length === 3, 'The steps did not arrive');
  assert.deepEqual(steps().map((step) => step.n), [1, 2, 3]);
});

test('the setup page says what is missing or wrong, and moves on when a step works', async () => {
  const at = (second) => new Date(Date.UTC(2026, 0, 1, 0, 0, second)).toISOString();
  signs = { allowedOrigins: ['https://app.example.com'] };
  const page = await open('/support/setup.html', 'document.getElementById("message").textContent.includes("SIGNATURE")');
  const becomes = async (expression, text) => {
    const deadline = Date.now() + 10000;
    for (let now; !(now = await page.run(expression)).includes(text);) {
      assert.ok(Date.now() < deadline, `Expected "${text}", not "${now}"`);
      await new Promise((resolve) => setTimeout(resolve, 50));
    }
  };
  const shows = (text) => becomes('document.getElementById("live").innerText', text);
  const moves = (text) => becomes('document.activeElement.textContent', text);
  assert.match(await page.run('document.getElementById("message").textContent'), new RegExp(`already running at ${origin}`));
  await page.run('document.querySelector("[data-go=\'1\']:not(.progress *)").click()');
  await shows('Waiting for your page...');
  signs.script = { origin: 'https://www.example.com', allowed: false, at: at(1) };
  await shows('https://www.example.com is not on the list.');
  signs.script = { origin: 'https://app.example.com', allowed: true, at: at(2) };
  await shows('Your page loads Cues.');
  await moves('Tell Cues who is signed in');
  signs.refusal = { reason: 'The token expired.', at: at(3) };
  await shows('The token expired.');
  signs.page = { account: 'ana', at: at(4) };
  await shows('Cues sees account ana.');
  await moves('Now click your button');
  signs.click = { name: 'cancel-subscription', label: 'Cancel', at: at(5) };
  await shows('“Cancel” was clicked. Waiting for your server’s answer...');
  signs.answer = { name: 'cancel-subscription', status: 200, requestId: 'req_1', at: at(5) };
  await moves('Your site is connected');
  assert.equal(await page.run('document.getElementById("trail").getAttribute("href")'), './?account=ana');
  await page.run('document.querySelector("#proof summary").click()');
  signs.save = { name: 'cancel-subscription', requestId: 'req_2', at: at(6) };
  await shows('A save arrived, but it matches no click yet.');
  signs.save.requestId = 'req_1';
  await shows('The save is recorded and tied to the click.');
});

test('the Node code on the setup page signs a token in the documented format', async () => {
  const page = await open('/support/setup.html', 'true');
  const code = (await page.run('document.querySelector("#token [data-code=node]").textContent')).replace(/^import .*$/m, '');
  let route;
  const sent = {};
  const process = { env: { CUES_SIGNING_SECRET: 'a secret' } };
  const { createHmac } = require('node:crypto');
  new Function('app', 'process', 'createHmac', code)({ get: (_, handler) => { route = handler; } }, process, createHmac);
  const res = { sendStatus: (status) => { sent.status = status; }, set: () => res, type: () => res, send: (text) => { sent.text = text; } };
  route({ session: {} }, res);
  assert.equal(sent.status, 401);
  route({ session: { accountId: 'ana' } }, res);
  const [version, data, signature] = sent.text.split('.');
  const [account, expiry] = Buffer.from(data, 'base64url').toString().split('\n');
  assert.deepEqual([version, account, signature], ['v1', 'ana', createHmac('sha256', 'a secret').update(`v1.${data}`).digest('base64url')]);
  assert.ok(Math.abs(expiry - Date.now() / 1000 - 43200) < 60);
});
