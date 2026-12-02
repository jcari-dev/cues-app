'use strict';

// Wires the example app and draws the support console from what the stand-in server stores.
// The flow sits in one data-cues wrapper; the real Cues script records it on its own.
(function () {
  const $ = (id) => document.getElementById(id);
  const time = new Intl.DateTimeFormat(undefined, { hour: 'numeric', minute: '2-digit', second: '2-digit' });
  const server = window.demoServer;
  let tampered = false;

  function el(tag, attrs, ...children) {
    const node = document.createElement(tag);
    for (const [key, value] of Object.entries(attrs || {})) {
      if (value !== undefined && value !== null) node.setAttribute(key, value);
    }
    node.append(...children.flat().filter((child) => child !== null && child !== undefined));
    return node;
  }

  function hint(id) {
    document.querySelectorAll('.hint').forEach((node) => node.classList.remove('hint'));
    if (id) $(id).classList.add('hint');
  }

  function pulse() {
    const node = $('pulse');
    node.classList.remove('go');
    void node.offsetWidth;
    node.classList.add('go');
  }

  function describe(step) {
    switch (step.kind) {
      case 'view':
        return { what: ['Opened the subscription page'] };
      case 'click':
        return { what: ['Clicked ', el('b', null, `“${step.label || 'a button'}”`)] };
      case 'change':
        return { what: ['Changed ', el('b', null, `“${step.label || 'a field'}”`), el('small', null, 'value not recorded')] };
      case 'response': {
        const ok = step.status < 400;
        return {
          tone: ok ? 'ok' : 'fail',
          what: [ok ? 'Server accepted it' : 'Server failed', el('small', null, step.requestId || '')],
          tag: el('span', { class: ok ? 'tag tag-ok' : 'tag tag-fail' }, String(step.status))
        };
      }
      case 'event':
        return {
          tone: 'ok',
          what: ['Server saved the cancellation', el('small', null, step.requestId || '')],
          tag: el('span', { class: 'tag tag-server' }, 'server record')
        };
      default:
        return { what: [step.name] };
    }
  }

  function verdict(steps, chain) {
    if (!chain.intact) {
      return {
        tone: 'broken',
        title: 'This record was changed after it was saved.',
        detail: `Step ${chain.brokenAt} no longer matches its seal, so support knows not to trust this trail.`
      };
    }
    const { beats, failed, saved, last, accepted } = attempt(steps);
    if (!last) {
      return { tone: 'idle', title: 'Waiting for the customer to click something.', detail: "Watch the customer's screen." };
    }
    if (saved) {
      return {
        tone: 'ok',
        title: 'Cancel subscription: completed.',
        detail: `The server recorded the save at ${time.format(new Date(saved.at))}, request ${saved.requestId}.`
      };
    }
    if (failed) {
      return {
        tone: 'fail',
        title: `Cancel subscription: failed at “${failed.label}”.`,
        detail: `The customer did try to cancel. The server answered ${failed.answer.status} at ${time.format(new Date(failed.answer.at))}, request ${failed.answer.requestId}.`
      };
    }
    if (left && !accepted) {
      return {
        tone: 'unclear',
        title: `Cancel subscription: stopped after “${last}”.`,
        detail: 'Nothing came after that. No save was recorded.'
      };
    }
    return { tone: 'idle', title: `Clicked “${last}”.`, detail: beats.length > 1 ? 'The customer is still in the cancel flow.' : 'The customer started the cancel flow.' };
  }

  // The latest try: what was clicked under the one data-cues name, until the server's event with
  // that name. A failed step stays failed until the same step works.
  function attempt(steps) {
    let beats = new Map();
    let saved = null;
    let failed = null;
    let last = null;
    let accepted = false;
    for (const step of steps) {
      if (step.kind === 'click') {
        if (saved) { beats = new Map(); saved = null; failed = null; }
        last = step.label;
        accepted = false;
        if (!beats.has(last)) beats.set(last, { label: last, answer: null });
      } else if (step.kind === 'response' && last && !saved) {
        const beat = beats.get(last);
        beat.answer = step;
        accepted = step.status > 0 && step.status < 400;
        if (!accepted) failed = beat;
        else if (failed === beat) failed = null;
      } else if (step.kind === 'event' && last) {
        saved = step;
        failed = null;
        // A browser's answer may be stored after the save it belongs to.
        for (const beat of beats.values()) beat.answer = null;
      }
    }
    return { beats: [...beats.values()], failed, saved, last, accepted };
  }

  function renderJourney(steps, chain) {
    const { beats, failed, saved, last, accepted } = attempt(steps);
    const [state, status] = !chain.intact ? ['broken', 'Record changed, not trusted']
      : !last ? ['idle', 'Not started']
      : saved ? ['done', 'Saved']
      : failed ? ['fail', 'Failed']
      : left && !accepted ? ['stopped', 'Stopped'] : ['active', 'In progress'];
    $('journey').dataset.state = state;
    $('journey-status').textContent = status;
    $('journey-steps').replaceChildren(...beats.map((beat) =>
      el('li', { 'data-state': beat === failed ? 'fail' : 'done' }, beat.label)),
    el('li', { 'data-state': saved ? 'done' : 'todo' }, saved || state === 'active' || state === 'idle' ? 'Saved' : 'Save not recorded'));
  }

  // The customer closed the tab and nothing came after: the demo's stand-in for 30 quiet minutes.
  let leftAt = null;
  let left = false;
  let latest = { steps: [], chain: { intact: true, checked: 0 } };

  function render({ steps, chain }) {
    latest = { steps, chain };
    left = leftAt !== null && !steps.some((step) => step.kind === 'click' && step.at > leftAt);
    const ordered = steps.slice().sort((a, b) => a.at.localeCompare(b.at) || a.seq - b.seq);
    $('timeline').replaceChildren(...ordered.map((step) => {
      const view = describe(step);
      return el('li', { class: 'entry', 'data-kind': step.kind, 'data-tone': view.tone, 'data-changed': step.changed ? 'true' : null },
        el('time', null, time.format(new Date(step.at))),
        el('span', { class: 'node' }),
        el('span', { class: 'what' }, view.what),
        view.tag || el('span'));
    }));
    $('timeline').scrollTop = $('timeline').scrollHeight;

    const v = verdict(steps, chain);
    const box = $('verdict');
    if (box.dataset.tone !== v.tone || $('verdict-title').textContent !== v.title) {
      box.classList.remove('flash');
      void box.offsetWidth;
      box.classList.add('flash');
    }
    box.dataset.tone = v.tone;
    $('verdict-title').textContent = v.title;
    $('verdict-detail').textContent = v.detail;

    const seal = $('seal');
    seal.dataset.intact = String(chain.intact);
    seal.classList.toggle('active', steps.length > 0);
    $('seal-text').textContent = !steps.length ? 'No steps yet'
      : chain.intact ? `Sealed: ${chain.checked} steps, no edits since they were recorded`
      : `Seal broken at step ${chain.brokenAt}`;
    $('tamper').hidden = tampered || !steps.some((step) => step.kind === 'response');
    renderJourney(ordered, chain);
    if (steps.length) pulse();
  }

  function showMessage(text, tone) {
    $('app-message').textContent = text;
    $('app-message').dataset.tone = tone;
    $('app-message').hidden = false;
  }

  function resetApp() {
    $('step-cancel').hidden = false;
    $('step-survey').hidden = true;
    $('step-confirm').hidden = true;
    $('reason').checked = false;
    $('app-message').hidden = true;
    $('plan-state').textContent = 'Active';
    delete $('plan-state').dataset.state;
    $('tab-closed').hidden = true;
    hint('cancel');
  }

  $('close-tab').addEventListener('click', () => {
    window.cues.flush();
    leftAt = new Date().toISOString();
    $('tab-note').textContent = 'The customer closed the tab.';
    $('tab-closed').hidden = false;
    hint(null);
    render(latest);
  });

  $('tab-closed').addEventListener('click', resetApp);

  $('cancel').addEventListener('click', () => {
    $('step-cancel').hidden = true;
    $('step-survey').hidden = false;
    $('app-message').hidden = true;
    hint('survey');
    window.cues.flush();
  });

  $('survey').addEventListener('click', () => {
    $('step-survey').hidden = true;
    $('step-confirm').hidden = false;
    hint('confirm');
    window.cues.flush();
  });

  $('back').addEventListener('click', () => {
    resetApp();
    window.cues.flush();
  });

  let confirming = Promise.resolve();
  $('confirm').addEventListener('click', () => { confirming = confirmCancel(); });

  async function confirmCancel() {
    const button = $('confirm');
    button.disabled = true;
    hint(null);
    window.cues.flush();
    try {
      const response = await fetch('https://example-app.com/api/subscription/cancel', { method: 'POST' });
      $('step-confirm').hidden = true;
      if (response.ok) {
        $('plan-state').textContent = 'Cancelled';
        $('plan-state').dataset.state = 'cancelled';
        showMessage('Your subscription is cancelled.', 'ok');
      } else {
        $('step-cancel').hidden = false;
        showMessage('Something went wrong. Please try again later.', 'fail');
      }
    } finally {
      button.disabled = false;
      window.cues.flush();
      // On narrow screens the console sits below the app. Scroll to it only for the visitor's
      // own clicks: the autoplay never moves the page.
      if (!playing && window.matchMedia('(max-width: 900px)').matches) {
        setTimeout(() => $('console').scrollIntoView({ behavior: 'smooth', block: 'start' }), 400);
      }
    }
  }

  $('tamper').addEventListener('click', () => {
    tampered = true;
    server.tamper();
  });

  document.querySelectorAll('[data-mode]').forEach((button) => {
    button.addEventListener('click', () => setMode(button.dataset.mode));
  });

  function setMode(mode) {
    document.querySelectorAll('[data-mode]').forEach((button) => button.setAttribute('aria-checked', String(button.dataset.mode === mode)));
    server.setMode(mode);
  }

  // Autoplay: a cursor plays the customer once so visitors get the idea without clicking.
  // Any real click on the page hands control back to the visitor.
  let run = 0;
  let playing = false;
  const cursor = $('cursor');
  const app = cursor.parentElement;
  const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

  function moveCursor(x, y) {
    cursor.style.transform = `translate(${Math.round(x)}px, ${Math.round(y)}px)`;
  }

  function aimAt(id) {
    const a = app.getBoundingClientRect();
    const r = $(id).getBoundingClientRect();
    moveCursor(r.left - a.left + r.width * 0.55, r.top - a.top + r.height * 0.5);
  }

  async function press(id) {
    cursor.classList.add('press');
    await sleep(140);
    $(id).click();
    await sleep(160);
    cursor.classList.remove('press');
  }

  function stopAutoplay() {
    run += 1;
    playing = false;
    cursor.classList.remove('shown', 'press');
  }

  function yourTurn() {
    $('your-turn').hidden = false;
    hint(null);
    $('next').classList.add('call');
    // Dock the invite to the bottom of the screen instead of scrolling the page to it.
    $('next').parentElement.classList.add('docked');
  }

  async function autoplay() {
    const mine = ++run;
    const alive = () => mine === run;
    playing = true;
    $('your-turn').hidden = true;
    cursor.hidden = false;
    const a = app.getBoundingClientRect();
    cursor.style.transition = 'none';
    moveCursor(a.width * 0.78, a.height * 0.92);
    void cursor.offsetWidth;
    cursor.style.transition = '';
    // Time to read the headline before the cursor moves.
    await sleep(2000); if (!alive()) return;
    cursor.classList.add('shown');
    aimAt('cancel');
    await sleep(850); if (!alive()) return;
    await press('cancel'); if (!alive()) return;
    await sleep(700); if (!alive()) return;
    aimAt('reason');
    await sleep(750); if (!alive()) return;
    await press('reason'); if (!alive()) return;
    aimAt('survey');
    await sleep(750); if (!alive()) return;
    await press('survey'); if (!alive()) return;
    // The survey felt like the last step, so the customer closes the tab before the final confirm.
    await sleep(1400); if (!alive()) return;
    aimAt('close-tab');
    await sleep(850); if (!alive()) return;
    await press('close-tab'); if (!alive()) return;
    cursor.classList.remove('shown');
    await sleep(1800); if (!alive()) return;
    $('tab-note').textContent = 'Ten days later, the plan renews: $14.99 charged.';
    await sleep(2200); if (!alive()) return;
    $('tab-note').textContent = 'They email support: “I cancelled! Why was I charged?”';
    await sleep(1600); if (!alive()) return;
    stopAutoplay();
    yourTurn();
  }

  // Capture phase, so the visitor's own click takes over before any button acts on it.
  document.addEventListener('click', (event) => {
    if (event.isTrusted && playing) stopAutoplay();
  }, true);

  $('reset').addEventListener('click', async () => {
    stopAutoplay();
    $('next').parentElement.classList.remove('docked');
    tampered = false;
    leftAt = null;
    setMode('fail');
    resetApp();
    await server.reset();
    autoplay();
  });

  server.onChange(render);
  $('account').textContent = `Account ${server.account}`;
  resetApp();
  server.signToken().then((token) => {
    window.cues.setToken(token);
    if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) autoplay();
  });
})();
