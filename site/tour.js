'use strict';

// An opt-in tour of the console: an email asks why a cancelled plan was charged, the rep looks
// up the account, reads the verdict and opens the journey that never finished. It starts only from its button, and any real
// click or scroll stops it.
// Links with an account in the address (console.html#4812) skip the tour. Loaded before
// console.js, which adds the account to the address once it renders.
(function () {
  if (location.hash) return;
  const $ = (id) => document.getElementById(id);
  const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
  const cursor = document.createElement('div');
  cursor.className = 'tour-cursor';
  cursor.innerHTML = '<svg viewBox="0 0 24 24" width="26" height="26"><path d="M4 2.5 L4 19.5 L8.6 15.2 L11.6 21.8 L14.6 20.4 L11.7 14 L18 14 Z" fill="#111827" stroke="#ffffff" stroke-width="1.6" stroke-linejoin="round"/></svg>';
  const caption = document.createElement('p');
  caption.className = 'tour-caption';
  caption.setAttribute('role', 'status');
  const start = document.createElement('button');
  start.type = 'button';
  start.className = 'tour-caption tour-start';
  start.textContent = '▶ Watch a 15-second tour';
  document.body.append(start);
  let playing = false;

  function stop() {
    playing = false;
    cursor.remove();
    caption.textContent = 'Your turn: click anything to explore.';
    setTimeout(() => caption.remove(), 3000);
  }

  async function aim(node) {
    node.scrollIntoView({ behavior: 'smooth', block: 'center' });
    await sleep(500);
    const r = node.getBoundingClientRect();
    cursor.style.transform = `translate(${Math.round(r.left + Math.min(r.width * 0.5, 60))}px, ${Math.round(r.top + r.height * 0.5)}px)`;
    await sleep(800);
  }

  async function say(text, ms) {
    caption.textContent = text;
    await sleep(ms);
  }

  async function play() {
    const input = $('lookup-input');
    input.value = '7350';
    $('lookup').requestSubmit();
    await say('An email arrives: “I cancelled my plan. Why was I charged $14.99?”', 2600); if (!playing) return;
    await aim(input); if (!playing) return;
    for (const digit of '4812') {
      input.value = input.value === '7350' ? digit : input.value + digit;
      await sleep(140);
    }
    $('lookup').requestSubmit();
    await say('The rep looks up the account. One sentence says what happened.', 2600); if (!playing) return;
    await aim($('verdict')); if (!playing) return;
    await sleep(1200); if (!playing) return;
    const stopped = document.querySelector('.journey[data-outcome="abandoned"]');
    await aim(stopped); if (!playing) return;
    stopped.click();
    await say('They clicked “Cancel subscription” but never confirmed, so the plan renewed.', 3200); if (!playing) return;
    await aim(document.querySelector('.story')); if (!playing) return;
    await say('The rep replies in a minute, with the exact steps, sealed against edits.', 3200); if (!playing) return;
    stop();
  }

  for (const type of ['pointerdown', 'wheel', 'keydown', 'touchstart']) {
    document.addEventListener(type, (event) => {
      if (event.isTrusted && playing && event.target !== start) stop();
    }, { capture: true, passive: true });
  }
  start.addEventListener('click', () => {
    start.remove();
    document.body.append(cursor, caption);
    playing = true;
    play();
  });
})();
