'use strict';

(function () {
  const $ = (id) => document.getElementById(id);
  if (location.pathname.startsWith('/support/')) {
    $('server').value = location.origin;
  } else { // Shown by the demo site, with no server behind it.
    $('check').closest('section').hidden = true;
    document.querySelector('.brand').removeAttribute('href');
  }
  const blocks = [...document.querySelectorAll('pre')].map((pre) => [pre, pre.textContent]);

  function flow() {
    return $('flow').value.toLowerCase().replace(/[^a-z0-9._-]+/g, '-').replace(/^[^a-z0-9]+|-+$/g, '') || 'cancel-subscription';
  }

  function fill() {
    const cues = $('server').value.trim().replace(/\/+$/, '') || $('server').placeholder;
    for (const [pre, text] of blocks) {
      pre.textContent = text.replaceAll('__CUES__', cues).replaceAll('__FLOW__', flow());
      if (pre.dataset.language) pre.hidden = pre.dataset.language !== $('language').value;
    }
  }

  $('choices').addEventListener('input', fill);
  $('choices').addEventListener('submit', (event) => event.preventDefault());
  fill();

  document.querySelectorAll('[data-copy]').forEach((button) => {
    button.addEventListener('click', async () => {
      const box = $(button.dataset.copy);
      try {
        await navigator.clipboard.writeText((box.querySelector('pre:not([hidden])') || box).textContent);
        button.textContent = 'Copied';
      } catch {
        button.textContent = 'Copying is blocked';
      }
      setTimeout(() => { button.textContent = 'Copy'; }, 1800);
    });
  });

  function show(results) {
    $('results').replaceChildren(...results.map(([ok, text]) => {
      const item = document.createElement('li');
      item.dataset.ok = ok;
      item.textContent = text;
      return item;
    }));
  }

  $('check').addEventListener('submit', async (event) => {
    event.preventDefault();
    try {
      const response = await fetch(`/api/support/accounts/${encodeURIComponent($('account').value.trim())}/trail`);
      const trail = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(trail.error || `The server answered ${response.status}.`);
      const of = (kind) => trail.entries.filter((entry) => entry.kind === kind && Date.now() - Date.parse(entry.at) < 3600000 && (kind === 'view' || entry.name === flow()));
      const answers = of('response');
      const tied = of('event').some((save) => answers.some((answer) => answer.requestId && answer.requestId === save.requestId));
      show([
        of('view').length ? [true, 'The script is on your page and knows who is signed in.']
          : [false, 'Nothing arrived in the last hour. Check that /cues-token answers with a token and that CUES_ALLOWED_ORIGINS in .env has your site. Do Not Track in your browser also turns recording off.'],
        of('click').length ? [true, 'Clicks are recorded.'] : [false, `No click yet. Put data-cues="${flow()}" around your buttons.`],
        answers.length ? [true, 'Answers from your server are linked to clicks.']
          : [false, 'No answer yet. It must be a request other than GET, sent with fetch or XMLHttpRequest within 2 seconds of the click.'],
        tied ? [true, 'Saves are recorded and tied to the click.']
          : of('event').length ? [false, 'A save arrived, but its request id matches no answer. Send the same id in x-request-id, and if your API is on another origin, expose that header.']
          : [false, 'No save yet. Call it in your backend after the change is saved.']
      ]);
    } catch (error) {
      show([[false, error.message]]);
    }
  });
})();
