'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { cleanPath, cleanLabel, createRecorder, clickTarget, clickLabel, fieldLabel } = require('../src/cues.js');

test('cleanPath keeps only safe path segments', () => {
  assert.equal(cleanPath('/account/plan?email=jo@example.com#top'), '/account/plan');
  assert.equal(cleanPath('/users/jo@example.com/plan'), '/users/:email/plan');
  assert.equal(cleanPath('/users/jo%40example.com'), '/users/:email');
  assert.equal(cleanPath('/orders/4111111111111111'), '/orders/:num');
  assert.equal(cleanPath('/orders/123'), '/orders/123');
  assert.equal(cleanPath('/files/3f2b8c1e-9a4d-4f6b-8e2a-1c5d7e9f0a1b'), '/files/:id');
  assert.equal(cleanPath('//double//slashes/'), '/double/slashes');
  assert.equal(cleanPath(''), '/');
  assert.equal(cleanPath('/' + 'a'.repeat(500)).length, 200);
});

test('cleanLabel removes emails and long numbers', () => {
  assert.equal(cleanLabel('Confirm cancellation'), 'Confirm cancellation');
  assert.equal(cleanLabel('  Pay   now  '), 'Pay now');
  assert.equal(cleanLabel('Email jo@example.com a receipt'), 'Email [email] a receipt');
  assert.equal(cleanLabel('Card 4111 1111 1111 1111'), 'Card [number]');
  assert.equal(cleanLabel('Call 555-123-4567'), 'Call [number]');
  assert.equal(cleanLabel('Pay $14.99'), 'Pay $14.99');
  assert.equal(cleanLabel('x'.repeat(300)).length, 80);
  assert.equal(cleanLabel('   '), undefined);
  assert.equal(cleanLabel(null), undefined);
});

function fakeClock() {
  let time = 1_000_000;
  let nextId = 1;
  const timers = new Map();
  return {
    now: () => time,
    setTimer(fn, delay) {
      const id = nextId++;
      timers.set(id, { fn, at: time + delay });
      return id;
    },
    clearTimer(id) {
      timers.delete(id);
    },
    async advance(ms) {
      time += ms;
      for (const [id, timer] of [...timers]) {
        if (timer.at <= time) {
          timers.delete(id);
          timer.fn();
        }
      }
      await new Promise((resolve) => setImmediate(resolve));
    }
  };
}

function setup(statuses = [], token = 'token-1') {
  const clock = fakeClock();
  const sent = [];
  const beacons = [];
  const logs = [];
  const recorder = createRecorder({
    endpoint: 'https://cues.test/v1/steps',
    token,
    visit: 'visit-test-1',
    now: clock.now,
    setTimer: clock.setTimer,
    clearTimer: clock.clearTimer,
    log: (message) => logs.push(message),
    transport: {
      post(url, body) {
        sent.push(JSON.parse(body));
        return Promise.resolve(statuses.length ? statuses.shift() : 200);
      },
      beacon(url, body) {
        beacons.push(JSON.parse(body));
        return true;
      }
    }
  });
  return { clock, sent, beacons, logs, recorder };
}

test('steps are numbered and sent together after five seconds', async () => {
  const { clock, sent, recorder } = setup();

  recorder.push({ kind: 'view', name: '/' });
  recorder.push({ kind: 'click', name: 'cancel-confirm' });
  await clock.advance(4999);
  assert.equal(sent.length, 0);

  await clock.advance(1);
  assert.equal(sent.length, 1);
  assert.deepEqual(sent[0].steps.map((s) => s.n), [1, 2]);
  assert.equal(sent[0].v, 1);
  assert.equal(sent[0].token, 'token-1');
  assert.equal(sent[0].visit, 'visit-test-1');
  assert.equal(recorder.pending(), 0);
});

test('urgent steps are sent right away', async () => {
  const { clock, sent, recorder } = setup();

  recorder.push({ kind: 'response', name: 'cancel-confirm', status: 500 }, true);
  await clock.advance(0);

  assert.equal(sent.length, 1);
});

test('failed sends are retried, then dropped so the server sees a gap', async () => {
  const { clock, sent, logs, recorder } = setup([503, 0, 429, 503]);

  recorder.push({ kind: 'view', name: '/' }, true);
  await clock.advance(0);
  await clock.advance(2000);
  await clock.advance(4000);
  await clock.advance(8000);

  assert.equal(sent.length, 4);
  assert.equal(recorder.pending(), 0);
  assert.match(logs.at(-1), /Dropped 1 steps/);
});

test('a refused token stops sending until a new one is set', async () => {
  const { clock, sent, recorder } = setup([401]);

  recorder.push({ kind: 'view', name: '/' }, true);
  await clock.advance(0);
  recorder.push({ kind: 'view', name: '/next' }, true);
  await clock.advance(10000);
  assert.equal(sent.length, 1);

  recorder.setToken('token-2');
  await clock.advance(0);
  assert.equal(sent.length, 2);
  assert.equal(sent[1].token, 'token-2');
});

test('without a token, steps wait until one is set', async () => {
  const { clock, sent, recorder } = setup([], null);

  recorder.push({ kind: 'view', name: '/' }, true);
  await clock.advance(10000);
  assert.equal(sent.length, 0);
  assert.equal(recorder.pending(), 1);

  recorder.setToken('token-2');
  await clock.advance(0);
  assert.equal(sent.length, 1);
  assert.equal(sent[0].token, 'token-2');
});

test('a token set while steps wait is used right away', async () => {
  const { clock, sent, recorder } = setup([], null);

  recorder.push({ kind: 'view', name: '/' });
  recorder.setToken('token-2');
  await clock.advance(0);

  assert.equal(sent.length, 1);
  assert.equal(sent[0].token, 'token-2');
});

function tokenFor(account) {
  return 'v1.' + Buffer.from(account + '\n1800000000').toString('base64url') + '.signature';
}

test('steps never move to another account that signs in on the same page', async () => {
  const { clock, sent, recorder } = setup([], tokenFor('ana'));

  recorder.push({ kind: 'click', name: 'pay' });
  recorder.setToken(null);
  recorder.push({ kind: 'click', name: 'sign-in' });
  recorder.setToken(tokenFor('ben'));
  recorder.push({ kind: 'view', name: '/' });
  await clock.advance(5000);

  assert.equal(sent.length, 1);
  assert.equal(sent[0].token, tokenFor('ben'));
  assert.deepEqual(sent[0].steps.map((s) => [s.n, s.name]), [[1, '/']]);
});

test('a switch during a send still sends steps of the new account', async () => {
  const { clock, sent, recorder } = setup([], tokenFor('ana'));

  recorder.push({ kind: 'click', name: 'pay' }, true);
  recorder.setToken(tokenFor('ben'));
  recorder.push({ kind: 'view', name: '/' });
  await clock.advance(0);
  await clock.advance(0);

  assert.deepEqual(sent.map((b) => [b.token, b.steps.map((s) => s.name)]),
    [[tokenFor('ana'), ['pay']], [tokenFor('ben'), ['/']]]);
});

test('a fresh token for the same account keeps its waiting steps', async () => {
  const { clock, sent, recorder } = setup([], tokenFor('ana'));

  recorder.push({ kind: 'click', name: 'pay' });
  recorder.setToken(tokenFor('ana'));
  await clock.advance(0);

  assert.equal(sent.length, 1);
  assert.deepEqual(sent[0].steps.map((s) => s.name), ['pay']);
});

test('leaving the page sends everything by beacon', async () => {
  const { beacons, recorder } = setup();

  for (let i = 0; i < 120; i++) recorder.push({ kind: 'view', name: '/' + i });
  recorder.flush(true);

  assert.deepEqual(beacons.map((b) => b.steps.length), [50, 50, 20]);
  assert.equal(recorder.pending(), 0);
});

test('step ids are unique', () => {
  const { recorder, beacons } = setup();

  for (let i = 0; i < 50; i++) recorder.push({ kind: 'view', name: '/' });
  recorder.flush(true);

  const ids = new Set(beacons[0].steps.map((s) => s.id));
  assert.equal(ids.size, 50);
});

function element({ tag = 'BUTTON', type, attrs = {}, text, legend, inFieldset = true } = {}) {
  const el = {
    tagName: tag,
    type,
    innerText: text,
    getAttribute: (name) => (name in attrs ? attrs[name] : null),
    hasAttribute: (name) => name in attrs,
    closest(selector) {
      if (selector === '[data-cues]') return 'data-cues' in attrs ? el : null;
      if (selector === 'fieldset' && inFieldset) {
        return { querySelector: () => (legend === undefined ? null : { innerText: legend }) };
      }
      return null;
    }
  };
  return el;
}

const BUTTON_INPUT = /^(button|submit|reset|image)$/;

/** A tagged element with children, enough of the DOM for clickTarget. */
function tree(el, parent) {
  const isButton = () => /^(BUTTON|A|SUMMARY)$/.test(el.tagName) || el.role === 'button'
    || (el.tagName === 'INPUT' && BUTTON_INPUT.test(el.type));
  el.closest = (selector) => ((selector === '[data-cues]' ? el.tagged : isButton()) ? el : parent ? parent.closest(selector) : null);
  el.contains = (other) => other === el || (el.children || []).some((child) => child.contains(other));
  el.querySelector = () => (el.children || []).find((child) => child.closest('button') === child || child.field) || null;
  (el.children || []).forEach((child) => tree(child, el));
  return el;
}

test('inside a wrapper, clicks on buttons and links are recorded and nothing else is', () => {
  const icon = { tagName: 'SVG' };
  const button = { tagName: 'BUTTON', children: [icon] };
  const submit = { tagName: 'INPUT', type: 'submit' };
  const text = { tagName: 'P' };
  const radio = { tagName: 'INPUT', type: 'radio', field: true };
  const label = { tagName: 'LABEL', children: [radio] };
  const outsideLink = { tagName: 'A', children: [{ tagName: 'DIV', tagged: true, children: [{ tagName: 'SPAN' }] }] };
  const wrapper = tree({ tagName: 'DIV', tagged: true, children: [button, submit, text, label] });
  tree(outsideLink);

  assert.equal(clickTarget(icon), button);
  assert.equal(clickTarget(submit), submit);
  assert.equal(clickTarget(tree({ tagName: 'BUTTON' })), null);
  assert.equal(clickTarget(null), null);
  const custom = tree({ tagName: 'SL-BUTTON', tagged: true });
  assert.equal(clickTarget(custom), custom);
  for (const element of [wrapper, text, label, radio, outsideLink.children[0].children[0]]) assert.equal(clickTarget(element), null);
});

test('a click never records what was typed', () => {
  const custom = element({ tag: 'SL-INPUT', text: 'Thanks Jane Doe' });
  assert.equal(clickLabel({ ...custom, value: 'typed-secret', querySelector: () => null }), null);
  assert.equal(clickLabel({ ...element({ text: 'Too expensive', attrs: { role: 'radio' } }), querySelector: () => null }), null);
  const editor = { ...element({ tag: 'DIV', text: 'typed-secret' }), querySelector: () => null };
  assert.equal(clickLabel({ ...editor, isContentEditable: true }), null);
  assert.equal(clickLabel({ ...editor, querySelector: () => ({}) }), null);
  assert.equal(clickLabel({ ...editor, innerText: 'Cancel subscription' }), 'Cancel subscription');
  assert.equal(clickLabel({ ...element({ tag: 'INPUT', type: 'submit' }), value: 'Pay now' }), 'Pay now');
});

test('a changed field is named without its value or its own label text', () => {
  const radio = { tag: 'INPUT', type: 'radio', text: 'Too expensive', attrs: { 'data-cues': 'reason', 'aria-label': 'Too expensive' } };
  assert.equal(fieldLabel(element({ ...radio, legend: 'Why are you leaving?' })), 'Why are you leaving?');
  assert.equal(fieldLabel(element({ ...radio })), null);
  assert.equal(fieldLabel(element({ ...radio, inFieldset: false })), null);
  assert.equal(fieldLabel(element({ ...radio, type: 'checkbox', legend: 'Topics' })), 'Topics');
  assert.equal(fieldLabel(element({ tag: 'INPUT', type: 'text', legend: 'Card', attrs: { 'aria-label': 'Card number' } })), 'Card number');
  assert.equal(fieldLabel(element({ tag: 'SELECT', legend: 'Plan', attrs: {} })), null);
  const labelled = (around) => ({ ...element({ tag: 'SELECT' }), labels: [{ innerText: 'New plan', querySelector: () => around }] });
  assert.equal(fieldLabel(labelled(null)), 'New plan');
  assert.equal(fieldLabel(labelled({})), null);
});
