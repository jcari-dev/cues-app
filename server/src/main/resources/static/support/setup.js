'use strict';

(function () {
  const $ = (id) => document.getElementById(id);
  const all = (selector) => [...document.querySelectorAll(selector)];
  const onServer = location.pathname.startsWith('/support/'); // Otherwise the demo site shows this page, with no server behind it.
  const server = onServer ? location.origin : 'https://cues.example.com';
  const codes = all('pre').map((pre) => [pre, pre.textContent]);
  let guide = '';
  let step = 0;
  let passed = 0; // The last step that worked, so going back to it does not jump ahead again.
  let timer;

  function flow() {
    return $('flow').value.toLowerCase().replace(/[^a-z0-9._-]+/g, '-').replace(/^[^a-z0-9]+|-+$/g, '') || 'cancel-subscription';
  }

  function fill() {
    for (const [pre, text] of codes) pre.textContent = text.replaceAll('__CUES__', server).replaceAll('__FLOW__', flow());
    $('message').textContent = `Add Cues to this app. Cues is already running at ${server}. Record the flow "${flow()}".\n\n`
      + guide.replaceAll('CUES_URL', server).replaceAll('cancel-subscription', flow());
  }

  function language(name) {
    for (const select of all('[data-language]')) select.value = name;
    for (const pre of all('[data-code]')) pre.hidden = pre.dataset.code !== name;
  }

  /** What the page says for a step: how it looks, the headline, a hint, and whether the step is done. */
  function status(signs, wanted) {
    const { script, refusal, page, click, answer, save, allowedOrigins } = signs;
    const later = (a, b) => a && (!b || Date.parse(a.at) > Date.parse(b.at));
    if (!page && !script) return ['wait', 'Waiting for your page...', 'Open it once the code is in.'];
    if (later(script, page) && !script.allowed) {
      return ['bad', `${script.origin} is not on the list.`, `Cues only accepts ${allowedOrigins.join(', ') || 'sites you list'}. Change CUES_ALLOWED_ORIGINS in .env, then run setup again.`];
    }
    if (wanted === 1) return ['ok', 'Your page loads Cues.', ''];
    if (later(refusal, page)) return ['bad', 'Cues refused what your site sent.', refusal.reason];
    if (!page) return ['wait', 'Waiting for someone signed in...', `Open your site signed in. Still waiting? ${script.origin}/cues-token should show a line that starts with v1.`];
    if (wanted === 2) return ['ok', `Cues sees account ${page.account}.`, ''];
    if (wanted === 3) {
      if (!click) return ['wait', 'Waiting for a click...', `Your button must be inside the div with data-cues="${flow()}".`];
      const clicked = `“${click.label || click.name}” was clicked`;
      if (!answer || later(click, answer)) return ['wait', `${clicked}. Waiting for your server’s answer...`, 'It must be sent with fetch or XMLHttpRequest, and not as a GET.'];
      return ['ok', `${clicked}, and your server answered ${answer.status}.`, ''];
    }
    if (!save) return ['wait', 'Waiting for a save...', 'Go through it on your site again.'];
    return answer && save.requestId === answer.requestId ? ['ok', 'The save is recorded and tied to the click.', '']
      : ['bad', 'A save arrived, but it matches no click yet.', 'Send the same id in x-request-id. If your API is on another origin, expose that header.'];
  }

  function show([tone, title, hint]) {
    const live = $('live');
    const [strong, small] = live.children;
    if (strong.textContent === title && small.textContent === hint) return; // Screen readers read every change.
    live.dataset.tone = tone;
    strong.textContent = title;
    small.textContent = hint;
  }

  async function check() {
    clearTimeout(timer);
    const asked = step;
    const proof = asked === 4 && $('proof').open;
    if (onServer && asked && (asked < 4 || proof) && !document.hidden) {
      let found;
      try {
        const response = await fetch('/api/support/setup', { cache: 'no-store' });
        if (!response.ok) throw new Error();
        const signs = await response.json();
        found = status(signs, asked);
        if (signs.page) $('trail').href = `./?account=${encodeURIComponent(signs.page.account)}`;
      } catch {
        found = ['bad', 'Cues is not answering.', 'Is it still running?'];
      }
      if (asked !== step) return;
      show(found);
      if (found[0] === 'ok' && asked < 4 && passed < asked) {
        passed = asked;
        if (asked === 3) $('worked').textContent = found[1];
        timer = setTimeout(() => { if (step === asked) go(asked + 1); }, 1500);
        mark();
        return;
      }
    }
    timer = setTimeout(check, 2000);
  }

  function mark() {
    for (const button of all('#progress button')) {
      const its = Number(button.dataset.go);
      button.dataset.done = its <= passed;
      if (its === step) button.setAttribute('aria-current', 'step');
      else button.removeAttribute('aria-current');
    }
  }

  function go(to) {
    step = to;
    for (let i = 0; i <= 4; i++) $(`step${i}`).hidden = i !== step;
    $('progress').hidden = $('steps').hidden = step === 0;
    $('next').hidden = step >= 3;
    $('live').hidden = !onServer || step === 0 || (step === 4 && !$('proof').open);
    show(['wait', 'Checking...', '']);
    mark();
    $(`step${step}`).querySelector('h1').focus();
    check();
  }

  async function copy(button) {
    const box = $(button.dataset.copy);
    button.dataset.label ||= button.textContent;
    try {
      await navigator.clipboard.writeText((box.querySelector('pre:not([hidden])') || box).textContent);
      button.textContent = 'Copied';
    } catch {
      button.textContent = 'Copying is blocked';
    }
    setTimeout(() => { button.textContent = button.dataset.label; }, 1800);
  }

  document.addEventListener('click', (event) => {
    const button = event.target.closest('button');
    if (!button) return;
    if (button.dataset.go) go(Number(button.dataset.go));
    if (button.dataset.copy) copy(button);
  });
  $('back').addEventListener('click', () => go(step - 1));
  $('next').addEventListener('click', () => go(step + 1));
  $('flow').addEventListener('input', fill);
  $('proof').addEventListener('toggle', () => { $('live').hidden = !onServer || !$('proof').open; check(); });
  document.addEventListener('visibilitychange', check);
  for (const select of all('[data-language]')) select.addEventListener('change', () => language(select.value));
  if (!onServer) document.querySelector('.brand').removeAttribute('href');

  language('node');
  fill();
  fetch(onServer ? 'llms.txt' : '../../../../../../llms.txt').then((response) => response.text()).then((text) => {
    guide = (/^## Connect an app\n+([^]*?)\n+## /m.exec(text.replaceAll('\r', '')) || ['', ''])[1];
    fill();
  });
})();
