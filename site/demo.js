'use strict';

// The customer's side of the demo. It has three endings, and each opens the sample account whose
// trail holds these same clicks, in the real support page (console.html).
(function () {
  const $ = (id) => document.getElementById(id);
  const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
  const STEPS = ['step-cancel', 'step-survey', 'step-confirm'];
  let serverFails = true;
  let opened = null;
  let run = 0;
  let playing = false;

  function show(page, note = 'The real support page, trimmed to the story, with answers from a real server.') {
    $('note').textContent = note;
    $('support').contentWindow.location.replace(`console.html${page}`);
  }

  function goTo(step, hinted) {
    const focused = document.activeElement.closest('.app-body');
    for (const id of STEPS) $(id).hidden = id !== step;
    if (focused && !playing && step) $(step).querySelector('input, button').focus({ preventScroll: true });
    $('close-tab').disabled = step !== 'step-confirm';
    document.querySelectorAll('.hint').forEach((node) => node.classList.remove('hint'));
    if (hinted) $(hinted).classList.add('hint');
  }

  function message(text, tone) {
    $('app-message').textContent = text;
    $('app-message').dataset.tone = tone;
    $('app-message').hidden = !text;
  }

  function openAccount(account) {
    opened = account;
    show(`?account=${account}`);
    $('tamper').hidden = false;
  }

  function startOver() {
    opened = null;
    document.querySelectorAll('[name="reason"]').forEach((input) => { input.checked = false; });
    $('survey').disabled = true;
    $('plan-state').textContent = 'Active';
    delete $('plan-state').dataset.state;
    $('tab-closed').hidden = true;
    $('app-body').inert = false;
    $('tamper').hidden = true;
    message('');
    goTo('step-cancel', 'cancel');
    show('');
  }

  $('cancel').addEventListener('click', () => {
    if (opened) startOver();
    goTo('step-survey', null);
  });
  document.querySelectorAll('[name="reason"]').forEach((input) => {
    input.addEventListener('change', () => { $('survey').disabled = false; });
  });
  $('survey').addEventListener('click', () => goTo('step-confirm', 'confirm'));
  $('confirm').addEventListener('click', () => {
    if (serverFails) {
      goTo('step-cancel', null);
      message('Something went wrong. Please try again later.', 'fail');
      openAccount('demo-3377');
    } else {
      goTo(null, null);
      $('plan-state').textContent = 'Cancelled';
      $('plan-state').dataset.state = 'cancelled';
      message('Your subscription is cancelled.', 'ok');
      openAccount('demo-7350');
    }
  });
  $('close-tab').addEventListener('click', () => {
    $('close-tab').disabled = true;
    $('tab-closed').hidden = false;
    $('app-body').inert = true;
    if (!playing) $('tab-closed').focus({ preventScroll: true });
    openAccount('demo-4812');
  });
  $('tab-closed').addEventListener('click', startOver);

  $('tamper').addEventListener('click', () => {
    $('tamper').hidden = true;
    show(`?account=${opened}&edited=1`, 'The database now says “Keep my plan”. Cues caught the edit and flagged it.');
    $('support').focus({ preventScroll: true });
  });

  document.querySelectorAll('[data-fails]').forEach((button) => {
    button.addEventListener('click', () => {
      serverFails = button.dataset.fails === 'true';
      document.querySelectorAll('[data-fails]').forEach((other) => other.setAttribute('aria-pressed', String(other === button)));
    });
  });

  // Autoplay: a cursor plays the customer once. Any real click hands control to the visitor.
  const cursor = $('cursor');

  function stopAutoplay() {
    run += 1;
    playing = false;
    cursor.classList.remove('shown', 'press');
  }

  async function autoplay() {
    const mine = ++run;
    const stopped = async (ms) => { await sleep(ms); return mine !== run; };
    playing = true;
    if (await stopped(2000)) return; // Time to read the headline.
    cursor.hidden = false;
    cursor.classList.add('shown');
    for (const [id, pause] of [['cancel', 700], ['reason', 200], ['survey', 1400], ['close-tab', 300]]) {
      const a = cursor.parentElement.getBoundingClientRect();
      const r = $(id).getBoundingClientRect();
      cursor.style.transform = `translate(${Math.round(r.left - a.left + r.width * 0.55)}px, ${Math.round(r.top - a.top + r.height * 0.5)}px)`;
      if (await stopped(900)) return;
      cursor.classList.add('press');
      $(id).click();
      if (await stopped(200)) return;
      cursor.classList.remove('press');
      if (await stopped(pause)) return;
    }
    stopAutoplay();
  }

  // Capture phase, so the visitor's own click takes over before any button acts on it.
  document.addEventListener('click', (event) => {
    if (event.isTrusted && playing) stopAutoplay();
  }, true);

  // Focus entering the support page's frame is the only sign of a click in there.
  window.addEventListener('blur', () => { if (playing) stopAutoplay(); });

  $('reset').addEventListener('click', () => {
    startOver();
    autoplay();
  });

  startOver();
  if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) autoplay();
})();
