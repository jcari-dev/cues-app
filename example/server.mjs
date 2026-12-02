// A sample subscription app connected to Cues. Needs Node 20.6 or later, no packages.
//
// Before starting Cues:
//   1. Add http://localhost:3000 to CUES_ALLOWED_ORIGINS in .env.
//   2. Copy example/config/journeys.json to config/journeys.json and set
//      CUES_JOURNEYS_FILE=/config/journeys.json in .env.
//
// Then, from the repository root:
//   node --env-file=.env example/server.mjs
// Open http://localhost:3000/account/plan. Set FAIL=1 to make every cancellation
// answer 500. CUES_URL defaults to http://localhost:8080.
//
// Nothing is saved to disk: restart the app to get the subscription back.
import { createHash, createHmac, randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';

const {
  CUES_URL = 'http://localhost:8080',
  CUES_SIGNING_SECRET: signingSecret,
  CUES_SERVER_KEY: serverKey,
  FAIL,
} = process.env;
if (!signingSecret || !serverKey) throw new Error('Set CUES_SIGNING_SECRET and CUES_SERVER_KEY');

const customer = 'customer-1001'; // A real app reads this from the signed-in session.
const template = readFileSync(new URL('index.html', import.meta.url), 'utf8');
const integrity = await scriptIntegrity();
let cancellation = null;

// Computed at startup to keep the sample simple. In production, put the known hash in
// your configuration, so a script changed on the server is refused.
async function scriptIntegrity() {
  const response = await fetch(`${CUES_URL}/cues.js`);
  if (!response.ok) throw new Error(`Could not load cues.js: ${response.status}`);
  const script = Buffer.from(await response.arrayBuffer());
  return `sha384-${createHash('sha384').update(script).digest('base64')}`;
}

function cuesToken(account, hours = 12) {
  const expires = Math.floor(Date.now() / 1000 + hours * 3600);
  const payload = Buffer.from(`${account}\n${expires}`).toString('base64url');
  const signature = createHmac('sha256', signingSecret).update(`v1.${payload}`).digest('base64url');
  return `v1.${payload}.${signature}`;
}

// A Cues outage must never break a cancellation, so a failure is only logged.
async function recordEvent(name, requestId, data) {
  try {
    const response = await fetch(`${CUES_URL}/v1/server-events`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', authorization: `Bearer ${serverKey}` },
      body: JSON.stringify({ id: randomUUID(), account: customer, name, requestId, data }),
      signal: AbortSignal.timeout(5000),
    });
    if (!response.ok) throw new Error(`Cues answered ${response.status}: ${await response.text()}`);
  } catch (error) {
    console.error('Could not record the server event:', error.message);
  }
}

function page() {
  const values = { CUES_URL, integrity, token: cuesToken(customer), cancelled: String(!!cancellation) };
  return template.replace(/{{(\w+)}}/g, (_, key) => values[key]);
}

async function cancel(request, requestId) {
  if (!request.headers['content-type']?.startsWith('application/json')) return 415;
  let body = '';
  for await (const chunk of request) {
    body += chunk;
    if (body.length > 1000) return 413;
  }
  if (FAIL === '1') return 500;
  if (!cancellation) {
    try {
      cancellation = { reason: JSON.parse(body).reason }; // Kept by this app, never sent to Cues.
    } catch {
      return 400;
    }
    await recordEvent('cancellation-saved', requestId, { plan: 'monthly' });
  }
  return 200;
}

createServer(async (request, response) => {
  const requestId = `req_${randomUUID()}`;
  response.setHeader('x-request-id', requestId);
  const route = `${request.method} ${request.url.split('?')[0]}`;
  if (route === 'GET /') return response.writeHead(302, { location: '/account/plan' }).end();
  if (route === 'GET /account/plan') {
    response.writeHead(200, { 'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store' });
    return response.end(page());
  }
  const status = route === 'POST /account/cancel' ? await cancel(request, requestId) : 404;
  console.log(route, status, requestId);
  response.writeHead(status).end();
}).listen(3000, 'localhost', () => console.log('Open http://localhost:3000/account/plan'));
