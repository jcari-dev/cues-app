'use strict';

// A stand-in for the Cues server and the example app's backend, running inside this page. It does
// the same things the real server does, on a smaller scale: it signs and checks tokens with
// HMAC-SHA256, chains every stored step with SHA-256, and verifies the chain on every read.
// It must load before cues.js, because the script keeps the fetch it finds when it starts.
(function () {
  const encoder = new TextEncoder();
  const ACCOUNT = '5120';
  const secret = crypto.getRandomValues(new Uint8Array(32));
  const ledger = [];
  const listeners = [];
  let mode = 'fail';

  function base64url(bytes) {
    let text = '';
    for (const byte of new Uint8Array(bytes)) text += String.fromCharCode(byte);
    return btoa(text).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
  }

  function hex(bytes) {
    return Array.from(new Uint8Array(bytes), (byte) => byte.toString(16).padStart(2, '0')).join('');
  }

  async function hmac(message) {
    const key = await crypto.subtle.importKey('raw', secret, { name: 'HMAC', hash: 'SHA-256' }, false, ['sign']);
    return base64url(await crypto.subtle.sign('HMAC', key, encoder.encode(message)));
  }

  /** Same format as the real server: v1.<account and expiry>.<signature>. */
  async function signToken(account) {
    const payload = base64url(encoder.encode(`${account}\n${Math.floor(Date.now() / 1000) + 3600}`));
    return `v1.${payload}.${await hmac(`v1.${payload}`)}`;
  }

  async function verifyToken(token) {
    const parts = String(token || '').split('.');
    if (parts.length !== 3 || parts[0] !== 'v1') return null;
    if (await hmac(`v1.${parts[1]}`) !== parts[2]) return null;
    const [account, expires] = atob(parts[1].replace(/-/g, '+').replace(/_/g, '/')).split('\n');
    return Number(expires) * 1000 > Date.now() ? account : null;
  }

  async function hashStep(step, previous) {
    const fields = [previous, step.seq, step.source, step.kind, step.name, step.label, step.status, step.requestId, step.at]
      .map((value) => (value === undefined || value === null ? '\u0000' : String(value)));
    return hex(await crypto.subtle.digest('SHA-256', encoder.encode(fields.join('\u001f'))));
  }

  async function append(step) {
    const previous = ledger.length ? ledger[ledger.length - 1].hash : '0'.repeat(64);
    const stored = { ...step, seq: ledger.length + 1, prevHash: previous };
    stored.hash = await hashStep(stored, previous);
    ledger.push(stored);
  }

  async function verifyChain() {
    let previous = '0'.repeat(64);
    for (const step of ledger) {
      if (step.prevHash !== previous || await hashStep(step, previous) !== step.hash) {
        return { intact: false, checked: ledger.length, brokenAt: step.seq };
      }
      previous = step.hash;
    }
    return { intact: true, checked: ledger.length };
  }

  async function notify() {
    const chain = await verifyChain();
    for (const listener of listeners) listener({ steps: ledger.slice(), chain });
  }

  function json(body, status, headers) {
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json', ...headers } });
  }

  function requestId() {
    return `req_${hex(crypto.getRandomValues(new Uint8Array(4)))}`;
  }

  const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

  async function handle(path, init) {
    if (path.endsWith('/v1/steps')) {
      const batch = JSON.parse(init.body);
      const account = await verifyToken(batch.token);
      if (!account) return json({ error: 'The token is not valid.' }, 401);
      for (const step of batch.steps) {
        await append({ source: 'browser', kind: step.kind, name: step.name, label: step.label, status: step.status,
          requestId: step.req, at: new Date(step.t || Date.now()).toISOString() });
      }
      await notify();
      return json({ accepted: batch.steps.length }, 200);
    }
    if (path.endsWith('/api/subscription/cancel')) {
      await wait(450);
      const id = requestId();
      if (mode === 'fail') return json({ error: 'The billing service did not answer.' }, 500, { 'x-request-id': id });
      // A real backend records what it actually did, which is the strongest evidence in a dispute.
      await append({ source: 'server', kind: 'event', name: 'cancel-subscription', requestId: id, at: new Date().toISOString() });
      return json({ status: 'cancelled' }, 200, { 'x-request-id': id });
    }
    return json({ error: 'Not found' }, 404);
  }

  window.fetch = async function (input, init) {
    const url = typeof input === 'string' ? input : input.url;
    return handle(new URL(url, 'https://example-app.com').pathname, init || {});
  };

  window.demoServer = {
    account: ACCOUNT,
    signToken: () => signToken(ACCOUNT),
    setMode: (next) => { mode = next; },
    onChange: (listener) => listeners.push(listener),
    /** Changes a stored step without re-sealing it, the way someone editing the database would. */
    tamper: async () => {
      const target = ledger.find((step) => step.kind === 'response') || ledger[ledger.length - 1];
      if (!target) return;
      target.status = target.status >= 400 ? 200 : 500;
      target.changed = true;
      await notify();
    },
    reset: async () => { ledger.length = 0; await notify(); }
  };
})();
